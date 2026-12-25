package com.haraan.app.camera

import com.haraan.app.data.DEFAULT_VIDEO_QUALITY
import com.haraan.app.data.VIDEO_QUALITY_HIGHEST

/**
 * WHAT THE CAMERA TRIES TO FILM AT, IN ORDER.
 *
 * 1080p at 60 is the least ball tracking works from (decided 2026-12-25): at 30 a delivery moves
 * a metre between frames and the bounce falls between two of them, and 720p is not offered at
 * all. So every choice is 1080p60 or better. A phone that cannot do it is not a camera at
 * all, rather than one that misses balls: the last step, 1080p30, is only the picture behind the
 * notice that says so, and nothing is filmed on it ([tracks] is false).
 */
internal object CameraLadder {
    enum class Size { UHD, FHD }

    data class Step(val size: Size, val fps: Int)

    const val TRACKING_FPS = 60

    /** The picture behind the notice: never filmed or tracked. */
    val TOO_SLOW = Step(Size.FHD, 30)

    /** [asked] is the pick on the camera screen or /control's setting; one no longer offered means 1080p60. */
    fun steps(asked: String, offers: (Size) -> Boolean): List<Step> {
        val sizes = when (asked) {
            CameraQualityPick.P4K_60.key, VIDEO_QUALITY_HIGHEST, DEFAULT_VIDEO_QUALITY -> listOf(Size.UHD, Size.FHD)
            else -> listOf(Size.FHD)
        }
        return sizes.filter(offers).map { Step(it, TRACKING_FPS) } + TOO_SLOW
    }

    /** Whether the ball can be tracked at the rate the camera settled on; not yet known counts as yes. */
    fun tracks(fps: Int?): Boolean = fps == null || fps >= TRACKING_FPS
}
