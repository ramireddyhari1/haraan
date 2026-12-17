package com.haraan.app.stream

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.haraan.app.theme.Poppins
import kotlinx.coroutines.delay

/**
 * The streaming camera: frame the shot, press Go live, and the match goes to the scorer's
 * YouTube channel. Landscape only. Leaving this screen does NOT stop the stream — the
 * notification (and coming back here) is how it is ended.
 */
class LiveStreamActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val matchId = intent.getStringExtra(EXTRA_MATCH).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val channel = intent.getStringExtra(EXTRA_CHANNEL).orEmpty()
        setContent {
            LiveStreamScreen(matchId = matchId, title = title, channel = channel, onClose = { finish() })
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!isChangingConfigurations) LiveStreamEngine.detachPreview()
    }

    companion object {
        private const val EXTRA_MATCH = "matchId"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_CHANNEL = "channel"

        fun intent(context: Context, matchId: String, title: String, channel: String = ""): Intent =
            Intent(context, LiveStreamActivity::class.java)
                .putExtra(EXTRA_MATCH, matchId)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_CHANNEL, channel)
    }
}

private val Red = Color(0xFFE11D2E)
private val Amber = Color(0xFFF59E0B)
private val Scrim = Color(0xB3000000)
private val Panel = Color(0xF0111827)
private val Soft = Color(0xFFCBD5E1)

@Composable
private fun LiveStreamScreen(matchId: String, title: String, channel: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val state by LiveStreamEngine.state.collectAsState()
    val bitrate by LiveStreamEngine.bitrate.collectAsState()
    val muted by LiveStreamEngine.muted.collectAsState()

    val needed = buildList {
        add(Manifest.permission.CAMERA)
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }
    fun granted() = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).all {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }
    var hasPermissions by remember { mutableStateOf(granted()) }
    var asked by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        asked = true
        hasPermissions = granted()
    }
    LaunchedEffect(Unit) { if (!hasPermissions) ask.launch(needed.toTypedArray()) }

    // Already streaming a different match on this phone: don't hijack its camera.
    val otherMatch = LiveStreamEngine.isStreaming() && LiveStreamEngine.currentMatchId() != matchId
    val streaming = LiveStreamEngine.isStreaming(matchId) || state is LiveStreamEngine.State.Starting
    var confirmEnd by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    BackHandler {
        if (streaming) confirmLeave = true else onClose()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermissions && !otherMatch) {
            // Framed at the stream's own 16:9, so what the streamer sees is what YouTube gets.
            AndroidView(
                factory = { c ->
                    SurfaceView(c).also { view ->
                        view.holder.addCallback(object : android.view.SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: android.view.SurfaceHolder) = Unit
                            override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {
                                LiveStreamEngine.attachPreview(c, view, matchId, title)
                            }
                            override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
                                LiveStreamEngine.pausePreview()
                            }
                        })
                    }
                },
                modifier = Modifier.align(Alignment.Center).fillMaxHeight().aspectRatio(16f / 9f),
            )
        }

        // Top bar: back, status, title, phone health.
        Row(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back") { if (streaming) confirmLeave = true else onClose() }
            Spacer(Modifier.width(12.dp))
            StatusChip(state)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title.ifBlank { "Your match" }, style = text(15, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (channel.isNotBlank()) {
                    Text("To $channel on YouTube", style = text(12, color = Soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            PhoneHealthChip(streaming)
        }

        // Right rail: camera, mic, the one big button.
        if (hasPermissions && !otherMatch) {
            Column(
                Modifier.align(Alignment.CenterEnd).systemBarsPadding().padding(end = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                RoundIcon(Icons.Outlined.Cameraswitch, "Switch camera") { LiveStreamEngine.switchCamera() }
                RoundIcon(if (muted) Icons.Outlined.MicOff else Icons.Outlined.Mic, if (muted) "Turn mic on" else "Mute mic", tint = if (muted) Amber else Color.White) {
                    LiveStreamEngine.toggleMute()
                }
                MainButton(state = state, onGoLive = { LiveStreamEngine.goLive(ctx) }, onEnd = { confirmEnd = true })
            }
        }

        if (bitrate > 0 && streaming) {
            Text(
                "%.1f Mbps · 720p".format(bitrate / 1_000_000f),
                style = text(12, FontWeight.Medium, Soft),
                modifier = Modifier.align(Alignment.BottomStart).systemBarsPadding().padding(16.dp)
                    .background(Scrim, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }

        // Cards in the middle: why it can't start, or how it ended.
        when {
            !hasPermissions -> CenterCard(
                title = "Camera and microphone needed",
                body = "Haraan streams what this phone's camera sees and hears to your YouTube channel.",
                primary = if (asked) "Open settings" else "Allow",
                onPrimary = {
                    if (asked) {
                        ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                    } else {
                        ask.launch(needed.toTypedArray())
                    }
                },
                secondary = "Close", onSecondary = onClose,
            )
            otherMatch -> CenterCard(
                title = "Already live on another match",
                body = "This phone is streaming ${LiveStreamEngine.matchTitle.ifBlank { "another match" }}. End that stream first.",
                primary = "End that stream", onPrimary = { LiveStreamEngine.end() },
                secondary = "Close", onSecondary = onClose,
            )
            state is LiveStreamEngine.State.Starting || state is LiveStreamEngine.State.Connecting -> Busy(
                if (state is LiveStreamEngine.State.Starting) "Setting up your YouTube broadcast…" else "Connecting to YouTube…",
            )
            state is LiveStreamEngine.State.Failed -> {
                val f = state as LiveStreamEngine.State.Failed
                CenterCard(
                    title = "Couldn’t go live",
                    body = f.message,
                    primary = when (f.code) {
                        "live_not_enabled" -> "Turn on live"
                        "upgrade_required" -> "See Hero"
                        else -> "Try again"
                    },
                    onPrimary = {
                        LiveStreamEngine.acknowledge()
                        when (f.code) {
                            "upgrade_required" -> {
                                com.haraan.app.data.membership.MembershipNav.open("hero")
                                onClose()
                            }
                            "live_not_enabled" -> runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/features")))
                            }
                        }
                    },
                    secondary = "Close", onSecondary = { LiveStreamEngine.acknowledge(); onClose() },
                )
            }
            state is LiveStreamEngine.State.Ended -> {
                val e = state as LiveStreamEngine.State.Ended
                CenterCard(
                    title = "Stream ended",
                    body = e.message,
                    primary = if (e.watchUrl.isNotBlank()) "Watch on YouTube" else "Done",
                    onPrimary = {
                        if (e.watchUrl.isNotBlank()) runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.watchUrl))) }
                        LiveStreamEngine.acknowledge()
                        onClose()
                    },
                    secondary = if (e.watchUrl.isNotBlank()) "Done" else null,
                    onSecondary = { LiveStreamEngine.acknowledge(); onClose() },
                )
            }
        }

        if (confirmEnd) {
            AlertDialog(
                onDismissRequest = { confirmEnd = false },
                title = { Text("End the stream?") },
                text = { Text("Viewers on YouTube and Haraan stop seeing the match. The video stays on your channel.") },
                confirmButton = { TextButton(onClick = { confirmEnd = false; LiveStreamEngine.end() }) { Text("End stream", color = Red) } },
                dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Keep streaming") } },
            )
        }
        if (confirmLeave) {
            AlertDialog(
                onDismissRequest = { confirmLeave = false },
                title = { Text("You’re live") },
                text = { Text("Leave this screen and the stream keeps going, even with the screen off. End it from the notification or by coming back here.") },
                confirmButton = { TextButton(onClick = { confirmLeave = false; onClose() }) { Text("Keep streaming") } },
                dismissButton = { TextButton(onClick = { confirmLeave = false; LiveStreamEngine.end() }) { Text("End stream", color = Red) } },
            )
        }
    }
}

@Composable
private fun StatusChip(state: LiveStreamEngine.State) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state) {
        while (state is LiveStreamEngine.State.Live) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val (label, color) = when (state) {
        is LiveStreamEngine.State.Live -> "LIVE " + clock((now - state.sinceMs) / 1_000) to Red
        is LiveStreamEngine.State.Reconnecting -> "RECONNECTING" to Amber
        LiveStreamEngine.State.Starting, LiveStreamEngine.State.Connecting -> "STARTING" to Color(0xFF475569)
        else -> "NOT LIVE" to Color(0xFF334155)
    }
    Row(
        Modifier.background(color, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state is LiveStreamEngine.State.Live) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, style = text(12, FontWeight.Bold).copy(fontFeatureSettings = "tnum"))
    }
}

/** Battery and heat: a phone streaming in the sun for two hours is the usual way a stream dies. */
@Composable
private fun PhoneHealthChip(streaming: Boolean) {
    val ctx = LocalContext.current
    var level by remember { mutableIntStateOf(-1) }
    var charging by remember { mutableStateOf(false) }
    var tempC by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { b ->
                val l = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val s = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                level = if (l >= 0) l * 100 / s else -1
                val st = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
                tempC = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10
            }
            delay(30_000)
        }
    }
    val warning = when {
        tempC >= 43 -> "Phone is hot (${tempC}°C) · shade it"
        level in 0..15 && !charging -> "Battery $level% · plug in"
        else -> null
    }
    if (warning != null) {
        Text(
            warning, style = text(12, FontWeight.SemiBold, Color.Black),
            modifier = Modifier.background(Amber, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
        )
    } else if (level >= 0 && streaming) {
        Text("Battery $level%" + if (charging) " · charging" else "", style = text(12, color = Soft))
    }
}

@Composable
private fun MainButton(state: LiveStreamEngine.State, onGoLive: () -> Unit, onEnd: () -> Unit) {
    val live = state is LiveStreamEngine.State.Live || state is LiveStreamEngine.State.Reconnecting ||
        state == LiveStreamEngine.State.Connecting
    val busy = state == LiveStreamEngine.State.Starting
    Box(
        Modifier
            .size(76.dp)
            .border(3.dp, Color.White, CircleShape)
            .padding(6.dp)
            .clip(CircleShape)
            .background(if (live) Color.White else Red)
            .clickable(enabled = !busy) { if (live) onEnd() else onGoLive() },
        contentAlignment = Alignment.Center,
    ) {
        when {
            busy -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            live -> Box(Modifier.size(22.dp).background(Red, RoundedCornerShape(4.dp)))
            else -> Text("GO\nLIVE", style = text(13, FontWeight.Bold), textAlign = TextAlign.Center, lineHeight = 14.sp)
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(CircleShape).background(Scrim).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun Busy(line: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.background(Scrim, RoundedCornerShape(12.dp)).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Text(line, style = text(14, FontWeight.Medium))
        }
    }
}

@Composable
private fun CenterCard(
    title: String,
    body: String,
    primary: String,
    onPrimary: () -> Unit,
    secondary: String?,
    onSecondary: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).padding(24.dp).background(Panel, RoundedCornerShape(16.dp)).padding(22.dp),
        ) {
            Text(title, style = text(18, FontWeight.SemiBold))
            Spacer(Modifier.height(8.dp))
            Text(body, style = text(14, color = Soft, lineHeight = 20))
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (secondary != null) {
                    Text(
                        secondary, style = text(14, FontWeight.Medium, Soft),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSecondary).padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    primary, style = text(14, FontWeight.SemiBold, Color.Black),
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White).clickable(onClick = onPrimary)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

private fun text(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = Color.White, lineHeight: Int? = null) = TextStyle(
    fontFamily = Poppins,
    fontSize = size.sp,
    fontWeight = weight,
    color = color,
    lineHeight = lineHeight?.sp ?: TextStyle.Default.lineHeight,
)

private fun clock(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
