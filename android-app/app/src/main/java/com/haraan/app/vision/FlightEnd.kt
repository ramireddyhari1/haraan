package com.haraan.app.vision

import kotlin.math.hypot

/**
 * WHEN IS THE BALL DONE?
 *
 * The delivery's numbers used to be worked out when the CLIP ended — which is whenever the
 * scorer got round to tapping the result, or the ten-second cap, whichever came first. The
 * ball itself is finished in about a second, so the person at the camera stood there for
 * up to nine more waiting for an answer the phone already had.
 *
 * This decides from the track alone, on the analysis thread, frame by frame. It never
 * looks at the scorer, because the scorer is the slow part.
 *
 * WHAT COUNTS AS DONE, and why each rule is there:
 *
 *  - A real flight first. [MIN_FLIGHT_POINTS] sightings in one run that between them cross
 *    [MIN_FLIGHT_EXTENT_FW] of the picture. A few frames of a bowler's hand are not a
 *    delivery, and calling one would print a result for a ball not yet bowled.
 *
 *  - Then the ball going quiet. [QUIET_MS] with no new sighting: hit the pad, went behind
 *    the batter, reached the keeper. Longer than the tracker's own coast so a single missed
 *    frame mid-flight does not end the delivery half way.
 *
 *  - Sooner when the last sighting is AT the wicket — it has nowhere left to go. Only
 *    meaningful with a lock, and only the quiet gap is shortened; a ball still being seen
 *    is never cut off, because the frames after the bounce are what turn and the LBW
 *    projection are measured from.
 *
 *  - And a ceiling: a run longer than [MAX_FLIGHT_MS] is no longer the delivery — it is the
 *    ball after the bat, or a fielder throwing it in. A ball at 60 km/h covers the pitch in
 *    about 1.2 s.
 *
 * Pure Kotlin, no clock of its own: [nowMs] is the camera's frame timestamp, the same clock
 * the sightings carry.
 */
object FlightEnd {

    enum class Reason {
        /** No sighting for [QUIET_MS] after a real flight. */
        BALL_GONE,

        /** Last seen at the stumps, and quiet for [AT_WICKET_QUIET_MS]. */
        AT_WICKET,

        /** The run outlasted any delivery. */
        TOO_LONG,
    }

    const val MIN_FLIGHT_POINTS = 5
    const val MIN_FLIGHT_EXTENT_FW = 0.08
    const val QUIET_MS = 300L
    const val AT_WICKET_QUIET_MS = 120L
    const val MAX_FLIGHT_MS = 1_600L

    /** "At the wicket" is within this many stump-widths of the base, or [MIN_AT_WICKET_FW]. */
    const val AT_WICKET_SPANS = 1.5
    const val MIN_AT_WICKET_FW = 0.03

    /**
     * Whether the delivery in [track] is over as of [nowMs], and why — or null to keep
     * watching.
     *
     * @param frameAspect upright width over height, so x and y are one unit.
     * @param wicket any lock at all, stone or stumps: this asks WHERE the wicket is, not how
     *   big, so a stone answers it as well as three stumps do.
     */
    fun check(
        track: List<BallSighting>,
        nowMs: Long,
        frameAspect: Float,
        wicket: WicketLock? = null,
    ): Reason? {
        val run = TrailGeometry.runs(track).lastOrNull() ?: return null
        if (run.size < MIN_FLIGHT_POINTS) return null

        val first = BallPath.flatten(run.first(), frameAspect)
        val last = BallPath.flatten(run.last(), frameAspect)
        if (hypot(last.x - first.x, last.y - first.y) < MIN_FLIGHT_EXTENT_FW) return null

        if (run.last().timestampMs - run.first().timestampMs >= MAX_FLIGHT_MS) return Reason.TOO_LONG

        val quiet = nowMs - run.last().timestampMs
        if (wicket != null && quiet >= AT_WICKET_QUIET_MS && atWicket(last, wicket, frameAspect)) {
            return Reason.AT_WICKET
        }
        if (quiet >= QUIET_MS) return Reason.BALL_GONE
        return null
    }

    /**
     * DID ANYTHING HERE TRAVEL TOWARDS THE STUMPS?
     *
     * Every delivery, filmed from either end, heads for the striker's wicket. Somebody
     * walking about at the far end, a hand going up, a ball tossed back to the bowler — all
     * of them made "flights" that went quiet like a ball does, were called, and drew a long
     * trail and a "the wicket is behind the ball" verdict over the picture. Asked of every
     * run, not just the last: a ball the bat sends back the way it came is still a delivery
     * before it.
     *
     * Towards means the gap to the wicket's base closed by at least [MIN_APPROACH] of the
     * distance the run covered: a fall at the far end or a throw across the pitch covers
     * plenty of picture without getting much nearer.
     *
     * A BALL THE BATTER HITS IS JUDGED BY HOW IT CAME, NOT WHERE HE SENT IT. Tracked through
     * the bat as one run it ends as far from the stumps as the bowler's hand was (net06, net08:
     * some sixty clean points let go as "somebody walking about"). So a run that came to the
     * stumps counts by its way in, asked more of than a whole run: most of that movement must
     * be towards them, or a throw passing in front would do.
     */
    fun travelsToward(track: List<BallSighting>, wicket: WicketLock, frameAspect: Float): Boolean {
        val base = BallPath.flatten(wicket.base, frameAspect)
        return TrailGeometry.runs(track).any { run ->
            if (run.size < MIN_FLIGHT_POINTS) return@any false
            val first = BallPath.flatten(run.first(), frameAspect)
            val last = BallPath.flatten(run.last(), frameAspect)
            val covered = hypot(last.x - first.x, last.y - first.y)
            val closed = hypot(first.x - base.x, first.y - base.y) - hypot(last.x - base.x, last.y - base.y)
            (covered >= MIN_FLIGHT_EXTENT_FW && closed >= covered * MIN_APPROACH) || hitAwayAt(run, wicket.base, frameAspect) != null
        }
    }

    /**
     * Where in [run] the batter met the ball: the index of its nearest point to the stumps' foot,
     * when it came in to them and ended well away again; null for a run that was not hit away.
     * [FlightTrim] cuts there too, so the speed is the bowler's and not the bat's.
     */
    fun hitAwayAt(run: List<BallSighting>, stumps: Point2, frameAspect: Float): Int? {
        val base = BallPath.flatten(stumps, frameAspect)
        val at = run.map { BallPath.flatten(it, frameAspect) }
        val gaps = at.map { hypot(it.x - base.x, it.y - base.y) }
        val nearest = gaps.indices.minByOrNull { gaps[it] } ?: return null
        if (nearest + 1 < MIN_FLIGHT_POINTS || gaps[nearest] > HIT_REACH_FW) return null
        if (gaps.last() - gaps[nearest] < MIN_HIT_AWAY_FW) return null
        val covered = hypot(at[nearest].x - at[0].x, at[nearest].y - at[0].y)
        return nearest.takeIf { covered >= MIN_FLIGHT_EXTENT_FW && gaps[0] - gaps[nearest] >= covered * MIN_HIT_APPROACH }
    }

    /** Share of a run's movement that has to be towards the wicket for it to be a delivery. */
    const val MIN_APPROACH = 0.35

    /** The same for a ball hit away, over its way in: a real one comes almost straight at them. */
    const val MIN_HIT_APPROACH = 0.7

    /** A ball is met with the bat up to about this far from the stumps' foot, frame widths. */
    const val HIT_REACH_FW = 0.08

    /** ...and ends at least this much further off than it came: past the stumps or onto the pads is nearer. */
    const val MIN_HIT_AWAY_FW = 0.15

    private fun atWicket(ball: BallPath.Flat, wicket: WicketLock, aspect: Float): Boolean {
        val base = BallPath.flatten(wicket.base, aspect)
        val reach = maxOf(wicket.span * AT_WICKET_SPANS, MIN_AT_WICKET_FW)
        return hypot(ball.x - base.x, ball.y - base.y) <= reach
    }
}
