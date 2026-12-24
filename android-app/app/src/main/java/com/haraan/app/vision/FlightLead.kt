package com.haraan.app.vision

import kotlin.math.hypot
import kotlin.math.max

/**
 * THE START OF THE FLIGHT, AS SEEN.
 *
 * The 3D fit uses the sightings near the bounce, and the drawn path was run back from there to
 * the hand by the fit alone. For a fast ball that guess is a few frames long. For a slow one it
 * was up to 0.4 s of guessing: on the session of 2026-12-22 eight of thirty-two trails began
 * with a curled hook beside the real ball, which had been in plain view for a third of a second.
 *
 * So the ball is followed back from the fit's first sighting through everything the detector
 * saw before it: each earlier frame's candidate nearest to where the flight says it was, while
 * there is one on the curve. The hand is not on the curve, so it ends there. For drawing only —
 * the speed and the length still come from the fit.
 */
object FlightLead {

    /** The ball before [seen] starts, earliest first; empty when nothing before it is on its curve. */
    fun before(seen: List<BallSighting>, earlier: List<WholeFlightFit.FrameCands>, aspect: Float): List<BallSighting> {
        if (seen.size < MIN_SEEN) return emptyList()
        val a = if (aspect > 0f) aspect.toDouble() else 1.0
        val begin = seen.first().timestampMs
        val path = ArrayDeque(seen.take(CURVE_POINTS))
        val found = ArrayDeque<BallSighting>()
        for (frame in earlier.filter { it.ms < begin && it.ms >= begin - MAX_LEAD_MS }.sortedByDescending { it.ms }) {
            val head = path.first()
            if (head.timestampMs - frame.ms > MAX_GAP_MS) break
            val near = path.take(CURVE_POINTS)
            val ts = DoubleArray(near.size) { (near[it].timestampMs - head.timestampMs) / 1000.0 }
            val t = (frame.ms - head.timestampMs) / 1000.0
            val x = WholeFlightFit.predict(ts, DoubleArray(near.size) { near[it].x.toDouble() }, t)
            val y = WholeFlightFit.predict(ts, DoubleArray(near.size) { near[it].y / a }, t)
            val gate = max(GATE_FW, hypot(x - head.x, y - head.y / a) * GATE_STEPS)
            val c = frame.cands.minByOrNull { hypot(it.x - x, it.y / a - y) } ?: continue
            if (hypot(c.x - x, c.y / a - y) > gate) continue
            val s = BallSighting(frame.ms, c.x.toFloat(), c.y.toFloat(), 1f, c.areaPx)
            path.addFirst(s)
            found.addFirst(s)
        }
        // One or two specks on the curve are chance, not the ball.
        return if (found.size >= MIN_FOUND) found.toList() else emptyList()
    }

    private const val MIN_SEEN = 4
    private const val MIN_FOUND = 3
    /** The curve is judged from this many points next to the frame looked at. */
    private const val CURVE_POINTS = 6
    /** A slow ball is in the air a second and a half; the fit has the last [QuadSpeed.MAX_LOOKBACK_MS]. */
    const val MAX_LEAD_MS = 1_200L
    /** Unseen for longer than this, what comes before is not joined on. */
    private const val MAX_GAP_MS = 140L
    /** How far off the curve, frame widths, and as a share of the step to it. */
    private const val GATE_FW = 0.012
    private const val GATE_STEPS = 0.35
}
