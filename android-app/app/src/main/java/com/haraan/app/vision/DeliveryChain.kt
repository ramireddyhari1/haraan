package com.haraan.app.vision

import com.haraan.app.camera.deliveryCorridor

/**
 * A flight the chain called: the track as the tracker held it, the stumps it was measured
 * from, and what the 3D fit made of it. [flight] and [path] are null when the fit refused it
 * — the clip screen drops those; the scoreboard counts them.
 */
class CalledDelivery(
    val calledMs: Long,
    val track: List<BallSighting>,
    val lock: WicketLock,
    val flight: Flight3d?,
    val path: ArPath?,
)

/**
 * THE PER-FRAME CHAIN OF A FILMED CLIP, with no decoder and no Android in it: colour stump
 * detection → the batter's end only → the wicket tracker and its steadied lock → the delivery
 * corridor → the ball tracker → each delivery called as the camera calls it and fitted in 3D
 * through the ground both sets of stumps give.
 *
 * [ClipDeliveryAnalyzer] feeds it decoded frames on a phone; the tracking scoreboard feeds it
 * the same frames from raw streams on a desk. One chain, so a score is a score of what ships.
 * The stumps and ball steps themselves are [WicketStep] and [BallStep], which the live camera
 * screen runs too.
 *
 * Frames are the camera's analysis frame: sideways 1280x720 luma and a 640x360 Cb plane.
 */
class DeliveryChain(
    /** Full-resolution measurements of the far stumps' span, when the caller makes them. */
    private val farSpans: () -> Collection<Double> = { emptyList() },
    private val log: (String) -> Unit = {},
    /** Look for the batter's stumps where the bowler's say ([FarWicketSearch]). Off only to compare on the bench. */
    private val predictFar: Boolean = true,
    /** The ball tracker's analysis detail ([OpenCvBallTracker.setDetail]); the live screen asks 1.5. */
    ballDetail: Double = 1.0,
    /** A fresh ball tracker after each call, as the clip screen does; the live screen keeps looking. */
    private val resetAfterCall: Boolean = true,
    /** The ball bowled, for its drag in the 3D fit; null fits a steady pace. */
    private val ballType: BallDrag? = null,
    /** The phone's own lens, as the live screen reads it from Camera2; null assumes one. */
    focalFw: Double? = null,
    /** The phone's attitude from gravity, as the live screen has it; null solves without. */
    private val tilt: DeviceTilt.Reading? = null,
    /** Let the trained detector vet the ball ([OpenCvBallTracker.useBallCheck]): recorded videos only. */
    ballCheck: Boolean = false,
) {
    val aspect = ClipFrames.UPRIGHT_W.toFloat() / ClipFrames.UPRIGHT_H

    private val stumps = ColourStumpDetector()
    private val wickets = WicketTracker()
    private val ball = OpenCvBallTracker().also { it.setDetail(ballDetail); it.useBallCheck = ballCheck }
    private val ballStep = BallStep(ball, keepLooking = !resetAfterCall)
    private val camera = focalFw?.let { CameraIntrinsics(it, "lens calibration") } ?: CameraIntrinsics(ASSUMED_FOCAL_FW, "assumed", assumed = true)
    private val still = FrameMotion(0f, 0f, 1f, 0f, 30, 32)
    private val nearEnd = BowlersEndFilter()
    private val steadyLock = SteadyWicket()
    private val farSearch = FarWicketSearch(ASSUMED_FOCAL_FW)
    private var lock: WicketLock? = null
    private var lastStumpsMs = Long.MIN_VALUE / 2
    private var stumpsChecks = 0
    private var movesSeen = 0

    /** The bowler's stumps' feet, once seen. */
    var bowlersEnd: BowlersEnd? = null
        private set

    /** Where to measure the far stumps at full size: base x, base y, span (frame widths). */
    @Volatile
    var farStumpsAt: DoubleArray? = null
        private set

    /** Nanoseconds spent on stumps and on the ball, for the timing log. */
    var stumpsNs = 0L
        private set
    var ballNs = 0L
        private set

    /** The stumps deliveries are measured from: the steadied lock, else this frame's. */
    val measuringLock: WicketLock? get() = steadyLock.value() ?: lock ?: steadyLock.early()
    val stumpsFound: Boolean get() = steadyLock.value() != null

    /**
     * The ball tracker started afresh — what the live screen does each time a ball is armed,
     * for the bench's live-screen comparison. The stumps and the corridor are kept.
     */
    fun rearm() = ballStep.reset()

    /** The last ball done with and the camera still running, as Auto does between two balls. */
    fun nextBall(refused: Boolean = false) = ballStep.nextBall(refused)

    /** Debug trace: the stumps lock in a line — where, what kind, and why. */
    internal fun stumpsLine(): String {
        val d = wickets.diagnostics()
        val l = lock
        return "stumps ${l?.let { "%.3f,%.3f %s %s".format(it.anchor.base.x, it.anchor.base.y, it.kind, it.state) } ?: "none"} note=${d.note}"
    }

    /** Bench hook: the ball tracker's per-frame candidates and tracks ([OpenCvBallTracker.debug]). */
    internal var ballDebug: ((String) -> Unit)?
        get() = ball.debug
        set(value) { ball.debug = value }

    /** A warm-up frame: the stumps alone, every one, before the ball is looked for. */
    fun warm(y: ByteArray, u: ByteArray, ts: Long) {
        deflicker(y, u)
        feedStumps(y, u, ts)
    }

    /** Floodlight bands out of this frame before the stumps or the ball see it ([FrameDeflicker]). */
    private val flicker = FrameDeflicker()

    /** Frames whose floodlight bands were taken out, for the scoreboard. */
    val deflickeredFrames: Int get() = flicker.corrected

    private fun deflicker(y: ByteArray, u: ByteArray) {
        if (!OpenCvBallTracker.nightHandling) return
        val cw = ClipFrames.SENSOR_W / 2
        flicker.process(y, ClipFrames.SENSOR_W, ClipFrames.SENSOR_H, ClipFrames.SENSOR_W, u, cw, ClipFrames.SENSOR_H / 2, cw, 1)
    }

    /** Bench hook: both sets of stumps put where a hand would in Setup, as the live screen's Done does. */
    internal fun placeStumps(anchor: WicketAnchor, near: BowlersEnd?) {
        bowlersEnd = near
        wickets.placeManually(anchor, aspect)
        lock = wickets.lock()
        steadyLock.clear()
        steadyLock.add(lock, 0L)
        ballStep.stumpsPlaced()
    }

    /** Whether the stumps are held well enough to build the corridor the ball is searched in. */
    fun readyToTrack(): Boolean = deliveryCorridor(steadyLock.value() ?: lock, camera, ClipFrames.UPRIGHT_W, aspect) != null

    /** One analysed frame. Returns the deliveries called on it (usually none, at most two). */
    fun frame(y: ByteArray, u: ByteArray, ts: Long): List<CalledDelivery> {
        deflicker(y, u)
        // Stumps thirty a second until confirmed, then ten a second. Stumps do not move:
        // every frame of a 120 fps clip was a fifth of the whole wait.
        if (ts - lastStumpsMs >= if (lock?.state == WicketTrackState.CONFIRMED) STUMPS_EVERY_MS else STUMPS_SEARCH_EVERY_MS) {
            lastStumpsMs = ts
            feedStumps(y, u, ts)
        }
        ballStep.refreshCorridor(steadyLock.value(), lock, camera, ClipFrames.UPRIGHT_W, aspect, ts, steadyLock.early())
        val t0 = System.nanoTime()
        // Stumps hidden long enough for the lock to lapse are still where they were.
        val l = lock ?: measuringLock
        val step = ballStep.frame(y, ClipFrames.SENSOR_W, ClipFrames.SENSOR_H, ClipFrames.SENSOR_W, 90, ts, l, aspect)
        ballNs += System.nanoTime() - t0
        val track = step.called ?: return emptyList()
        // Measured from the steadied stumps, not this frame's: see [SteadyWicket].
        return listOfNotNull(call(track, (steadyLock.value() ?: l!!).withFarSpan(), ts))
    }

    /** A flight still in the air when the clip ends, called as it stands. */
    fun finish(): CalledDelivery? {
        val l = measuringLock ?: return null
        val tail = ball.track()
        if (tail.size < FlightEnd.MIN_FLIGHT_POINTS) return null
        return call(tail, l.withFarSpan(), tail.last().timestampMs)
    }

    /**
     * A delivery the AI found on its own ([FlightSolver] on a stretch the tracker never called),
     * fitted as the tracker's would be against the stumps held now. Null without stumps or when
     * the track is too short.
     */
    fun callTrack(track: List<BallSighting>): CalledDelivery? {
        val l = measuringLock ?: return null
        if (track.size < FlightEnd.MIN_FLIGHT_POINTS) return null
        return call(track, l.withFarSpan(), track.last().timestampMs)
    }

    /** [called] fitted again with [track] in place of the tracker's — the AI's whole flight ([FlightSolver]). */
    fun refit(called: CalledDelivery, track: List<BallSighting>): CalledDelivery? = call(track, called.lock, called.calledMs)

    /** The ball tracker's own rejection counts, for the scoreboard. */
    fun ballDiagnostics() = ball.diagnostics()

    /** This frame's stumps lock and the corridor the ball is searched in, for the scoreboard. */
    val currentLock: WicketLock? get() = lock
    val currentCorridor: FloatArray? get() = ballStep.corridor

    /**
     * Bench: what the ball DETECTOR proposed on frame [ts], before any tracking — empty when
     * that frame never reached the candidate step. Detector recall is scored from this.
     */
    fun ballCandidatesAt(ts: Long): List<Point2> = if (ball.lastCandidatesMs == ts) ball.lastCandidates else emptyList()

    /** The ball tracker's current track, for the scoreboard. */
    fun ballTrack(): List<BallSighting> = ball.track()

    /** A ball the tracker holds but has not confirmed, coming down the picture: first, last ms, points. */
    fun ballTentative(): Triple<Long, Long, Int>? = ball.descendingTentative()

    fun release() {
        stumps.release()
        ball.release()
    }

    private fun feedStumps(y: ByteArray, u: ByteArray, ts: Long) {
        val t0 = System.nanoTime()
        stumpsChecks++
        val seen = stumps.detectCandidates(
            y, ClipFrames.SENSOR_W, ClipFrames.SENSOR_H, ClipFrames.SENSOR_W, 90, u, ClipFrames.SENSOR_W / 2, 1,
            focus = wickets.focus(),
            allowSearch = searchAllowed(lock, bowlersEnd != null, stumpsChecks),
        )
        val step = WicketStep.feed(
            seen, camera, bowlersEnd, nearEnd, farSearch, wickets, steadyLock,
            y, ClipFrames.SENSOR_W, ClipFrames.SENSOR_H, ClipFrames.SENSOR_W, 90,
            still, aspect, ts, predictFar,
        )
        lock = step.lock
        bowlersEnd = step.bowlersEnd
        /*
         * THE PHONE WAS MOVED, AND NOTHING CARRIED THE LOCK. This chain measures no camera motion
         * (the live screen does), so a lock coasting unseen stayed at its old place, and while it
         * coasted the stumps were not searched for: net09, seconds after a pan, was lost whole.
         */
        if (steadyLock.moves != movesSeen) {
            movesSeen = steadyLock.moves
            if (lock?.state == WicketTrackState.TEMPORARILY_LOST && lock?.source != WicketLockSource.MANUAL) {
                wickets.reset()
                farSearch.reset()
                lock = null
            }
        }
        steadyLock.value()?.takeIf { it.isMeasurable }?.let { l ->
            farStumpsAt = doubleArrayOf(l.anchor.base.x, l.anchor.base.y, l.anchor.span(aspect).toDouble())
        }
        stumpsNs += System.nanoTime() - t0
    }

    /** Bench only: move / rescale the bowler's stumps before the ground is solved, to measure how much the speed leans on them. */
    internal var nearShiftFw = 0.0
    internal var nearSpanScale = 1.0
    /** Bench only: the batter's stumps' span rescaled, and the track's last this-many ms dropped, before the fit. */
    internal var farSpanScale = 1.0
    internal var dropTailMs = 0L

    /** A called delivery, fitted in 3D through the ground the stumps give; null when too short. */
    private fun call(fullTrack: List<BallSighting>, fullLock: WicketLock, calledMs: Long): CalledDelivery? {
        val track = if (dropTailMs > 0 && fullTrack.isNotEmpty()) fullTrack.filter { it.timestampMs <= fullTrack.last().timestampMs - dropTailMs } else fullTrack
        val lock = if (farSpanScale == 1.0) fullLock else fullLock.anchor.let { a ->
            val mx = (a.baseLeft.x + a.baseRight.x) / 2
            fullLock.copy(anchor = a.copy(baseLeft = Point2(mx + (a.baseLeft.x - mx) * farSpanScale, a.baseLeft.y), baseRight = Point2(mx + (a.baseRight.x - mx) * farSpanScale, a.baseRight.y)))
        }
        if (track.size < FlightEnd.MIN_FLIGHT_POINTS) return null
        val near = bowlersEnd?.let { b -> if (nearShiftFw == 0.0 && nearSpanScale == 1.0) b else b.copy(base = Point2(b.base.x + nearShiftFw, b.base.y), spanFw = b.spanFw * nearSpanScale) }
        val ground = PitchGround.best(lock, camera, ClipFrames.UPRIGHT_W, ClipFrames.UPRIGHT_H, tilt = tilt, bowlersEnd = near)
            ?.pitchCamera(ClipFrames.UPRIGHT_W, ClipFrames.UPRIGHT_H)
        val m = ground?.let { FlightMetrics.of(track, aspect, quad = null, wicket = lock, ground = it, ball = ballType ?: BallDrag.LEATHER) }
        val f = m?.flight3d
        log(
            "called ${track.size} pts ${track.first().timestampMs}..${track.last().timestampMs}ms y ${"%.3f".format(track.first().y)}..${"%.3f".format(track.maxOf { it.y })} " +
                "lock=${"%.3f,%.3f".format(lock.anchor.base.x, lock.anchor.base.y)} near=${bowlersEnd?.base} " +
                "fit=${f?.let { "bounce %.2f across %.2f in %.1f° out=${it.hasOutLeg} hits=${it.hitsStumps} ground %.1f".format(it.bounceY, it.bounceX, Math.toDegrees(kotlin.math.atan2(it.inVx, -it.inVy)), it.groundKmh) }
                    ?: refusal(track, lock, ground)} " +
                "trimmed=${FlightTrim.receding(TrailGeometry.runs(track).lastOrNull().orEmpty(), aspect, lock.anchor.base).size} " +
                "atStumps=${FlightMetrics.reachedStumps(FlightTrim.receding(track, aspect, lock.anchor.base), lock, aspect)} span=${"%.4f".format(lock.anchor.span(aspect))} measurable=${lock.isMeasurable} " +
                // BENCH_TRACK (scoreboard only) prints every sighting, not just the last eight.
                (ballStep.lastPick?.let { "wf=seeds ${it.seeds} paths ${it.paths} replaced=${it.replaced} " } ?: "") +
                "tail=" + (if (System.getenv("BENCH_TRACK") != null) track else track.takeLast(8)).joinToString(";") { "%d,%.3f,%.3f,%d,%s".format(it.timestampMs, it.x, it.y, it.areaPx, it.diameterFw?.let { d -> "%.4f".format(d) } ?: "-") },
        )
        val path = if (f != null && ground != null) ArPath.fromFlight(f, ground, ArPath.leadOf(f, track, ballStep.seenAround, aspect))?.takeIf { !it.isEmpty } else null
        return CalledDelivery(calledMs, track, lock, f, path)
    }

    /** Why the 3D fit refused [track], as [FlightMetrics.of] would run it — for the log only. */
    private fun refusal(track: List<BallSighting>, lock: WicketLock, ground: PitchCamera?): String {
        ground ?: return "no ground"
        val run = FlightTrim.receding(TrailGeometry.runs(track).lastOrNull().orEmpty(), aspect, lock.anchor.base)
        return when (val r = QuadSpeed.fit(run, ground, null, aspect, FlightMetrics.reachedStumps(run, lock, aspect), ball = ballType)) {
            is QuadSpeed.FitResult.Refused -> r.reason
            is QuadSpeed.FitResult.Ok -> "fitted alone but not through FlightMetrics"
        }
    }

    /**
     * The lock with its span set to the full-resolution measurement — the median, once at
     * least [FAR_SPAN_MIN] frames gave one — about the same centre.
     */
    private fun WicketLock.withFarSpan(): WicketLock {
        val list = farSpans().toList()
        if (list.size < FAR_SPAN_MIN) return this
        val span = list.sorted()[list.size / 2]
        val now = anchor.span(aspect).toDouble()
        if (now <= 0.0) return this
        val k = span / now
        val c = anchor.base
        fun scaled(p: Point2) = Point2(c.x + (p.x - c.x) * k, c.y + (p.y - c.y) * k)
        log("far stumps %.5f -> %.5f from %d full-size frames".format(now, span, list.size))
        return copy(anchor = anchor.copy(baseLeft = scaled(anchor.baseLeft), baseRight = scaled(anchor.baseRight)))
    }

    companion object {
        /**
         * Whether a frame may search the whole picture for stumps, or only look where they are
         * held — the live camera's rule. The search is most of a 40 ms detection; a held place
         * is checked in a few. Searched until the lock is sure and the bowler's end has been
         * seen, and one call in four while the lock is lost.
         */
        private fun searchAllowed(lock: WicketLock?, nearEndSeen: Boolean, call: Int): Boolean = when {
            lock == null || !nearEndSeen -> true
            lock.source == WicketLockSource.MANUAL -> false
            lock.state == WicketTrackState.TENTATIVE -> true
            lock.state == WicketTrackState.TEMPORARILY_LOST -> call % 4 == 0
            else -> false
        }

        private const val STUMPS_EVERY_MS = 100L
        /** Stumps looked for this often until the lock is confirmed. */
        private const val STUMPS_SEARCH_EVERY_MS = 33L
        private const val ASSUMED_FOCAL_FW = 1.4
        private const val FAR_SPAN_MIN = 3
    }
}
