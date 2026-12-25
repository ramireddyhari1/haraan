package com.haraan.app.camera

import android.content.Context
import com.haraan.app.vision.BounceLength
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One ball for the pitch map. [x] and [y] are where it landed, or null when no landing was measured. */
data class PitchedBall(
    val id: String,
    val atMs: Long,
    /** Metres across from middle stump, + to the right seen from the bowler's end. */
    val x: Double?,
    /** Metres up the pitch from the batter's stumps. Below zero it never bounced before them. */
    val y: Double?,
    /** Null when the speed is not one the app would show. */
    val kmh: Double?,
)

/** The strips of the pitch a commentator names, near the batter first. The bands are [BounceLength]'s. */
enum class PitchZone(val label: String, val length: BounceLength, val fromM: Double, val toM: Double) {
    YORKER("Yorker", BounceLength.YORKER, 0.0, 1.0),
    FULL("Full", BounceLength.FULL, 1.0, 3.0),
    GOOD("Good length", BounceLength.GOOD, 3.0, 6.0),
    BACK("Back of a length", BounceLength.SHORT_OF_A_LENGTH, 6.0, 9.0),
    SHORT("Short", BounceLength.SHORT, 9.0, 13.0),
}

/** What the map says about a set of balls. Pure, so the counts can be tested at a desk. */
class PitchMap(val balls: List<PitchedBall>) {
    /** Landed on the pitch, in the order bowled. */
    val landed: List<PitchedBall> = balls.filter { it.x != null && it.y != null && it.y >= 0.0 }
    val fullTosses: Int = balls.count { it.y != null && it.y < 0.0 }
    /** Seen, but where it pitched was not measured: said, never guessed at. */
    val unplaced: Int = balls.count { it.x == null || it.y == null }

    fun zoneOf(ball: PitchedBall): PitchZone? =
        ball.y?.takeIf { it >= 0.0 }?.let { y -> PitchZone.entries.first { it.length == BounceLength.of(y) } }

    val counts: Map<PitchZone, Int> = PitchZone.entries.associateWith { z -> landed.count { zoneOf(it) == z } }

    /** The length bowled most, or null with no balls or a tie at the top. */
    val most: PitchZone?
        get() {
            val top = counts.values.maxOrNull()?.takeIf { it > 0 } ?: return null
            return counts.entries.singleOrNull { it.value == top }?.key
        }

    companion object {
        /** [ball] added, or put in place of its own earlier reading: a ball is measured twice, live and from the clip. */
        fun with(balls: List<PitchedBall>, ball: PitchedBall): List<PitchedBall> {
            val i = balls.indexOfFirst { it.id == ball.id }
            if (i < 0) return balls + ball
            // A second reading that found no landing does not take away the first one's.
            if (ball.y == null && balls[i].y != null) return balls
            return balls.toMutableList().also { it[i] = ball.copy(atMs = balls[i].atMs) }
        }
    }
}

/**
 * Where every ball landed, kept on this phone: one small file for each bowling session or match.
 * Read and written on one thread of its own, in order, and not tied to a screen: the last ball is
 * still saved when the camera is closed straight after it.
 */
object PitchMapStore {
    private val disk = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val onDisk = disk.asCoroutineDispatcher()

    suspend fun load(context: Context, key: String): List<PitchedBall> = withContext(onDisk) { read(context, key) }

    fun save(context: Context, key: String, balls: List<PitchedBall>) = disk.execute { write(context, key, balls) }

    private fun read(context: Context, key: String): List<PitchedBall> = runCatching {
        val a = JSONArray(file(context, key).takeIf { it.exists() }?.readText() ?: return emptyList())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            fun num(name: String) = if (o.has(name)) o.getDouble(name) else null
            PitchedBall(o.getString("id"), o.getLong("at"), num("x"), num("y"), num("kmh"))
        }
    }.getOrDefault(emptyList())

    private fun write(context: Context, key: String, balls: List<PitchedBall>) {
        val a = JSONArray()
        balls.forEach { b ->
            a.put(
                JSONObject().put("id", b.id).put("at", b.atMs).apply {
                    b.x?.let { put("x", it) }
                    b.y?.let { put("y", it) }
                    b.kmh?.let { put("kmh", it) }
                },
            )
        }
        runCatching {
            val f = file(context, key)
            f.parentFile?.mkdirs()
            // Whole or not at all: a phone that dies mid-write keeps the last good map.
            val tmp = File(f.path + ".tmp")
            tmp.writeText(a.toString())
            if (!tmp.renameTo(f)) {
                f.delete()
                tmp.renameTo(f)
            }
        }
    }

    private fun file(context: Context, key: String) =
        File(context.filesDir, "pitch-maps/${key.replace(Regex("[^A-Za-z0-9_-]"), "_")}.json")
}
