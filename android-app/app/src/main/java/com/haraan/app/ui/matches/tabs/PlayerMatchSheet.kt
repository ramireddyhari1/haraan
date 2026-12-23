@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.haraan.app.ui.matches.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.SquadMember
import com.haraan.app.ui.matches.*

/** A player tapped on the scorecard. The side is kept because both teams can have a "Ravi". */
internal data class SheetPlayer(val name: String, val team: Int)

/** One over as this player saw it: the balls they faced, or the balls they bowled. */
private data class PlayerOver(val number: Int, val balls: List<CommentaryLine>, val runs: Int)

/** Their innings with the bat (or spell with the ball) in one innings of the match. */
private data class PlayerSpell(val innings: Int, val stats: List<Pair<String, String>>, val note: String, val overs: List<PlayerOver>)

private fun overNumber(over: String): Int = (over.substringBefore('.').toIntOrNull() ?: 0) + 1

private fun List<CommentaryLine>.byOver(runsOf: (CommentaryLine) -> Int): List<PlayerOver> =
    groupBy { overNumber(it.over) }
        .map { (no, balls) -> PlayerOver(no, balls, balls.sumOf(runsOf)) }
        .sortedByDescending { it.number }

private fun battingSpells(state: MatchUiState, p: SheetPlayer): List<PlayerSpell> =
    state.inningsCards.filter { it.battingTeam == p.team }.mapNotNull { card ->
        val b = card.batters.firstOrNull { it.name == p.name } ?: return@mapNotNull null
        // The feed is newest first; an over reads left to right. A wide is not a ball faced.
        val faced = state.commentary.asReversed()
            .filter { it.kind == "ball" && it.innings == card.number && it.striker == p.name && it.label != "wd" }
        PlayerSpell(
            innings = card.number,
            stats = listOf("Runs" to "${b.runs}", "Balls" to "${b.balls}", "4s" to "${b.fours}", "6s" to "${b.sixes}", "SR" to b.strikeRate),
            note = b.dismissal.ifBlank { "not out" },
            overs = faced.byOver { it.batRuns },
        )
    }

private fun bowlingSpells(state: MatchUiState, p: SheetPlayer): List<PlayerSpell> =
    state.inningsCards.filter { it.battingTeam != p.team }.mapNotNull { card ->
        val b = card.bowlers.firstOrNull { it.name == p.name } ?: return@mapNotNull null
        val bowled = state.commentary.asReversed()
            .filter { it.kind == "ball" && it.innings == card.number && it.bowler == p.name }
        PlayerSpell(
            innings = card.number,
            stats = listOf("Overs" to b.overs, "Maidens" to "${b.maidens}", "Runs" to "${b.runs}", "Wickets" to "${b.wickets}", "Economy" to b.econ),
            note = "",
            overs = bowled.byOver { it.runs },
        )
    }

/** Whether there is anything to show for them: they batted or bowled in this match. */
internal fun hasMatchFigures(state: MatchUiState, p: SheetPlayer): Boolean =
    state.inningsCards.any { c ->
        if (c.battingTeam == p.team) c.batters.any { it.name == p.name } else c.bowlers.any { it.name == p.name }
    }

/**
 * What one player did in this match, opened from their row on the scorecard: figures, then
 * every over they faced or bowled, ball by ball. Tapping an over reads out its commentary.
 * Everything comes from the state the match screen already holds, so it moves with the game.
 */
@Composable
internal fun PlayerMatchSheet(state: MatchUiState, player: SheetPlayer, bowlingFirst: Boolean, onDismiss: () -> Unit) {
    val squad = if (player.team == 2) state.awaySquad else state.homeSquad
    val member = squad.firstOrNull { it.name == player.name } ?: SquadMember(id = "", name = player.name, isGuest = true)
    val link = LocalPlayerLink.current
    val openProfile: (() -> Unit)? =
        if (link != null && member.hasProfile()) ({ onDismiss(); link.open(member) }) else null

    val batting = remember(state.commentary, state.inningsCards, player) { battingSpells(state, player) }
    val bowling = remember(state.commentary, state.inningsCards, player) { bowlingSpells(state, player) }
    val tabs = buildList {
        if (batting.isNotEmpty()) add("Batting" to batting)
        if (bowling.isNotEmpty()) add("Bowling" to bowling)
    }
    var tab by remember(player) { mutableStateOf(if (bowlingFirst) "Bowling" else "Batting") }
    val shown = tabs.firstOrNull { it.first == tab } ?: tabs.firstOrNull()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
        dragHandle = null,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) { SquadAvatar(member, 50.dp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    player.name, color = CrexColors.TextPrimary, fontSize = 18.sp, lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (player.team == 2) state.team2FullName.ifBlank { state.team2 } else state.team1FullName.ifBlank { state.team1 },
                    color = CrexColors.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Color(0xFFF1F5F9)).clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = CrexColors.TextSecondary, modifier = Modifier.size(20.dp))
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            tabs.forEach { (name, _) ->
                val on = name == shown?.first
                Column(
                    Modifier.width(IntrinsicSize.Max).clickable { tab = name },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        name, color = if (on) CrexColors.TextPrimary else CrexColors.TextSecondary,
                        fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) CrexColors.AccentBlue else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(CrexColors.Border))

        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            val spells = shown?.second.orEmpty()
            spells.forEachIndexed { i, spell ->
                if (i > 0) Spacer(Modifier.height(20.dp))
                if (spells.size > 1) {
                    Text("Innings ${spell.innings}", color = CrexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                }
                StatStrip(spell.stats)
                if (spell.note.isNotBlank()) {
                    Text(
                        spell.note, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        color = if (spell.note.equals("not out", ignoreCase = true)) CrexColors.AccentBlue else CrexColors.TextSecondary,
                        modifier = Modifier.padding(start = 4.dp, top = 10.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (spell.overs.isEmpty()) {
                    Text(
                        if (shown?.first == "Bowling") "Yet to bowl a ball" else "Yet to face a ball",
                        color = CrexColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 14.dp),
                    )
                }
                spell.overs.forEach { over -> key(shown?.first, spell.innings, over.number) { OverRow(over) } }
            }
        }

        if (openProfile != null) {
            Box(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)
                    .height(50.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFEFF4FF)).clickable(onClick = openProfile),
                contentAlignment = Alignment.Center,
            ) {
                Text("Open Profile", color = CrexColors.AccentBlue, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatStrip(stats: List<Pair<String, String>>) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF5F8FB)).padding(vertical = 14.dp),
    ) {
        stats.forEachIndexed { i, (label, value) ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(CrexColors.Border))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, color = CrexColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Spacer(Modifier.height(2.dp))
                Text(label, color = CrexColors.TextSecondary, fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun OverRow(over: PlayerOver) {
    var open by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "over")
    val view = LocalView.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { hapticTick(view); open = !open }.padding(horizontal = 4.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Ov ${over.number}", color = CrexColors.TextSecondary, fontSize = 14.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(48.dp))
            FlowRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                over.balls.forEach { SheetBall(it) }
            }
            Text(
                "= ${over.runs}", color = CrexColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 6.dp),
            )
            Icon(
                Icons.Rounded.KeyboardArrowDown, contentDescription = if (open) "Hide commentary" else "Show commentary",
                tint = CrexColors.TextMuted, modifier = Modifier.padding(start = 4.dp).size(20.dp).rotate(turn),
            )
        }
        AnimatedVisibility(visible = open) {
            Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                over.balls.forEach { b ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(b.over, color = CrexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(48.dp))
                        Text(b.text, color = CrexColors.TextSecondary, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(CrexColors.Border.copy(alpha = 0.6f)))
    }
}

/** "4", "W", "lb1", "wd", "nb+4": short enough for a disc, a pill when it isn't. */
private fun ballText(b: CommentaryLine): String = when (b.label) {
    "wd", "nb" -> if (b.runs > 1) "${b.label}+${b.runs - 1}" else b.label
    "b", "lb" -> "${b.label}${b.runs}"
    "W" -> if (b.runs > 0) "W+${b.runs}" else "W"
    else -> b.label
}

@Composable
private fun SheetBall(b: CommentaryLine) {
    val text = ballText(b)
    val fill = when {
        b.wicket -> CrexColors.AccentRed
        b.boundary && b.runs == 6 -> Color(0xFF16A34A)
        b.boundary -> CrexColors.AccentBlue
        else -> null
    }
    val shape = if (text.length > 3) RoundedCornerShape(15.dp) else CircleShape
    Box(
        Modifier.defaultMinSize(minWidth = 30.dp).height(30.dp).clip(shape)
            .then(if (fill != null) Modifier.background(fill) else Modifier.border(1.dp, CrexColors.Border, shape))
            .padding(horizontal = if (text.length > 3) 7.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (fill != null) Color.White else CrexColors.TextPrimary,
            fontSize = if (text.length > 2) 12.sp else 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
        )
    }
}
