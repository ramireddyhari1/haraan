package com.haraan.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Cricket scoring that keeps going without data.
 *
 * Every action the scorer records is written to a file on the phone first and uploaded
 * after, one at a time and in order. Each carries an id made here (`client_id`), and the
 * server logs an id once however often it arrives, so a send whose answer was lost can
 * simply be sent again. The file outlives the app being killed or the phone restarting;
 * whatever is left uploads the next time the app runs with a connection.
 *
 * Per match the file holds:
 *  - `queue`: actions not yet acknowledged, oldest first. `sent` marks one that has been
 *    put on the wire at least once, so the server may already have it.
 *  - `log`: the ids of every action still standing in the match, oldest first. UNDO takes
 *    back the last of them, exactly as the server's undo takes back its last row.
 */
object ScoreQueue {

    data class Pending(val actions: Int, val balls: Int)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var app: Context? = null
    private val repo by lazy { MatchRepository() }
    private val draining = mutableMapOf<String, Job>()

    private val _pending = MutableStateFlow<Map<String, Pending>>(emptyMap())
    val pending: StateFlow<Map<String, Pending>> = _pending.asStateFlow()

    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()

    /** The server's own words when it refused a queued action (it is dropped, not retried). */
    private val _refusals = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 8)
    val refusals: SharedFlow<Pair<String, String>> = _refusals.asSharedFlow()

    private val DELIVERIES = setOf("runs", "wide", "noball", "bye", "legbye", "wicket")

    /** Safe to call often. Starts watching the network and uploads anything left over. */
    fun init(context: Context) {
        if (app != null) return
        val ctx = context.applicationContext
        app = ctx
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        _online.value = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ?: false
        runCatching {
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _online.value = true
                    drainAll()
                }
                override fun onLost(network: Network) {
                    _online.value = false
                }
            })
        }
        // Counted here, before init returns: the scorer decides on open whether its own saved
        // board is ahead of the server's, and that needs to know what is still queued.
        dir(ctx).listFiles { f -> f.name.endsWith(".json") }?.forEach { f ->
            val id = f.nameWithoutExtension
            publish(id, read(ctx, id))
        }
        drainAll()
    }

    fun pendingFor(matchId: String): Pending = _pending.value[matchId] ?: Pending(0, 0)

    /**
     * Record [action] for [matchId]. Saved before this returns; uploaded when possible.
     *
     * [undoStep] says whether the scorer's UNDO stops at this action. A ball is a step. The
     * next bowler picked at the over's end, a replaced batter, or a 'start' is not: on the
     * phone they ride on the step before them, so UNDO takes them back together with it.
     * Undoing them on their own took back the bowler change on the server while the phone
     * took back the ball, and the re-entered ball became a seventh ball of the over.
     */
    suspend fun enqueue(matchId: String, action: JSONObject, undoStep: Boolean = true) {
        val ctx = app ?: return
        lock.withLock {
            val book = read(ctx, matchId)
            val cid = UUID.randomUUID().toString()
            action.put("client_id", cid)
            book.queue.put(JSONObject().put("cid", cid).put("payload", action).put("sent", false))
            book.log.put(cid)
            if (!undoStep) book.riders.put(cid, true)
            write(ctx, matchId, book)
        }
        kick(matchId)
    }

    /**
     * Take back the scorer's last step: its action and every action riding on it. Nothing
     * is taken back when no step is left. One nobody has sent yet just leaves the queue; one
     * the server may hold is undone by name, so a resent undo can never take a second ball.
     */
    suspend fun undo(matchId: String) {
        val ctx = app ?: return
        lock.withLock {
            val book = read(ctx, matchId)
            val log = (0 until book.log.length()).map { book.log.getString(it) }
            val riders = book.riders.keys().asSequence().toSet()
            val targets = undoTargets(log, riders)
            if (targets.isEmpty()) return@withLock
            for (target in targets) {
                book.log.remove(book.log.length() - 1)
                book.riders.remove(target)
                val idx = (0 until book.queue.length()).firstOrNull { book.queue.getJSONObject(it).optString("cid") == target }
                if (idx != null && !book.queue.getJSONObject(idx).optBoolean("sent")) {
                    book.queue.remove(idx)
                } else {
                    val cid = UUID.randomUUID().toString()
                    val undo = JSONObject().put("type", "undo").put("client_id", cid).put("undo_of", target)
                    book.queue.put(JSONObject().put("cid", cid).put("payload", undo).put("sent", false))
                }
            }
            write(ctx, matchId, book)
        }
        kick(matchId)
    }

    /**
     * The ids one UNDO takes back, latest first: back to and including the last undo step.
     * Empty when no step is left (then nothing is sent at all).
     */
    internal fun undoTargets(log: List<String>, riders: Set<String>): List<String> {
        val stepAt = log.indexOfLast { it !in riders }
        if (stepAt < 0) return emptyList()
        return log.subList(stepAt, log.size).reversed()
    }

    /** Try to upload now — the scorer opening the match, or a tap on the status line. */
    fun kick(matchId: String) {
        synchronized(draining) {
            if (draining[matchId]?.isActive == true) return
            draining[matchId] = scope.launch { drain(matchId) }
        }
    }

    private fun drainAll() {
        _pending.value.filterValues { it.actions > 0 }.keys.forEach { kick(it) }
    }

    private suspend fun drain(matchId: String) {
        val ctx = app ?: return
        var backoff = 2_000L
        while (true) {
            val head = lock.withLock {
                val book = read(ctx, matchId)
                if (book.queue.length() == 0) return
                val e = book.queue.getJSONObject(0)
                if (!e.optBoolean("sent")) {
                    e.put("sent", true)
                    write(ctx, matchId, book)
                }
                e
            }
            val token = TokenStore.getSignedInToken(ctx) ?: return
            val outcome = repo.sendScoreAction(token, matchId, head.getJSONObject("payload"))
            val refused = !outcome.ok && outcome.status in 400..499 &&
                outcome.status != 401 && outcome.status != 408 && outcome.status != 429
            if (outcome.ok || refused) {
                lock.withLock {
                    val book = read(ctx, matchId)
                    if (book.queue.length() > 0 && book.queue.getJSONObject(0).optString("cid") == head.optString("cid")) {
                        book.queue.remove(0)
                        write(ctx, matchId, book)
                    }
                }
                if (refused) _refusals.tryEmit(matchId to (outcome.refusal ?: "Haraan wouldn't accept that action."))
                backoff = 2_000L
                continue
            }
            // Never landed, or the server is having a moment. Offline: wait for the network
            // callback. Online: try again, spacing out the attempts.
            if (!_online.value) return
            delay(backoff)
            backoff = (backoff * 2).coerceAtMost(60_000L)
        }
    }

    // ── storage ─────────────────────────────────────────────────────────────────────

    /** [riders]: ids in [log] that are not undo steps of their own (absent = a step, as
     *  every action was before riders existed). */
    private class Book(val queue: JSONArray, val log: JSONArray, val riders: JSONObject)

    private fun dir(ctx: Context) = File(ctx.filesDir, "score_queue").apply { mkdirs() }
    private fun file(ctx: Context, matchId: String) = File(dir(ctx), "${matchId.filter { it.isLetterOrDigit() || it == '-' }}.json")

    private fun read(ctx: Context, matchId: String): Book {
        val f = file(ctx, matchId)
        val o = runCatching { JSONObject(f.readText()) }.getOrNull() ?: JSONObject()
        return Book(o.optJSONArray("queue") ?: JSONArray(), o.optJSONArray("log") ?: JSONArray(), o.optJSONObject("riders") ?: JSONObject())
    }

    private fun write(ctx: Context, matchId: String, book: Book) {
        // Only the tail of the log can ever be undone; keep the file small.
        while (book.log.length() > 400) book.riders.remove(book.log.remove(0) as String)
        val f = file(ctx, matchId)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(JSONObject().put("queue", book.queue).put("log", book.log).put("riders", book.riders).toString())
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        publish(matchId, book)
    }

    private fun publish(matchId: String, book: Book) {
        var balls = 0
        for (i in 0 until book.queue.length()) {
            val type = book.queue.getJSONObject(i).optJSONObject("payload")?.optString("type")
            if (type in DELIVERIES) balls++
        }
        _pending.value = _pending.value + (matchId to Pending(book.queue.length(), balls))
    }
}
