package com.haraan.app.ui.matches.tabs

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.ui.draw.shadow
import kotlinx.coroutines.launch

// Haraan blue — every action in the app is this colour.
private val Teal = Color(0xFF2563EB)
private val TealWash = Color(0xFFEFF4FF)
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
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .then(
                if (sent) Modifier
                    .clip(shape)
                    .background(TealWash)
                else Modifier
                    .shadow(6.dp, shape, ambientColor = Teal, spotColor = Teal)
                    .clip(shape)
                    .background(Teal)
            )
            .clickable(enabled = !sent) {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = when {
            sent -> Icons.Outlined.Check
            label == "Show respect" -> Icons.Outlined.Handshake
            else -> Icons.Outlined.Celebration
        }
        Icon(
            icon,
            contentDescription = null,
            tint = if (sent) Teal else Color.White,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            if (sent) "Sent" else label,
            color = if (sent) Teal else Color.White,
            fontSize = 15.sp,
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
    /** Ready-made lines to offer instead of the award's own (milestones bring theirs). */
    suggested: List<String>? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sending by remember { mutableStateOf(false) }

    val first = p.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty().ifBlank { p.name }
    val inDefeat = award == "Lone Warrior"
    val lines = suggested?.takeIf { it.isNotEmpty() } ?: buildList {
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

    var text by remember { mutableStateOf(lines.first()) }
    val accent = if (p.team == 2) state.team2Color else state.team1Color
    val figures = listOfNotNull(
        p.bowlLine.takeIf { it.isNotBlank() && p.bowlPoints > p.batPoints },
        p.batLine.takeIf { it.isNotBlank() },
        p.bowlLine.takeIf { it.isNotBlank() && p.bowlPoints <= p.batPoints },
    ).firstOrNull()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color.White) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
        ) {
            // Who it's going to.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (p.photoUrl.isNotBlank()) {
                        coil.compose.AsyncImage(
                            model = p.photoUrl, contentDescription = p.name,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        Text(p.name.take(1).uppercase(), color = accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        p.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(award, figures).joinToString("  ·  "),
                        color = Color(0xFF6B7280), fontSize = 13.sp,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // What they'll receive: your words, and this match attached under them.
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp))
                    .background(Color(0xFFE6F4F1))
                    .padding(12.dp)
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = text,
                    onValueChange = { if (it.length <= 300) text = it },
                    textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontSize = 16.sp, lineHeight = 22.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Teal),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    decorationBox = { inner ->
                        if (text.isEmpty()) Text("Write a message…", color = Color(0xFF8A9099), fontSize = 16.sp)
                        inner()
                    },
                )
                if (matchId.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(3.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(Teal))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "${state.team1} vs ${state.team2}", color = Ink, fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            val sub = state.resultLabel.ifBlank { state.competition }
                            if (sub.isNotBlank()) Text(sub, color = Color(0xFF6B7280), fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Quick lines — tap one to put it in the message.
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                lines.forEach { line ->
                    val on = text == line
                    Text(
                        line,
                        color = if (on) Teal else Color(0xFF3A3F47),
                        fontSize = 13.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .border(1.dp, if (on) Teal else Color(0xFFE0E3E7), RoundedCornerShape(18.dp))
                            .clickable { text = line }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            val ready = text.isNotBlank() && !sending
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(if (ready) Teal else Color(0xFFBFC8D2))
                    .clickable(enabled = ready) { send(text) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    androidx.compose.material.icons.Icons.AutoMirrored.Outlined.Send,
                    contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (sending) "Sending…" else "Send to $first",
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
