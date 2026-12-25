package com.haraan.app.vision

import kotlin.math.abs
import kotlin.math.hypot

/**
 * WHEN HAND-PLACED STUMPS MAY MOVE: only when the phone really did.
 *
 * The stumps placed at Done follow the picture ([OpenCvCameraMotion.sinceKeyframe]) so a nudged
 * tripod does not leave them behind. But at night a bowler walking close to the lens is most of
 * what moves in the picture, the fit followed HIM, and the batter's mark slid up off the stumps
 * and stayed there while the phone stood perfectly still (turf, 2026-12-25).
 *
 * So, while gravity says the phone is still, a new place has to earn it: fits that agree with
 * each other for [AGREE_MS], clear of [DEADBAND_FW], and moving the picture up or down no
 * further than the phone's own tilt can account for. A phone in a hand is followed at once.
 *
 * One per placement; fed from the analyser's thread only.
 */
internal class PinFollow(private val at: List<Point2>) {
    private var applied: FrameMotion = IDENTITY
    private var pending: FrameMotion? = null
    private var pendingSinceMs = 0L

    /**
     * One fit since the stumps were placed. Returns the motion to move them by, or null to leave
     * them where they are. [tiltDy]: how far the phone's tilt since then moves the picture down
     * (frame heights), or null when it is not known.
     */
    fun offer(m: FrameMotion, phoneStill: Boolean, tiltDy: Double?, aspect: Float, nowMs: Long): FrameMotion? {
        if (!phoneStill) {
            pending = null
            return m.also { applied = it }
        }
        if (apart(m, applied, aspect) < DEADBAND_FW) {
            pending = null
            return null
        }
        if (tiltDy != null && abs(m.apply(CENTRE, aspect).y - CENTRE.y - tiltDy) > TILT_TOLERANCE_FH) {
            pending = null
            return null
        }
        val p = pending
        if (p == null || apart(m, p, aspect) > AGREE_FW) {
            pending = m
            pendingSinceMs = nowMs
            return null
        }
        if (nowMs - pendingSinceMs < AGREE_MS) return null
        pending = null
        return m.also { applied = it }
    }

    /** The furthest the two motions put any placed point apart, frame widths. */
    private fun apart(a: FrameMotion, b: FrameMotion, aspect: Float): Double = at.maxOfOrNull { p ->
        val pa = a.apply(p, aspect)
        val pb = b.apply(p, aspect)
        hypot(pa.x - pb.x, (pa.y - pb.y) / (if (aspect > 0f) aspect.toDouble() else 1.0))
    } ?: 0.0

    companion object {
        private val IDENTITY = FrameMotion(0f, 0f, 1f, 0f, inliers = 0, total = 0)
        private val CENTRE = Point2(0.5, 0.5)

        /** Under this a fit is its own noise: about two pixels of a 720-wide frame. */
        const val DEADBAND_FW = 0.003
        const val AGREE_FW = 0.003
        const val AGREE_MS = 1_000L
        /** About a third of a degree of tilt. */
        const val TILT_TOLERANCE_FH = 0.006
    }
}
