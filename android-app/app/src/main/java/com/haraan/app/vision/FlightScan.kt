package com.haraan.app.vision

import kotlin.math.hypot

/**
 * EVERY BALL THE AI SEES, IN EVERY FRAME OF A DELIVERY (step 1 of the AI-first tracker, 2026-12-11).
 *
 * The frame-by-frame tracker asks the AI only about candidates its motion detector already
 * proposed; a ball the detector missed (dark, blurred, against the bowler) is never asked about.
 * Here the AI itself looks over the picture: 96 px tiles every 64 px, each scored by [BallCheck],
 * each spot it finds looked at again from a crop centred on it (the detector places a ball best
 * near its crop's middle, 10-25 px out from a tile's edge), spots of one ball merged. Everything
 * found goes to [FlightSolver], which keeps the one path a delivery could take.
 *
 * Only tiles where something changed into frame t and out of it again are scored, one tile per
 * changed spot: a ball in flight always does, and little of a net does (about a millisecond a
 * tile on a Motorola Edge 70 Pro; scoring every tile that changed at all was 135 a frame at night).
 * Ported from scripts/flight-scan/scan.py.
 *
 * Frames are the clip analysis' own: sensor-sideways [ClipFrames.SENSOR_W] x [ClipFrames.SENSOR_H]
 * luma, turned 90°, which upright is [BallCheck.FRAME_WIDTH] wide — the detector's own size.
 * Not thread-safe; one per clip read.
 */
internal class FlightScan(
    private val check: BallCheck,
    /** Upright normalised left, top, right, bottom to look in; null for the whole picture. */
    area: FloatArray?,
    /** Threads the detector may use ([BallCheck.scoreMany]): fewer while the camera is filming. */
    private val threads: Int = 1,
) {
    /** Every ball spot found so far, upright pixels, timed by the frame it was seen in. */
    val spots = ArrayList<FlightSolver.Spot>()
    var tilesSeen = 0
        private set
    var cropsScored = 0
        private set
    /** Where the time went, for the timing log: the in-and-out motion, cutting crops, the detector. */
    var motionNs = 0L
        private set
    var cutNs = 0L
        private set
    var scoreNs = 0L
        private set

    private val w = ClipFrames.UPRIGHT_W
    private val h = ClipFrames.UPRIGHT_H
    private val xs = steps(area?.get(0), area?.get(2), w)
    private val ys = steps(area?.get(1), area?.get(3), h)

    private class View(override val bytes: ByteArray) : BallCheckRunner.FrameView {
        override val w = ClipFrames.SENSOR_W
        override val h = ClipFrames.SENSOR_H
        override val turn = 90
    }

    private val ring = ArrayDeque<Pair<Long, View>>()
    private val crop = ByteArray(K * K * 3)
    private var batch = ByteArray(0)
    private var scores = FloatArray(0)
    private val bx = w / BLOCK
    private val by = h / BLOCK
    private val moved = IntArray(bx * by)
    // The blocks the tiles span.
    private val bi0 = (xs.first() - K / 2) / BLOCK
    private val bi1 = (xs.last() + K / 2) / BLOCK
    private val bj0 = (ys.first() - K / 2) / BLOCK
    private val bj1 = (ys.last() + K / 2) / BLOCK

    /** One clip frame, [luma] as described above (copied). Frames must come in order, every frame. */
    fun frame(luma: ByteArray, ts: Long) {
        val keep = if (ring.size == 3) ring.removeFirst().second.bytes.also { luma.copyInto(it) } else luma.copyOf()
        ring.addLast(ts to View(keep))
        if (ring.size < 3) return
        val (tMid, b) = ring[1]
        scan(ring[0].second, b, ring[2].second, tMid)
    }

    /**
     * IN AND OUT: what changed from t-1 to t AND from t to t+1 — a thing that is at this spot
     * only at t, as a ball in flight is — the smaller of the two largest changes in each
     * [BLOCK]-pixel block, sampled every other pixel, over the blocks the tiles span. Night
     * noise and flicker change most of a net a little; a lit ball changes its spot by 90-170.
     */
    private fun motion(a: View, b: View, c: View) {
        val sw = ClipFrames.SENSOR_W
        for (j in bj0 until bj1) for (i in bi0 until bi1) {
            var ab = 0
            var bc = 0
            var uy = j * BLOCK
            while (uy < (j + 1) * BLOCK) {
                var ux = i * BLOCK
                while (ux < (i + 1) * BLOCK) {
                    // Upright (ux, uy) of a frame turned 90°: sensor row h-1-ux, column uy.
                    val at = (ClipFrames.SENSOR_H - 1 - ux) * sw + uy
                    val vb = b.bytes[at].toInt() and 0xff
                    val d1 = vb - (a.bytes[at].toInt() and 0xff)
                    val d2 = vb - (c.bytes[at].toInt() and 0xff)
                    val m1 = if (d1 < 0) -d1 else d1
                    val m2 = if (d2 < 0) -d2 else d2
                    if (m1 > ab) ab = m1
                    if (m2 > bc) bc = m2
                    ux += 2
                }
                uy += 2
            }
            moved[j * bx + i] = minOf(ab, bc)
        }
    }

    /** The tiles to score: for each block that changed in and out, the one tile whose centre is nearest it. */
    private fun wanted(): List<Long> {
        val want = HashSet<Long>()
        for (j in bj0 until bj1) for (i in bi0 until bi1) {
            if (moved[j * bx + i] < MOTION_MIN) continue
            val cx = xs.minBy { kotlin.math.abs(it - (i * BLOCK + BLOCK / 2)) }
            val cy = ys.minBy { kotlin.math.abs(it - (j * BLOCK + BLOCK / 2)) }
            want += (cy.toLong() shl 32) or cx.toLong()
        }
        return want.sorted()
    }

    /**
     * Scores crops centred on upright pixels [at] (x, y pairs), all at once: (p, x, y) of the
     * ball each holds, those at [MIN_P] or more.
     */
    private fun look(a: View, b: View, c: View, at: List<Pair<Float, Float>>): ArrayList<Triple<Float, Float, Float>> {
        val size = K * K * 3
        if (batch.size < at.size * size) batch = ByteArray(at.size * size)
        val used = ArrayList<Pair<Float, Float>>(at.size)
        val t0 = System.nanoTime()
        for ((x, y) in at) {
            val u = BallCheckRunner.cut(a, b, c, x / w, y / h, crop) ?: continue
            crop.copyInto(batch, used.size * size)
            used += u.first to u.second
        }
        if (scores.size < used.size * 3) scores = FloatArray(used.size * 3)
        val t1 = System.nanoTime()
        check.scoreMany(batch, used.size, scores, threads)
        scoreNs += System.nanoTime() - t1
        cutNs += t1 - t0
        cropsScored += used.size
        val found = ArrayList<Triple<Float, Float, Float>>()
        for ((i, u) in used.withIndex()) {
            val p = scores[i * 3]
            if (p >= MIN_P) found += Triple(p, u.first + scores[i * 3 + 1] * K / 2, u.second + scores[i * 3 + 2] * K / 2)
        }
        return found
    }

    private fun scan(a: View, b: View, c: View, ts: Long) {
        val t0 = System.nanoTime()
        motion(a, b, c)
        motionNs += System.nanoTime() - t0
        tilesSeen += xs.size * ys.size
        val tiles = wanted().map { key -> (key and 0xffffffffL).toFloat() to (key shr 32).toFloat() }
        var found = merged(look(a, b, c, tiles))
        repeat(REFINE) {
            if (found.isNotEmpty()) found = look(a, b, c, found.map { it.second to it.third })
        }
        for ((p, x, y) in merged(found)) spots += FlightSolver.Spot(ts.toDouble(), x, y, p)
    }

    /** One spot per ball: the surest first, any other within [MERGE_PX] of a kept one dropped. */
    private fun merged(list: List<Triple<Float, Float, Float>>): ArrayList<Triple<Float, Float, Float>> {
        val kept = ArrayList<Triple<Float, Float, Float>>()
        for (s in list.sortedByDescending { it.first }) {
            if (kept.all { hypot(s.second - it.second, s.third - it.third) > MERGE_PX }) kept += s
        }
        return kept
    }

    companion object {
        private const val K = BallCheck.CROP
        private const val STRIDE = 64
        private const val BLOCK = 16
        /**
         * A block counts as changed in and out at this much (0-255). On the 18 labelled
         * deliveries the ball's own spot always passed (its 10th percentile 93-167), at 28
         * tiles a frame of the whole picture's 220 (2026-12-11).
         */
        const val MOTION_MIN = 40
        /** Spots kept for the solver; it decides which are the ball. */
        private const val MIN_P = 0.5f
        private const val MERGE_PX = 14f
        private const val REFINE = 2

        /**
         * Tile centres across [lo]..[hi] (normalised, null = the whole side) of a side [size]
         * pixels long: every [STRIDE], the last tile flush with the far end, each tile's
         * corner on a [BLOCK] boundary so its motion is read from whole blocks.
         *
         * The tiles stand on the whole picture's grid ([STRIDE] from its edge, as the prototype's
         * whole-picture scan), not the area's: the corridor drifts a few pixels over a clip, and
         * tiles that moved with it saw a ball from other places, gave other spots and, on the
         * 12-03 night clip's 28.5 s ball, another path that the 3D fit refused (2026-12-18).
         */
        internal fun steps(lo: Float?, hi: Float?, size: Int): List<Int> {
            val first = (((lo ?: 0f) * size).toInt() / STRIDE * STRIDE).coerceIn(0, size - K)
            // (less a hair: 0.6f * 720 is 432.00002, which must not round up a whole block)
            val end = (Math.ceil(((hi ?: 1f) * size).toDouble() / BLOCK - 1e-3).toInt() * BLOCK).coerceIn(first + K, size)
            val out = ArrayList<Int>()
            var x0 = first
            while (x0 + K <= end) {
                out += x0 + K / 2
                x0 += STRIDE
            }
            if (out.last() != end - K / 2) out += end - K / 2
            return out
        }
    }
}
