package com.haraan.app.ui.matches.tabs

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.FanVoteCast
import com.haraan.app.data.MatchRepository
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.matches.CrexColors
import com.haraan.app.ui.matches.FanVote
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.matches.MvpPlayer
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val VoteAccent = Color(0xFF7C3AED)

/** How many players the card lists before "Show all". */
private const val COLLAPSED_ROWS = 5

/**
 * Fan vote — the people watching pick their own Player of the match.
 *
 * Sits under the official awards on a finished match's MVP tab. Everyone sees the tally;
 * signed-in accounts can vote (and change their vote) while voting is open. The server is
 * the judge of every rule (window, sign-in, no voting for yourself): the card sends the
 * pick and shows whatever tally comes back, so it never claims a vote that didn't land.
 *
 * Candidates are everyone on the MVP list, ordered by votes and then by impact, so the
 * card is useful before the first vote is cast.
 */
@Composable
fun FanVoteCard(
    state: MatchUiState,
    matchId: String,
    officialPotm: MvpPlayer,
    modifier: Modifier = Modifier,
) {
    val initial = state.fanVote ?: return
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    // Seeded from the match payload; replaced with the server's answer after each vote.
    var vote by remember(initial) { mutableStateOf(initial) }
    var sending by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }

    val candidates = remember(vote, state.mvp) {
        val order = state.mvp.withIndex().associate { it.value.name.lowercase() to it.index }
        state.mvp.sortedWith(
            compareByDescending<MvpPlayer> { vote.votesFor(it.name) }
                .thenBy { order[it.name.lowercase()] ?: Int.MAX_VALUE }
        )
    }
    val shown = if (expanded) candidates else candidates.take(COLLAPSED_ROWS)
    val topVotes = vote.results.maxOfOrNull { it.votes } ?: 0
    val fansPick = vote.results.firstOrNull()?.takeIf { it.votes > 0 && vote.results.getOrNull(1)?.votes != it.votes }

    fun cast(p: MvpPlayer) {
        if (!vote.open || sending != null) return
        if (p.name.equals(vote.mine, ignoreCase = true)) return
        if (!vote.canVote) {
            Toast.makeText(ctx, "Sign in to vote", Toast.LENGTH_SHORT).show()
            return
        }
        val token = TokenStore.getSignedInToken(ctx)
        if (token == null) {
            Toast.makeText(ctx, "Sign in to vote", Toast.LENGTH_SHORT).show()
            return
        }
        sending = p.name
        scope.launch {
            when (val r = MatchRepository().castFanVote(matchId, p.name, token)) {
                is FanVoteCast.Ok -> {
                    FanVote.parse(r.fanVote)?.let { vote = it }
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
                }
                is FanVoteCast.Failed -> Toast.makeText(ctx, r.message, Toast.LENGTH_SHORT).show()
            }
            sending = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFE6E8EB), RoundedCornerShape(18.dp))
            .animateContentSize()
            .padding(16.dp),
    ) {
        // ── Header: what this is, and whether it's still open ──
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(VoteAccent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.HowToVote, contentDescription = null, tint = VoteAccent, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (vote.open) "Who was your Player of the match?" else "The fans' Player of the match",
                    color = CrexColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                )
                Text(statusLine(vote), color = CrexColors.TextMuted, fontSize = 12.sp)
            }
        }

        // ── Fans vs official, once there's a clear fans' pick ──
        if (fansPick != null) {
            Spacer(Modifier.height(10.dp))
            val agrees = fansPick.name.equals(officialPotm.name, ignoreCase = true)
            Text(
                if (agrees) "The fans agree: ${fansPick.name}"
                else "Fans' pick: ${fansPick.name} · Official: ${officialPotm.name}",
                color = VoteAccent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(12.dp))
        shown.forEach { p ->
            VoteRow(
                state = state,
                player = p,
                votes = vote.votesFor(p.name),
                total = vote.total,
                leading = topVotes > 0 && vote.votesFor(p.name) == topVotes,
                mine = p.name.equals(vote.mine, ignoreCase = true),
                sending = sending == p.name,
                clickable = vote.open,
                onClick = { cast(p) },
            )
        }

        if (candidates.size > COLLAPSED_ROWS) {
            Text(
                if (expanded) "Show fewer" else "Show all ${candidates.size} players",
                color = CrexColors.AccentBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
            )
        }

        if (vote.open && !vote.canVote) {
            Spacer(Modifier.height(6.dp))
            Text("Sign in to cast your vote.", color = CrexColors.TextMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun VoteRow(
    state: MatchUiState,
    player: MvpPlayer,
    votes: Int,
    total: Int,
    leading: Boolean,
    mine: Boolean,
    sending: Boolean,
    clickable: Boolean,
    onClick: () -> Unit,
) {
    val share = if (total > 0) votes.toFloat() / total else 0f
    val bar by animateFloatAsState(share, label = "fanVoteBar")
    val accent = if (player.team == 2) state.team2Color else state.team1Color
    val rowShape = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(rowShape)
            .background(if (mine) VoteAccent.copy(alpha = 0.06f) else Color(0xFFF7F8FA))
            .border(1.dp, if (mine) VoteAccent.copy(alpha = 0.45f) else Color.Transparent, rowShape)
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        // The vote share, drawn behind the row.
        Box(Modifier.matchParentSize()) {
            if (bar > 0f) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(bar.coerceIn(0f, 1f))
                        .background((if (leading) VoteAccent else accent).copy(alpha = 0.10f))
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerFace(name = player.name, photoUrl = player.photoUrl, accent = accent, size = 32.dp, playerId = player.playerId)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    player.name, color = CrexColors.TextPrimary, fontSize = 14.sp,
                    fontWeight = if (leading || mine) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    player.teamName.ifBlank { "Team ${player.team}" } + if (mine) " · Your vote" else "",
                    color = if (mine) VoteAccent else CrexColors.TextMuted, fontSize = 11.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            when {
                sending -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = VoteAccent)
                mine -> Icon(Icons.Outlined.CheckCircle, contentDescription = "Your vote", tint = VoteAccent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(min = 40.dp)) {
                Text(
                    if (total > 0) "${(share * 100).roundToInt()}%" else "–",
                    color = CrexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    if (votes == 1) "1 vote" else "$votes votes",
                    color = CrexColors.TextMuted, fontSize = 10.5.sp,
                )
            }
        }
    }
}

/** "128 votes · closes in 31h" while open; "Final · 128 votes" once closed. */
private fun statusLine(v: FanVote): String {
    val votes = if (v.total == 1) "1 vote" else "${v.total} votes"
    if (!v.open) return "Voting closed · $votes"
    val left = v.closesAtMillis - System.currentTimeMillis()
    val closes = when {
        v.closesAtMillis <= 0L -> null
        left <= 0L -> "closing now"
        left < 3_600_000L -> "closes in ${(left / 60_000L).coerceAtLeast(1)}m"
        left < 48 * 3_600_000L -> "closes in ${left / 3_600_000L}h"
        else -> "closes in ${left / 86_400_000L}d"
    }
    val tail = if (v.mine.isBlank()) "tap a player to vote" else "tap another to change"
    return listOfNotNull(votes, closes, tail).joinToString(" · ")
}
