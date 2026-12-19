package com.haraan.app.ui.matches

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

// Natural skin, not the umpire's cartoon orange: these are hands up close.
private val Skin = Color(0xFFE8A57C)
private val SkinHi = Color(0xFFF6C4A0)
private val SkinLo = Color(0xFFC27B55)
private val SkinLit = Color(0xFFEDB48F)
private val Crease = Color(0x738C482C)
private val Sleeve = Color(0xFF0F2A5C)
private val SleeveHi = Color(0xFF1E4486)
private val Band = Color(0xFFF4F6FA)
private val Ink = Color(0xFF0F2A5C)

private const val T_IN = 320f     // hands up
private const val T_DROP = 300f   // ball appears at the top
private const val T_HIT = 760f    // ball lands in the palms
private const val T_END = 1700f   // settled; the idle breath takes over

/**
 * A caught wicket in the umpire's slot: two hands come up open in a V cup and wait, the
 * ball drops in out of the sky with its shadow growing on the palms, and the hands close
 * on it, give, and pull it in. Then they just hold it, breathing. Each new ball ([ballKey])
 * plays it again; like the umpire, a fresh wicket waits [holdMs] for the card's flash.
 * Drawn from a canvas prototype frame for frame (E:/haraan-build/catch/catch.js).
 */
@Composable
fun CatchSignal(ballKey: String, modifier: Modifier = Modifier, holdMs: Long = 0L) {
    val t = remember { Animatable(0f) }
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(ballKey) {
        t.snapTo(0f)
        if (opened && holdMs > 0) delay(holdMs)
        opened = true
        t.animateTo(T_END, tween(T_END.toInt(), easing = LinearEasing))
    }
    val idle = rememberInfiniteTransition(label = "catchIdle")
    val breath by idle.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath",
    )
    Canvas(modifier.graphicsLayer { clip = true }) { drawCatch(t.value, breath) }
}

private fun clamp01(x: Float) = x.coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1f - (1f - x).pow(3)
private fun rad(deg: Float) = deg * PI.toFloat() / 180f

private class Finger(val x: Float, val len: Float, val w: Float, val a: Float)
private val Fingers = listOf(
    Finger(-0.33f, 0.86f, 0.235f, -7f),  // index, next to the thumb
    Finger(-0.11f, 0.97f, 0.24f, -2f),
    Finger(0.12f, 0.92f, 0.232f, 4f),
    Finger(0.33f, 0.72f, 0.205f, 11f),   // little finger, splayed out
)
private class Tip(val bx: Float, val by: Float, val tx: Float, val ty: Float, val w: Float)

private fun tips(u: Float, curl: Float, open: Float): List<Tip> = Fingers.map { f ->
    val by = -u + abs(f.x) * 0.10f * u
    val bx = f.x * u
    val a = rad(f.a * (1f + 0.9f * open) * (1f - 0.6f * curl) - 4f * curl)
    // Curling toward us shortens what we can see of each finger.
    val l = f.len * u * (1f - 0.48f * curl)
    Tip(bx, by, bx + sin(a) * l, by - cos(a) * l, f.w * u)
}

private fun DrawScope.capsule(a: Offset, b: Offset, width: Float, color: Color) =
    drawLine(color, a, b, strokeWidth = width, cap = StrokeCap.Round)

/** One hand, the viewer's right: palm to us, fingers up, thumb toward -x. Origin = wrist. */
private fun DrawScope.hand(u: Float, curl: Float, open: Float) {
    val tips = tips(u, curl, open)
    // Its own layer, so palm, fingers and thumb merge into one silhouette and the shading
    // only lands on skin.
    drawContext.canvas.saveLayer(Rect(-2f * u, -3f * u, 2f * u, 1f * u), Paint())
    val palm = Path().apply {
        moveTo(-0.34f * u, 0f)
        quadraticTo(-0.52f * u, -0.50f * u, -0.45f * u, -1.02f * u)
        lineTo(0.45f * u, -1.0f * u)
        quadraticTo(0.52f * u, -0.45f * u, 0.36f * u, 0f)
        close()
    }
    drawPath(palm, Skin)
    for (t in tips) capsule(Offset(t.bx, t.by), Offset(t.tx, t.ty), t.w, Skin)
    // Thumb: the fleshy base, then the digit standing beside the other hand's.
    rotate(degrees = -20f, pivot = Offset(-0.30f * u, -0.36f * u)) {
        drawOval(Skin, Offset(-0.52f * u, -0.69f * u), Size(0.44f * u, 0.66f * u))
    }
    val ta = rad(-14f - 10f * curl - 6f * open)
    val tb = Offset(-0.44f * u, -0.50f * u)
    capsule(tb, tb + Offset(sin(ta) * 0.58f * u, -cos(ta) * 0.58f * u), 0.25f * u, Skin)
    // Lit from the thumb side, shadowed on the outer edge and toward the wrist.
    drawRect(
        Brush.horizontalGradient(
            0f to Color(0x8CFFDCBE), 0.45f to Color(0x00FFDCBE), 1f to Color(0x61965032),
            startX = -0.6f * u, endX = 0.6f * u,
        ),
        topLeft = Offset(-2f * u, -3f * u), size = Size(4f * u, 4f * u), blendMode = BlendMode.SrcAtop,
    )
    drawRect(
        Brush.verticalGradient(0f to Color(0x00965032), 1f to Color(0x40965032), startY = -2f * u, endY = 0f),
        topLeft = Offset(-2f * u, -3f * u), size = Size(4f * u, 4f * u), blendMode = BlendMode.SrcAtop,
    )
    drawContext.canvas.restore()

    // Creases: between the finger roots, across the palm, the life line, the knuckles.
    val crease = Stroke(width = 0.028f * u, cap = StrokeCap.Round)
    for (i in 0 until 3) {
        val a = tips[i]; val b = tips[i + 1]
        val mx = (a.bx + b.bx) / 2; val my = (a.by + b.by) / 2
        drawLine(
            Crease, Offset(mx, my + 0.02f * u),
            Offset((a.tx + b.tx) / 2 * 0.25f + mx * 0.75f, (a.ty + b.ty) / 2 * 0.25f + my * 0.75f),
            strokeWidth = crease.width, cap = StrokeCap.Round,
        )
    }
    drawPath(Path().apply { moveTo(-0.40f * u, -0.78f * u); quadraticTo(0f, -0.70f * u, 0.40f * u, -0.86f * u) }, Crease, style = crease)
    drawPath(Path().apply { moveTo(-0.10f * u, -0.80f * u); quadraticTo(-0.22f * u, -0.35f * u, -0.06f * u, -0.08f * u) }, Crease, style = crease)
    if (curl < 0.6f) for (t in tips) {
        val mx = t.bx + (t.tx - t.bx) * 0.5f; val my = t.by + (t.ty - t.by) * 0.5f
        drawLine(Crease, Offset(mx - t.w * 0.28f, my), Offset(mx + t.w * 0.28f, my), strokeWidth = 0.022f * u, cap = StrokeCap.Round)
    }
}

/** Forearm out of a navy sleeve, a white sweatband at the wrist. Origin = wrist. */
private fun DrawScope.arm(u: Float) {
    drawPath(
        Path().apply { moveTo(-0.32f * u, 0f); lineTo(0.32f * u, 0f); lineTo(0.38f * u, 1.2f * u); lineTo(-0.30f * u, 1.2f * u); close() },
        Brush.horizontalGradient(0f to SkinLit, 0.5f to Skin, 1f to SkinLo, startX = -0.4f * u, endX = 0.4f * u),
    )
    drawRoundRect(Band, Offset(-0.40f * u, 0.10f * u), Size(0.80f * u, 0.26f * u), CornerRadius(0.06f * u))
    drawRect(Ink.copy(alpha = 0.18f), Offset(-0.40f * u, 0.30f * u), Size(0.80f * u, 0.06f * u))
    drawPath(
        Path().apply { moveTo(-0.46f * u, 0.80f * u); lineTo(0.50f * u, 0.80f * u); lineTo(0.62f * u, 2f * u); lineTo(-0.40f * u, 2f * u); close() },
        Sleeve,
    )
    drawRect(SleeveHi, Offset(-0.46f * u, 0.80f * u), Size(0.96f * u, 0.07f * u))
}

/** Lacquered red leather, lit from the top left, a stitched seam. [sq] squashes it on landing. */
private fun DrawScope.leatherBall(c: Offset, r: Float, sq: Float, spinDeg: Float) {
    withTransform({
        translate(c.x, c.y)
        scale(1f + 0.12f * sq, 1f - 0.12f * sq, pivot = Offset.Zero)
    }) {
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFFE5484D), 0.55f to Color(0xFFB91C1C), 1f to Color(0xFF6B0F12),
                center = Offset(-0.35f * r, -0.4f * r), radius = r * 1.3f,
            ),
            radius = r, center = Offset.Zero,
        )
        rotate(spinDeg, pivot = Offset.Zero) {
            val seam = Color(0xFFF3E6CF)
            for (s in listOf(-0.13f, 0.13f)) {
                drawPath(
                    Path().apply { moveTo(s * r, -0.94f * r); quadraticTo(s * r * 1.6f, 0f, s * r, 0.94f * r) },
                    seam, style = Stroke(width = r * 0.07f),
                )
            }
            for (k in -4..4) {
                val yy = k * 0.2f * r
                for (s in listOf(-1f, 1f)) {
                    drawLine(seam, Offset(s * 0.17f * r, yy), Offset(s * 0.34f * r, yy - 0.04f * r), strokeWidth = r * 0.05f)
                }
            }
        }
        rotate(-34f, pivot = Offset(-0.38f * r, -0.42f * r)) {
            drawOval(Color.White.copy(alpha = 0.35f), Offset(-0.62f * r, -0.56f * r), Size(0.48f * r, 0.28f * r))
        }
    }
}

private fun DrawScope.drawCatch(ms: Float, breath: Float) {
    val w = size.width
    val h = size.height
    val floor = h * 0.80f
    val u = w * 0.25f
    val cx = w / 2f

    val rise = 1f - easeOut(clamp01(ms / T_IN))
    val curl = easeOut(clamp01((ms - T_HIT) / 200f)) * 0.62f
    val close = curl / 0.62f
    val give = sin(PI.toFloat() * clamp01((ms - T_HIT) / 300f)) * h * 0.045f
    val pull = easeOut(clamp01((ms - T_HIT - 260f) / 420f)) * h * 0.035f
    val settled = clamp01((ms - 1400f) / 300f)
    // Open and a touch apart while they wait; together the moment it lands.
    val open = 1f - clamp01((ms - T_HIT) / 120f)
    val gap = u * 0.10f * open
    val wristY = floor - h * 0.13f + rise * h * 0.75f + give - pull - settled * breath * h * 0.012f
    val palmCy = wristY - 0.62f * u
    val lean = 14f - 11f * close   // the V cup closes as they take it

    clipRect(bottom = floor) {
        for (side in listOf(-1f, 1f)) {
            withTransform({
                translate(cx + side * (0.56f * u + gap / 2f), wristY)
                rotate(side * lean * 0.4f, pivot = Offset.Zero)
                scale(side, 1f, pivot = Offset.Zero)
            }) { arm(u) }
        }
        for (side in listOf(-1f, 1f)) {
            withTransform({
                translate(cx + side * (0.56f * u + gap / 2f), wristY)
                rotate(side * lean, pivot = Offset.Zero)
                scale(side, 1f, pivot = Offset.Zero)
            }) { hand(u, curl, open) }
        }

        val r = u * 0.40f
        val fall = clamp01((ms - T_DROP) / (T_HIT - T_DROP))
        if (ms >= T_DROP && ms < T_HIT) {
            // Its shadow on the palms: wide and faint up high, tight and dark as it arrives.
            val sw = r * (1.5f - 0.6f * fall); val sh = r * (0.5f - 0.15f * fall)
            drawOval(
                Color(0xFF5A2814).copy(alpha = 0.28f * fall * fall),
                Offset(cx - sw, palmCy + 0.08f * u - sh), Size(sw * 2, sh * 2),
            )
            val y = -r * 1.4f + (palmCy + r * 1.4f) * fall * fall
            val rr = r * (0.78f + 0.22f * fall)
            for (dx in listOf(-0.45f, 0f, 0.45f)) {
                drawLine(
                    Brush.verticalGradient(
                        0f to Ink.copy(alpha = 0f), 1f to Ink.copy(alpha = 0.28f * (1f - abs(dx)) + 0.08f),
                        startY = y - rr * 3.4f, endY = y - rr * 0.6f,
                    ),
                    Offset(cx + dx * rr, y - rr * 3.4f), Offset(cx + dx * rr, y - rr * 0.9f),
                    strokeWidth = rr * 0.14f, cap = StrokeCap.Round,
                )
            }
            leatherBall(Offset(cx, y), rr, 0f, ms * 0.69f)
        } else if (ms >= T_HIT) {
            val sq = (1f - (ms - T_HIT) / 140f).coerceAtLeast(0f)
            drawOval(
                Color(0xFF5A2814).copy(alpha = 0.30f),
                Offset(cx - r * 0.95f, palmCy + r * 0.75f - r * 0.3f), Size(r * 1.9f, r * 0.6f),
            )
            leatherBall(Offset(cx, palmCy), r, sq, T_HIT * 0.69f)
            // The fingertips come over the top of it.
            val k = clamp01((curl - 0.15f) / 0.47f)
            if (k > 0f) for (side in listOf(-1f, 1f)) {
                withTransform({
                    translate(cx + side * (0.56f * u + gap / 2f), wristY)
                    rotate(side * lean, pivot = Offset.Zero)
                    scale(side, 1f, pivot = Offset.Zero)
                }) {
                    tips(u, curl, 0f).take(3).forEachIndexed { i, t ->
                        val ty = t.ty + (0.10f + 0.04f * i) * u * (1f - k)
                        val ry = t.w * 0.42f * k + 0.01f
                        drawOval(
                            Brush.radialGradient(
                                0f to SkinHi, 1f to Skin,
                                center = Offset(t.tx, ty - 0.03f * u), radius = t.w * 0.6f,
                            ),
                            Offset(t.tx - t.w * 0.5f, ty - ry), Size(t.w, ry * 2),
                        )
                    }
                }
            }
            // Impact: three short ticks either side, flying out and gone.
            val imp = clamp01((ms - T_HIT) / 240f)
            if (imp < 1f) for (side in listOf(-1f, 1f)) for (a in listOf(-35f, 0f, 35f)) {
                val ang = rad((if (side > 0) 0f else 180f) + a)
                val r1 = r * (1.25f + 0.5f * imp); val r2 = r1 + u * 0.18f
                val o = Offset(cx, palmCy - r * 0.4f)
                drawLine(
                    Ink.copy(alpha = 0.55f * (1f - imp)),
                    o + Offset(cos(ang) * r1, sin(ang) * r1), o + Offset(cos(ang) * r2, sin(ang) * r2),
                    strokeWidth = u * 0.05f, cap = StrokeCap.Round,
                )
            }
        }
    }
    drawLine(Ink.copy(alpha = 0.14f), Offset(w * 0.08f, floor), Offset(w * 0.92f, floor), strokeWidth = 1f * density)
}
