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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
 * Congratulate: opens the chat with the player, full screen over the match, the way a
 * messenger opens a share — the award card already attached in the message box and a line
 * written under it. The sender can change the words or take the card off, then sends from
 * the chat itself; Back returns to the MVP tab.
 */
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
    /** Ready-made lines (milestones bring theirs); the first goes in the box. */
    suggested: List<String>? = null,
) {
    val ctx = LocalContext.current
    val repo = remember { DirectMessageRepository() }
    var conversationId by remember { mutableStateOf<Long?>(null) }

    val first = p.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty().ifBlank { p.name }
    val line = suggested?.firstOrNull { it.isNotBlank() } ?: when (award) {
        "Lone Warrior" -> "Fought hard today, $first. Respect."
        "Player of the match" -> "Take a bow, $first! Well deserved Player of the match."
        "Best batter" -> "What a knock, $first! Best batter of the match."
        "Best bowler" -> "What a spell, $first! Best bowler of the match."
        else -> "Well played, $first!"
    }

    // The card as the server will build it, so the box shows exactly what arrives.
    val kind = when {
        awardKey.startsWith("ms-") -> "milestone"
        awardKey.startsWith("bd-") -> "badge"
        else -> awardKey
    }
    val figures = listOfNotNull(
        "${p.runs} (${p.ballsFaced})".takeIf { p.didBat },
        "${p.wickets}/${p.runsConceded}".takeIf { p.didBowl },
    ).let { if (kind == "bowl") it.reversed() else it }.joinToString("  ·  ")
    val matchTitle = "${state.team1FullName.ifBlank { state.team1 }} vs ${state.team2FullName.ifBlank { state.team2 }}"
    val card = when {
        matchId.isBlank() -> null
        awardKey.isNotBlank() && p.playerId.isNotBlank() -> SharedCard(
            type = "award", id = "$matchId:${p.playerId}:$awardKey", available = true,
            title = award, subtitle = p.name, image = p.photoUrl.ifBlank { null },
            line = figures, badge = kind,
            note = listOfNotNull(matchTitle, state.resultLabel.takeIf { it.isNotBlank() }).joinToString(" · "),
            sport = "cricket",
        )
        else -> SharedCard(type = "match", id = matchId, available = true, title = matchTitle)
    }

    // Open (or find) the conversation first; only then is there a chat to show.
    LaunchedEffect(p.playerId) {
        val token = TokenStore.getSignedInToken(ctx)
        if (token == null) {
            Toast.makeText(ctx, "Sign in to send a message", Toast.LENGTH_SHORT).show()
            onDismiss(); return@LaunchedEffect
        }
        when (val open = repo.openWith(token, p.playerId)) {
            is DirectMessageRepository.OpenChatResult.Ready -> conversationId = open.conversationId
            DirectMessageRepository.OpenChatResult.NotAllowed -> {
                Toast.makeText(ctx, "You can message ${p.name} once you follow each other", Toast.LENGTH_LONG).show()
                onDismiss()
            }
            DirectMessageRepository.OpenChatResult.Failed -> {
                Toast.makeText(ctx, "Couldn't reach the server — try again", Toast.LENGTH_SHORT).show()
                onDismiss()
            }
        }
    }

    val convId = conversationId ?: return
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // Dark status-bar icons: the chat is white edge to edge.
        val dialogView = LocalView.current
        LaunchedEffect(Unit) {
            (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
                androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).apply {
                    isAppearanceLightStatusBars = true
                    isAppearanceLightNavigationBars = true
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Color.White)) {
            var sent by remember { mutableStateOf(false) }
            com.haraan.app.ui.social.ChatThreadScreen(
                title = p.name,
                avatar = p.photoUrl.ifBlank { null },
                draftText = line,
                draftShare = card,
                conversationId = convId,
                load = { sinceId ->
                    val token = TokenStore.getSignedInToken(ctx)
                    if (token == null) emptyList() else repo.page(token, convId, sinceId).messages
                },
                loadPage = { beforeId ->
                    val token = TokenStore.getSignedInToken(ctx)
                    if (token == null) DirectMessageRepository.ThreadPage(emptyList(), ok = false)
                    else repo.page(token, convId, beforeId = beforeId, limit = 50)
                },
                send = { body, replyToId, share ->
                    val token = TokenStore.getSignedInToken(ctx)
                    if (token == null) null else {
                        // An older server doesn't know award cards: the match card goes instead.
                        val msg = repo.send(token, convId, body, replyToId, share)
                            ?: if (share?.type == "award") repo.send(
                                token, convId, body, replyToId,
                                SharedCard(type = "match", id = matchId, available = true, title = matchTitle),
                            ) else null
                        if (msg != null && share != null && !sent) { sent = true; onSent() }
                        msg
                    }
                },
                refreshCard = { c ->
                    val token = TokenStore.getSignedInToken(ctx)
                    if (token == null) null else repo.shareCard(token, c.type, c.id)
                },
                onClose = onDismiss,
            )
        }
    }
}
