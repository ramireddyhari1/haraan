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
 * Squads — both teams, one player per row. A player with a Haraan account opens their
 * profile on tap; a free-hand name (a guest) has no profile to open, so its row is plain
 * and says so rather than looking tappable and doing nothing.
 */
@Composable
fun SquadsTab(state: MatchUiState, onOpenPlayer: (SquadMember) -> Unit) {
    // Captain first, then vice-captain, then the order the team was picked in.
    fun order(l: List<SquadMember>) = l.sortedBy { if (it.isCaptain) 0 else if (it.isViceCaptain) 1 else 2 }
    val home = order(state.homeSquad)
    val away = order(state.awaySquad)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CrexColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 14.dp),
    ) {
        if (home.isEmpty() && away.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                Text("Squads aren't added for this match yet.", color = CrexColors.TextMuted, fontSize = 13.sp)
            }
        } else {
            // Both teams side by side: home down the left, away down the right, mirrored,
            // so the two XIs read against each other the way a team sheet does.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CrexColors.Surface)
                    .border(1.dp, CrexColors.Border, RoundedCornerShape(16.dp)),
            ) {
                Row(
                    Modifier.fillMaxWidth().background(CrexColors.AccentBlue.copy(alpha = 0.06f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TeamHead(state.team1FullName.ifBlank { state.team1 }, home.size, end = false, Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    TeamHead(state.team2FullName.ifBlank { state.team2 }, away.size, end = true, Modifier.weight(1f))
                }
                val rows = maxOf(home.size, away.size)
                for (i in 0 until rows) {
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(CrexColors.Border))
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { home.getOrNull(i)?.let { SquadCell(it, end = false, onOpenPlayer) } }
                        Box(Modifier.width(1.dp).fillMaxHeight().background(CrexColors.Border))
                        Box(Modifier.weight(1f)) { away.getOrNull(i)?.let { SquadCell(it, end = true, onOpenPlayer) } }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Tap a player to open their profile.",
                color = CrexColors.TextMuted, fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
        }
        Spacer(Modifier.height(80.dp))
    }
}

/** A real account: has an id and is not a guest entry. Only these have a profile to open. */
internal fun SquadMember.hasProfile(): Boolean = id.isNotBlank() && !isGuest

@Composable
private fun TeamHead(name: String, count: Int, end: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        Text(
            name.uppercase(), color = CrexColors.TextPrimary, fontSize = 12.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text("$count players", color = CrexColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

/** One player; the right-hand team is mirrored so both columns face the middle. */
@Composable
private fun SquadCell(m: SquadMember, end: Boolean, onOpenPlayer: (SquadMember) -> Unit) {
    val opens = m.hasProfile()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (opens) Modifier.clickable { onOpenPlayer(m) } else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (end) Arrangement.End else Arrangement.Start,
    ) {
        if (!end) { SquadAvatar(m, 36.dp); Spacer(Modifier.width(8.dp)) }
        Column(Modifier.weight(1f, fill = false), horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (end) RoleChips(m, leading = true)
                Text(
                    m.name.ifBlank { "Player" }, color = CrexColors.TextPrimary, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (m.isVerified) { Spacer(Modifier.width(3.dp)); BlueTick(12.dp) }
                if (!end) RoleChips(m, leading = false)
            }
            val sub = when {
                !opens -> "Guest"
                !m.username.isNullOrBlank() -> "@${m.username}"
                else -> m.id
            }
            Text(sub, color = if (opens) CrexColors.AccentBlue else CrexColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (end) { Spacer(Modifier.width(8.dp)); SquadAvatar(m, 36.dp) }
    }
}

@Composable
private fun RoleChips(m: SquadMember, leading: Boolean) {
    val label = when { m.isCaptain -> "C"; m.isViceCaptain -> "VC"; else -> return }
    if (!leading) Spacer(Modifier.width(4.dp))
    RoleChip(label)
    if (leading) Spacer(Modifier.width(4.dp))
}

@Composable
private fun SquadAvatar(m: SquadMember, size: Dp) {
    val framed = Modifier.size(size).memberFrame(memberTierOf(m.name, m.id)).clip(CircleShape)
    if (m.avatar.isNotBlank()) {
        coil.compose.AsyncImage(
            model = m.avatar,
            contentDescription = m.name,
            contentScale = ContentScale.Crop,
            modifier = framed.background(Color(0xFFE9EDF3)),
        )
    } else {
        Box(framed.background(Color(0xFFE9EEF7)), contentAlignment = Alignment.Center) {
            Text(
                m.name.trim().split(Regex("\\s+")).take(2)
                    .mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "?" },
                color = Color(0xFF3B4A63), fontSize = (size.value / 2.9f).sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun RoleChip(label: String) {
    Box(
        Modifier.clip(RoundedCornerShape(5.dp)).background(CrexColors.AccentBlue.copy(alpha = 0.12f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(label, color = CrexColors.AccentBlue, fontSize = 9.sp, fontWeight = FontWeight.Bold)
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
