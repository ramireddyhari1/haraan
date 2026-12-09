package com.haraan.app.camera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/**
 * THE LENS'S ZOOM, set by two fingers on the stumps setup (2026-12-10).
 *
 * At the bowler's end the batter's stumps are twenty metres off and a few pixels wide; a 2×
 * crop puts twice the pixels on them for the tracker as well as for the eye. CameraX zooms
 * every bound stream alike, so the analysed frame is cropped too, and the lens's focal length
 * in frame widths grows by the same [ratio]: the screen scales its [com.haraan.app.vision.CameraIntrinsics]
 * by it, or every range and speed would be off by that factor.
 *
 * Never below 1×: a 0.5× would hand over to the ultra-wide, a different lens with its own
 * distortion that the intrinsics do not describe. Capped at [MAX_ZOOM], past which the phone's
 * own crop only enlarges noise.
 */
internal class CameraZoom {
    private var camera: androidx.camera.core.Camera? = null

    var ratio by mutableFloatStateOf(1f)
        private set

    /** The most this phone's lens allows, up to [MAX_ZOOM]. */
    var max by mutableFloatStateOf(MAX_ZOOM)
        private set

    /** The camera just bound; a rebind starts at 1× in CameraX, so the chosen zoom is put back. */
    fun attach(camera: androidx.camera.core.Camera) {
        this.camera = camera
        set(ratio)
    }

    fun set(wanted: Float) {
        val c = camera
        val top = c?.cameraInfo?.zoomState?.value?.maxZoomRatio
        if (top != null && top >= 1f) max = minOf(top, MAX_ZOOM)
        val v = wanted.coerceIn(1f, max)
        ratio = v
        if (c != null) runCatching { c.cameraControl.setZoomRatio(v) }
    }

    companion object {
        const val MAX_ZOOM = 4f
    }
}
