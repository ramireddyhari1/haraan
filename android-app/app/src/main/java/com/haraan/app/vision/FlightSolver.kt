package com.haraan.app.vision

import kotlin.math.hypot

/**
 * ONE PATH FOR THE WHOLE DELIVERY, CHOSEN BY PHYSICS (step 1 of the AI-first tracker, 2026-12-11).
 *
 * The frame-by-frame tracker decides one frame at a time and can never take a decision back:
 * a bat beside the ball takes the track, a dark gap ends it, one ball becomes two. Here every
 * ball spot the AI saw in every frame of the delivery ([FlightScan]) is weighed at once, and
 * the single path through them that best fits a ball in flight is kept:
 *
 *  - steps of a plausible speed (no standing lights, no jumps across the picture);
 *  - each step continues the one before it, the tolerance growing with speed;
 *  - ONE bounce: one sharp change of direction anywhere along the path;
 *  - missed frames bridged (up to [MAX_GAP_MS]) at a cost, so a dark stretch does not end it;
 *  - every point worth its AI confidence, so a long, sure path beats a short noisy one;
 *  - and it must be a DELIVERY ([isDelivery]): toward the batter's stumps, ending near them,
 *    lasting as long as a ball takes down a pitch — not a ball thrown back or rolled by.
 *
 * A Viterbi search over pairs of points (the state is the last step and whether the bounce is
 * used): exact for this score. Ported from scripts/flight-scan/solve.py, where on 18 hand-labelled
 * night deliveries it tracked 17 (97% of the ball found, 98% of points right) and invented no
 * delivery in 8 stretches with none; [FlightSolverTest] holds it to that prototype's answers.
 *
 * Units: pixels of the upright picture the detector works in ([BallCheck.FRAME_WIDTH] wide),
 * and the camera's milliseconds. The constants were set at 60 fps; time-based where it matters.
 */
object FlightSolver {

    /** One ball the AI saw: [x], [y] upright pixels, [p] its confidence. */
    data class Spot(val tMs: Double, val x: Float, val y: Float, val p: Float)

    /**
     * The best path through [spots] that is a delivery toward [target] (the batter's stumps'
     * foot, upright pixels; null skips the delivery test), or empty. [frameMs]: the clip's frame.
     */
    fun solve(spots: List<Spot>, target: Point2?, frameMs: Double): List<Spot> {
        if (spots.size < MIN_POINTS) return emptyList()
        // Frames by their index in the clip; the best few spots of each.
        val t0 = spots.minOf { it.tMs }
        val byFrame = spots.groupBy { Math.round((it.tMs - t0) / frameMs).toInt() }
            .mapValues { (_, v) -> v.sortedByDescending { it.p }.take(PER_FRAME) }
        val frames = byFrame.keys.sorted()
        val maxGap = maxOf(1, Math.round(MAX_GAP_MS / frameMs).toInt())
        val perFrame60 = frameMs / FRAME_60_MS

        class Key(val i: Spot, val j: Spot, val bounced: Boolean) {
            override fun equals(other: Any?) = other is Key && other.i === i && other.j === j && other.bounced == bounced
            override fun hashCode() = (System.identityHashCode(i) * 31 + System.identityHashCode(j)) * 2 + if (bounced) 1 else 0
        }
        class Best(val score: Double, val back: Key?)

        val best = HashMap<Key, Best>()
        val byEnd = HashMap<Spot, MutableList<Key>>()
        fun push(key: Key, score: Double, back: Key?) {
            val old = best[key]
            if (old == null || score > old.score) {
                if (old == null) byEnd.getOrPut(key.j) { ArrayList() }.add(key)
                best[key] = Best(score, back)
            }
        }
        val frameOf = HashMap<Spot, Int>()
        for ((f, list) in byFrame) for (s in list) frameOf[s] = f

        for (f in frames) {
            for (k in byFrame.getValue(f)) {
                for (g in 1..maxGap) {
                    val earlier = byFrame[f - g] ?: continue
                    // Speeds in pixels per 60 fps frame, as the constants are.
                    val g60 = g * perFrame60
                    for (j in earlier) {
                        val d = hypot((k.x - j.x).toDouble(), (k.y - j.y).toDouble()) / g60
                        if (d < VMIN || d > VMAX) continue
                        val stepCost = GAP_COST * (g - 1)
                        push(Key(j, k, false), worth(j) + worth(k) - stepCost, null)
                        for (prev in byEnd[j].orEmpty().toList()) {
                            val s = best.getValue(prev).score
                            val gi = (frameOf.getValue(j) - frameOf.getValue(prev.i)) * perFrame60
                            val vx = (j.x - prev.i.x) / gi
                            val vy = (j.y - prev.i.y) / gi
                            val ex = j.x + vx * g60 - k.x
                            val ey = j.y + vy * g60 - k.y
                            val err = hypot(ex, ey)
                            val tol = TOL_BASE + TOL_SPEED * hypot(vx, vy) * g60
                            val r = err / tol
                            if (r <= HARD) {
                                push(Key(j, k, prev.bounced), s + worth(k) - stepCost - SMOOTH * r * r, prev)
                            } else if (!prev.bounced && r <= BOUNCE_HARD) {
                                push(Key(j, k, true), s + worth(k) - stepCost - BOUNCE_COST, prev)
                            }
                        }
                    }
                }
            }
        }
        for ((key, _) in best.entries.sortedByDescending { it.value.score }) {
            val path = ArrayList<Spot>()
            var cur: Key? = key
            while (cur != null) {
                path.add(cur.j)
                val back = best.getValue(cur).back
                if (back == null) path.add(cur.i)
                cur = back
            }
            path.reverse()
            val travel = hypot((path.last().x - path.first().x).toDouble(), (path.last().y - path.first().y).toDouble())
            if (path.size >= MIN_POINTS && travel >= MIN_TRAVEL && isDelivery(path, target)) return path
        }
        return emptyList()
    }

    /**
     * A DELIVERY, NOT ANY BALL. In the nets balls are thrown back, rolled and held all the time;
     * a delivery comes from the bowler's end toward the batter's stumps: it rises above them in
     * the picture somewhere, moves down toward them, ends near them, and lasts as long as a ball
     * takes to cover a pitch.
     */
    fun isDelivery(path: List<Spot>, target: Point2?): Boolean {
        if (target == null) return true
        val s = path.first()
        val e = path.last()
        val lasted = e.tMs - s.tMs
        return lasted >= MIN_FLIGHT_MS &&
            path.minOf { it.y } < target.y - ABOVE_STUMPS &&
            e.y - s.y >= MIN_DROP &&
            hypot(e.x - target.x, e.y - target.y) <= END_NEAR_STUMPS
    }

    private fun worth(s: Spot) = s.p - WORTH_OFF

    private const val FRAME_60_MS = 1000.0 / 60.0
    const val MAX_GAP_MS = 4 * FRAME_60_MS
    private const val VMIN = 0.3
    private const val VMAX = 70.0
    private const val PER_FRAME = 12
    private const val GAP_COST = 0.3
    private const val TOL_BASE = 14.0
    private const val TOL_SPEED = 0.15
    private const val HARD = 3.0
    private const val BOUNCE_HARD = 9.0
    private const val BOUNCE_COST = 1.0
    private const val SMOOTH = 0.15
    private const val WORTH_OFF = 0.4
    const val MIN_POINTS = 8
    private const val MIN_TRAVEL = 40.0
    private const val MIN_FLIGHT_MS = 400.0
    private const val MIN_DROP = 30.0
    private const val END_NEAR_STUMPS = 180.0
    private const val ABOVE_STUMPS = 20.0
}
