package com.haraan.app.camera

/**
 * WHAT THE CAMERA TRIES TO FILM AT, IN ORDER.
 *
 * 1080p at 60 is the least ball tracking works from (decided 2026-12-25): at 30 a delivery moves
 * a metre between frames and the bounce falls between two of them, and 720p is not offered at
 * all. So every choice is 1080p60 or better. A phone that cannot do it is not a camera at
 * all, rather than one that misses balls: the last step, 1080p30, is only the picture behind the
 * notice that says so, and nothing is filmed on it ([tracks] is false).
 *
 * Frames before pixels (decided 2026-12-26): the most frames a second the phone lists, at 1080p.
 * A fast ball is in the picture for a third of a second, and more pixels do not show it more
 * often; 4K is for whoever picks it by hand.
 */
internal object CameraLadder {
    enum class Size { UHD, FHD }

    data class Step(val size: Size, val fps: Int)

    const val TRACKING_FPS = 60

    /** The picture behind the notice: never filmed or tracked. */
    val TOO_SLOW = Step(Size.FHD, 30)

    /** Tried first on a phone that lists it for its ordinary camera; few do. */
    const val FASTEST_FPS = 120

    /** [asked] is the pick on the camera screen or /control's setting; one no longer offered means 1080p60. */
    fun steps(asked: String, listsFastest: Boolean = false, offers: (Size) -> Boolean): List<Step> {
        val best = when (asked) {
            CameraQualityPick.P4K_60.key -> listOf(Step(Size.UHD, TRACKING_FPS))
            CameraQualityPick.P1080_60.key -> emptyList()
            else -> if (listsFastest) listOf(Step(Size.FHD, FASTEST_FPS)) else emptyList()
        }
        return (best + Step(Size.FHD, TRACKING_FPS)).filter { offers(it.size) } + TOO_SLOW
    }

    /** Whether the ball can be tracked at the rate the camera settled on; not yet known counts as yes. */
    fun tracks(fps: Int?): Boolean = fps == null || fps >= TRACKING_FPS
}
