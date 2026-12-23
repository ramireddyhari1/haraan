package com.haraan.app.ui.matches.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.matches.Matchup
import com.haraan.app.ui.matches.PastMatch
import com.haraan.app.ui.matches.TeamLogo

// CREX's Info tab, measured off its pixels: one flat #F7F7F7 page (no bands), plain black
// and neutral-grey type in the system sans, hairline rows, and white rounded cards only
// for past matches and the comparison table.
private val Page = Color(0xFFF7F7F7)
private val Ink = Color(0xFF000000)
private val Grey = Color(0xFF707070)
private val IconGrey = Color(0xFFA6A6A6)
private val Rule = Color(0xFFEBECED)
private val Link = Color(0xFF1860A6)
private val Toss = Color(0xFF9E6105)
/** A side's results, marked as the player profile's Recent form marks them. */
private val FormWin = com.haraan.app.ui.theme.HaraanColors.Success
private val FormLoss = Color(0xFFE2E8F0)
private val FormLetter = Color(0xFF334155)
private val StatGood = Color(0xFF418019)
private val StatBad = Color(0xFFB3261E)
private val H2hLeft = Color(0xFF2F5D1E)
private val Side = 20.dp
// Every row's leading icon or crest sits in the same slot, so all text starts on one line.
private val Lead = 28.dp
private val LeadGap = 16.dp
private val ChevronGrey = Color(0xFFB0B0B0)

/**
 * Match info, real data only: the toss, the fixture and when/where, the two XIs, then each
 * side's form, their head to head and a last-ten comparison (server `matchup`, absent when
 * there is no history). [onOpenSquads] jumps to the Squads tab.
 */
@Composable
fun InfoTab(state: MatchUiState, modifier: Modifier = Modifier, onOpenSquads: () -> Unit = {}) {
    val name1 = state.team1FullName.ifBlank { state.team1 }
    val name2 = state.team2FullName.ifBlank { state.team2 }
    // The system sans, as CREX uses, not the app's display face.
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = FontFamily.SansSerif)) {
        LazyColumn(
            modifier = modifier.fillMaxSize().background(Page),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item { Fixture(state, name1, name2) }
            item {
                Title("Playing XI")
                SquadLink(state.team1, state.team1Logo, name1, onOpenSquads)
                RowRule()
                SquadLink(state.team2, state.team2Logo, name2, onOpenSquads)
                RowRule()
            }
            state.matchup?.let { m ->
                item { Form(state, m) }
                if (m.h2hPlayed > 0) item { HeadToHead(state, m) }
                if (m.teams.any { it.compare != null }) item { Compare(state, m) }
            }
        }
    }
}

@Composable
private fun T(
    text: String, size: TextUnit, color: Color = Ink, weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, tnum: Boolean = false,
) = Text(
    text, color = color, fontSize = size, fontWeight = weight, modifier = modifier, textAlign = align,
    maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    style = if (tnum) LocalTextStyle.current.copy(fontFeatureSettings = "tnum") else LocalTextStyle.current,
)

@Composable
private fun Title(title: String, note: String = "") {
    Row(Modifier.padding(start = Side, end = Side, top = 30.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
        T(title, 19.sp, weight = FontWeight.Medium)
        if (note.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            T(note, 14.sp, Grey, modifier = Modifier.padding(bottom = 1.dp))
        }
    }
}

/** A hairline the width of the page. */
@Composable
private fun FullRule() = Box(Modifier.fillMaxWidth().height(1.dp).background(Rule))

/** A hairline inside the side margins, between list rows. */
@Composable
private fun RowRule() = Box(Modifier.padding(horizontal = Side).fillMaxWidth().height(1.dp).background(Rule))

/** "Vontimitta • Bat" said the way a commentator would. */
private fun tossSentence(toss: String): String {
    val parts = toss.split("•").map { it.trim() }
    if (parts.size < 2 || parts[0].isBlank()) return toss.trim()
    val chose = when (parts[1].lowercase()) {
        "bat", "batting" -> "bat"
        "bowl", "bowling", "field", "fielding" -> "bowl"
        else -> parts[1].lowercase()
    }
    return "${parts[0]} won the toss and chose to $chose"
}

@Composable
private fun Fixture(state: MatchUiState, name1: String, name2: String) {
    Column(Modifier.fillMaxWidth()) {
        if (state.toss.isNotBlank()) {
            T(tossSentence(state.toss), 15.sp, Toss, modifier = Modifier.padding(horizontal = Side, vertical = 16.dp))
            FullRule()
        }
        Column(Modifier.padding(horizontal = Side, vertical = 16.dp)) {
            val eyebrow = state.tournament?.second?.takeIf { it.isNotBlank() } ?: state.competition
            if (eyebrow.isNotBlank()) T(eyebrow, 14.sp, Grey)
            Spacer(Modifier.height(2.dp))
            T("$name1 vs $name2", 20.sp, weight = FontWeight.Medium, maxLines = 2)
        }
        FullRule()
        Column(Modifier.padding(horizontal = Side, vertical = 8.dp)) {
            val result = state.resultLabel.trim()
            if (!state.isLive && result.isNotBlank()) Fact(Icons.Filled.CalendarToday, null, result, Link)
            if (state.startLabel.isNotBlank()) Fact(Icons.Filled.CalendarToday, IconGrey, state.startLabel)
            val venue = state.venueBadgeName.ifBlank { state.venue }
            if (venue.isNotBlank()) Fact(Icons.Filled.LocationOn, IconGrey, venue)
            if (state.groundLabel.isNotBlank()) Fact(Icons.Filled.Grass, IconGrey, state.groundLabel)
        }
    }
}

/** [tint] null = no icon, the text sits on the icon column's line (the result line). */
@Composable
private fun Fact(icon: ImageVector, tint: Color?, text: String, color: Color = Ink) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (tint != null) {
            Box(Modifier.size(Lead), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(LeadGap))
        }
        T(text, 15.sp, color, weight = if (tint == null) FontWeight.Medium else FontWeight.Normal)
    }
}

@Composable
private fun SquadLink(code: String, logo: String, name: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Side, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeamLogo(code, logo, Modifier.size(Lead))
        Spacer(Modifier.width(LeadGap))
        T(name, 17.sp, Link, modifier = Modifier.weight(1f), maxLines = 1)
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = ChevronGrey, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun Form(state: MatchUiState, m: Matchup) {
    // A match still to finish gets CREX's "*" box in front of the results.
    val pending = !state.isFinished
    Title("Team form", "(Last 5 matches)")
    listOf(Triple(state.team1, state.team1Logo, m.teams[0].form), Triple(state.team2, state.team2Logo, m.teams[1].form))
        .forEach { (code, logo, form) ->
            Row(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                TeamLogo(code, logo, Modifier.size(Lead))
                Spacer(Modifier.width(LeadGap))
                T(code, 16.sp, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (pending) PendingChip()
                    form.forEach { FormChip(it) }
                }
            }
            RowRule()
        }
    if (pending) T("* Upcoming Matches", 13.sp, Grey, modifier = Modifier.padding(horizontal = Side, vertical = 10.dp))
}

@Composable
private fun PendingChip() = FormMark("*", Color.White, Grey, ring = true)

/**
 * A win is the only mark in colour; a loss is a quiet one, not a red one, and a match with no
 * result is an empty ring. Wins are what the eye should count.
 */
@Composable
private fun FormChip(r: String) = when (r) {
    "W" -> FormMark(r, FormWin, Color.White)
    "-" -> FormMark("–", Color.Transparent, Grey, ring = true)
    else -> FormMark(r, FormLoss, FormLetter)
}

@Composable
private fun FormMark(letter: String, fill: Color, ink: Color, ring: Boolean = false) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(fill)
            .then(if (ring) Modifier.border(1.5.dp, Color(0xFFCBD5E1), CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        // A fixed mark, so the letter is sized in dp: it must sit inside at any font size.
        T(letter, with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toSp() }, ink, weight = FontWeight.Bold)
    }
}

@Composable
private fun HeadToHead(state: MatchUiState, m: Matchup) {
    Title("Head to Head", "(Last ${m.h2hPlayed} ${if (m.h2hPlayed == 1) "match" else "matches"})")
    Row(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        H2hSide(state.team1, state.team1Logo, Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("${m.h2hWins[0]}", 42.sp, H2hLeft, tnum = true)
            T("  -  ", 30.sp, Grey)
            T("${m.h2hWins[1]}", 42.sp, Link, tnum = true)
        }
        H2hSide(state.team2, state.team2Logo, Modifier.weight(1f))
    }
    m.h2hMatches.forEach { PastMatchCard(it) }
}

@Composable
private fun H2hSide(code: String, logo: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TeamLogo(code, logo, Modifier.size(62.dp))
        Spacer(Modifier.height(12.dp))
        T(code, 17.sp, Grey, weight = FontWeight.Medium)
    }
}

@Composable
private fun PastMatchCard(p: PastMatch) {
    Column(
        Modifier.padding(horizontal = Side).padding(top = 12.dp).fillMaxWidth()
            .clip(RoundedCornerShape(18.dp)).background(Color.White).padding(horizontal = 22.dp, vertical = 18.dp),
    ) {
        if (p.title.isNotBlank()) {
            T(p.title, 14.sp, Grey, maxLines = 1)
            Spacer(Modifier.height(14.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PastTeamRow(p.team1Code, p.team1Logo, p.score1)
                PastTeamRow(p.team2Code, p.team2Logo, p.score2)
            }
            Box(Modifier.width(1.dp).height(64.dp).background(Rule))
            val winner = when (p.winner) { 1 -> p.team1Code; 2 -> p.team2Code; else -> "" }
            Column(Modifier.width(132.dp).padding(start = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (winner.isNotBlank()) {
                    T("$winner Won", 19.sp, Link, align = TextAlign.Center, maxLines = 1)
                    val margin = p.result.substringAfter(" won", "").trim().removePrefix("·").trim()
                    if (margin.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        T(margin, 14.sp, Grey, align = TextAlign.Center, maxLines = 2)
                    }
                } else {
                    T(p.result.ifBlank { "No result" }, 15.sp, Grey, align = TextAlign.Center, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun PastTeamRow(code: String, logo: String, score: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TeamLogo(code, logo, Modifier.size(28.dp))
        Spacer(Modifier.width(16.dp))
        T(code, 17.sp, weight = FontWeight.Medium)
        Spacer(Modifier.width(10.dp))
        T(score, 19.sp, weight = FontWeight.SemiBold, tnum = true)
    }
}

@Composable
private fun Compare(state: MatchUiState, m: Matchup) {
    val a = m.teams[0].compare
    val b = m.teams[1].compare
    Title("Team Comparison", "(Last 10 matches)")
    Row(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        TeamLogo(state.team1, state.team1Logo, Modifier.size(44.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            T(state.team1, 17.sp, weight = FontWeight.Medium)
            T("vs all teams", 15.sp, Grey)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            T(state.team2, 17.sp, weight = FontWeight.Medium)
            T("vs all teams", 15.sp, Grey)
        }
        Spacer(Modifier.width(12.dp))
        TeamLogo(state.team2, state.team2Logo, Modifier.size(44.dp))
    }
    RowRule()
    CompareRow("Matches Played", a?.played, b?.played, best = 0)
    CompareRow("Win", a?.winPct, b?.winPct, best = 1, suffix = "%")
    CompareRow("Average Score", a?.avg, b?.avg, best = 1)
    CompareRow("Highest Score", a?.high, b?.high, best = 1)
    CompareRow("Lowest Score", a?.low, b?.low, best = -1)
}

/** [best] 1 = the higher value is the good one (green), -1 = the lower one is the bad one (red), 0 = neither. */
@Composable
private fun CompareRow(label: String, a: Int?, b: Int?, best: Int, suffix: String = "") {
    fun colour(mine: Int?, other: Int?): Color = when {
        mine == null || other == null || mine == other -> Ink
        best == 1 && mine > other -> StatGood
        best == -1 && mine < other -> StatBad
        else -> Ink
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        T(a?.let { "$it$suffix" } ?: "–", 20.sp, colour(a, b), modifier = Modifier.width(72.dp), tnum = true)
        T(label, 16.sp, Grey, modifier = Modifier.weight(1f), align = TextAlign.Center)
        T(b?.let { "$it$suffix" } ?: "–", 20.sp, colour(b, a), modifier = Modifier.width(72.dp), align = TextAlign.End, tnum = true)
    }
    RowRule()
}
