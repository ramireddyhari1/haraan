package com.haraan.app.ui.matches.tabs

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.InningsInsight
import com.haraan.app.ui.matches.Thud
import com.haraan.app.ui.matches.cricketThud
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────────────────────
//  THE WORM
//
//  Drawn ball by ball, not over by over: every run is a small step, so the line has
//  the texture of the innings rather than a ruler's straight segments. Both sides on
//  one set of axes from 0, wickets as solid dots on their own line, and a thumb-driven
//  marker that reads both scores at the same point of the chase, the way a viewer
//  actually compares two innings ("where were they at 4 overs?").
// ─────────────────────────────────────────────────────────────────────────────

private val WInk = Color(0xFF0B1B33)
private val WMuted = Color(0xFF8A94A6)
private val WGrid = Color(0xFFEDF0F4)
private val Marker = Color(0xFFF59E0B)

/** One point on the worm: overs as a decimal of balls (1.4 = 1 over 4 balls), total, wickets so far. */
private class WormPoint(val ball: Int, val runs: Int, val wickets: Int, val wicketHere: Boolean)

/** The runs a scorer's token carries, and whether it counts as a ball and a wicket. */
private fun readToken(raw: String): Triple<Int, Boolean, Boolean> {
    val t = raw.trim().lowercase()
    val digits = Regex("\\d+").find(t)?.value?.toIntOrNull() ?: 0
    val extraBall = t.startsWith("wd") || t.startsWith("nb")
    val wicket = t.startsWith("w") && !t.startsWith("wd")
    val runs = if (extraBall) 1 + digits else digits
    return Triple(runs, !extraBall, wicket)
}

/** The innings ball by ball. Each over is squared with its recorded total, so the line never drifts. */
private fun wormOf(inn: InningsInsight): List<WormPoint> {
    val out = mutableListOf(WormPoint(0, 0, 0, false))
    var total = 0
    var wkts = 0
    inn.progress.sortedBy { it.over }.forEach { o ->
        val startBall = (o.over - 1) * 6
        val read = o.balls.map(::readToken)
        val written = read.sumOf { it.first }
        val drift = o.runs - written
        var legal = 0
        var wicketsSeen = 0
        read.forEachIndexed { i, (r, isLegal, w) ->
            total += r + if (i == read.lastIndex) drift else 0
            if (isLegal) legal++
            if (w) { wkts++; wicketsSeen++ }
            out += WormPoint(startBall + legal.coerceAtMost(6), total, wkts, w)
        }
        if (read.isEmpty()) {
            total += o.runs
            out += WormPoint(startBall + 6, total, wkts, false)
        }
        // A wicket the shorthand didn't mark still lands, at the over's last ball.
        repeat((o.wickets - wicketsSeen).coerceAtLeast(0)) {
            wkts++
            out += WormPoint(startBall + legal.coerceIn(1, 6), total, wkts, true)
        }
    }
    return out
}

private fun oversLabel(ball: Int) = "${ball / 6}.${ball % 6}"

/** The score standing at [ball]: the last point at or before it. */
private fun scoreAt(points: List<WormPoint>, ball: Int): WormPoint? =
    if (points.size < 2 || ball > points.last().ball) null else points.lastOrNull { it.ball <= ball }

private fun niceTop(v: Int): Int {
    if (v <= 8) return 8
    val step = when {
        v <= 40 -> 10
        v <= 100 -> 20
        v <= 200 -> 40
        else -> 50
    }
    return ((v / step) + 1) * step
}

@Composable
internal fun WormChart(
    innings: List<InningsInsight>,
    colours: List<Color>,
    names: List<String>,
    maxOvers: Int,
) {
    val worms = remember(innings) { innings.map(::wormOf) }
    val lastBall = worms.maxOfOrNull { it.last().ball } ?: 0
    if (lastBall == 0) {
        Text("No overs bowled yet", color = WMuted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp))
        return
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val draw = remember(lastBall) { Animatable(0f) }
    LaunchedEffect(lastBall) { draw.animateTo(1f, tween(900)) }

    val xBalls = (maxOf(maxOvers, (lastBall + 5) / 6) * 6).coerceAtLeast(6)
    val top = niceTop(worms.maxOf { w -> w.maxOf { it.runs } })
    // The marker opens at the furthest point the chasing side reached, so the two
    // scores side by side are the honest comparison.
    var at by remember(lastBall) { mutableIntStateOf(worms.minOf { it.last().ball }.coerceAtLeast(1)) }

    // ── Reading: "At 4.2 Ov │ SEE 38-1 • VON 31-2" ────────────────────────────────
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("At ${oversLabel(at)} Ov", color = WInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(1.dp).height(14.dp).background(WGrid))
        Spacer(Modifier.width(10.dp))
        worms.forEachIndexed { i, w ->
            if (i > 0) Text("  •  ", color = WMuted, fontSize = 12.sp)
            val s = scoreAt(w, at)
            Text(
                "${names.getOrElse(i) { "" }} " + (s?.let { "${it.runs}-${it.wickets}" } ?: "–"),
                color = if (s == null) WMuted else colours.getOrElse(i) { WInk },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
    Spacer(Modifier.height(10.dp))

    val axisW = with(androidx.compose.ui.platform.LocalDensity.current) { 30.dp.toPx() }
    val rightPad = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
    fun pick(x: Float, w: Float) {
        val b = (((x - axisW) / (w - axisW - rightPad)) * xBalls).toInt().coerceIn(1, lastBall)
        if (b != at) {
            if (b / 6 != at / 6) scope.launch { cricketThud(ctx, Thud.TICK) }
            at = b
        }
    }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .pointerInput(lastBall) { detectTapGestures { pick(it.x, size.width.toFloat()) } }
            .pointerInput(lastBall) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    pick(change.position.x, size.width.toFloat())
                }
            },
    ) {
        val chartTop = 18.dp.toPx()
        val bottom = size.height - 24.dp.toPx()
        val right = size.width - rightPad
        val plotW = right - axisW
        val label = TextStyle(color = WMuted, fontSize = 10.sp)
        fun x(ball: Int) = axisW + plotW * (ball.toFloat() / xBalls)
        fun y(runs: Int) = bottom - (bottom - chartTop) * (runs.toFloat() / top)

        // "Runs" over the axis, light solid grid lines like a printed chart.
        val runsT = measurer.measure("Runs", label)
        drawText(runsT, topLeft = Offset(0f, 0f))
        for (k in 0..4) {
            val v = top * k / 4
            val yy = y(v)
            drawLine(if (k == 0) Color(0xFFD5DBE3) else WGrid, Offset(axisW, yy), Offset(right, yy), 1.dp.toPx())
            val t = measurer.measure("$v", label)
            drawText(t, topLeft = Offset(axisW - t.size.width - 6.dp.toPx(), yy - t.size.height / 2f))
        }
        // Overs along the bottom, about five ticks whatever the length.
        val overs = xBalls / 6
        val every = when {
            overs <= 6 -> 1
            overs <= 12 -> 2
            overs <= 25 -> 5
            else -> 10
        }
        for (o in 0..overs step every) {
            val t = measurer.measure("$o", label)
            drawText(t, topLeft = Offset(x(o * 6) - t.size.width / 2f, bottom + 6.dp.toPx()))
        }
        val ovT = measurer.measure("Ov", label)
        drawText(ovT, topLeft = Offset(right - ovT.size.width, bottom + 6.dp.toPx() + ovT.size.height))

        // The lines, drawn in from the left once.
        val reach = (lastBall * draw.value).toInt()
        worms.forEachIndexed { s, pts ->
            val colour = colours.getOrElse(s) { WInk }
            val path = Path()
            var started = false
            pts.forEach { p ->
                if (p.ball > reach) return@forEach
                if (!started) { path.moveTo(x(p.ball), y(p.runs)); started = true }
                else path.lineTo(x(p.ball), y(p.runs))
            }
            drawPath(path, colour, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // Wickets: solid dots on their own line, ringed white so a cluster stays readable.
        worms.forEachIndexed { s, pts ->
            val colour = colours.getOrElse(s) { WInk }
            pts.forEach { p ->
                if (!p.wicketHere || p.ball > reach) return@forEach
                val c = Offset(x(p.ball), y(p.runs))
                drawCircle(Color.White, 6.dp.toPx(), c)
                drawCircle(colour, 4.6.dp.toPx(), c)
            }
        }
        // The marker and where each line crosses it.
        if (draw.value >= 1f) {
            val mx = x(at)
            drawLine(Marker, Offset(mx, chartTop - 6.dp.toPx()), Offset(mx, bottom), 1.5.dp.toPx())
            worms.forEachIndexed { s, pts ->
                val p = scoreAt(pts, at) ?: return@forEachIndexed
                val c = Offset(mx, y(p.runs))
                drawCircle(Color.White, 5.dp.toPx(), c)
                drawCircle(colours.getOrElse(s) { WInk }, 5.dp.toPx(), c, style = Stroke(2.dp.toPx()))
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        names.forEachIndexed { i, n ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(11.dp).background(colours.getOrElse(i) { WInk }, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(6.dp))
                Text(n, color = WInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.weight(1f))
        Text("Drag to compare", color = WMuted, fontSize = 11.5.sp)
    }
}
