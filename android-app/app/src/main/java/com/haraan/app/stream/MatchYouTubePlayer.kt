package com.haraan.app.stream

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.haraan.app.theme.Poppins
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

/**
 * The scorer's YouTube live video, on the match screen. YouTube's own embedded player (the
 * IFrame API, which YouTube's terms require for embedding): it never autoplays, so opening a
 * match never starts sound or data on its own. "Watch on YouTube" opens the YouTube app.
 */
@Composable
fun MatchYouTubePlayer(videoId: String, channel: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    Column(modifier.fillMaxWidth().background(Color.Black)) {
        key(videoId) {
            val view = remember {
                YouTubePlayerView(ctx).apply {
                    enableAutomaticInitialization = false
                    initialize(
                        object : AbstractYouTubePlayerListener() {
                            override fun onReady(youTubePlayer: YouTubePlayer) {
                                youTubePlayer.cueVideo(videoId, 0f)
                            }
                        },
                        true,
                        IFramePlayerOptions.Builder(ctx).controls(1).rel(0).ivLoadPolicy(3).build(),
                    )
                }
            }
            DisposableEffect(lifecycle, view) {
                lifecycle.addObserver(view)
                onDispose {
                    lifecycle.removeObserver(view)
                    view.release()
                }
            }
            AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFE11D2E)))
            Spacer(Modifier.width(8.dp))
            Text(
                if (channel.isNotBlank()) "LIVE on $channel" else "LIVE on YouTube",
                style = TextStyle(fontFamily = Poppins, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "Watch on YouTube",
                style = TextStyle(fontFamily = Poppins, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFFCBD5E1)),
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId")))
                    }
                }.padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}
