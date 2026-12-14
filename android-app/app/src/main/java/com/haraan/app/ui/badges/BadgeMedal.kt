package com.haraan.app.ui.badges

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * The badge medal: the cast-metal artwork from scripts/badges/gen-badges.mjs (an 8-point
 * star, gems, a cricket-ball medallion with a sculpted centrepiece, a ribbon), one image per
 * tier and centrepiece. The server names a tier and an icon key; both map here.
 */

/** The five tiers, rarest last. Anything unknown draws as Bronze, as older servers expect. */
fun normalTier(tier: String): String = when (tier.lowercase()) {
    "silver", "gold", "platinum", "legend" -> tier.lowercase()
    else -> "bronze"
}

/** How a tier is spoken of under a medal, and the colour it is written in on a light page. */
fun tierLabel(tier: String): String = normalTier(tier).replaceFirstChar { it.uppercase() }

fun tierInk(tier: String): Color = when (normalTier(tier)) {
    "silver" -> Color(0xFF5F6B7A)
    "gold" -> Color(0xFF9A6A00)
    "platinum" -> Color(0xFF1C6E99)
    "legend" -> Color(0xFF7A2FD1)
    else -> Color(0xFF9A5A23)
}

/**
 * The centrepiece a badge's icon key asks for. Feat badges send `feat_*`; the original and
 * career badges still send the Material icon names they always did.
 */
fun medalIcon(key: String): String = when (key.removePrefix("feat_")) {
    "bat", "SportsCricket" -> "bat"
    "ball" -> "ball"
    // "Shield" is what the matches ladders (and catches) always sent: stumps, not a glove.
    "stumps", "Shield" -> "stumps"
    "flame", "Whatshot" -> "flame"
    "bolt" -> "bolt"
    "target", "TrendingUp" -> "target"
    "crown", "WorkspacePremium" -> "crown"
    "gloves" -> "gloves"
    "launch" -> "launch"
    "clock" -> "clock"
    "trophy", "EmojiEvents", "MilitaryTech" -> "trophy"
    else -> "star"
}

/** The drawable for a badge, or null if the artwork is missing (never expected). */
fun medalRes(tier: String, icon: String): Int? = BADGE_ART["${normalTier(tier)}/${medalIcon(icon)}"]

private val Grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * One medal. A badge not yet earned is the same medal struck in grey, faded, with a lock;
 * [count] above 1 adds a "×N" chip for a feat done that many times.
 */
@Composable
fun BadgeMedal(
    tier: String,
    icon: String,
    size: Dp,
    modifier: Modifier = Modifier,
    unlocked: Boolean = true,
    count: Int = 0,
    contentDescription: String? = null,
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val res = medalRes(tier, icon)
        if (res != null) {
            Image(
                painterResource(res),
                contentDescription = contentDescription,
                colorFilter = if (unlocked) null else Grey,
                modifier = Modifier.fillMaxSize().alpha(if (unlocked) 1f else 0.42f),
            )
        }
        if (unlocked && count > 1 && size >= 44.dp) {
            Box(
                Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(50))
                    .background(Color(0xFF0B1020)).border(1.5.dp, Color(0xFFFFD965), RoundedCornerShape(50))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text("×$count", color = Color.White, fontSize = (size.value * 0.12f).coerceIn(9f, 16f).sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (!unlocked && size >= 36.dp) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(size * 0.26f).clip(CircleShape)
                    .background(Color(0xFF8E97A3)).border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.size(size * 0.13f)) }
        }
    }
}
