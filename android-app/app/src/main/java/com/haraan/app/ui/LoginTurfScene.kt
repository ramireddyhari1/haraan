package com.haraan.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.max
import kotlin.math.min

/*
 * The picture on the open login sheet: a floodlit box-cricket turf, built like a small
 * diorama (a raised slab of turf with its edge showing), seen from behind the bowler. It is
 * the place the account is for — a court you book, a match on it, a delivery the app tracks.
 *
 * What keeps it from reading as clip-art is detail that is TRUE of a real turf, not ornament:
 * two-tone mowing stripes, scuffed footmarks at the crease, the cage net, floodlights pooling
 * on the grass, a seamed ball with its shadow on the ground, and the bails coming off when it
 * hits. No text and no numbers: an illustration that prints figures is inventing them.
 */

private val StripeA = Color(0xFF8CCB9E)
private val StripeB = Color(0xFF9FD5AE)
private val SlabEdge = Color(0xFF5F9A72)
private val SlabEdgeDark = Color(0xFF4E8460)
private val Pitch = Color(0xFFE6D3AA)
private val PitchFar = Color(0xFFD8C293)
private val Scuff = Color(0xFFC9AE7C)
private val Chalk = Color.White
private val Steel = Color(0xFF3B4656)
private val NetMesh = Color(0xFF3B4656)
private val Lamp = Color(0xFFFFF6D8)
private val Wood = Color(0xFFF1E3C2)
private val WoodEdge = Color(0xFF9C7B47)
private val Ball = Color(0xFFC8102E)
private val BallDark = Color(0xFF8E0B20)
private val Trail = Color(0xFF2563EB)

/**
 * [progress] 0..1 bowls the delivery (it pitches at about 60% of the way); [lit] 0..1 knocks
 * the bails off once it has arrived.
 */
@Composable
internal fun LoginTurfScene(progress: Float, lit: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawTurf(progress.coerceIn(0f, 1f), lit.coerceIn(0f, 1f)) }
}

private val SkyTop = Color(0xFFD6E6FF)
private val SkyLow = Color(0xFFEFF5FF)
private val Haze = Color(0xFFF8FBFF)

/**
 * The turf on its own patch of evening sky: a rounded panel that fills whatever room it is
 * given, so the picture reads as a framed scene rather than a drawing floating on white.
 * The sky deepens toward the top and hazes toward the horizon where the turf sits.
 */
@Composable
internal fun LoginTurfPanel(progress: Float, lit: Float, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(SkyTop, SkyLow, Haze), startY = 0f, endY = size.height))
                // Floodlight wash at the horizon, so the lights in the scene have a source.
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.75f), Color.Transparent),
                        center = Offset(size.width / 2f, size.height * 0.62f),
                        radius = size.width * 0.75f
                    ),
                    radius = size.width * 0.75f,
                    center = Offset(size.width / 2f, size.height * 0.62f)
                )
            }
    ) {
        LoginTurfScene(
            progress = progress,
            lit = lit,
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 16.dp)
        )
    }
}

private fun lerp(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

private fun DrawScope.drawTurf(progress: Float, lit: Float) {
    // The largest 4:3 box that fits, centred, so proportions hold on every phone.
    val w = min(size.width, size.height * 1.33f)
    val h = w / 1.33f
    val ox = (size.width - w) / 2f
    val oy = (size.height - h) / 2f
    fun p(x: Float, y: Float) = Offset(ox + x * w, oy + y * h)

    val farY = 0.34f
    val nearY = 0.90f
    val farHalf = 0.29f
    val nearHalf = 0.47f
    // Perspective depth: rows bunch up toward the far end.
    fun depth(t: Float) = t * t * 0.45f + t * 0.55f
    fun ground(t: Float, side: Float): Offset {
        val d = depth(t)
        val y = farY + (nearY - farY) * d
        val half = farHalf + (nearHalf - farHalf) * d
        return p(0.5f + side * half, y)
    }
    fun quad(t0: Float, t1: Float, s0: Float, s1: Float) = Path().apply {
        moveTo(ground(t0, s0).x, ground(t0, s0).y); lineTo(ground(t0, s1).x, ground(t0, s1).y)
        lineTo(ground(t1, s1).x, ground(t1, s1).y); lineTo(ground(t1, s0).x, ground(t1, s0).y); close()
    }

    val fl = ground(0f, -1f); val fr = ground(0f, 1f)
    val nl = ground(1f, -1f); val nr = ground(1f, 1f)
    val slab = h * 0.045f

    // Contact shadow under the slab.
    scale(1f, 0.12f, pivot = p(0.5f, nearY + 0.06f)) {
        drawCircle(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent), p(0.5f, nearY + 0.06f), w * 0.52f),
            w * 0.52f, p(0.5f, nearY + 0.06f)
        )
    }

    // Floodlight poles stand behind the back corners, drawn first so the net sits in front.
    val poleTop = h * 0.30f
    for (base in listOf(fl, fr)) {
        val dir = if (base.x < ox + w / 2) -1f else 1f
        val foot = base.copy(x = base.x + dir * w * 0.03f)
        val top = foot.copy(y = foot.y - poleTop)
        drawLine(Steel.copy(alpha = 0.75f), foot, top, max(2f, w * 0.008f), StrokeCap.Round)
        // Lamp head: a bank of four lamps, angled in toward the turf.
        val headW = w * 0.075f; val headH = h * 0.034f
        rotate(degrees = -dir * 8f, pivot = top) {
            drawRoundRect(Steel, Offset(top.x - headW / 2, top.y - headH), Size(headW, headH), CornerRadius(headH * 0.25f))
            for (k in 0 until 4) {
                val cx = top.x - headW / 2 + headW * (0.15f + k * 0.233f)
                drawCircle(Lamp, headH * 0.26f, Offset(cx, top.y - headH / 2))
            }
        }
    }

    // The slab's front face, so the turf reads as a solid piece of ground.
    val face = Path().apply {
        moveTo(nl.x, nl.y); lineTo(nr.x, nr.y)
        lineTo(nr.x, nr.y + slab); lineTo(nl.x, nl.y + slab); close()
    }
    drawPath(face, Brush.verticalGradient(listOf(SlabEdge, SlabEdgeDark), startY = nl.y, endY = nl.y + slab))

    // Turf with two-tone mowing stripes running across.
    val turf = quad(0f, 1f, -1f, 1f)
    val stripes = 9
    for (i in 0 until stripes) {
        drawPath(quad(i / stripes.toFloat(), (i + 1) / stripes.toFloat(), -1f, 1f), if (i % 2 == 0) StripeA else StripeB)
    }
    // Floodlight pools on the grass, clipped to the turf.
    clipPath(turf) {
        for (c in listOf(ground(0.30f, -0.55f), ground(0.30f, 0.55f))) {
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.30f), Color.Transparent), c, w * 0.30f), w * 0.30f, c)
        }
        // A touch of falloff toward the front edge.
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.06f)), startY = p(0f, 0.7f).y, endY = nl.y)
        )
    }

    // Chalk boundary, inset from the net.
    val boundary = quad(0.03f, 0.97f, -0.91f, 0.91f)
    val chalkW = max(1.5f, w * 0.0045f)
    drawPath(boundary, Chalk.copy(alpha = 0.85f), style = Stroke(chalkW))

    // The pitch, with scuffed footmarks at both creases.
    val sFar = 0.12f; val sNear = 0.88f
    fun pitch(t: Float, side: Float): Offset {
        val d = depth(t)
        val y = farY + (nearY - farY) * d
        val half = (farHalf + (nearHalf - farHalf) * d) * 0.17f
        return p(0.5f + side * half, y)
    }
    val pitchPath = Path().apply {
        moveTo(pitch(sFar, -1f).x, pitch(sFar, -1f).y); lineTo(pitch(sFar, 1f).x, pitch(sFar, 1f).y)
        lineTo(pitch(sNear, 1f).x, pitch(sNear, 1f).y); lineTo(pitch(sNear, -1f).x, pitch(sNear, -1f).y); close()
    }
    drawPath(pitchPath, Brush.verticalGradient(listOf(PitchFar, Pitch), startY = pitch(sFar, 0f).y, endY = pitch(sNear, 0f).y))
    val farCrease = sFar + 0.07f
    val nearCrease = sNear - 0.08f
    for ((t, spread) in listOf(farCrease to 0.6f, nearCrease to 1f)) {
        val c = pitch(t + 0.03f, 0f)
        val rx = (pitch(t, 1f).x - pitch(t, 0f).x) * 0.9f
        scale(1f, 0.35f, pivot = c) {
            drawCircle(Brush.radialGradient(listOf(Scuff.copy(alpha = 0.65f), Color.Transparent), c, rx * spread * 1.4f), rx * spread * 1.4f, c)
        }
    }
    for (t in listOf(farCrease, nearCrease)) {
        drawLine(Chalk, pitch(t, -1.3f), pitch(t, 1.3f), chalkW)
        // Return creases.
        drawLine(Chalk, pitch(t - 0.025f, -0.75f), pitch(t + 0.025f, -0.75f), chalkW * 0.8f)
        drawLine(Chalk, pitch(t - 0.025f, 0.75f), pitch(t + 0.025f, 0.75f), chalkW * 0.8f)
    }

    // Net: back and sides, as a fine mesh with steel posts and a top rail.
    val farPost = h * 0.19f
    val nearPost = h * 0.36f
    val flTop = fl.copy(y = fl.y - farPost); val frTop = fr.copy(y = fr.y - farPost)
    val nlTop = nl.copy(y = nl.y - nearPost); val nrTop = nr.copy(y = nr.y - nearPost)
    val meshW = max(0.8f, w * 0.0018f)
    val mesh = NetMesh.copy(alpha = 0.13f)
    for (i in 1 until 22) {
        val t = i / 22f
        drawLine(mesh, Offset(fl.x + (fr.x - fl.x) * t, fl.y), Offset(flTop.x + (frTop.x - flTop.x) * t, flTop.y), meshW)
    }
    for (i in 1 until 8) {
        val t = i / 8f
        drawLine(mesh, Offset(fl.x, fl.y - farPost * t), Offset(fr.x, fr.y - farPost * t), meshW)
    }
    for ((f, n) in listOf(fl to nl, fr to nr)) {
        val fTop = f.copy(y = f.y - farPost); val nTop = n.copy(y = n.y - nearPost)
        for (i in 1 until 9) {
            val t = i / 9f
            drawLine(mesh, Offset(f.x, f.y - farPost * t), Offset(n.x, n.y - nearPost * t), meshW)
        }
        for (i in 1 until 10) {
            val t = i / 10f
            drawLine(mesh, lerp(f, n, t), lerp(fTop, nTop, t), meshW)
        }
    }
    val postW = max(2f, w * 0.0075f)
    for ((g, top) in listOf(fl to flTop, fr to frTop, nl to nlTop, nr to nrTop)) {
        drawLine(Steel.copy(alpha = 0.8f), g, top, postW, StrokeCap.Round)
    }
    val rail = Steel.copy(alpha = 0.55f)
    drawLine(rail, flTop, frTop, postW * 0.6f, StrokeCap.Round)
    drawLine(rail, flTop, nlTop, postW * 0.6f, StrokeCap.Round)
    drawLine(rail, frTop, nrTop, postW * 0.6f, StrokeCap.Round)

    // Stumps. The far set loses its bails when the ball arrives.
    val farBase = pitch(farCrease, 0f)
    val nearBase = pitch(nearCrease, 0f)
    val farH = h * 0.07f
    val nearH = h * 0.13f
    fun stumps(base: Offset, height: Float, bails: Boolean) {
        val sw = max(1.6f, height * 0.075f)
        for (k in -1..1) {
            val x = base.x + k * sw * 2.2f
            drawLine(WoodEdge, Offset(x + sw * 0.25f, base.y), Offset(x + sw * 0.25f, base.y - height), sw, StrokeCap.Round)
            drawLine(Wood, Offset(x, base.y), Offset(x, base.y - height), sw * 0.75f, StrokeCap.Round)
        }
        if (bails) {
            drawLine(WoodEdge, Offset(base.x - sw * 2.4f, base.y - height - sw * 0.6f), Offset(base.x + sw * 2.4f, base.y - height - sw * 0.6f), sw * 0.7f, StrokeCap.Round)
        }
    }
    stumps(farBase, farH, bails = lit == 0f)
    stumps(nearBase, nearH, bails = true)
    if (lit > 0f) {
        // Two bails thrown up and apart, turning as they go.
        val sw = max(1.6f, farH * 0.075f)
        val top = farBase.copy(y = farBase.y - farH - sw * 0.6f)
        for (dir in listOf(-1f, 1f)) {
            val c = Offset(top.x + dir * (sw * 1.2f + lit * w * 0.03f), top.y - lit * h * 0.07f + lit * lit * h * 0.03f)
            rotate(degrees = dir * lit * 110f, pivot = c) {
                drawLine(WoodEdge, Offset(c.x - sw * 1.2f, c.y), Offset(c.x + sw * 1.2f, c.y), sw * 0.7f, StrokeCap.Round)
            }
        }
    }

    // The delivery. From behind the bowler a ball moving away climbs the screen the whole
    // way: it eases up to where it pitches, kinks at the bounce, and carries into the stumps.
    val release = Offset(nearBase.x - w * 0.03f, nearBase.y - nearH * 1.45f)
    val releaseGround = Offset(release.x, nearBase.y)
    val bounce = pitch(0.40f, -0.05f)
    val arrive = farBase.copy(y = farBase.y - farH * 0.45f)
    val leg1 = Path().apply {
        moveTo(release.x, release.y)
        quadraticTo((release.x + bounce.x) / 2f - w * 0.01f, (release.y + bounce.y) / 2f - h * 0.03f, bounce.x, bounce.y)
    }
    val leg2 = Path().apply {
        moveTo(bounce.x, bounce.y)
        quadraticTo(bounce.x + w * 0.003f, bounce.y - h * 0.05f, arrive.x, arrive.y)
    }
    val m1 = PathMeasure().apply { setPath(leg1, false) }
    val m2 = PathMeasure().apply { setPath(leg2, false) }
    val l1 = m1.length; val l2 = m2.length
    if (progress > 0f && l1 + l2 > 0f) {
        val d = (l1 + l2) * progress
        val shown = Path()
        m1.getSegment(0f, min(d, l1), shown, true)
        if (d > l1) m2.getSegment(0f, d - l1, shown, true)
        val head = if (d <= l1) m1.getPosition(d) else m2.getPosition(d - l1)
        val shadowAt = if (d <= l1) lerp(releaseGround, bounce, d / l1) else lerp(bounce, farBase, (d - l1) / l2)

        // Tracking trail: thin, fading in from the hand, the app's blue.
        val trailW = max(1.5f, w * 0.0055f)
        drawPath(
            shown,
            Brush.linearGradient(listOf(Trail.copy(alpha = 0f), Trail.copy(alpha = 0.85f)), release, head),
            style = Stroke(trailW, cap = StrokeCap.Round)
        )
        // Where it pitched: a flat ring on the pitch.
        if (d >= l1) {
            scale(1f, 0.38f, pivot = bounce) {
                drawCircle(Trail.copy(alpha = 0.9f), w * 0.018f, bounce, style = Stroke(max(1.2f, w * 0.0045f)))
            }
        }
        // Ball shadow on the ground, then the ball with its seam. Smaller as it goes away.
        val r = w * (0.016f - 0.007f * progress)
        scale(1f, 0.35f, pivot = shadowAt) {
            drawCircle(Color.Black.copy(alpha = 0.18f), r * 1.1f, shadowAt)
        }
        drawCircle(Brush.radialGradient(listOf(Ball, BallDark), head.copy(x = head.x - r * 0.3f, y = head.y - r * 0.3f), r * 1.4f), r, head)
        rotate(degrees = -35f + progress * 260f, pivot = head) {
            drawLine(Color.White.copy(alpha = 0.85f), Offset(head.x - r * 0.75f, head.y), Offset(head.x + r * 0.75f, head.y), max(0.8f, r * 0.16f))
        }
    }
}
