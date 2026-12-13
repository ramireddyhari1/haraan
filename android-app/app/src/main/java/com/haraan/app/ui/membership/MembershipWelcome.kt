package com.haraan.app.ui.membership

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.membership.CataloguePlan
import com.haraan.app.data.membership.Membership
import com.haraan.app.ui.Feel
import com.haraan.app.ui.pressable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The dark the card is revealed against, per plan. */
private fun stageOf(tier: MemberTier): Color = when (tier) {
    MemberTier.HERO -> Color(0xFF0C0A07)
    MemberTier.PRO -> Color(0xFF050D24)
    MemberTier.REGULAR -> Color(0xFF0B1220)
}

/**
 * The moment a paid plan switches on. The lights go down, the member's new card rises face-down
 * under a single light, turns over to show their name and plan, and lands with one heavy tick and
 * a ring of light. Then the plan's best benefits arrive one at a time — real figures from the
 * catalogue — and one button takes them into the app. The card can be tilted with a finger.
 *
 * Shown only after the server has confirmed the plan is on; nothing here decides that.
 */
@Composable
fun MembershipWelcome(
    plan: CataloguePlan,
    membership: Membership?,
    holderName: String?,
    interval: String,
    onDone: () -> Unit,
    holderPortrait: String? = null,
) {
    val tier = MemberTier.fromBadge(plan.code).takeIf { it.isMember } ?: MemberTier.PRO
    val stock = stockOf(tier)
    val stage = stageOf(tier)
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val dim = remember { Animatable(0f) }
    val light = remember { Animatable(0f) }
    val rise = remember { Animatable(1f) }       // 1 = below the screen, 0 = in place
    val turn = remember { Animatable(180f) }     // rotationY: 180 = face down, 0 = face up
    val ring = remember { Animatable(0f) }
    val tiltX = remember { Animatable(0f) }
    val tiltY = remember { Animatable(0f) }
    var stage2 by remember { mutableStateOf(false) }
    var shown by remember { mutableIntStateOf(0) }
    var started by remember { mutableStateOf(false) }

    val highlights = remember(plan) {
        // The benefits people buy a plan for lead; housekeeping (device slots, app icons) never does.
        val lead = listOf(
            "ai.delivery_review", "insights.advanced_sports", "events.early_access",
            "venues.priority_booking_days", "tournaments.active_hosted", "matches.camera_angles", "ads.hidden",
        )
        plan.features
            .filterNot { it.key == "account.devices" || it.key.startsWith("app.icon") }
            .mapNotNull { f -> MembershipFormat.featureValue(f)?.let { f to it } }
            .sortedWith(compareBy({ (f, _) -> lead.indexOf(f.key).let { if (it < 0) lead.size else it } }, { (_, v) -> if (v == "Included") 1 else 0 }))
            .take(3)
    }

    BackHandler(onBack = onDone)

    LaunchedEffect(Unit) {
        if (started) return@LaunchedEffect
        started = true
        launch { dim.animateTo(1f, tween(380)) }
        launch { light.animateTo(1f, tween(900, delayMillis = 150, easing = LinearOutSlowInEasing)) }
        rise.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 260f))
        delay(120)
        turn.animateTo(0f, tween(720, easing = FastOutSlowInEasing))
        // It lands.
        view.performHapticFeedback(Feel.COMMIT)
        launch { ring.animateTo(1f, tween(900, easing = LinearOutSlowInEasing)) }
        delay(260)
        stage2 = true
        highlights.indices.forEach { i ->
            delay(if (i == 0) 380 else 170)
            shown = i + 1
            view.performHapticFeedback(Feel.TICK)
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = dim.value }
            .background(stage)
            // Swallow taps so nothing underneath is reachable during the moment.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        val w = constraints.maxWidth.toFloat()

        // One light from above, the colour of the plan's metal.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val cy = size.height * 0.33f
                    drawCircle(
                        Brush.radialGradient(
                            listOf(stock.foil.copy(alpha = 0.30f * light.value), Color.Transparent),
                            center = Offset(size.width / 2f, cy),
                            radius = size.width * 0.95f,
                        ),
                        radius = size.width * 0.95f,
                        center = Offset(size.width / 2f, cy),
                    )
                    // The landing ring.
                    if (ring.value in 0.001f..0.999f) {
                        drawCircle(
                            color = stock.foil.copy(alpha = 0.55f * (1f - ring.value)),
                            radius = size.width * (0.35f + 0.9f * ring.value),
                            center = Offset(size.width / 2f, cy),
                            style = Stroke(width = (2.5f * (1f - ring.value) + 0.5f) * density),
                        )
                    }
                },
        )

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.55f))

            // ── The card ──
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = rise.value * size.height * 3.2f
                        rotationZ = -7f * rise.value
                        val s = 0.82f + 0.18f * (1f - rise.value)
                        scaleX = s; scaleY = s
                        rotationY = turn.value + tiltY.value
                        rotationX = tiltX.value
                        cameraDistance = 16f * density
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = {
                                scope.launch { tiltX.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
                                scope.launch { tiltY.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
                            },
                        ) { change, drag ->
                            change.consume()
                            scope.launch {
                                tiltY.snapTo((tiltY.value + drag.x / w * 60f).coerceIn(-22f, 22f))
                                tiltX.snapTo((tiltX.value - drag.y / w * 60f).coerceIn(-18f, 18f))
                            }
                        }
                    },
            ) {
                if (turn.value > 90f) {
                    CardBack(tier, stock, Modifier.graphicsLayer { rotationY = 180f })
                } else {
                    MemberCard(
                        plan = plan,
                        tier = tier,
                        interval = interval,
                        isCurrent = true,
                        membership = membership,
                        holderName = holderName,
                        portraitUrl = holderPortrait,
                        // The light on the laminate follows the finger once it's in hand.
                        offset = { -tiltY.value / 40f },
                    )
                }
            }

            Spacer(Modifier.height(36.dp))

            // ── The words ──
            AnimatedVisibility(
                visible = stage2,
                enter = fadeIn(tween(420)) + slideInVertically(tween(420)) { it / 3 },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text("WELCOME TO", color = stock.foil, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(plan.name, color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Everything in ${plan.name} is unlocked now.",
                        color = Color.White.copy(alpha = 0.62f), fontSize = 14.sp, textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(26.dp))
            Column(Modifier.fillMaxWidth()) {
                highlights.forEachIndexed { i, (f, value) ->
                    AnimatedVisibility(
                        visible = shown > i,
                        enter = fadeIn(tween(260)) + slideInVertically(spring(dampingRatio = 0.7f, stiffness = 420f)) { it },
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BenefitArt(f.key, stock.foil, 32.dp, imageUrl = f.imageUrl)
                            Spacer(Modifier.width(14.dp))
                            Text(f.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(
                                if (value == "Included") "On" else value,
                                color = stock.foil, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            AnimatedVisibility(
                visible = shown >= highlights.size && stage2,
                enter = fadeIn(tween(360)) + slideInVertically(tween(360)) { it / 2 },
            ) {
                Box(
                    Modifier
                        .pressable(haptic = Feel.SELECT) { onDone() }
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(stock.foil),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Start using ${plan.name}", color = stage, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** The face-down side: the plan's stock, its engraving, and the mark in the middle. */
@Composable
private fun CardBack(tier: MemberTier, stock: CardStock, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1.586f)
            .clip(shape)
            .background(Brush.linearGradient(stock.base, start = Offset.Infinite, end = Offset.Zero))
            .guilloche(stock.engrave),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MemberTierStyles.of(tier)?.let {
                Image(painterResource(it.mark), contentDescription = null, modifier = Modifier.size(60.dp))
                Spacer(Modifier.height(12.dp))
            }
            Text("HARAAN", color = stock.soft, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
        }
    }
}
