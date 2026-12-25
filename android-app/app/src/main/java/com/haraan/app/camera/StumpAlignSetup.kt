package com.haraan.app.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import com.haraan.app.ui.Feel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.vision.FrameBox
import com.haraan.app.vision.Point2
import com.haraan.app.vision.StumpAlignGuide

/** Where Setup's boxes were left, and how they came to be there. */
internal class SetupPlaced(
    val far: StumpAlignGuide.Box,
    val near: StumpAlignGuide.Box,
    /** Not touched, and the set is where it is held or seen: that reading is kept. */
    val farFound: Boolean,
    val nearFound: Boolean,
    /** The batter's box was sized by hand, or opened on a set already sized. */
    val farSized: Boolean,
    val nearSized: Boolean,
)

/**
 * SET UP LIKE A BALL-TRACKING CAMERA: two boxes, line the stumps up in them, done.
 *
 * The camera used to find the stumps on its own — seconds of searching, and a lock the bowler
 * knocked out on every run-up. Here the person setting up puts both sets where they belong:
 * the batter's stumps in the small box, the bowler's in the large one. Each box turns green
 * when the detector sees stumps in it, and Done locks both at once — the detector's own
 * reading where it has one, the box where it has not — so the first ball is tracked with
 * the wickets already known.
 *
 * THE BOXES MOVE. A tripod is never exactly where the guide assumes, and at night the
 * detector may not see stumps at all, so each box can be dragged onto its stumps and sized
 * by its corner handle. Done then locks them where they were put.
 */
@Composable
internal fun StumpAlignSetup(
    guide: StumpAlignGuide.Guide,
    uprightAspect: Float,
    /** The batter's stumps' base as the detector sees them now, or null. */
    farSeen: Point2?,
    /** The bowler's stumps' base as the detector sees them now, or null. */
    nearSeen: Point2?,
    /**
     * The sets already placed by hand or held, or null. The boxes open on them; they are NOT
     * passed as seen: a held mark is the old place, and a box let go near it was pulled back
     * onto it, away from the stumps the finger had just found (turf, 2026-12-25).
     */
    heldFar: StumpAlignGuide.Box? = null,
    heldNear: StumpAlignGuide.Box? = null,
    /** The zoom the held sets were placed at. */
    heldZoom: Float = 1f,
    onDone: (SetupPlaced) -> Unit,
    onCancel: () -> Unit,
    /** The live preview as shown, for the magnifier (PreviewView.bitmap); null shows none. */
    picture: () -> android.graphics.Bitmap? = { null },
    /** The lens's zoom now; [guide] is for 1×, and the boxes are scaled to this. */
    zoom: Float = 1f,
    maxZoom: Float = 1f,
    /** Two fingers on the picture (not on a box), or a stop on the zoom pill. */
    onZoom: (Float) -> Unit = {},
) {
    // As they were when Setup opened: while it is open the boxes are the person's.
    val farAtOpen = remember { heldFar }
    val nearAtOpen = remember { heldNear }
    val heldAt = remember { heldZoom.coerceAtLeast(0.1f) }
    var far by remember(guide) {
        mutableStateOf(farAtOpen?.zoomedBy((zoom / heldAt).toDouble()) ?: guide.far.zoomedBy(zoom.toDouble()))
    }
    var near by remember(guide) {
        mutableStateOf(nearAtOpen?.zoomedBy((zoom / heldAt).toDouble()) ?: guide.near.zoomedBy(zoom.toDouble()))
    }
    /*
     * THE BOXES RIDE THE ZOOM. CameraX crops about the middle, so a set of stumps at x moves to
     * 0.5 + (x - 0.5)·k: the boxes go with them, placed or not, and stay on what they were on.
     */
    var boxesAt by remember(guide) { mutableFloatStateOf(zoom) }
    LaunchedEffect(zoom) {
        val k = (zoom / boxesAt).toDouble()
        if (kotlin.math.abs(k - 1.0) > 1e-4) {
            far = far.zoomedBy(k)
            near = near.zoomedBy(k)
        }
        boxesAt = zoom
    }
    // Cancel leaves the lens as it was found: the stumps already locked were placed at that zoom.
    val zoomAtOpen = remember { zoom }
    val zoomNow by rememberUpdatedState(zoom)
    val maxZoomNow by rememberUpdatedState(maxZoom)
    val onZoomNow by rememberUpdatedState(onZoom)
    var farMoved by remember(guide) { mutableStateOf(false) }
    var nearMoved by remember(guide) { mutableStateOf(false) }
    var farSized by remember(guide) { mutableStateOf(farAtOpen != null) }
    var nearSized by remember(guide) { mutableStateOf(nearAtOpen != null) }
    // What a finger holds now, for the magnifier; and the overlay's size, to place it.
    var holding by remember { mutableStateOf<Grab?>(null) }
    var overlaySize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val view = LocalView.current
    // A held set nobody touched, at the zoom it was placed at, is kept as it is.
    val sameZoom = kotlin.math.abs(zoom - heldAt) < 0.01f
    val farOk = (farAtOpen != null && !farMoved && sameZoom) ||
        (farSeen != null && !farMoved && far.contains(farSeen, FAR_PAD_ACROSS, FAR_PAD_DOWN))
    val nearOk = (nearAtOpen != null && !nearMoved && sameZoom) ||
        (nearSeen != null && !nearMoved && near.contains(nearSeen, NEAR_PAD_ACROSS, NEAR_PAD_DOWN))
    Box(Modifier.fillMaxSize().onSizeChanged { overlaySize = it }) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(guide, uprightAspect) {
                    /*
                     * EASY TO TAKE HOLD OF (2026-12-10). The small box is a few dozen dp and its
                     * one sizing dot was smaller still. Now the finger takes the NEAREST box
                     * within [GRAB_SLOP] of its edge, a corner within [HANDLE_REACH] sizes it,
                     * and a second finger pinches the box already held. Only the held box moves.
                     */
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val frame = FrameBox.letterbox(size.width.toFloat(), size.height.toFloat(), uprightAspect)
                        if (frame.width <= 0f) return@awaitEachGesture
                        val slop = GRAB_SLOP.toPx()
                        val reach = HANDLE_REACH.toPx()
                        fun boxes() = listOf(true to far, false to near)

                        // A corner first, but only from outside the box or right on the corner:
                        // inside a small box every point is near a corner, and that is a move.
                        fun cornerAt(p: Offset): Pair<Boolean, Int>? = boxes().flatMap { (isFar, b) ->
                            val r = screenRect(b, isFar, frame)
                            cornersOf(r).mapIndexed { i, c -> Triple(isFar to i, (c - p).getDistance(), r) }
                        }.filter { (_, d, r) -> d <= reach && (!r.contains(p) || d <= reach * 0.6f) }
                            .minByOrNull { it.second }?.first

                        // The nearest box within reach; inside both, the smaller (the batter's).
                        fun boxAt(p: Offset): Boolean? = boxes()
                            .map { (isFar, b) -> isFar to distanceOutside(screenRect(b, isFar, frame), p) }
                            .filter { it.second <= slop }
                            .minWithOrNull(compareBy<Pair<Boolean, Float>> { it.second }.thenBy { if (it.first) 0 else 1 })
                            ?.first

                        var grab: Grab? = cornerAt(down.position)?.let { (isFar, i) -> Grab(isFar, i) }
                            ?: boxAt(down.position)?.let { Grab(it, null) }
                        // Where a corner drag started, so its size follows the finger, not drift.
                        var cornerFrom: Pair<StumpAlignGuide.Box, Float>? = null
                        // The zoom a lens pinch has reached; kept here, as the state lags a frame.
                        var lensZoom: Float? = null

                        fun boxOf(g: Grab) = if (g.far) far else near
                        fun put(g: Grab, b: StumpAlignGuide.Box) {
                            if (g.far) { far = b; farMoved = true } else { near = b; nearMoved = true }
                        }
                        fun anchorOf(b: StumpAlignGuide.Box) = frame.toView(Point2(b.centreX, b.baseY))
                        fun take(g: Grab) {
                            grab = g
                            holding = g
                            if (g.corner != null) {
                                val b = boxOf(g)
                                val c = cornersOf(screenRect(b, g.far, frame))[g.corner]
                                cornerFrom = b to (c - anchorOf(b)).getDistance().coerceAtLeast(1f)
                            }
                            view.performHapticFeedback(Feel.SELECT)
                        }
                        grab?.let { down.consume(); take(it) }

                        // A gesture cut short (the screen turned, setup closed) must not leave the lens up.
                        try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            var g = grab
                            if (g == null) {
                                if (pressed.size < 2) continue
                                val c = pressed.fold(Offset.Zero) { a, ch -> a + ch.position } / pressed.size.toFloat()
                                val isFar = if (lensZoom != null) null else boxAt(c)
                                if (isFar == null) {
                                    // Two fingers on the picture, clear of both boxes: the lens zooms.
                                    if (lensZoom == null) lensZoom = zoomNow
                                    val z = ((lensZoom ?: 1f) * event.calculateZoom()).coerceIn(1f, maxOf(1f, maxZoomNow))
                                    if (z != lensZoom) { lensZoom = z; onZoomNow(z) }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    continue
                                }
                                take(Grab(isFar, null))
                                g = grab!!
                            }
                            val held = boxOf(g)
                            if (pressed.size >= 2) {
                                // Two fingers: carry by the middle of them, size by their spread.
                                if (g.corner != null) { g = Grab(g.far, null); grab = g; holding = g }
                                val pan = event.calculatePan()
                                val zoom = event.calculateZoom()
                                put(g, held.moved(pan.x / frame.width.toDouble(), pan.y / frame.height.toDouble()).scaled(zoom.toDouble(), g.far))
                                if (kotlin.math.abs(zoom - 1f) > 1e-3f) { if (g.far) farSized = true else nearSized = true }
                            } else if (g.corner != null) {
                                val (from, dist0) = cornerFrom ?: (held to 1f)
                                // Steadied on a small box: there the corner sits a few dp from the
                                // base, and plain distance made a short pull four times the size.
                                val gain = maxOf(dist0, CORNER_GAIN.toPx())
                                val k = (gain + (pressed[0].position - anchorOf(from)).getDistance() - dist0) / gain
                                put(g, from.scaled(k.toDouble(), g.far))
                                if (g.far) farSized = true else nearSized = true
                            } else {
                                val pan = event.calculatePan()
                                put(g, held.moved(pan.x / frame.width.toDouble(), pan.y / frame.height.toDouble()))
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }

                        /*
                         * NO SNAP. Letting go used to pull the box onto the detector's reading
                         * if there was one inside it: a mark laid exactly on the stumps moved
                         * off them by itself (turf, 2026-12-25). A finger's place is final.
                         */
                        } finally {
                            holding = null
                        }
                    }
                },
        ) {
            val frame = FrameBox.letterbox(size.width, size.height, uprightAspect)
            fun drawGuide(b: StumpAlignGuide.Box, isFar: Boolean, ok: Boolean) {
                val (across, down) = pads(isFar)
                val r = b.padded(across, down)
                val tl = frame.toView(Point2(r[0], r[1]))
                val br = frame.toView(Point2(r[2], r[3]))
                val tone = if (ok) Found else Wanted
                val held = holding?.far == isFar
                drawRoundRect(
                    tone.copy(alpha = if (held) 0.24f else 0.14f),
                    topLeft = tl,
                    size = Size(br.x - tl.x, br.y - tl.y),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                )
                drawRoundRect(
                    tone,
                    topLeft = tl,
                    size = Size(br.x - tl.x, br.y - tl.y),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    style = Stroke((if (held) 2.5f else 2f).dp.toPx()),
                )
                // Corner brackets that size it, just outside each corner, as a viewfinder's.
                val arm = 11.dp.toPx()
                val gap = 3.dp.toPx()
                val w = 3.5.dp.toPx()
                for ((i, c) in cornersOf(androidx.compose.ui.geometry.Rect(tl, br)).withIndex()) {
                    val sx = if (i == 0 || i == 3) -1f else 1f
                    val sy = if (i < 2) -1f else 1f
                    val o = c + Offset(sx * gap, sy * gap)
                    for (col in listOf(Color.Black.copy(alpha = 0.45f) to w + 2.dp.toPx(), Color.White to w)) {
                        drawLine(col.first, o, o + Offset(-sx * arm, 0f), col.second, StrokeCap.Round)
                        drawLine(col.first, o, o + Offset(0f, -sy * arm), col.second, StrokeCap.Round)
                    }
                }
                // Where the three stumps should stand inside it, faintly.
                for (k in 0..2) {
                    val x = b.baseLeft.x + (b.baseRight.x - b.baseLeft.x) * k / 2.0
                    drawLine(
                        Color.White.copy(alpha = 0.55f),
                        frame.toView(Point2(x, b.baseY)),
                        frame.toView(Point2(x, b.topY)),
                        1.5.dp.toPx(),
                        StrokeCap.Round,
                    )
                }
            }
            drawGuide(far, true, farOk || farMoved || farAtOpen != null)
            // The stumps' own size inside the small box, which is mostly room for error.
            run {
                val tl = frame.toView(Point2(far.baseLeft.x, far.topY))
                val br = frame.toView(Point2(far.baseRight.x, far.baseY))
                drawRect(Color.White.copy(alpha = 0.8f), topLeft = tl, size = Size(br.x - tl.x, br.y - tl.y), style = Stroke(1.dp.toPx()))
            }
            drawGuide(near, false, nearOk || nearMoved || nearAtOpen != null)
        }

        /*
         * THE MAGNIFIER, on the feet of the set being placed: the batter's stumps are a few
         * pixels twenty metres off, and under the finger. The three lines are drawn at the
         * lens's scale, to lay on the three stumps.
         */
        val held = holding
        val frameNow = FrameBox.letterbox(overlaySize.width.toFloat(), overlaySize.height.toFloat(), uprightAspect)
        val placing = held?.let { if (it.far) far else near }
        StumpLoupe(
            focus = placing?.takeIf { frameNow.width > 0f }?.let { frameNow.toView(Point2(it.centreX, it.baseY)) },
            picture = picture,
            frame = frameNow,
        ) { toLens ->
            val b = placing ?: return@StumpLoupe
            for (k in 0..2) {
                val x = b.baseLeft.x + (b.baseRight.x - b.baseLeft.x) * k / 2.0
                drawLine(
                    Brand,
                    toLens(frameNow.toView(Point2(x, b.baseY))),
                    toLens(frameNow.toView(Point2(x, b.topY))),
                    2.dp.toPx(),
                    StrokeCap.Round,
                )
            }
            drawLine(
                Color.White,
                toLens(frameNow.toView(Point2(b.baseLeft.x, b.baseY))),
                toLens(frameNow.toView(Point2(b.baseRight.x, b.baseY))),
                1.5.dp.toPx(),
                StrokeCap.Round,
            )
        }

        // Top right, level with the Last ball chip: the one corner of the picture nothing uses.
        if (maxZoom > 1.05f) {
            val landscape = overlaySize.width > overlaySize.height
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(end = 14.dp, top = if (landscape) 62.dp else 108.dp),
            ) { ZoomPill(zoom, maxZoom, onZoom) }
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xE60A1120))
                .padding(16.dp),
        ) {
            // Down here with the rest, not at the top where the camera's own chips sit.
            Text(
                "Drag each box onto its stumps · pinch a box to size it, the picture to zoom",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Tripod about 1.3 m high, 4 m behind the bowler's stumps, looking straight down the pitch.",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(4.dp))
            // Hand-placed boxes are a full lock (WicketTracker MANUAL): a tin, a bat or stones do.
            Text(
                "No stumps? Put each box where they would stand: bottom on the ground, as tall as a stump.",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(10.dp))
            Status("Batter's stumps — small box", farOk, farMoved)
            Spacer(Modifier.height(4.dp))
            Status("Bowler's stumps — large box", nearOk, nearMoved)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Cancel",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable { if (zoom != zoomAtOpen) onZoom(zoomAtOpen); onCancel() }
                        .padding(vertical = 12.dp),
                )
                Text(
                    "Done",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(2f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brand)
                        .clickable { onDone(SetupPlaced(far, near, farOk, nearOk, farSized, nearSized)) }
                        .padding(vertical = 12.dp),
                )
            }
        }
        }
    }
}

/**
 * 1×, 2×, 3× as a phone's own camera shows them. The stop in use carries the real figure
 * while a pinch is between stops ("1.6×").
 */
@Composable
internal fun ZoomPill(zoom: Float, maxZoom: Float, onZoom: (Float) -> Unit) {
    val stops = listOf(1f, 2f, 3f, 4f).filter { it <= maxZoom + 0.01f }
    val current = stops.lastOrNull { it <= zoom + 0.05f } ?: 1f
    val index = stops.indexOf(current).coerceAtLeast(0)
    val view = androidx.compose.ui.platform.LocalView.current
    val stop = 40.dp
    val gap = 2.dp
    val pad = 3.dp
    val shape = RoundedCornerShape(999.dp)
    // The lit disc slides to the chosen stop, as a phone's own camera does, rather than blinking.
    val litX by androidx.compose.animation.core.animateDpAsState(
        (stop + gap) * index,
        androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "zoomLit",
    )
    Box(
        Modifier
            .clip(shape)
            .background(Color(0xB3070B14))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(pad),
    ) {
        Box(
            Modifier
                .offset(x = litX)
                .size(stop)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            for (s in stops) {
                val on = s == current
                val label = if (on) {
                    val shown = Math.round(zoom * 10f) / 10f
                    if (kotlin.math.abs(shown - Math.round(shown)) < 0.05f) "${Math.round(shown)}×" else "$shown×"
                } else {
                    "${s.toInt()}"
                }
                val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val pressed by press.collectIsPressedAsState()
                val scale by androidx.compose.animation.core.animateFloatAsState(
                    if (pressed) 0.86f else 1f,
                    androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 800f),
                    label = "zoomPress",
                )
                val textSize by androidx.compose.animation.core.animateFloatAsState(
                    if (on) 13f else 11.5f,
                    androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 600f),
                    label = "zoomText",
                )
                Box(
                    Modifier
                        .size(stop)
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .clip(CircleShape)
                        .clickable(interactionSource = press, indication = null) {
                            if (!on || kotlin.math.abs(zoom - s) > 0.05f) {
                                view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                                onZoom(s)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (on) Color.White else Color.White.copy(alpha = 0.62f),
                        fontSize = textSize.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun Status(label: String, ok: Boolean, placed: Boolean) {
    val good = ok || placed
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(if (good) Found else Wanted))
        Spacer(Modifier.size(8.dp))
        Text(
            when {
                ok -> "$label · found"
                placed -> "$label · placed by hand"
                else -> "$label · drag it onto them"
            },
            color = Color.White.copy(alpha = if (good) 0.95f else 0.7f),
            fontSize = 12.sp,
        )
    }
}

/** What a finger holds: the batter's set ([far]) or the bowler's, by a corner (0 TL, 1 TR, 2 BR, 3 BL) or whole. */
private data class Grab(val far: Boolean, val corner: Int?)

private fun pads(isFar: Boolean) = if (isFar) FAR_PAD_ACROSS to FAR_PAD_DOWN else NEAR_PAD_ACROSS to NEAR_PAD_DOWN

/** A box as drawn on screen, padding and all. */
private fun screenRect(b: StumpAlignGuide.Box, isFar: Boolean, frame: FrameBox): androidx.compose.ui.geometry.Rect {
    val (across, down) = pads(isFar)
    val r = b.padded(across, down)
    return androidx.compose.ui.geometry.Rect(frame.toView(Point2(r[0], r[1])), frame.toView(Point2(r[2], r[3])))
}

private fun cornersOf(r: androidx.compose.ui.geometry.Rect) = listOf(r.topLeft, r.topRight, r.bottomRight, r.bottomLeft)

/** How far [p] is outside [r]; 0 inside. */
private fun distanceOutside(r: androidx.compose.ui.geometry.Rect, p: Offset): Float {
    val dx = maxOf(r.left - p.x, 0f, p.x - r.right)
    val dy = maxOf(r.top - p.y, 0f, p.y - r.bottom)
    return kotlin.math.hypot(dx, dy)
}

/** The box as it lands after the lens zooms [k] times more, about the frame's middle. */
private fun StumpAlignGuide.Box.zoomedBy(k: Double): StumpAlignGuide.Box {
    if (k == 1.0) return this
    fun z(v: Double) = 0.5 + (v - 0.5) * k
    return StumpAlignGuide.Box(Point2(z(baseLeft.x), z(baseLeft.y)), Point2(z(baseRight.x), z(baseRight.y)), z(topY)).moved(0.0, 0.0)
}

/** The box carried by ([dx], [dy]) of the frame, kept on the picture. */
private fun StumpAlignGuide.Box.moved(dx: Double, dy: Double): StumpAlignGuide.Box {
    val ddx = dx.coerceIn(minOf(-baseLeft.x, 0.0), maxOf(1.0 - baseRight.x, 0.0))
    val ddy = dy.coerceIn(minOf(-topY, 0.0), maxOf(1.0 - baseY, 0.0))
    return StumpAlignGuide.Box(Point2(baseLeft.x + ddx, baseLeft.y + ddy), Point2(baseRight.x + ddx, baseRight.y + ddy), topY + ddy)
}

/**
 * The box [k] times bigger about its base's middle: wider and taller together — a set of
 * stumps keeps its shape at any distance — standing on the same base. Clamped to sizes a set
 * can take on the screen from where the tripod stands, and never taller than the picture.
 */
private fun StumpAlignGuide.Box.scaled(k: Double, isFar: Boolean): StumpAlignGuide.Box {
    if (width <= 0.0 || !k.isFinite()) return this
    val h = baseY - topY
    val (lo, hi) = if (isFar) FAR_BOX_W else NEAR_BOX_W
    val maxByHeight = if (h > 0.0) width * (MAX_BOX_H / h) else hi
    val newWidth = (width * k).coerceIn(lo, maxOf(lo, minOf(hi, maxByHeight)))
    val kk = newWidth / width
    val half = newWidth / 2
    return StumpAlignGuide.Box(Point2(centreX - half, baseLeft.y), Point2(centreX + half, baseRight.y), baseY - h * kk)
        .moved(0.0, 0.0)
}

/** Stumps' width range, frame widths: the batter's set 20 m off, the bowler's a few metres. */
private val FAR_BOX_W = 0.006 to 0.15
private val NEAR_BOX_W = 0.03 to 0.6
private const val MAX_BOX_H = 0.85
/** How far outside a box's edge a finger still takes hold of it. */
private val GRAB_SLOP = 32.dp
/** How near a corner a finger sizes the box by it: inside the move reach, so near the box is a move. */
private val HANDLE_REACH = 22.dp
/** The least distance a corner pull is measured against, so a small box sizes steadily. */
private val CORNER_GAIN = 110.dp

private val Wanted = Color(0xFFE5484D)
private val Found = Color(0xFF16A34A)
private val Brand = Color(0xFF2563EB)

/** How far off the box a phone set up near enough may put the stumps (frame widths / box heights). */
internal const val FAR_PAD_ACROSS = 0.05
internal const val FAR_PAD_DOWN = 0.9
internal const val NEAR_PAD_ACROSS = 0.08
internal const val NEAR_PAD_DOWN = 0.25
