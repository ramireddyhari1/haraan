package com.haraan.app.vision

import com.haraan.app.camera.deliveryCorridor
import kotlin.math.abs

/**
 * THE BALL, FRAME BY FRAME — the one copy of it.
 *
 * The live camera screen and [DeliveryChain] (the clip screen and the tracking scoreboard)
 * each used to carry their own version of this: when the corridor is rebuilt, when a flight
 * is done, whether it came at the stumps, whether a later flight replaces the one called. A
 * fix measured on the scoreboard then had to be copied into the live screen by hand, and
 * twice the copies had drifted apart. Both now step the ball through here, so the board
 * scores what the live screen does.
 *
 * What stays with each caller is what genuinely differs: the live screen's heat and cadence
 * rules and its drawing, the chain's 3D fit of what is called.
 *
 * Not thread-safe; called on the one analysis thread, like the tracker it wraps.
 */
class BallStep(
    val tracker: OpenCvBallTracker,
    /**
     * After a call, keep the tracker running (the live screen: a stray few points must not
     * end the clip's looking) — or start it afresh for the next ball (a clip, an Auto segment).
     */
    private val keepLooking: Boolean,
) {
    /** The corridor the ball is searched in: left, top, right, bottom, towards x, towards y. */
    var corridor: FloatArray? = null
        private set
    private var lastCorridorMs = Long.MIN_VALUE / 2

    /** The ball's width at full resolution, per sighting: see [BallSizer]. */
    private val sizer = BallSizer()

    /** Every frame's candidates, for choosing the delivery from the whole flight ([WholeFlightFit]). */
    private val candidates = WholeFlightFit.Buffer()

    /** What the whole-flight choice made of the last call, for the log; null when it is off. */
    var lastPick: WholeFlightFit.Pick? = null
        private set

    /** [track] with the ball's measured widths attached. Safe from any thread. */
    fun sized(track: List<BallSighting>): List<BallSighting> = sizer.sized(track)

    /** The flight called and still held, while [keepLooking]; a fresh tracker holds nothing. */
    var called: List<BallSighting>? = null
        private set

    /** The last few flights called, whatever became of them: [lookBack] must not find them again. */
    private class Lately(val track: List<BallSighting>, var refused: Boolean = false)

    private val lately = ArrayDeque<Lately>()
    private var lookedBackMs = Long.MIN_VALUE / 2

    /** Whether the tracker, catching up, is calling the very flight that was called a moment ago. */
    private fun calledAlready(flight: List<BallSighting>): Boolean = lately.any { l ->
        val at = l.track.associateBy { it.timestampMs }
        flight.count { p -> at[p.timestampMs]?.let { abs(it.x - p.x) < SAME_FW && abs(it.y - p.y) < SAME_FW } == true } >= flight.size * SAME_FLIGHT_SHARE
    }

    /** Flights [lookBack] came up with, for the log. */
    var foundLate = 0
        private set

    private fun remember(flight: List<BallSighting>) {
        lately.addLast(Lately(flight))
        while (lately.size > LATELY_KEPT) lately.removeFirst()
    }

    /**
     * Whether [path] is one of [lately], or a good piece of it. The rest of a real ball is still that
     * ball, however little of it was called; a scrap that only began on the ball, or too little of
     * it to be believed ([nextBall]'s refused), is not.
     */
    private fun known(path: List<BallSighting>, lock: WicketLock, aspect: Float): Boolean = lately.any { l ->
        val was = l.track
        val at = was.associateBy { it.timestampMs }
        val shared = path.count { p -> at[p.timestampMs]?.let { abs(it.x - p.x) < SAME_FW && abs(it.y - p.y) < SAME_FW } == true }
        // Followed on past the batter and refused for that: its clean first part has not been judged yet.
        val cleanPiece = l.refused && path.size <= was.size * CLEAN_PIECE_SHARE
        shared * 2 >= path.size && !cleanPiece || shared >= KNOWN_POINTS && !l.refused && (WholeFlightFit.ballLike(was, lock, aspect) || AutoCall.jerk(was) <= AutoCall.UNEVEN)
    }

    /** A few times a second: is there a ball in what was seen that the tracker never followed? */
    private fun lookBack(nowMs: Long, lock: WicketLock, aspect: Float): List<BallSighting>? {
        if (!WholeFlightFit.enabled || corridor == null || nowMs - lookedBackMs < LOOK_BACK_EVERY_MS || inFlight(nowMs)) return null
        lookedBackMs = nowMs
        val held = called
        val seen = candidates.window(maxOf(nowMs - WholeFlightFit.FIND_WINDOW_MS, held?.lastOrNull()?.timestampMs?.plus(1) ?: 0L), nowMs)
        val found = runCatching { WholeFlightFit.find(seen, lock, aspect, nowMs) { known(it, lock, aspect) } }.getOrNull() ?: return null
        if (held != null && found.size < held.size) return null
        foundLate++
        remember(found)
        seenAround = candidates.window(found.first().timestampMs - FlightLead.MAX_LEAD_MS, nowMs)
        if (keepLooking) called = found
        return found
    }

    /** What one frame came to. [called] is set only on the frame a flight is called or replaced. */
    class Result(
        val sighting: BallSighting?,
        val called: List<BallSighting>?,
        /** A finished flight that never came at the stumps was let go, and the tracker restarted. */
        val strayDropped: Boolean,
    )

    /** A fresh ball: the tracker restarted, nothing called. The corridor is kept. */
    /**
     * [flight] again, now that the ball is over: a call can come while it is still in the air (the
     * track broke off for a moment), with a fifth of a second of it — and a speed from that little is
     * 15 % out (2026-12-24). The whole flight chosen from everything seen since, when it is longer.
     */
    fun whole(flight: List<BallSighting>, lock: WicketLock?, aspect: Float): List<BallSighting> {
        if (!WholeFlightFit.enabled || lock == null || flight.size < 2) return flight
        val from = flight.first().timestampMs - WholeFlightFit.LEAD_MS
        val seen = synchronized(this) { candidates.window(from, flight.last().timestampMs + WHOLE_AFTER_MS) }
        val all = runCatching { WholeFlightFit.pick(seen, flight, lock, aspect) }.getOrNull()?.track?.let { WholeFlightFit.withoutArm(it, aspect) } ?: return flight
        // The same ball: it holds the time already called.
        return all.takeIf { it.size > flight.size && it.first().timestampMs <= flight.last().timestampMs && it.last().timestampMs >= flight.first().timestampMs } ?: flight
    }

    /**
     * As [reset], when the camera has not stopped: see [OpenCvBallTracker.nextBall]. [refused] when
     * what was called last was judged not to be a ball: more of it may yet be.
     */
    @Synchronized
    fun nextBall(refused: Boolean = false) {
        if (refused) lately.lastOrNull()?.refused = true
        tracker.nextBall()
        called = null
    }

    @Synchronized // The screen asks for this while the camera thread may be mid-frame.
    fun reset() {
        tracker.reset()
        called = null
    }

    /**
     * What the detector saw around the last call, for following the ball back to the hand
     * ([FlightLead]). A copy, safe from any thread.
     */
    @Volatile
    var seenAround: List<WholeFlightFit.FrameCands> = emptyList()
        private set

    /** Setup or Adjust put the stumps somewhere new: look there from the next frame, not in up to a second. */
    fun stumpsPlaced() {
        lastCorridorMs = Long.MIN_VALUE / 2
    }

    /**
     * Re-derived until there is one, then once a second; from the steadied stumps when there
     * are any, which outlive the live lock the bowler's run-up knocks out. A lock flickering
     * for a moment keeps the corridor it had — dropping it would restart the tracker, perhaps
     * mid-delivery. Only no lock at all goes back to the whole frame. With neither good enough,
     * [early] ([SteadyWicket.early]) still says where to look.
     */
    @Synchronized
    fun refreshCorridor(
        steady: WicketLock?,
        live: WicketLock?,
        camera: CameraIntrinsics?,
        uprightWidthPx: Int,
        aspect: Float,
        nowMs: Long,
        early: WicketLock? = null,
    ) {
        if (corridor != null && nowMs - lastCorridorMs < CORRIDOR_REFRESH_MS) return
        lastCorridorMs = nowMs
        val c = deliveryCorridor(steady ?: live, camera, uprightWidthPx, aspect)
            ?: deliveryCorridor(early, camera, uprightWidthPx, aspect, minHeldFrames = 0)
        if (c != null) {
            /*
             * A NEW BOX STARTS THE TRACKER AGAIN, so it is only given one that is really elsewhere.
             * The box is snapped to a grid, and stumps standing on a grid line flicked it one step
             * back and forth: each flick threw away the picture the ball is found against, and the
             * ball with it. One step is noise; and no box is changed under a ball in the air.
             */
            val held = corridor
            if (held != null && (inFlight(nowMs) || held.indices.all { abs(held[it] - c[it]) < CORRIDOR_NOISE })) return
            corridor = c
            tracker.setCorridor(c[0], c[1], c[2], c[3], Point2(c[4].toDouble(), c[5].toDouble()))
        } else if (live == null && steady == null && early == null) {
            corridor = null
            tracker.setCorridor(null, null, null, null, null)
        }
    }

    /**
     * One frame. With no stumps lock the ball is tracked but nothing is called: "done" and
     * "came at the stumps" both need to know where the stumps are.
     */
    @Synchronized
    fun frame(
        luma: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int,
        rotationDegrees: Int,
        timestampMs: Long,
        lock: WicketLock?,
        aspect: Float,
    ): Result {
        val sighting = tracker.onFrame(luma, width, height, rowStride, rotationDegrees, timestampMs)
        runCatching { sizer.frame(luma, width, height, rowStride, rotationDegrees, timestampMs, sighting, tracker.lastCandidates) }
        // A frame that never reached the candidate step is kept as an empty frame.
        val fresh = tracker.lastCandidatesMs == timestampMs
        candidates.add(timestampMs, if (fresh) tracker.lastCandidates else emptyList(), if (fresh) tracker.lastCandidateAreas else IntArray(0))
        lock ?: return Result(sighting, null, false)

        // Asked on every frame, sighting or not: going quiet IS the signal. A flight a newer
        // track replaced before it went quiet counts as finished now.
        val replaced = tracker.takeFinished()?.takeIf { fin ->
            FlightEnd.check(fin, fin.last().timestampMs + FlightEnd.QUIET_MS, aspect, lock) != null
        }
        val flight = replaced ?: tracker.track()
        if (replaced == null && FlightEnd.check(flight, timestampMs, aspect, lock) == null) {
            return Result(sighting, lookBack(timestampMs, lock, aspect)?.let(sizer::sized), false)
        }

        // Done, but never came at the stumps: someone walking about, not a delivery. A called
        // ball keeps its trail; a stray afterwards just cannot replace it.
        if (!FlightEnd.travelsToward(flight, lock, aspect)) {
            val drop = replaced == null && called == null
            if (drop) tracker.reset()
            return Result(sighting, null, drop)
        }

        /*
         * A CALL IS NOT THE END OF LOOKING. A person walking past the stumps can make a short
         * "ball" of a swinging hand that is called; a real ball a moment later must still be
         * able to take over. A LATER, separate flight at least as long replaces the call —
         * the same flight running on past its bounce does not.
         */
        val held = called
        // Chosen only when it can be called: the live screen asks every quiet frame after a call.
        val mayCall = held == null || (flight.isNotEmpty() && held.isNotEmpty() && flight.first().timestampMs > held.last().timestampMs)
        val chosen = if (WholeFlightFit.enabled && mayCall && flight.isNotEmpty()) {
            runCatching {
                WholeFlightFit.pick(candidates.window(flight.first().timestampMs - WholeFlightFit.LEAD_MS, timestampMs), flight, lock, aspect)
            }.getOrNull()?.also { lastPick = it }?.track?.let { WholeFlightFit.withoutArm(it, aspect) } ?: flight
        } else {
            flight
        }
        val newly = when {
            held == null -> chosen
            flight.isNotEmpty() && held.isNotEmpty() &&
                flight.first().timestampMs > held.last().timestampMs &&
                chosen.size >= maxOf(held.size, SUPERSEDE_MIN_POINTS) -> chosen
            else -> null
        } ?: return Result(sighting, lookBack(timestampMs, lock, aspect)?.let(sizer::sized), false)
        if (held == null && keepLooking && calledAlready(newly)) {
            tracker.nextBall()
            return Result(sighting, null, false)
        }
        remember(newly)

        seenAround = candidates.window(newly.first().timestampMs - FlightLead.MAX_LEAD_MS, timestampMs)
        if (keepLooking) {
            called = newly
        } else if (replaced == null) {
            // A fresh start for the next ball, as an Auto segment does.
            reset()
        }
        return Result(sighting, sizer.sized(newly), false)
    }

    /** A track with a sighting this recent: a ball may be in the air. */
    private fun inFlight(nowMs: Long): Boolean =
        tracker.track().let { it.size >= IN_FLIGHT_POINTS && nowMs - it.last().timestampMs < IN_FLIGHT_MS }

    companion object {
        /** One step of the corridor's 0.02 grid, and a hair. */
        private const val CORRIDOR_NOISE = 0.021f
        private const val IN_FLIGHT_POINTS = 4
        private const val IN_FLIGHT_MS = 300L
        private const val WHOLE_AFTER_MS = 900L
        private const val LOOK_BACK_EVERY_MS = 200L
        private const val LATELY_KEPT = 6
        private const val KNOWN_POINTS = 3
        private const val CLEAN_PIECE_SHARE = 0.7
        private const val SAME_FLIGHT_SHARE = 0.8
        private const val SAME_FW = 0.008f

        const val CORRIDOR_REFRESH_MS = 1_000L

        /** A later flight needs at least this many points to replace one already called. */
        const val SUPERSEDE_MIN_POINTS = 5
    }
}
