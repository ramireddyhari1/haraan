package com.haraan.app.ui.matches.tabs

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.drawable.BitmapDrawable
import android.media.FaceDetector
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Where the face sits in a photo, as fractions of its width and height, plus the photo's own
 * size. [NONE] when no face was found.
 */
private data class FaceSpot(val fx: Float, val fy: Float, val w: Int, val h: Int, val eyes: Float = 0f) {
    companion object { val NONE = FaceSpot(-1f, -1f, 0, 0) }
}

/** One look per photo URL for the life of the process — the same faces repeat across tabs. */
private val faceSpots = ConcurrentHashMap<String, FaceSpot>()

/**
 * A player photo cropped to fill its frame with the FACE in view, not the top edge.
 *
 * Profile photos are anything — selfies, full-length shots under a stadium roof, a group with
 * the player off to one side. Cropping from the top showed ceilings; cropping from the centre
 * cut foreheads. So the photo is looked at once with Android's own face finder
 * ([FaceDetector], no extra library), and the crop is moved so the largest face sits a little
 * above the middle of the frame. No face found → upper third, which suits most portraits.
 */
@Composable
internal fun FaceCropImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var spot by remember(url) { mutableStateOf(faceSpots[url]) }
    var frame by remember { mutableStateOf(IntSize.Zero) }
    val request = remember(url) {
        ImageRequest.Builder(ctx).data(url).allowHardware(false).crossfade(true).build()
    }

    val align = alignmentFor(spot, frame)
    val zoom = zoomFor(spot, frame, align)
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        alignment = align,
        onSuccess = { st ->
            if (spot == null) {
                val bmp = (st.result.drawable as? BitmapDrawable)?.bitmap
                if (bmp != null) scope.launch {
                    val found = withContext(Dispatchers.Default) { findFace(bmp) }
                    faceSpots[url] = found
                    spot = found
                }
            }
        },
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { frame = it }
            .graphicsLayer {
                // A face that is small in a wide shot (a player in front of a temple, a team
                // line-up) is zoomed towards, around the face itself; the frame clips the rest.
                if (zoom != null) {
                    scaleX = zoom.first
                    scaleY = zoom.first
                    transformOrigin = zoom.second
                }
            },
    )
}

/** How far to zoom so a small face fills a fair part of the frame, and where to zoom from. */
private fun zoomFor(spot: FaceSpot?, frame: IntSize, align: BiasAlignment): Pair<Float, TransformOrigin>? {
    if (spot == null || spot == FaceSpot.NONE || spot.eyes <= 0f || frame.width == 0) return null
    val scale = maxOf(frame.width / spot.w.toFloat(), frame.height / spot.h.toFloat())
    val sw = spot.w * scale
    val sh = spot.h * scale
    // Eye distance as a share of the frame's width, after the crop.
    val eyesOnFrame = spot.eyes * sw / frame.width
    val z = (0.13f / eyesOnFrame).coerceIn(1f, 2.6f)
    if (z < 1.15f) return null
    val offX = (1f + align.horizontalBias) / 2f * (sw - frame.width)
    val offY = (1f + align.verticalBias) / 2f * (sh - frame.height)
    val px = ((spot.fx * sw - offX) / frame.width).coerceIn(0f, 1f)
    val py = ((spot.fy * sh - offY) / frame.height).coerceIn(0f, 1f)
    return z to TransformOrigin(px, py)
}

private fun alignmentFor(spot: FaceSpot?, frame: IntSize): BiasAlignment {
    if (spot == null || spot == FaceSpot.NONE || frame.width == 0 || frame.height == 0) {
        return BiasAlignment(0f, -0.45f)
    }
    val scale = maxOf(frame.width / spot.w.toFloat(), frame.height / spot.h.toFloat())
    val sw = spot.w * scale
    val sh = spot.h * scale
    val overX = sw - frame.width
    val overY = sh - frame.height
    // Face centred across, and a little above the middle down (room for the chin and shoulders).
    val left = spot.fx * sw - frame.width * 0.5f
    val top = spot.fy * sh - frame.height * 0.42f
    val bx = if (overX > 1f) (left / overX * 2f - 1f).coerceIn(-1f, 1f) else 0f
    val by = if (overY > 1f) (top / overY * 2f - 1f).coerceIn(-1f, 1f) else 0f
    return BiasAlignment(bx, by)
}

/**
 * ML Kit first — it finds turned and small faces the old finder misses (a player off to one
 * side of a temple photo); the built-in finder stays as the fallback if Play services' model
 * isn't there yet.
 */
private fun findFace(src: Bitmap): FaceSpot {
    val viaMlKit = try {
        val opts = com.google.mlkit.vision.face.FaceDetectorOptions.Builder()
            .setPerformanceMode(com.google.mlkit.vision.face.FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setMinFaceSize(0.04f)
            .build()
        val client = com.google.mlkit.vision.face.FaceDetection.getClient(opts)
        try {
            val faces = com.google.android.gms.tasks.Tasks.await(
                client.process(com.google.mlkit.vision.common.InputImage.fromBitmap(src, 0)),
                8, java.util.concurrent.TimeUnit.SECONDS,
            )
            faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }?.let { f ->
                val b = f.boundingBox
                // Eye distance is about 40% of a face box's width.
                FaceSpot(
                    b.exactCenterX() / src.width, b.exactCenterY() / src.height,
                    src.width, src.height, b.width() * 0.4f / src.width,
                )
            }
        } finally {
            client.close()
        }
    } catch (_: Throwable) {
        null
    }
    return viaMlKit ?: findFaceClassic(src)
}

private fun findFaceClassic(src: Bitmap): FaceSpot = try {
    // The finder wants RGB_565 and an even width; a small copy is plenty to find a face.
    val maxSide = 480f
    val k = minOf(1f, maxSide / maxOf(src.width, src.height))
    var w = (src.width * k).toInt().coerceAtLeast(2)
    if (w % 2 == 1) w -= 1
    val h = (src.height * k).toInt().coerceAtLeast(2)
    val small = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.RGB_565, false)
    val faces = arrayOfNulls<FaceDetector.Face>(4)
    val n = FaceDetector(w, h, faces.size).findFaces(small, faces)
    val best = faces.take(n).filterNotNull()
        .filter { it.confidence() >= 0.3f }
        .maxByOrNull { it.eyesDistance() }
    if (best == null) FaceSpot.NONE else {
        val mid = PointF().also { best.getMidPoint(it) }
        // getMidPoint is between the eyes; the face's centre is a little lower.
        val cy = mid.y + best.eyesDistance() * 0.5f
        FaceSpot(mid.x / w, cy / h, src.width, src.height, best.eyesDistance() / w)
    }
} catch (_: Throwable) {
    FaceSpot.NONE
}
