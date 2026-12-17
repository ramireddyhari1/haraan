package com.haraan.app.stream

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.TokenStore
import com.haraan.app.theme.Poppins
import kotlinx.coroutines.launch

private val Ink = Color(0xFF0F172A)
private val Muted = Color(0xFF64748B)
private val YtRed = Color(0xFFE11D2E)
private val Line = Color(0xFFE2E8F0)

/**
 * "Go live on YouTube" for the match's scorer. Walks the three states a channel can be in —
 * not connected, connected but live not turned on yet, ready — and opens the streaming camera
 * when it is ready. The video goes to the scorer's OWN channel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoLiveSheet(matchId: String, matchTitle: String, isPrivate: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var channel by remember { mutableStateOf<YouTubeLiveApi.Channel?>(null) }
    var loading by remember { mutableStateOf(true) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // The server said this plan can't stream (a plan changed since the sheet opened, say).
    var heroLocked by remember { mutableStateOf(false) }

    suspend fun apply(res: YouTubeLiveApi.Result<YouTubeLiveApi.Channel>) {
        when (res) {
            is YouTubeLiveApi.Result.Ok -> { channel = res.value; error = null }
            is YouTubeLiveApi.Result.No ->
                if (res.refused.code == "upgrade_required") heroLocked = true else error = res.refused.message
        }
    }

    LaunchedEffect(Unit) {
        val token = TokenStore.getSignedInToken(ctx)
        if (token == null) error = "Sign in to go live." else apply(YouTubeLiveApi.state(token))
        loading = false
    }

    val connect = rememberYouTubeConnect { outcome ->
        when (outcome) {
            is YouTubeConnect.Outcome.Code -> scope.launch {
                val token = TokenStore.getSignedInToken(ctx) ?: return@launch
                working = true
                apply(YouTubeLiveApi.connect(token, outcome.authCode))
                working = false
            }
            YouTubeConnect.Outcome.Cancelled -> working = false
            is YouTubeConnect.Outcome.Failed -> { working = false; error = outcome.message }
        }
    }

    fun openCamera(c: YouTubeLiveApi.Channel) {
        ctx.startActivity(LiveStreamActivity.intent(ctx, matchId, matchTitle, c.title))
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp).padding(bottom = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayMark()
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Go live on YouTube", style = st(19, FontWeight.SemiBold))
                    Text(matchTitle, style = st(13, color = Muted), maxLines = 1)
                }
            }
            Spacer(Modifier.height(16.dp))

            val c = channel
            when {
                loading -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = YtRed, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
                LiveStreamEngine.isStreaming(matchId) -> {
                    Body("This phone is streaming this match right now.")
                    Primary("Open stream controls") {
                        ctx.startActivity(LiveStreamActivity.intent(ctx, matchId, matchTitle, c?.title.orEmpty()))
                        onDismiss()
                    }
                }
                c == null -> {
                    Body(error ?: "Couldn’t load your YouTube connection.")
                }
                !c.available -> Body("YouTube Live isn’t available right now. Try again later.")
                heroLocked || !c.allowed -> HeroLocked(onDismiss)
                !c.connected -> {
                    Body(
                        if (c.needsReconnect) "Haraan lost access to ${c.title.ifBlank { "your channel" }}. Connect it again to stream."
                        else "Stream this match to your own YouTube channel, straight from this phone. Everyone on the match page watches it right there."
                    )
                    Steps()
                    Primary(if (c.needsReconnect) "Reconnect YouTube" else "Connect YouTube", busy = working) {
                        error = null
                        working = true
                        connect()
                    }
                }
                c.liveEnabled == false -> {
                    ChannelRow(c) { scope.launch { disconnect(ctx)?.let { apply(it) } } }
                    Body("Live streaming isn’t turned on for this channel yet. Open YouTube → Create → Go live once (or youtube.com/features). New channels then wait 24 hours before the first stream.")
                    Primary("I’ve turned it on", busy = working) {
                        scope.launch {
                            val token = TokenStore.getSignedInToken(ctx) ?: return@launch
                            working = true
                            apply(YouTubeLiveApi.check(token))
                            working = false
                            if (channel?.liveEnabled == false) error = "YouTube still says live is off for this channel."
                        }
                    }
                    Secondary("Open YouTube settings") {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/features"))) }
                    }
                }
                else -> {
                    ChannelRow(c) { scope.launch { disconnect(ctx)?.let { apply(it) } } }
                    Body(
                        (if (isPrivate) "Private match: the video will be unlisted, so only people with the link can find it. "
                        else "The video goes public on your channel and plays on this match page. ") +
                            "Put the phone on a stand facing the pitch, sideways, and keep it charging if you can."
                    )
                    Primary("Open the camera") { openCamera(c) }
                }
            }

            error?.takeIf { channel != null || !loading }?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, style = st(13, FontWeight.Medium, YtRed))
            }
        }
    }
}

/** A Free or Pro scorer: what YouTube Live is, and the way to it. */
@Composable
private fun HeroLocked(onDismiss: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFFFF7ED)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Outlined.Lock, contentDescription = null,
            tint = Color(0xFFC2410C), modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text("Part of Hero", style = st(12, FontWeight.SemiBold, Color(0xFFC2410C)))
    }
    Spacer(Modifier.height(12.dp))
    Body("Stream your match live to your own YouTube channel, straight from your phone. Watching is free for everyone.")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Perk("Live on your channel, in 720p")
        Perk("Plays right on the Haraan match page")
        Perk("Keeps streaming when the screen locks")
    }
    Spacer(Modifier.height(18.dp))
    Primary("See Hero") {
        onDismiss()
        com.haraan.app.data.membership.MembershipNav.open("hero")
    }
}

@Composable
private fun Perk(line: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Outlined.Check, contentDescription = null,
            tint = Color(0xFF16A34A), modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(line, style = st(14))
    }
}

private suspend fun disconnect(ctx: android.content.Context): YouTubeLiveApi.Result<YouTubeLiveApi.Channel>? {
    val token = TokenStore.getSignedInToken(ctx) ?: return null
    return YouTubeLiveApi.disconnect(token)
}

@Composable
private fun PlayMark() {
    Box(Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(YtRed), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(16.dp)) {
            val p = androidx.compose.ui.graphics.Path().apply {
                moveTo(size.width * 0.15f, 0f)
                lineTo(size.width, size.height / 2f)
                lineTo(size.width * 0.15f, size.height)
                close()
            }
            drawPath(p, Color.White)
        }
    }
}

@Composable
private fun Steps() {
    Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Step("1", "Pick the Google account that owns your channel")
        Step("2", "Allow Haraan to manage your YouTube live streams")
        Step("3", "Open the camera and press Go live")
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Step(n: String, line: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFFF1F5F9)), contentAlignment = Alignment.Center) {
            Text(n, style = st(12, FontWeight.SemiBold))
        }
        Spacer(Modifier.width(10.dp))
        Text(line, style = st(14))
    }
}

@Composable
private fun ChannelRow(c: YouTubeLiveApi.Channel, onDisconnect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFF8FAFC)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Your channel", style = st(12, color = Muted))
            Text(c.title.ifBlank { "YouTube channel" }, style = st(15, FontWeight.SemiBold), maxLines = 1)
        }
        Text(
            "Disconnect", style = st(13, FontWeight.Medium, Muted),
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onDisconnect).padding(8.dp),
        )
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun Body(text: String) {
    Text(text, style = st(14, color = Color(0xFF334155), lineHeight = 21))
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun Primary(label: String, busy: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(12.dp)).background(YtRed)
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        else Text(label, style = st(15, FontWeight.SemiBold, Color.White))
    }
}

@Composable
private fun Secondary(label: String, onClick: () -> Unit) {
    Spacer(Modifier.height(8.dp))
    Box(
        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = st(14, FontWeight.Medium, Ink))
    }
}

private fun st(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = Ink, lineHeight: Int? = null) = TextStyle(
    fontFamily = Poppins,
    fontSize = size.sp,
    fontWeight = weight,
    color = color,
    lineHeight = lineHeight?.sp ?: TextStyle.Default.lineHeight,
)
