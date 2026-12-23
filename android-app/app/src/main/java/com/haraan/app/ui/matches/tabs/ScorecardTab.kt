package com.haraan.app.ui.matches.tabs

import com.haraan.app.ui.matches.opensPlayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.SquadMember
import com.haraan.app.ui.matches.*

/**
 * Real-data scorecard, styled after Crex. When the backend has a ball-by-ball log it
 * renders the full replayed card for EVERY innings (all batters, all bowlers, extras,
 * fall of wickets), each innings behind a tap-to-collapse header bar. Before any ball is
 * bowled it falls back to the entered squads as a roster.
 */
@Composable
fun ScorecardTab(state: MatchUiState, modifier: Modifier = Modifier) {
    val cards = state.inningsCards
    val hasSquads = state.homeSquad.isNotEmpty() || state.awaySquad.isNotEmpty()

    // A row opens that player's match sheet; someone who neither batted nor bowled has no
    // figures to show, so their row goes straight to their profile.
    var opened by remember { mutableStateOf<Pair<SheetPlayer, Boolean>?>(null) }
    val link = LocalPlayerLink.current
    val onPlayer: (SheetPlayer, Boolean) -> Unit = { p, bowlingFirst ->
        if (hasMatchFigures(state, p)) opened = p to bowlingFirst
        else (if (p.team == 2) state.awaySquad else state.homeSquad)
            .firstOrNull { it.name == p.name && it.hasProfile() }?.let { link?.open(it) }
    }
    opened?.let { (p, bowlingFirst) -> PlayerMatchSheet(state, p, bowlingFirst) { opened = null } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CrexColors.Background)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        when {
            cards.isNotEmpty() -> fullScorecard(state, cards, onPlayer)
            hasSquads -> rosterFallback(state)
            else -> item { EmptyScorecard() }
        }
    }
}

/**
 * The real, replayed scorecard. Every innings is a collapsible block: a tinted header bar
 * (logo · score · overs · chevron) over the batting → did-not-bat → bowling → fall-of-wickets
 * detail. All innings start expanded so nothing is hidden; tapping a bar collapses it.
 */
private fun LazyListScope.fullScorecard(state: MatchUiState, cards: List<InningsCard>, onPlayer: (SheetPlayer, Boolean) -> Unit) {
    cards.forEachIndexed { index, card ->
        item(key = "innings-${card.number}-$index") {
            InningsBlock(state, card, onPlayer)
        }
    }
}

@Composable
private fun InningsBlock(state: MatchUiState, card: InningsCard, onPlayer: (SheetPlayer, Boolean) -> Unit) {
    val onBatter: (String) -> Unit = { onPlayer(SheetPlayer(it, card.battingTeam), false) }
    val onBowler: (String) -> Unit = { onPlayer(SheetPlayer(it, if (card.battingTeam == 2) 1 else 2), true) }
    var expanded by remember(card.number) { mutableStateOf(true) }
    val chevronRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val view = androidx.compose.ui.platform.LocalView.current

    // Resolve the batting side's logo from the match teams (battingTeam is 1 or 2).
    val logoUrl = if (card.battingTeam == 2) state.team2Logo else state.team1Logo
    val teamCode = if (card.battingTeam == 2) state.team2 else state.team1

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CrexColors.Surface)
            .border(1.dp, CrexColors.Border, RoundedCornerShape(16.dp))
    ) {
        // ── Header bar (tap to collapse) ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { hapticTick(view); expanded = !expanded }
                .background(CrexColors.AccentBlue.copy(alpha = 0.06f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamLogo(team = teamCode, logoUrl = logoUrl, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(card.battingName, color = CrexColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Black)
                Text("Innings ${card.number}", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    card.scoreLine, color = CrexColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Black,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
                Text("${card.overs} ov · RR ${card.runRate}", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = CrexColors.TextMuted,
                modifier = Modifier.padding(start = 6.dp).size(22.dp).rotate(chevronRotation)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                BattingSection(card, onBatter)

                // The playing side who never came to the crease this innings. They are only still
                // "yet to bat" while this innings is the one being played; after it, they did not.
                val battingSquad = if (card.battingTeam == 2) state.awaySquad else state.homeSquad
                val batted = card.batters.map { it.name }.toSet()
                val waiting = battingSquad.filter { !it.isBench && it.name.isNotBlank() && it.name !in batted }
                if (waiting.isNotEmpty()) {
                    val inProgress = !state.isFinished &&
                        card.number == state.inningsCards.last().number &&
                        card.battingTeam == state.battingTeam
                    YetToBatSection(if (inProgress) "YET TO BAT" else "DID NOT BAT", waiting, onBatter)
                }

                if (card.bowlers.isNotEmpty()) BowlingSection(card, onBowler)
                if (card.fallOfWickets.isNotEmpty()) FallOfWicketsSection(card, onBatter)
            }
        }
    }
}

// ────────────────────────────── Batting ──────────────────────────────

@Composable
private fun BattingSection(card: InningsCard, onPlayer: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        // Header strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(CrexColors.Background)
                .padding(start = 10.dp, end = 2.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("BATTER", color = CrexColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp, modifier = Modifier.weight(1f))
            listOf("R", "B", "4s", "6s", "SR").forEachIndexed { i, h ->
                Text(h, color = CrexColors.TextPrimary, fontSize = numSp(13f), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End,
                    maxLines = 1, softWrap = false, modifier = Modifier.width(if (i == 4) 66.dp else 33.dp))
            }
            Spacer(Modifier.width(RowArrowWidth))
        }

        card.batters.forEachIndexed { index, b ->
            ScorecardBatterRow(b, onPlayer)
            if (index < card.batters.lastIndex) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(CrexColors.Border.copy(0.5f)))
            }
        }

        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(1.dp).background(CrexColors.Border))

        // Extras — Crex order: b, lb, w, nb
        if (card.extras.total > 0) {
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp + RowArrowWidth, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Extras", color = CrexColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${card.extras.total}  (b ${card.extras.byes}, lb ${card.extras.legByes}, w ${card.extras.wides}, nb ${card.extras.noBalls})",
                    color = CrexColors.TextPrimary, fontSize = 14.sp
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(CrexColors.Border))
        }

        // Total
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp + RowArrowWidth, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Total", color = CrexColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Black)
                Text("${card.overs} overs · RR ${card.runRate}", color = CrexColors.TextSecondary, fontSize = 13.sp)
            }
            Text(card.scoreLine, color = CrexColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Black,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun ScorecardBatterRow(b: ScorecardBatter, onPlayer: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open match figures") { onPlayer(b.name) }.padding(start = 10.dp, end = 2.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Unbeaten AND still in: a retired batter isn't out, but isn't at the crease either,
        // and must not read "not out *" like the two who are.
        val atCrease = !b.out && (b.dismissal.isBlank() || b.dismissal.equals("not out", ignoreCase = true))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                b.name + if (atCrease) " *" else "",
                color = NameInk, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Text(
                if (atCrease) "not out" else b.dismissal,
                color = if (atCrease) CrexColors.AccentGreen else CrexColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = if (atCrease) FontWeight.SemiBold else FontWeight.Normal
            )
        }
        // Runs emphasised (bold, green while not out — the striker/holder of the crease)
        Text("${b.runs}", color = if (b.out) CrexColors.TextPrimary else CrexColors.AccentGreen,
            fontSize = numSp(17f), fontWeight = FontWeight.Black, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(33.dp))
        Text("${b.balls}", color = CrexColors.TextPrimary, fontSize = numSp(16f), fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(33.dp))
        Text("${b.fours}", color = CrexColors.TextPrimary, fontSize = numSp(16f), fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(33.dp))
        Text("${b.sixes}", color = CrexColors.TextPrimary, fontSize = numSp(16f), fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(33.dp))
        Text(b.strikeRate, color = CrexColors.TextPrimary, fontSize = numSp(16f), fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(66.dp))
        RowArrow()
    }
}

// ──────────────────────────── Yet to bat ─────────────────────────────

/** Two players a row, face beside name and career strike rate; an odd one out sits on the left. */
@Composable
private fun YetToBatSection(title: String, players: List<SquadMember>, onPlayer: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            title, color = CrexColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp, modifier = Modifier.padding(horizontal = 10.dp)
        )
        Spacer(Modifier.height(8.dp))
        players.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                pair.forEach { WaitingBatter(it, onPlayer, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WaitingBatter(m: SquadMember, onPlayer: (String) -> Unit, modifier: Modifier) {
    val tag = when { m.isCaptain -> " (c)"; m.isViceCaptain -> " (vc)"; else -> "" }
    // The match screen draws at 90%, so these read a step smaller than written. A narrow
    // phone's half-width tile gives a little back to the name.
    BoxWithConstraints(modifier) {
    val compact = maxWidth < 200.dp
    val nameSize = if (compact) 15.sp else 17.sp
    val nameLine = if (compact) 18.sp else 20.sp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onPlayer(m.name) }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Room around the face for the Pro / Hero frame, which draws outside it.
        Box(Modifier.size(if (compact) 58.dp else 68.dp), contentAlignment = Alignment.Center) {
            SquadAvatar(m, if (compact) 46.dp else 54.dp)
        }
        Spacer(Modifier.width(if (compact) 5.dp else 8.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(
                    m.name, color = CrexColors.TextPrimary, fontSize = nameSize, lineHeight = nameLine,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (tag.isNotEmpty()) {
                    Text(tag, color = CrexColors.TextPrimary, fontSize = nameSize, lineHeight = nameLine,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }
            // No career figures: say who they are rather than print a made-up number. A server
            // that never sent the figure says nothing about their innings, so neither do we.
            val note = m.batStrikeRate?.let { "SR: " + String.format(java.util.Locale.US, "%.2f", it) }
                ?: if (!m.hasProfile()) "Guest" else if (m.batStrikeRateSent) "No innings yet" else null
            if (note != null) {
                Spacer(Modifier.height(2.dp))
                Text(note, color = CrexColors.TextSecondary, fontSize = if (compact) 13.sp else 14.sp, maxLines = 1)
            }
        }
    }
    }
}

// ────────────────────────────── Bowling ──────────────────────────────

@Composable
private fun BowlingSection(card: InningsCard, onPlayer: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(CrexColors.Background)
                .padding(start = 10.dp, end = 2.dp, top = 7.dp, bottom = 7.dp)
        ) {
            Text("BOWLER", color = CrexColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp, modifier = Modifier.weight(1f))
            listOf("O", "M", "R", "W", "ER").forEachIndexed { i, h ->
                Text(h, color = CrexColors.TextPrimary, fontSize = numSp(13f), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(if (i == 4) 54.dp else 33.dp))
            }
            Spacer(Modifier.width(RowArrowWidth))
        }
        card.bowlers.forEachIndexed { index, bw ->
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Open match figures") { onPlayer(bw.name) }.padding(start = 10.dp, end = 2.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(bw.name, color = NameInk, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(bw.overs, color = CrexColors.TextPrimary, fontSize = numSp(16f), fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(33.dp))
                Text("${bw.maidens}", color = CrexColors.TextPrimary, fontSize = numSp(16f), fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(33.dp))
                Text("${bw.runs}", color = CrexColors.TextPrimary, fontSize = numSp(16f), fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(33.dp))
                Text("${bw.wickets}", color = CrexColors.TextPrimary, fontSize = numSp(17f), fontWeight = FontWeight.Black, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(33.dp))
                Text(bw.econ, color = CrexColors.TextPrimary, fontSize = numSp(16f), fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(54.dp))
                RowArrow()
            }
            if (index < card.bowlers.lastIndex) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(CrexColors.Border.copy(0.5f)))
            }
        }
    }
}

// ─────────────────────────── Fall of wickets ──────────────────────────

/** The third table of the innings, on the same columns' edge as the other two: who fell, at what score, when. */
@Composable
private fun FallOfWicketsSection(card: InningsCard, onPlayer: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 7.dp, bottom = 7.dp)) {
            Text("FALL OF WICKETS", color = CrexColors.TextPrimary, fontSize = numSp(13f), fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
            Text("Score", color = CrexColors.TextPrimary, fontSize = numSp(13f), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(62.dp))
            Text("Over", color = CrexColors.TextPrimary, fontSize = numSp(13f), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(54.dp))
            Spacer(Modifier.width(RowArrowWidth))
        }
        card.fallOfWickets.forEachIndexed { index, f ->
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Open match figures") { onPlayer(f.batter) }.padding(start = 10.dp, end = 2.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(f.batter, color = NameInk, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${f.score}-${f.wicketNo}", color = CrexColors.TextPrimary, fontSize = numSp(17f), fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(62.dp))
                Text(f.over, color = CrexColors.TextPrimary, fontSize = numSp(16f), fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(54.dp))
                RowArrow()
            }
            if (index < card.fallOfWickets.lastIndex) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(CrexColors.Border.copy(0.5f)))
            }
        }
    }
}

// ── Fallback: before any ball, just list the entered squads as a roster ──
private fun LazyListScope.rosterFallback(state: MatchUiState) {
    item {
        Text(
            "Squads are set — live figures appear here once scoring starts.",
            color = CrexColors.TextSecondary, fontSize = 13.sp
        )
    }
    listOf(
        (state.team1FullName.ifBlank { state.team1 }) to state.homeSquad,
        (state.team2FullName.ifBlank { state.team2 }) to state.awaySquad,
    ).forEach { (teamName, squad) ->
        if (squad.isNotEmpty()) {
            item {
                SectionCard(teamName.uppercase()) {
                    squad.forEachIndexed { i, m ->
                        if (i > 0) Spacer(Modifier.height(10.dp))
                        RosterRow(m)
                    }
                }
            }
        }
    }
}

@Composable
private fun RosterRow(member: SquadMember) {
    val isGuest = member.isGuest || member.id.isBlank()
    Row(modifier = Modifier.fillMaxWidth().opensPlayer(member.name), verticalAlignment = Alignment.CenterVertically) {
        Text(member.name, color = CrexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (isGuest) {
            Box(Modifier.clip(RoundedCornerShape(5.dp)).background(CrexColors.Border).padding(horizontal = 6.dp, vertical = 1.dp)) {
                Text("GUEST", color = CrexColors.TextSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            }
        }
    }
}

@Composable
private fun EmptyScorecard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CrexColors.Surface)
            .border(1.dp, CrexColors.Border, RoundedCornerShape(16.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("No scorecard yet", color = CrexColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Squads and scoring will show here once this match has teams set up.",
            color = CrexColors.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CrexColors.Surface)
            .border(1.dp, CrexColors.Border, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Text(title, color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

private val RowArrowWidth = 22.dp

/** Names in the tables: a step softer than the figures, which are what the eye is after. */
private val NameInk = Color(0xFF334155)

/** Says the row opens something: that player's match sheet. */
@Composable
private fun RowArrow() {
    Icon(
        Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null,
        tint = CrexColors.TextSecondary, modifier = Modifier.width(RowArrowWidth).height(22.dp)
    )
}

/** Table numbers sized in dp: the columns are fixed-width, so a bigger system font must not push
 *  "1200.0" into the next column on a narrow phone. */
@Composable
private fun numSp(v: Float) = with(androidx.compose.ui.platform.LocalDensity.current) { v.dp.toSp() }
