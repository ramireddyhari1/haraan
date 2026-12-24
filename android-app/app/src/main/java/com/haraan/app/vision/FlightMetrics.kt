package com.haraan.app.vision

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Where a number came from, carried with the number.
 *
 * The whole point of this type is that a reading cannot be displayed without saying what
 * it is. A screen that shows "132 km/h" and a screen that shows "132 km/h (estimated from
 * an uncalibrated image)" are different products, and only one of them is honest about a
 * pipeline that has never been checked against a speed gun.
 */
sealed interface MetricValue {

    /**
     * Observed, in the units stated, with no modelling in between.
     *
     * [caveat] is not an apology — it is the condition under which the number means what
     * it says. An image-plane speed is exactly measured and still changes with where the
     * camera stands, and a reader who does not know that will misread it.
     */
    data class Measured(
        val value: Double,
        val unit: String,
        val caveat: String? = null,
    ) : MetricValue

    /** Derived through something that can be wrong in a known way. [basis] says how. */
    data class Estimated(
        val value: Double,
        val unit: String,
        val basis: String,
    ) : MetricValue

    /** Not available, and [reason] says what would be needed to make it available. */
    data class Unavailable(val reason: String) : MetricValue
}

/**
 * What one delivery's track can honestly be said to show.
 *
 * READ THE UNITS. Much of this is in FRAME WIDTHS rather than metres, because for most of
 * what a phone sees a picture is all there is. What changed, and why several fields that
 * spent their whole life saying "needs pitch calibration" can now hold a number, is
 * [WicketTracker]: a CONFIRMED lock on three stumps is a known 0.2286 m across and a known
 * 0.711 m tall, sitting at a known place in the picture. That is a real scale in two
 * directions AT THE WICKET'S OWN DEPTH, and everything metric here that does not come from
 * a [PitchQuad] comes from that and says so.
 *
 * WHAT A WICKET LOCK STILL CANNOT DO, said plainly because the temptation is obvious. It
 * cannot see depth. A ball bowled straight down the pitch at a camera behind the bowler's
 * arm crosses almost no picture at all, and no amount of scale applied to almost no picture
 * produces a speed. [groundSpeed] is therefore available when the camera is SQUARE to the
 * flight and unavailable when it is not — which is a real condition about where somebody is
 * standing, not a hedge.
 *
 * Plain Kotlin, no OpenCV and no Android, so every line of it is provable at a desk.
 */
data class FlightMetrics(

    /**
     * How fast the ball is crossing the picture, in frame widths per second.
     *
     * A real measurement of a real thing, and not a speed in any sense a commentator means
     * — a ball bowled straight at the camera covers almost no picture at all. It is here
     * because it is the one speed this pipeline can state with no landmark at all, and
     * because it is genuinely useful for comparing two deliveries filmed from the same
     * position.
     */
    val imageSpeed: MetricValue,

    /**
     * Speed over the ground, in km/h.
     *
     * Two ways to get one. Measured: a measurable stumps lock AND a camera square enough
     * to the flight that the across-the-wicket scale is the right scale for the ball's
     * motion — see [FlightMetrics.SQUARE_ENOUGH_DEGREES]. Estimated: from behind the arm,
     * the pitch corners plus a found bounce — see [QuadSpeed].
     */
    val groundSpeed: MetricValue,

    /**
     * How far the flight bends away from a straight line, over the whole track.
     *
     * Measured, and meaningfully so: a straight path in three dimensions projects to a
     * straight line in a pinhole camera, so a bend in the picture is evidence of a bend in
     * the air rather than an artefact of the view. What it cannot do is say which KIND of
     * bend — swing, drift and a slice of perspective all read the same until the bounce
     * splits the flight in two.
     */
    val curve: MetricValue,

    /** Bend before the bounce. In metres once a wicket lock supplies a scale. */
    val swing: MetricValue,

    /** Bend after the bounce — seam or turn off the pitch. Metres with a lock. */
    val lateral: MetricValue,

    /**
     * How many degrees the ball changed direction at the bounce.
     *
     * What everybody means by spin, and a different measurement from [spin]: it is the
     * angle between the path into the bounce and the path out of it, which is visible in
     * the picture and needs no calibration at all. Straight lines in the world project to
     * straight lines in a camera, so a kink in the picture is a kink in the flight.
     */
    val turn: MetricValue,

    /** Revolutions. Never available; the detector sees a centroid, not a seam. */
    val spin: MetricValue,

    /** How far up the pitch it landed, in metres. Measured when calibrated. */
    val bounceLength: MetricValue,

    /** How far across, in metres. Estimated even when calibrated — see [Bounce.lineM]. */
    val bounceLine: MetricValue,

    /** The detector's own score for the newest sighting. Uncalibrated by construction. */
    val trackScore: MetricValue,

    /** The bounce itself, for drawing. Null when none was found. */
    val bounce: Bounce? = null,

    /**
     * Where the flight would have crossed the stump line.
     *
     * Its own type rather than a [MetricValue] because it is not one number: it is a
     * verdict, an error bar, and a list of the LBW questions this pipeline did not answer.
     * Flattening it into a metric row would lose the list, which is the part that keeps it
     * honest.
     */
    val lbw: LbwProjection = LbwProjector.project(emptyList(), null),

    /** The wicket the metric rows were scaled by, when one was used. For a readout. */
    val wicket: WicketLock? = null,

    /** The delivery in 3D, from the pitch corners, for the replay. Null without one. */
    val flight3d: Flight3d? = null,
) {
    companion object {

        /** Below this there is not enough of a path to say anything about its shape. */
        const val MIN_FOR_CURVE = 4

        /** Segments averaged for the speed readout — about a sixth of a second at 30fps. */
        const val SPEED_WINDOW = 5

        /**
         * How far the flight may run away from the stump line's own direction before the
         * across-the-wicket scale stops being the right scale for it.
         *
         * THE WHOLE ARGUMENT FOR THIS NUMBER. A stumps lock measures distance along the
         * line the three stumps stand on, and nowhere else. A ball travelling along that
         * same direction in the picture is moving in a plane the scale describes, and its
         * speed comes out right. A ball travelling at right angles to it is going up or
         * down the pitch, which is depth, which one camera cannot see — and at forty-five
         * degrees the reading is out by a factor of the cosine, silently.
         *
         * Thirty degrees keeps the geometric error under about fifteen percent. Past it the
         * reading is refused, because the failure is invisible: the number looks completely
         * reasonable while being half of what it should be.
         */
        const val SQUARE_ENOUGH_DEGREES = 30.0

        /**
         * When the ball was at the stumps — its lowest sighting inside their outline in the picture, at
         * any height up to the bails — or null when it never did. Seen from behind the bowler a
         * ball there is AT the stumps; one passing wide or over never enters the outline.
         */
        internal fun reachedStumps(run: List<BallSighting>, wicket: WicketLock?, frameAspect: Float): Double? {
            val lock = wicket?.takeIf { it.isMeasurable } ?: return null
            val base = lock.anchor.base
            val span = lock.anchor.span(frameAspect).toDouble()
            if (span <= 0) return null
            // Stumps 71 cm tall over a 23 cm span; picture y is in frame heights.
            val tall = span * STUMPS_TALL_OVER_WIDE * frameAspect
            // A ball clipping a stump has its centre a radius outside them (7 cm on a 23 cm
            // span), and the sighting a little more; a real 4K yorker into the off stump sat
            // 0.93 of a span from the middle.
            val ballMargin = span * 0.35
            val inside = run.filter { s ->
                kotlin.math.abs(s.x - base.x) <= span * 1.1 &&
                    s.y >= base.y - tall - ballMargin * frameAspect && s.y <= base.y + ballMargin * frameAspect
            }
            /*
             * The LOWEST of them in the picture, not the first. A ball dipping at the stumps
             * comes into their outline a metre or two short of the line, still in the air; it
             * is lowest on the screen where it meets them. On a 4K yorker the first sighting in
             * the outline put the line 80 ms early — a tenth off the speed.
             */
            val at = inside.maxByOrNull { it.y }
                ?: return arrivingAt(run, base, span, base.y - tall - ballMargin * frameAspect, base.y + ballMargin * frameAspect)
            /*
             * ...AND IT CAME DOWN TO THERE. A ball rising off a good length comes into the
             * outline from BELOW it in the picture, metres short of the line: pinned there, a
             * simulated 90 km/h delivery read 114. At the stumps the ball arrives from above,
             * coming down onto them, as a real 4K yorker did.
             */
            val before = run.getOrNull(run.indexOf(at) - 1) ?: return null
            if (before.y > at.y) return null
            /*
             * ...AND NOT BELOW THEIR FOOT. A ball on the stumps' line is on the ground they stand
             * in or above it; one lower in the picture is still in front of them. net08 was hit
             * back from there, and taken as an arrival it read 131 km/h for 103.
             */
            if (at.y > base.y) return null
            return at.timestampMs.toDouble()
        }

        /*
         * LOST A FRAME OR TWO SHORT OF THEM. A yellow tennis ball over yellow stumps, a ball
         * behind the batter's pads: the tracker loses it just before it gets there, and with
         * no arrival the far end of the flight is depth one camera cannot see — a full ball in
         * the bowling session of 2026-11-19 was lost three frames short and fitted as 48-60
         * km/h pitching mid-pitch, for ~67 pitching at the stumps. When its last sightings
         * come steadily down the picture onto the stumps' line, the moment it reaches their
         * top is carried forward from them — a few frames at most.
         *
         * ...OR ITS SIDE. A yorker can be lost already level with the stumps but a hair wide of
         * their outline, still closing in: under simulated floodlight flicker (2026-11-28) the 4K
         * yorker's last point was 0.4 px outside it, the arrival was missed, and the fit drifted
         * from 98 to 70 km/h pitching 4.6 m up. The arrival is the moment the steady motion takes
         * it inside the outline — down past the top AND across into the width — and never for a
         * ball moving away from the stumps across the picture.
         */
        private fun arrivingAt(run: List<BallSighting>, base: Point2, span: Double, topY: Double, bottomY: Double): Double? {
            if (run.size < ARRIVE_FIT_POINTS) return null
            /*
             * The last stretch of FLIGHT TIME, not the last few points: four points are 100 ms at
             * 30 fps but 25 ms at 120, too short to read a sideways speed from — the 120 fps
             * yorker's carry then landed far past the stumps and read 80 km/h for 98.
             */
            val lastTs = run.last().timestampMs
            val tail = run.takeLastWhile { lastTs - it.timestampMs <= ARRIVE_FIT_WINDOW_MS }
                .let { if (it.size >= ARRIVE_FIT_POINTS) it else run.takeLast(ARRIVE_FIT_POINTS) }
            // Coming steadily down the picture: never back up by more than a pixel's jitter, and down overall.
            if (tail.zipWithNext().any { (a, b) -> b.y < a.y - ARRIVE_Y_JITTER || b.timestampMs <= a.timestampMs }) return null
            if (tail.last().y <= tail.first().y) return null
            val t0 = tail.first().timestampMs.toDouble()
            fun slope(v: (BallSighting) -> Double): Pair<Double, Double> {
                val n = tail.size
                val mt = tail.sumOf { it.timestampMs - t0 } / n
                val mv = tail.sumOf(v) / n
                val k = tail.sumOf { (it.timestampMs - t0 - mt) * (v(it) - mv) } / tail.sumOf { (it.timestampMs - t0 - mt).let { d -> d * d } }
                return k to (mv - k * mt)
            }
            val (ky, cy) = slope { it.y.toDouble() }
            val (kx, cx) = slope { it.x.toDouble() }
            if (ky <= 0) return null
            val last = tail.last()
            val lastMs = (last.timestampMs - t0).toDouble()
            val half = span * 1.1
            // When it comes down past their top (now, if it already has).
            val downMs = if (last.y >= topY) lastMs else (topY - cy) / ky
            // When it comes across into their width (now, if it already is) — only if heading in.
            val off = last.x - base.x
            val acrossMs = when {
                kotlin.math.abs(off) <= half -> lastMs
                kx == 0.0 || (kx > 0) == (off > 0) -> return null
                // From the last REAL point at the fitted speed, not from the fitted line: at 30 fps
                // the line through four points already sat inside while the ball itself was still
                // 0.4 px out, and the arrival came out "in the past" and was refused (IMG_6056, dimmed).
                else -> lastMs + (base.x + kotlin.math.sign(off) * half - last.x) / kx
            }
            val atMs = maxOf(downMs, acrossMs)
            val ahead = atMs - lastMs
            if (ahead <= 0 || ahead > MAX_ARRIVE_AHEAD_MS) return null
            // ...and inside their outline when it gets there: not past their foot, not wide.
            if (ky * atMs + cy > bottomY) return null
            if (kotlin.math.abs(kx * atMs + cx - base.x) > half * 1.0001) return null
            return t0 + atMs
        }

        private const val ARRIVE_FIT_POINTS = 4
        /** The stretch of flight the arrival is carried from: about four frames at 30 fps. */
        private const val ARRIVE_FIT_WINDOW_MS = 100L
        /** A step back up the picture smaller than this is a sighting's jitter (about a pixel), not a rise. */
        private const val ARRIVE_Y_JITTER = 0.001f
        /** About three frames at 30 a second: past that it is a guess, not a carry. */
        private const val MAX_ARRIVE_AHEAD_MS = 110.0

        private const val STUMPS_TALL_OVER_WIDE = 0.711 / 0.2286

        /**
         * Everything measurable about [track], and the reason for everything that is not.
         *
         * @param frameAspect the analysed frame's width divided by its height. Needed
         *   because x is normalised against the width and y against the height, so the two
         *   are not the same unit and a distance taken straight from them would be wrong
         *   on anything that is not square.
         * @param quad the pitch calibration, when one exists. It is the only thing that
         *   puts a bounce at a length up the pitch; a wicket lock cannot.
         * @param wicket a wicket lock, when one is CONFIRMED and measurable. It is what
         *   puts metres and km/h on rows a quad alone cannot reach, and it is checked
         *   through [WicketLock.isMeasurable] rather than for null — a coasting lock is a
         *   lock and must not be measured from.
         */
        fun of(
            track: List<BallSighting>,
            frameAspect: Float,
            quad: PitchQuad? = null,
            wicket: WicketLock? = null,
            /**
             * The camera from the locked stumps alone, used only when there is no [quad]:
             * on a ground with no creases to mark it is what makes a 3D flight — and the
             * replay — possible at all. See [PitchGround.pitchCamera].
             */
            ground: PitchCamera? = null,
            /** The ball, for release speed: see [BallDrag]. Leather when nobody said. */
            ball: BallDrag = BallDrag.LEATHER,
        ): FlightMetrics {
            // The current flight only. Sightings from before the ball was lost belong to a
            // different delivery and averaging across the gap would describe neither.
            // ...from the ball's release: a track that started on the arm is cut where the
            // ball left the hand (see [BallPath.fromRelease]); needs the stumps to judge.
            val groundEnd = BallPath.groundLine(wicket?.anchor, frameAspect)
            val whole = BallPath.fromRelease(TrailGeometry.runs(track).lastOrNull().orEmpty(), frameAspect, groundEnd)
            // From behind the bowler (the stumps' ground, no corners) the far end is cut
            // where the track stops behaving like a receding ball: see [FlightTrim].
            val run = if (quad == null && ground != null) FlightTrim.receding(whole, frameAspect, wicket?.anchor?.base) else whole
            val aspect = if (frameAspect > 0f) frameAspect.toDouble() else 1.0

            /*
             * ONE FLIGHT, EVERYTHING FROM IT. With pitch corners the delivery is fitted in
             * three dimensions — from either end of the pitch — and the bounce, the speed,
             * the line and the answer at the stumps all come from that one fit, so no two
             * readouts can disagree. [BouncePoint] only gives the fit a head start.
             */
            val roughBounce = quad?.let { locateBounce(run, it) }
            val fromGround = quad == null && ground != null
            val fit = when {
                quad != null -> QuadSpeed.fit(run, quad, roughBounce, frameAspect, ball = ball)
                ground != null -> {
                    val arrived = reachedStumps(run, wicket, frameAspect)
                    val pinned = QuadSpeed.fit(run, ground, null, frameAspect, arrived, ball = ball)
                    // An arrival that cannot be fitted (a carried one, a little off) must not cost the ball.
                    if (pinned is QuadSpeed.FitResult.Refused && arrived != null) QuadSpeed.fit(run, ground, null, frameAspect, null, ball = ball) else pinned
                }
                else -> null
            }?.let { r -> if (r is QuadSpeed.FitResult.Ok) QuadSpeed.FitResult.Ok(r.flight.copy(ball = ball)) else r }
            val flight3d = (fit as? QuadSpeed.FitResult.Ok)?.flight
            val camera = quad?.let { PitchCamera.from(it, frameAspect) } ?: ground
            val bounce = flight3d?.let { f ->
                bounceOf(
                    f, camera, frameAspect, run.size,
                    source = if (fromGround) QuadSource.WICKET else quad!!.source,
                    end = quad?.cameraEnd ?: CameraEnd.BOWLER,
                )
            } ?: roughBounce
            val scale = wicket?.takeIf { it.isMeasurable }?.metresPerUnitAcross()

            /*
             * THE BOUNCE IS FOUND IN THE PICTURE, NOT IN METRES.
             *
             * This used to need a [PitchQuad], which meant swing and turn — the two things
             * a bowler actually wants — were unavailable on every ground with worn creases,
             * which is every ground this app is used on. A bounce is also a plain fact
             * about a picture: falling, then rising. [BallPath] finds it with no
             * calibration whatsoever, and the quad is still used when there is one, for
             * the one thing only it can give: a length up the pitch in metres.
             */
            val bounceAt = BallPath.bounceIndex(run, frameAspect, groundEnd)
            val before = if (bounceAt == null) emptyList() else run.take(bounceAt + 1)
            val after = if (bounceAt == null) emptyList() else run.drop(bounceAt)

            return FlightMetrics(
                imageSpeed = imageSpeed(run, aspect),
                groundSpeed = groundSpeed(run, frameAspect, wicket).let { fromWicket ->
                    if (fromWicket is MetricValue.Measured) fromWicket else cornerSpeed(quad, fit, fromWicket, fromGround, ground?.heightMeasured == true)
                },
                curve = deviation(run, aspect, "whole flight", scale),
                swing = when {
                    // The 3D fit found a sideways pull and it passed the bend test: metres on the ground.
                    flight3d != null && flight3d.inAx != 0.0 -> MetricValue.Estimated(
                        flight3d.swingM,
                        "m",
                        "sideways by the bounce, from the 3D flight (+ = picture-right from the bowler's end)",
                    )
                    bounceAt == null -> MetricValue.Unavailable(
                        "needs a bounce in the track to separate it from movement off the pitch",
                    )
                    else -> deviation(before, aspect, "before the bounce", scale)
                },
                lateral = when {
                    bounceAt == null -> MetricValue.Unavailable(
                        "needs a bounce in the track to separate it from swing",
                    )
                    else -> deviation(after, aspect, "after the bounce", scale)
                },
                turn = flight3d?.takeIf { it.turnFitted }?.let {
                    MetricValue.Estimated(it.turnDeg, "°", "on the ground, from the 3D flight either side of the bounce")
                } ?: turn(before, after, frameAspect),
                spin = MetricValue.Unavailable(
                    // Worth stating rather than omitting: it is the metric people most
                    // expect, and [turn] beside it is the thing they usually mean. A
                    // centroid cannot show a seam however good the lock is.
                    "no rotation observed — a centroid and an area, never a seam. See turn.",
                ),
                bounceLength = bounce?.let {
                    MetricValue.Measured(it.lengthM, "m", "from the striker's stumps")
                } ?: bounceUnavailable(run, quad),
                bounceLine = bounce?.let {
                    MetricValue.Estimated(
                        it.lineM,
                        "m",
                        "little sideways signal; runs about a quarter short",
                    )
                } ?: bounceUnavailable(run, quad),
                trackScore = run.lastOrNull()?.let {
                    MetricValue.Measured(
                        it.trackingConfidence.toDouble(),
                        "",
                        "ranks candidates; not calibrated against truth",
                    )
                } ?: MetricValue.Unavailable("nothing tracked yet"),
                bounce = bounce,
                lbw = flight3d?.let(LbwProjector::fromFlight) ?: LbwProjector.project(track, wicket),
                wicket = wicket,
                flight3d = flight3d,
            )
        }

        /**
         * Path length over elapsed time, across the most recent few sightings.
         *
         * Path length rather than straight-line displacement, because a ball that curves
         * between two frames travelled the curve. Averaged over several segments because a
         * single one is one detection away from being nonsense.
         */
        private fun imageSpeed(run: List<BallSighting>, aspect: Double): MetricValue {
            if (run.size < 2) return MetricValue.Unavailable("needs two sightings in one flight")

            val window = run.takeLast(SPEED_WINDOW + 1)
            val elapsedMs = window.last().timestampMs - window.first().timestampMs
            if (elapsedMs <= 0L) {
                return MetricValue.Unavailable("the sightings share a timestamp")
            }

            var distance = 0.0
            for (i in 1 until window.size) {
                distance += separation(window[i - 1], window[i], aspect)
            }

            return MetricValue.Measured(
                distance / (elapsedMs / 1000.0),
                "fw/s",
                "frame widths/s — depends on the camera's position, not a ground speed",
            )
        }

        /**
         * Speed in km/h, when the geometry allows it and not otherwise.
         *
         * THE TEST IS ABOUT WHERE THE OPERATOR IS STANDING, and that is why it can be
         * applied honestly. If the ball's path in the picture runs along the same direction
         * as the stump line, the camera is square to the flight and the wicket's own scale
         * is the right one for the ball's motion. If it runs across the stump line, the ball
         * is going up or down the pitch — depth — and a single camera has nothing to say.
         *
         * The refusal names the fix, because there is one: film from square.
         */
        private fun groundSpeed(
            run: List<BallSighting>,
            aspect: Float,
            wicket: WicketLock?,
        ): MetricValue {
            if (wicket == null) {
                return MetricValue.Unavailable("no wicket locked — lock the stumps to fix a scale")
            }
            if (wicket.kind != WicketKind.STUMPS) {
                return MetricValue.Unavailable("locked onto a stone, which has no known width")
            }
            if (!wicket.isMeasurable) {
                return MetricValue.Unavailable(
                    "the wicket lock is ${wicket.state.name.lowercase().replace('_', ' ')}",
                )
            }
            val scale = wicket.metresPerUnitAcross()
                ?: return MetricValue.Unavailable("the wicket lock carries no scale")
            if (run.size < 2) return MetricValue.Unavailable("needs two sightings in one flight")

            val window = run.takeLast(SPEED_WINDOW + 1)
            val elapsedMs = window.last().timestampMs - window.first().timestampMs
            if (elapsedMs <= 0L) return MetricValue.Unavailable("the sightings share a timestamp")

            val flat = window.map { BallPath.flatten(it, aspect) }
            val path = BallPath.fitLine(flat)
                ?: return MetricValue.Unavailable("the sightings do not describe a path")

            /*
             * The stump line's direction, taken straight from the two base points.
             *
             * NOT through [BallPath.fitLine], which needs three points to fit anything and
             * returned null for the two there are — so this whole metric was unreachable
             * and reported the stumps as having no width in frame while looking at a
             * perfectly good lock. A line through exactly two points is not a fit, it is
             * subtraction.
             */
            val left = BallPath.flatten(wicket.anchor.baseLeft, aspect)
            val right = BallPath.flatten(wicket.anchor.baseRight, aspect)
            val stumpDx = right.x - left.x
            val stumpDy = right.y - left.y
            val stumpLen = kotlin.math.hypot(stumpDx, stumpDy)
            if (stumpLen < 1e-9) {
                return MetricValue.Unavailable("the locked stumps have no width in frame")
            }
            val stumpLine = BallPath.Line(
                pointX = left.x,
                pointY = left.y,
                dirX = stumpDx / stumpLen,
                dirY = stumpDy / stumpLen,
                residual = 0.0,
                extent = stumpLen,
            )

            // 0 means the flight runs along the stump line, which is the square-on case.
            // 90 means it runs straight up the pitch, which is the one that cannot be read.
            val offSquare = BallPath.angleBetween(path, stumpLine).let { if (it > 90.0) 180.0 - it else it }
            if (offSquare > SQUARE_ENOUGH_DEGREES) {
                return MetricValue.Unavailable(
                    "the ball is travelling %.0f° away from square — one camera cannot see depth. Film from side-on."
                        .format(offSquare),
                )
            }

            var distanceFw = 0.0
            for (i in 1 until flat.size) {
                distanceFw += kotlin.math.hypot(flat[i].x - flat[i - 1].x, flat[i].y - flat[i - 1].y)
            }

            val metresPerSecond = distanceFw * scale / (elapsedMs / 1000.0)
            return MetricValue.Measured(
                metresPerSecond * 3.6,
                "km/h",
                "scaled by the locked wicket, %.0f° off square — right at the stumps' depth, fast nearer the camera and slow further away"
                    .format(offSquare),
            )
        }

        /**
         * The behind-the-arm speed, when the wicket could not give one.
         *
         * The refusal keeps the wicket's own reason and adds what would fix it from here,
         * because both fixes are real: film side-on, or mark the pitch corners.
         */
        private fun cornerSpeed(
            quad: PitchQuad?,
            fit: QuadSpeed.FitResult?,
            fromWicket: MetricValue,
            fromGround: Boolean = false,
            heightMeasured: Boolean = false,
        ): MetricValue {
            val why = (fromWicket as? MetricValue.Unavailable)?.reason ?: "no wicket speed"
            if (quad == null && !fromGround) {
                return MetricValue.Unavailable("$why; or calibrate the pitch from either end")
            }
            return when (fit) {
                is QuadSpeed.FitResult.Ok -> if (fit.flight.shownKmh == null) {
                    MetricValue.Unavailable(fit.flight.whyNoSpeed)
                } else MetricValue.Estimated(
                    fit.flight.shownKmh!!,
                    "km/h",
                    if (fromGround && heightMeasured) {
                        "release speed (%s ball), from the stumps and the phone's tilt (camera %.2f m up)"
                            .format(fit.flight.ball.label.lowercase(), fit.flight.cameraHeightM)
                    } else if (fromGround) {
                        "release speed (%s ball), from the stumps alone (camera assumed %.1f m up) — rough"
                            .format(fit.flight.ball.label.lowercase(), fit.flight.cameraHeightM)
                    } else {
                        "release speed (%s ball), from the pitch calibration (camera %.1f m up)"
                            .format(fit.flight.ball.label.lowercase(), fit.flight.cameraHeightM)
                    },
                )
                is QuadSpeed.FitResult.Refused -> MetricValue.Unavailable(fit.reason)
                null -> MetricValue.Unavailable(why)
            }
        }

        /** The fitted bounce as a [Bounce], placed back in the picture for drawing. */
        private fun bounceOf(
            flight: Flight3d,
            camera: PitchCamera?,
            frameAspect: Float,
            sightings: Int,
            source: QuadSource,
            end: CameraEnd,
        ): Bounce? {
            val image = camera?.project(Point3(flight.bounceX, flight.bounceY, 0.0)) ?: return null
            return Bounce(
                image = image,
                pitch = Point2(flight.bounceX, flight.bounceY),
                sightingsUsed = sightings,
                quadSource = source,
                cameraEnd = end,
                atMs = flight.bounceMs,
            )
        }

        /**
         * The greatest perpendicular distance from the straight line joining the ends.
         *
         * Perpendicular to the CHORD, not to the axis: a delivery that is both fast and
         * curving would otherwise read its own length as movement.
         *
         * In metres when [scale] is supplied, which is a genuine conversion for a camera
         * behind the arm: the deviation there is sideways across the pitch, which is the
         * direction the stump line runs, which is the direction the scale describes.
         */
        private fun deviation(
            points: List<BallSighting>,
            aspect: Double,
            over: String,
            scale: Double? = null,
        ): MetricValue {
            if (points.size < MIN_FOR_CURVE) {
                return MetricValue.Unavailable(
                    "needs $MIN_FOR_CURVE sightings $over, have ${points.size}",
                )
            }

            val first = points.first()
            val last = points.last()
            val cx = (last.x - first.x).toDouble()
            val cy = (last.y - first.y).toDouble() / aspect
            val chord = sqrt(cx * cx + cy * cy)
            if (chord < 1e-6) {
                return MetricValue.Unavailable("the ball did not move $over")
            }

            var worst = 0.0
            for (point in points) {
                val px = (point.x - first.x).toDouble()
                val py = (point.y - first.y).toDouble() / aspect
                // Cross product over chord length: the distance from the point to the line.
                val offset = abs(cx * py - cy * px) / chord
                if (offset > worst) worst = offset
            }

            if (scale == null) {
                return MetricValue.Measured(worst, "fw", "peak departure from straight, $over")
            }
            return MetricValue.Estimated(
                worst * scale,
                "m",
                "peak departure from straight, $over, at the wicket's depth — the ball was nearer the camera for part of it",
            )
        }

        /**
         * The kink at the bounce, in degrees.
         *
         * Measured in the picture, which is where it happens. Its size on the ground is
         * the same only when the camera is square; from behind the arm a big turn reads
         * smaller than it was, and the caveat says so rather than the number being quietly
         * wrong.
         */
        private fun turn(
            before: List<BallSighting>,
            after: List<BallSighting>,
            aspect: Float,
        ): MetricValue {
            if (before.size < BallPath.MIN_FOR_LINE || after.size < BallPath.MIN_FOR_LINE) {
                return MetricValue.Unavailable(
                    "needs ${BallPath.MIN_FOR_LINE} sightings each side of the bounce, " +
                        "have ${before.size} and ${after.size}",
                )
            }
            val into = BallPath.fitLine(before.map { BallPath.flatten(it, aspect) })
            val out = BallPath.fitLine(after.map { BallPath.flatten(it, aspect) })
            if (into == null || out == null) {
                return MetricValue.Unavailable("the sightings either side do not describe two paths")
            }
            return MetricValue.Measured(
                BallPath.signedAngleBetween(into, out),
                "°",
                "the angle in the picture — equal to the angle on the ground only from square",
            )
        }

        /** Distance between two sightings in frame widths, with y put into the same unit. */
        private fun separation(a: BallSighting, b: BallSighting, aspect: Double): Double {
            val dx = (b.x - a.x).toDouble()
            val dy = (b.y - a.y).toDouble() / aspect
            return sqrt(dx * dx + dy * dy)
        }

        private fun locateBounce(run: List<BallSighting>, quad: PitchQuad): Bounce? =
            if (run.size < BouncePoint.MIN_SIGHTINGS) null else BouncePoint.find(run, quad)

        /**
         * Why there is no bounce IN METRES, specifically.
         *
         * Each of these sends a tester somewhere different — to run the pitch check, to
         * walk to the other end, or to film a longer look at the delivery — so they are
         * reported apart rather than as one shrug. A wicket lock does not help here and is
         * not offered as though it might: it fixes a place across the pitch, and a length
         * up the pitch is the one thing only a ground-plane calibration can give.
         */
        private fun bounceUnavailable(run: List<BallSighting>, quad: PitchQuad?) = when {
            quad == null -> MetricValue.Unavailable(
                "no pitch calibration — a wicket lock cannot give a length up the pitch",
            )
            run.size < BouncePoint.MIN_SIGHTINGS -> MetricValue.Unavailable(
                "needs ${BouncePoint.MIN_SIGHTINGS} sightings in one flight, have ${run.size}",
            )
            else -> MetricValue.Unavailable("no bounce found in this track")
        }
    }
}
