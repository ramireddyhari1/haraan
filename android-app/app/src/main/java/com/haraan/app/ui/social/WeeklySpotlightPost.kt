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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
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
private val OnInkFaint = Color.White.copy(alpha = 0.5f)
private val OnInkRule = Color.White.copy(alpha = 0.14f)

/** Names as players typed them can be "@handle" or all lower case; show them as names. */
private fun displayName(raw: String): String =
    raw.trim().trimStart('@').split(' ').filter { it.isNotBlank() }
        .joinToString(" ") { w -> w.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() } }

/** "8 Over Match" → "8 ov"; anything else as it is. */
private fun shortFormat(f: String): String? {
    if (f.isBlank()) return null
    val n = Regex("""^(\d+)\s*Over""", RegexOption.IGNORE_CASE).find(f)?.groupValues?.get(1)
    return if (n != null) "$n ov" else f
}

/** "7 sixes · 2 fours · SR 387" / "Econ 4.00" → value-and-label pairs, at most three. */
private fun statCells(detail: String): List<Pair<String, String>> =
    detail.split('·').map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { part ->
        val bits = part.split(' ').filter { it.isNotBlank() }
        when {
            bits.size < 2 -> null
            bits.first().first().isDigit() -> bits.first() to bits.drop(1).joinToString(" ")
            else -> bits.last() to bits.dropLast(1).joinToString(" ")
        }
    }.take(3)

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
    saved: Boolean = false,
    onToggleSave: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val frame = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
            .shadow(6.dp, frame, ambientColor = Color(0x14000000), spotColor = Color(0x1F0F1B2D))
            .clip(frame).background(Color.White)
            .border(1.dp, Color(0xFFEEF0F4), frame),
    ) {
        // Header: who posted it (Haraan), what it is, and a menu — as an account post.
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(HaraanColors.EventsBlue),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painterResource(R.drawable.ic_haraan_ribbon_mark), contentDescription = "Haraan",
                    colorFilter = ColorFilter.tint(Color.White), contentScale = ContentScale.Fit,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Haraan", color = HaraanColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    lineHeight = 19.sp,
                )
                Text(
                    listOf("Weekly Spotlight · No. ${s.rank}", s.weekLabel, s.area).filter { it.isNotBlank() }.joinToString(" · "),
                    color = HaraanColors.TextSecondary, fontSize = 12.sp, lineHeight = 16.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            var menu by remember { mutableStateOf(false) }
            Box {
                Icon(
                    Icons.Filled.MoreVert, contentDescription = "More", tint = HaraanColors.TextPrimary,
                    modifier = Modifier.clip(CircleShape).clickable { menu = true }.padding(10.dp).size(20.dp),
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Color.White) {
                    if (s.matchId != null) DropdownMenuItem(text = { Text("View match") }, onClick = { menu = false; onOpenMatch(s.matchId) })
                    if (s.playerId != null) DropdownMenuItem(text = { Text("View profile") }, onClick = { menu = false; onOpenPlayer(s.playerId) })
                    DropdownMenuItem(text = { Text("Share") }, onClick = { menu = false; onShare() })
                }
            }
        }
        // The picture: the player card itself.
        SpotlightCard(
            s,
            Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(14.dp))
                .clickable(enabled = s.playerId != null) { s.playerId?.let(onOpenPlayer) },
        )
        // Actions: like, comment, share on the left, save on the right; thin line icons.
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Reaction(
                if (s.liked) PostGlyphs.HeartFilled else PostGlyphs.Heart,
                if (s.liked) LikedRed else HaraanColors.TextPrimary,
                s.likeCount, if (s.liked) "Unlike" else "Like", onToggleLike,
            )
            Reaction(PostGlyphs.Comment, HaraanColors.TextPrimary, s.commentCount, "Comment", onComment)
            Reaction(PostGlyphs.Share, HaraanColors.TextPrimary, s.shareCount, "Share", onShare)
            Spacer(Modifier.weight(1f))
            Reaction(
                if (saved) PostGlyphs.BookmarkFilled else PostGlyphs.Bookmark, HaraanColors.TextPrimary, 0,
                if (saved) "Remove from saved" else "Save", onToggleSave,
            )
        }
        // Caption: the line about the performance, and the way into the match.
        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
            if (s.headline.isNotBlank()) {
                Text(
                    s.headline, color = HaraanColors.TextPrimary, fontSize = 14.sp, lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (s.matchId != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    "View match", color = HaraanColors.EventsBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onOpenMatch(s.matchId) }.padding(vertical = 3.dp),
                )
            }
        }
    }
}

private val LikedRed = Color(0xFFF0582C)

/** One action: a 24dp line glyph and its count beside it; zero shows no number. */
@Composable
private fun Reaction(
    icon: ImageVector,
    tint: Color,
    count: Int,
    desc: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(24.dp))
        if (count > 0) {
            Spacer(Modifier.width(5.dp))
            Text(
                compactCount(count), color = HaraanColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}

/** Thin, rounded line glyphs (1.7 on a 24 grid) for the post actions, drawn once. */
private object PostGlyphs {
    private fun glyph(name: String, d: String, filled: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(d),
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

    private const val HEART =
        "M12 20.3C9.2 18.5 2.8 14.2 2.8 9.1 2.8 6.3 4.9 4.2 7.6 4.2c1.8 0 3.3 0.9 4.4 2.4 1.1-1.5 2.6-2.4 4.4-2.4 2.7 0 4.8 2.1 4.8 4.9 0 5.1-6.4 9.4-9.2 11.2z"
    private const val BOOKMARK = "M6.5 3.8h11v16.6l-5.5-4.1-5.5 4.1z"
    val Heart = glyph("heart", HEART)
    val HeartFilled = glyph("heart.fill", HEART, filled = true)
    val Comment = glyph("comment", "M20.6 11.6a8.6 8.6 0 0 1-12.5 7.7L3.6 20.4l1.2-4.2a8.6 8.6 0 1 1 15.8-4.6z")
    val Share = glyph("share", "M21 3.2L10.3 13.8M21 3.2l-6.6 17.6-4.1-7-7.1-4z")
    val Bookmark = glyph("bookmark", BOOKMARK)
    val BookmarkFilled = glyph("bookmark.fill", BOOKMARK, filled = true)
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
            Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s.photo != null && s.avatar != null) SmallAvatar(s.avatar)
                Spacer(Modifier.weight(1f))
                Image(
                    painter = painterResource(R.drawable.haraan_wordmark), contentDescription = "Haraan",
                    colorFilter = ColorFilter.tint(OnInk), contentScale = ContentScale.Fit,
                    modifier = Modifier.height(12.dp).alpha(0.85f),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                when (s.kind) { "bowl" -> "BOWLING"; "allround" -> "ALL-ROUND"; else -> "BATTING" },
                color = OnInkFaint, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp,
            )
            Spacer(Modifier.height(6.dp))
            val first = displayName(s.first)
            val last = displayName(s.last)
            if (first.isNotBlank()) {
                Text(first, color = OnInkSoft, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Sized by the longest word, so a long one-word name is never broken mid-word.
                val longest = last.split(' ').maxOfOrNull { it.length } ?: 0
                val nameSize = when { longest <= 9 -> 25; longest <= 12 -> 22; longest <= 15 -> 19; else -> 16 }
                Text(
                    last, color = OnInk, fontSize = nameSize.sp, fontWeight = FontWeight.Bold, lineHeight = (nameSize + 3).sp,
                    letterSpacing = (-0.3).sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (s.verified) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = Color(0xFF60A5FA), modifier = Modifier.size(15.dp))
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
                    Spacer(Modifier.width(5.dp))
                    Text(
                        s.figureSub, color = OnInkFaint, fontSize = 20.sp, fontFamily = SairaCondensed, fontWeight = FontWeight.Bold,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.alignByBaseline(), maxLines = 1,
                    )
                }
            }
            // The supporting numbers as a small stat line: value over label, like a scorecard.
            val stats = statCells(s.detail)
            if (stats.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    stats.forEach { (value, label) ->
                        Column {
                            Text(
                                value, color = OnInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1,
                            )
                            Text(
                                label.uppercase(), color = OnInkFaint, fontSize = 9.sp, fontWeight = FontWeight.Medium,
                                letterSpacing = 0.9.sp, lineHeight = 12.sp, maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(OnInkRule))
            Spacer(Modifier.height(10.dp))
            Text(
                s.matchTitle, color = OnInk, fontSize = 12.5.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val meta = listOfNotNull(shortFormat(s.matchFormat), s.place.ifBlank { null }, s.date.ifBlank { null }?.replace(' ', '\u00A0'))
            Text(
                buildAnnotatedString {
                    if (s.won) {
                        withStyle(SpanStyle(color = OnInk, fontWeight = FontWeight.SemiBold)) { append("Won") }
                        if (meta.isNotEmpty()) append(" · ")
                    }
                    append(meta.joinToString(" · "))
                },
                color = OnInkSoft, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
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
        modifier = Modifier.size(28.dp).clip(CircleShape).background(InkPhoto).border(1.dp, OnInkRule, CircleShape),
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
