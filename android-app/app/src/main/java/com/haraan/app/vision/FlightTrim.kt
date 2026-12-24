package com.haraan.app.vision

import kotlin.math.abs
import kotlin.math.hypot

/**
 * THE END OF A FLIGHT FILMED FROM BEHIND THE BOWLER IS WHERE THE TRACK IS LEAST SURE.
 *
 * Going away from the lens the ball only slows in the picture and keeps its way across it;
 * off the pitch it rises, to the batter's chest at most. At the far end it is
 * a few pixels against the batter, the bat and the pads, and on a 120 fps net clip
 * (2026-10-11) several tracks ended on one of them — a step five times the ball's speed, a
 * jump back up the picture — and the 3D fit, which trusts every point, read those deliveries
 * at 111 and 124 km/h with the rest near 70. The track is cut at the first step a receding
 * ball cannot make; everything before it is kept as measured.
 */
object FlightTrim {
    /** [run] with both ends cut to the ball itself: see [withoutTail] and [withoutLead]. */
    fun receding(run: List<BallSighting>, frameAspect: Float, stumps: Point2? = null): List<BallSighting> =
        withoutLead(withoutTail(run, frameAspect, stumps), frameAspect)

    /**
     * A TRACK THAT BEGAN ON SOMETHING ELSE. At 30 fps a flight is some fifteen points, and one or
     * two that are not the ball at its start turn the speed right round: net09 joined three points
     * of the bowler's arm to the ball and read 32 km/h for a ball 60 and 120 fps put at 89; net04
     * began on the ball's own ghost, where it had been a frame before (what a frame difference
     * leaves behind), and read 132 for 108.
     *
     * Coming down to the pitch the picture path is one smooth curve, so the six points that follow
     * say where the ball was before them. The start is cut after the last point that is off that
     * curve by a good part of a step — when the points before it are off it too: one stray
     * point in a good flight is no reason to lose its start. Never judged across the bounce, where
     * the path really does kink.
     */
    private fun withoutLead(run: List<BallSighting>, frameAspect: Float): List<BallSighting> {
        val a = if (frameAspect > 0f) frameAspect.toDouble() else 1.0
        val lowest = run.indices.maxByOrNull { run[it].y } ?: return run
        // Alone off the curve, with good points before it: passed over, and not used to judge those.
        val stray = HashSet<Int>()
        for (i in minOf(run.size / 2, lowest - LEAD_POINTS) downTo 0) {
            val next = (i + 1..lowest).filter { it !in stray }.take(LEAD_POINTS).map { run[it] }
            if (next.size < LEAD_POINTS) continue
            if (next.zipWithNext().any { (p, q) -> q.y <= p.y }) continue
            val t0 = next.first().timestampMs
            val ts = DoubleArray(LEAD_POINTS) { (next[it].timestampMs - t0) / 1000.0 }
            val xs = DoubleArray(LEAD_POINTS) { next[it].x.toDouble() }
            val ys = DoubleArray(LEAD_POINTS) { next[it].y / a }
            fun offCurve(p: BallSighting): Boolean {
                val t = (p.timestampMs - t0) / 1000.0
                val x = WholeFlightFit.predict(ts, xs, t)
                val y = WholeFlightFit.predict(ts, ys, t)
                return hypot(p.x - x, p.y / a - y) > maxOf(LEAD_OFF_FW, hypot(x - xs[0], y - ys[0]) * LEAD_OFF_STEPS)
            }
            if (!offCurve(run[i])) continue
            if ((maxOf(0, i - 2) until i).all { offCurve(run[it]) }) return run.subList(i + 1, run.size)
            stray += i
        }
        return run
    }

    private fun withoutTail(run: List<BallSighting>, frameAspect: Float, stumps: Point2?): List<BallSighting> {
        if (run.size <= MIN_KEPT) return run
        // Hit away: what follows the bat is not the delivery. At 60 fps (net08) three points of the
        // hit stayed in, and the fit read 129 km/h for a ball the other rates put near 100.
        if (stumps != null) {
            FlightEnd.hitAwayAt(run, stumps, frameAspect)?.takeIf { it + 1 >= MIN_KEPT }
                ?.let { return withoutTail(run.subList(0, it + 1), frameAspect, stumps) }
        }
        val a = if (frameAspect > 0f) frameAspect.toDouble() else 1.0
        // The way across the picture the flight set out, from its first half.
        val half = run.subList(0, run.size / 2)
        val across = half.last().x - half.first().x
        val speeds = ArrayList<Double>()
        // Sideways only, frame widths per ms: see the veer test below.
        val sideways = ArrayList<Double>()
        var lowest = run.first().y
        /*
         * AT THE STUMPS THE DELIVERY IS OVER. Once the ball has come down to the batter's
         * stumps, what is seen after it and well away from them — off to a side, or far up
         * the picture — is the bat, the pads or the batter: on a net clip the track ran on
         * to x 0.89, high up, and the fit read a 67 km/h ball as 43. Cut there.
         */
        var reachedStumps = false
        // The track's own spacing between sightings, for judging a gap at the stumps.
        val usualGap = run.zipWithNext { p, q -> q.timestampMs - p.timestampMs }.sorted().let { it[it.size / 2] }.coerceAtLeast(1L)
        for (i in 1 until run.size) {
            val p = run[i - 1]
            val q = run[i]
            val dt = (q.timestampMs - p.timestampMs).coerceAtLeast(1L).toDouble()
            val step = hypot((q.x - p.x).toDouble(), (q.y - p.y) / a)
            val speed = step / dt
            /*
             * A BALL LOST FOR LONG IS NOT THE NEXT THING SEEN. On a 120 fps net clip (net01) the
             * ball came down the picture for 450 ms, was lost for 125 ms well wide of the
             * stumps, and the track carried on with something sliding sideways at one height —
             * a batter or the net — and the fit read the whole thing as a ball travelling away
             * from the batter, so the delivery was never shown. The gap rule at the stumps
             * below never applied: the ball never got near them. Lost for [MAX_GAP_SPACINGS]
             * of the track's own spacings and at least [MIN_LONG_GAP_MS], the flight ends.
             */
            val lost = q.timestampMs - p.timestampMs
            if (i >= MIN_KEPT && lost > maxOf(usualGap * MAX_GAP_SPACINGS, MIN_LONG_GAP_MS)) return run.subList(0, i)
            if (i >= MIN_KEPT && speeds.size >= RECENT) {
                val recent = speeds.takeLast(RECENT).sorted()[RECENT / 2]
                val tooFast = speed > recent * MAX_SPEEDUP + SPEED_SLACK_PER_MS
                val turnedBack = abs(across) > TURN_MIN_ACROSS && (q.x - p.x) * across < 0 && abs(q.x - p.x) > TURN_MIN_STEP
                val roseTooFar = lowest - q.y > MAX_RISE
                /*
                 * A FAR BALL DOES NOT LEAP SIDEWAYS. At 30 fps (net01, 2026-10-30) ten clean
                 * points came down to the stumps, then after 100 ms the track jumped 0.043 across
                 * and back up — the batter — slower overall than [MAX_SPEEDUP] allows and no
                 * higher than a bounce may rise, so it stayed, and the fit refused the whole
                 * delivery. Its sideways speed was five times the ball's own. A turn off the
                 * pitch bends the way across by degrees, never a leap of [SIDE_JUMP] in a step.
                 */
                val dx = abs(q.x - p.x).toDouble()
                val recentSide = sideways.takeLast(RECENT).sorted()[RECENT / 2]
                /*
                 * LOST, THEN SEEN WELL ACROSS. At 30 fps (net06, net10) the ball was lost for two
                 * to five frames off the pitch and the track went on along the batter, at twice the
                 * ball's sideways speed: too slow for the test above, far too fast for a ball that
                 * only slows in the picture. After a gap less is asked.
                 */
                val afterGap = lost >= SIDE_GAP_MS && lost * 2 > usualGap * 3
                val veered = dx > SIDE_JUMP && dx / dt > recentSide * (if (afterGap) SIDE_SPEEDUP_AFTER_GAP else SIDE_SPEEDUP)
                if (tooFast || turnedBack || roseTooFar || veered) return run.subList(0, i)
            }
            if (stumps != null) {
                /*
                 * ...AND A BALL AT THE STUMPS DOES NOT VANISH AND COME BACK. A 4K yorker
                 * (IMG_6056) was followed frame by frame to the stumps' foot, lost for eight
                 * frames, and picked up again on the pads a stump's width away — close enough
                 * to pass the side and height checks below — and the fit read 102 km/h as 55.
                 */
                val gap = q.timestampMs - p.timestampMs
                if (reachedStumps && i >= MIN_KEPT && gap > maxOf(usualGap * MAX_GAP_AT_STUMPS, MIN_GAP_AT_STUMPS_MS)) {
                    return run.subList(0, i)
                }
                if (reachedStumps && i >= MIN_KEPT &&
                    (abs(q.x - stumps.x) > AWAY_FROM_STUMPS_ACROSS || stumps.y - q.y > AWAY_FROM_STUMPS_UP)
                ) {
                    return run.subList(0, i)
                }
                if (abs(q.x - stumps.x) <= NEAR_STUMPS_ACROSS && abs(q.y - stumps.y) <= NEAR_STUMPS_DOWN) reachedStumps = true
            }
            speeds += speed
            sideways += abs(q.x - p.x) / dt
            if (q.y > lowest) lowest = q.y
        }
        return run
    }

    /** Never cut below this many points: the start of a flight is its best-measured part. */
    const val MIN_KEPT = 6
    private const val RECENT = 5
    private const val MAX_SPEEDUP = 2.5
    /** Frame widths per ms: a still far ball's pixel jitter, so a crawl is not "too fast". */
    private const val SPEED_SLACK_PER_MS = 0.00015
    private const val TURN_MIN_ACROSS = 0.03f
    private const val TURN_MIN_STEP = 0.008f
    /*
     * Frame heights a ball may rise off the far pitch. This was a far stump's height (0.035)
     * and cut the rise of a ball that bounced over the stumps to the batter's chest (0.05 on
     * a 4K net clip) — the fit then drew it hitting. Two and a half stump-heights now; a ball
     * coming back at the camera rises far more and is still cut.
     */
    private const val MAX_RISE = 0.09f

    /** Within this of the stumps' foot (frame widths across, frame heights down) the ball has arrived. */
    private const val NEAR_STUMPS_ACROSS = 0.06
    private const val NEAR_STUMPS_DOWN = 0.03

    /** After arriving, this far off to a side, or this far up the picture, is not the ball. */
    private const val AWAY_FROM_STUMPS_ACROSS = 0.09
    private const val AWAY_FROM_STUMPS_UP = 0.08

    /** A late step this far across (frame widths), at this many times the ball's sideways speed, is not the ball. */
    private const val SIDE_JUMP = 0.03
    private const val SIDE_SPEEDUP = 3.0

    /** The same after the ball was unseen for this long and at least half as long again as usual. */
    private const val SIDE_SPEEDUP_AFTER_GAP = 1.9
    private const val SIDE_GAP_MS = 60L

    /** The start is judged against this many points after it... */
    private const val LEAD_POINTS = 6

    /** ...and is off their curve by more than this, frame widths, and this share of the way to it. */
    private const val LEAD_OFF_FW = 0.02
    /** Ghosts and the arm came out a whole step off or more (net01, net04, net09), a true start half at worst. */
    private const val LEAD_OFF_STEPS = 0.7

    /** Anywhere in the flight, a gap this many times the track's usual spacing (and at least this long) ends it. */
    private const val MAX_GAP_SPACINGS = 12L
    private const val MIN_LONG_GAP_MS = 100L

    /** After arriving, a gap this many times the track's usual spacing (and at least this long) ends it. */
    private const val MAX_GAP_AT_STUMPS = 4L
    private const val MIN_GAP_AT_STUMPS_MS = 50L
}
