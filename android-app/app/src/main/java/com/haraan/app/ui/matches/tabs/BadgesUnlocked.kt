package com.haraan.app.ui.matches.tabs

import android.annotation.SuppressLint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.haraan.app.R
import com.haraan.app.ui.matches.MatchBadge
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.matches.MvpPlayer
import kotlin.math.sin
import kotlin.random.Random

/**
 * Badges unlocked: the badges players earned with this match, at the foot of the MVP tab.
 * Tap one and it is celebrated full screen — confetti, the medal landing with a shine, the
 * player's own AI avatar beside it — and you can swipe through every badge of the match,
 * congratulate the player or share the card.
 */

private val Ink = Color(0xFF14161A)
private val Muted = Color(0xFF6B7280)
private val Blue = Color(0xFF2563EB)

/** The centrepiece of the medal artwork a badge's icon key asks for. */
private fun artIcon(key: String): String = when (key.removePrefix("feat_")) {
    "bat", "SportsCricket" -> "bat"
    "ball" -> "ball"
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

private fun artTier(tier: String): String = when (tier.lowercase()) {
    "silver", "gold", "platinum", "legend" -> tier.lowercase()
    else -> "bronze"
}

@SuppressLint("DiscouragedApi")
@Composable
private fun BadgeArt(b: MatchBadge, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val res = remember(b.tier, b.icon) {
        ctx.resources.getIdentifier("badge_${artTier(b.tier)}_${artIcon(b.icon)}", "drawable", ctx.packageName).takeIf { it != 0 }
    }
    val accent = tierAccent(artTier(b.tier))
    if (res != null) {
        Image(painterResource(res), contentDescription = b.label, modifier = modifier.size(size))
    } else {
        Box(
            modifier.size(size).clip(CircleShape).background(accent.copy(alpha = 0.14f)).border(2.dp, accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(b.label.take(1), color = accent, fontSize = (size.value / 2.6f).sp, fontWeight = FontWeight.Black) }
    }
}

@Composable
private fun Head(b: MatchBadge, size: Dp, ring: Dp, modifier: Modifier = Modifier) {
    val accent = tierAccent(artTier(b.tier))
    val pic = b.avatar.ifBlank { b.photo }
    Box(
        modifier.size(size).clip(CircleShape).background(Color.White).padding(ring).clip(CircleShape)
            .background(accent.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        if (pic.isNotBlank()) {
            AsyncImage(
                model = pic, contentDescription = b.name, contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter, modifier = Modifier.matchParentSize(),
            )
        } else {
            Text(
                b.name.trim().split(Regex("\\s+")).take(2).joinToString("") { it.take(1) }.uppercase(),
                color = accent, fontSize = (size.value / 3f).sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** The row at the foot of the MVP tab. */
@Composable
internal fun BadgesUnlockedRow(badges: List<MatchBadge>, onOpen: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        badges.forEachIndexed { i, b ->
            val accent = tierAccent(artTier(b.tier))
            val view = LocalView.current
            Column(
                Modifier
                    .width(158.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.10f), Color.White, Color.White)))
                    .border(1.dp, Color(0xFFE7E9EE), RoundedCornerShape(20.dp))
                    .clickable {
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                        onOpen(i)
                    }
                    .padding(top = 14.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.width(130.dp).height(88.dp)) {
                    BadgeArt(b, 86.dp, Modifier.align(Alignment.CenterStart))
                    Head(b, 50.dp, 2.dp, Modifier.align(Alignment.BottomEnd))
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    b.label, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp,
                    modifier = Modifier.padding(horizontal = 10.dp).height(36.dp),
                )
                Text(
                    artTier(b.tier).uppercase(), color = accent, fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp,
                )
                Spacer(Modifier.height(8.dp))
                Box(Modifier.width(120.dp).height(1.dp).background(Color(0xFFEDEFF3)))
                Spacer(Modifier.height(8.dp))
                Text(
                    b.name, color = Color(0xFF374151), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }
    }
}

// ─────────────────────────── The celebration ───────────────────────────

private data class Bit(
    val x: Float, val delay: Float, val speed: Float, val sway: Float, val phase: Float,
    val spin: Float, val w: Float, val h: Float, val color: Color, val round: Boolean,
)

/** Confetti that keeps falling while the celebration is open: a burst, then a steady drift. */
@Composable
private fun Confetti(accent: Color, modifier: Modifier = Modifier) {
    val colors = remember(accent) {
        listOf(accent, Color(0xFF2563EB), Color(0xFFF59E0B), Color(0xFFEF4444), Color(0xFF10B981), Color(0xFFFFFFFF))
    }
    val bits = remember(colors) {
        val r = Random(7)
        List(110) {
            Bit(
                x = r.nextFloat(), delay = if (it < 60) r.nextFloat() * 0.4f else r.nextFloat() * 3f,
                speed = 0.16f + r.nextFloat() * 0.22f, sway = 0.01f + r.nextFloat() * 0.03f, phase = r.nextFloat() * 6.28f,
                spin = (r.nextFloat() - 0.5f) * 720f, w = 6f + r.nextFloat() * 8f, h = 4f + r.nextFloat() * 6f,
                color = colors[r.nextInt(colors.size)], round = r.nextInt(5) == 0,
            )
        }
    }
    val t by produceState(0f) {
        var start = -1L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (start < 0) start = now
                value = (now - start) / 1_000_000_000f
            }
        }
    }
    Canvas(modifier) {
        val d = density
        bits.forEach { b ->
            val life = t - b.delay
            if (life < 0f) return@forEach
            // Each bit falls the screen and comes round again from the top.
            val y = ((life * b.speed) % 1.15f) - 0.08f
            val x = b.x + sin(life * 2.2f + b.phase) * b.sway
            val c = Offset(x * size.width, y * size.height)
            rotate(life * b.spin, c) {
                if (b.round) {
                    drawCircle(b.color, radius = b.h * d * 0.5f, center = c)
                } else {
                    drawRect(b.color, topLeft = Offset(c.x - b.w * d / 2, c.y - b.h * d / 2), size = Size(b.w * d, b.h * d))
                }
            }
        }
    }
}

@Composable
internal fun BadgeCelebration(
    state: MatchUiState,
    matchId: String,
    badges: List<MatchBadge>,
    start: Int,
    congratulated: Collection<String>,
    onCongratulate: (MatchBadge, MvpPlayer) -> Unit,
    onShare: (MatchBadge) -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    LaunchedEffect(Unit) { view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM) }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (badges.size - 1).coerceAtLeast(0))) { badges.size }
    val current = badges.getOrNull(pager.currentPage)
    val accent = tierAccent(artTier(current?.tier ?: "gold"))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // A plain dim with the match page blurred behind it (Android 12+, where the phone
        // allows it) - not a coloured wash over everything.
        val dialogView = LocalView.current
        LaunchedEffect(Unit) {
            val window = (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            if (window != null) {
                window.setDimAmount(0f)
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.attributes = window.attributes.apply { blurBehindRadius = 70 }
                }
            }
        }
        val canBlur = android.os.Build.VERSION.SDK_INT >= 31 &&
            (LocalContext.current.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager)
                .isCrossWindowBlurEnabled
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (canBlur) 0.5f else 0.62f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        ) {
            Confetti(accent, Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "BADGES UNLOCKED", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp, modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable { onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp)) }
                }
                Spacer(Modifier.weight(0.6f))
                HorizontalPager(
                    state = pager,
                    contentPadding = PaddingValues(horizontal = 28.dp),
                    pageSpacing = 14.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) { page ->
                    val b = badges[page]
                    val p = state.mvp.firstOrNull { it.playerId.isNotBlank() && it.playerId == b.playerId }
                        ?: state.mvp.firstOrNull { it.name.equals(b.name, true) }
                    CelebrationCard(
                        b = b,
                        active = page == pager.currentPage,
                        sent = "badge|${b.playerId}|${b.key}" in congratulated,
                        onCongratulate = p?.takeIf { it.showCongratulate() }?.let { pl -> { onCongratulate(b, pl) } },
                        onShare = { onShare(b) },
                    )
                }
                Spacer(Modifier.height(18.dp))
                // Where you are in the match's badges.
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (badges.size <= 12) {
                        badges.indices.forEach { i ->
                            val on = i == pager.currentPage
                            Box(
                                Modifier.height(6.dp).width(if (on) 18.dp else 6.dp).clip(RoundedCornerShape(3.dp))
                                    .background(if (on) Color.White else Color.White.copy(alpha = 0.35f))
                            )
                        }
                    } else {
                        Text("${pager.currentPage + 1} / ${badges.size}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (badges.size > 1) {
                    Spacer(Modifier.height(8.dp))
                    Text("Swipe for more", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                }
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CelebrationCard(
    b: MatchBadge,
    active: Boolean,
    sent: Boolean,
    onCongratulate: (() -> Unit)?,
    onShare: () -> Unit,
) {
    val tier = artTier(b.tier)
    val accent = tierAccent(tier)
    val dark = Color(red = accent.red * 0.36f, green = accent.green * 0.36f, blue = accent.blue * 0.36f, alpha = 1f)
    val first = b.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty().ifBlank { b.name }

    // The medal lands each time its page comes to the front.
    val pop = remember { Animatable(0.4f) }
    LaunchedEffect(active) {
        if (active) {
            pop.snapTo(0.4f)
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }
    }
    // No painted-on shine (it read as fake): just a soft light behind the medal, breathing.
    val glowAnim = rememberInfiniteTransition(label = "glow")
    val glow by glowAnim.animateFloat(
        initialValue = 0.55f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "glowAlpha",
    )

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Color.White)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The stage: the player's AI avatar standing in the tier's colour, the medal landing in front.
        Box(
            Modifier
                .fillMaxWidth()
                .height(250.dp)
                .background(Brush.verticalGradient(listOf(accent, dark))),
        ) {
            Box(
                Modifier.align(Alignment.Center).offset(x = 40.dp).size(210.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
            )
            val pic = b.avatarCut.ifBlank { b.avatar }
            when {
                b.avatarCut.isNotBlank() -> AsyncImage(
                    model = b.avatarCut, contentDescription = b.name, contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomEnd,
                    modifier = Modifier.align(Alignment.BottomEnd).fillMaxWidth(0.62f).height(230.dp),
                )
                pic.isNotBlank() || b.photo.isNotBlank() -> Head(
                    b, 150.dp, 4.dp, Modifier.align(Alignment.CenterEnd).padding(end = 20.dp),
                )
            }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, dark)))
            )
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = 4.dp).size(170.dp)
                    .graphicsLayer { alpha = glow * pop.value.coerceIn(0f, 1f) }
                    .background(
                        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.10f), Color.Transparent))
                    )
            )
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 14.dp)
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            ) { GlintingMedal(b, 150.dp, active) }
            Text(
                tier.uppercase() + " BADGE",
                color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(14.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.22f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(b.label, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, lineHeight = 28.sp)
            Spacer(Modifier.height(6.dp))
            Text("Well played, $first!", color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                b.description.ifBlank { "${b.name} unlocked the ${b.label} badge in this match." },
                color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp,
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onCongratulate != null) {
                    Row(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (sent) Color(0xFFEFF4FF) else Blue)
                            .clickable(enabled = !sent) { onCongratulate() },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Celebration, null, tint = if (sent) Blue else Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (sent) "Sent" else "Congratulate", color = if (sent) Blue else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    Modifier.then(if (onCongratulate != null) Modifier.width(110.dp) else Modifier.weight(1f))
                        .height(48.dp).clip(RoundedCornerShape(14.dp))
                        .border(1.5.dp, Color(0xFFDDE1E7), RoundedCornerShape(14.dp))
                        .clickable { onShare() },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(ForwardShareIcon, null, tint = Ink, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ─────────────────────────── Sharing ───────────────────────────

@Composable
internal fun BadgeShareSheet(state: MatchUiState, matchId: String, b: MatchBadge, onDismiss: () -> Unit) {
    val url = if (matchId.isNotBlank()) matchShareUrl(matchId) else ""
    val t1 = state.team1FullName.ifBlank { state.team1 }
    val t2 = state.team2FullName.ifBlank { state.team2 }
    val result = if (state.isLive) "" else state.resultLabel
    val caption = buildString {
        append("${b.name} unlocked the ${b.label} badge — $t1 vs $t2")
        if (result.isNotBlank()) append(". $result")
        if (url.isNotBlank()) append("\nOn Haraan: $url")
    }
    ShareCardSheet(
        chooserTitle = "Share badge",
        caption = caption,
        url = url,
        fileStem = "Haraan_badge_${b.name.replace(' ', '_')}",
        onDismiss = onDismiss,
        cardWidth = 280.dp,
    ) { BadgeShareCard(b, "$t1 vs $t2", result) }
}

@Composable
private fun BadgeShareCard(b: MatchBadge, matchTitle: String, result: String) {
    val tier = artTier(b.tier)
    val accent = tierAccent(tier)
    val dark = Color(red = accent.red * 0.36f, green = accent.green * 0.36f, blue = accent.blue * 0.36f, alpha = 1f)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(200.dp).background(Brush.verticalGradient(listOf(accent, dark)))) {
            if (b.avatarCut.isNotBlank()) {
                AsyncImage(
                    model = b.avatarCut, contentDescription = null, contentScale = ContentScale.Fit, alignment = Alignment.BottomEnd,
                    modifier = Modifier.align(Alignment.BottomEnd).fillMaxWidth(0.6f).height(184.dp),
                )
            } else {
                Head(b, 110.dp, 3.dp, Modifier.align(Alignment.CenterEnd).padding(end = 18.dp))
            }
            BadgeArt(b, 124.dp, Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
            Text(
                tier.uppercase() + " BADGE UNLOCKED", color = Color.White.copy(alpha = 0.9f), fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp, modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            )
        }
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(b.label, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text(b.name, color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (b.description.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(b.description, color = Muted, fontSize = 12.5.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFF3F4F6)).padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(matchTitle, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (result.isNotBlank()) Text(result, color = Color(0xFF0F766E), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Scored on ", color = Muted, fontSize = 9.5.sp)
                Image(painterResource(R.drawable.haraan_logo), contentDescription = "Haraan", modifier = Modifier.height(13.dp))
            }
        }
    }
}

/**
 * The medal with a real metal glint: a thin, soft highlight that crosses it quickly at an
 * angle, clipped to the medal itself, then rests for a few seconds; as it passes the rim,
 * two small star sparkles flare and fade. Quick and rare is what makes metal look like
 * metal — a wide band crawling across forever is what made the old one look painted on.
 */
@Composable
private fun GlintingMedal(b: MatchBadge, medalSize: Dp, active: Boolean) {
    val glint = remember { Animatable(-0.4f) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        kotlinx.coroutines.delay(650)
        while (true) {
            glint.snapTo(-0.4f)
            glint.animateTo(1.4f, tween(2400, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
            kotlinx.coroutines.delay(2600)
        }
    }
    Box(
        Modifier
            .size(medalSize)
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val g = glint.value
                if (g > -0.35f && g < 1.35f) {
                    val w = size.width
                    val h = size.height
                    // A narrow diagonal streak, brightest in its middle, only where the medal is.
                    val cx = g * (w + h)
                    drawRect(
                        Brush.linearGradient(
                            0f to Color.Transparent,
                            0.42f to Color.White.copy(alpha = 0.0f),
                            0.5f to Color(0xFFFFFBEA).copy(alpha = 0.62f),
                            0.58f to Color.White.copy(alpha = 0.0f),
                            1f to Color.Transparent,
                            start = Offset(cx - w * 0.5f, cx - w * 0.5f - h * 0.5f),
                            end = Offset(cx + w * 0.1f, cx + w * 0.1f - h * 0.5f),
                        ),
                        blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop,
                    )
                    // Sparkles where the streak catches the rim.
                    listOf(Offset(0.30f, 0.20f), Offset(0.78f, 0.58f)).forEach { at ->
                        val reach = (at.x + at.y) * 0.62f
                        val k = (1f - kotlin.math.abs(g - reach) / 0.16f).coerceIn(0f, 1f)
                        if (k > 0f) sparkle(Offset(at.x * w, at.y * h), 11.dp.toPx() * k, k)
                    }
                }
            },
    ) { BadgeArt(b, medalSize) }
}

/** A four-point star of light, the shape a glint makes on polished metal. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.sparkle(c: Offset, r: Float, alpha: Float) {
    val path = androidx.compose.ui.graphics.Path().apply {
        val t = r * 0.16f
        moveTo(c.x, c.y - r)
        quadraticTo(c.x + t, c.y - t, c.x + r, c.y)
        quadraticTo(c.x + t, c.y + t, c.x, c.y + r)
        quadraticTo(c.x - t, c.y + t, c.x - r, c.y)
        quadraticTo(c.x - t, c.y - t, c.x, c.y - r)
        close()
    }
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f * alpha), Color.Transparent), center = c, radius = r * 0.9f),
        radius = r * 0.9f, center = c,
    )
    drawPath(path, Color.White.copy(alpha = alpha))
}
