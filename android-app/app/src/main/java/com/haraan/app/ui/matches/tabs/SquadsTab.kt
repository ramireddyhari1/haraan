package com.haraan.app.ui.matches.tabs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.SquadMember
import com.haraan.app.ui.matches.CrexColors
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.membership.memberFrame
import com.haraan.app.ui.membership.memberTierOf

/**
 * Squads — one team at a time, picked from a switcher at the top, laid out as a two-column
 * team sheet: a big round face, the name, and one quiet line under it. Captain and
 * vice-captain are named in gold; substitutes sit apart under "On bench". A player with a
 * Haraan account opens their profile on tap; a guest has no profile and says so.
 */
@Composable
fun SquadsTab(state: MatchUiState, onOpenPlayer: (SquadMember) -> Unit) {
    // Captain first, then vice-captain, then the order the team was picked in.
    fun order(l: List<SquadMember>) = l.sortedBy { if (it.isCaptain) 0 else if (it.isViceCaptain) 1 else 2 }
    var team by rememberSaveable { mutableIntStateOf(0) }
    val names = listOf(
        state.team1FullName.ifBlank { state.team1 },
        state.team2FullName.ifBlank { state.team2 },
    )
    val squad = order(if (team == 0) state.homeSquad else state.awaySquad)
    val playing = squad.filterNot { it.isBench }
    val bench = squad.filter { it.isBench }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CrexColors.Surface)
            .verticalScroll(rememberScrollState()),
    ) {
        if (state.homeSquad.isEmpty() && state.awaySquad.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                Text("Squads aren't added for this match yet.", color = CrexColors.TextMuted, fontSize = 13.sp)
            }
        } else {
            TeamSwitcher(names, team) { team = it }
            if (playing.isEmpty() && bench.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                    Text("No players added for ${names[team]} yet.", color = CrexColors.TextMuted, fontSize = 13.sp)
                }
            }
            PlayerGrid(playing, onOpenPlayer)
            if (bench.isNotEmpty()) {
                Text(
                    "On bench", color = CrexColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp),
                )
                PlayerGrid(bench, onOpenPlayer)
            }
            // The same signature that closes every ActionBoard tab and the website's pages.
            Box(Modifier.padding(horizontal = 20.dp)) {
                com.haraan.app.ui.main.MadeWithLoveMark(topPadding = 36.dp)
            }
        }
        Spacer(Modifier.height(90.dp))
    }
}

/** The two teams as text tabs, the picked one bold with a blue underline — like the match tabs. */
@Composable
private fun TeamSwitcher(names: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.Bottom) {
            names.forEachIndexed { i, name ->
                val on = i == selected
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clickable { onSelect(i) }
                        .padding(horizontal = 12.dp)
                        .width(IntrinsicSize.Max),
                ) {
                    Text(
                        name,
                        color = if (on) CrexColors.TextPrimary else Color(0xFF64748B),
                        fontSize = 18.sp,
                        fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
                    )
                    Box(
                        Modifier.fillMaxWidth().height(3.dp)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(if (on) CrexColors.AccentBlue else Color.Transparent)
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(CrexColors.Border))
    }
}

/** Two players a row; an odd one out sits on the left. */
@Composable
private fun PlayerGrid(players: List<SquadMember>, onOpenPlayer: (SquadMember) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        players.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { m -> Box(Modifier.weight(1f)) { PlayerTile(m, onOpenPlayer) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private val CaptainGold = Color(0xFFA16207)

@Composable
private fun PlayerTile(m: SquadMember, onOpenPlayer: (SquadMember) -> Unit) {
    val opens = m.hasProfile()
    val tag = when { m.isCaptain -> " (c)"; m.isViceCaptain -> " (vc)"; else -> "" }
    // On a narrow phone a half-width tile is narrow: the 80 dp face box left the name ~80 dp,
    // so "Muniprathap" read "Muniprat…". There the face shrinks (same frame ratio) and the name
    // may take two lines.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    // The match screen draws at 90% (MatchDetailsScreen), so a 360 dp phone gives ~212 dp
    // tiles and a 412 dp one ~218; the Moto (452 dp) ~241 keeps the roomy look.
    val compact = maxWidth < 230.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (opens) Modifier.clickable { onOpenPlayer(m) } else Modifier)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The Pro / Hero frame draws outside the face (laurels, the H medal), so the face
        // gets a box with room for it rather than letting the frame run into the name.
        Box(Modifier.size(if (compact) 64.dp else 80.dp), contentAlignment = Alignment.Center) {
            SquadAvatar(m, if (compact) 46.dp else 58.dp)
        }
        Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    m.name.ifBlank { "Player" },
                    color = if (tag.isNotEmpty()) CaptainGold else CrexColors.TextPrimary,
                    fontSize = if (compact) 15.sp else 16.sp, fontWeight = FontWeight.SemiBold,
                    lineHeight = if (compact) 18.sp else 20.sp,
                    maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (tag.isNotEmpty()) {
                    Text(tag, color = CaptainGold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                if (m.isVerified) { Spacer(Modifier.width(4.dp)); BlueTick(14.dp) }
            }
            Spacer(Modifier.height(2.dp))
            // Their role from their profile first; otherwise who they are on Haraan.
            val sub = when {
                // Scorecard shorthand so it fits a half-width tile: "Right-arm fast" -> "RA fast".
                m.role.isNotBlank() -> m.role.replace("Right-arm ", "RA ").replace("Left-arm ", "LA ")
                !opens -> "Guest"
                !m.username.isNullOrBlank() -> "@${m.username}"
                m.memberBadge == "hero" -> "Hero member"
                m.memberBadge == "pro" -> "Pro member"
                else -> "Haraan player"
            }
            Text(sub, color = Color(0xFF64748B), fontSize = if (compact) 12.sp else 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    }
}

/** A real account: has an id and is not a guest entry. Only these have a profile to open. */
internal fun SquadMember.hasProfile(): Boolean = id.isNotBlank() && !isGuest

/** Their AI player avatar when they have one (the cut-out, on a soft disc), else their photo, else initials. */
@Composable
internal fun SquadAvatar(m: SquadMember, size: Dp) {
    val framed = Modifier.size(size).memberFrame(memberTierOf(m.name, m.id)).clip(CircleShape)
    val ai = com.haraan.app.data.ApiConfig.mediaUrl(m.playerAvatarCut.ifBlank { m.playerAvatar }.ifBlank { null })
    when {
        ai != null -> coil.compose.AsyncImage(
            model = ai,
            contentDescription = m.name,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = framed.background(Color(0xFFEEF2F8)).border(1.dp, Color(0xFFE2E8F0), CircleShape),
        )
        m.avatar.isNotBlank() -> coil.compose.AsyncImage(
            model = m.avatar,
            contentDescription = m.name,
            contentScale = ContentScale.Crop,
            modifier = framed.background(Color(0xFFE9EDF3)),
        )
        else -> Box(framed.background(Color(0xFFE9EEF7)), contentAlignment = Alignment.Center) {
            Text(
                m.name.trim().split(Regex("\\s+")).take(2)
                    .mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "?" },
                color = Color(0xFF3B4A63), fontSize = (size.value / 2.9f).sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun BlueTick(size: Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        drawCircle(Color(0xFF1D9BF0), radius = s / 2f)
        val w = s * 0.12f
        drawLine(Color.White, Offset(s * 0.28f, s * 0.52f), Offset(s * 0.44f, s * 0.67f), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(Color.White, Offset(s * 0.44f, s * 0.67f), Offset(s * 0.73f, s * 0.36f), strokeWidth = w, cap = StrokeCap.Round)
    }
}
