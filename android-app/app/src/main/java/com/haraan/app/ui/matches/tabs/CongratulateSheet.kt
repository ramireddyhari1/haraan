package com.haraan.app.ui.matches.tabs

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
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

private const val MaxLen = 280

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
    /** potm / bat / bowl / warrior, "ms-{stat}-{mark}" or "bd-{badge}" — the card's key. */
    awardKey: String,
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
                    // The award card; a server that doesn't know it yet gets the match card.
                    val awardCard = if (matchId.isNotBlank() && awardKey.isNotBlank()) {
                        SharedCard(type = "award", id = "$matchId:${p.playerId}:$awardKey", available = true, title = award)
                    } else null
                    val card = if (matchId.isNotBlank()) SharedCard(type = "match", id = matchId, available = true, title = title) else null
                    val ok = awardCard?.let { repo.send(token, open.conversationId, body.trim(), share = it) }
                        ?: repo.send(token, open.conversationId, body.trim(), share = card)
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
    val kind = when {
        awardKey.startsWith("ms-") -> "milestone"
        awardKey.startsWith("bd-") -> "badge"
        else -> awardKey
    }
    val (accentLight, _) = com.haraan.app.ui.social.awardColors(kind)
    // The figures the server will put on the card, worked out the same way.
    val cardFigures = listOfNotNull(
        "${p.runs} (${p.ballsFaced})".takeIf { p.didBat },
        "${p.wickets}/${p.runsConceded}".takeIf { p.didBowl },
    ).let { if (kind == "bowl") it.reversed() else it }.joinToString("  ·  ")
    val cardNote = listOfNotNull(
        "${state.team1FullName.ifBlank { state.team1 }} vs ${state.team2FullName.ifBlank { state.team2 }}",
        state.resultLabel.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFFF4F5F7),
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
        ) {
            // Title strip in white, like a chat header: who it goes to.
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Box(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFD5D9DF))) }
                    Text(
                        if (inDefeat) "Show respect to $first" else "Congratulate $first",
                        color = Ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Lands in their chat with this card attached",
                        color = Color(0xFF6B7280), fontSize = 13.sp,
                    )
                }
            }

            // The conversation as they will see it: the card, then your words under it.
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.End,
            ) {
                com.haraan.app.ui.social.AwardCard(
                    kind = kind,
                    title = award,
                    name = p.name,
                    photo = p.photoUrl.ifBlank { null },
                    figures = cardFigures,
                    note = cardNote,
                    modifier = Modifier
                        .width(264.dp)
                        .shadow(10.dp, RoundedCornerShape(16.dp), ambientColor = accentLight.copy(alpha = 0.35f), spotColor = accentLight.copy(alpha = 0.35f)),
                )
                Spacer(Modifier.height(8.dp))
                // Your message — an outgoing bubble you type straight into.
                Column(
                    Modifier
                        .widthIn(min = 160.dp, max = 300.dp)
                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp))
                        .background(Teal)
                        .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 6.dp),
                ) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = text,
                        onValueChange = { if (it.length <= MaxLen) text = it },
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.5.sp, lineHeight = 21.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                        decorationBox = { inner ->
                            if (text.isEmpty()) Text("Write a message…", color = Color.White.copy(alpha = 0.6f), fontSize = 15.5.sp)
                            inner()
                        },
                    )
                    Text(
                        "${text.length}/$MaxLen",
                        color = Color.White.copy(alpha = 0.6f), fontSize = 10.5.sp,
                        modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                    )
                }
            }

            // Quick lines — tap one to put it in the bubble.
            Text(
                "QUICK LINES",
                color = Color(0xFF8A9099), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                modifier = Modifier.padding(start = 20.dp, bottom = 8.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                lines.forEach { line ->
                    val on = text == line
                    Text(
                        line,
                        color = if (on) Teal else Color(0xFF3A3F47),
                        fontSize = 13.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (on) TealWash else Color.White)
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
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp)
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(if (ready) Teal else Color(0xFFBFC8D2))
                    .clickable(enabled = ready) { send(text) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (sending) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        androidx.compose.material.icons.Icons.AutoMirrored.Outlined.Send,
                        contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (sending) "Sending…" else "Send to $first",
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
