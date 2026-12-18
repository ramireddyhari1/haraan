package com.haraan.app.vision

/**
 * THE AI'S LOOK, TAKEN DURING THE CLIP'S OWN PASS (2026-12-18).
 *
 * The AI's second look at a delivery ([FlightScan] + [FlightSolver]) decoded the delivery's two
 * seconds of the clip again through the frame retriever: every 4K frame turned, scaled and
 * converted in Kotlin. On the Motorola Edge 70 Pro that was 107-128 s a delivery on the 12-03
 * night clip, while scoring its ~8,000 crops is ~1 ms each — the re-decode was most of the wait.
 *
 * Here the AI reads the frames the analysis has already decoded. The last [RING_MS] of them
 * are kept; the moment the tracker holds a track, the AI starts at [LEAD_MS] before its first
 * sighting (from the kept frames) and reads every frame from then on, until a whole flight
 * past it ([WHOLE_FLIGHT_MS] from the start, [TAIL_MS] past its last sighting). A delivery the
 * tracker then calls finds its stretch already read ([covers], [spotsIn]); only the frames a
 * track can be in are scored, so an empty stretch of clip costs a copy per frame.
 *
 * Frames must come in order. Not thread-safe; one per clip pass.
 */
internal class AiPassScan(
    private val check: BallCheck,
    /** Upright normalised area to look in when a stretch starts (the delivery corridor); null: everywhere. */
    private val area: () -> FloatArray?,
    private val threads: Int = 1,
) {
    /** Every ball spot the AI saw in the stretches it read. */
    val spots = ArrayList<FlightSolver.Spot>()

    /** Frames the AI read, and how often a stretch had to start later than it should have. */
    var framesRead = 0
        private set
    var lateStarts = 0
        private set
    var readNs = 0L
        private set

    private val ring = ArrayDeque<Pair<Long, ByteArray>>()
    private val spare = ArrayDeque<ByteArray>()
    private var scan: FlightScan? = null
    /** The last frame given to [scan], and the frame before the newest kept one. */
    private var lastRead = Long.MIN_VALUE
    /** Read every frame through this time. */
    private var until = Long.MIN_VALUE

    /** The next frame read starts a new stretch: frames were skipped before it. */
    private var fresh = true

    /** Stretches read without a gap, [from, to] ms. */
    private val stretches = ArrayList<LongArray>()

    /**
     * One analysed frame ([luma], sensor-sideways [ClipFrames.SENSOR_W] x [ClipFrames.SENSOR_H],
     * copied), before the tracker sees it. Read now when a stretch is open.
     */
    fun frame(luma: ByteArray, ts: Long) {
        val keep = spare.removeFirstOrNull()?.takeIf { it.size == luma.size } ?: ByteArray(luma.size)
        luma.copyInto(keep)
        ring.addLast(ts to keep)
        while (ring.size > 1 && ts - ring.first().first > RING_MS) spare.addLast(ring.removeFirst().second)
        if (scan != null && ts <= until) read(ts, keep)
    }

    /**
     * After the tracker has seen frame [now]: its current track's first and last sighting,
     * null when it holds none. Starts reading at the track, or reads on to cover it.
     */
    fun track(first: Long?, last: Long?, now: Long) {
        if (first == null || last == null) return
        val want = maxOf(last + TAIL_MS, first + WHOLE_FLIGHT_MS)
        if (scan != null && now <= until) {
            if (want > until) until = want
            return
        }
        // Already read through all this track needs: a track the tracker still holds after its stretch.
        val readTo = stretches.lastOrNull()?.get(1) ?: Long.MIN_VALUE
        if (want <= readTo) return
        val from = maxOf(first - LEAD_MS, readTo + 1)
        val kept = ring.filter { it.first >= from }
        if (kept.isEmpty()) return
        if (ring.first().first > from && ring.first().first > readTo) lateStarts++
        // Straight on from the stretch before when no frame was skipped between them.
        val prevInRing = ring.lastOrNull { it.first < kept.first().first }?.first
        if (scan == null || prevInRing == null || prevInRing != lastRead) {
            scan = FlightScan(check, area(), threads)
            fresh = true
        }
        until = want
        for ((t, bytes) in kept) read(t, bytes)
    }

    private fun read(ts: Long, bytes: ByteArray) {
        val s = scan ?: return
        val t0 = System.nanoTime()
        val before = s.spots.size
        s.frame(bytes, ts)
        for (i in before until s.spots.size) spots += s.spots[i]
        s.spots.clear()
        readNs += System.nanoTime() - t0
        framesRead++
        if (fresh || stretches.isEmpty()) stretches += longArrayOf(ts, ts) else stretches.last()[1] = ts
        fresh = false
        lastRead = ts
    }

    /**
     * Whether every frame from [fromMs] to [toMs] was read in one stretch. The clip's own ends
     * ([clipFirst], [clipLast]) bound it: a stretch cannot start before the first frame.
     */
    fun covers(fromMs: Long, toMs: Long, clipFirst: Long, clipLast: Long): Boolean {
        val a = maxOf(fromMs, clipFirst)
        val b = minOf(toMs, clipLast)
        return stretches.any { it[0] <= a + SLACK_MS && it[1] >= b - SLACK_MS }
    }

    /** The spots seen from [fromMs] to [toMs]. */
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
    }
}
