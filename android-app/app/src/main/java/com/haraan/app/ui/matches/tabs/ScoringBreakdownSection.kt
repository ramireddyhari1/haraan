package com.haraan.app.ui.matches.tabs

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.InningsInsight
import com.haraan.app.ui.matches.InningsCard
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.matches.Thud
import com.haraan.app.ui.matches.cricketThud
import kotlinx.coroutines.launch

private val RowInk = Color(0xFF0B1B33)
private val RowNote = Color(0xFF475569)
private val RowHair = Color(0xFFE8ECF2)
private val RowTrack = Color(0xFFF1F4F8)

/** One side's figure on a row: how many, and what that was worth. */
internal data class SplitFigure(val count: Int, val note: String)

/** One row, team 1 on the left and team 2 on the right. A side is null when it has nothing to report yet. */
internal data class SplitRow(val label: String, val left: SplitFigure?, val right: SplitFigure?, val thud: Thud = Thud.RUN)

private fun runsNote(runs: Int) = if (runs == 1) "1 run" else "$runs runs"

/**
 * What each side's runs were made of. A side that batted twice is added up.
 *
 * "Other" is what the counted balls do not explain (runs hit off a no-ball, a five, runs
 * completed before a run-out), so a side's rows always add up to its [battingTotal].
 */
internal fun battingRows(innings: List<InningsInsight>): List<SplitRow> {
    val sides = listOf(1, 2).map { t -> innings.filter { it.battingTeam == t && (it.runs > 0 || it.overs != "0.0") } }
    fun row(label: String, thud: Thud, figure: (List<InningsInsight>) -> SplitFigure) =
        SplitRow(label, sides[0].takeIf { it.isNotEmpty() }?.let(figure), sides[1].takeIf { it.isNotEmpty() }?.let(figure), thud)
    fun hits(label: String, each: Int, thud: Thud, count: (InningsInsight) -> Int) =
        row(label, thud) { s -> s.sumOf(count).let { SplitFigure(it, runsNote(it * each)) } }

    fun other(s: List<InningsInsight>) = s.sumOf { i ->
        val b = i.breakdown
        i.runs - (b.ones + 2 * b.twos + 3 * b.threes + 4 * b.fours + 6 * b.sixes + b.extras)
    }.coerceAtLeast(0)

    return buildList {
        add(row("Dots", Thud.TICK) { s ->
            // The server's share is per innings, so it only stands for a side that batted once.
            SplitFigure(s.sumOf { it.breakdown.dots }, s.singleOrNull()?.let { "${it.dotPercent}%" } ?: "balls")
        })
        add(hits("1s", 1, Thud.RUN) { it.breakdown.ones })
        add(hits("2s", 2, Thud.RUN) { it.breakdown.twos })
        add(hits("3s", 3, Thud.RUN) { it.breakdown.threes })
        add(hits("4s", 4, Thud.FOUR) { it.breakdown.fours })
        add(hits("6s", 6, Thud.SIX) { it.breakdown.sixes })
        if (sides.any { other(it) > 0 }) add(row("Other", Thud.RUN) { s -> SplitFigure(other(s), "runs") })
    }
}

/** A side's runs off the bat: its total without the extras, which the other view counts. */
internal fun battingTotal(innings: List<InningsInsight>, team: Int): Int =
    innings.filter { it.battingTeam == team }.sumOf { it.runs - it.breakdown.extras }

/** The runs each side gave away while bowling: the extras in the OTHER side's innings. */
internal fun extrasRows(cards: List<InningsCard>): List<SplitRow> {
    val gave = listOf(1, 2).map { t -> cards.filter { it.battingTeam != t }.map { it.extras } }
    fun row(label: String, of: (com.haraan.app.ui.matches.InningsExtras) -> Int) = SplitRow(
        label,
        gave[0].takeIf { it.isNotEmpty() }?.sumOf(of)?.let { SplitFigure(it, "") },
        gave[1].takeIf { it.isNotEmpty() }?.sumOf(of)?.let { SplitFigure(it, "") },
        Thud.EXTRA,
    )
    return listOf(
        row("Wides") { it.wides }, row("No-balls") { it.noBalls },
        row("Byes") { it.byes }, row("Leg-byes") { it.legByes },
    )
}

/**
 * Scoring breakdown: the two sides face to face, every row growing out from its own label, so
 * who hit more fours is read in one glance. Before the second side bats there is nobody to
 * face, and the rows run full width for the side that has.
 */
@Composable
internal fun ScoringSection(matchId: String, innings: List<InningsInsight>, state: MatchUiState) {
    var view by rememberSaveable("scoring-view-$matchId") { mutableIntStateOf(0) }
    val batting = remember(innings) { battingRows(innings) }
    val extras = remember(state.inningsCards) { extrasRows(state.inningsCards) }

    SectionHead("Scoring breakdown")
    if (state.inningsCards.isNotEmpty()) {
        PillToggle(listOf("Batting runs", "Extras conceded"), view) { view = it }
        Spacer(Modifier.height(16.dp))
    }
    BoardCard {
        val onExtras = view == 1 && state.inningsCards.isNotEmpty()
        val rows = if (onExtras) extras else batting
        fun total(team: Int): Int = if (onExtras) {
            rows.sumOf { (if (team == 1) it.left else it.right)?.count ?: 0 }
        } else battingTotal(innings, team)

        val left = rows.any { it.left != null }
        val right = rows.any { it.right != null }
        val unit = if (onExtras) "extras" else "off the bat"
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            if (left) SideTotal(sideName(1, state), total(1), unit, sideColour(1, state), end = false, Modifier.weight(1f))
            if (left && right) Spacer(Modifier.width(16.dp))
            if (right) SideTotal(sideName(2, state), total(2), unit, sideColour(2, state), end = left, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))

        val peak = rows.maxOf { maxOf(it.left?.count ?: 0, it.right?.count ?: 0) }.coerceAtLeast(1)
        key(onExtras) {
            rows.forEach { row ->
                Box(Modifier.fillMaxWidth().height(1.dp).background(RowHair))
                SplitRowView(row, peak, sideColour(1, state), sideColour(2, state), sideName(1, state), sideName(2, state))
            }
        }
    }
}

/** A side's name over the figure its rows add up to. */
@Composable
private fun SideTotal(name: String, total: Int, unit: String, tint: Color, end: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(tint))
            Spacer(Modifier.width(7.dp))
            Text(
                name, color = RowInk, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(2.dp))
        Row {
            Text(
                "$total", color = RowInk, fontSize = 24.sp, fontWeight = FontWeight.Black, maxLines = 1,
                style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.alignByBaseline(),
            )
            Spacer(Modifier.width(5.dp))
            Text(unit, color = RowNote, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
    }
}

@Composable
private fun SplitRowView(row: SplitRow, peak: Int, leftTint: Color, rightTint: Color, leftName: String, rightName: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
    fun spoken(name: String, f: SplitFigure?) = f?.let { "$name ${it.count}" + if (it.note.isEmpty()) "" else ", ${it.note}" }
    val words = "${row.label}: " + listOfNotNull(spoken(leftName, row.left), spoken(rightName, row.right)).joinToString("; ")
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = words }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                // Pressed again, the row draws itself again: the hit that made it.
                scope.launch { cricketThud(ctx, row.thud) }
                scope.launch { grow.snapTo(0f); grow.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            }
            .heightIn(min = 50.dp)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val l = row.left
        val r = row.right
        if (l != null && r != null) {
            Figure(l, TextAlign.Start)
            RunBar(l.count, peak, leftTint, grow.value, fromEnd = true, Modifier.weight(1f))
            RowLabel(row.label, TextAlign.Center)
            RunBar(r.count, peak, rightTint, grow.value, fromEnd = false, Modifier.weight(1f))
            Figure(r, TextAlign.End)
        } else {
            val only = l ?: r ?: return@Row
            RowLabel(row.label, TextAlign.Start)
            RunBar(only.count, peak, if (l != null) leftTint else rightTint, grow.value, fromEnd = false, Modifier.weight(1f))
            Figure(only, TextAlign.End)
        }
    }
}

/** Fixed columns either side of the bars, so the text is sized in dp: it must hold one line at any font size. */
@Composable
private fun RowLabel(label: String, align: TextAlign) {
    val size = with(LocalDensity.current) { (if (label.length > 5) 13.dp else 15.dp).toSp() }
    Text(
        label, color = RowInk, fontSize = size, fontWeight = FontWeight.Bold, textAlign = align,
        maxLines = 1, softWrap = false, modifier = Modifier.width(66.dp),
    )
}

@Composable
private fun Figure(f: SplitFigure, align: TextAlign) {
    val density = LocalDensity.current
    val zero = f.count == 0
    Column(Modifier.width(52.dp), horizontalAlignment = if (align == TextAlign.End) Alignment.End else Alignment.Start) {
        Text(
            "${f.count}", color = if (zero) Color(0xFF94A3B8) else RowInk, fontSize = with(density) { 18.dp.toSp() },
            fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, style = TextStyle(fontFeatureSettings = "tnum"),
        )
        if (f.note.isNotEmpty() && !zero) {
            Text(f.note, color = RowNote, fontSize = with(density) { 12.dp.toSp() }, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun RunBar(count: Int, peak: Int, tint: Color, grow: Float, fromEnd: Boolean, modifier: Modifier, height: Dp = 16.dp) {
    // Rounded only at the outer end: the inner end stands on the label, like a bar on its axis.
    val shape = if (fromEnd) RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp) else RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp)
    Box(
        modifier.height(height).clip(shape).background(RowTrack),
        contentAlignment = if (fromEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        if (count > 0) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((count.toFloat() / peak * grow).coerceIn(0f, 1f)).clip(shape).background(tint))
        }
    }
}
