package com.haraan.app.ui.membership

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.MembershipPromoConfig
import com.haraan.app.data.RemoteConfigStore
import com.haraan.app.data.membership.MembershipNav
import com.haraan.app.ui.Feel
import com.haraan.app.ui.pressable
import kotlinx.coroutines.delay

/**
 * Remembers that someone closed a banner, for as many days as /control says. Kept per offer, so
 * closing "join Pro" on the free plan doesn't also hide "upgrade to Hero" after they buy Pro.
 * Per phone, on purpose: a courtesy, not a rule.
 */
private object PromoSnooze {
    private const val PREFS = "membership_promo"

    private fun key(promo: MembershipPromoConfig) = "snoozed_until_${promo.kind}_${promo.planCode}"

    fun isSnoozed(context: Context, promo: MembershipPromoConfig): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(key(promo), 0L) > System.currentTimeMillis()

    fun snooze(context: Context, promo: MembershipPromoConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(key(promo), System.currentTimeMillis() + promo.snoozeDays * 86_400_000L).apply()
    }
}

/** The benefits people move up for lead; housekeeping (device slots, app icons) goes last. */
internal val LeadBenefits = listOf(
    "tracking.bowling_sessions", "ai.delivery_review", "insights.advanced_sports", "matches.live_commentary", "tournaments.active_hosted",
    "matches.camera_angles", "events.early_access", "venues.priority_booking_days", "ai.career_read",
)

/**
 * The membership banner at the top of the Actionboard. The server decides who sees what
 * (/control → Finance → Membership settings → Actionboard banner) and sends it in /api/config:
 *
 *  - free plan → every paid plan on sale (Pro and Hero), their cards fanned, each with its price;
 *  - Pro       → "Upgrade to Hero" with exactly the benefits Hero adds over Pro, in figures;
 *  - Hero      → nothing at all.
 *
 * Tap opens the Membership screen; ✕ hides that offer for the admin's number of days.
 */
@Composable
fun MembershipPromoBanner(modifier: Modifier = Modifier) {
    val promo = RemoteConfigStore.config.membershipPromo ?: return
    val context = LocalContext.current
    var visible by remember(promo.kind, promo.planCode) { mutableStateOf(!PromoSnooze.isSnoozed(context, promo)) }

    AnimatedVisibility(
        visible = visible,
        exit = shrinkVertically(tween(260)) + fadeOut(tween(180)),
    ) {
        PromoBody(promo, modifier, onClose = {
            PromoSnooze.snooze(context, promo)
            visible = false
        })
    }
}

@Composable
private fun PromoBody(promo: MembershipPromoConfig, modifier: Modifier, onClose: () -> Unit) {
    val tier = MemberTier.fromBadge(promo.planCode).takeIf { it.isMember } ?: MemberTier.PRO
    val stock = stockOf(tier)
    val shape = RoundedCornerShape(22.dp)

    // The cards slide in from the edge once, and one band of light crosses the banner.
    val slide = remember { Animatable(1f) }
    val sweep = remember { Animatable(-0.5f) }
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (started) return@LaunchedEffect
        started = true
        delay(180)
        slide.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 220f))
        sweep.animateTo(1.5f, tween(1300, easing = FastOutSlowInEasing))
    }

    Box(
        modifier
            .fillMaxWidth()
            .shadow(16.dp, shape, ambientColor = stock.shadow.copy(alpha = 0.18f), spotColor = stock.shadow.copy(alpha = 0.35f))
            .clip(shape)
            .background(Brush.linearGradient(stock.base, start = Offset.Zero, end = Offset.Infinite))
            .guilloche(stock.engrave.copy(alpha = stock.engrave.alpha * 0.7f))
            .drawWithContent {
                drawContent()
                val x = sweep.value * size.width
                val band = size.width * 0.35f
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.09f), Color.Transparent),
                        start = Offset(x - band, 0f),
                        end = Offset(x + band, size.height),
                    ),
                )
            }
            .border(1.dp, stock.edge, shape)
            .pressable(haptic = Feel.SELECT) { MembershipNav.open(promo.planCode) }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "${promo.title}. ${promo.body}. ${promo.cta}"
            },
    ) {
        if (promo.isUpgrade) {
            MiniCard(
                planName = promo.planName, tier = tier, stock = stock,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    // Below the ✕, so the close button never sits on the card.
                    .offset(x = 44.dp, y = 30.dp)
                    .graphicsLayer {
                        translationX = slide.value * 220.dp.toPx()
                        rotationZ = -10f + 6f * slide.value
                        rotationY = -18f
                        cameraDistance = 12f * density
                    },
            )
            UpgradeContent(promo, tier, stock)
        } else {
            // Every plan on offer, fanned: the first in front, the rest behind it.
            val offers = promo.plans.ifEmpty { listOf(com.haraan.app.data.PromoPlan(promo.planCode, promo.planName, promo.pricePaise, promo.interval)) }
            offers.asReversed().forEachIndexed { i, plan ->
                val depth = offers.size - 1 - i // 0 = front
                val t = MemberTier.fromBadge(plan.code).takeIf { it.isMember } ?: MemberTier.PRO
                MiniCard(
                    planName = plan.name, tier = t, stock = stockOf(t),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = (34 + depth * 6).dp, y = (depth * -26).dp)
                        .graphicsLayer {
                            translationX = slide.value * (220 + depth * 60).dp.toPx()
                            rotationZ = -12f + depth * 10f + 6f * slide.value
                            rotationY = -18f
                            cameraDistance = 12f * density
                        },
                )
            }
            JoinContent(promo, offers, tier, stock)
        }

        // Close: small, but a full 40dp target.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose)
                .semantics { contentDescription = "Hide for ${promo.snoozeDays} days" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Close, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(14.dp)) }
        }
    }
}

/** Free plan: the plans, their promise, and a price for each. */
@Composable
private fun JoinContent(promo: MembershipPromoConfig, offers: List<com.haraan.app.data.PromoPlan>, tier: MemberTier, stock: CardStock) {
    Column(Modifier.padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 118.dp)) {
        Text("HARAAN MEMBERSHIP", color = stock.foil, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            promo.title, color = stock.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp, lineHeight = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (promo.body.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(promo.body, color = stock.soft, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(12.dp))
        // A price per plan, each beside its own mark.
        Row(verticalAlignment = Alignment.CenterVertically) {
            offers.forEachIndexed { i, plan ->
                if (i > 0) {
                    Box(Modifier.padding(horizontal = 10.dp).width(1.dp).height(26.dp).background(stock.ink.copy(alpha = 0.16f)))
                }
                val t = MemberTier.fromBadge(plan.code).takeIf { it.isMember } ?: MemberTier.PRO
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MemberTierStyles.of(t)?.let {
                        Image(painterResource(it.mark), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Column {
                        Text(plan.name, color = stock.soft, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 12.sp)
                        Text(MembershipFormat.rupees(plan.pricePaise), color = stock.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            MembershipFormat.perInterval(offers.first().interval).removePrefix("/").let { "per $it" },
            color = stock.soft, fontSize = 10.5.sp,
        )
        Spacer(Modifier.height(12.dp))
        CtaPill(promo.cta, stock)
    }
}

/** Paid plan: the next plan up, and exactly what it adds over theirs. */
@Composable
private fun UpgradeContent(promo: MembershipPromoConfig, tier: MemberTier, stock: CardStock) {
    val extras = promo.extras
        .mapNotNull { f -> MembershipFormat.featureValue(f)?.let { f to it } }
        .sortedBy { (f, _) -> LeadBenefits.indexOf(f.key).let { if (it < 0) LeadBenefits.size else it } }
    val shown = extras.take(3)

    Column(Modifier.padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 18.dp)) {
        Column(Modifier.padding(end = 100.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MemberTierStyles.of(tier)?.let {
                    Image(painterResource(it.mark), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                }
                Text(
                    promo.currentPlanName?.let { "YOU'RE ON ${it.uppercase()}" } ?: "HARAAN ${promo.planName.uppercase()}",
                    color = stock.foil, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(promo.title, color = stock.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp, lineHeight = 22.sp, maxLines = 2)
            if (promo.body.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(promo.body, color = stock.soft, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(Modifier.height(10.dp))
        // What moving up adds — the server's comparison, in the plan's own figures.
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            shown.forEachIndexed { i, (f, value) ->
                if (i > 0) Box(Modifier.padding(start = 30.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    BenefitArt(f.key, stock.foil, 24.dp, imageUrl = f.imageUrl)
                    Spacer(Modifier.width(12.dp))
                    Text(f.name, color = stock.ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(if (value == "Included") "Added" else value, color = stock.foil, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        if (extras.size > shown.size) {
            Spacer(Modifier.height(6.dp))
            Text("+ ${extras.size - shown.size} more", color = stock.soft, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 2.dp))
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CtaPill(promo.cta, stock)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(MembershipFormat.rupees(promo.pricePaise), color = stock.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp)
                Text(MembershipFormat.perInterval(promo.interval).removePrefix("/").let { "per $it" }, color = stock.soft, fontSize = 10.5.sp, lineHeight = 12.sp)
            }
        }
    }
}

@Composable
private fun CtaPill(label: String, stock: CardStock) {
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(stock.foil)
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = stock.base.last(), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = stock.base.last(), modifier = Modifier.size(15.dp))
    }
}

/** A plan's member card at thumbnail size: its stock, engraving, mark and name. */
@Composable
internal fun MiniCard(planName: String, tier: MemberTier, stock: CardStock, modifier: Modifier = Modifier, width: androidx.compose.ui.unit.Dp = 150.dp) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .size(width = width, height = width / 1.586f)
            .shadow(14.dp, shape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.5f))
            .clip(shape)
            .background(Brush.linearGradient(stock.base.reversed(), start = Offset.Zero, end = Offset.Infinite))
            .guilloche(stock.engrave.copy(alpha = (stock.engrave.alpha * 1.6f).coerceAtMost(1f)))
            .border(1.dp, stock.foil.copy(alpha = 0.35f), shape),
    ) {
        val k = width.value / 150f
        Column(Modifier.padding((12 * k).dp)) {
            MemberTierStyles.of(tier)?.let {
                Image(painterResource(it.mark), contentDescription = null, modifier = Modifier.size((20 * k).dp))
            }
            Spacer(Modifier.height((16 * k).dp))
            Text(planName, color = stock.ink, fontSize = (17 * k).sp, fontWeight = FontWeight.Bold)
        }
    }
}
