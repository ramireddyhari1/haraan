package com.haraan.app.vision

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Semaphore

/**
 * THE AI'S LOOK, TAKEN DURING THE CLIP'S OWN PASS (2026-12-18).
 *
 * The AI's second look at a delivery ([FlightScan] + [FlightSolver]) decoded the delivery's two
 * seconds of the clip again through the frame retriever: every 4K frame turned, scaled and
 * converted in Kotlin. On the Motorola Edge 70 Pro that was 107-128 s a delivery on the 12-03
 * night clip, while scoring its crops was the smaller part — the re-decode was most of the wait.
 *
 * Here the AI reads the frames the analysis has already decoded. The last [RING_MS] of them
 * are kept; the moment the tracker holds a track, the AI starts at [LEAD_MS] before its first
 * sighting (from the kept frames) and reads every frame from then on, until a whole flight
 * past it ([WHOLE_FLIGHT_MS] from the start, [TAIL_MS] past its last sighting). A delivery the
 * tracker then calls finds its stretch already read ([covers], [spotsIn]); only the frames a
 * track can be in are scored, so an empty stretch of clip costs a copy per frame.
 *
 * [async]: the reading itself runs on a thread of its own, beside the tracker (2026-12-19) —
 * the detector was 194 of the 205 s the AI took on that clip, and the tracker need not wait
 * for it. [finish] waits for it to catch up before the spots are used. At most [MAX_QUEUED]
 * frames wait for it; past that the pass waits.
 *
 * Frames must come in order. [frame], [track], [finish] from one thread.
 */
internal class AiPassScan(
    private val check: BallCheck,
    /** Upright normalised area to look in when a stretch starts (the delivery corridor); null: everywhere. */
    private val area: () -> FloatArray?,
    private val threads: Int = 1,
    /** Debug: each stretch as it opens. */
    private val log: ((String) -> Unit)? = null,
    private val async: Boolean = false,
) {
    /** Every ball spot the AI saw in the stretches it read. Complete once [finish] has returned. */
    val spots = ArrayList<FlightSolver.Spot>()

    /** Frames the AI read, and how often a stretch had to start later than it should have. */
    var framesRead = 0
        private set
    var lateStarts = 0
        private set
    /** Stretches opened. */
    var opened = 0
        private set

    // Kept by the reading side; read after [finish].
    @Volatile private var readNs = 0L
    @Volatile private var crops = 0
    @Volatile private var motionNs = 0L
    @Volatile private var cutNs = 0L
    @Volatile private var scoreNs = 0L
    /** The pass waited this long for the reading thread to make room. */
    private var waitedNs = 0L
    @Volatile private var failure: Throwable? = null

    /** One line for the timing log. */
    fun summary(): String {
        val ms = { ns: Long -> ns / 1_000_000 }
        return "aiPass=${ms(readNs)}ms/${framesRead}fr stretches=$opened crops=$crops motion=${ms(motionNs)} cut=${ms(cutNs)} " +
            "score=${ms(scoreNs)} waited=${ms(waitedNs)} late=$lateStarts${failure?.let { " FAILED ${it.javaClass.simpleName}" } ?: ""}"
    }

    private val ring = ArrayDeque<Pair<Long, ByteArray>>()
    private val spare = ArrayDeque<ByteArray>()
    /** Frames handed to the reading thread and not yet read: not reused until they are. */
    private val inFlight: MutableSet<ByteArray> = ConcurrentHashMap.newKeySet()
    /** Whether a stretch is open, and the last frame read into it. */
    private var reading = false
    private var lastRead = Long.MIN_VALUE
    /** Read every frame through this time. */
    private var until = Long.MIN_VALUE

    /** The next frame read starts a new stretch: frames were skipped before it. */
    private var fresh = true

    /** Stretches read without a gap, [from, to] ms. */
    private val stretches = ArrayList<LongArray>()

    // The reading side: a new scan (an area), or a frame for the current one.
    private sealed class Job {
        class Start(val area: FloatArray?) : Job()
        class Frame(val ts: Long, val bytes: ByteArray) : Job()
        object End : Job()
    }
    private var scan: FlightScan? = null
    private val queue = LinkedBlockingQueue<Job>()
    private val room = Semaphore(MAX_QUEUED)
    private val worker: Thread? = if (async) Thread({ work() }, "ai-pass").apply { isDaemon = true; start() } else null

    /**
     * One analysed frame ([luma], sensor-sideways [ClipFrames.SENSOR_W] x [ClipFrames.SENSOR_H],
     * copied), before the tracker sees it. Read now when a stretch is open.
     */
    fun frame(luma: ByteArray, ts: Long) {
        val keep = spare.removeFirstOrNull()?.takeIf { it.size == luma.size } ?: ByteArray(luma.size)
        luma.copyInto(keep)
        ring.addLast(ts to keep)
        while (ring.size > 1 && ts - ring.first().first > RING_MS) {
            val old = ring.removeFirst().second
            // Still waiting to be read: left to the collector rather than overwritten.
            if (old !in inFlight) spare.addLast(old)
        }
        if (reading && ts <= until) read(ts, keep)
    }

    /**
     * After the tracker has seen frame [now]: its current track's first and last sighting,
     * null when it holds none. Starts reading at the track, or reads on to cover it.
     */
    fun track(first: Long?, last: Long?, now: Long, points: Int = 0) {
        if (first == null || last == null) return
        val want = maxOf(last + TAIL_MS, first + WHOLE_FLIGHT_MS)
        if (reading && now <= until) {
            if (want > until) until = want
            return
        }
        // A track the tracker still holds after all it could need was read: nothing more to read.
        if (want < now) return
        val readTo = stretches.lastOrNull()?.get(1) ?: Long.MIN_VALUE
        if (want <= readTo) return
        val from = maxOf(first - LEAD_MS, readTo + 1)
        val kept = ring.filter { it.first >= from }
        if (kept.isEmpty()) return
        if (ring.first().first > from && ring.first().first > readTo) lateStarts++
        // Straight on from the stretch before when no frame was skipped between them.
        val prevInRing = ring.lastOrNull { it.first < kept.first().first }?.first
        val continues = lastRead != Long.MIN_VALUE && prevInRing != null && prevInRing == lastRead
        if (!continues) {
            submit(Job.Start(area()))
            fresh = true
        }
        reading = true
        until = want
        opened++
        log?.invoke("ai stretch $opened at $now: track $first..$last ms, $points pts, reading ${kept.first().first}..$want")
        for ((t, bytes) in kept) read(t, bytes)
    }

    private fun read(ts: Long, bytes: ByteArray) {
        if (async) inFlight += bytes
        submit(Job.Frame(ts, bytes))
        framesRead++
        if (fresh || stretches.isEmpty()) stretches += longArrayOf(ts, ts) else stretches.last()[1] = ts
        fresh = false
        lastRead = ts
    }

    private fun submit(job: Job) {
        if (!async) {
            run(job)
            return
        }
        val t0 = System.nanoTime()
        room.acquire()
        waitedNs += System.nanoTime() - t0
        queue.put(job)
    }

    private fun work() {
        while (true) {
            val job = queue.take()
            try {
                if (job === Job.End) return
                if (failure == null) run(job)
            } catch (t: Throwable) {
                failure = t
            } finally {
                if (job is Job.Frame) inFlight -= job.bytes
                room.release()
            }
        }
    }

    private fun run(job: Job) {
        when (job) {
            is Job.Start -> scan = FlightScan(check, job.area, threads)
            is Job.Frame -> {
                val s = scan ?: return
                val t0 = System.nanoTime()
                val c0 = s.cropsScored
                val m0 = s.motionNs
                val k0 = s.cutNs
                val s0 = s.scoreNs
                s.frame(job.bytes, job.ts)
                spots += s.spots
                s.spots.clear()
                crops += s.cropsScored - c0
                motionNs += s.motionNs - m0
                cutNs += s.cutNs - k0
                scoreNs += s.scoreNs - s0
                readNs += System.nanoTime() - t0
            }
            Job.End -> Unit
        }
    }

    /**
     * Waits until every frame handed over has been read; the reading thread then ends. False
     * when the reading failed: nothing it read is then trusted ([covers] says no).
     */
    fun finish(): Boolean {
        val w = worker ?: return failure == null
        if (w.isAlive) {
            room.acquire()
            queue.put(Job.End)
            w.join()
        }
        return failure == null
    }

    /** The pass was cancelled or failed: what is still queued is skipped, and the thread ends. */
    fun abandon() {
        if (worker?.isAlive != true) return
        if (failure == null) failure = IllegalStateException("abandoned")
        finish()
    }

    /**
     * Whether every frame from [fromMs] to [toMs] was read in one stretch. The clip's own ends
     * ([clipFirst], [clipLast]) bound it: a stretch cannot start before the first frame.
     * After [finish].
     */
    fun covers(fromMs: Long, toMs: Long, clipFirst: Long, clipLast: Long): Boolean {
        if (failure != null) return false
        val a = maxOf(fromMs, clipFirst)
        val b = minOf(toMs, clipLast)
        return stretches.any { it[0] <= a + SLACK_MS && it[1] >= b - SLACK_MS }
    }

    /** Stretches read without a gap so far, [from, to] ms (copies). */
    fun stretchSpans(): List<LongArray> = stretches.map { it.copyOf() }

    /** The stretch being read reads through this time; [Long.MIN_VALUE] before the first. */
    val readingUntil: Long get() = until

    /** The spots seen from [fromMs] to [toMs]. After [finish]. */
    fun spotsIn(fromMs: Long, toMs: Long): List<FlightSolver.Spot> = spots.filter { it.tMs >= fromMs && it.tMs <= toMs }

    companion object {
        /** Frames kept for a stretch to start back at a track's beginning: its lead and the tracker's wait to confirm. */
        const val RING_MS = 700L
        const val LEAD_MS = ClipFlightAnalyzer.LEAD_MS
        const val TAIL_MS = ClipFlightAnalyzer.TAIL_MS
        /** As [ClipDeliveryAnalyzer]'s second look: long enough for a whole flight when the tracker lost it early. */
        const val WHOLE_FLIGHT_MS = 1_800L
        /** A frame either end: FlightScan gives no spot for a stretch's first and last frames anyway. */
        private const val SLACK_MS = 40L
        /**
         * Frames waiting for the reading thread at most: about 45 MB of 1280x720 luma. A
         * stretch scores slower than the tracker reads it; the queue fills in a stretch and
         * empties between them.
         */
        const val MAX_QUEUED = 48
    }
}
