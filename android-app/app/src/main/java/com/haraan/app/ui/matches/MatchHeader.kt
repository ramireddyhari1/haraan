package com.haraan.app.ui.matches

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.haraan.app.R
import com.haraan.app.ui.LanguageDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MatchHeader(
    state: MatchUiState,
    modifier: Modifier = Modifier,
    /** People watching this match right now (server-counted presence); 0 hides the chip. */
    watching: Int = 0,
    scrollOffset: Int = 0,
    onScoreClick: () -> Unit = {},
    onBack: () -> Unit = {},
    /** Null unless this viewer may see who is watching. */
    onWatchersClick: (() -> Unit)? = null,
    /** The live-commentary speaker; draws nothing while nobody is on air. */
    speaker: (@Composable () -> Unit)? = null,
    /** The ⋮ menu, top to bottom. Empty leaves the button inert. */
    menu: List<Pair<String, () -> Unit>> = emptyList(),
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CrexColors.Background)
            .statusBarsPadding()
    ) {
        // Top app bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BarIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onClick = onBack)
            Spacer(Modifier.width(12.dp))
            // Title + LIVE take the flexible space so the right cluster is always pushed
            // to the edge — guarantees a gap between LIVE and the Score button.
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    // Full team names; a long pair ellipsises before the LIVE pill.
                    text = "${state.team1FullName.ifBlank { state.team1 }} vs ${state.team2FullName.ifBlank { state.team2 }}",
                    color = CrexColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (state.isLive) {
                    Spacer(Modifier.width(8.dp))
                    if (state.paused != null) PausedPill() else LivePill()
                    // Only while live, and only once the server has actually counted
                    // somebody — an empty eye next to a live badge reads as "nobody cares".
                    if (watching > 0) {
                        Spacer(Modifier.width(6.dp))
                        WatchingPill(watching, onClick = onWatchersClick)
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            // Live-scoring entry — only the match creator gets this.
            if (state.canScore) {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                ScoreButton(onClick = {
                    // The scorer sits behind the ActionBoard profile gate. Walking a
                    // creator into it means every ball they enter is rejected, and the
                    // scorer blamed the network for it. Say what is actually wrong here,
                    // before the walk.
                    if (state.scoreBlocked == "profile_incomplete") {
                        android.widget.Toast.makeText(
                            ctx,
                            "Finish your player profile (state, district and main sport) to score matches.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    } else {
                        onScoreClick()
                    }
                })
                Spacer(Modifier.width(8.dp))
            }
            if (speaker != null) {
                // Draws nothing while nobody is on air, so no gap is left either.
                speaker()
                if (state.commentaryOnAir) Spacer(Modifier.width(8.dp))
            }
            var showLanguage by remember { mutableStateOf(false) }
            BarIconButton(Icons.Outlined.Translate, stringResource(R.string.language), onClick = { showLanguage = true })
            Spacer(Modifier.width(8.dp))
            Box {
                var menuOpen by remember { mutableStateOf(false) }
                BarIconButton(
                    Icons.Outlined.MoreVert, "More",
                    onClick = if (menu.isNotEmpty()) ({ menuOpen = true }) else null,
                )
                MatchMoreMenu(expanded = menuOpen, items = menu, onDismiss = { menuOpen = false })
            }
            if (showLanguage) {
                LanguageDialog(onDismiss = { showLanguage = false })
            }
        }

        // Hairline separating the bar from the hero
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEAEEF3)))

        // Play stopped: say why, in the scorer's own words, right above the score.
        val pause = state.paused
        if (state.isLive && pause != null) PausedStrip(pause)

        // Live score hero
        LiveScoreCard(state = state)
    }
}

private val PauseInk = Color(0xFF92400E)
private val PauseTint = Color(0xFFFEF3C7)

/** Still, not pulsing: nothing is happening on the field. */
@Composable
private fun PausedPill() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(PauseTint)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Two bars — the pause mark, drawn, not an icon tile.
        Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
            Box(Modifier.size(width = 2.dp, height = 7.dp).background(PauseInk))
            Box(Modifier.size(width = 2.dp, height = 7.dp).background(PauseInk))
        }
        Text("PAUSED", color = PauseInk, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
    }
}

@Composable
private fun PausedStrip(pause: MatchPause) {
    val since = if (pause.atMs > 0) {
        java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(pause.atMs))
    } else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFFFBEB))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFF59E0B)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Play stopped · ${pause.reason}",
                color = PauseInk, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (since != null) "Since $since · score resumes here when play restarts"
                else "Score resumes here when play restarts",
                color = Color(0xFFA16207), fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Plain text rows on a white card, like CREX's ⋮ menu: no icons, no dividers. */
@Composable
private fun MatchMoreMenu(expanded: Boolean, items: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    androidx.compose.material3.MaterialTheme(
        shapes = androidx.compose.material3.MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(14.dp))
    ) {
        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            offset = androidx.compose.ui.unit.DpOffset(0.dp, 6.dp),
            containerColor = Color.White,
            tonalElevation = 0.dp,
            shadowElevation = 10.dp,
            modifier = Modifier.widthIn(min = 210.dp),
        ) {
            items.forEach { (label, action) ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(label, color = Color(0xFF1E293B), fontSize = 15.sp) },
                    onClick = { onDismiss(); action() },
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.height(48.dp),
                )
            }
        }
    }
}

@Composable
private fun BarIconButton(icon: ImageVector, desc: String, onClick: (() -> Unit)? = null) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF1F5FA))
            .border(1.dp, Color(0xFFE4EAF1), RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = Color(0xFF334155), modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun LivePill() {
    val pulse = rememberInfiniteTransition(label = "live")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f, targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "dot"
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xFFFCE6E6))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(CrexColors.LivePulse.copy(alpha = dotAlpha)))
        Text("LIVE", color = CrexColors.LivePulse, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
    }
}

/**
 * The live audience chip — an eye and how many people are on this match right now, counted
 * server-side from presence heartbeats (not a total-views number dressed up as one).
 *
 * Kept deliberately quiet: the red LIVE badge next to it is the accent, this is the
 * supporting line. Colours are parameters because the football hero it also sits in is a
 * dark gradient, where the light slate chip would disappear.
 */
@Composable
fun WatchingPill(
    count: Int,
    modifier: Modifier = Modifier,
    background: Color = Color(0xFFF1F5FA),
    contentColor: Color = Color(0xFF475569),
    /**
     * Opens the audience. Passed only for a verified viewer, so the chip is inert for
     * everyone else rather than tappable-and-then-refused.
     */
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(background)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            Icons.Outlined.Visibility,
            contentDescription = "$count watching now",
            tint = contentColor,
            modifier = Modifier.size(13.dp)
        )
        Text(
            compactViewerCount(count),
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.1.sp
        )
    }
}

/**
 * Exact up to 999, then 1.2K / 24K / 1.3M — a header chip has room for a number, not for
 * seven digits, and past a thousand nobody is reading the last three anyway.
 */
fun compactViewerCount(count: Int): String = when {
    count < 1_000 -> count.toString()
    count < 1_000_000 -> trimmedUnit(count / 1_000f, "K")
    else -> trimmedUnit(count / 1_000_000f, "M")
}

/** 1.0K reads worse than 1K; drop a trailing .0, and stop showing decimals past 10. */
private fun trimmedUnit(value: Float, unit: String): String {
    val text = if (value < 10f) String.format(java.util.Locale.US, "%.1f", value) else value.toInt().toString()
    return text.removeSuffix(".0") + unit
}

@Composable
private fun ScoreButton(onClick: () -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(19.dp))
            .background(Color(0xFF0F1F33))
            .clickable { hapticConfirm(view); onClick() }
            .padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Outlined.SportsCricket, contentDescription = null, tint = Color(0xFF2DD4BF), modifier = Modifier.size(15.dp))
        Text(stringResource(R.string.action_score), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
