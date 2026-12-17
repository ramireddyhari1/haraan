package com.haraan.app.ui.matches.tabs

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.FanVoteCast
import com.haraan.app.data.MatchRepository
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.matches.CrexColors
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.matches.WinPoll
import kotlinx.coroutines.launch

private val PollBlue = Color(0xFF1D5FA8)
private val PollEdge = Color(0xFFB9CCE6)
private val PollFillMine = Color(0xFFDCE8F7)
private val PollFillOther = Color(0xFFEDEFF2)

/**
 * "Who will win?" — two team buttons, as CREX has it. Tapping one casts the viewer's single
 * vote; from then on (and for everyone once the match is over) each button becomes a bar
 * filled to that team's share, with the percentage. Nothing is shown when the poll is
 * switched off, or when it closed without a single vote.
 */
@Composable
fun WinPollCard(state: MatchUiState, matchId: String) {
    var poll by remember(state.winPoll) { mutableStateOf(state.winPoll) }
    val p = poll ?: return
    if (!p.open && p.total == 0) return

    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }

    fun vote(side: String) {
        if (sending || p.mine != null || !p.open) return
        val token = if (p.canVote) TokenStore.getSignedInToken(ctx) else null
        if (token == null) {
            android.widget.Toast.makeText(ctx, "Sign in to vote", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        sending = true
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        // Show the pick at once; the server's answer replaces it with the real split.
        poll = p.copy(
            mine = side,
            home = p.home + if (side == "home") 1 else 0,
            away = p.away + if (side == "away") 1 else 0,
        )
        scope.launch {
            when (val r = MatchRepository().castWinVote(matchId, side, token)) {
                is FanVoteCast.Ok -> WinPoll.parse(r.fanVote)?.let { poll = it }
                is FanVoteCast.Failed -> {
                    poll = p
                    android.widget.Toast.makeText(ctx, r.message, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            sending = false
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CrexColors.Surface)
            .border(1.dp, CrexColors.Border, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Who will win?", color = CrexColors.TextPrimary, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
            )
            val note = when {
                !p.open -> "Voting closed · ${p.total} votes"
                p.total > 0 -> "Total votes: ${"%,d".format(p.total)}"
                else -> ""
            }
            if (note.isNotEmpty()) Text(note, color = CrexColors.TextMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PollSide(state.team1.ifBlank { "Team 1" }, "home", p, Modifier.weight(1f)) { vote("home") }
            PollSide(state.team2.ifBlank { "Team 2" }, "away", p, Modifier.weight(1f)) { vote("away") }
        }
    }
}

@Composable
private fun PollSide(name: String, side: String, p: WinPoll, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val votes = if (side == "home") p.home else p.away
    val share = if (p.total > 0) votes.toFloat() / p.total else 0f
    val mine = p.mine == side
    val fill by animateFloatAsState(if (p.showSplit) share else 0f, tween(600), label = "poll")

    Box(
        modifier
            .height(46.dp)
            .clip(shape)
            .background(Color(0xFFF2F4F7))
            .border(if (mine) 1.5.dp else 1.dp, if (mine || !p.showSplit) PollEdge else CrexColors.Border, shape)
            .clickable(enabled = p.open && p.mine == null) { onClick() },
        contentAlignment = Alignment.CenterStart
    ) {
        if (p.showSplit) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fill.coerceIn(0f, 1f))
                    .background(if (mine) PollFillMine else PollFillOther)
            )
            Row(
                Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    name, color = if (mine) PollBlue else CrexColors.TextPrimary, fontSize = 15.sp,
                    fontWeight = if (mine) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Text(
                    "${(share * 100).toInt()}%", color = if (mine) PollBlue else CrexColors.TextSecondary,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        } else {
            Text(
                name, color = PollBlue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 10.dp)
            )
        }
    }
}
