package com.haraan.app.vision

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * The phone itself, recovered from the four pitch corners.
 *
 * A homography from the pitch to the picture is the camera's lens times its pose, squashed
 * together. With two assumptions every phone camera satisfies well enough — square pixels,
 * and the optical centre in the middle of the frame — the two can be pulled apart again:
 * the pitch's own right angle and its known proportions fix the focal length, and from that
 * the camera's position over the pitch and the way it is pointing follow. (Zhang's
 * single-plane calibration, with one unknown instead of five.)
 *
 * What that buys is a RAY for every sighting: the line in the world the ball must have been
 * on. That is what a homography alone could never give — it only answers for points on the
 * ground, and the ball is in the air.
 *
 * Image coordinates here are the package's usual normalised upright ones; internally they
 * are centred and put in frame-height units so x and y are the same unit.
 */
class PitchCamera private constructor(
    /** Focal length in frame heights. */
    val focal: Double,
    /** World axes in camera coordinates, as the columns of R: x across, y up the pitch, z. */
    private val r: Array<DoubleArray>,
    /** Camera centre in pitch metres (x, y, z), z along [r]'s third column. */
    val centre: DoubleArray,
    /** +1 when world z points up out of the pitch, -1 when the solve came out mirrored. */
    val up: Double,
    /** Upright frame width over height. */
    val aspect: Double,
    /**
     * For a camera given outright ([of]): whether its height was measured or assumed. A
     * camera solved from pitch corners always measured it.
     */
    val heightMeasured: Boolean = true,
    /**
     * Whether "up" is known independently of the ball: from the ground plane of four pitch
     * corners, or from the phone's gravity sensor. False for a camera whose roll was read
     * off the stumps alone — a few degrees out there, and a ball's drop leaks sideways into
     * a swing that never happened (both 4K bench clips, 2026-10-27).
     */
    val upKnown: Boolean = true,
) {
    /** How high the lens is above the pitch, in metres. */
    val heightM: Double get() = up * centre[2]



    /**
     * A point over the pitch ([Point3], z UP) back into the picture, in normalised upright
     * image coordinates — or null when it is behind the lens. The inverse of [ray].
     */
    fun project(p: Point3): Point2? {
        val d = doubleArrayOf(p.x - centre[0], p.y - centre[1], up * p.z - centre[2])
        val cx = r[0][0] * d[0] + r[0][1] * d[1] + r[0][2] * d[2]
        val cy = r[1][0] * d[0] + r[1][1] * d[1] + r[1][2] * d[2]
        val cz = r[2][0] * d[0] + r[2][1] * d[1] + r[2][2] * d[2]
        if (cz <= 1e-6) return null
        return Point2(focal * cx / cz / aspect + 0.5, focal * cy / cz + 0.5)
    }

    /** Focal length in frame WIDTHS: how a size in the picture turns into an angle across it. */
    val focalFw: Double get() = focal / aspect

    /** The cosine of how far the picture point ([x], [y]) is off the lens axis. */
    fun cosOffAxis(x: Double, y: Double): Double {
        val cx = (x - 0.5) * aspect / focal
        val cy = (y - 0.5) / focal
        return 1.0 / sqrt(1 + cx * cx + cy * cy)
    }

    /** Unit direction in the world through the picture point ([x], [y]). */
    fun ray(x: Double, y: Double): DoubleArray {
        val cx = (x - 0.5) * aspect / focal
        val cy = (y - 0.5) / focal
        // R^T * (cx, cy, 1): each world axis's dot product with the camera-space ray.
        val d = DoubleArray(3) { i -> r[0][i] * cx + r[1][i] * cy + r[2][i] }
        val n = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
        return DoubleArray(3) { d[it] / n }
    }

    companion object {
        /** A lens has to be somewhere between a fisheye and a long zoom. In frame heights. */
        private const val MIN_FOCAL = 0.4
        private const val MAX_FOCAL = 8.0
        private const val MIN_HEIGHT_M = 0.3
        private const val MAX_HEIGHT_M = 30.0

        /**
         * A camera given outright rather than solved from corners — the stumps-only model in
         * [PitchGround.pitchCamera]. [rows] are the camera's axes in pitch metres, [centre]
         * the lens in pitch metres, [focalHeights] the focal length in frame heights.
         */
        internal fun of(
            focalHeights: Double,
            rows: Array<DoubleArray>,
            centre: DoubleArray,
            aspect: Double,
            heightMeasured: Boolean = false,
            upKnown: Boolean = false,
        ): PitchCamera = PitchCamera(focalHeights, rows, centre, 1.0, aspect, heightMeasured, upKnown)

        fun from(quad: PitchQuad, frameAspect: Float): PitchCamera? {
            val aspect = if (frameAspect > 0f) frameAspect.toDouble() else return null
            val image = quad.corners.map { Point2((it.x - 0.5) * aspect, it.y - 0.5) }
            val m = Homography.solve(quad.calibration, image)?.matrix() ?: return null

            // Columns of the pitch-to-picture map.
            val h1 = doubleArrayOf(m[0], m[3], m[6])
            val h2 = doubleArrayOf(m[1], m[4], m[7])
            val h3 = doubleArrayOf(m[2], m[5], m[8])

            /*
             * THE FOCAL LENGTH, from the two things a rotation must be: its first two
             * columns at right angles, and the same length. Each is linear in w = 1/f²;
             * both together, least squares, because from straight behind the arm the first
             * one is nearly 0 = 0 and only the second carries the answer.
             */
            val a1 = h1[0] * h2[0] + h1[1] * h2[1]
            val b1 = h1[2] * h2[2]
            val a2 = h1[0] * h1[0] + h1[1] * h1[1] - h2[0] * h2[0] - h2[1] * h2[1]
            val b2 = h1[2] * h1[2] - h2[2] * h2[2]
            val denom = a1 * a1 + a2 * a2
            if (denom < 1e-18) return null
            val w = -(a1 * b1 + a2 * b2) / denom
            if (w <= 0.0 || w.isNaN()) return null
            val f = 1.0 / sqrt(w)
            if (f < MIN_FOCAL || f > MAX_FOCAL) return null

            fun unK(h: DoubleArray) = doubleArrayOf(h[0] / f, h[1] / f, h[2])
            val k1 = unK(h1)
            val k2 = unK(h2)
            val k3 = unK(h3)
            val scale = (norm(k1) + norm(k2)) / 2.0
            if (scale < 1e-12) return null
            var r1 = k1.map { it / scale }.toDoubleArray()
            var r2 = k2.map { it / scale }.toDoubleArray()
            var t = k3.map { it / scale }.toDoubleArray()
            // The pitch is in front of the lens, not behind it.
            if (t[2] < 0) {
                r1 = r1.map { -it }.toDoubleArray()
                r2 = r2.map { -it }.toDoubleArray()
                t = t.map { -it }.toDoubleArray()
            }

            // Noise leaves the two columns a hair off square; square them up.
            r1 = unit(r1)
            val along = dot(r2, r1)
            r2 = unit(DoubleArray(3) { r2[it] - along * r1[it] })
            val r3 = cross(r1, r2)
            // R as rows of camera space: row i = (r1[i], r2[i], r3[i]).
            val rows = Array(3) { i -> doubleArrayOf(r1[i], r2[i], r3[i]) }

            // C = -R^T t
            val centre = DoubleArray(3) { j -> -(rows[0][j] * t[0] + rows[1][j] * t[1] + rows[2][j] * t[2]) }
            val up = if (centre[2] >= 0) 1.0 else -1.0
            val height = up * centre[2]
            if (height < MIN_HEIGHT_M || height > MAX_HEIGHT_M) return null

            return PitchCamera(f, rows, centre, up, aspect)
        }

        private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        private fun norm(a: DoubleArray) = sqrt(dot(a, a))
        private fun unit(a: DoubleArray): DoubleArray = norm(a).let { n -> DoubleArray(3) { a[it] / n } }
        internal fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(
            a[1] * b[2] - a[2] * b[1],
            a[2] * b[0] - a[0] * b[2],
            a[0] * b[1] - a[1] * b[0],
        )
    }
}

/**
 * SPEED FROM THE PITCH CORNERS, for a camera behind the bowler's arm.
 *
 * The wicket lock refuses this view because one camera cannot see depth. The pitch corners
 * change that: they give back the camera itself ([PitchCamera]), so every sighting becomes
 * a ray the ball was on, and the bounce — the one frame the ball was ON the pitch — is a
 * known place at a known moment.
 *
 * Between release and bounce a cricket ball does two simple things: it travels across the
 * ground at a near-steady speed, and it falls under gravity. Written as a path that ends at
 * the bounce, it has three unknowns — the two ground speeds and how fast it was coming down
 * at the bounce — and "this point lies on that ray" is LINEAR in all three. So it is one
 * small least-squares solve, no iteration, and every sighting before the bounce votes.
 *
 * What it is: the average speed over the ground before the bounce. A delivery leaves the
 * hand a few percent quicker than that and slows through the air, so it reads a little
 * under a speed gun at release — and the caveat says so.
 */
object QuadSpeed {

    /**
     * A camera speed as every readout prints it: "~65". Behind the bowler it is an estimate,
     * not yet checked against a speed gun, and the mark says so.
     */
    fun about(kmh: Double): String = "~%.0f".format(kmh)

    private const val G = 9.81

    /** Fewer sightings in the air than this and three unknowns are not pinned down. */
    const val MIN_PRE_BOUNCE = 3

    /** Only sightings this close to the bounce: earlier ones are the bowler's hand. */
    const val MAX_LOOKBACK_MS = 900L

    /** Outside this the fit has found something that is not a cricket delivery. */
    /*
     * The slowest thing fitted as a ball. 25 refused a real backyard throw at 24 km/h — a
     * gentle practice lob, a child's delivery — and with it every replay. People walking
     * past are ~5 km/h, so 15 still keeps them out.
     */
    const val MIN_KMH = 15.0
    const val MAX_KMH = 175.0
    /** The most a delivery's way in may lean across the pitch, in degrees. */
    const val MAX_IN_ANGLE_DEG = 8.0

    /** A bounce fitted just behind the stump line is a full toss fitted low; metres behind is not a ball. */
    const val MIN_BOUNCE_ALONG_M = -0.5

    /*
     * The shortest ball bowled — a bouncer — pitches 11-13 m from the batter's stumps. A fit
     * pitching it nearer the bowler than [MAX_BOUNCE_ALONG_M] is something else: on a 120 fps
     * net clip (2026-10-11) the bowler's follow-through and a fielder fitted as 16-41 km/h
     * "deliveries" pitching 15.7-21.4 m up, under the bowler's feet. (This was 21.5, the
     * bowler's crease, which only caught a camera model gone wrong.)
     */
    const val MAX_BOUNCE_ALONG_M = 15.0

    /** [MAX_BOUNCE_ALONG_M] for the pitch being filmed: a short net's bouncer pitches nearer too. */
    internal fun maxBounceAlongM(): Double = MAX_BOUNCE_ALONG_M * PitchGround.pitchLengthM / PitchGeometry.STUMPS_TO_STUMPS_M

    /** The pitch is 1.52 m either side of middle; past this it is not a delivery, wide or not. */
    const val MAX_BOUNCE_ACROSS_M = 2.5

    /** A best fit this close to [MAX_BOUNCE_ALONG_M] was pushed there by the limit. */
    const val EDGE_MARGIN_M = 0.6

    /**
     * The delivery in three dimensions, or why not. [estimate] is this, read for one number;
     * the 3D replay draws the whole of it.
     */
    sealed interface FitResult {
        data class Ok(val flight: Flight3d) : FitResult
        data class Refused(val reason: String) : FitResult
    }

    fun fit(
        run: List<BallSighting>,
        quad: PitchQuad,
        bounce: Bounce?,
        frameAspect: Float,
        ball: BallDrag? = null,
    ): FitResult {
        val camera = PitchCamera.from(quad, frameAspect)
            ?: return FitResult.Refused("the pitch corners do not describe a camera — re-mark them")
        return fit(run, camera, bounce, frameAspect, ball = ball)
    }

    /**
     * The same fit through a camera given directly — the stumps-only model when no pitch
     * corners exist, as in a backyard with no painted creases.
     */
    fun fit(
        run: List<BallSighting>,
        camera: PitchCamera,
        bounce: Bounce?,
        frameAspect: Float,
        /**
         * When the ball was seen arriving AT the stumps (it entered their outline in the
         * picture): it was on the stumps' line then. Null when it was not seen there.
         */
        reachedStumpsMs: Double? = null,
        /** The ball, for how fast it slows in the air; null fits it at a steady pace. */
        ball: BallDrag? = null,
    ): FitResult {
        if (run.size < MIN_PRE_BOUNCE + 2) {
            return FitResult.Refused("needs ${MIN_PRE_BOUNCE + 2} sightings in one flight, have ${run.size}")
        }

        /*
         * THE BOUNCE IS SOLVED FOR, NOT TAKEN.
         *
         * [BouncePoint] places the bounce to about a third of a metre at medium pace and
         * nearer a metre at 120 km/h, where the frames are a metre apart — and pinning the
         * flight to a place that is a metre out while keeping its time bends the speed by
         * a fifth. So its place is never used: the fit takes the bounce's position as two
         * more unknowns, uses the sightings after it as well (their own speeds, the same
         * landing spot), and finds the MOMENT wherever the whole flight agrees best.
         *
         * WITH NO BOUNCE TO START FROM, IT SEARCHES THE WHOLE FLIGHT. That is what makes the
         * batter's end work: [BouncePoint] refuses that end — the ball comes at the camera
         * and its ground reading never turns — but the two-leg flight through the rays does
         * not care which way the ball is travelling. A bounce from [BouncePoint] only
         * narrows the search to a frame either side.
         */
        val first = run.first().timestampMs.toDouble()
        val last = run.last().timestampMs.toDouble()
        /*
         * ...AND PAST ITS LAST SIGHTING. Filmed from behind the bowler, a ball going away
         * shrinks to a few pixels and is often lost before it pitches: on a real net video
         * all eight sightings of a delivery were in the air. Made to pitch inside them, the
         * fit bent the flight backwards ("travels away from the batter"). Searched a little
         * beyond, the sightings make one parabola, and where it meets the ground is the
         * bounce.
         */
        /*
         * ...UNLESS THE PICTURE SHOWS IT PITCH. From behind the bowler a ball comes down the
         * picture until it lands and goes back up it after: the lowest sighting with a clear
         * climb after it IS the bounce. Left to the open search, a 4K net clip with twenty
         * sightings after the bounce was fitted pitching past its last sighting — the late,
         * rising points taken alone as a ball coming down — with no out leg, so the path was
         * projected into the stumps when the ball had bounced over them.
         */
        val dragK = ball?.perMetre ?: 0.0
        val ranges = ball?.let { sizeRanges(run, camera, it) }.orEmpty()
        val turn = if (bounce?.atMs == null) pictureBounceMs(run) else null
        /*
         * ...AND NOT AMONG THE SIGHTINGS WHEN THE PICTURE SAYS IT HAS NOT PITCHED. A ball that
         * pitched climbs back up the picture after ([pictureBounceMs]); with no climb, a bounce
         * with more than a few sightings after it is the fit trading the fall for a low skid
         * off the pitch. A full tennis ball lost short of the stumps (session, 2026-11-19) was
         * fitted that way — "pitched 12-15 m" — for a ball that pitched at the stumps. So the
         * open search starts at the last few sightings: at most [TURN_MIN_AFTER] - 1 after it,
         * which a yorker hidden by the batter may still have.
         */
        // Behind the bowler only: from the batter's end a ball coming in goes down the picture after it pitches too.
        val behindBowler = camera.centre[1] > PitchGround.pitchLengthM / 2
        // A delivery, not a fragment: a 5-6 point scrap after the ball fitted as a 150 km/h "ball" with it.
        val stillFalling = behindBowler && bounce?.atMs == null && turn == null && run.size >= FALLING_MIN_POINTS &&
            run.takeLast(TURN_MIN_AFTER).maxOf { it.y } >= run.maxOf { it.y } - FALLING_TOL
        val openFrom = if (stillFalling) run[run.size - TURN_MIN_AFTER].timestampMs.toDouble() else first
        val (from, to, step) = bounce?.atMs?.let { Triple(it - TB_SEARCH_MS, it + TB_SEARCH_MS, TB_STEP_MS) }
            ?: turn?.let { Triple(it - TURN_SEARCH_MS, it + TURN_SEARCH_MS, TB_STEP_MS) }
            ?: Triple(openFrom, last + EXTRAPOLATE_BOUNCE_MS, TB_SCAN_STEP_MS)

        var behindSeen = false
        var best: DoubleArray? = null
        var bestTb = from
        var bestError = Double.MAX_VALUE
        fun scan(a: Double, b: Double, by: Double) {
            var tb = a
            while (tb <= b) {
                val near = run.filter { abs(it.timestampMs - tb) <= MAX_LOOKBACK_MS }
                val fit = fitDragged(near, camera, tb, reachedStumpsMs, Bends.NONE, dragK, ranges)
                    ?.takeIf { physical(it.v) }
                    // A fragment whose best answer is impossible is refused, not given its runner-up:
                    // three 5-6 point scraps after a 4K ball came back as 115-180 km/h "balls".
                    ?.let { f -> if (inFrontOfTheBowler(f, near.first().timestampMs - tb, dragK)) f else if (run.size >= FALLING_MIN_POINTS) null else f.also { behindSeen = true } }
                if (fit != null && fit.error < bestError) {
                    bestError = fit.error
                    best = fit.v
                    bestTb = tb
                }
                tb += by
            }
        }
        scan(from, to, step)
        // A coarse scan, then the frame either side of its answer at full resolution.
        if (bounce?.atMs == null && turn == null && best != null) {
            val coarse = bestTb
            scan(coarse - TB_SCAN_STEP_MS, coarse + TB_SCAN_STEP_MS, TB_STEP_MS)
        }
        // At plain gravity nothing fits, but a ball that floated or dipped may: a whole delivery
        // gets that try, a scrap does not (it would find a flight for anything).
        val floated = if (best == null && ball != null && run.size >= FALLING_MIN_POINTS) {
            weigh(run, camera, from, to, from, reachedStumpsMs, ball, ranges)
        } else null
        floated?.let { bestTb = it.tb }
        val straight = best ?: floated?.v ?: return FitResult.Refused("the sightings around the bounce are too few or too close together to fit")
        if (run.size < FALLING_MIN_POINTS && behindSeen) {
            val near0 = run.filter { abs(it.timestampMs - bestTb) <= MAX_LOOKBACK_MS }
            val bestSolved = fitDragged(near0, camera, bestTb, reachedStumpsMs, Bends.NONE, dragK, ranges)
            if (bestSolved != null && !inFrontOfTheBowler(bestSolved, near0.first().timestampMs - bestTb, dragK)) {
                return FitResult.Refused("the fit put the ball behind the bowler's stumps when first seen")
            }
        }
        val weighed = floated ?: ball?.let { weigh(run, camera, from, to, bestTb, reachedStumpsMs, it, ranges) }
        weighed?.let { bestTb = it.tb }
        val fall = weighed?.fall ?: 1.0
        val near = run.filter { abs(it.timestampMs - bestTb) <= MAX_LOOKBACK_MS }
        val bent = bend(near, camera, bestTb, reachedStumpsMs, weighed?.v ?: straight, dragK, ranges, fall)
        val v = bent.v
        val swingAccel = bent.swingAccel

        // Towards the striker is down the pitch's y.
        if (v[3] >= 0) {
            return FitResult.Refused("the fitted ball travels away from the batter — check which end the corners were marked from")
        }
        val kmh = hypot(v[2], v[3]) * 3.6
        if (kmh < MIN_KMH || kmh > MAX_KMH || kmh.isNaN()) {
            return FitResult.Refused("the fit gave %.0f km/h, which is not a delivery".format(kmh))
        }
        /*
         * A DELIVERY GOES DOWN THE PITCH, NOT ACROSS IT. From the edge of the return crease to
         * a wide on the far side is about 9°; every delivery on the board came in within 5°.
         * On net01 (2026-10-30) something sliding sideways at chest height past the batter
         * fitted at 9.5° and 17°, read 123 km/h, and was shown as a second ball.
         */
        val inDeg = Math.toDegrees(kotlin.math.atan2(abs(v[2]), -v[3]))
        if (inDeg > MAX_IN_ANGLE_DEG) {
            return FitResult.Refused("the fitted ball crosses the pitch at %.0f°, which is not a delivery".format(inDeg))
        }
        /*
         * WHERE IT PITCHED MUST BE ON THE PITCH. A wrong camera — corners "found" in the
         * lines of a tiled floor — fits a confident flight that lands metres behind the
         * stumps. Nothing bowled does that; refuse it rather than draw it.
         */
        if (v[1] < MIN_BOUNCE_ALONG_M) {
            return FitResult.Refused("the fit pitched the ball %.1f m behind the stumps — the camera model is wrong".format(-v[1]))
        }
        // Nor does one land metres to the side of the pitch: on net09 five and seven stray points
        // fitted as 134 and 150 km/h "balls" pitching 3.9 and 3.4 m across.
        if (abs(v[0]) > MAX_BOUNCE_ACROSS_M) {
            return FitResult.Refused("the fit pitched the ball %.1f m to the side, off the pitch".format(abs(v[0])))
        }
        // At the very edge of where a delivery can pitch, the search found nothing in range
        // and stopped against the limit: that is not a fit (a fielder walking, a follow-through).
        if (v[1] > maxBounceAlongM() - EDGE_MARGIN_M) {
            return FitResult.Refused("the fit pitched the ball %.1f m up, nearer the bowler than any delivery".format(v[1]))
        }
        val hasAfter = v.size == 8 && v[6] < 0
        val flight = Flight3d(
                bounceX = v[0],
                bounceY = v[1],
                bounceMs = bestTb,
                inVx = v[2],
                inVy = v[3],
                inVzDown = v[4],
                outVx = if (hasAfter) v[5] else null,
                outVy = if (hasAfter) v[6] else null,
                outVzUp = if (hasAfter) v[7] else null,
                firstSeenMs = near.first().timestampMs.toDouble(),
                lastSeenMs = near.last().timestampMs.toDouble(),
                cameraHeightM = camera.heightM,
                inAx = swingAccel,
                turnFitted = hasAfter && bent.turned,
                ball = ball ?: BallDrag.LEATHER,
                dragK = dragK,
                fall = fall,
                speedDoubt = weighed?.doubt,
            )
        return FitResult.Ok(flight)
    }

    /*
     * WHAT THE BALL FELL AT, AND HOW SURE THE SPEED IS.
     *
     * Gravity was the ruler that turned the picture into metres, and it was trusted exactly.
     * But backspin holds a light ball up and topspin pulls it down: a tennis ball falling 10%
     * slower than gravity read 10-17% too fast, one floating 30% read 35-50% too fast. So how
     * fast it fell is weighed too, expected at gravity give or take [fallSigma]. Where the
     * picture has a second ruler (the bounce seen, the arrival at the stumps, the ball's width)
     * the fall comes out of the sightings; where it has none, the speeds the picture allows
     * spread apart, and that spread is the doubt.
     *
     * Every bounce moment and fall is weighed by how well its flight goes through the
     * sightings. The speed is the weighed middle, not the single best: behind the bowler the
     * best one wins by a hair. The flight kept is the likeliest one at about that speed, so
     * the path, the length and the speed are all from one flight.
     *
     * The doubt is about THIS ball's geometry. It is not an accuracy proven on a speed gun.
     */
    private class Weighed(val fall: Double, val tb: Double, val v: DoubleArray, val doubt: Double)

    private fun weigh(
        run: List<BallSighting>,
        camera: PitchCamera,
        from: Double,
        to: Double,
        bestTb: Double,
        reachedStumpsMs: Double?,
        ball: BallDrag,
        ranges: Map<Long, Ranged>,
    ): Weighed? {
        class Answer(val fall: Double, val tb: Double, val v: DoubleArray, val miss: Double, val kmh: Double, val noise: Double)

        val dragK = ball.perMetre
        val sigma = fallSigma(ball)
        val step = ((to - from) / WEIGH_STEPS).coerceAtLeast(TB_STEP_MS)
        val moments = generateSequence(from) { it + step }.takeWhile { it <= to }.toList() + bestTb
        val answers = ArrayList<Answer>()
        for (tb in moments) {
            val near = run.filter { abs(it.timestampMs - tb) <= MAX_LOOKBACK_MS }
            for (n in -WEIGH_FALLS..WEIGH_FALLS) {
                val fall = 1.0 + n * WEIGH_REACH * sigma / WEIGH_FALLS
                val fit = fitDragged(near, camera, tb, reachedStumpsMs, Bends.NONE, dragK, ranges, fall) ?: continue
                val v = fit.v
                if (!physical(v) || v[3] >= 0 || !inFrontOfTheBowler(fit, near.first().timestampMs - tb, dragK)) continue
                val kmh = releaseKmh(
                    Flight3d(
                        v[0], v[1], tb, v[2], v[3], v[4], null, null, null,
                        near.first().timestampMs.toDouble(), near.last().timestampMs.toDouble(), camera.heightM,
                        ball = ball, dragK = dragK, fall = fall,
                    ),
                )
                if (!kmh.isFinite() || kmh < MIN_KMH || kmh > MAX_KMH) continue
                val spare = (2 * near.size + fit.extraRows - fit.unknowns).coerceAtLeast(1)
                answers += Answer(fall, tb, v, fit.rss, kmh, (fit.rss + NOISE_SAY * RAY_NOISE_M * RAY_NOISE_M) / (spare + NOISE_SAY))
            }
        }
        if (answers.isEmpty()) return null
        /*
         * The miss a sighting has, from the flight that misses least AND from what tracked balls
         * miss by anyway ([RAY_NOISE_M]). Five to seven points can be threaded almost exactly by
         * many flights, so on their own they claim a precision they do not have: a net scrap of
         * seven read 150 km/h "±4%". The usual miss counts as [NOISE_SAY] more sightings' worth.
         */
        val noise = answers.minOf { it.noise }
        fun cost(a: Answer): Double = a.miss / noise + ((a.fall - 1.0) / sigma).let { it * it }
        val least = answers.minOf { cost(it) }
        val weights = answers.map { exp(-(cost(it) - least) / 2) }
        val total = weights.sum()
        val middle = answers.indices.sumOf { weights[it] * answers[it].kmh } / total
        val spread = sqrt(answers.indices.sumOf { weights[it] * (answers[it].kmh - middle).let { d -> d * d } } / total)
        val kept = answers.filter { abs(it.kmh - middle) <= KEEP_WITHIN * middle }.minByOrNull { cost(it) }
            ?: answers.minByOrNull { abs(it.kmh - middle) }!!
        val share = spread / middle
        return Weighed(kept.fall, kept.tb, kept.v, sqrt(share * share + DOUBT_FLOOR * DOUBT_FLOOR))
    }

    /** How far off plain gravity a ball falls, as a share: spin moves a light one most. */
    private fun fallSigma(ball: BallDrag): Double = when (ball) {
        BallDrag.TENNIS -> 0.15
        BallDrag.TAPE, BallDrag.RUBBER -> 0.10
        BallDrag.LEATHER, BallDrag.SYNTHETIC -> 0.08
    }

    private const val WEIGH_STEPS = 40
    private const val WEIGH_FALLS = 4
    /** How many [fallSigma] either side of gravity are tried. */
    private const val WEIGH_REACH = 2.5
    private const val KEEP_WITHIN = 0.02
    /** What no refit can see: the lens, the stumps' measured width. */
    private const val DOUBT_FLOOR = 0.04

    /*
     * Past this share of doubt a speed is not shown at all. Only the hopeless ones: on simulated
     * balls 0.15 hid mostly good speeds (6% out on average), because a doubt says how far out a
     * speed could be, not that it is.
     */
    internal const val MAX_SPEED_DOUBT = 0.20

    /*
     * SWING AND TURN, ONLY WHEN THE SIGHTINGS DEMAND THEM.
     *
     * The straight fit draws every delivery as a pace bowler's: a straight line over the
     * ground into the bounce, and the same line out of it. A leg-break that turned 5° was
     * drawn going on with the arm, and an outswinger as the straight line nearest its curve,
     * pitched in the wrong place. Across the pitch is the axis a camera behind the bowler
     * sees BEST, so two more unknowns are affordable there — a steady sideways pull before
     * the bounce (swing) and the ball's own sideways speed after it (turn) — where freeing
     * the along-the-pitch speed after the bounce was not (see [fitFlight]).
     *
     * Each is a nested model, so an F-test on the extra unknown says whether the sightings
     * really bend or noise was fitted: kept only when the miss drops by [F_MIN] times what
     * one more free number buys on noise alone, the bend is big enough to see
     * ([MIN_SWING_M], [MIN_TURN_DEG]) and small enough to be cricket ([MAX_SWING_ACCEL],
     * [MAX_TURN_DEG]).
     */
    private class Bent(val v: DoubleArray, val swingAccel: Double, val turned: Boolean)

    private fun bend(points: List<BallSighting>, camera: PitchCamera, tb: Double, reachedStumpsMs: Double?, straight: DoubleArray, dragK: Double, ranges: Map<Long, Ranged>, fall: Double): Bent {
        val base = fitDragged(points, camera, tb, reachedStumpsMs, Bends.NONE, dragK, ranges, fall) ?: return Bent(straight, 0.0, false)
        val beforeSeen = points.filter { it.timestampMs <= tb }
        val afterSeen = points.filter { it.timestampMs > tb }
        val canTurn = afterSeen.size >= TURN_MIN_AFTER &&
            afterSeen.last().timestampMs - afterSeen.first().timestampMs >= MIN_TURN_SPAN_MS
        val canSwing = camera.upKnown && beforeSeen.size >= SWING_MIN_BEFORE &&
            beforeSeen.last().timestampMs - beforeSeen.first().timestampMs >= MIN_SWING_SPAN_MS

        /*
         * Each bend on its own against the straight fit, then both together against the
         * better single. A swinging ball's misfit leaks into a "turn" when turn is tried
         * alone, and freeing swing beside it then shrinks that turn to nothing — so the pair
         * is judged as a pair, and a single is kept only if it still holds up on its own.
         */
        fun candidate(bends: Bends, over: Solved): Solved? {
            val fit = fitDragged(points, camera, tb, reachedStumpsMs, bends, dragK, ranges, fall) ?: return null
            if (!physical(fit.v) || fit.v[3] >= 0) return null
            if (!significant(over, fit, points.size)) return null
            if (bends.turn && !turnWorthKeeping(fit.v, afterSeen, tb)) return null
            if (bends.swing && !swingWorthKeeping(fit.swingAccel, beforeSeen, tb)) return null
            return fit
        }
        val turned = if (canTurn) candidate(Bends(swing = false, turn = true), base) else null
        val swung = if (canSwing) candidate(Bends(swing = true, turn = false), base) else null
        val single = listOfNotNull(turned, swung).minByOrNull { it.rss }
        val both = if (canTurn && canSwing) candidate(Bends(swing = true, turn = true), single ?: base) else null
        return when {
            both != null -> Bent(both.v, both.swingAccel, true)
            single != null -> Bent(single.v, single.swingAccel, single === turned)
            else -> Bent(straight, 0.0, false)
        }
    }

    /** One more free number earns its place: (drop in the miss) / (miss per spare equation) > [F_MIN]. */
    private fun significant(simpler: Solved, richer: Solved, sightings: Int): Boolean {
        // Each sighting is three cross-product rows but only two independent equations.
        val spare = (2 * sightings + richer.extraRows - richer.unknowns).coerceAtLeast(1)
        if (richer.rss <= 0.0) return richer.rss < simpler.rss
        val f = (simpler.rss - richer.rss) / (richer.rss / spare)
        return f > F_MIN
    }

    private fun turnWorthKeeping(v: DoubleArray, after: List<BallSighting>, tb: Double): Boolean {
        val deg = turnDegrees(v[2], v[3], v[5], v[6])
        if (abs(deg) < MIN_TURN_DEG || abs(deg) > MAX_TURN_DEG) return false
        // ...and moves the ball off its straight line by more than a ball's width where seen.
        val seenS = (after.last().timestampMs - tb) / 1000.0
        return abs(v[5] - PACE_KEPT_OFF_PITCH * v[2]) * seenS >= MIN_TURN_SHIFT_M
    }

    private fun swingWorthKeeping(ax: Double, before: List<BallSighting>, tb: Double): Boolean {
        if (abs(ax) > MAX_SWING_ACCEL) return false
        val seenS = (tb - before.first().timestampMs) / 1000.0
        val moved = abs(ax) * seenS * seenS / 2.0
        // Big swing is under a metre by the bounce; past that the "swing" is the fit bending
        // a straight ball to absorb something else (4 m on a full tennis ball, 2026-11-20).
        return moved >= MIN_SWING_M && moved <= MAX_SWING_M
    }

    internal const val MAX_SWING_M = 1.0

    /** Signed degrees from the line into the bounce to the line out of it; positive = towards +x. */
    internal fun turnDegrees(inVx: Double, inVy: Double, outVx: Double, outVy: Double): Double {
        val into = atan2(inVx, -inVy)
        val out = atan2(outVx, -outVy)
        return Math.toDegrees(out - into)
    }

    /** Swing and turn are each tried only past these many sightings on their side. */
    private const val SWING_MIN_BEFORE = 6
    private const val MIN_SWING_SPAN_MS = 120.0
    private const val MIN_TURN_SPAN_MS = 50.0

    /*
     * F > 14 on one extra number is far past the 1% point for any sample this size (~7): a
     * straight ball with a pixel of noise practically never gets a bend. Tuned on the
     * simulated noise in QuadSpeedTest; the real clips on the scoreboard must stay straight.
     */
    private const val F_MIN = 14.0

    /** Under this a "bend" is not worth drawing; over the max it is not a cricket ball. */
    internal const val MIN_SWING_M = 0.05
    /*
     * 1.5°, not 1: a pace ball in the 120 fps net session (net03) read -1.2° — seam movement
     * or noise, either way not the turn a spinner means (3-10°).
     */
    internal const val MIN_TURN_DEG = 1.5
    private const val MIN_TURN_SHIFT_M = 0.03

    /*
     * Big swing is ~0.8 m over the flight at 130 km/h (0.5 s): 2·0.8/0.5² ≈ 6.4 m/s².
     * A slower ball swinging as much needs less. 12 leaves room and refuses junk.
     */
    internal const val MAX_SWING_ACCEL = 12.0

    /** The biggest leg-break turns ~12-15°; past this the "after" sightings are a bat or pad. */
    internal const val MAX_TURN_DEG = 20.0

    fun estimate(
        run: List<BallSighting>,
        quad: PitchQuad,
        bounce: Bounce?,
        frameAspect: Float,
    ): MetricValue = when (val result = fit(run, quad, bounce, frameAspect)) {
        is FitResult.Refused -> MetricValue.Unavailable(result.reason)
        is FitResult.Ok -> result.flight.shownKmh?.let { kmh ->
            MetricValue.Estimated(
                kmh,
                "km/h",
                "release speed, from the pitch corners (camera %.1f m up) and the ball's drag"
                    .format(result.flight.cameraHeightM),
            )
        } ?: MetricValue.Unavailable(result.flight.whyNoSpeed)
    }

    /** Search either side of the bounce finder's moment, and in what steps. */
    private const val TB_SEARCH_MS = 40.0

    /*
     * A BALL COMES DOWN TO THE PITCH AND GOES UP OFF IT. Unchecked, the search over bounce
     * moments found a "flight" for a full ball whose bounce was never seen (4K net clip,
     * 2026-10-12) by pitching it just after release and treating the whole descent as the
     * leg AFTER the bounce — a ball still falling once it has bounced — and fitted it better
     * than the real answer: "pitched 21.9 m up". Coming down into the bounce and, when there
     * is a leg after it, climbing out of it, are now required of every candidate.
     */
    private fun physical(v: DoubleArray): Boolean {
        if (v.size < 5 || v[4] <= 0.0) return false
        // ...and lands where a delivery can: the refusal below used to see only the single
        // best candidate, so one out of range threw away every one that was not.
        if (v[1] < MIN_BOUNCE_ALONG_M || v[1] > maxBounceAlongM()) return false
        return v.size < 8 || v[7] > 0.0
    }

    /*
     * A BOWLED BALL IS NEVER BEHIND THE BOWLER'S STUMPS. Filmed from behind the bowler, a ball
     * lost before it pitches fits two ways nearly as well: the delivery it was, and a slow lob
     * near the lens pitching under the bowler. In a simulated full tennis ball (2026-11-20)
     * the lob fitted the sightings better by a hair — and put the ball 30 m from the striker,
     * ten metres behind the bowler, when it was first seen. Where it was at its first
     * sighting has to be in front of the bowler's stumps.
     */
    private fun inFrontOfTheBowler(fit: Solved, firstFromBounceMs: Double, dragK: Double): Boolean {
        val v = fit.v
        val s = firstFromBounceMs / 1000.0
        if (s > 0) return true
        val y = v[1] + v[3] * Drag.tau(s, dragK * hypot(v[2], v[3]))
        return y <= PitchGround.pitchLengthM + BEHIND_BOWLER_SLACK_M
    }

    /** A ball first seen just as it leaves a hand reaching back over the stumps. */
    private const val BEHIND_BOWLER_SLACK_M = 0.6

    /** The share of its pace along and across the pitch a ball keeps off the bounce. */
    internal const val PACE_KEPT_OFF_PITCH = 0.88

    /** How strongly "it was at the stumps then" counts against one sighting's miss, in metres. */
    private const val STUMPS_WEIGHT = 12.0

    /** Either side of the lowest point in the picture, when the ball is seen to climb after it. */
    private const val TURN_SEARCH_MS = 60.0

    /**
     * When the sightings come down the picture and clearly go back up it — at least
     * [TURN_MIN_AFTER] sightings after the lowest, climbing [TURN_MIN_RISE] of the frame —
     * the time of the lowest one; else null. Picture y grows downwards.
     */
    private fun pictureBounceMs(run: List<BallSighting>): Double? {
        if (run.size < MIN_PRE_BOUNCE + TURN_MIN_AFTER) return null
        val low = run.indices.maxByOrNull { run[it].y } ?: return null
        if (low < MIN_PRE_BOUNCE || run.size - 1 - low < TURN_MIN_AFTER) return null
        val fell = run[low].y - run.first().y
        val rose = run[low].y - run.subList(low + 1, run.size).minOf { it.y }
        if (fell < TURN_MIN_RISE || rose < TURN_MIN_RISE) return null
        return run[low].timestampMs.toDouble()
    }

    private const val TURN_MIN_AFTER = 4

    private const val FALLING_MIN_POINTS = 8

    /** "Still coming down at the end": its last sightings within this of its lowest (frame heights). */
    private const val FALLING_TOL = 0.004f
    private const val TURN_MIN_RISE = 0.01f
    private const val TB_STEP_MS = 2.0

    /** The whole-flight search, when no bounce was found to start from. */
    private const val TB_SCAN_STEP_MS = 8.0

    /** How far past the last sighting the bounce may be extrapolated. */
    private const val EXTRAPOLATE_BOUNCE_MS = 600.0

    /** Which sideways bends a fit is allowed. See [bend]. */
    private data class Bends(val swing: Boolean, val turn: Boolean) {
        companion object {
            val NONE = Bends(swing = false, turn = false)
        }
    }

    /**
     * A solved flight: [v] is bx, by, vx, vy, vz and — with a leg after the bounce — vx', vy',
     * vz'. [swingAccel] is the sideways pull before the bounce (0 when not fitted). [rss] is the
     * summed squared miss over [rows] rows, [unknowns] of them free, [extraRows] not sightings.
     */
    private class Solved(
        val v: DoubleArray,
        val swingAccel: Double,
        val rss: Double,
        val rows: Int,
        val unknowns: Int,
        val extraRows: Int,
        /** Each width row's miss, as a share of the distance it gave (+ = fitted farther). */
        val sizeMisses: Map<Long, Double> = emptyMap(),
        /** How far from the lens it put each sighting, metres. */
        val away: DoubleArray? = null,
    ) {
        val error: Double get() = rss / rows
    }

    /**
     * One flight through the rays, for a given bounce moment [tb]. Unknowns, all linear:
     * bounce place (bx, by); before it vx, vy and vz (vz positive = coming down); after it
     * the climb vz' (vz' positive = going up) — and, as [bends] allows, a sideways pull before
     * the bounce (swing) and the ball's own sideways speed after it (turn). Null when the
     * before or after side is too thin to fit.
     */
    /**
     * [fitFlight] with air drag: its rate depends on the speed being solved for, so the steady
     * fit seeds it and a few rounds settle it (each moves the pace by well under 1% after the
     * second on the simulated balls). [dragK] 0 is the steady fit, once.
     */
    private fun fitDragged(
        points: List<BallSighting>,
        camera: PitchCamera,
        tb: Double,
        reachedStumpsMs: Double?,
        bends: Bends,
        dragK: Double,
        ranges: Map<Long, Ranged> = emptyMap(),
        /** Gravity's pull as a share of the real one: see [weigh]. */
        fall: Double = 1.0,
    ): Solved? {
        fun once(used: Map<Long, Ranged>): Solved? {
            var fit = fitFlight(points, camera, tb, reachedStumpsMs, bends, 0.0, used, fall) ?: return null
            repeat(DRAG_ROUNDS) {
                val pace = hypot(fit.v[2], fit.v[3])
                if (!pace.isFinite() || pace <= 0.0) return fit
                fit = fitFlight(points, camera, tb, reachedStumpsMs, bends, dragK * pace, used, fall, fit.away) ?: return null
            }
            return fit
        }
        /*
         * A width that disagrees with the flight the rest make is a ball still in the hand, a
         * ball against a moving arm, a patch of net: the worst one goes and the flight is fitted
         * again, while it is out by more than [SIZE_OUTLIER] and enough widths are left.
         */
        var used = ranges.filterKeys { k -> points.any { it.timestampMs == k } }
        var fit = once(used) ?: return null
        while (used.size > SIZE_MIN_KEPT) {
            // Out against the OTHER widths, not against the fit: a flight gravity placed wrong
            // disagrees with every width alike, and that is what the widths are there to fix.
            val misses = fit.sizeMisses.values.sorted()
            val middle = misses.getOrNull(misses.size / 2) ?: break
            val worst = fit.sizeMisses.maxByOrNull { abs(it.value - middle) } ?: break
            if (abs(worst.value - middle) <= SIZE_OUTLIER) break
            used = used - worst.key
            fit = once(used) ?: return null
        }
        return fit
    }

    /*
     * THE BALL'S WIDTH NEAR THE LENS, AS A DISTANCE. [BallSizer] measures it at full resolution;
     * through the lens and the ball's real size it is how far from the lens the ball was, the
     * one thing the picture cannot otherwise say along a flat line of sight. Only widths big
     * enough to be a measurement are used: under ~8 px a pixel is more than an eighth of it.
     */
    /** A distance from the ball's width, and its own error as a share of it. */
    internal class Ranged(val rangeM: Double, val sigma: Double)

    private fun sizeRanges(run: List<BallSighting>, camera: PitchCamera, ball: BallDrag): Map<Long, Ranged> {
        val f = camera.focalFw
        if (f <= 0) return emptyMap()
        return run.mapNotNull { s ->
            val d = s.diameterFw?.toDouble()?.takeIf { it >= SIZE_MIN_FW } ?: return@mapNotNull null
            // Off the axis the ball's width across the line of sight is seen through 1/cos.
            val r = BallSizer.rangeM(d, f, ball.diameterM) / camera.cosOffAxis(s.x.toDouble(), s.y.toDouble())
            /*
             * NEAR AND FAR BOTH COUNT. The far end is where depth is lost (a flat line of sight),
             * so a 5 px width there matters as much as a 15 px one near the lens — it just carries
             * a pixel's error, which is a bigger share of a small ball.
             */
            val px = d * SIZE_FRAME_PX
            s.timestampMs to Ranged(r, maxOf(SIZE_SIGMA, SIZE_PX_ERR / px))
        }.toMap()
    }

    /** Narrowest width used, in frame widths (~3.5 px at 720 wide, the ball at the far stumps). */
    internal const val SIZE_MIN_FW = 0.0048
    /** Frame widths in pixels where widths are measured (the 720-wide upright analysis frame). */
    private const val SIZE_FRAME_PX = 720.0
    /** A width's error at best, as a share of the distance, and in pixels for small balls. */
    private const val SIZE_SIGMA = 0.06
    private const val SIZE_PX_ERR = 1.2
    /*
     * A sighting's miss in the cross-product rows is metres off its ray: a pixel at a few
     * metres is ~5 mm. A width row's miss is relative; dividing by its own error puts the two
     * on one footing.
     */
    private const val SIZE_RAY_M = 0.005
    private const val SIZE_OUTLIER = 0.35

    private const val SIZE_MIN_KEPT = 2

    private const val DRAG_ROUNDS = 5

    /** The distance a row's miss is quoted at: metres off the ray, as if [AWAY_M] from the lens. */
    private const val AWAY_M = 10.0
    private const val AWAY_MIN_M = 1.0
    private const val AWAY_MAX_M = 40.0
    /** A tracked ball's usual miss at [AWAY_M]: a pixel at 720 wide (the 4K clips' median is 1.6). */
    private const val RAY_NOISE_M = 0.0065
    private const val NOISE_SAY = 10.0

    private fun fitFlight(
        points: List<BallSighting>,
        camera: PitchCamera,
        tb: Double,
        reachedStumpsMs: Double?,
        bends: Bends,
        kappa: Double,
        ranges: Map<Long, Ranged> = emptyMap(),
        fall: Double = 1.0,
        /*
         * HOW FAR FROM THE LENS EACH SIGHTING WAS, from the round before. A sighting is wrong by
         * an ANGLE (a pixel), but the rows below are metres off its ray, and a pixel is ten
         * times the metres at the far stumps that it is by the lens. Left in metres, a flight
         * nearer the lens misses by less whatever the ball did, so noise pulled every ball
         * nearer and slower: 8-14% slow in simulation, and the 4K clips 5-16% slow, worse with
         * fewer frames. Each row is divided by its distance, so the miss is the angle.
         */
        away: DoubleArray? = null,
    ): Solved? {
        val kappaOut = kappa * PACE_KEPT_OFF_PITCH
        val before = points.count { it.timestampMs <= tb }
        val after = points.size - before
        if (before < MIN_PRE_BOUNCE) return null
        /*
         * AFTER THE BOUNCE THE BALL KEEPS ITS PACE DOWN THE PITCH. Its own across-and-along
         * speed after the bounce used to be three more unknowns, and seen from behind the
         * bowler — where along-the-pitch is depth, the axis one camera sees worst — it came
         * out pointing back at the bowler on a 4K net clip with twenty clean sightings after
         * the bounce, so the leg was thrown away and the path was projected into the stumps.
         * Off the pitch a ball loses some pace, so its speed down the pitch is the incoming
         * one scaled by [PACE_KEPT_OFF_PITCH], and the climb off the pitch is solved. Across
         * the pitch it keeps its line too, unless [bends] lets turn be solved (see [bend]).
         */
        val hasAfter = after >= 2
        if (bends.turn && !hasAfter) return null
        var n = if (hasAfter) 6 else 5
        val swingCol = if (bends.swing) n++ else -1
        val turnCol = if (bends.turn) n++ else -1
        val c = camera.centre
        val up = camera.up
        val ata = Array(n) { DoubleArray(n) }
        val atb = DoubleArray(n)
        val rows = ArrayList<Pair<DoubleArray, Double>>()
        // Width rows, kept apart to report how far each is out once solved.
        val sizeRows = ArrayList<Triple<Long, DoubleArray, Double>>()
        val sizeWeights = ArrayList<Double>()
        val offsets = arrayOfNulls<Pair<DoubleArray, Array<DoubleArray>>>(points.size)
        for ((index, sighting) in points.withIndex()) {
            val s = (sighting.timestampMs - tb) / 1000.0
            if (s > 0 && !hasAfter) continue
            val level = away?.get(index)?.let { AWAY_M / it } ?: 1.0
            val d = camera.ray(sighting.x.toDouble(), sighting.y.toDouble())
            // With drag the ball's own clock runs slower than the steady one: see [Drag].
            val k = if (s <= 0) kappa else kappaOut
            val t = Drag.tau(s, k)
            // P - C = a + J u, J is 3 x n.
            val a = doubleArrayOf(-c[0], -c[1], up * (-G * fall * Drag.fall(s, k)) - c[2])
            val j = Array(3) { DoubleArray(n) }
            j[0][0] = 1.0
            j[1][1] = 1.0
            if (s <= 0) {
                j[0][2] = t; j[1][3] = t; j[2][4] = -up * t
                if (swingCol >= 0) j[0][swingCol] = s * s / 2.0
            } else {
                if (turnCol >= 0) j[0][turnCol] = t else j[0][2] = PACE_KEPT_OFF_PITCH * t
                j[1][3] = PACE_KEPT_OFF_PITCH * t; j[2][5] = up * t
            }
            offsets[index] = a to j
            // cross(a + J u, d) = 0  →  ([d]x J) u = cross(a, d)
            val rhs = PitchCamera.cross(a, d)
            val skew = arrayOf(
                doubleArrayOf(0.0, -d[2], d[1]),
                doubleArrayOf(d[2], 0.0, -d[0]),
                doubleArrayOf(-d[1], d[0], 0.0),
            )
            for (row in 0 until 3) {
                val coeff = DoubleArray(n) { k -> level * (skew[row][0] * j[0][k] + skew[row][1] * j[1][k] + skew[row][2] * j[2][k]) }
                val right = level * rhs[row]
                rows.add(coeff to right)
                for (p in 0 until n) {
                    atb[p] += coeff[p] * right
                    for (q in 0 until n) ata[p][q] += coeff[p] * coeff[q]
                }
            }
            // How far along its ray it was, from its width: d.(a + J u) = r, as a share of r.
            ranges[sighting.timestampMs]?.let { g ->
                val r = g.rangeM
                val coeff = DoubleArray(n) { k -> (d[0] * j[0][k] + d[1] * j[1][k] + d[2] * j[2][k]) / r }
                val rhsR = (r - (d[0] * a[0] + d[1] * a[1] + d[2] * a[2])) / r
                sizeRows += Triple(sighting.timestampMs, coeff, rhsR)
                sizeWeights += SIZE_RAY_M / g.sigma
            }
        }
        for ((i, row) in sizeRows.withIndex()) {
            val (_, coeff0, rhs0) = row
            val weight = sizeWeights[i]
            val coeff = DoubleArray(n) { coeff0[it] * weight }
            val rhs = rhs0 * weight
            rows.add(coeff to rhs)
            for (p in 0 until n) {
                atb[p] += coeff[p] * rhs
                for (q in 0 until n) ata[p][q] += coeff[p] * coeff[q]
            }
        }
        /*
         * THE BALL WAS AT THE STUMPS WHEN IT REACHED THEM. From behind the bowler the far end
         * is depth, the axis one camera sees worst, and with the ball lost at the bounce a
         * flight pitched 6 m short and slow fitted the sightings as well as one pitched at
         * the stumps and quick: the same 4K delivery read 68, 95 and 99 km/h as the frames
         * were shrunk three slightly different ways. Seen entering the stumps' outline, the
         * ball was on their line (0 m) at that moment — one strong equation that pins the
         * distance against the time, and with it both the speed and where it pitched.
         */
        var extraRows = sizeRows.size
        if (reachedStumpsMs != null) {
            val s = (reachedStumpsMs - tb) / 1000.0
            val coeff = DoubleArray(n)
            coeff[1] = STUMPS_WEIGHT
            coeff[3] = STUMPS_WEIGHT * (if (s <= 0) Drag.tau(s, kappa) else PACE_KEPT_OFF_PITCH * Drag.tau(s, kappaOut))
            val rhs = 0.0
            rows.add(coeff to rhs)
            extraRows++
            for (p in 0 until n) {
                atb[p] += coeff[p] * rhs
                for (q in 0 until n) ata[p][q] += coeff[p] * coeff[q]
            }
        }
        val u = solve(ata, atb) ?: return null
        var rss = 0.0
        for ((coeff, rhs) in rows) {
            var r = -rhs
            for (k in 0 until n) r += coeff[k] * u[k]
            rss += r * r
        }
        val full = if (hasAfter) {
            val outVx = if (turnCol >= 0) u[turnCol] else PACE_KEPT_OFF_PITCH * u[2]
            doubleArrayOf(u[0], u[1], u[2], u[3], u[4], outVx, PACE_KEPT_OFF_PITCH * u[3], u[5])
        } else {
            u.copyOf(5)
        }
        val distances = DoubleArray(points.size) { i ->
            val (a, j) = offsets[i] ?: return@DoubleArray AWAY_M
            var sq = 0.0
            for (axis in 0 until 3) {
                var p = a[axis]
                for (k in 0 until n) p += j[axis][k] * u[k]
                sq += p * p
            }
            sqrt(sq).coerceIn(AWAY_MIN_M, AWAY_MAX_M)
        }
        val misses = sizeRows.associate { (ts, coeff, rhs) ->
            var r = -rhs
            for (k in 0 until n) r += coeff[k] * u[k]
            ts to r
        }
        return Solved(full, if (swingCol >= 0) u[swingCol] else 0.0, rss, rows.size, n, extraRows, misses, distances)
    }

    /** Gaussian elimination with partial pivoting; null when singular. */
    private fun solve(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val m = Array(n) { r -> DoubleArray(n + 1) { k -> if (k < n) a[r][k] else b[r] } }
        val scale = a.maxOf { row -> row.maxOf { abs(it) } }.coerceAtLeast(1e-300)
        for (col in 0 until n) {
            val pivot = (col until n).maxByOrNull { abs(m[it][col]) } ?: return null
            if (abs(m[pivot][col]) < 1e-12 * scale) return null
            val tmp = m[col]; m[col] = m[pivot]; m[pivot] = tmp
            for (r in 0 until n) {
                if (r == col) continue
                val factor = m[r][col] / m[col][col]
                if (factor == 0.0) continue
                for (k in col..n) m[r][k] -= factor * m[col][k]
            }
        }
        return DoubleArray(n) { m[it][n] / m[it][it] }
    }
}

/** A point over the pitch, in metres: x across, y from the striker's stumps, z UP. */
data class Point3(val x: Double, val y: Double, val z: Double)

/**
 * One delivery as a path through the air, fitted by [QuadSpeed].
 *
 * Ballistic either side of the bounce: steady speed over the ground, gravity on the height.
 * The "out" leg is null when too little was seen after the bounce to fit one.
 */
data class Flight3d(
    val bounceX: Double,
    val bounceY: Double,
    val bounceMs: Double,
    val inVx: Double,
    val inVy: Double,
    /** Positive = coming down at the bounce. */
    val inVzDown: Double,
    val outVx: Double?,
    val outVy: Double?,
    /** Positive = going up off the bounce. */
    val outVzUp: Double?,
    val firstSeenMs: Double,
    val lastSeenMs: Double,
    val cameraHeightM: Double,
    /** The ball, for how fast it slows in the air. See [BallDrag]. */
    val ball: BallDrag = BallDrag.LEATHER,
    /**
     * Sideways pull before the bounce, m/s² (+ = towards +x): swing or drift. 0 when the
     * sightings did not show one — see [QuadSpeed]'s bend test. [inVx] is the sideways speed
     * AT the bounce, so the path into it is a parabola over the ground ending on that line.
     */
    val inAx: Double = 0.0,
    /** Whether [outVx] was solved on its own (the ball turned) rather than kept on the line in. */
    val turnFitted: Boolean = false,
    /**
     * Air drag the flight was FITTED with, per metre ([BallDrag.perMetre]); 0 for a steady pace.
     * With drag, [inVx]/[inVy]/[inVzDown] are the ball's speeds AT the bounce — its slowest in
     * the air — and the path before it is the slowing one (see [Drag]).
     */
    val dragK: Double = 0.0,
    /** How fast it fell, as a share of gravity: under 1 a floating ball, over 1 a dipping one. */
    val fall: Double = 1.0,
    /** How unsure the speed is, as a share of it (see QuadSpeed.weigh); null = not worked out. */
    val speedDoubt: Double? = null,
) {
    /** How fast drag bites into the leg in and the leg out, per second: k × speed at the bounce. */
    private val kIn: Double get() = dragK * hypot(inVx, inVy)
    private val kOut: Double get() = dragK * hypot(legVx, legVy)

    /**
     * The average speed over the ground from the hand to the bounce. For a steady-pace fit that
     * is just its pace; with drag, the ground covered over the time it took.
     */
    val groundKmh: Double
        get() {
            if (dragK <= 0.0 || inVy >= 0.0) return hypot(inVx, inVy) * 3.6
            val s = (releaseMs - bounceMs) / 1000.0
            if (s >= -1e-3) return hypot(inVx, inVy) * 3.6
            val p = at(releaseMs)
            return hypot(p.x - bounceX, p.y - bounceY) / -s * 3.6
        }

    /**
     * When the ball was [along] metres from the striker's stumps — on the leg in when that is
     * at or before the bounce, else on the leg out (seen or projected); null when it never is.
     */
    fun msAt(along: Double): Double? {
        val tau = if (along >= bounceY) {
            if (inVy >= 0) return null
            (along - bounceY) / inVy
        } else {
            if (legVy >= 0) return null
            (along - bounceY) / legVy
        }
        val s = if (along >= bounceY) Drag.sOf(tau, kIn) else Drag.sOf(tau, kOut)
        return if (s.isFinite()) bounceMs + s * 1000.0 else null
    }

    /** Release speed — what a speed gun reads — for [ball]. Every readout shows this one. */
    val speedKmh: Double get() = releaseKmh(this)

    /**
     * The speed to SHOW: [speedKmh] when it is one [ball] can really be bowled at. Carrying a
     * light ball's pace back to the hand multiplies any error in the fit (tennis drag adds
     * ~17%+), so when the release reads impossibly fast the measured average over the ground
     * is shown instead; when even that is beyond the ball, the speed is wrong and none is
     * shown — line and length still stand. Every readout uses this, never [speedKmh].
     *
     * Nor is one shown when the picture allows speeds too far apart ([speedUnsure]).
     */
    val shownKmh: Double?
        get() {
            if (speedUnsure) return null
            val max = ball.maxKmh
            val release = speedKmh
            if (release.isFinite() && release in QuadSpeed.MIN_KMH..max) return release
            val ground = groundKmh
            return if (ground.isFinite() && ground in QuadSpeed.MIN_KMH..max) ground else null
        }

    /** What to tell the user when [shownKmh] is null. */
    val whyNoSpeed: String
        get() = if (speedUnsure) "needs more of the flight in view to be sure of the speed"
        else "the fit read faster than a ${ball.label.lowercase()} ball can be bowled"

    /** The sightings fit speeds more than [QuadSpeed.MAX_SPEED_DOUBT] apart: no one number is honest. */
    val speedUnsure: Boolean get() = (speedDoubt ?: 0.0) > QuadSpeed.MAX_SPEED_DOUBT

    /** Whether the leg after the bounce was SEEN and fitted (else it is projected). */
    val hasOutLeg: Boolean get() = outVx != null && outVy != null && outVzUp != null

    /*
     * OFF THE PITCH, SEEN OR PROJECTED. Filmed from behind the bowler the ball is often lost
     * at the bounce — a yorker into the stumps gave two sightings after it on a real 4K clip —
     * and with no leg after the bounce the delivery could not be judged at all: "not judged"
     * in the 3D stadium for a ball that hit the stumps. Like ball-tracking systems, the
     * flight is carried on as a ball comes off a pitch: same line, [QuadSpeed.PACE_KEPT_OFF_PITCH]
     * of the pace, rising at [RESTITUTION] of the speed it came down at.
     */
    internal val legVx: Double get() = outVx ?: QuadSpeed.PACE_KEPT_OFF_PITCH * inVx
    internal val legVy: Double get() = outVy ?: QuadSpeed.PACE_KEPT_OFF_PITCH * inVy
    private val legVzUp: Double get() = outVzUp ?: RESTITUTION * inVzDown

    /** Where the ball was at [ms] on the sightings' clock. Height never below the grass. */
    fun at(ms: Double): Point3 {
        val s = (ms - bounceMs) / 1000.0
        return if (s <= 0) {
            val t = Drag.tau(s, kIn)
            Point3(bounceX + inVx * t + inAx * s * s / 2, bounceY + inVy * t, (-inVzDown * t - G * fall * Drag.fall(s, kIn)).coerceAtLeast(0.0))
        } else {
            val t = Drag.tau(s, kOut)
            Point3(bounceX + legVx * t, bounceY + legVy * t, (legVzUp * t - G * fall * Drag.fall(s, kOut)).coerceAtLeast(0.0))
        }
    }

    /**
     * When it was let go, near enough: the in-leg run back to the bowler's release spot, but
     * never more than [MAX_BACKFILL_MS] before it was first seen. Drawn, not measured.
     */
    val releaseMs: Double
        get() {
            val back = msAt(releaseY) ?: bounceMs
            return maxOf(back, firstSeenMs - MAX_BACKFILL_MS).coerceAtMost(firstSeenMs)
        }

    /** When it reaches the stumps' line — on the seen leg, or the projected one. */
    val stumpsMs: Double?
        get() {
            // Pitched at or behind the line: it got there on the way down.
            return msAt(0.0)
        }

    /**
     * How far swing moved it sideways by the bounce, against the straight line it was
     * released on, in metres (+ = towards +x). 0 when no swing was fitted.
     */
    val swingM: Double
        get() {
            val s = (bounceMs - releaseMs) / 1000.0
            return inAx * s * s / 2
        }

    /** Degrees it changed direction at the bounce (+ = towards +x); 0 when it kept its line. */
    val turnDeg: Double get() = if (turnFitted) QuadSpeed.turnDegrees(inVx, inVy, legVx, legVy) else 0.0

    /** Where it would have crossed the striker's stump line, in 3D. */
    val atStumps: Point3? get() = stumpsMs?.let(::at)

    /** Whether that crossing is on the wicket, ball radius included. */
    val hitsStumps: Boolean?
        get() = atStumps?.let {
            abs(it.x) <= LbwProjector.HITTING_LIMIT_M && it.z <= LbwProjector.OVER_THE_TOP_M
        }

    internal companion object {
        const val G = 9.81
        const val RELEASE_Y_M = 18.4

        /** Where the hand lets go on the pitch being filmed: as far in front of the bowler's stumps as on a full one. */
        val releaseY: Double get() = PitchGround.pitchLengthM - (PitchGeometry.STUMPS_TO_STUMPS_M - RELEASE_Y_M)
        const val MAX_BACKFILL_MS = 400.0
        /** How fast a ball climbs off a pitch, as a share of how fast it came down. */
        const val RESTITUTION = 0.5
    }
}


/**
 * A BALL THAT SLOWS IN THE AIR, IN CLOSED FORM.
 *
 * Quadratic drag slows a ball along its path as dv/dt = −k·v²: with v_b its speed at the
 * bounce and κ = k·v_b, its speed s seconds from the bounce is v_b / (1 + κs), and the ground
 * it covers is v_b·[tau]. The same drag holds the fall back — dv_z/dt = −g − k·v·v_z — and its
 * integrating factor is (1 + κs) again, so the height carries gravity through [fall] instead
 * of s²/2. Both are exact for that law with v taken as the speed along the ground, and both
 * become the steady-pace parabola as κ → 0.
 *
 * Why it is in the fit (bowling session, 2026-11-19): a tennis ball loses ~30% of its pace
 * over a pitch. Filmed from behind the bowler and lost before it pitched, a steady-pace fit
 * read that slowing as a ball dropping short — full balls at the stumps came out "pitched
 * 12-14 m" in simulation and "short" on every ball of the session.
 */
internal object Drag {
    /** The "steady-pace seconds" s seconds from the bounce stand for: ln(1 + κs)/κ. */
    fun tau(s: Double, kappa: Double): Double {
        if (kappa <= 1e-9) return s
        val x = kappa * s
        if (abs(x) < 1e-4) return s * (1 - x / 2 + x * x / 3)
        return ln(max(1 + x, MIN_ARG)) / kappa
    }

    /** Inverse of [tau]: the real seconds from the bounce for steady-pace seconds [t]. */
    fun sOf(t: Double, kappa: Double): Double {
        if (kappa <= 1e-9) return t
        val x = kappa * t
        if (abs(x) < 1e-4) return t * (1 + x / 2 + x * x / 6)
        return (exp(x) - 1) / kappa
    }

    /** Gravity's share of the height s seconds from the bounce, in place of s²/2. */
    fun fall(s: Double, kappa: Double): Double {
        if (kappa <= 1e-9) return s * s / 2
        val x = kappa * s
        if (abs(x) < 1e-3) return s * s / 2 - kappa * s * s * s / 6
        return s * s / 4 + (s / kappa - ln(max(1 + x, MIN_ARG)) / (kappa * kappa)) / 2
    }

    /** The ball's speed (along the ground) s seconds from the bounce, as a share of it there. */
    fun paceShare(s: Double, kappa: Double): Double = 1.0 / max(1 + kappa * s, MIN_ARG)

    private const val MIN_ARG = 0.05
}
