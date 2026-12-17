package com.haraan.app.ui.matches.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.InningsInsight
import com.haraan.app.data.ProgressOver
import com.haraan.app.ui.matches.MatchUiState

// ─────────────────────────────────────────────────────────────────────────────
//  INNINGS PROGRESSION
//
//  Each innings cut into equal blocks of overs. A block is one bar, as long as the runs
//  it made (every bar on the same scale, both innings), with each wicket sitting on the
//  bar where it fell. Wickets that land on top of each other merge into "2W".
// ─────────────────────────────────────────────────────────────────────────────

private val PInk = Color(0xFF0B1B33)
private val PMuted = Color(0xFF7A8699)
private val PLink = Color(0xFF2563EB)
private val WicketRed = Color(0xFFB91C1C)

/** One block of overs: its label, runs, and where along the bar each wicket fell (0..1). */
private data class Block(val label: String, val runs: Int, val wickets: List<Float>)

/**
 * Overs per block: five blocks or so whatever the length — 10 for 50 overs, 4 for 20,
 * 2 for an 8-over box match, 1 for anything up to 5.
 */
private fun blockSize(maxOvers: Int): Int = when {
    maxOvers <= 5 -> 1
    else -> kotlin.math.ceil(maxOvers / 5.0).toInt().coerceAtLeast(2)
}

private fun blocksOf(progress: List<ProgressOver>, size: Int): List<Block> =
    progress.sortedBy { it.over }.chunked(size).map { overs ->
        val first = overs.first().over
        val last = overs.last().over
        // Every delivery of the block in order, each flagged when it took a wicket.
        val deliveries = buildList {
            overs.forEach { o ->
                val found = o.balls.count { it.startsWith("W") }
                o.balls.forEach { add(it.startsWith("W")) }
                // A wicket the ball shorthand didn't mark still counts, at the over's end.
                repeat((o.wickets - found).coerceAtLeast(0)) { add(true) }
            }
        }
        val n = deliveries.size.coerceAtLeast(1)
        val wickets = deliveries.mapIndexedNotNull { i, w -> if (w) (i + 0.5f) / n else null }
        Block(
            label = if (first == last) "$first" else "$first-$last",
            runs = overs.sumOf { it.runs },
            wickets = wickets,
        )
    }

private fun ordinal(n: Int) = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

@Composable
internal fun InningsProgressionSection(matchId: String, innings: List<InningsInsight>, state: MatchUiState) {
    val played = innings.filter { it.progress.isNotEmpty() }
    if (played.isEmpty()) return
    val maxOvers = Regex("(\\d+)").find(state.competition)?.value?.toIntOrNull()?.takeIf { it > 0 }
        ?: played.maxOf { inn -> inn.progress.maxOf { it.over } }
    val size = blockSize(maxOvers)
    val blocks = played.map { blocksOf(it.progress, size) }
    // One scale for both innings, so a longer bar always means more runs.
    val top = blocks.flatten().maxOfOrNull { it.runs }?.coerceAtLeast(1) ?: 1

    SectionHead("Innings progression")
    BoardCard {
        played.forEachIndexed { i, inn ->
            val colour = if (inn.battingTeam == 2) state.team2Color else state.team1Color
            var open by rememberSaveable("prog-$matchId-$i") { mutableStateOf(true) }
            if (i > 0) Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { open = !open }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${ordinal(i + 1)} Inns",
                    color = PLink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    "  ·  " + (inn.battingName.ifBlank { if (inn.battingTeam == 2) state.team2 else state.team1 }),
                    color = PMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, modifier = Modifier.weight(1f),
                )
                Icon(
                    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (open) "Collapse" else "Expand",
                    tint = PLink,
                )
            }
            AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    blocks[i].forEach { b -> BlockRow(b, top, colour) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE8ECF2)))
        Spacer(Modifier.height(12.dp))
        // Legend: each side's bar colour.
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            played.map { it.battingTeam }.distinct().forEach { team ->
                val colour = if (team == 2) state.team2Color else state.team1Color
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(colour))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        (if (team == 2) state.team2 else state.team1),
                        color = PInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                WicketDot("W", Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Wicket", color = PInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun BlockRow(b: Block, top: Int, colour: Color) {
    // Bars grow in from the left once, the first time they show.
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(700)) }
    Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            b.label, color = PInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
            style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.width(52.dp),
        )
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val room = maxWidth - 78.dp // keeps space for "92 RUNS" after the longest bar
            val barW = (room * (b.runs.toFloat() / top) * grow.value).coerceAtLeast(6.dp)
            val dot = 20.dp
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(barW)
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colour.copy(alpha = 0.85f)),
            )
            // Wickets on the bar; any closer than a dot's width share one marker.
            val groups = mutableListOf<Pair<Float, Int>>()
            val minGap = dot.value / barW.value.coerceAtLeast(1f)
            b.wickets.sorted().forEach { p ->
                val last = groups.lastOrNull()
                if (last != null && p - last.first < minGap) groups[groups.lastIndex] = last.first to last.second + 1
                else groups += p to 1
            }
            groups.forEach { (p, n) ->
                val w = if (n > 1) dot + 6.dp else dot
                WicketDot(
                    if (n > 1) "${n}W" else "W",
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (barW * p - w / 2).coerceAtLeast(0.dp))
                        .size(width = w, height = dot),
                )
            }
            Text(
                "${b.runs} RUNS", color = PInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.align(Alignment.CenterStart).offset(x = barW + 12.dp),
            )
        }
    }
}

@Composable
private fun WicketDot(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(WicketRed)
            .border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
    }
}
