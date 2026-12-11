package com.haraan.app.ui.matches.tabs

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.DirectMessageRepository
import com.haraan.app.data.SharedCard
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.matches.MvpPlayer
import kotlinx.coroutines.launch

private val Teal = Color(0xFF0F8A7E)
private val TealWash = Color(0xFFDDF1EE)
private val Ink = Color(0xFF14161A)

/** Who can actually receive a message: a real account that isn't the viewer themselves. */
internal fun MvpPlayer.canBeMessaged(): Boolean = playerId.isNotBlank() && (canFollow || isFollowing)

/** Whether to show the button at all — hidden only on the viewer's own card. */
internal fun MvpPlayer.showCongratulate(): Boolean = playerId.isBlank() || canFollow || isFollowing

/**
 * The full-width "Congratulate" pill under an award. A defeated side's best gets "Show respect"
 * instead — congratulating someone on losing reads wrong.
 */
@Composable
internal fun CongratulateButton(
    label: String,
    sent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(if (sent) Color.White else TealWash)
            .border(1.5.dp, Teal, RoundedCornerShape(23.dp))
            .clickable(enabled = !sent) {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (sent) Icons.Outlined.Check else Icons.Outlined.ChatBubbleOutline,
            contentDescription = null,
            tint = if (sent) Teal else Ink,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            if (sent) "Sent" else label,
            color = if (sent) Teal else Ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * Pick a line (or write one) and it goes to the player as a direct message, with this match
 * attached as a card so they can open it from the chat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CongratulateSheet(
    state: MatchUiState,
    matchId: String,
    award: String,
    p: MvpPlayer,
    onSent: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sending by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }

    val first = p.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty().ifBlank { p.name }
    val inDefeat = award == "Lone Warrior"
    val lines = buildList {
        if (inDefeat) add("Fought hard today, $first. Respect.") else add("Well played, $first!")
        val batLed = p.didBat && (p.batPoints >= p.bowlPoints || !p.didBowl)
        if (batLed) add("What a knock — ${p.runs} off ${p.ballsFaced}!")
        else if (p.didBowl) add("What a spell — ${p.bowlLine}!")
        when (award) {
            "Player of the match" -> add("Well deserved Player of the match!")
            "Best batter" -> add("Best batter of the match. Take a bow!")
            "Best bowler" -> add("Best bowler of the match. Brilliant!")
            "Lone Warrior" -> add("Kept your side in it on your own. Top effort.")
            else -> add("Great game today!")
        }
    }

    fun send(body: String) {
        if (sending || body.isBlank()) return
        sending = true
        scope.launch {
            val token = TokenStore.getSignedInToken(ctx)
            if (token == null) {
                Toast.makeText(ctx, "Sign in to send a message", Toast.LENGTH_SHORT).show()
                sending = false
                return@launch
            }
            val repo = DirectMessageRepository()
            when (val open = repo.openWith(token, p.playerId)) {
                is DirectMessageRepository.OpenChatResult.Ready -> {
                    val title = "${state.team1FullName.ifBlank { state.team1 }} vs ${state.team2FullName.ifBlank { state.team2 }}"
                    val card = if (matchId.isNotBlank()) SharedCard(type = "match", id = matchId, available = true, title = title) else null
                    val ok = repo.send(token, open.conversationId, body.trim(), share = card)
                        ?: repo.send(token, open.conversationId, body.trim())
                    if (ok != null) {
                        Toast.makeText(ctx, "Sent to ${p.name}", Toast.LENGTH_SHORT).show()
                        onSent()
                        onDismiss()
                    } else {
                        Toast.makeText(ctx, "Couldn't send — try again", Toast.LENGTH_SHORT).show()
                    }
                }
                DirectMessageRepository.OpenChatResult.NotAllowed ->
                    Toast.makeText(ctx, "You can message ${p.name} once you follow each other", Toast.LENGTH_LONG).show()
                DirectMessageRepository.OpenChatResult.Failed ->
                    Toast.makeText(ctx, "Couldn't reach the server — try again", Toast.LENGTH_SHORT).show()
            }
            sending = false
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            Text(
                if (inDefeat) "Show respect to ${p.name}" else "Congratulate ${p.name}",
                color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Goes to them as a message, with this match attached.",
                color = Color(0xFF6B7280), fontSize = 12.5.sp,
            )
            Spacer(Modifier.height(16.dp))
            lines.forEach { line ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, Color(0xFFE3E5E8), RoundedCornerShape(14.dp))
                        .clickable(enabled = !sending) { send(line) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(line, color = Ink, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                    Text("Send", color = Teal, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = custom,
                    onValueChange = { if (it.length <= 300) custom = it },
                    placeholder = { Text("Write your own…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Teal, unfocusedBorderColor = Color(0xFFE3E5E8),
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .height(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (custom.isBlank() || sending) Color(0xFFBFC8D2) else Teal)
                        .clickable(enabled = custom.isNotBlank() && !sending) { send(custom) }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (sending) "Sending…" else "Send", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
