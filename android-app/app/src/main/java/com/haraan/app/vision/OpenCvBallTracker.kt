package com.haraan.app.vision

import android.util.Log
import org.opencv.android.OpenCVLoader
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfFloat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Ball tracking by classical computer vision, running while the delivery is filmed.
 *
 * THE PREMISE. Between two frames thirty milliseconds apart, almost nothing on a cricket
 * field changes except the ball. Bowler and batter move slowly and largely; the ball moves
 * fast and small. The tracker isolates motion disturbances in a frame difference, filters
 * out large human body clusters, and requires multi-frame temporal ballistic consistency
 * before confirming and emitting a track.
 *
 * THE PIPELINE:
 *
 *     luma → downscale → blur → frame difference → threshold → morphology
 *          → contours → body cluster exclusion → size filter → shape filter
 *          → multi-candidate hypothesis evaluation → state machine → candidate
 *
 * STATE MACHINE:
 *     LOST → TENTATIVE (accumulating speed & direction) → CONFIRMED (ballistic flight)
 *          → TEMPORARILY_LOST (coasting along extrapolated path) → REACQUIRE / LOST
 *
 * Nothing here interpolates and nothing smooths. Every coordinate returned was measured.
 */
class OpenCvBallTracker(
    /**
     * Analysis width. The camera records 1080p; this does not analyse it.
     *
     * A cricket ball at 480px wide is still several pixels across — enough to find, cheap
     * enough to process inside a frame interval on a mid-range phone. Recording quality is
     * untouched: this is a separate, smaller stream.
     */
    private val analysisWidth: Int = 480,
) : CricketVisionEngine {

    /*
     * THE FRAME TO DIFFERENCE AGAINST IS A TIME AGO, NOT A FRAME AGO.
     *
     * Everything below was tuned at 30 fps, where a ball moves its own width or more between
     * frames and the difference shows it whole. Run over a 120 fps net clip (2026-10-11) the
     * far ball moved 1-3 px a frame — less than itself — and the difference was a sliver at
     * its leading edge, thrown out as too small or not round on every frame of the second
     * half of the flight. So each frame is compared with the newest one at least
     * [DIFF_SPAN_MS] older: the previous frame at 30 fps, as before; three back at 120.
     */
    private val recent = ArrayDeque<Pair<Long, Mat>>()

    private fun forgetRecent() {
        for ((_, m) in recent) m.release()
        recent.clear()
    }

    /*
     * HOW FINELY TO LOOK.
     *
     * At 480 wide (detail 1) a ball near the far stumps is two or three pixels after the
     * blur, and much past 12 m it is gone. 1.5 analyses 720 wide: the same ball is half as
     * big again across and more than twice the pixels, at 2.25 times the work. A phone that
     * can afford it is given it by the camera screen; one that cannot is stepped back.
     */
    @Volatile private var detail = 1.0
    @Volatile private var pendingDetail: Double? = null
    private var areaScale = 1.0
    private var bodyMargin = 4

    /** The analysis resolution as a multiple of the 480-wide baseline. Takes effect next frame. */
    fun setDetail(factor: Double) {
        val f = factor.coerceIn(1.0, MAX_DETAIL)
        if (f != detail) pendingDetail = f
    }

    /** The detail in use now. */
    fun detail(): Double = detail

    /*
     * FILMED FROM BEHIND THE BOWLER: A CORRIDOR AND A DESTINATION.
     *
     * Behind the bowler's arm the ball travels AWAY from the lens. On a real net video
     * (2026-10-11, batter's stumps ~20 m off) it was 3-4 px across in the 480-wide analysis
     * and crossed the picture at under half the speed floor — while the bowler's knee,
     * swinging through at ball-like speed and roundness, was what got followed. Two facts
     * about this view fix that:
     *
     *   the ball only ever travels the strip between the bowler's hand and the batter's
     *   stumps, so that strip is analysed at full resolution instead of the whole frame
     *   at a third of it — the ball is ~2.7x bigger in pixels for about the same work;
     *
     *   a delivery is heading for the batter's stumps. A slow candidate is believed only
     *   when it moves towards them, and a new track is only promoted to "the ball" when
     *   its overall direction points at them. Knees and arms swing every which way.
     *
     * Set by the camera screen only when the locked wicket is far (the bowler's-end view).
     * Normalised upright coordinates; null for either means the whole-frame behaviour.
     */
    private class Corridor(val left: Float, val top: Float, val right: Float, val bottom: Float)

    @Volatile private var pendingCorridor: Pair<Corridor?, Point2?>? = null
    private var corridor: Corridor? = null
    private var target: Point2? = null
    /** Upright width over height of the whole frame; for angles in a non-square picture. */
    private var frameAspect = 9f / 16f

    /**
     * Analyse only [left]..[right] x [top]..[bottom] of the upright frame (normalised), at up
     * to full resolution, and expect deliveries to head for [towards]. Pass nulls to go back
     * to the whole frame. Takes effect on the next frame.
     */
    fun setCorridor(left: Float?, top: Float?, right: Float?, bottom: Float?, towards: Point2?) {
        val c = if (left == null || top == null || right == null || bottom == null) {
            null
        } else {
            Corridor(left.coerceIn(0f, 1f), top.coerceIn(0f, 1f), right.coerceIn(0f, 1f), bottom.coerceIn(0f, 1f))
                .takeIf { it.right - it.left > 0.05f && it.bottom - it.top > 0.05f }
        }
        val same = c?.let { n -> corridor?.let { o -> n.left == o.left && n.top == o.top && n.right == o.right && n.bottom == o.bottom } }
            ?: (corridor == null)
        if (same && towards == target) return
        pendingCorridor = c to towards
    }

    /*
     * A FLIGHT IS NOT LOST BY WHAT COMES AFTER IT. The delivery is called a beat after the
     * ball's last sighting, and a new track starting in that beat — something at the far end,
     * a fielder — used to wipe the trail, so the delivery vanished before it could be called.
     * A trail of a real flight's length that a new track replaces is set aside here instead.
     */
    private var finished: List<BallSighting>? = null

    /** The last flight a newer track replaced, once; null when there is none. */
    fun takeFinished(): List<BallSighting>? = finished.also { finished = null }

    /** Test hook: told each frame's surviving candidates. Null in the app. */
    internal var debug: ((String) -> Unit)? = null

    /**
     * Every ball-like thing the last frame held, upright and normalised — the ball among them,
     * whichever the tracker settles on later. [BallSizer] measures each.
     */
    @Volatile
    var lastCandidates: List<Point2> = emptyList()
        private set

    /**
     * The frame [lastCandidates] belongs to. The list is left as it was on a frame that never
     * reached the candidate step (no older frame yet, camera shake, nothing moving), so a reader
     * that needs THIS frame's candidates — the scoreboard's detector recall — checks this first.
     */
    @Volatile
    var lastCandidatesMs: Long = Long.MIN_VALUE
        private set

    /** Each of [lastCandidates]' area in analysis pixels, same order. Set before the list itself. */
    @Volatile
    var lastCandidateAreas: IntArray = IntArray(0)
        private set

    /** True while analysing a corridor rather than the whole frame. */
    fun corridorActive(): Boolean = corridor != null

    /*
     * NIGHT. Under floodlights the picture flickers in bands ([BandFlicker]) and the raised gain
     * lifts sensor noise toward the fixed motion floor. Both are handled only when they are
     * measured, so a daylight frame goes through exactly as before.
     */
    /** The sensor's readout lines are the analysed picture's columns (portrait from a landscape sensor). */
    private var linesAreColumns = true
    private var scratchPrevBytes: ByteArray? = null
    private var scratchCurBytes: ByteArray? = null
    /** Frames whose flicker bands were measured and taken out, for the admin readout. */
    private var deflickeredFrames = 0
    /** This frame's motion floor: [MIN_MOTION_DIFF], higher when the sensor is noisy, lower when the scene is dark. */
    private var motionFloor = MIN_MOTION_DIFF
    /** The whole frame's mean brightness (0..255), sampled; 255 until measured, so nothing is lowered. */
    private var sceneMean = 255.0
    private var scratchLuma: Mat? = null
    private var scratchPacked: ByteArray? = null

    /**
     * The rotation the previous frame was turned by.
     *
     * A frame difference is only meaningful between two pictures of the same thing in the
     * same orientation. If the phone is turned mid-session the next frame arrives upright
     * by a different quarter turn, and differencing it against the last one would light up
     * the entire image — which the global-motion guard would then read as a camera shake
     * and blame, rather than the orientation change it is.
     */
    private var previousRotation: Int? = null

    private val sightings = mutableListOf<BallSighting>()
    private var framesSeen = 0
    private var framesWithCandidate = 0
    private var rejectedGlobalMotion = 0

    /*
     * THE EMPTY SCENE, learned.
     *
     * Frame differencing marks two places for every moving ball: where it is now, and where
     * it was a frame ago — the "ghost". Ghosts line up into a perfectly ball-like path one
     * frame behind the real one, and on a real throw (Realme RMX3933, 2026-10-09) the tracker
     * promoted that ghost path the moment the real one missed a frame, and reported where the
     * ball HAD been. A running model of the still background answers the one question the
     * difference cannot: is something actually there NOW? It is learned only from pixels
     * that are not moving, so a passing ball is never absorbed into it.
     */
    private var background: Mat? = null
    private var background8: Mat? = null
    private var backgroundFrames = 0
    private var rejectedGhost = 0
    private var rejectedSize = 0
    private var rejectedShape = 0
    private var rejectedTrajectory = 0
    private var rejectedStationary = 0
    private var rejectedCluster = 0
    /** Promotions held back because the trained detector did not see a ball ([aiAgrees]). */
    private var rejectedAi = 0
    /** Missed frames the trained detector filled in ([askAiWhereBallShouldBe]). */
    private var rescuedAi = 0
    /** The trained detector's feed, while [useBallCheck] and [BallCheck.installed]. */
    private var aiRunner: BallCheckRunner? = null

    /**
     * Ask the trained detector ([BallCheck]) before a track becomes the ball. Recorded videos
     * and, in debug builds with the switch on, the live camera. Without [BallCheck.installed]
     * (every release build) it changes nothing.
     */
    var useBallCheck = false

    /**
     * Most candidates scored a frame. ~1 ms each on the Motorola, so the live camera asks for
     * fewer than a recorded video, and those nearest a track in progress go first.
     */
    var ballCheckPerFrame = BallCheckRunner.MAX_PER_FRAME
    private var totalProcessingMs = 0L
    private var maxProcessingMs = 0L
    private var released = false

    // Tracking state model
    private var trackingState: TrackingState = TrackingState.LOST
    private val tentativeTracks = mutableListOf<TrackHypothesis>()
    private var confirmedTrack: TrackHypothesis? = null
    private var missedConfirmedFrames = 0

    val available: Boolean = ensureLoaded()

    override fun onFrame(
        luma: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int,
        rotationDegrees: Int,
        timestampMs: Long,
    ): BallSighting? {
        if (!available || released || width <= 0 || height <= 0) return null

        val startedAt = System.currentTimeMillis()
        try {
            val turn = ((rotationDegrees % 360) + 360) % 360
            pendingDetail?.let { next ->
                // A new resolution is a new picture: start the difference and the empty
                // scene again. The sightings so far are in frame units and stay valid.
                pendingDetail = null
                detail = next
                forgetRecent()
                forgetBackground()
                resetTrackingState()
            }
            pendingCorridor?.let { (c, t) ->
                pendingCorridor = null
                // Any change of what is analysed — into a corridor, out of one, or a different
                // one — starts the picture and the tracks again. Switching from the whole frame
                // into a corridor used to count as no change, and a track the whole-frame rules
                // had confirmed on the bowler's body survived and kept the real ball out.
                val o = corridor
                val moved = when {
                    c == null && o == null -> false
                    c == null || o == null -> true
                    else -> c.left != o.left || c.top != o.top || c.right != o.right || c.bottom != o.bottom
                }
                corridor = c
                target = t
                if (moved) {
                    forgetRecent()
                    forgetBackground()
                    resetTrackingState()
                }
            }
            areaScale = detail * detail
            bodyMargin = (4 * detail).toInt()
            if (nightHandling) sceneMean = sampledMean(luma, width, height, rowStride)
            val gray = toGray(luma, width, height, rowStride, turn) ?: return null
            framesSeen++
            frameGapMs = lastFrameMs?.let { timestampMs - it } ?: 0L
            lastFrameMs = timestampMs

            // The phone was turned. Start the difference again from this frame rather than
            // compare two orientations, and drop the track with it: a path that jumps a
            // quarter turn mid-flight is not one ball.
            if (previousRotation != null && previousRotation != turn) {
                forgetRecent()
                forgetBackground()
                resetTrackingState()
                sightings.clear()
            }
            previousRotation = turn

            // The trained detector, when switched on: keep this frame, and score the previous
            // frame's candidates now that the frame after them exists.
            val check = if (useBallCheck) BallCheck.installed else null
            if (check == null) {
                aiRunner = null
            } else {
                val runner = aiRunner?.takeIf { it.check === check } ?: BallCheckRunner(check, ballCheckPerFrame).also { aiRunner = it }
                runner.addFrame(luma, width, height, rowStride, turn, timestampMs)
                runner.scoreReady()
            }

            // A clock that ran backwards (a new clip, a seek) is a new picture.
            if (recent.isNotEmpty() && timestampMs <= recent.last().first) forgetRecent()
            val prev = recent.lastOrNull { timestampMs - it.first >= DIFF_SPAN_MS }?.second
            if (prev == null) {
                recent.addLast(timestampMs to gray)
                return null
            }

            // Under flicker this frame is brought to the older one's brightness, and kept that
            // way: the next frame is compared with it, and the empty scene is learned from it.
            val frame = if (nightHandling) deflicker(prev, gray) else gray
            val sighting = detect(prev, frame, timestampMs)
            learnBackground(frame)
            recent.addLast(timestampMs to frame)
            // Keep only what a later frame could still be compared with.
            while (recent.size > 1 && timestampMs - recent[1].first >= DIFF_SPAN_MS) recent.removeFirst().second.release()

            if (sighting != null) {
                framesWithCandidate++
                if (sightings.isEmpty() || sightings.last().timestampMs != sighting.timestampMs) {
                    sightings.add(sighting)
                }
            }
            return sighting
        } catch (t: Throwable) {
            // A vision failure must never take the recording down with it. The camera is
            // the product; this is an analysis layer bolted to the side of it.
            runCatching { Log.w(TAG, "frame analysis failed", t) }
            return null
        } finally {
            val elapsed = System.currentTimeMillis() - startedAt
            totalProcessingMs += elapsed
            if (elapsed > maxProcessingMs) maxProcessingMs = elapsed
        }
    }

    /**
     * Luma bytes into a downscaled, blurred, UPRIGHT greyscale Mat.
     *
     * Row stride is honoured rather than assumed equal to width: on many devices the
     * camera pads each row, and ignoring that shears the image diagonally — which then
     * looks exactly like fast horizontal motion and produces a beautiful false track.
     *
     * The turn is applied last, on the smallest image, because rotating 480px costs a
     * fraction of rotating a full sensor frame and the result is identical.
     */
    private fun toGray(
        luma: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int,
        turn: Int,
    ): Mat? {
        val packed = if (rowStride == width) {
            luma
        } else {
            // Reused between frames like [scratchLuma] beside it: a delivery is thirty
            // frames and a match is several hundred deliveries, and each of these was a
            // fresh quarter-megabyte array.
            val out = scratchPacked?.takeIf { it.size == width * height }
                ?: ByteArray(width * height).also { scratchPacked = it }
            for (row in 0 until height) {
                val from = row * rowStride
                if (from + width > luma.size) {
                    // Short buffer. Into a fresh array the rest was zeroes; into a reused
                    // one it is the previous frame, and differencing a frame against a
                    // seam of itself is a guaranteed false candidate.
                    return null
                }
                System.arraycopy(luma, from, out, row * width, width)
            }
            out
        }

        val full = scratchLuma ?: Mat(height, width, CvType.CV_8UC1).also { scratchLuma = it }
        if (full.rows() != height || full.cols() != width) {
            full.release()
            scratchLuma = Mat(height, width, CvType.CV_8UC1)
        }
        scratchLuma!!.put(0, 0, packed)

        linesAreColumns = turn == 90 || turn == 270
        val upW = if (turn == 90 || turn == 270) height else width
        val upH = if (turn == 90 || turn == 270) width else height
        frameAspect = upW.toFloat() / upH
        corridor?.let { c -> return corridorGray(scratchLuma!!, width, height, turn, c) }

        val scale = analysisWidth * detail / width
        if (scale >= 1.0) {
            // Already small enough; blur in place on a copy.
            val out = Mat()
            Imgproc.GaussianBlur(scratchLuma!!, out, Size(5.0, 5.0), 0.0)
            return upright(out, turn)
        }

        val small = Mat()
        Imgproc.resize(
            scratchLuma!!,
            small,
            Size(width * scale, (height * scale)),
            0.0,
            0.0,
            Imgproc.INTER_AREA,
        )
        val blurred = Mat()
        // Blur before differencing: sensor noise is high-frequency and would otherwise
        // survive the threshold as dozens of one-pixel "candidates".
        Imgproc.GaussianBlur(small, blurred, Size(5.0, 5.0), 0.0)
        small.release()
        return upright(blurred, turn)
    }

    /**
     * The corridor, cut from the sensor frame before anything else, scaled only as far as
     * [CORRIDOR_PIXEL_BUDGET] needs, blurred and turned upright. Sets [areaScale] so the
     * physical size limits mean the same ball they do at the 480-wide baseline.
     */
    private fun corridorGray(full: Mat, width: Int, height: Int, turn: Int, c: Corridor): Mat? {
        // The upright rectangle in sensor pixels, by the same turns as [upright].
        val (x0, x1, y0, y1) = when (turn) {
            90 -> listOf(c.top * width, c.bottom * width, (1f - c.right) * height, (1f - c.left) * height)
            180 -> listOf((1f - c.right) * width, (1f - c.left) * width, (1f - c.bottom) * height, (1f - c.top) * height)
            270 -> listOf((1f - c.bottom) * width, (1f - c.top) * width, c.left * height, c.right * height)
            else -> listOf(c.left * width, c.right * width, c.top * height, c.bottom * height)
        }
        val rx = x0.toInt().coerceIn(0, width - 2)
        val ry = y0.toInt().coerceIn(0, height - 2)
        val rw = (x1.toInt() - rx).coerceIn(2, width - rx)
        val rh = (y1.toInt() - ry).coerceIn(2, height - ry)
        val sub = Mat(full, Rect(rx, ry, rw, rh))
        val scale = minOf(1.0, sqrt(CORRIDOR_PIXEL_BUDGET / (rw.toDouble() * rh)))
        val baseline = analysisWidth.toDouble() / width
        val k = scale / baseline
        areaScale = k * k
        bodyMargin = (4 * k).toInt()
        val small = Mat()
        if (scale < 1.0) {
            Imgproc.resize(sub, small, Size(rw * scale, rh * scale), 0.0, 0.0, Imgproc.INTER_AREA)
        } else {
            sub.copyTo(small)
        }
        sub.release()
        val blurred = Mat()
        Imgproc.GaussianBlur(small, blurred, Size(5.0, 5.0), 0.0)
        small.release()
        return upright(blurred, turn)
    }

    /** A point of the analysed Mat (normalised to it) back in whole-frame upright coordinates. */
    private fun toFrame(cx: Float, cy: Float): Pair<Float, Float> {
        val c = corridor ?: return cx to cy
        return (c.left + cx * (c.right - c.left)) to (c.top + cy * (c.bottom - c.top))
    }

    /**
     * Whether a move of ([dx], [dy]) from ([fromX], [fromY]) heads for the target, within
     * [maxDeg]. Always true when there is no target. Angles in true picture proportions.
     */
    private fun headsForTarget(fromX: Float, fromY: Float, dx: Float, dy: Float, maxDeg: Double): Boolean {
        val t = target ?: return true
        val vx = dx.toDouble()
        val vy = dy.toDouble() / frameAspect
        val tx = t.x - fromX
        val ty = (t.y - fromY) / frameAspect
        val vn = sqrt(vx * vx + vy * vy)
        val tn = sqrt(tx * tx + ty * ty)
        if (vn < 1e-9 || tn < 1e-9) return true
        return (vx * tx + vy * ty) / (vn * tn) >= kotlin.math.cos(Math.toRadians(maxDeg))
    }

    /**
     * In a corridor, with a flight confirmed and followed for a while: the far end, near.
     *
     * "A while" is TIME, not points. It was eight points — 66 ms at 120 fps, but 266 ms at the
     * 30 fps a phone analyses live, by which time the ball was down to three pixels and the
     * normal floors had already erased it: at 30 fps no bench delivery was ever followed past
     * its fourth sighting (2026-10-30). A few points over [FOLLOW_MIN_MS] is the same claim
     * at any rate.
     */
    private fun following(): Boolean {
        if (corridor == null) return false
        val pts = confirmedTrack?.points ?: return false
        return pts.size >= FOLLOW_MIN_POINTS && pts.last().timestampMs - pts.first().timestampMs >= FOLLOW_MIN_MS
    }

    /*
     * THE CORRIDOR IS A FUNNEL, NOT A BOX. The hand can be anywhere across the top of the
     * picture — a bowler a metre from the lens lets go at its edge — but by the time the ball
     * is near the batter's stumps it is near them. The box's lower corners are the far
     * boundary: on a 120 fps net clip people and vehicles crossing there made a dozen level
     * tracks a minute, and one confirmed first keeps the real ball out. The top half of the
     * box is kept whole; below it the width narrows to [FUNNEL_HALF_WIDTH_AT_STUMPS].
     */
    private fun inFunnel(x: Float, y: Float): Boolean {
        val c = corridor ?: return true
        val t = target ?: return true
        val full = (c.right - c.left) / 2f
        val span = (t.y.toFloat() - c.top).coerceAtLeast(1e-3f)
        val f = ((y - c.top) / span).coerceIn(0f, 1f)
        val half = if (f <= 0.5f) full else full + (FUNNEL_HALF_WIDTH_AT_STUMPS - full) * (f - 0.5f) / 0.5f
        return abs(x - t.x.toFloat()) <= max(half, FUNNEL_HALF_WIDTH_AT_STUMPS)
    }

    /** Frames a confirmed track may go unseen: more in a corridor, where a far ball fades. */
    private fun coastFrames(): Int = if (corridor != null) CORRIDOR_COAST_FRAMES else MAX_COAST_FRAMES

    /*
     * In a corridor a coast is a TIME, not a count: four frames was 133 ms at 30 fps and 33 ms
     * at 120, and on a 120 fps clip the track was dropped in the three frames the ball spent
     * against the hedge just before it pitched.
     */
    private fun coastOver(timestampMs: Long): Boolean {
        val c = confirmedTrack ?: return true
        return if (corridor != null) {
            timestampMs - c.lastPoint.timestampMs > coastGapMs()
        } else {
            missedConfirmedFrames > coastFrames()
        }
    }

    private fun coastGapMs(): Long = if (corridor != null) CORRIDOR_COAST_GAP_MS else MAX_COAST_GAP_MS

    /** How squarely a move heads for the target: 1 straight at it, 0 at right angles or worse. */
    private fun targetAlignment(fromX: Float, fromY: Float, dx: Float, dy: Float): Float {
        val t = target ?: return 1f
        val vx = dx.toDouble()
        val vy = dy.toDouble() / frameAspect
        val tx = t.x - fromX
        val ty = (t.y - fromY) / frameAspect
        val vn = sqrt(vx * vx + vy * vy)
        val tn = sqrt(tx * tx + ty * ty)
        if (vn < 1e-9 || tn < 1e-9) return 1f
        return ((vx * tx + vy * ty) / (vn * tn)).toFloat().coerceIn(0f, 1f)
    }

    /** The slowest a ball may move: lower when it is heading for the batter's stumps. */
    private fun minSpeed(fromX: Float, fromY: Float, dx: Float, dy: Float): Float =
        if (target != null && headsForTarget(fromX, fromY, dx, dy, TOWARDS_TARGET_DEG)) {
            MIN_FLIGHT_SPEED_PER_MS * SLOW_TOWARDS_TARGET
        } else {
            MIN_FLIGHT_SPEED_PER_MS
        }

    /**
     * The sensor's picture turned the way the viewer holds it. Consumes [source].
     *
     * Same convention as [OpenCvPitchDetector], deliberately: the two engines' outputs are
     * drawn over one another on the camera screen, so they have to agree on which way up
     * the world is.
     */
    private fun upright(source: Mat, turn: Int): Mat = when (turn) {
        90 -> Mat().also { Core.rotate(source, it, Core.ROTATE_90_CLOCKWISE); source.release() }
        180 -> Mat().also { Core.rotate(source, it, Core.ROTATE_180); source.release() }
        270 -> Mat().also { Core.rotate(source, it, Core.ROTATE_90_COUNTERCLOCKWISE); source.release() }
        else -> source
    }

    /** The frame difference, contour extraction, and state-machine track association. */
    private fun detect(prev: Mat, cur: Mat, timestampMs: Long): BallSighting? {
        if (prev.size() != cur.size()) return null

        val diff = Mat()
        Core.absdiff(prev, cur, diff)

        // Dark boost (off by default, see [darkBoost]): floor and following cap come down with the light.
        val dark = darkScale()
        motionFloor = if (nightHandling) max(noiseFloor(diff), MIN_MOTION_DIFF * dark) else MIN_MOTION_DIFF
        val followCap = max(CORRIDOR_MAX_MOTION_DIFF * dark, motionFloor)
        val mask = Mat()
        // Otsu picks the threshold from this frame's own histogram, so the same code holds
        // in flat evening light and harsh midday sun. A fixed number does not travel.
        val otsu = Imgproc.threshold(diff, mask, 0.0, 255.0, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU)
        /*
         * ...BUT OTSU ALWAYS SPLITS, EVEN WHEN THERE IS NOTHING TO SPLIT.
         *
         * Found on a real phone standing still in front of the stumps: between two frames of
         * a still scene the difference is sensor noise, at most a few grey levels, and Otsu
         * put its threshold at ZERO — every pixel that changed by one level was "moving", a
         * fifth of the frame, which is the camera-shake rule below. Every frame of every
         * clip was thrown away as a panning camera, and no ball could ever be tracked.
         * Real motion — a ball, a bat, a leg — differs by tens of grey levels, so a floor
         * well above the noise and well below any ball is the right floor.
         */
        if (otsu < motionFloor) {
            Imgproc.threshold(diff, mask, motionFloor, 255.0, Imgproc.THRESH_BINARY)
        } else if (following() && otsu > followCap) {
            /*
             * ...AND IN A CORRIDOR IT SPLITS AT THE WRONG PLACE. With the batter and the
             * bowler moving in the same frame Otsu put the line at 35-53 grey levels; the far
             * ball pitching on a red surface differed by 60-90 at its centre, so a pixel or
             * two survived and the opening below erased them — every frame from just before
             * the bounce until the ball rose into the hedge (120 fps net clip, 2026-10-11),
             * and the 3D fit, never seeing it pitch, drew it hitting the stumps when it had
             * bounced over them. Sensor noise is well under this cap. Only while a flight is
             * being followed: everywhere else the extra specks started false tracks that
             * kept real deliveries from being confirmed.
             */
            Imgproc.threshold(diff, mask, followCap, 255.0, Imgproc.THRESH_BINARY)
        }
        diff.release()

        val totalPx = mask.rows() * mask.cols()
        val movingPx = Core.countNonZero(mask)
        if (movingPx > totalPx * GLOBAL_MOTION_LIMIT) {
            // Most of the frame moved: the camera panned or shook. Tracking that yields a
            // smooth, convincing, entirely fictional path.
            mask.release()
            rejectedGlobalMotion++
            forgetBackground()
            handleMissOnGlobalMotion(timestampMs)
            return null
        }

        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(3.0, 3.0))
        Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_OPEN, kernel)
        kernel.release()

        val contours = ArrayList<MatOfPoint>()
        Imgproc.findContours(mask, contours, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        mask.release()
        if (contours.isEmpty()) {
            handleMissOnNoCandidate(timestampMs)
            return null
        }

        // 1. Identify large body clusters (human bodies, torso/legs)
        val bodyBoxes = ArrayList<Rect>()
        for (contour in contours) {
            val area = Imgproc.contourArea(contour) / areaScale
            if (area >= BODY_CLUSTER_MIN_AREA) {
                bodyBoxes.add(Imgproc.boundingRect(contour))
            }
        }

        // 2. Extract valid ball candidate contours
        val candidates = ArrayList<Candidate>()
        val imgCols = cur.cols().toDouble()
        val imgRows = cur.rows().toDouble()

        for (contour in contours) {
            /*
             * Two units. [rawArea] is processed pixels, and the smallest blob worth judging is
             * a matter of pixels — below it a shape is noise, at any resolution. Everything
             * else ([area]) is a physical size, kept in the units of the 480-wide analysis the
             * limits were measured in, so they mean the same ball at any [detail].
             */
            val rawArea = Imgproc.contourArea(contour)
            val area = rawArea / areaScale
            /*
             * A BALL NEAR THE CAMERA IS BIG. Filmed from behind the bowler's arm, the first
             * metres of every delivery are close to the lens: on a real throw (Realme
             * RMX3933, 480-wide analysis) the ball was 430-670 px², perfectly round, and every
             * frame of it was thrown out against a 180 px² ceiling that only fits a ball 3 to
             * 12 m away. Bigger is allowed now — but only when it is unmistakably a ball:
             * round and square-boxed. Arms, legs and bodies on the same clip measured 0.1-0.5
             * round; the ball 0.81-0.90.
             */
            val nearBall = area > MAX_AREA_PX && area <= MAX_NEAR_BALL_AREA_PX
            // The floor rises with the detail, but only linearly: finer analysis is for
            // smaller balls, yet a few-pixel speck of sensor noise is still a speck.
            // Following a flight down the corridor, a far ball of a few pixels is still it.
            val rawFloor = when {
                following() -> MIN_AREA_PX * FOLLOWING_RAW_FLOOR
                corridor != null -> MIN_AREA_PX * CORRIDOR_RAW_FLOOR
                else -> MIN_AREA_PX * detail
            }
            if (rawArea < rawFloor || (area > MAX_AREA_PX && !nearBall)) {
                if (System.getenv("BENCH_SMALL") != null && rawArea >= 3.0) {
                    val m = Imgproc.moments(contour)
                    if (m.m00 > 0) debug?.invoke("t=$timestampMs SMALL (%.3f,%.3f raw=%.0f floor=%.1f)".format(m.m10 / m.m00 / cur.cols(), m.m01 / m.m00 / cur.rows(), rawArea, rawFloor))
                }
                rejectedSize++
                contour.release()
                continue
            }

            val bRect = Imgproc.boundingRect(contour)
            if (nearBall) {
                val per = Imgproc.arcLength(MatOfPoint2f(*contour.toArray()), true)
                val round = if (per > 0.0) (4.0 * PI * rawArea) / (per * per) else 0.0
                val box = max(bRect.width.toDouble() / max(1, bRect.height), bRect.height.toDouble() / max(1, bRect.width))
                if (round < NEAR_BALL_MIN_CIRCULARITY || box > NEAR_BALL_MAX_ASPECT) {
                    rejectedSize++
                    contour.release()
                    continue
                }
            }

            // Reject candidates deeply embedded inside a large moving body cluster (e.g. torso/shoulder)
            var inBody = false
            for (bb in bodyBoxes) {
                if (bRect.x >= bb.x + bodyMargin && (bRect.x + bRect.width) <= (bb.x + bb.width - bodyMargin) &&
                    bRect.y >= bb.y + bodyMargin && (bRect.y + bRect.height) <= (bb.y + bb.height - bodyMargin)
                ) {
                    inBody = true
                    break
                }
            }
            if (inBody) {
                rejectedCluster++
                contour.release()
                continue
            }

            // Circularity: 4*pi*area / perimeter^2.
            val perimeter = Imgproc.arcLength(MatOfPoint2f(*contour.toArray()), true)
            if (perimeter <= 0.0) {
                contour.release()
                continue
            }
            val circularity = (4.0 * PI * rawArea) / (perimeter * perimeter)
            if (circularity < MIN_CIRCULARITY) {
                rejectedShape++
                contour.release()
                continue
            }

            // Aspect ratio: fast motion elongates the ball slightly, but should not exceed 3.2:1
            val aspect = max(
                bRect.width.toDouble() / max(1, bRect.height),
                bRect.height.toDouble() / max(1, bRect.width),
            )
            if (aspect > MAX_ASPECT_RATIO) {
                rejectedShape++
                contour.release()
                continue
            }

            val moments = Imgproc.moments(contour)
            if (moments.m00 == 0.0) {
                contour.release()
                continue
            }
            var cx = (moments.m10 / moments.m00 / imgCols).toFloat().coerceIn(0f, 1f)
            var cy = (moments.m01 / moments.m00 / imgRows).toFloat().coerceIn(0f, 1f)

            // Against the learned empty scene: a ghost (the ball has left this spot) is
            // dropped, and a real ball's centre is taken from what is there NOW rather than
            // from the smear of now-and-a-frame-ago the difference gives.
            val present = presence(cur, bRect)
            if (present != null) {
                if (present.fraction < GHOST_MAX_PRESENCE) {
                    rejectedGhost++
                    contour.release()
                    continue
                }
                cx = (present.cx / imgCols).toFloat().coerceIn(0f, 1f)
                cy = (present.cy / imgRows).toFloat().coerceIn(0f, 1f)
            }

            // Ignore extreme image boundaries (decoding/scaling edge artifacts)
            if (cx < 0.025f || cx > 0.975f || cy < 0.025f || cy > 0.975f) {
                contour.release()
                continue
            }
            toFrame(cx, cy).let { (fx, fy) -> cx = fx; cy = fy }
            if (!inFunnel(cx, cy)) {
                contour.release()
                continue
            }

            candidates.add(
                Candidate(
                    x = cx,
                    y = cy,
                    area = area,
                    circularity = circularity,
                    aspect = aspect,
                    timestampMs = timestampMs,
                ),
            )
            contour.release()
        }

        lastCandidateAreas = IntArray(candidates.size) { candidates[it].area.toInt() }
        lastCandidates = candidates.map { Point2(it.x.toDouble(), it.y.toDouble()) }
        lastCandidatesMs = timestampMs
        if (candidates.isEmpty()) {
            handleMissOnNoCandidate(timestampMs)
            return null
        }

        aiRunner?.let { runner ->
            // Only the veto at promotion reads the scores, so when not every candidate can be
            // scored, those beside a track in progress go first.
            val ends = tentativeTracks.map { it.lastPoint } + listOfNotNull(confirmedTrack?.lastPoint)
            val order = if (candidates.size <= ballCheckPerFrame || ends.isEmpty()) candidates else
                candidates.sortedBy { c -> ends.minOf { e -> (c.x - e.x) * (c.x - e.x) + (c.y - e.y) * (c.y - e.y) } }
            runner.submit(timestampMs, order.map { c -> BallCheckRunner.Item(c.x, c.y) { p, _, _ -> c.aiProb = p } })
        }
        debug?.invoke(
            "t=$timestampMs cands=" + candidates.joinToString { "(%.3f,%.3f a=%.0f c=%.2f)".format(it.x, it.y, it.area, it.circularity) },
        )
        // 3. Multi-candidate association & state-machine update
        return updateTracking(candidates, timestampMs)
    }

    /**
     * Updates active tracks and state machine against current frame candidates.
     */
    private fun updateTracking(candidates: List<Candidate>, timestampMs: Long): BallSighting? {
        val usedCandidates = HashSet<Int>()
        var emittedSighting: BallSighting? = null

        // Step 1: Update confirmed track if active
        val confirmed = confirmedTrack
        if (confirmed != null) {
            val dt = (timestampMs - confirmed.lastPoint.timestampMs).coerceAtLeast(1)
            if (dt > coastGapMs()) {
                confirmedTrack = null
                trackingState = TrackingState.LOST
            } else {
                val predX = confirmed.lastPoint.x + confirmed.velocityX * dt
                val predY = confirmed.lastPoint.y + confirmed.velocityY * dt
                /*
                 * The gate's floor scales with the frame interval too. 0.04 of the frame was
                 * set at 30 fps; at 120 the ball moves a tenth of that between frames, and a
                 * floor that wide let the bat and the batter's pads, swinging beside the
                 * arriving ball, onto the end of every track (net clip, 2026-10-11).
                 */
                val floor = max(MIN_GATE_FLOOR, 0.04f * min(1f, dt / 33f))
                val trackSpeed = sqrt((confirmed.velocityX * confirmed.velocityX + confirmed.velocityY * confirmed.velocityY).toDouble()).toFloat()
                /*
                 * In a corridor the gate follows the ball's own speed, not the time since it
                 * was last seen: after a 50 ms gap the time-scaled gate was a twelfth of the
                 * frame, and the bat swinging through beside a slow far ball was taken as its
                 * last sighting — five times the ball's speed, and the 3D fit read it as 111 km/h.
                 */
                val gate = if (corridor != null && confirmed.points.size >= MIN_POINTS_FOR_CONFIRMATION) {
                    (MIN_GATE_FLOOR + CORRIDOR_GATE_SPEED_SHARE * trackSpeed * dt).coerceAtMost(0.12f)
                } else {
                    (GATE_RADIUS_BASE * (dt / 33f)).coerceIn(floor, 0.12f)
                }

                var bestIdx: Int? = null
                var bestScore = -1f
                var bestVx = 0f
                var bestVy = 0f

                for ((idx, cand) in candidates.withIndex()) {
                    val dx = cand.x - confirmed.lastPoint.x
                    val dy = cand.y - confirmed.lastPoint.y
                    val dist = sqrt((dx * dx + dy * dy).toDouble()).toFloat()
                    val speed = dist / dt.toFloat()

                    // Minimum speed: must not be stationary / lingering body part. A corridor
                    // flight carrying on its own way keeps the slow floor even when it is not
                    // aimed at the stumps: a wide ball near the far end is slow in the picture
                    // and heading past them, and every sighting of it was refused here.
                    val onItsWay = corridor != null && confirmed.velocityX * dx + confirmed.velocityY * dy > 0f
                    val floor = if (onItsWay) MIN_FLIGHT_SPEED_PER_MS * SLOW_TOWARDS_TARGET else minSpeed(confirmed.lastPoint.x, confirmed.lastPoint.y, dx, dy)
                    if (speed < floor) {
                        rejectedStationary++
                        continue
                    }
                    if (speed > MAX_FLIGHT_SPEED_PER_MS) {
                        rejectedTrajectory++
                        continue
                    }
                    // Going away from the lens a ball does not speed up in the picture.
                    if (corridor != null && confirmed.points.size >= MIN_POINTS_FOR_CONFIRMATION &&
                        speed > trackSpeed * CORRIDOR_MAX_SPEEDUP + MIN_FLIGHT_SPEED_PER_MS * SLOW_TOWARDS_TARGET
                    ) {
                        rejectedTrajectory++
                        continue
                    }

                    /*
                     * In a corridor the ball never turns back across the picture — not even off
                     * the pitch, which reverses it up-down only. A bowler's foot sweeping in
                     * from the side does, and on the net video the track left the ball for it
                     * straight after the bounce.
                     */
                    if (corridor != null && abs(confirmed.velocityX * dt) > REVERSE_MIN_STEP && confirmed.velocityX * dx < 0f) {
                        rejectedTrajectory++
                        continue
                    }

                    // Distance from extrapolated trajectory position
                    /*
                     * Going away from the lens the ball SLOWS in the picture — perspective — and
                     * slows again off the pitch, so in a corridor it falls short of a constant-
                     * velocity prediction, never past it. There the gate is around the whole
                     * stretch from the last sighting to the prediction, not the prediction alone.
                     */
                    val distPred = if (corridor != null) {
                        val sx = predX - confirmed.lastPoint.x
                        val sy = predY - confirmed.lastPoint.y
                        val len2 = sx * sx + sy * sy
                        val u = if (len2 > 1e-12f) ((dx * sx + dy * sy) / len2).coerceIn(0f, 1f) else 1f
                        val ex = cand.x - (confirmed.lastPoint.x + u * sx)
                        val ey = cand.y - (confirmed.lastPoint.y + u * sy)
                        sqrt((ex * ex + ey * ey).toDouble()).toFloat()
                    } else {
                        val pdx = cand.x - predX
                        val pdy = cand.y - predY
                        sqrt((pdx * pdx + pdy * pdy).toDouble()).toFloat()
                    }
                    /*
                     * THE BOUNCE IS WHERE A STRAIGHT-LINE PREDICTION IS MOST WRONG. Off the
                     * pitch the ball's vertical motion in the picture reverses, so the first
                     * sighting after it lands up to twice that motion away from where the
                     * track was heading. Seen on a phone: every sighting past the bounce was
                     * refused here, the track died, a new one began after it, and the trail
                     * showed half a delivery. A candidate still moving the same way across
                     * and reversed up-down — the bounce test below — is given that much
                     * more room. Anything else keeps the tight gate.
                     */
                    val reversesY = confirmed.velocityY * dy < 0f &&
                        (confirmed.velocityX * dx >= 0f || abs(confirmed.velocityX) < BOUNCE_STILL_ACROSS)
                    val bounceSlack = if (reversesY && confirmed.points.size >= MIN_POINTS_FOR_CONFIRMATION) {
                        2f * abs(confirmed.velocityY) * dt
                    } else {
                        0f
                    }
                    if (distPred > gate + bounceSlack) {
                        rejectedTrajectory++
                        continue
                    }

                    // Area stability check
                    /*
                     * Sizes compared with AREA_QUANTUM added to both: a far, dim ball is a pixel or
                     * two above the threshold, and 8 against 2 is rounding, not a different object.
                     * At night (simulated, 2026-11-29) the 30 fps yorker reappeared after one missed
                     * frame at area 2 after 8, was refused, and a new track threw away its first
                     * four points: 78 km/h for 95. Bigger blobs barely notice the allowance.
                     */
                    val quantum = if (darkScale() < 1.0) AREA_QUANTUM else 0.0
                    val areaRatio = (max(cand.area, confirmed.lastPoint.area) + quantum) /
                        (max(1.0, min(cand.area, confirmed.lastPoint.area)) + quantum)
                    if (areaRatio > 3.2) {
                        rejectedSize++
                        continue
                    }

                    val candVx = dx / dt.toFloat()
                    val candVy = dy / dt.toFloat()
                    val candNorm = sqrt((candVx * candVx + candVy * candVy).toDouble()).toFloat()
                    val trackNorm = sqrt((confirmed.velocityX * confirmed.velocityX + confirmed.velocityY * confirmed.velocityY).toDouble()).toFloat()

                    var cosSim = if (candNorm > 0f && trackNorm > 0f) {
                        (confirmed.velocityX * candVx + confirmed.velocityY * candVy) / (candNorm * trackNorm)
                    } else {
                        1f
                    }

                    // Pitch bounce detection: lateral vx aligned, vertical vy inverted
                    var isBounce = false
                    if (cosSim < 0.20f) {
                        if ((confirmed.velocityX * candVx) > 0f && (confirmed.velocityY * candVy) < 0f) {
                            isBounce = true
                            cosSim = 0.70f
                        }
                    }

                    if (cosSim < 0.30f && !isBounce) {
                        rejectedTrajectory++
                        continue
                    }

                    val spatialScore = (1f - (distPred / gate)).coerceIn(0f, 1f)
                    val motionScore = cosSim.coerceIn(0f, 1f)
                    val score = (cand.circularity.toFloat() * 0.3f) + (spatialScore * 0.4f) + (motionScore * 0.3f)

                    if (score > bestScore) {
                        bestScore = score
                        bestIdx = idx
                        bestVx = candVx
                        bestVy = candVy
                    }
                }

                if (bestIdx != null) {
                    usedCandidates.add(bestIdx)
                    val cand = candidates[bestIdx]
                    confirmed.points.add(cand)

                    // If we were coasting (TEMPORARILY_LOST), reacquire
                    if (missedConfirmedFrames > 0) {
                        trackingState = TrackingState.REACQUIRE
                    }
                    missedConfirmedFrames = 0
                    trackingState = TrackingState.CONFIRMED

                    // Smooth velocity update (alpha filter)
                    val alpha = 0.75f
                    confirmed.velocityX = alpha * bestVx + (1f - alpha) * confirmed.velocityX
                    confirmed.velocityY = alpha * bestVy + (1f - alpha) * confirmed.velocityY

                    emittedSighting = BallSighting(
                        timestampMs = timestampMs,
                        x = cand.x,
                        y = cand.y,
                        trackingConfidence = bestScore.coerceIn(0f, 1f),
                        areaPx = cand.area.toInt(),
                    )
                } else {
                    missedConfirmedFrames++
                    if (!coastOver(timestampMs)) {
                        trackingState = TrackingState.TEMPORARILY_LOST
                        askAiWhereBallShouldBe(timestampMs)
                    } else {
                        confirmedTrack = null
                        trackingState = TrackingState.LOST
                    }
                }
            }
        }

        // Step 2: Update tentative tracks (must be strictly consecutive frames)
        val nextTentative = mutableListOf<TrackHypothesis>()
        var promotedTrack: TrackHypothesis? = null

        // In a corridor a far, small ball drops a frame now and then; one is forgiven.
        val tentativeGap = if (corridor != null) CORRIDOR_TENTATIVE_GAP_MS else MAX_TENTATIVE_GAP_MS
        /*
         * BEST FIT FIRST, NOT FIRST COME. Each track proposes every candidate it could take,
         * scored; the proposals are then granted best-first, one candidate to one track. Taken
         * in turn instead, a track seeded on noise claimed the ball's sighting before the
         * ball's own track was asked, and the ball's track starved (net video, 2026-10-11).
         */
        class Proposal(val track: TrackHypothesis, val idx: Int, val score: Float, val vx: Float, val vy: Float)
        val proposals = ArrayList<Proposal>()
        for (tentative in tentativeTracks) {
            val dt = timestampMs - tentative.lastPoint.timestampMs
            if (dt > tentativeGap) {
                // Tentative tracks cannot coast across gaps; must be strictly consecutive
                continue
            }

            for ((idx, cand) in candidates.withIndex()) {
                if (idx in usedCandidates) continue

                val dx = cand.x - tentative.lastPoint.x
                val dy = cand.y - tentative.lastPoint.y
                val dist = sqrt((dx * dx + dy * dy).toDouble()).toFloat()
                val speed = dist / dt.toFloat()

                if (speed < minSpeed(tentative.lastPoint.x, tentative.lastPoint.y, dx, dy) || speed > MAX_FLIGHT_SPEED_PER_MS) {
                    continue
                }
                /*
                 * Every step of a delivery from behind the bowler goes towards the batter's
                 * stumps. Without this, a track seeded on noise at the far end jumped a fifth
                 * of the frame sideways to take the ball's own sighting — tracks claim
                 * candidates in turn — and the ball's track starved.
                 */
                if (corridor != null && !headsForTarget(tentative.lastPoint.x, tentative.lastPoint.y, dx, dy, CORRIDOR_STEP_DEG)) {
                    continue
                }

                val areaRatio = max(cand.area, tentative.lastPoint.area) /
                    max(1.0, min(cand.area, tentative.lastPoint.area))
                if (areaRatio > 2.5) continue

                val candVx = dx / dt.toFloat()
                val candVy = dy / dt.toFloat()

                // Check vector consistency if tentative track has >= 2 points
                var dirScore = 1f
                if (tentative.points.size >= 2) {
                    val p0 = tentative.points[tentative.points.size - 2]
                    val p1 = tentative.points.last()
                    val pDt = p1.timestampMs - p0.timestampMs
                    if (pDt > 0) {
                        val pVx = (p1.x - p0.x) / pDt.toFloat()
                        val pVy = (p1.y - p0.y) / pDt.toFloat()

                        // Horizontal motion direction sign consistency
                        if (abs(pVx * pDt) > 0.006f && abs(candVx * dt) > 0.006f) {
                            if ((pVx * candVx) < 0f) {
                                // Reversing horizontal direction is human limb oscillation, not cricket ball
                                continue
                            }
                        }

                        val pNorm = sqrt((pVx * pVx + pVy * pVy).toDouble()).toFloat()
                        val cNorm = sqrt((candVx * candVx + candVy * candVy).toDouble()).toFloat()
                        if (pNorm > 0f && cNorm > 0f) {
                            val cosSim = (pVx * candVx + pVy * candVy) / (pNorm * cNorm)
                            if (cosSim < 0.60f) continue
                            dirScore = cosSim.coerceIn(0f, 1f)
                        }

                        // Colinearity / straightness check: reject circular limb swings
                        val lineLen = sqrt(((p1.x - p0.x) * (p1.x - p0.x) + (p1.y - p0.y) * (p1.y - p0.y)).toDouble()).toFloat()
                        if (lineLen > 0.012f) {
                            val perpDev = abs((p1.y - p0.y) * cand.x - (p1.x - p0.x) * cand.y + p1.x * p0.y - p1.y * p0.x) / lineLen
                            if (perpDev > 0.025f) {
                                rejectedTrajectory++
                                continue
                            }
                        }
                    }
                }

                val score = if (corridor != null) {
                    // How squarely the step heads for the stumps counts most in a corridor.
                    (cand.circularity.toFloat() * 0.25f) + (dirScore * 0.25f) +
                        targetAlignment(tentative.lastPoint.x, tentative.lastPoint.y, dx, dy) * 0.5f
                } else {
                    (cand.circularity.toFloat() * 0.4f) + (dirScore * 0.4f) + min(1f, speed / 0.002f) * 0.2f
                }
                proposals.add(Proposal(tentative, idx, score, candVx, candVy))
            }
        }

        val granted = HashMap<TrackHypothesis, Proposal>()
        // Whole-frame tracking keeps its original order — each track in turn takes its best —
        // because its score rewards speed, and granted best-first it paired tracks with the
        // sighting two steps ahead and broke a plain rolling ball into fragments.
        val ordered = if (corridor != null) {
            proposals.sortedByDescending { it.score }
        } else {
            tentativeTracks.flatMap { tr -> proposals.filter { it.track === tr }.sortedByDescending { it.score } }
        }
        for (prop in ordered) {
            if (prop.track in granted || prop.idx in usedCandidates) continue
            granted[prop.track] = prop
            usedCandidates.add(prop.idx)
        }
        for (tentative in tentativeTracks) {
            val prop = granted[tentative]
            if (prop == null && corridor != null && timestampMs - tentative.lastPoint.timestampMs < tentativeGap) {
                // Missed this frame; kept for the next, inside the forgiven gap.
                nextTentative.add(tentative)
                continue
            }
            if (prop != null) {
                val cand = candidates[prop.idx]
                tentative.points.add(cand)
                tentative.velocityX = prop.vx
                tentative.velocityY = prop.vy
                nextTentative.add(tentative)

                // Check promotion criteria: >= 3 points with net displacement >= 0.035
                if (tentative.points.size >= MIN_POINTS_FOR_CONFIRMATION) {
                    val totDx = tentative.points.last().x - tentative.points.first().x
                    val totDy = tentative.points.last().y - tentative.points.first().y
                    val totDist = sqrt((totDx * totDx + totDy * totDy).toDouble()).toFloat()
                    val needed = if (target != null) MIN_CONFIRMATION_DISPLACEMENT * TARGET_DISPLACEMENT_SHARE else MIN_CONFIRMATION_DISPLACEMENT
                    val first = tentative.points.first()
                    /*
                     * From behind the bowler a delivery falls from the hand towards the far
                     * pitch, so until it pitches it moves DOWN the picture. Something crossing
                     * the far end — a vehicle behind the net, a fielder walking — moves level,
                     * and on the net video one was confirmed first and kept the real ball out.
                     */
                    val falling = corridor == null ||
                        (totDy > 0f && totDy / frameAspect >= abs(totDx) * FALLING_MIN_SLOPE)
                    // A delivery starts at the hand, well above the batter's stumps in the picture;
                    // a "flight" that begins beside them is the batter, the bat or a keeper.
                    val fromAbove = target == null || corridor == null || first.y < target!!.y - FRESH_MIN_ABOVE_TARGET
                    val shaped = totDist >= needed && falling && fromAbove &&
                        headsForTarget(first.x, first.y, totDx, totDy, PROMOTE_TOWARDS_TARGET_DEG)
                    val fresh = shaped && (aiAgrees(tentative) || run {
                        rejectedAi++
                        debug?.invoke("t=$timestampMs AI VETO " + tentative.points.joinToString("/") { "%.3f,%.3f p=%.2f".format(it.x, it.y, it.aiProb) })
                        runCatching { Log.i(TAG, "ai veto: " + tentative.points.joinToString(" ") { "p=%.2f".format(it.aiProb) }) }
                        false
                    })
                    if (fresh) {
                        if (promotedTrack == null || tentative.points.size > promotedTrack.points.size) {
                            promotedTrack = tentative
                        }
                    }
                }
            }
        }

        // Step 3: Promote qualified tentative track
        if (promotedTrack != null) {
            // In a corridor a coasting ball is still the ball: it fades near the far end, and
            // a newcomer crossing the far end had been taking its place.
            // ...but only once it has been followed for a while: a few-point track confirmed on
            // something else, coasting, kept the real ball out for the whole of its coast.
            val coasting = missedConfirmedFrames > 0 &&
                (corridor == null || (confirmedTrack?.points?.size ?: 0) < CORRIDOR_HOLD_POINTS)
            if (confirmedTrack == null || coasting) {
                confirmedTrack = promotedTrack
                missedConfirmedFrames = 0
                trackingState = TrackingState.CONFIRMED

                // Start a fresh flight trail for this confirmed delivery — keeping the one it
                // replaces if that was a flight: see takeFinished.
                if (sightings.size >= FINISHED_MIN_POINTS) finished = sightings.toList()
                sightings.clear()
                for (p in promotedTrack.points) {
                    val s = BallSighting(
                        timestampMs = p.timestampMs,
                        x = p.x,
                        y = p.y,
                        trackingConfidence = 0.90f,
                        areaPx = p.area.toInt(),
                    )
                    sightings.add(s)
                }
                emittedSighting = sightings.last()
                nextTentative.remove(promotedTrack)
            }
        }

        // Step 4: Seed new tentative tracks from unused high-circularity candidates
        val unusedCands = candidates.indices
            .filter { it !in usedCandidates && candidates[it].circularity >= SEED_MIN_CIRCULARITY }
            .map { candidates[it] }
            .sortedByDescending { it.circularity }

        /*
         * In a corridor the ball is one blob among fifty — a net's mesh shimmering under
         * compression, the bowler's limbs — and several are rounder than a ball going away.
         * Two seeds a frame meant it was rarely given a track at all; the direction test at
         * promotion is what sorts them, so more are let in to be sorted.
         */
        val seeds = if (corridor != null) CORRIDOR_SEEDS else 2
        val cap = if (corridor != null) CORRIDOR_MAX_TENTATIVE else MAX_TENTATIVE_TRACKS
        for (cand in unusedCands.take(seeds)) {
            if (nextTentative.size < cap) {
                nextTentative.add(TrackHypothesis(cand))
            }
        }

        tentativeTracks.clear()
        tentativeTracks.addAll(nextTentative)
        debug?.invoke(
            "t=$timestampMs target=$target aspect=$frameAspect confirmed=${confirmedTrack?.points?.size} tentative=" +
                tentativeTracks.joinToString { tr -> tr.points.joinToString("/") { "%.3f,%.3f".format(it.x, it.y) } },
        )

        if (confirmedTrack == null) {
            trackingState = if (tentativeTracks.isNotEmpty()) TrackingState.TENTATIVE else TrackingState.LOST
        }

        return emittedSighting
    }

    private fun handleMissOnGlobalMotion(timestampMs: Long) {
        if (confirmedTrack != null) {
            missedConfirmedFrames++
            if (!coastOver(timestampMs)) {
                trackingState = TrackingState.TEMPORARILY_LOST
            } else {
                confirmedTrack = null
                trackingState = TrackingState.LOST
            }
        }
        tentativeTracks.clear()
    }

    /** The time between the last two frames looked at, and when the last one was. */
    private var frameGapMs = 0L
    private var lastFrameMs: Long? = null

    private fun handleMissOnNoCandidate(timestampMs: Long) {
        if (confirmedTrack != null) {
            missedConfirmedFrames++
            if (!coastOver(timestampMs)) {
                trackingState = TrackingState.TEMPORARILY_LOST
                askAiWhereBallShouldBe(timestampMs)
            } else {
                confirmedTrack = null
                trackingState = TrackingState.LOST
            }
        }
        /*
         * A FRAME WITH NOTHING IN IT IS A MISS, NOT A RESET. In a corridor a track is forgiven
         * a missed frame inside [CORRIDOR_TENTATIVE_GAP_MS] — but only on frames that had some
         * other candidate; a frame with none wiped every track. At 30 fps one faint frame just
         * after release threw the start of the flight away (bench, IMG_6053). Only at slow
         * rates: at 120 fps an empty frame is 8 ms and the old rule is right — kept tracks
         * there let a stray start beat the real flight (net01). Outside a corridor, as before.
         */
        if (corridor != null && frameGapMs >= SLOW_FRAME_GAP_MS) {
            tentativeTracks.removeAll { timestampMs - it.lastPoint.timestampMs > CORRIDOR_TENTATIVE_GAP_MS }
        } else {
            tentativeTracks.clear()
        }
    }

    /*
     * THE TRAINED DETECTOR HAS A SAY IN WHAT BECOMES "THE BALL". Only when it is switched on
     * (debug builds, haraan://vision-check) and the tracker asks ([useBallCheck]), and only at promotion: a track whose scored points
     * are mostly "no ball" stays tentative — a knee, an arm, a shadow that moves like a ball —
     * and is looked at again next frame with one more point scored. Points are scored a frame
     * late (the detector needs t+1), so the newest point never counts; with fewer than two
     * scored the motion rules decide alone, exactly as before.
     */
    /*
     * THE AI LOOKS FOR THE BALL, NOT ONLY AT WHAT MOTION FOUND (night net, 2026-12-11).
     *
     * The trained detector used to be a veto only: it could throw a motion candidate out but
     * never find a ball the motion rules missed — and at night the ball goes dim and small by
     * the batter, motion loses it, and the flight ended a few frames after release (no speed).
     * Now a frame where a followed ball is missed asks the detector to look where the track
     * says the ball should be. Its crop is 96 px of a 720 px picture and it says where in the
     * crop the ball is, so one look covers the prediction's error. It is scored a frame late
     * (it needs the frame after), which lands before the next frame is matched, so the track
     * goes on from the found point. Only a sure ball ([BallCheckRunner.BALL_PROB]) inside the
     * gate around the prediction is taken.
     */
    private fun askAiWhereBallShouldBe(timestampMs: Long) {
        if (!aiRescue) return
        val runner = aiRunner ?: return
        val track = confirmedTrack ?: return
        if (track.points.size < AI_RESCUE_MIN_POINTS) return
        val last = track.lastPoint
        val dt = (timestampMs - last.timestampMs).coerceAtLeast(1)
        val px = last.x + track.velocityX * dt
        val py = last.y + track.velocityY * dt
        if (px < 0f || px > 1f || py < 0f || py > 1f) return
        /*
         * ONLY ON THE WAY TO THE BATTER, AND ONLY A FEW FRAMES (the first night replay). Left
         * to itself the AI followed the ball on after it reached the batter — hit away, rolling,
         * thrown back — and those overlong tracks kept the next delivery out (3 of 5 found
         * instead of 4). It fills at most [AI_RESCUE_MAX_RUN] missed frames in a row, and none
         * once the ball is level with the batter's stumps.
         */
        if (track.points.takeLast(AI_RESCUE_MAX_RUN).count { it.rescued } >= AI_RESCUE_MAX_RUN) return
        target?.let { tg -> if (py >= tg.y - AI_RESCUE_STOP_ABOVE_TARGET) return }
        val speed = sqrt((track.velocityX * track.velocityX + track.velocityY * track.velocityY).toDouble()).toFloat()
        val gate = (AI_RESCUE_GATE_FLOOR + AI_RESCUE_GATE_SPEED_SHARE * speed * dt).coerceAtMost(AI_RESCUE_GATE_MAX)
        runner.submit(timestampMs, listOf(BallCheckRunner.Item(px, py) { p, x, y ->
            if (p < BallCheckRunner.BALL_PROB) return@Item
            // Still the same flight, and nothing newer has joined it since.
            if (confirmedTrack !== track || track.lastPoint !== last) return@Item
            val dx = x - px
            val dy = y - py
            if (sqrt((dx * dx + dy * dy).toDouble()) > gate) return@Item
            val found = Candidate(x, y, last.area, last.circularity, last.aspect, timestampMs).also { it.aiProb = p; it.rescued = true }
            val vx = (x - last.x) / dt
            val vy = (y - last.y) / dt
            track.points.add(found)
            track.velocityX = 0.75f * vx + 0.25f * track.velocityX
            track.velocityY = 0.75f * vy + 0.25f * track.velocityY
            missedConfirmedFrames = 0
            trackingState = TrackingState.CONFIRMED
            rescuedAi++
            if (sightings.isEmpty() || sightings.last().timestampMs < timestampMs) {
                sightings.add(BallSighting(timestampMs = timestampMs, x = x, y = y, trackingConfidence = p, areaPx = last.area.toInt()))
            }
            debug?.invoke("t=$timestampMs AI FOUND %.3f,%.3f p=%.2f (predicted %.3f,%.3f)".format(x, y, p, px, py))
            runCatching { Log.i(TAG, "ai found ball t=$timestampMs p=%.2f, ${track.points.size} pts".format(p)) }
        }))
    }

    private fun aiAgrees(track: TrackHypothesis): Boolean {
        if (aiRunner == null) return true
        val scored = track.points.filter { !it.aiProb.isNaN() }
        if (scored.size < AI_MIN_SCORED) return true
        return scored.count { it.aiProb >= BallCheckRunner.BALL_PROB } * 2 >= scored.size
    }

    private fun resetTrackingState() {
        trackingState = TrackingState.LOST
        tentativeTracks.clear()
        confirmedTrack = null
        missedConfirmedFrames = 0
    }



    override fun track(): List<BallSighting> = sightings.toList()

    /**
     * The longest track not yet confirmed — first and last time, points — when it looks like a
     * ball coming down the picture: at least [TENTATIVE_FOR_AI_POINTS] points over
     * [TENTATIVE_FOR_AI_MS], lower in the picture at its end. The AI reads such a stretch
     * too ([AiPassScan]): the 12-03 night clip's 38.3 s ball was held only like this, in short
     * tentative runs, never confirmed, and nothing read it (2026-12-19).
     */
    fun descendingTentative(): Triple<Long, Long, Int>? = tentativeTracks
        .filter { tr ->
            tr.points.size >= TENTATIVE_FOR_AI_POINTS &&
                tr.lastPoint.timestampMs - tr.points.first().timestampMs >= TENTATIVE_FOR_AI_MS &&
                tr.lastPoint.y - tr.points.first().y >= TENTATIVE_FOR_AI_DROP
        }
        .maxByOrNull { it.points.size }
        ?.let { Triple(it.points.first().timestampMs, it.lastPoint.timestampMs, it.points.size) }

    override fun quality(): TrackQuality {
        if (sightings.size < MIN_POINTS_FOR_TRACK) return TrackQuality.UNCERTAIN

        var jumps = 0
        for (i in 1 until sightings.size) {
            val a = sightings[i - 1]
            val b = sightings[i]
            val gapMs = (b.timestampMs - a.timestampMs).coerceAtLeast(1)
            if (gapMs > TRACK_GAP_LIMIT_MS) continue
            val dx = b.x - a.x
            val dy = b.y - a.y
            if (sqrt((dx * dx + dy * dy).toDouble()) > MAX_STEP_PER_FRAME) jumps++
        }
        if (jumps > sightings.size / 3) return TrackQuality.UNCERTAIN

        val mean = sightings.map { it.trackingConfidence }.average()
        return if (mean >= 0.5 && sightings.size >= 6) TrackQuality.RELIABLE else TrackQuality.PARTIAL
    }

    override fun diagnostics() = VisionDiagnostics(
        framesSeen = framesSeen,
        framesWithCandidate = framesWithCandidate,
        rejectedGlobalMotion = rejectedGlobalMotion,
        rejectedSize = rejectedSize,
        rejectedShape = rejectedShape,
        rejectedTrajectory = rejectedTrajectory,
        averageProcessingMs = if (framesSeen == 0) 0.0 else totalProcessingMs.toDouble() / framesSeen,
        maxProcessingMs = maxProcessingMs,
        rejectedStationary = rejectedStationary,
        rejectedCluster = rejectedCluster,
        trackingState = trackingState.name,
        deflickeredFrames = deflickeredFrames,
        motionFloor = motionFloor,
        aiScored = aiRunner?.scored ?: 0,
        aiBalls = aiRunner?.ballsSeen ?: 0,
        aiVetoed = rejectedAi,
        aiRescued = rescuedAi,
        aiAverageMs = aiRunner?.averageMs ?: 0.0,
    )

    /**
     * [cur] with any floodlight bands taken out against [prev] (see [BandFlicker]) — a new Mat,
     * [cur] released — or [cur] itself when there are none, which is every daylight frame.
     */
    private fun deflicker(prev: Mat, cur: Mat): Mat {
        if (prev.size() != cur.size() || !prev.isContinuous || !cur.isContinuous) return cur
        val w = cur.cols()
        val h = cur.rows()
        val n = w * h
        val pb = scratchPrevBytes?.takeIf { it.size == n } ?: ByteArray(n).also { scratchPrevBytes = it }
        val cb = scratchCurBytes?.takeIf { it.size == n } ?: ByteArray(n).also { scratchCurBytes = it }
        prev.get(0, 0, pb)
        cur.get(0, 0, cb)
        if (BandFlicker.correct(pb, cb, w, h, linesAreColumns) == null) return cur
        val out = Mat(h, w, CvType.CV_8UC1)
        out.put(0, 0, cb)
        cur.release()
        deflickeredFrames++
        return out
    }

    /**
     * The motion floor for this difference: [MIN_MOTION_DIFF], raised to [NOISE_FLOOR_K] times
     * the difference's median when the sensor is noisy (high gain at night). Most of any frame
     * is still, so the median difference IS the noise; a ball differs by tens of grey levels.
     */
    private fun noiseFloor(diff: Mat): Double {
        val hist = Mat()
        try {
            Imgproc.calcHist(listOf(diff), MatOfInt(0), Mat(), hist, MatOfInt(256), MatOfFloat(0f, 256f))
            val half = diff.rows().toDouble() * diff.cols() / 2
            var acc = 0.0
            for (v in 0 until 256) {
                acc += hist.get(v, 0)[0]
                if (acc >= half) return max(MIN_MOTION_DIFF, NOISE_FLOOR_K * (v + 0.5)).coerceAtMost(MAX_NOISE_FLOOR)
            }
            return MIN_MOTION_DIFF
        } finally {
            hist.release()
        }
    }

    /*
     * A DARK SCENE, A DIMMER BALL. Everything that moves differs from what it covers by a share of
     * the light. Under simulated floodlights 40 % darker than day, the far ball's difference fell
     * below the following cap of 22 (Otsu sat around it) and made no blob at all from 270 ms
     * before the stumps: the 30 fps yorker read 83 km/h for 95 (2026-11-29). So in a dark frame
     * the floor and the cap come down with the light, never below half; at [BRIGHT_SCENE_MEAN]
     * and above — every daylight bench clip (132-168) — the scale is exactly 1. The noise floor
     * still applies on top, so the threshold never drops into the sensor's noise.
     */
    private fun darkScale(): Double = if (!nightHandling || !darkBoost) 1.0 else (sceneMean / BRIGHT_SCENE_MEAN).coerceIn(MIN_DARK_SCALE, 1.0)

    /** Mean of every 16th pixel of every 8th row: the scene's brightness, cheaply. */
    private fun sampledMean(luma: ByteArray, width: Int, height: Int, rowStride: Int): Double {
        var sum = 0L
        var n = 0
        var y = 0
        while (y < height) {
            val base = y * rowStride
            var x = 0
            while (x < width && base + x < luma.size) { sum += luma[base + x].toInt() and 0xff; n++; x += 16 }
            y += 8
        }
        return if (n == 0) 255.0 else sum.toDouble() / n
    }

    private class Presence(val fraction: Double, val cx: Double, val cy: Double)

    /**
     * How much of [box] differs from the learned background in [cur], and the centre of what
     * does — or null while the background is still being learned (then nothing is judged).
     */
    private fun presence(cur: Mat, box: Rect): Presence? {
        val bg = background8 ?: return null
        if (backgroundFrames < BACKGROUND_WARMUP_FRAMES) return null
        val pad = 2
        val x0 = (box.x - pad).coerceAtLeast(0)
        val y0 = (box.y - pad).coerceAtLeast(0)
        val x1 = (box.x + box.width + pad).coerceAtMost(cur.cols())
        val y1 = (box.y + box.height + pad).coerceAtMost(cur.rows())
        if (x1 <= x0 || y1 <= y0) return null
        val roi = Rect(x0, y0, x1 - x0, y1 - y0)
        val diff = Mat()
        val fg = Mat()
        val curRoi = Mat(cur, roi)
        val bgRoi = Mat(bg, roi)
        try {
            Core.absdiff(curRoi, bgRoi, diff)
            Imgproc.threshold(diff, fg, motionFloor, 255.0, Imgproc.THRESH_BINARY)
            val on = Core.countNonZero(fg)
            // Fraction of the ORIGINAL box (not the padded one) that is occupied now.
            val fraction = on.toDouble() / max(1, box.width * box.height)
            if (on == 0) return Presence(0.0, 0.0, 0.0)
            val m = Imgproc.moments(fg, true)
            return Presence(fraction, x0 + m.m10 / m.m00, y0 + m.m01 / m.m00)
        } finally {
            diff.release(); fg.release(); curRoi.release(); bgRoi.release()
        }
    }

    /**
     * Fold this frame into the empty-scene model: quickly where nothing is moving, not at all
     * where something is — so a ball crossing the frame is never learned as background.
     */
    private fun learnBackground(gray: Mat) {
        val bg = background
        if (bg == null || bg.rows() != gray.rows() || bg.cols() != gray.cols()) {
            forgetBackground()
            background = Mat().also { gray.convertTo(it, CvType.CV_32F) }
            background8 = gray.clone()
            backgroundFrames = 1
            return
        }
        val bg8 = background8!!
        val diff = Mat()
        val still = Mat()
        try {
            Core.absdiff(gray, bg8, diff)
            Imgproc.threshold(diff, still, motionFloor, 255.0, Imgproc.THRESH_BINARY_INV)
            val rate = if (backgroundFrames < BACKGROUND_WARMUP_FRAMES) 0.5 else BACKGROUND_LEARN_RATE
            Imgproc.accumulateWeighted(gray, bg, rate, still)
            bg.convertTo(bg8, CvType.CV_8U)
            backgroundFrames++
        } finally {
            diff.release(); still.release()
        }
    }

    private fun forgetBackground() {
        background?.release()
        background = null
        background8?.release()
        background8 = null
        backgroundFrames = 0
    }

    /**
     * The next ball, with the camera still running: the tracks are let go and the picture they were
     * found against is kept. Thrown away too, it took the better part of a second to build again,
     * and a ball bowled two seconds after the last was seen for a fifth of its way (2026-12-24).
     */
    fun nextBall() {
        finished = null
        sightings.clear()
        resetTrackingState()
    }

    override fun reset() {
        finished = null
        forgetBackground()
        rejectedGhost = 0
        forgetRecent()
        previousRotation = null
        sightings.clear()
        resetTrackingState()
        framesSeen = 0
        lastFrameMs = null
        frameGapMs = 0L
        framesWithCandidate = 0
        rejectedGlobalMotion = 0
        rejectedSize = 0
        rejectedShape = 0
        rejectedTrajectory = 0
        rejectedStationary = 0
        rejectedCluster = 0
        rejectedAi = 0
        rescuedAi = 0
        aiRunner = null
        totalProcessingMs = 0
        maxProcessingMs = 0
    }

    override fun release() {
        released = true
        forgetBackground()
        forgetRecent()
        previousRotation = null
        scratchLuma?.release()
        scratchLuma = null
        scratchPacked = null
        aiRunner = null
        resetTrackingState()
    }

    private data class Candidate(
        val x: Float,
        val y: Float,
        val area: Double,
        val circularity: Double,
        val aspect: Double,
        val timestampMs: Long,
    ) {
        /** The trained detector's probability that this is the ball; NaN until scored (or when it is off). */
        var aiProb: Float = Float.NaN
        /** Put on the track by the AI's own search, not found by motion. */
        var rescued = false
    }

    private class TrackHypothesis(seed: Candidate) {
        val points = mutableListOf(seed)
        var velocityX = 0f
        var velocityY = 0f

        val lastPoint: Candidate get() = points.last()
    }

    companion object {
        private const val TAG = "OpenCvBallTracker"
        /** See [descendingTentative]. */
        private const val TENTATIVE_FOR_AI_POINTS = 3
        private const val TENTATIVE_FOR_AI_MS = 30L
        /** Lower in the picture by this much (upright height share) from first point to last. */
        private const val TENTATIVE_FOR_AI_DROP = 0.008f

        /**
         * The AI looks for a lost ball ([askAiWhereBallShouldBe]). OFF: on the 12-03 night net
         * clip (5 deliveries) it found 3 with 3 wrong calls, against 4 with 2 without it — it
         * kept false tracks alive as well as real ones. Kept for tuning: haraan://net-replay
         * --ez rescue true.
         */
        @Volatile var aiRescue = false

        /** A flight is followed by the AI once it has this many points. */
        private const val AI_RESCUE_MIN_POINTS = 3
        /** At most this many AI-found points in a row. */
        private const val AI_RESCUE_MAX_RUN = 3
        /** No AI search once the ball is within this much (frame heights) above the batter's stumps' foot. */
        private const val AI_RESCUE_STOP_ABOVE_TARGET = 0.01f
        /** Where the AI's ball may be, around the prediction: a floor, plus a share of a frame's travel. */
        private const val AI_RESCUE_GATE_FLOOR = 0.025f
        private const val AI_RESCUE_GATE_SPEED_SHARE = 0.6f
        private const val AI_RESCUE_GATE_MAX = 0.08f

        /**
         * Loaded once per process. When this fails — an ABI without the native library,
         * a stripped APK — the engine reports unavailable and the app records exactly as
         * it did before. Vision is an enhancement, never a prerequisite for filming.
         */
        @Volatile
        private var loaded: Boolean? = null

        fun ensureLoaded(): Boolean {
            loaded?.let { return it }
            synchronized(this) {
                loaded?.let { return it }
                val ok = runCatching { OpenCVLoader.initLocal() }.getOrDefault(false)
                if (!ok) runCatching { Log.w(TAG, "OpenCV native library unavailable; vision disabled") }
                loaded = ok
                return ok
            }
        }

        /**
         * Night handling ([deflicker], [noiseFloor]) on. Off only for the scoreboard's
         * before/after comparison (`BENCH_OLD_NIGHT`).
         */
        @Volatile
        var nightHandling = true

        /**
         * DARK BOOST — OFF until real night footage decides. In a dark frame it lowers the motion
         * floor and following cap with the light ([darkScale]) and lets a confirmed track accept a
         * tiny blob after a big one ([AREA_QUANTUM]). On the simulated night (2026-11-29) it took the
         * 4K yorker from 88 / 83 to 97 / 94 km/h at 60 / 30 fps and night recall from ~45 % to ~80 %;
         * but on the 464 px WhatsApp net clips it let compression noise in (net03 137 km/h, net08
         * 130, a daylight net01 turned "+8.9°") and lost 1-2 deliveries. Bench: `BENCH_DARK_BOOST=1`.
         */
        @Volatile
        var darkBoost = false

        /** Motion floor = this × the median frame difference, when that beats [MIN_MOTION_DIFF]. */
        const val NOISE_FLOOR_K = 5.0

        /** A track needs this many points scored by the trained detector before it may veto it. */
        const val AI_MIN_SCORED = 2

        /** Never above this: a floor this high would erase a far ball too. */
        const val MAX_NOISE_FLOOR = 30.0

        /** Frames at least this bright (mean grey) keep the full floor and cap; darker ones lower both in proportion. */
        const val BRIGHT_SCENE_MEAN = 130.0

        /** ...but never below this share of them. */
        const val MIN_DARK_SCALE = 0.5

        /** Added to both sizes before a confirmed track compares them: a blob of 1-3 units is mostly rounding. */
        const val AREA_QUANTUM = 2.0

        /** Below this a candidate is sensor noise; above it, it is a person or a shadow. */
        const val MIN_AREA_PX = 14.0

        /** In a corridor: the gate is this share of the ball's own travel, and a step this much faster is not it. */
        const val CORRIDOR_GATE_SPEED_SHARE = 0.8f
        const val CORRIDOR_MAX_SPEEDUP = 2.0f

        /** The confirmed-track gate never closes tighter than this (frame widths). */
        const val MIN_GATE_FLOOR = 0.012f

        /** The corridor funnel's half-width at the batter's stumps; see [inFunnel]. */
        const val FUNNEL_HALF_WIDTH_AT_STUMPS = 0.14f

        /** A fresh corridor flight starts at least this far above the batter's stumps. */
        const val FRESH_MIN_ABOVE_TARGET = 0.06

        /** A coasting corridor flight this long is not replaced by a newcomer. */
        const val CORRIDOR_HOLD_POINTS = 8

        /** A confirmed corridor flight is being followed once it is this long ([following])… */
        const val FOLLOW_MIN_MS = 60L
        /** …and has at least this many points. */
        const val FOLLOW_MIN_POINTS = 3

        /** Frames this far apart (slower than ~40 fps) keep their tracks through an empty frame. */
        const val SLOW_FRAME_GAP_MS = 25L

        /** While following a corridor flight, the raw floor's share of [MIN_AREA_PX]. */
        const val FOLLOWING_RAW_FLOOR = 0.6

        /** Following a corridor flight, the motion threshold is never above this; see [detect]. */
        const val CORRIDOR_MAX_MOTION_DIFF = 22.0

        /** The shortest time between the two frames differenced; see [recent]. */
        const val DIFF_SPAN_MS = 25L

        /** A replaced trail at least this long is kept as a finished flight. */
        const val FINISHED_MIN_POINTS = 5

        /** Most pixels a corridor is analysed at; about what the whole frame costs at 1.5. */
        const val CORRIDOR_PIXEL_BUDGET = 300_000.0

        /** Raw-pixel blob floor in a corridor, as a multiple of [MIN_AREA_PX]. */
        const val CORRIDOR_RAW_FLOOR = 1.5

        /** Heading for the batter's stumps: within this, a slow candidate is still a ball. */
        const val TOWARDS_TARGET_DEG = 40.0

        /** ...and down to this share of the normal speed floor. */
        const val SLOW_TOWARDS_TARGET = 0.35f

        /**
         * A new track must head for the stumps within this to be promoted. The real ball on
         * the net video headed 7 degrees off; a bus behind the net, moving across, 38.
         */
        const val PROMOTE_TOWARDS_TARGET_DEG = 25.0

        /** tan(35 degrees): how steeply a corridor track must fall to be promoted. The ball on the net video fell at 60-70; far-end movers drifted at under 20. */
        const val FALLING_MIN_SLOPE = 0.70f

        /** Each step of a new track in a corridor must head for the stumps within this. */
        const val CORRIDOR_STEP_DEG = 35.0

        /** A new track in a corridor may skip one frame at 30 fps. */
        const val CORRIDOR_TENTATIVE_GAP_MS = 110L

        /** Sideways motion, in frame widths per step, below which a reversal is not judged. */
        const val REVERSE_MIN_STEP = 0.006f

        /** A confirmed ball in a corridor may go unseen this long (it fades going away). */
        const val CORRIDOR_COAST_FRAMES = 4
        const val CORRIDOR_COAST_GAP_MS = 200L

        /** New tracks seeded per frame, and held at once, inside a corridor. */
        const val CORRIDOR_SEEDS = 6
        const val CORRIDOR_MAX_TENTATIVE = 14

        /** A ball going away moves little in the picture; this share of the usual displacement confirms it. */
        const val TARGET_DISPLACEMENT_SHARE = 0.5f

        /** The finest [setDetail] allowed: 720 wide off a 1280 frame is 1.5. */
        const val MAX_DETAIL = 2.0
        const val MAX_AREA_PX = 180.0

        /** Frames before the empty-scene model is trusted to call a ghost. */
        const val BACKGROUND_WARMUP_FRAMES = 6

        /** How fast still pixels are learned into the empty scene, per frame. */
        const val BACKGROUND_LEARN_RATE = 0.08

        /** Below this share of its box actually occupied NOW, a moving blob is a ghost. */
        const val GHOST_MAX_PRESENCE = 0.18

        /** A ball close to the lens, allowed only when round: see the size gate in [detect]. */
        const val MAX_NEAR_BALL_AREA_PX = 1100.0
        const val NEAR_BALL_MIN_CIRCULARITY = 0.78
        const val NEAR_BALL_MAX_ASPECT = 1.5

        /** 1.0 is a perfect circle. Motion blur stretches a ball, so this cannot be strict. */
        const val MIN_CIRCULARITY = 0.45

        /** Above this share of moving pixels, the camera moved rather than the subject. */
        const val GLOBAL_MOTION_LIMIT = 0.12

        /**
         * Smallest frame difference, in grey levels after the 5×5 blur, that counts as
         * motion. A still scene on a Realme RMX3933 differs by at most 7; a ball by tens.
         */
        const val MIN_MOTION_DIFF = 12.0

        /** Fraction of the frame a ball can cross between adjacent frames. */
        const val MAX_STEP_PER_FRAME = 0.30f

        /** Longer than this and the next sighting is a new flight, not a continuation. */
        const val TRACK_GAP_LIMIT_MS = 400L

        const val MIN_POINTS_FOR_TRACK = 3

        // Ballistic flight constraints
        const val MIN_FLIGHT_SPEED_PER_MS = 0.00050f
        const val MAX_FLIGHT_SPEED_PER_MS = 0.00650f
        const val BODY_CLUSTER_MIN_AREA = 700.0
        const val MAX_ASPECT_RATIO = 3.2
        const val GATE_RADIUS_BASE = 0.05f
        const val MAX_COAST_FRAMES = 2
        const val MAX_COAST_GAP_MS = 160L
        /*
         * One dropped frame allowed while a ball is being picked up: at 30 fps that is a
         * 67 ms gap, and the analyser drops frames by design when it falls behind
         * (KEEP_ONLY_LATEST). At 55 ms a single drop at release threw the start away.
         */
        const val MAX_TENTATIVE_GAP_MS = 75L
        const val MIN_POINTS_FOR_CONFIRMATION = 3

        /** Across-the-frame speed (frame widths per ms) below which a ball counts as going straight. */
        const val BOUNCE_STILL_ACROSS = 0.00005f
        const val MIN_CONFIRMATION_DISPLACEMENT = 0.045f
        const val SEED_MIN_CIRCULARITY = 0.70
        const val MAX_TENTATIVE_TRACKS = 5
    }
}
