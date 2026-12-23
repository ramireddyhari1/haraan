package com.haraan.app.ui.matches.tabs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.GroundInsights

// ─────────────────────────────────────────────────────────────────────────────
//  GROUND INSIGHTS
//
//  The ground, seen from the stand, with what is known about it written where a player
//  would look for it: the scores on the scoreboard behind the rope, and how the runs come
//  on the grass. Everything else is a plain list underneath.
//
//  The field is a drawing of a cricket ground, not of this one's shape: nobody has measured
//  that. Under five matches the server sends no averages, and the scoreboard says how far
//  along the ground is instead. No pace/spin split: the ball log has no bowler type to count.
// ─────────────────────────────────────────────────────────────────────────────

private val GroundInk = Color(0xFF0B1B33)
private val GroundNote = Color(0xFF475569)
private val GroundHair = Color(0xFFE8ECF2)
private val BoardFace = Color(0xFF16261D)
private val BoardEdge = Color(0xFF2F4638)
private val BoardLamp = Color(0xFFFFD35C)
private val BoardText = Color(0xFFD5E0D8)

/** Matches a ground needs before the server calls anything there a trend. */
internal const val GROUND_TREND_MATCHES = 5

/** The first innings of the match on screen. [over] is false while it is still being batted. */
internal data class GroundScore(val runs: Int, val over: Boolean)

/** The strongest true thing about this score here, or null when there is nothing fair to say. */
internal fun groundVerdict(runs: Int, over: Boolean, usual: Int, best: Int): String? = when {
    runs <= 0 -> null
    best in 1 until runs -> "$runs is the highest total made here"
    // An innings still going is not "below" anything yet.
    !over -> null
    best > 0 && runs == best -> "$runs is the highest total made here"
    usual <= 0 -> null
    runs > usual -> "$runs was ${runs - usual} more than usual here"
    runs < usual -> "$runs was ${usual - runs} fewer than usual here"
    else -> "$runs is exactly the usual score here"
}

/** What the scoreboard shows, this match first: label to figure. */
internal fun boardFigures(score: GroundScore?, usual: Int, best: Int): List<Pair<String, Int>> = buildList {
    if (score != null && score.runs > 0) add((if (score.over) "1st innings" else "So far") to score.runs)
    if (usual > 0) add("Usual" to usual)
    if (best > 0) add((if ((score?.runs ?: 0) > best) "Old best" else "Highest") to best)
}

@Composable
internal fun GroundInsightsCard(ground: GroundInsights, score: GroundScore? = null) {
    InsightShell {
        SectionHead("Ground insights")
        Text(
            ground.name, color = GroundInk, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        val place = listOfNotNull(ground.locality, ground.district)
            .map { it.trim() }.filter { it.isNotEmpty() && !it.equals(ground.name.trim(), ignoreCase = true) }
            .distinct().joinToString(", ")
        if (place.isNotEmpty()) Text(place, color = GroundNote, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))

        if (!ground.hasTrends) {
            GroundView(split = null) {
                BoardCell("Matches played here", "${ground.matchesPlayed} of $GROUND_TREND_MATCHES", lit = true, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "After $GROUND_TREND_MATCHES matches, the scoreboard shows the usual score and the highest total here.",
                color = GroundNote, fontSize = 13.5.sp, lineHeight = 19.sp,
            )
            return@InsightShell
        }

        val figures = boardFigures(score, ground.firstInningsAvg, ground.highestTotal)
        val ours = score != null && score.runs > 0
        GroundView(ground.split?.let { it.leftPercent to it.rightPercent }) {
            if (figures.isEmpty()) BoardCell("Matches played here", "${ground.matchesPlayed}", lit = false, Modifier.weight(1f))
            figures.forEachIndexed { i, (label, runs) -> BoardCell(label, "$runs", lit = ours && i == 0, Modifier.weight(1f)) }
        }
        score?.let { groundVerdict(it.runs, it.over, ground.firstInningsAvg, ground.highestTotal) }?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = GroundInk, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(10.dp))
        fun stat(label: String) = ground.stats.firstOrNull { it.label.equals(label, ignoreCase = true) }
        Fact("Matches played", "${ground.matchesPlayed}")
        stat("Batting first won")?.let { Fact("Batting first won", it.value) }
        stat("Run rate")?.let { Fact("Runs per over", it.value) }
        stat("Best innings")?.let { Fact("Best score by a player", it.value, who = it.note) }
    }
}

/** One line of the list: what it is, and the figure. */
@Composable
private fun Fact(label: String, value: String, who: String? = null) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(GroundHair))
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.heightIn(min = 44.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = GroundInk, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!who.isNullOrBlank()) {
                Text(who, color = GroundNote, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            value, color = GroundInk, fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

private val BoardHeight = 62.dp
private val BoardLegs = 16.dp

/** The field with its scoreboard standing behind the far rope. [split] is boundary % to running %. */
@Composable
private fun GroundView(split: Pair<Int, Int>?, board: @Composable RowScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val full = maxWidth
        val fieldHeight = full * 0.54f
        val fieldTop = BoardHeight + BoardLegs - 8.dp
        Canvas(Modifier.fillMaxWidth().height(fieldTop + fieldHeight)) { drawField(fieldTop) }
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.82f)
                .height(BoardHeight)
                .clip(RoundedCornerShape(5.dp))
                .background(BoardFace)
                .border(2.dp, BoardEdge, RoundedCornerShape(5.dp))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = board,
        )
        if (split != null) {
            Row(
                Modifier.padding(top = fieldTop).fillMaxWidth().height(fieldHeight).padding(horizontal = full * 0.07f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GrassFigure("${split.first}%", "of runs in", "4s and 6s", Modifier.weight(1f))
                Spacer(Modifier.width(full * 0.12f)) // the pitch
                GrassFigure("${split.second}%", "of runs by", "running", Modifier.weight(1f))
            }
        }
    }
}

/** Painted on the field, so sized in dp: it must fit between the pitch and the rope at any font size. */
@Composable
private fun GrassFigure(figure: String, line1: String, line2: String, modifier: Modifier) {
    val density = LocalDensity.current
    @Composable
    fun line(text: String, size: Dp, weight: FontWeight) = Text(
        text, color = GroundInk, fontSize = with(density) { size.toSp() }, lineHeight = with(density) { (size * 1.2f).toSp() },
        fontWeight = weight, maxLines = 1, softWrap = false,
    )
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        line(figure, 26.dp, FontWeight.Black)
        line(line1, 12.5.dp, FontWeight.SemiBold)
        line(line2, 12.5.dp, FontWeight.SemiBold)
    }
}

@Composable
private fun BoardCell(label: String, figure: String, lit: Boolean, modifier: Modifier) {
    val density = LocalDensity.current
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label, color = BoardText, fontSize = with(density) { 12.dp.toSp() }, lineHeight = with(density) { 15.dp.toSp() },
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
        )
        Text(
            figure, color = if (lit) BoardLamp else Color.White, fontSize = with(density) { 24.dp.toSp() },
            lineHeight = with(density) { 28.dp.toSp() }, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

/** The wagon wheel's ground, tilted: same mown rings, rope and clay, seen from a seat instead of from above. */
private fun DrawScope.drawField(top: Dp) {
    val t = top.toPx()
    val lip = 6.dp.toPx()
    val rx = size.width / 2f - 2.dp.toPx()
    val ry = (size.height - t - lip) / 2f - 1.dp.toPx()
    val c = Offset(size.width / 2f, t + ry + 1.dp.toPx())
    fun oval(k: Float) = Offset(c.x - rx * k, c.y - ry * k) to Size(rx * 2 * k, ry * 2 * k)

    // The board's legs, planted just beyond the rope.
    for (side in intArrayOf(-1, 1)) {
        val x = c.x + side * size.width * 0.27f
        drawLine(BoardEdge, Offset(x, 0f), Offset(x, t + ry * 0.2f), 5.dp.toPx())
    }

    // The near edge of the turf, so the field has a thickness and sits on the card.
    oval(1f).let { (o, s) -> drawOval(Color(0xFF86AE7C), o + Offset(0f, lip), s) }
    for (k in 8 downTo 1) {
        oval(k / 8f).let { (o, s) -> drawOval(if (k % 2 == 0) GrassLight else GrassDark, o, s) }
    }
    oval(1f).let { (o, s) ->
        drawOval(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.07f), Color.Transparent, Color.White.copy(alpha = 0.16f)), o.y, o.y + s.height), o, s)
    }
    oval(0.985f).let { (o, s) ->
        drawOval(Color.Black.copy(alpha = 0.12f), o + Offset(0f, 1.6.dp.toPx()), s, style = Stroke(3.4.dp.toPx()))
        drawOval(Color.White, o, s, style = Stroke(2.6.dp.toPx()))
    }

    // The pitch narrows as it runs away, and the stumps stand up out of it.
    val far = c.y - ry * 0.5f
    val near = c.y + ry * 0.5f
    val wf = rx * 0.045f
    val wn = rx * 0.075f
    drawPath(
        Path().apply { moveTo(c.x - wf, far); lineTo(c.x + wf, far); lineTo(c.x + wn, near); lineTo(c.x - wn, near); close() },
        Brush.verticalGradient(listOf(ClayWorn, ClayStrip), far, near),
    )
    for (end in floatArrayOf(0.1f, 0.88f)) {
        val y = far + (near - far) * end
        val w = wf + (wn - wf) * end
        val h = (10 + 6 * end).dp.toPx()
        drawLine(Color.White, Offset(c.x - w * 1.35f, y), Offset(c.x + w * 1.35f, y), 1.6.dp.toPx())
        for (s in -1..1) {
            val x = c.x + s * w * 0.32f
            drawLine(Color(0xFF7A5524), Offset(x, y), Offset(x, y - h), (1.5f + end * 0.7f).dp.toPx(), StrokeCap.Round)
        }
    }
}
