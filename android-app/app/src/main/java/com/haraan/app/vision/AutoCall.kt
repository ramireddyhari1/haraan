package com.haraan.app.vision

/**
 * AUTO: IS WHAT WAS CALLED A BALL, AND WHICH BALL IS IT?
 *
 * With nobody scoring, the phone films all the time, and between two balls people walk, a batter
 * bends for the ball, a train goes past. Anything heading for the stumps for a quarter of a second
 * was called and shown. One minute of a net with ten balls, played to the live screen on a phone
 * (2026-12-24), gave six false results, and one of them took the place of a ball still being read.
 *
 * The live screen and the session bench both decide here.
 */
object AutoCall {

    /**
     * Whether a called [track] is a delivery. [flight] is its 3D fit, null when it fits no ball
     * bowled down the pitch; [judged] is whether there was a measured ground to fit it on. Without
     * one nothing can be said against it.
     */
    fun isDelivery(track: List<BallSighting>, flight: Flight3d?, judged: Boolean): Boolean = when {
        !judged -> true
        slidesAcross(track, if (flight == null) FLAT_SHARE_UNFITTED else FLAT_SHARE) -> false
        // Only ever went up the picture: the bowler's arm on its way over.
        !comesDown(track) -> false
        // A long clean track the fit refused is still most likely the ball (a full toss, a hit): shown as seen.
        // But it goes away from the phone, so it gets smaller: a ball thrown back to the bowler does not.
        flight == null -> track.size >= UNFITTED_MIN_POINTS && (shrink(track) ?: SHRINKS) >= SHRINKS && jerk(track) <= JERKY
        // "Pitched" at the bowler's own feet, on a jerky line or without getting smaller: his arm, or a head going by.
        flight.bounceY > SHORTEST_PITCH_M && (jerk(track) > UNEVEN || (shrink(track) ?: SHRINKS) < SHRINKS) -> false
        // All over the place, however long: bits of batter and net joined up.
        jerk(track) > JERKY -> false
        // A scrap that does not move evenly; less is forgiven one that does not get smaller either.
        track.size <= SCRAP_POINTS && jerk(track) > (if ((shrink(track) ?: SHRINKS) < SHRINKS) UNEVEN else SCRAP_JERKY) -> false
        // First seen already at the batter: his own arm or bat, not something bowled to him.
        flight.at(flight.firstSeenMs).y < FIRST_SEEN_MIN_M -> false
        else -> {
            // Out of a hand: neither along the ground nor over everybody's head.
            val z = flight.at(flight.firstSeenMs).z
            z in RELEASE_MIN_M..RELEASE_MAX_M || flight.at(flight.firstSeenMs).y < Flight3d.releaseY - LATE_SEEN_M
        }
    }

    /** Filmed from behind the bowler a ball falls from the hand to the pitch: some part of [track] has to. */
    private fun comesDown(track: List<BallSighting>): Boolean {
        var top = Float.MAX_VALUE
        return track.any { top = minOf(top, it.y); it.y - top >= COMES_DOWN_FH }
    }

    /** How many times bigger [track] was in its first third than in its last; null when its size was not measured. */
    internal fun shrink(track: List<BallSighting>): Double? {
        if (track.size < 4 || track.any { it.areaPx <= 0 }) return null
        val k = maxOf(2, track.size / 3)
        return track.take(k).sumOf { it.areaPx } / track.takeLast(k).sumOf { it.areaPx }.toDouble()
    }

    /**
     * How unevenly [track] moves on its way in, as a share of its own step: a ball 0.02 to 0.46,
     * an arm, a head or specks joined up 0.32 to 0.9. Its first half only: the bat sends it anywhere.
     */
    internal fun jerk(track: List<BallSighting>): Double {
        val t = track.take(((track.size + 1) / 2).coerceAtLeast(5))
        if (t.size < 3) return 0.0
        fun d(x: Double, y: Double) = kotlin.math.hypot(x, y * FRAME_H_OVER_W)
        val step = (1 until t.size).sumOf { d((t[it].x - t[it - 1].x).toDouble(), (t[it].y - t[it - 1].y).toDouble()) } / (t.size - 1)
        val off = (1 until t.size - 1).sumOf { i ->
            d(t[i].x - (t[i - 1].x + t[i + 1].x) / 2.0, t[i].y - (t[i - 1].y + t[i + 1].y) / 2.0)
        } / (t.size - 2)
        return if (step <= 0.0) 0.0 else off / step
    }

    /**
     * Something going straight across the picture: a train behind the ground gave a false ball in
     * most runs of the same clip, once with a speed (2026-12-24). A ball bowled away from the
     * phone is always rising or falling in the picture; this keeps one height for most of its way.
     */
    internal fun slidesAcross(track: List<BallSighting>, share: Float = FLAT_SHARE): Boolean = slide(track, share) != null

    /** The height in the picture [track] slid across at, when at least [share] of it did. */
    private fun slide(track: List<BallSighting>, share: Float): Float? {
        var best = 0
        var height = 0f
        for (i in track.indices) {
            var lo = track[i].y
            var hi = lo
            for (j in i until track.size) {
                lo = minOf(lo, track[j].y)
                hi = maxOf(hi, track[j].y)
                if (hi - lo > FLAT_HEIGHT) break
                if (kotlin.math.abs(track[j].x - track[i].x) >= FLAT_TRAVEL && j - i + 1 > best) {
                    best = j - i + 1
                    height = (lo + hi) / 2
                }
            }
        }
        return height.takeIf { best > 0 && best >= track.size * share }
    }

    /**
     * WHAT WAS JUDGED NOT A BALL, so that nothing shows it after all. A segment that ran out in the
     * very moment a piece of the train was refused showed its path and 51 km/h all the same (2026-12-26).
     */
    class Refused {
        private val seen = ArrayDeque<Pair<Long, Int>>()

        @Synchronized
        fun add(track: List<BallSighting>) {
            seen.addLast((track.firstOrNull() ?: return).timestampMs to track.size)
            while (seen.size > REFUSED_KEPT) seen.removeFirst()
        }

        /** The same track, or a shorter piece of it. One seen for longer since is judged afresh. */
        @Synchronized
        operator fun contains(track: List<BallSighting>): Boolean {
            val first = track.firstOrNull() ?: return false
            return seen.any { it.first == first.timestampMs && track.size <= it.second }
        }
    }

    /**
     * WHAT IS GOING PAST BEHIND THE GROUND. A train takes a quarter of a minute, and each piece of
     * it is a new track: most slide flat and are refused, but one joined on to a leaf or an arm
     * bends enough to pass for a ball (user, 2026-12-26). Once something has slid across, less of
     * the same line is enough to know the next piece by.
     */
    class Passing {
        private val seen = ArrayDeque<Pair<Long, Float>>()

        /** Whether [track] is more of what has just gone past. Tells it about the track as well. */
        fun isMoreOfIt(track: List<BallSighting>): Boolean {
            val at = track.lastOrNull()?.timestampMs ?: return false
            seen.removeAll { at - it.first > PASSING_MS || it.first > at }
            val part = slide(track, FLAT_SHARE_PASSING)
            val more = part != null && seen.any { kotlin.math.abs(it.second - part) <= SAME_LINE }
            val whole = slide(track, FLAT_SHARE)
            if (whole != null || more) seen.addLast(at to (whole ?: part!!))
            return more
        }

        fun clear() = seen.clear()
    }

    /**
     * Whether [next] takes the place of [held], the ball already being read. Only a better look at
     * the SAME ball does: it starts almost at once after, fits as well, and has more to it. What
     * comes later is somebody walking after the ball.
     */
    fun replaces(held: List<BallSighting>, heldFlight: Flight3d?, next: List<BallSighting>, nextFlight: Flight3d?): Boolean {
        if (held.isEmpty()) return true
        if (next.isEmpty()) return false
        if (next.first().timestampMs - held.last().timestampMs > SAME_BALL_MS) return false
        if (nextFlight == null) return heldFlight == null && next.size > held.size
        return heldFlight == null || next.size > held.size
    }

    /** One line for the log: the ground a ball was measured on, and the stumps it came from. */
    fun describeGround(lock: WicketLock?, near: BowlersEnd?, camera: CameraIntrinsics?, widthPx: Int, aspect: Float): String {
        if (lock == null || camera == null || widthPx <= 0 || aspect <= 0f) return "no ground"
        val g = PitchGround.best(lock, camera, widthPx, (widthPx / aspect).toInt(), bowlersEnd = near)
        val a = lock.anchor
        return "far %.4f,%.4f wide %.4f, near %s, ".format(a.base.x, a.base.y, a.span(aspect), near?.let { "%.3f,%.3f wide %.4f".format(it.base.x, it.base.y, it.spanFw) } ?: "none") +
            (g?.let { "%.2f m up, %.1f m away (%s)".format(it.heightM, it.stumpsDistanceM, it.via) } ?: "no ground")
    }

    /** One line for the log: what was seen, and what the fit made of it. */
    fun describe(track: List<BallSighting>, flight: Flight3d?): String {
        val a = track.first()
        val b = track.last()
        return "%d pts over %d ms, %.2f,%.2f to %.2f,%.2f, ".format(track.size, b.timestampMs - a.timestampMs, a.x, a.y, b.x, b.y) +
            (flight?.let { f -> f.at(f.firstSeenMs).let { "%.0f km/h (%.0f average), first at %.1f m, %.1f high, pitched %.1f m".format(f.shownKmh ?: f.speedKmh, f.groundKmh, it.y, it.z, f.bounceY) } } ?: "no 3D flight") +
            track.joinToString(" ", " [", "]") { "%.3f,%.3f".format(it.x, it.y) }
    }

    /** With no fit, fewer points than this are a scrap: the false ones had 5 to 11. */
    const val UNFITTED_MIN_POINTS = 12
    /*
     * From every clean video there is (2026-12-26: 7 night-net, 2 turf, 1 day-net; 37 balls, 15 false
     * results, at 30 and 60 frames a second). Balls shrank 1.46 times or more, save under floodlights
     * so bright they bloomed; what was thrown back grew.
     */
    internal const val SHRINKS = 1.45
    private const val JERKY = 0.5
    internal const val UNEVEN = 0.3
    private const val SCRAP_JERKY = 0.4
    private const val SCRAP_POINTS = 12
    /** Further from the batter's stumps than this a ball pitches only out of a hand that lost it. */
    private const val SHORTEST_PITCH_M = 11.5
    private const val FRAME_H_OVER_W = 16.0 / 9.0
    private const val COMES_DOWN_FH = 0.02f
    private const val FLAT_HEIGHT = 0.018f
    private const val FLAT_TRAVEL = 0.07f
    private const val FLAT_SHARE = 0.6f
    /** Nothing says it is a ball, and a good part of it went straight across: the train, joined on to something else. */
    private const val FLAT_SHARE_UNFITTED = 0.35f
    private const val FLAT_SHARE_PASSING = 0.35f
    /** How long after one piece the next may still be the same train. */
    private const val PASSING_MS = 6_000L
    private const val REFUSED_KEPT = 8
    private const val SAME_LINE = 0.015f
    private const val FIRST_SEEN_MIN_M = 4.0
    private const val RELEASE_MIN_M = 0.4
    private const val RELEASE_MAX_M = 3.6
    /** First seen this far down the pitch from the hand, its height says nothing about the hand. */
    private const val LATE_SEEN_M = 5.0
    /** A bowler's arm called first, and then the ball out of it, are this close. */
    private const val SAME_BALL_MS = 700L
}
