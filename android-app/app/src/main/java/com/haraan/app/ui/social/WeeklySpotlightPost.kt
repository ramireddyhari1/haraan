package com.haraan.app.ui.social

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import com.haraan.app.R
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haraan.app.data.WeeklySpotlight
import com.haraan.app.theme.SairaCondensed
import com.haraan.app.ui.theme.HaraanColors

// One flat ink panel beside a real photo: the editorial sports-page look, no gradient, no glow.
private val Ink = Color(0xFF0F1B2D)
private val InkPhoto = Color(0xFF17263B)
private val OnInk = Color.White
private val OnInkSoft = Color.White.copy(alpha = 0.68f)
private val OnInkRule = Color.White.copy(alpha = 0.16f)

/**
 * "Haraan Weekly Spotlight": a Home feed post, not a poster. A kicker with the week and the
 * area, a one-line headline written from the figures, then one player card — their own photo
 * on the left, name and the performance set on an ink panel on the right — and the two
 * places to go next. Everything on it comes from last week's scorecards.
 */
@Composable
fun WeeklySpotlightPost(
    s: WeeklySpotlight,
    onOpenPlayer: (String) -> Unit,
    onOpenMatch: (Int) -> Unit,
    onToggleLike: () -> Unit = {},
    onComment: () -> Unit = {},
    onShare: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp)) {
        // Kicker: what this is, then which one, which week, where — one quiet line.
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "WEEKLY SPOTLIGHT", color = HaraanColors.EventsBlue, fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp,
            )
            val where = listOf("No. ${s.rank}", s.weekLabel, s.area).filter { it.isNotBlank() }.joinToString("  ·  ")
            if (where.isNotBlank()) {
                Text(
                    "   $where", color = HaraanColors.TextSecondary, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (s.headline.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                s.headline, color = HaraanColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                lineHeight = 23.sp, letterSpacing = (-0.1).sp, modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        SpotlightCard(
            s,
            Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp))
                .clickable(enabled = s.playerId != null) { s.playerId?.let(onOpenPlayer) },
        )
        // The interaction bar: like, comment, share with their counts, and the match.
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Reaction(
                icon = if (s.liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                tint = if (s.liked) LikedRed else HaraanColors.TextPrimary,
                count = s.likeCount, desc = if (s.liked) "Unlike" else "Like", onClick = onToggleLike,
            )
            Reaction(Icons.Outlined.ChatBubbleOutline, HaraanColors.TextPrimary, s.commentCount, "Comment", onComment)
            Reaction(Icons.AutoMirrored.Rounded.Send, HaraanColors.TextPrimary, s.shareCount, "Share", onShare)
            Spacer(Modifier.weight(1f))
            if (s.matchId != null) {
                Text(
                    "View match", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(HaraanColors.EventsBlue)
                        .clickable { onOpenMatch(s.matchId) }
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                )
            }
        }
    }
}

private val LikedRed = Color(0xFFE11D48)

/** One icon with its count beside it; a zero count shows no number, as social feeds do. */
@Composable
private fun Reaction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    count: Int,
    desc: String,
    onClick: () -> Unit,
    rotate: Float = 0f,
) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon, contentDescription = desc, tint = tint,
            modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = rotate },
        )
        if (count > 0) {
            Spacer(Modifier.width(6.dp))
            Text(
                compactCount(count), color = HaraanColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}

/** 950, 1.2K, 12K — how feeds print counts. */
private fun compactCount(n: Int): String = when {
    n < 1000 -> n.toString()
    n < 10_000 -> "%.1fK".format(java.util.Locale.US, n / 1000.0).replace(".0K", "K")
    else -> "${n / 1000}K"
}

@Composable
private fun SpotlightCard(s: WeeklySpotlight, modifier: Modifier) {
    Row(modifier.fillMaxWidth().height(344.dp).clip(RoundedCornerShape(16.dp)).background(Ink)) {
        PlayerPhoto(s, Modifier.weight(0.5f).fillMaxHeight())
        Column(Modifier.weight(0.5f).fillMaxHeight().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)) {
            // The player's small Haraan avatar, and the Haraan mark, across the top.
            Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s.photo != null && s.avatar != null) SmallAvatar(s.avatar)
                Spacer(Modifier.weight(1f))
                Image(
                    painter = painterResource(R.drawable.haraan_wordmark), contentDescription = "Haraan",
                    colorFilter = ColorFilter.tint(OnInk), contentScale = ContentScale.Fit,
                    modifier = Modifier.height(13.dp).alpha(0.9f),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                when (s.kind) { "bowl" -> "BOWLING"; "allround" -> "ALL-ROUND"; else -> "BATTING" },
                color = OnInkSoft, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp,
            )
            Spacer(Modifier.height(8.dp))
            if (s.first.isNotBlank()) {
                Text(s.first, color = OnInkSoft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Sized by the longest word, so a long one-word name is never broken mid-word.
                val longest = s.last.split(' ').maxOfOrNull { it.length } ?: 0
                val nameSize = when { longest <= 9 -> 26; longest <= 12 -> 22; longest <= 15 -> 19; else -> 16 }
                Text(
                    s.last, color = OnInk, fontSize = nameSize.sp, fontWeight = FontWeight.Bold, lineHeight = (nameSize + 3).sp,
                    letterSpacing = (-0.2).sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (s.verified) {
                    Spacer(Modifier.width(5.dp))
                    Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = Color(0xFF60A5FA), modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            Row {
                Text(
                    s.figure, color = OnInk, fontSize = 56.sp, fontFamily = SairaCondensed, fontWeight = FontWeight.Bold,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false), fontFeatureSettings = "tnum"),
                    maxLines = 1, modifier = Modifier.alignByBaseline(),
                )
                if (s.figureSub.isNotBlank()) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        s.figureSub, color = OnInkSoft, fontSize = 22.sp, fontFamily = SairaCondensed, fontWeight = FontWeight.Bold,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.alignByBaseline(), maxLines = 1,
                    )
                }
            }
            if (s.detail.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(s.detail, color = OnInkSoft, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(OnInkRule))
            Spacer(Modifier.height(9.dp))
            val format = s.matchFormat.ifBlank { null }
            Text(
                s.matchTitle, color = OnInk, fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                listOfNotNull(if (s.won) "Won" else null, format, s.place.ifBlank { null }, s.date.ifBlank { null }?.replace(' ', '\u00A0')).joinToString(" · "),
                color = OnInkSoft, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp,
            )
        }
    }
}

/** The player's Haraan avatar, small and round, on a soft ring. */
@Composable
private fun SmallAvatar(url: String) {
    var failed by remember(url) { mutableStateOf(false) }
    if (failed) return
    AsyncImage(
        model = url, contentDescription = null, contentScale = ContentScale.Crop,
        alignment = BiasAlignment(0f, -0.6f), onError = { failed = true },
        modifier = Modifier.size(32.dp).clip(CircleShape).background(InkPhoto).border(1.dp, OnInkRule, CircleShape),
    )
}

/** The player's own photo, faces kept in frame; their avatar, then their initials, stand in. */
@Composable
private fun PlayerPhoto(s: WeeklySpotlight, modifier: Modifier) {
    // Photo first; if it fails to load, the avatar; if that fails too, the initials.
    val sources = listOfNotNull(s.photo, s.avatar)
    var tried by remember(s.photo, s.avatar) { mutableStateOf(0) }
    val url = sources.getOrNull(tried)
    Box(modifier.background(InkPhoto), contentAlignment = Alignment.Center) {
        if (url != null) {
            AsyncImage(
                model = url, contentDescription = listOf(s.first, s.last).joinToString(" ").trim(),
                contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -0.35f),
                onError = { tried++ }, modifier = Modifier.fillMaxSize(),
            )
        } else {
            val initials = listOf(s.first, s.last).filter { it.isNotBlank() }.joinToString("") { it.take(1).uppercase() }
            Text(initials, color = OnInkSoft, fontSize = 40.sp, fontFamily = SairaCondensed, fontWeight = FontWeight.Bold)
        }
    }
}
