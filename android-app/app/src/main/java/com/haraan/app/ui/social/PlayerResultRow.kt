package com.haraan.app.ui.social

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.painterResource
import com.haraan.app.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsVolleyball
import androidx.compose.material.icons.filled.SportsKabaddi
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haraan.app.data.ApiConfig
import com.haraan.app.data.DiscoveredPlayer
import com.haraan.app.ui.theme.HaraanColors

private val Ink = HaraanColors.TextPrimary
private val Muted = HaraanColors.TextSecondary
private val Accent = HaraanColors.EventsBlue
private val Hairline = HaraanColors.Field

/**
 * One player in the directory.
 *
 * The handle leads the second line rather than the district: people search by
 * @handle, so the thing they typed should be the thing they can confirm at a glance.
 */
@Composable
fun PlayerResultRow(
  player: DiscoveredPlayer,
  isFollowing: Boolean,
  isPending: Boolean,
  canFollow: Boolean,
  onToggleFollow: () -> Unit,
  onOpen: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpen)
      .padding(horizontal = 20.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    PlayerAvatar(player)

    Spacer(Modifier.width(12.dp))

    Column(Modifier.weight(1f)) {
      Text(
        text = player.name,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = Ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(3.dp))
      // Who this person is as a player: their sport first (with its icon), then where
      // they play and how much. The HRN id used to fill this line on most rows — a system
      // code that told you nothing — so it is now only the last resort.
      val sport = player.primarySport?.trim()?.takeIf { it.isNotBlank() }
      val facts = listOfNotNull(
        player.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
        sport?.replaceFirstChar { it.uppercase() },
        player.subtitle.takeIf { it.isNotBlank() },
      ).ifEmpty { listOf(player.playerId) }
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (sport != null) {
          Icon(
            playerSportIcon(sport), null, tint = Accent,
            modifier = Modifier.size(13.dp),
          )
          Spacer(Modifier.width(5.dp))
        }
        Text(
          text = facts.joinToString("  ·  "),
          fontSize = 12.5.sp,
          fontWeight = FontWeight.Medium,
          color = Muted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Spacer(Modifier.width(12.dp))

    FollowPill(
      isFollowing = isFollowing,
      isPending = isPending,
      enabled = canFollow,
      onClick = onToggleFollow,
    )
  }
}

@Composable
private fun PlayerAvatar(player: DiscoveredPlayer) {
  val url = ApiConfig.mediaUrl(player.avatar)

  Box(
    modifier = Modifier
      .size(44.dp)
      .clip(CircleShape)
      .background(Hairline),
    contentAlignment = Alignment.Center,
  ) {
    // The default avatar always sits UNDER the photo. As an either/or, a photo URL that
    // 404s or is still loading rendered as an empty grey disc in the results list.
    Image(
      painter = painterResource(id = R.drawable.ic_default_player_avatar),
      contentDescription = player.name,
      modifier = Modifier.size(44.dp).clip(CircleShape),
      contentScale = ContentScale.Crop,
    )
    if (url != null) {
      AsyncImage(
        model = url,
        contentDescription = null,
        modifier = Modifier.size(44.dp).clip(CircleShape),
        contentScale = ContentScale.Crop,
      )
    }
  }
}

/**
 * Follow / Following, as a pill.
 *
 * Following is the low-emphasis state on purpose: once you follow someone the
 * button's job is done, and a screen of filled blue pills is noise.
 */
@Composable
private fun FollowPill(
  isFollowing: Boolean,
  isPending: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val background = when {
    !enabled -> Hairline
    isFollowing -> Color.White
    else -> Accent
  }
  val label = when {
    isFollowing -> "Following"
    else -> "Follow"
  }
  val labelColor = when {
    !enabled -> Muted
    isFollowing -> Muted
    else -> Color.White
  }

  Box(
    modifier = Modifier
      // Compact: a list of these is a column of buttons, and at 34dp × 96dp three
      // "Following" outlines outweighed the people they belong to.
      .height(30.dp)
      .width(if (isFollowing) 88.dp else 76.dp)
      .clip(RoundedCornerShape(15.dp))
      .background(background)
      // Followed reads as an outline, not a fill — the loud state is the one you
      // haven't done yet.
      .then(
        if (isFollowing && enabled) {
          Modifier.border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(15.dp))
        } else Modifier
      )
      .clickable(enabled = enabled && !isPending, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    if (isPending) {
      CircularProgressIndicator(
        modifier = Modifier.size(15.dp),
        strokeWidth = 2.dp,
        color = if (isFollowing) Muted else Color.White,
      )
    } else {
      Text(
        text = label,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = labelColor,
      )
    }
  }
}


/** One icon per sport; football is the round ball. Unknown sports get the neutral glyph. */
internal fun playerSportIcon(sport: String): androidx.compose.ui.graphics.vector.ImageVector =
  when (sport.trim().lowercase().replace(' ', '_')) {
    "cricket" -> Icons.Filled.SportsCricket
    "football" -> Icons.Filled.SportsSoccer
    "basketball" -> Icons.Filled.SportsBasketball
    "volleyball" -> Icons.Filled.SportsVolleyball
    "kabaddi" -> Icons.Filled.SportsKabaddi
    "tennis", "table_tennis", "badminton" -> Icons.Filled.SportsTennis
    else -> Icons.Filled.SportsScore
  }
