package com.haraan.app.ui.matches

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.RemoteConfigStore
import com.haraan.app.ui.DismissOnBack
import com.haraan.app.ui.Feel
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The first-run ActionBoard tour: the board dims, one real control stays lit in a cut-out and
 * a short line with a hand-drawn arrow says what it is. The steps play by themselves, one after
 * another and round again, until the player taps "Okay, Got It!".
 *
 * Shown on every ActionBoard visit until the player taps "Okay, Got It!", then never again on this install (the flag lives in its own prefs file, kept out of Auto
 * Backup so a reinstall starts fresh). Back only puts it away for that visit. /control → Platform → ActionBoard tour can switch it off, reword or
 * drop steps, and raise the version to show it again on every phone. Without a server answer
 * the built-in steps below run.
 */
object ActionBoardTour {
    private const val PREFS = "haraan_tour"
    private const val KEY_SEEN = "actionboard_seen_version"

    /** The controls a step can light, by key, in window coordinates. Filled by [tourTarget]. */
    internal val targets = mutableStateMapOf<String, Rect>()

    /** Built-in order and words; the server's list (same keys) replaces them. */
    val BUILT_IN: List<Pair<String, String>> = listOf(
        "create" to "Start your own match here and score it ball by ball",
        "boards" to "Live matches, results and the district rankings, all up here",
        "sports" to "Pick a sport to see only its matches",
        "search" to "Find players near you and follow them",
        "nav" to "Your feed, chats, alerts and profile are down here",
    )

    fun seenVersion(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_SEEN, 0)

    fun markSeen(context: Context, version: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_SEEN, version).apply()
    }
}

/** Marks this control as a tour step's spotlight. Its real bounds are read on every layout. */
fun Modifier.tourTarget(key: String): Modifier = onGloballyPositioned { coords ->
    val r = coords.boundsInWindow()
    if (r.width > 0f && r.height > 0f && ActionBoardTour.targets[key] != r) ActionBoardTour.targets[key] = r
}

private data class TourStep(val key: String, val title: String)

/**
 * Runs the tour over the board when it is due. Place it last inside the screen's root, so it
 * draws over everything and its Back handler outranks the screen's own.
 *
 * [canStart]: the board itself is on screen with nothing over it (no poster, sheet or tab).
 * Returns true while the tour is still owed on this phone, so the opening ad can wait for it.
 */
@Composable
fun ActionBoardTourOverlay(canStart: Boolean): Boolean {
    val context = LocalContext.current
    val cfg = RemoteConfigStore.config.actionboardTour
    val loaded = RemoteConfigStore.loaded
    // Give the server a moment to answer (it may have switched the tour off); then the
    // built-in copy runs regardless — offline phones still get it.
    var waitedOut by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(4_000); waitedOut = true }

    val version = cfg?.version ?: 1
    var seen by remember { mutableIntStateOf(ActionBoardTour.seenVersion(context)) }
    val steps = remember(cfg) {
        if (cfg == null) {
            ActionBoardTour.BUILT_IN.map { TourStep(it.first, it.second) }
        } else {
            val words = ActionBoardTour.BUILT_IN.toMap()
            cfg.steps.mapNotNull { s ->
                val fallback = words[s.key] ?: return@mapNotNull null
                TourStep(s.key, s.title.ifBlank { fallback })
            }
        }
    }
    val due = (cfg?.enabled ?: true) && seen < version && steps.isNotEmpty()

    var open by remember { mutableStateOf(false) }
    // The steps are frozen at opening, so a config refresh mid-tour can't reshuffle them.
    var running by remember { mutableStateOf<List<TourStep>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }

    LaunchedEffect(canStart, due, loaded || waitedOut) {
        if (open || !canStart || !due || !(loaded || waitedOut)) return@LaunchedEffect
        delay(700) // the board's first layout and the header's enter settle first
        val ready = steps.filter { ActionBoardTour.targets[it.key] != null }
        if (ready.isEmpty()) return@LaunchedEffect
        running = ready
        index = 0
        open = true
    }

    // Seen only once the player taps through to the end. Back just puts it away for this
    // visit; it comes back from step 1 the next time they open the ActionBoard.
    val finish = {
        open = false
        ActionBoardTour.markSeen(context, version)
        seen = version
    }
    DismissOnBack(open) { open = false }

    // It plays by itself: each step stays up a few seconds, then the next, looping back to the
    // first, until the player taps "Okay, Got It!" — the one way it ends for good.
    val stepMs = (cfg?.stepSeconds ?: 3) * 1_000L
    LaunchedEffect(open, index) {
        if (!open || running.size < 2) return@LaunchedEffect
        delay(stepMs)
        index = (index + 1) % running.size
    }

    if (open && running.isNotEmpty()) {
        val step = running[index.coerceIn(0, running.lastIndex)]
        TourScrim(
            step = step,
            stepNumber = index + 1,
            stepCount = running.size,
            button = cfg?.button?.ifBlank { null } ?: "Okay, Got It!",
            onGotIt = finish,
        )
    }
    return due
}

/** The warm "pen" colour of the arrow — the rating gold, readable on the dim. */
private val ArrowInk = HaraanColors.RatingGold

@Composable
private fun TourScrim(
    step: TourStep,
    stepNumber: Int,
    stepCount: Int,
    button: String,
    onGotIt: () -> Unit,
) {
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(Size.Zero) }

    // The lit control, padded a touch, in this overlay's own coordinates.
    val pad = with(density) { 6.dp.toPx() }
    val raw = ActionBoardTour.targets[step.key] ?: Rect.Zero
    val hole = Rect(raw.left - origin.x - pad, raw.top - origin.y - pad, raw.right - origin.x + pad, raw.bottom - origin.y + pad)
    val holeAnim by animateRectAsState(hole, spring(dampingRatio = 0.85f, stiffness = 260f), label = "tourHole")

    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }

    // The spotlight's centre decides the side: a control in the top half gets the words below it.
    val below = size.height == 0f || hole.center.y < size.height * 0.55f

    // Where the headline's first/last line ends, for the arrow to start from.
    var lineAnchor by remember(step.key) { mutableStateOf<Offset?>(null) }
    val arrowDraw = remember(step.key) { Animatable(0f) }
    LaunchedEffect(step.key, lineAnchor != null) {
        if (lineAnchor != null) arrowDraw.animateTo(1f, tween(520, delayMillis = 120, easing = FastOutSlowInEasing))
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow(); size = Size(it.size.width.toFloat(), it.size.height.toFloat()) }
            .graphicsLayer { alpha = enter.value }
            // Taps outside the button do nothing — and never reach the board under the dim.
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            drawRect(Color.Black.copy(alpha = 0.84f))
            if (holeAnim.width > 0f) {
                val corner = CornerRadius(14.dp.toPx())
                drawRoundRect(Color.Black, holeAnim.topLeft, holeAnim.size, corner, blendMode = BlendMode.Clear)
                drawRoundRect(
                    Color.White.copy(alpha = 0.22f), holeAnim.topLeft, holeAnim.size, corner,
                    style = Stroke(1.5.dp.toPx()),
                )
            }
            val anchor = lineAnchor
            if (anchor != null && hole.width > 0f) {
                drawCurlyArrow(anchor, hole, below, arrowDraw.value)
            }
        }

        val gap = with(density) { 78.dp.toPx() }
        val side = with(density) { 22.dp.toPx() }
        Layout(
            content = {
                AnimatedContent(
                    targetState = step to stepNumber,
                    transitionSpec = { fadeIn(tween(220, 80)) togetherWith fadeOut(tween(120)) },
                    label = "tourWords",
                ) { (s, n) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "$n of $stepCount",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                        )
                        var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
                        Text(
                            text = s.title,
                            color = Color.White,
                            fontSize = 23.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.Bold,
                            onTextLayout = { layoutResult = it },
                            modifier = Modifier.onGloballyPositioned { c ->
                                // The outgoing step's words are still laid out while they fade.
                                if (s.key != step.key) return@onGloballyPositioned
                                val tl = layoutResult ?: return@onGloballyPositioned
                                val line = if (below) 0 else tl.lineCount - 1
                                val p = c.positionInWindow()
                                lineAnchor = Offset(
                                    p.x - origin.x + tl.getLineRight(line) + with(density) { 10.dp.toPx() },
                                    p.y - origin.y + (tl.getLineTop(line) + tl.getLineBottom(line)) / 2f,
                                )
                            },
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = button,
                        color = HaraanColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .pressable(haptic = Feel.COMMIT, onClick = onGotIt)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White)
                            .padding(horizontal = 28.dp, vertical = 14.dp),
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            // Room on the right for the arrow's curl.
            val wordsMax = (w - side * 2 - with(density) { 84.dp.toPx() }).toInt().coerceAtLeast(1)
            val words = measurables[0].measure(Constraints(maxWidth = wordsMax))
            val btn = measurables[1].measure(Constraints(maxWidth = w))
            val btnGap = with(density) { 40.dp.toPx() }.toInt()
            layout(w, h) {
                if (below) {
                    val top = (hole.bottom + gap).toInt().coerceAtMost(h - words.height - btn.height - btnGap)
                    words.place(side.toInt(), top)
                    btn.place((w - btn.width) / 2, top + words.height + btnGap)
                } else {
                    val top = (hole.top - gap - words.height).toInt().coerceAtLeast(btn.height + btnGap)
                    words.place(side.toInt(), top)
                    btn.place((w - btn.width) / 2, top - btnGap - btn.height)
                }
            }
        }
    }
}

/**
 * A pen-drawn arrow: out from the end of the headline, one loop, then down (or up) to the
 * lit control, with an open arrowhead. Drawn progressively by [progress] (0..1).
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCurlyArrow(
    start: Offset,
    hole: Rect,
    below: Boolean,
    progress: Float,
) {
    if (progress <= 0f) return
    val d = 1.dp.toPx()
    // v grows toward the spotlight; u grows to the right (or left when there's no room).
    val dir = if (below) -1f else 1f
    val h = if (start.x + 70 * d > size.width - 10 * d) -1f else 1f
    val endY = if (below) hole.bottom + 8 * d else hole.top - 8 * d
    val endX = (start.x + 34 * d * h).coerceIn(hole.left + 18 * d, hole.right - 18 * d)
    fun at(u: Float, v: Float) = Offset(start.x + u * h, start.y + v * dir)
    val eu = (endX - start.x) * h
    val ev = (endY - start.y) * dir

    val pts = ArrayList<Offset>(96)
    // 1. Out from the text, dipping a little away from the target.
    run {
        val p0 = Offset(0f, 0f); val c = Offset(24 * d, -10 * d); val p1 = Offset(42 * d, 0f)
        for (i in 0..14) {
            val t = i / 14f; val m = 1 - t
            pts += at(m * m * p0.x + 2 * m * t * c.x + t * t * p1.x, m * m * p0.y + 2 * m * t * c.y + t * t * p1.y)
        }
    }
    // 2. The loop, tangent-continuous with the stroke coming in.
    val r = 12 * d
    val th0 = Math.toRadians(-60.0)
    val cx = 42 * d - r * cos(th0).toFloat()
    val cy = 0f - r * sin(th0).toFloat()
    for (i in 1..30) {
        val th = th0 + Math.toRadians(300.0) * i / 30
        pts += at(cx + r * cos(th).toFloat(), cy + r * sin(th).toFloat())
    }
    // 3. The tail, sweeping out and down to the control.
    run {
        val thEnd = th0 + Math.toRadians(300.0)
        val p0 = Offset(cx + r * cos(thEnd).toFloat(), cy + r * sin(thEnd).toFloat())
        val tan = Offset(-sin(thEnd).toFloat(), cos(thEnd).toFloat())
        val c1 = p0 + tan * (26 * d)
        val c2 = Offset(eu + 14 * d, ev - 44 * d)
        val p3 = Offset(eu, ev)
        for (i in 1..40) {
            val t = i / 40f; val m = 1 - t
            val x = m * m * m * p0.x + 3 * m * m * t * c1.x + 3 * m * t * t * c2.x + t * t * t * p3.x
            val y = m * m * m * p0.y + 3 * m * m * t * c1.y + 3 * m * t * t * c2.y + t * t * t * p3.y
            pts += at(x, y)
        }
    }

    val shown = (pts.size * progress).toInt().coerceIn(2, pts.size)
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until shown) lineTo(pts[i].x, pts[i].y)
    }
    val stroke = Stroke(width = 2.6f * d, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(path, ArrowInk, style = stroke)

    if (shown == pts.size) {
        val tip = pts.last()
        val prev = pts[pts.size - 4]
        val len = hypot(tip.x - prev.x, tip.y - prev.y).coerceAtLeast(0.001f)
        val back = Offset((prev.x - tip.x) / len, (prev.y - tip.y) / len)
        val head = 11 * d
        fun rot(o: Offset, deg: Double): Offset {
            val a = Math.toRadians(deg)
            return Offset((o.x * cos(a) - o.y * sin(a)).toFloat(), (o.x * sin(a) + o.y * cos(a)).toFloat())
        }
        val headPath = Path().apply {
            val l = tip + rot(back, 32.0) * head
            val rr = tip + rot(back, -32.0) * head
            moveTo(l.x, l.y); lineTo(tip.x, tip.y); lineTo(rr.x, rr.y)
        }
        drawPath(headPath, ArrowInk, style = stroke)
    }
}
