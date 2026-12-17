package com.haraan.app.stream

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/**
 * What every sport's match screen needs to know about YouTube Live, handed down once from
 * MatchDetailsScreen instead of threaded through seven screens' parameters.
 *
 * [videoId] is blank until the scorer's video is actually reaching YouTube. [goLive] is set only
 * for the match's scorer while the match is live (or this phone is already streaming it).
 */
data class MatchStreamSlot(val videoId: String, val channel: String, val goLive: (() -> Unit)?)

val LocalMatchStream = compositionLocalOf<MatchStreamSlot?> { null }

/** The live video, where a screen wants it; draws nothing while there is no live video. */
@Composable
fun MatchStreamPlayer() {
    val slot = LocalMatchStream.current ?: return
    if (slot.videoId.isNotBlank()) MatchYouTubePlayer(slot.videoId, slot.channel)
}
