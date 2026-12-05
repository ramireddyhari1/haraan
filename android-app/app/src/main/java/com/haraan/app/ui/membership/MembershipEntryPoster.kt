package com.haraan.app.ui.membership

import android.content.Context
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.haraan.app.data.MembershipPromoConfig
import com.haraan.app.data.PromoPlan
import com.haraan.app.data.RemoteConfigStore
import com.haraan.app.data.membership.MembershipNav
import com.haraan.app.ui.Feel
import com.haraan.app.ui.pressable

/** When each offer's poster last showed on this phone, so it keeps to the admin's "once every N days". */
private object PosterPacing {
    private const val PREFS = "membership_promo"

    private fun key(p: MembershipPromoConfig) = "poster_last_${p.kind}_${p.planCode}"

    fun due(context: Context, p: MembershipPromoConfig, everyDays: Int): Boolean {
        val last = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(key(p), 0L)
        return System.currentTimeMillis() - last >= everyDays * 86_400_000L
    }

    fun mark(context: Context, p: MembershipPromoConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(key(p), System.currentTimeMillis()).apply()
    }
}

/**
 * The full-screen membership poster that greets someone opening the Actionboard — a cinema-lobby
 * one-sheet over a blurred copy of itself, Dismiss at the top, and one button that fills up as a
 * timer before the poster steps aside on its own.
 *
 * Who sees what, how often and for how long are the admin's (/control → Finance → Membership
 * settings → Actionboard full-screen poster), sent in /api/config with the banner: free users the
 * join offer, Pro members the upgrade, Hero members nothing. With no uploaded poster, the app
 * draws one from the plan cards and the server's own prices and benefits.
 */
@Composable
fun MembershipEntryPoster(onFinished: () -> Unit = {}) {
    val promo = RemoteConfigStore.config.membershipPromo
    val everyDays = promo?.interstitialEveryDays
    if (promo == null || everyDays == null) {
        LaunchedEffect(Unit) { onFinished() }
        return
    }
    val context = LocalContext.current
    var open by remember(promo.kind, promo.planCode) { mutableStateOf(false) }

    LaunchedEffect(promo.kind, promo.planCode) {
        if (PosterPacing.due(context, promo, everyDays)) {
            PosterPacing.mark(context, promo)
            open = true
        } else {
            onFinished()
        }
    }
    if (!open) return

    // Dismissed or timed out hands over to whatever follows (the ActionBoard's full-screen ad);
    // tapping through to buy the plan does not.
    val done = { open = false; onFinished() }
    Dialog(
        onDismissRequest = done,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        PosterScreen(
            promo = promo,
            onDismiss = done,
            onAct = { open = false; MembershipNav.open(promo.planCode) },
        )
    }
}

@Composable
private fun PosterScreen(promo: MembershipPromoConfig, onDismiss: () -> Unit, onAct: () -> Unit) {
    val tier = MemberTier.fromBadge(promo.planCode).takeIf { it.isMember } ?: MemberTier.PRO
    val stock = stockOf(tier)

    val enter = remember { Animatable(0f) }
    val timer = remember { Animatable(0f) }
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (started) return@LaunchedEffect
        started = true
        enter.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 300f))
        if (promo.interstitialSeconds > 0) {
            timer.animateTo(1f, tween(promo.interstitialSeconds * 1000, easing = LinearEasing))
            onDismiss()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        // Backdrop: the poster itself, blurred and dimmed — or the plan's stage when there's none.
        if (promo.posterUrl != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AsyncImage(
                model = promo.posterUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(48.dp).graphicsLayer { alpha = 0.85f * enter.value },
            )
        } else {
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = enter.value }
                    .background(Brush.verticalGradient(listOf(stock.base.first(), Color.Black)))
                    .drawBehind {
                        drawCircle(
                            Brush.radialGradient(listOf(stock.foil.copy(alpha = 0.22f), Color.Transparent), center = Offset(size.width / 2, size.height * 0.4f), radius = size.width),
                            radius = size.width, center = Offset(size.width / 2, size.height * 0.4f),
                        )
                    },
            )
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f * enter.value)))

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                Text(
                    "Dismiss", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onDismiss).padding(horizontal = 10.dp, vertical = 10.dp),
                )
            }

            Spacer(Modifier.weight(1f))

            // The one-sheet.
            val shape = RoundedCornerShape(16.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f, matchHeightConstraintsFirst = false)
                    .graphicsLayer {
                        val s = 0.9f + 0.1f * enter.value
                        scaleX = s; scaleY = s
                        alpha = enter.value
                        translationY = (1f - enter.value) * 60.dp.toPx()
                    }
                    .shadow(28.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(shape)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                    .pressable(haptic = Feel.SELECT) { onAct() }
                    .semantics { contentDescription = "${promo.title}. ${promo.body}" },
            ) {
                if (promo.posterUrl != null) {
                    AsyncImage(model = promo.posterUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    DrawnPoster(promo, tier, stock)
                }
            }

            Spacer(Modifier.weight(1f))

            // The button doubles as the timer: its fill runs left to right, then the poster goes.
            val btn = RoundedCornerShape(14.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .graphicsLayer { alpha = enter.value }
                    .clip(btn)
                    .background(Color.White)
                    .pressable(haptic = Feel.SELECT) { onAct() },
                contentAlignment = Alignment.Center,
            ) {
                if (promo.interstitialSeconds > 0) {
                    Box(
                        Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(timer.value)
                            .background(stock.foil.copy(alpha = 0.55f)),
                    )
                }
                Text(promo.cta, color = Color(0xFF111111), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

/**
 * The poster the app draws when the admin hasn't uploaded one, laid out like a commercial
 * one-sheet: the plan's name in big metal letters, the price stated loudly, and the benefits in
 * the plan's own figures — Hero-only ones such as bowling sessions first. Every word and number
 * is the server's; nothing here is invented.
 */
@Composable
private fun DrawnPoster(promo: MembershipPromoConfig, tier: MemberTier, stock: CardStock) {
    val offers = promo.plans.ifEmpty { listOf(PromoPlan(promo.planCode, promo.planName, promo.pricePaise, promo.interval)) }
    val others = offers.filter { it.code != promo.planCode }
    val benefits = promo.extras
        .mapNotNull { f -> MembershipFormat.featureValue(f)?.let { f to it } }
        .sortedBy { (f, _) -> LeadBenefits.indexOf(f.key).let { if (it < 0) LeadBenefits.size else it } }
        .take(5)
    val metal = Brush.verticalGradient(
        listOf(androidx.compose.ui.graphics.lerp(stock.foil, Color.White, 0.55f), stock.foil, androidx.compose.ui.graphics.lerp(stock.foil, Color.Black, 0.35f)),
    )
    val per = MembershipFormat.perInterval(promo.interval)

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(stock.base, start = Offset.Zero, end = Offset.Infinite))
            .guilloche(stock.engrave.copy(alpha = stock.engrave.alpha * 0.6f))
            .drawBehind {
                // A spotlight on the name.
                drawCircle(
                    Brush.radialGradient(listOf(stock.foil.copy(alpha = 0.28f), Color.Transparent), center = Offset(size.width / 2, size.height * 0.2f), radius = size.width * 0.75f),
                    radius = size.width * 0.75f, center = Offset(size.width / 2, size.height * 0.2f),
                )
            },
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Eyebrow between two hairlines.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(28.dp).height(1.dp).background(stock.foil.copy(alpha = 0.6f)))
                Text(
                    if (promo.isUpgrade) "${promo.currentPlanName?.uppercase() ?: "YOUR PLAN"}  →  ${promo.planName.uppercase()}" else "HARAAN MEMBERSHIP",
                    color = stock.foil, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.6.sp,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
                Box(Modifier.width(28.dp).height(1.dp).background(stock.foil.copy(alpha = 0.6f)))
            }

            Spacer(Modifier.height(14.dp))
            MemberTierStyles.of(tier)?.let {
                Image(painterResource(it.mark), contentDescription = null, modifier = Modifier.size(42.dp))
            }
            Text(
                promo.planName.uppercase(),
                style = androidx.compose.ui.text.TextStyle(brush = metal),
                fontSize = 58.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp, lineHeight = 62.sp,
            )
            Text(
                if (promo.isUpgrade) promo.body.ifBlank { promo.title } else promo.title,
                color = stock.soft, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(12.dp))
            // The price, said plainly and loudly.
            Row(verticalAlignment = Alignment.Bottom) {
                Text(MembershipFormat.rupees(promo.pricePaise), color = stock.ink, fontSize = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp, lineHeight = 40.sp)
                Text(per, color = stock.soft, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 3.dp, bottom = 6.dp))
            }

            Spacer(Modifier.weight(1f))
            // What you get, in the plan's own figures.
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.28f))
                    .border(1.dp, stock.foil.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                benefits.forEachIndexed { i, (f, value) ->
                    if (i > 0) Box(Modifier.padding(start = 34.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        BenefitArt(f.key, stock.foil, 32.dp, imageUrl = f.imageUrl)
                        Spacer(Modifier.width(12.dp))
                        Text(f.name, color = stock.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Text(if (value == "Included") "Included" else value, color = stock.foil, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.weight(1f))
            if (others.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Or " + others.joinToString(" · ") { "${it.name} at ${MembershipFormat.rupees(it.pricePaise)}${MembershipFormat.perInterval(it.interval)}" },
                    color = stock.soft, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}




