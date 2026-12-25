package com.haraan.app.camera

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import com.haraan.app.R
import com.haraan.app.theme.SairaCondensed
import com.haraan.app.vision.stumps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.ui.Feel
import com.haraan.app.vision.BallDrag
import com.haraan.app.vision.Point3
import com.haraan.app.vision.ReplayCamera
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * THE PITCH MAP: every ball of this session lying where it landed on a daylight pitch
 * ([PitchTurf]), and beside each length how many — the picture a broadcast shows at the end of
 * a spell (user, 2026-12-26). As on television, little is drawn on the ground itself.
 *
 * Seen from high behind the bowler, so it reads the way the ball was bowled. A drag walks the
 * camera round. A tap on a length leaves only its balls; a tap on a ball says what it was.
 *
 * Only measured landings are drawn. A full toss and a ball whose bounce was not seen are said
 * in words, so the count on the pitch and the balls on it always agree.
 */
@Composable
internal fun PitchMapOverlay(
    balls: List<PitchedBall>,
    ball: BallDrag,
    /** Auto goes on filming behind the map, and the balls it catches land here. */
    filming: Boolean,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val view = LocalView.current
    val context = LocalContext.current
    val map = remember(balls) { PitchMap(balls) }
    var zone by remember { mutableStateOf<PitchZone?>(null) }
    var picked by remember { mutableStateOf<String?>(null) }
    val turf by produceState<PitchTurf?>(null) { value = withContext(Dispatchers.Default) { PitchTurf.shared } }
    val name by produceState<android.graphics.Bitmap?>(null) {
        value = withContext(Dispatchers.Default) {
            android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.haraan_logo_white, android.graphics.BitmapFactory.Options().apply { inScaled = false })
                ?.apply { setHasMipMap(true) }
        }
    }
    val face = remember { ResourcesCompat.getFont(context, R.font.saira_semicondensed_bold) }
    var turn by remember { mutableDoubleStateOf(0.0) }
    var tilt by remember { mutableDoubleStateOf(TILT_START) }
    val camera = remember(turn, tilt) { mapCamera(turn, tilt) }

    // The balls drop in one after another as the map opens; one that lands later is just there.
    val opening = remember { balls.size.coerceAtMost(DROP_MOST) }
    val drop = remember { Animatable(0f) }
    LaunchedEffect(turf != null) {
        if (turf == null) return@LaunchedEffect
        val ms = DROP_MS + DROP_GAP_MS * opening
        drop.animateTo(ms.toFloat(), tween(ms, easing = LinearEasing))
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF5E8A3A))) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toDouble()
            val h = constraints.maxHeight.toDouble()
            val shownNow by rememberUpdatedState(map.landed.filter { zone == null || map.zoneOf(it) == zone })
            val cameraNow by rememberUpdatedState(camera)
            Canvas(
                Modifier
                    .fillMaxSize()
                    // Its own texture: the screen behind redraws all the time while it films, and
                    // the ground must not be drawn again with it.
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .pointerInput(Unit) {
                        detectDragGestures { change, by ->
                            change.consume()
                            turn = (turn - by.x * 0.0022).coerceIn(-TURN_MOST, TURN_MOST)
                            tilt = (tilt + by.y * 0.0012).coerceIn(TILT_LEAST, TILT_MOST)
                        }
                    }
                    .pointerInput(w, h) {
                        detectTapGestures { at ->
                            val near = shownNow
                                .mapNotNull { b -> cameraNow.project(b.at(), w, h)?.let { b to hypot(it.x - at.x, it.y - at.y) } }
                                .minByOrNull { it.second }
                                ?.takeIf { it.second < 26.dp.toPx() }?.first
                            if (near?.id != picked) view.performHapticFeedback(Feel.SELECT)
                            picked = near?.id
                        }
                    },
            ) {
                val ground = turf ?: return@Canvas
                drawIntoCanvas { ground.draw(it.nativeCanvas, camera, w, h, zone ?: map.most, face, name) }
                // The far grass is paler: air and low sun between here and the boundary.
                drawRect(Brush.verticalGradient(0f to Color(0xFFDDE7C0).copy(alpha = 0.34f), 0.42f to Color.Transparent))
                val newest = map.landed.lastOrNull()?.id
                // The far stumps are behind every ball; the near ones are behind the camera.
                stumps(camera, w, h, 0.0, glowing = false, bailsLift = 0f, shadows = SUN_SHADOW, edge = Color(0xFF3B2E17).copy(alpha = 0.8f))
                map.landed.withIndex()
                    .sortedByDescending { camera.toCamera(it.value.at()).z }
                    .forEach { (i, b) ->
                        val since = (drop.value - DROP_GAP_MS * i.coerceAtMost(DROP_MOST)) / DROP_MS
                        restingBall(
                            camera, b, ball, w, h,
                            fall = since.coerceIn(0f, 1f),
                            faded = zone != null && map.zoneOf(b) != zone,
                            ringed = b.id == picked || (picked == null && zone == null && b.id == newest),
                        )
                    }
            }

            // A tab at the edge of the strip for each length, level with it.
            PitchZone.entries.forEach { z ->
                val at = camera.project(Point3(STRIP_HALF_M + 0.16, (z.fromM + z.toM) / 2, 0.0), w, h) ?: return@forEach
                val lit = z == (zone ?: map.most)
                val n = map.counts[z] ?: 0
                Row(
                    Modifier
                        .layout { measurable, limits ->
                            val tab = measurable.measure(limits.copy(minWidth = 0, minHeight = 0))
                            layout(tab.width, tab.height) {
                                // Never off the side, however far round the camera is.
                                tab.place(
                                    at.x.toInt().coerceIn(0, (w.toInt() - tab.width - 8.dp.roundToPx()).coerceAtLeast(0)),
                                    at.y.toInt() - tab.height / 2,
                                )
                            }
                        }
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            view.performHapticFeedback(Feel.SELECT)
                            picked = null
                            zone = if (zone == z) null else z
                        }
                        .padding(vertical = 2.dp)
                        .height(22.dp)
                        .semantics(mergeDescendants = true) { contentDescription = "${z.label}, ${balls(n)}" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.fillMaxHeight().widthIn(min = 26.dp).background(if (lit) Brand else Navy).padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("$n", color = Color.White, fontFamily = SairaCondensed, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 16.sp)
                    }
                    Box(Modifier.fillMaxHeight().background(Color(0xFFF4F5F2)).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
                        Text(
                            z.label,
                            color = if (n == 0) Color(0xFF6B7280) else Navy,
                            fontFamily = SairaCondensed,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            lineHeight = 14.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(start = 20.dp, end = 14.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (filming) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFFF453A)))
                        Spacer(Modifier.width(6.dp))
                        Text("Still filming", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = Legible)
                    }
                }
            }
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xD90B1730))
                    .clickable(onClick = onClose)
                    .semantics { contentDescription = "Close" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(13.dp)) {
                    val s = 2.dp.toPx()
                    drawLine(Color.White, Offset.Zero, Offset(size.width, size.height), s, StrokeCap.Round)
                    drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), s, StrokeCap.Round)
                }
            }
        }

        // The caption: the length tabs' own shape, larger. No panel and no sentence.
        val one = map.landed.indexOfFirst { it.id == picked }.takeIf { it >= 0 }
        val caption = if (one != null) ballCaption(map, one) else mapCaption(map, zone)
        Column(Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Row(Modifier.height(44.dp)) {
                Box(
                    Modifier.fillMaxHeight().widthIn(min = 52.dp).background(Brand).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(caption.number, color = Color.White, fontFamily = SairaCondensed, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 32.sp)
                }
                Box(Modifier.fillMaxHeight().background(Color(0xFFF4F5F2)).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    Text(caption.label, color = Navy, fontFamily = SairaCondensed, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 22.sp, maxLines = 1)
                }
            }
            caption.note?.let {
                Text(
                    it,
                    color = Color.White,
                    fontFamily = SairaCondensed,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.background(Navy).padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

/** What the caption says: a number, what it counts, and at most one short fact under it. */
internal data class MapCaption(val number: String, val label: String, val note: String?)

private fun balls(n: Int) = if (n == 1) "1 ball" else "$n balls"

internal fun mapCaption(map: PitchMap, zone: PitchZone?): MapCaption {
    if (zone != null) {
        val kmh = map.landed.filter { map.zoneOf(it) == zone }.mapNotNull { it.kmh }
        return MapCaption("${map.counts[zone] ?: 0}", zone.label, if (kmh.isEmpty()) null else "Average %.0f km/h".format(kmh.average()))
    }
    // Every ball bowled is in the number, so the ones not lying on the pitch are owned up to.
    val off = listOfNotNull(
        map.fullTosses.takeIf { it > 0 }?.let { if (it == 1) "1 full toss" else "$it full tosses" },
        map.unplaced.takeIf { it > 0 }?.let { "$it not seen landing" },
    )
    return MapCaption("${map.balls.size}", if (map.balls.size == 1) "Ball" else "Balls", off.joinToString(", ").ifEmpty { null })
}

internal fun ballCaption(map: PitchMap, i: Int): MapCaption {
    val b = map.landed[i]
    // Its number among all the balls, so it matches the saved video's.
    val number = map.balls.indexOfFirst { it.id == b.id } + 1
    val where = "%.1f m from the stumps".format(b.y)
    return b.kmh?.let { MapCaption("%.0f".format(it), "km/h", "Ball $number, $where") }
        ?: MapCaption("$number", map.zoneOf(b)?.label.orEmpty(), where)
}

private fun PitchedBall.at(z: Double = 0.0) = Point3(x!!.coerceIn(-2.4, 2.4), y!!, z)

/** [turn] round the pitch from straight behind the bowler, [tilt] up from the ground, both radians. */
private fun mapCamera(turn: Double, tilt: Double): ReplayCamera {
    val out = CAMERA_M * cos(tilt)
    return ReplayCamera(
        eye = Point3(AIM_X + out * sin(turn), AIM_Y + out * cos(turn), CAMERA_M * sin(tilt)),
        target = Point3(AIM_X, AIM_Y, 0.0),
        zoom = CAMERA_ZOOM,
    )
}

/** A ball lying on the pitch: shaded round, lit from above, with its shadow under it. */
private fun DrawScope.restingBall(
    camera: ReplayCamera,
    b: PitchedBall,
    kind: BallDrag,
    w: Double,
    h: Double,
    fall: Float,
    faded: Boolean,
    ringed: Boolean,
) {
    if (fall <= 0f) return
    val foot = camera.project(b.at(), w, h) ?: return
    val r = camera.pixels(BALL_DRAWN_M, b.at(), w, h).toFloat().coerceAtLeast(3.6.dp.toPx())
    // Down, a small hop, and still.
    val height = when {
        fall < 0.6f -> (1f - (fall / 0.6f) * (fall / 0.6f)) * 1.9f
        else -> sin((fall - 0.6f) / 0.4f * Math.PI.toFloat()) * 0.22f
    }
    val c = camera.project(b.at(height.toDouble()), w, h)?.let { Offset(it.x.toFloat(), it.y.toFloat() - r * 0.7f) } ?: return
    val a = if (faded) 0.16f else 1f
    val ground = Offset(foot.x.toFloat(), foot.y.toFloat())
    // Its shadow lies the way the stumps' does, softest at the far end.
    val shade = Offset(ground.x + r * 0.85f, ground.y - r * 0.18f)
    drawOval(
        Brush.radialGradient(
            0f to Color(0xFF2B2110).copy(alpha = 0.55f * a), 0.55f to Color(0xFF2B2110).copy(alpha = 0.34f * a), 1f to Color.Transparent,
            center = shade, radius = r * 1.7f,
        ),
        topLeft = Offset(shade.x - r * 1.7f, shade.y - r * 0.62f),
        size = Size(r * 3.4f, r * 1.24f),
    )
    if (ringed) {
        drawOval(
            Color.White.copy(alpha = 0.95f),
            topLeft = Offset(ground.x - r * 2f, ground.y - r * 1.35f),
            size = Size(r * 4f, r * 2.7f),
            style = Stroke(1.8.dp.toPx()),
        )
    }
    val (light, body, dark) = if (kind == BallDrag.TENNIS) TennisShade else LeatherShade
    drawCircle(
        Brush.radialGradient(
            0f to light.copy(alpha = a), 0.45f to body.copy(alpha = a), 1f to dark.copy(alpha = a),
            center = Offset(c.x - r * 0.32f, c.y - r * 0.38f),
            radius = r * 1.5f,
        ),
        r, c,
    )
}

/** A strip of pitch in the camera's perspective, and two balls on it. */
@Composable
internal fun PitchMapGlyph(modifier: Modifier = Modifier, tint: Color = Color.White) {
    Canvas(modifier) {
        val s = Stroke(1.6.dp.toPx())
        val w = size.width
        val h = size.height
        drawPath(
            Path().apply {
                moveTo(w * 0.34f, h * 0.08f)
                lineTo(w * 0.66f, h * 0.08f)
                lineTo(w * 0.92f, h * 0.92f)
                lineTo(w * 0.08f, h * 0.92f)
                close()
            },
            tint,
            style = s,
        )
        drawCircle(tint, 1.7.dp.toPx(), Offset(w * 0.54f, h * 0.36f))
        drawCircle(tint, 2.1.dp.toPx(), Offset(w * 0.40f, h * 0.66f))
    }
}

private val Legible = androidx.compose.ui.text.TextStyle(
    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.75f), Offset(0f, 1f), 8f),
)

private val Brand = Color(0xFF2563EB)
private val Navy = Color(0xFF0B1730)

/** Low sun behind the bowler's left shoulder. */
private val SUN_SHADOW = listOf(0.62 to -0.26)
private val TennisShade = Triple(Color(0xFFF6FFB0), Color(0xFFCFE33A), Color(0xFF6E7F12))
private val LeatherShade = Triple(Color(0xFFFF9C8F), Color(0xFFB8202B), Color(0xFF4E070D))

private const val STRIP_HALF_M = 1.525
private const val BALL_DRAWN_M = 0.066

private const val AIM_X = 0.62
private const val AIM_Y = 6.7
private const val CAMERA_M = 19.0
private const val CAMERA_ZOOM = 2.9
private const val TILT_START = 0.50
private const val TILT_LEAST = 0.46
private const val TILT_MOST = 1.35
private const val TURN_MOST = 0.6

private const val DROP_MS = 420
private const val DROP_GAP_MS = 55
private const val DROP_MOST = 24
