package com.haraan.app.ui.membership

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CardMembership
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Scoreboard
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.Stadium
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.membership.CataloguePlan
import com.haraan.app.data.membership.Membership
import com.haraan.app.data.membership.MembershipNav
import com.haraan.app.data.membership.PlanFeature
import com.haraan.app.ui.Feel
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * What a plan's member card is made of. Free is pale card stock with slate engraving; Pro is
 * Haraan navy with silver-blue engraving; Hero is onyx with gold. The engraving is a guilloché
 * rosette — the security pattern on banknotes and old club cards — drawn, not an image.
 */
@Immutable
internal data class CardStock(
    val base: List<Color>,
    val engrave: Color,
    val ink: Color,
    val soft: Color,
    val foil: Color,
    val edge: Color,
    val shadow: Color,
    /** The plan's colour on the white page below the card. */
    val accent: Color,
)

private val FreeStock = CardStock(
    base = listOf(Color(0xFFFBFCFE), Color(0xFFEEF2F7), Color(0xFFE2E8F0)),
    engrave = Color(0xFF64748B).copy(alpha = 0.13f),
    ink = HaraanColors.TextPrimary,
    soft = HaraanColors.TextSecondary,
    foil = HaraanColors.TextPrimary,
    edge = Color(0xFFD5DCE6),
    shadow = Color(0xFF0F172A),
    accent = HaraanColors.EventsBlue,
)

private val ProStock = CardStock(
    base = MemberTierStyles.Pro.band,
    engrave = MemberTierStyles.Pro.metal.copy(alpha = 0.16f),
    ink = Color.White,
    soft = Color.White.copy(alpha = 0.62f),
    foil = MemberTierStyles.Pro.metal,
    edge = Color.White.copy(alpha = 0.10f),
    shadow = Color(0xFF102A66),
    accent = Color(0xFF1E40AF),
)

private val HeroStock = CardStock(
    base = MemberTierStyles.Hero.band,
    engrave = MemberTierStyles.Hero.metal.copy(alpha = 0.17f),
    ink = Color(0xFFF7F2E8),
    soft = Color(0xFFF7F2E8).copy(alpha = 0.58f),
    foil = MemberTierStyles.Hero.metal,
    edge = MemberTierStyles.Hero.metal.copy(alpha = 0.22f),
    shadow = Color.Black,
    accent = MemberTierStyles.Hero.accent,
)

internal fun stockOf(tier: MemberTier): CardStock = when (tier) {
    MemberTier.PRO -> ProStock
    MemberTier.HERO -> HeroStock
    MemberTier.REGULAR -> FreeStock
}

private fun tierOf(plan: CataloguePlan): MemberTier =
    if (plan.rank > 0) MemberTier.fromBadge(plan.code) else MemberTier.REGULAR

/** "₹99" + "/month", "₹0" for the free plan, or null when the plan isn't on sale at [interval]. */
private fun priceOf(plan: CataloguePlan, interval: String): Pair<String, String?>? {
    if (plan.isDefault) return MembershipFormat.rupees(0) to null
    val price = MembershipFormat.priceFor(plan, interval) ?: return null
    return MembershipFormat.rupees(price.amountPaise) to MembershipFormat.perInterval(price.interval)
}

/** The one date printed on the member's own card, as a card would print it. Null when there's none. */
private fun cardFact(m: Membership): Pair<String, String>? {
    if (m.attention == "payment_failed") return "STATUS" to "Paused"
    val sub = m.subscription ?: return null
    return when {
        sub.provider == "admin" -> MembershipFormat.date(sub.endsAt)?.let { "VALID TILL" to it }
        sub.cancelAtPeriodEnd -> MembershipFormat.date(sub.endsAt)?.let { "ENDS" to it }
        else -> MembershipFormat.date(sub.renewsAt)?.let { "RENEWS" to it }
    }
}

/**
 * The plans as a hand of member cards: swipe (or tap a name) and the next card turns into place,
 * the page below takes on that plan's colour, and every benefit line turns over to that plan's
 * figure. Every name, figure and price is the server's.
 */
@Composable
fun PlanShowcase(
    plans: List<CataloguePlan>,
    membership: Membership?,
    interval: String,
    signedIn: Boolean,
    selectedCode: String?,
    onSelect: (String) -> Unit,
    holderName: String?,
    terms: @Composable () -> Unit,
    /** The member's AI player avatar, printed on their own card. Null = the card stays as it is. */
    holderPortrait: String? = null,
    modifier: Modifier = Modifier,
) {
    if (plans.isEmpty()) return
    val selectedIndex = plans.indexOfFirst { it.code == selectedCode }.takeIf { it >= 0 } ?: 0
    val selected = plans[selectedIndex]
    val currentCode = membership?.plan?.code ?: plans.firstOrNull { it.isCurrent }?.code
    val isCurrent = membership != null && selected.code == currentCode

    val pager = rememberPagerState(initialPage = selectedIndex) { plans.size }
    val view = LocalView.current

    // A swipe settles on a card → that plan is the selection.
    LaunchedEffect(pager.settledPage) {
        val code = plans.getOrNull(pager.settledPage)?.code ?: return@LaunchedEffect
        if (code != selectedCode) {
            view.performHapticFeedback(Feel.SELECT)
            onSelect(code)
        }
    }
    // A selection made elsewhere (a name tapped, a locked app icon) → turn to that card.
    LaunchedEffect(selectedIndex) {
        if (pager.currentPage != selectedIndex && !pager.isScrollInProgress) pager.animateScrollToPage(selectedIndex)
    }

    val cardTier = { p: CataloguePlan ->
        if (membership != null && p.code == currentCode) MemberTier.planOf(membership) else tierOf(p)
    }
    val accent by animateColorAsState(
        stockOf(cardTier(selected)).accent,
        spring(stiffness = Spring.StiffnessMediumLow),
        label = "plan-accent",
    )

    Column(modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 28.dp),
            pageSpacing = 14.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val plan = plans[page]
            MemberCard(
                plan = plan,
                tier = cardTier(plan),
                interval = interval,
                isCurrent = membership != null && plan.code == currentCode,
                membership = membership,
                holderName = holderName,
                portraitUrl = holderPortrait,
                offset = { (pager.currentPage - page) + pager.currentPageOffsetFraction },
            )
        }

        // One card (a member on the top plan) needs no names to pick between.
        if (plans.size > 1) {
            Spacer(Modifier.height(18.dp))
            PlanNames(plans, selectedIndex, currentCode.takeIf { membership != null }, accent, onSelect)
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(18.dp))
            terms()

            AnimatedVisibility(
                visible = isCurrent && membership != null,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(tween(120)),
            ) {
                membership?.let { CurrentPlanDetails(it, accent) }
            }

            Spacer(Modifier.height(24.dp))
            Benefits(
                plans = plans,
                plan = selected,
                accent = accent,
                yours = plans.firstOrNull { it.code == currentCode }?.features?.takeIf { signedIn && membership != null && !isCurrent },
                afterCancel = MembershipFormat.ctaFor(selected, membership, interval, signedIn) == MembershipFormat.Cta.IncludedAfterCancel,
            )
        }
    }
}

// ─────────────────────────────── The card ───────────────────────────────

@Composable
internal fun MemberCard(
    plan: CataloguePlan,
    tier: MemberTier,
    interval: String,
    isCurrent: Boolean,
    membership: Membership?,
    holderName: String?,
    /** The member's AI player avatar; shown only on their own card, and only when they have one. */
    portraitUrl: String? = null,
    /** How far this card is from resting in place, -1..1 — drives its turn and the light on it. */
    offset: () -> Float = { 0f },
) {
    val stock = stockOf(tier)
    val shape = RoundedCornerShape(20.dp)
    // Light catches the card once as it arrives, then only moves when the card does.
    val sweep = remember { Animatable(-0.6f) }
    LaunchedEffect(Unit) { sweep.animateTo(1.6f, tween(1500, delayMillis = 250, easing = FastOutSlowInEasing)) }

    val offsetOf = offset

    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val o = offsetOf().coerceIn(-1f, 1f)
                rotationY = o * 14f
                cameraDistance = 14f * density
                val s = 1f - 0.07f * abs(o)
                scaleX = s; scaleY = s
                alpha = 1f - 0.35f * abs(o)
            }
            .aspectRatio(1.586f)
            .shadow(22.dp, shape, ambientColor = stock.shadow.copy(alpha = 0.18f), spotColor = stock.shadow.copy(alpha = 0.38f))
            .clip(shape)
            .background(Brush.linearGradient(stock.base, start = Offset.Zero, end = Offset.Infinite))
            .guilloche(stock.engrave)
            .drawWithContent {
                drawContent()
                // A soft band of light across the laminate, carried by the swipe.
                val x = (sweep.value + offsetOf() * 0.8f) * size.width
                val band = size.width * 0.45f
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = if (tier == MemberTier.REGULAR) 0.55f else 0.10f), Color.Transparent),
                        start = Offset(x - band, 0f),
                        end = Offset(x + band, size.height),
                    ),
                )
            }
            .border(1.dp, stock.edge, shape)
            .semantics { contentDescription = "${plan.name} membership card" + if (isCurrent) ", your plan" else "" },
    ) {
        // Their player avatar, background removed, set inside the engraved rosette ring on the
        // right — the same centre the guilloché is drawn around — on a soft light in the plan's
        // metal so dark hair never melts into a dark card. No frame.
        val portrait = portraitUrl?.takeIf { isCurrent }
        if (portrait != null) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.matchParentSize()) {
                val d = maxHeight * 0.56f
                Box(
                    Modifier
                        .offset(x = maxWidth * 0.84f - d / 2, y = maxHeight * 0.42f - d / 2)
                        .size(d)
                        // A soft light that fades out to nothing — no hard circle edge.
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    stock.foil.copy(alpha = if (tier == MemberTier.REGULAR) 0.20f else 0.30f),
                                    stock.foil.copy(alpha = 0.08f),
                                    Color.Transparent,
                                ),
                            ),
                            CircleShape,
                        ),
                ) {
                    coil.compose.AsyncImage(
                        model = portrait,
                        contentDescription = "Player avatar",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = d * 0.04f)
                            // The shoulders dissolve into the card instead of being cut off.
                            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to Color.Black, 0.62f to Color.Black, 1f to Color.Transparent,
                                    ),
                                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                                )
                            },
                    )
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MemberTierStyles.of(tier)?.let {
                    Image(painterResource(it.mark), contentDescription = null, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Spacer(Modifier.weight(1f))
                Text("HARAAN", color = stock.soft, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.2.sp)
            }

            Spacer(Modifier.weight(1f))
            Text(plan.name, color = stock.ink, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, lineHeight = 32.sp)
            if (isCurrent) {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(stock.foil))
                    Spacer(Modifier.width(6.dp))
                    Text("Your plan", color = stock.foil, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.weight(1f))

            Row(verticalAlignment = Alignment.Bottom) {
                val name = holderName?.trim()?.takeIf { it.isNotEmpty() && isCurrent }
                val price = priceOf(plan, interval)
                val gifted = isCurrent && membership?.subscription?.provider == "admin"
                val fact = if (isCurrent) membership?.let(::cardFact) else null
                Column(Modifier.weight(1f)) {
                    when {
                        name == null && gifted -> {
                            CardLabel("PLAN", stock)
                            Text("Complimentary", color = stock.foil, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        name != null -> {
                            CardLabel("MEMBER", stock)
                            Text(
                                name.uppercase(), color = stock.foil, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.4.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        price != null -> {
                            CardLabel("PRICE", stock)
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(price.first, color = stock.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                price.second?.let {
                                    Text(it, color = stock.soft, fontSize = 12.sp, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
                                }
                            }
                        }
                        else -> {
                            CardLabel("PRICE", stock)
                            Text("Not on sale yet", color = stock.soft, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                if (fact != null) {
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        CardLabel(fact.first, stock)
                        Text(
                            fact.second.uppercase(),
                            color = if (fact.second == "Paused") HaraanColors.Danger else stock.ink,
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CardLabel(text: String, stock: CardStock) {
    Text(text, color = stock.soft, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
}

/**
 * Banknote engraving: a rosette of phase-shifted rings off the right edge and a fan of wave lines
 * along the bottom. Paths are built once per size, so swiping never rebuilds them.
 */
internal fun Modifier.guilloche(color: Color): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val rosette = Path()
    val cx = w * 0.84f
    val cy = h * 0.42f
    val r = h * 0.66f
    val steps = 220
    for (k in 0 until 26) {
        val base = r * (0.42f + 0.019f * k)
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * 2f * PI.toFloat()
            val rr = base + r * 0.06f * sin(9f * t + k * 0.24f)
            val x = cx + rr * cos(t)
            val y = cy + rr * sin(t)
            if (i == 0) rosette.moveTo(x, y) else rosette.lineTo(x, y)
        }
    }
    val waves = Path()
    for (k in 0 until 12) {
        val y0 = h * 0.70f + k * h * 0.024f
        for (i in 0..120) {
            val x = w * i / 120f
            val y = y0 + sin((x / w) * 2f * PI.toFloat() * 1.6f + k * 0.38f) * h * 0.035f
            if (i == 0) waves.moveTo(x, y) else waves.lineTo(x, y)
        }
    }
    val hair = Stroke(width = 0.6.dp.toPx())
    onDrawBehind {
        drawPath(rosette, color, style = hair)
        drawPath(waves, color.copy(alpha = color.alpha * 0.75f), style = hair)
    }
}

/** The plans by name under the cards — a control you can tap as well as swipe. */
@Composable
private fun PlanNames(
    plans: List<CataloguePlan>,
    selectedIndex: Int,
    currentCode: String?,
    accent: Color,
    onSelect: (String) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        plans.forEachIndexed { i, plan ->
            val on = i == selectedIndex
            val ink by animateColorAsState(if (on) HaraanColors.TextPrimary else HaraanColors.TextMuted, label = "name-ink")
            val bar by animateDpAsState(if (on) 18.dp else 0.dp, spring(dampingRatio = 0.7f, stiffness = 500f), label = "name-bar")
            val isYours = plan.code == currentCode
            Column(
                Modifier
                    .pressable(haptic = if (on) null else Feel.SELECT) { if (!on) onSelect(plan.code) }
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .semantics {
                        role = Role.Tab
                        selected = on
                        contentDescription = plan.name + if (isYours) ", your plan" else ""
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(plan.name, color = ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold)
                    if (isYours) {
                        Spacer(Modifier.width(5.dp))
                        Box(Modifier.size(5.dp).clip(CircleShape).background(HaraanColors.EventsBlue))
                    }
                }
                Spacer(Modifier.height(5.dp))
                Box(Modifier.width(bar).height(3.dp).clip(CircleShape).background(accent))
            }
        }
    }
}

// ─────────────────────────────── Benefits ───────────────────────────────

/**
 * A benefit's picture: the real photo or app screenshot an admin uploaded for it in /control →
 * Member features, as a rounded thumbnail. Without one — or while it loads, or if it fails — its
 * line icon in the plan's metal. Never clip-art or 3D emoji: those read as generated.
 */
@Composable
internal fun BenefitArt(
    key: String,
    tint: Color,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
) {
    if (imageUrl == null) {
        Box(modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(iconFor(key), contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.75f))
        }
        return
    }
    // A photo needs more room than an icon to be read.
    val thumb = size + 16.dp
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.size(thumb).clip(shape).background(tint.copy(alpha = 0.12f)).border(1.dp, tint.copy(alpha = 0.25f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(iconFor(key), contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.6f))
        coil.compose.AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

internal fun iconFor(key: String): ImageVector = when (key) {
    "ads.hidden" -> Icons.Outlined.Block
    "ai.career_read" -> Icons.Outlined.AutoGraph
    "ai.delivery_review" -> Icons.Outlined.SlowMotionVideo
    "account.devices" -> Icons.Outlined.Devices
    "matches.see_viewers" -> Icons.Outlined.Visibility
    "matches.shot_plotting" -> Icons.Outlined.TrackChanges
    "matches.shot_types" -> Icons.Outlined.SportsCricket
    "matches.live_commentary" -> Icons.Outlined.Mic
    "app.icon_pro", "app.icon_hero" -> Icons.Outlined.Apps
    "events.early_access" -> Icons.Outlined.ConfirmationNumber
    "venues.priority_booking_days" -> Icons.Outlined.EventAvailable
    "rewards.ad_unlock_skip" -> Icons.Outlined.FastForward
    "rewards.member_programs" -> Icons.Outlined.CardMembership
    "rewards.offers_per_match" -> Icons.Outlined.LocalOffer
    "rewards.bonus_xp_boost" -> Icons.Outlined.Bolt
    "tournaments.active_hosted" -> Icons.Outlined.EmojiEvents
    "matches.camera_angles" -> Icons.Outlined.Videocam
    "insights.advanced_sports" -> Icons.Outlined.Insights
    "tracking.clip_upload" -> Icons.Outlined.CloudUpload
    "tracking.bowling_sessions" -> Icons.Outlined.Speed
    "profile.member_badge" -> Icons.Outlined.Verified
    "support.priority" -> Icons.Outlined.SupportAgent
    else -> when (MemberArea.of(key)) {
        MemberArea.EVERYWHERE -> Icons.Outlined.Public
        MemberArea.EVENTS -> Icons.Outlined.ConfirmationNumber
        MemberArea.PULSE -> if (key.contains("book") || key.contains("priority")) Icons.Outlined.EventAvailable else Icons.Outlined.Stadium
        MemberArea.ACTIONBOARD -> Icons.Outlined.Scoreboard
        MemberArea.ACCOUNT -> Icons.Outlined.Person
    }
}

/**
 * What the plan gets you, as one card of icons: each benefit is a glyph with its name under it and
 * this plan's figure in the plan's colour. Tap one and what it does opens right under its row,
 * pointing at it. Lines this plan doesn't include are gathered into one quiet sentence after the
 * card, so the grid is the plan, not a spreadsheet of what's missing.
 */
@Composable
private fun Benefits(
    plans: List<CataloguePlan>,
    plan: CataloguePlan,
    accent: Color,
    yours: List<PlanFeature>?,
    afterCancel: Boolean,
) {
    val sections = PlanSheet.of(plan.features, yours)
    val has = sections.flatMap { s -> s.rows.filter { it.included }.map { s.area to it } }
    val lacks = sections.flatMap { it.rows }.filterNot { it.included }
    val described = plan.features.associate { it.key to it.description?.takeIf { d -> d.isNotBlank() } }
    val pictures = plan.features.associate { it.key to it.imageUrl }
    val order = { code: String -> plans.indexOfFirst { it.code == code } }
    // One benefit open at a time; turning to another plan closes it.
    var openKey by remember(plan.code) { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth().animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))) {
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(HaraanColors.Surface)
                .border(1.dp, HaraanColors.BorderLight, shape),
        ) {
            // The card's head: the plan's name in its colour, like the plan headers it's modelled on.
            AnimatedContent(
                targetState = plan,
                contentKey = { it.code },
                transitionSpec = {
                    val up = order(targetState.code) > order(initialState.code)
                    (slideInVertically(tween(260)) { h -> if (up) h / 3 else -h / 3 } + fadeIn(tween(220)))
                        .togetherWith(slideOutVertically(tween(180)) { h -> if (up) -h / 3 else h / 3 } + fadeOut(tween(120)))
                        .using(SizeTransform(clip = false))
                },
                label = "benefits-head",
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp),
            ) { p ->
                Column {
                    Text(
                        if (p.isDefault) "What's free" else "What ${p.name} gets you",
                        color = HaraanColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp,
                    )
                    p.tagline?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(2.dp))
                        Text(it, color = HaraanColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(HaraanColors.Hairline))

            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)) {
                // As many columns as fit a two-line name comfortably: 4 on most phones, 5 on wide ones.
                val cols = (maxWidth / 86.dp).toInt().coerceIn(3, 5)
                Column {
                    has.chunked(cols).forEach { chunk ->
                        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max)) {
                            chunk.forEach { (_, row) ->
                                key(row.key) {
                                    BenefitCell(
                                        row = row,
                                        accent = accent,
                                        imageUrl = pictures[row.key],
                                        open = openKey == row.key,
                                        onTap = { openKey = if (openKey == row.key) null else row.key },
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                    )
                                }
                            }
                            repeat(cols - chunk.size) { Spacer(Modifier.weight(1f)) }
                        }
                        val opened = chunk.indexOfFirst { it.second.key == openKey }
                        // Keeps the last opened benefit drawn while its panel folds away.
                        var shown by remember { mutableStateOf<Pair<Int, Pair<MemberArea, PlanSheetRow>>?>(null) }
                        if (opened >= 0) shown = opened to chunk[opened]
                        AnimatedVisibility(
                            visible = opened >= 0,
                            enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                            exit = shrinkVertically(tween(170)) + fadeOut(tween(110)),
                        ) {
                            shown?.let { (col, entry) ->
                                BenefitDetail(
                                    area = entry.first,
                                    row = entry.second,
                                    description = described[entry.second.key],
                                    accent = accent,
                                    pointAt = (col + 0.5f) / cols,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (lacks.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                "Not in ${plan.name}: " + lacks.joinToString(", ") { it.name } + ".",
                color = HaraanColors.TextMuted, fontSize = 12.5.sp, lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        if (afterCancel) {
            Spacer(Modifier.height(8.dp))
            Text(
                "You'd move here if you cancel.", color = HaraanColors.TextSecondary, fontSize = 12.5.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/** One benefit in the grid: its glyph, its name, and this plan's figure when it's more than "included". */
@Composable
private fun BenefitCell(
    row: PlanSheetRow,
    accent: Color,
    imageUrl: String?,
    open: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wash by animateColorAsState(if (open) accent.copy(alpha = 0.09f) else Color.Transparent, label = "cell-wash")
    Column(
        modifier
            .padding(2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(wash)
            .pressable(haptic = Feel.SELECT, onClick = onTap)
            .padding(horizontal = 4.dp, vertical = 12.dp)
            .semantics {
                role = Role.Button
                contentDescription = row.name + (row.value?.takeIf { it != "Included" }?.let { ", $it" } ?: "") +
                    if (row.gain) ", new for you" else ""
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            BenefitArt(row.key, accent, 30.dp, imageUrl = imageUrl)
            // Something this plan adds that the member's own plan doesn't have at all.
            if (row.gain) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-4).dp)
                        .size(15.dp)
                        .clip(CircleShape)
                        .background(HaraanColors.Surface)
                        .padding(1.5.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(9.dp))
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            row.name,
            color = HaraanColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 15.sp,
            // Three lines: "Unlock rewards without ads" is cut at two on a 4-column phone.
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        AnimatedContent(
            targetState = row.value?.takeIf { it != "Included" },
            transitionSpec = {
                (slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(200)))
                    .togetherWith(slideOutVertically(tween(160)) { -it / 2 } + fadeOut(tween(120)))
                    .using(SizeTransform(clip = false))
            },
            label = "benefit-value",
        ) { value ->
            if (value != null) {
                Text(
                    value,
                    color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

/** What an opened benefit does, under its row, with a notch pointing up at the one tapped. */
@Composable
private fun BenefitDetail(
    area: MemberArea,
    row: PlanSheetRow,
    description: String?,
    accent: Color,
    /** Where the tapped cell's centre sits across the row, 0..1. */
    pointAt: Float,
) {
    val fill = accent.copy(alpha = 0.08f)
    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp).padding(bottom = 8.dp)) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(7.dp)) {
            val x = size.width * pointAt
            val notch = Path().apply {
                moveTo(x - 8.dp.toPx(), size.height)
                lineTo(x, 0f)
                lineTo(x + 8.dp.toPx(), size.height)
                close()
            }
            drawPath(notch, fill)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(fill)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(
                area.title.uppercase(),
                color = HaraanColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp,
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.name, color = HaraanColors.TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                row.value?.let {
                    Spacer(Modifier.width(10.dp))
                    Text(it, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            description?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = HaraanColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
            }
            row.yours?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    it,
                    color = if (row.gain) accent else HaraanColors.TextMuted,
                    fontSize = 12.sp, fontWeight = if (row.gain) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

// ─────────────────────────── Your plan, in use ───────────────────────────

/**
 * Where the member stands on their own plan, laid out like a plan picker: each monthly quota is a
 * tile with its count and a meter, and the insight sports are a strip with a way in. The date is
 * on the card.
 */
@Composable
private fun CurrentPlanDetails(m: Membership, accent: Color) {
    val showStatus = m.attention == null && cardFact(m) == null
    val usage = m.entitlements.filter { MembershipFormat.usageLine(it) != null }
    val change = m.scheduledChange?.let { c ->
        val on = MembershipFormat.date(c.startsAt)
        if (on != null && c.plan.name != null) "Switching to ${c.plan.name} on $on." else null
    }
    if (!showStatus && change == null && m.insightSports == null && usage.isEmpty()) return

    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(HaraanColors.Surface)
            .border(1.dp, HaraanColors.BorderLight, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showStatus) {
            Text(
                MembershipFormat.statusLine(m), color = HaraanColors.TextSecondary, fontSize = 13.5.sp, lineHeight = 19.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        change?.let {
            Text(
                it, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }

        // Two quotas sit side by side; a lone one, or an odd last one, takes the full width.
        usage.chunked(2).forEach { pair ->
            Row(
                Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { f -> QuotaTile(f, accent, Modifier.weight(1f).fillMaxHeight()) }
            }
        }

        m.insightSports?.let { sports -> InsightsStrip(sports, accent) }
    }
}

/** A monthly quota as a tile: its name in small caps, the count large, and how much is left. */
@Composable
private fun QuotaTile(f: PlanFeature, accent: Color, modifier: Modifier = Modifier) {
    val used = f.used ?: 0
    val limit = f.limit?.takeIf { !f.unlimited && it > 0 }
    val full = limit != null && used >= limit
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .border(1.dp, HaraanColors.BorderLight, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { contentDescription = f.name + ", " + MembershipFormat.usageLine(f).orEmpty() },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                f.name.uppercase(),
                color = HaraanColors.TextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            BenefitArt(f.key, accent, 20.dp)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                used.toString(),
                color = if (full) HaraanColors.Warning else HaraanColors.TextPrimary,
                fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp,
            )
            Text(
                if (limit != null) " of $limit" else " used",
                color = HaraanColors.TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
        Text(
            if (limit != null) "used this month" else "this month · unlimited",
            color = HaraanColors.TextMuted, fontSize = 12.sp,
        )
        if (limit != null) {
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(10.dp))
            val fraction = (used.toFloat() / limit).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(HaraanColors.Hairline)) {
                if (fraction > 0f) {
                    Box(
                        Modifier.fillMaxWidth(fraction).height(4.dp).clip(CircleShape)
                            .background(if (full) HaraanColors.Warning else accent),
                    )
                }
            }
        }
    }
}

/** The member's insight sports as a strip with a way in, tinted in the plan's colour. */
@Composable
private fun InsightsStrip(sports: com.haraan.app.data.membership.InsightSportsStatus, accent: Color) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.10f), accent.copy(alpha = 0.03f))))
            .pressable { MembershipNav.openInsightSports() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tile = RoundedCornerShape(11.dp)
        Box(
            Modifier.size(40.dp).clip(tile).background(HaraanColors.Surface).border(1.dp, accent.copy(alpha = 0.25f), tile),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Insights, null, tint = accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Advanced insights", color = HaraanColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(InsightSportPicker.summary(sports), color = HaraanColors.TextSecondary, fontSize = 12.5.sp)
        }
        Text(
            when (sports.mode) {
                "choose" -> if (sports.selected.isEmpty()) "Choose sports" else "Change"
                "all" -> "View"
                else -> "See sports"
            },
            color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = accent, modifier = Modifier.size(20.dp))
    }
}
