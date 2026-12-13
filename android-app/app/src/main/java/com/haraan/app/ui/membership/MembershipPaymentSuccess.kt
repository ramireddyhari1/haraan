package com.haraan.app.ui.membership

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.ui.Feel
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What Razorpay just told us was paid — shown on the success screen while the server switches the plan on. */
data class PaidReceipt(
    val planName: String,
    val planCode: String?,
    val amountPaise: Long,
    val interval: String,
)

/**
 * The beat right after Razorpay says "paid", the way delivery apps do it: the screen goes white,
 * a green disc pops in, the tick draws itself, a ring ripples out, and the amount is read back.
 * While the server confirms the plan, one quiet line says it's being switched on.
 *
 * [onTickDone] fires once the tick has had its moment (~1.7 s), so the caller can hand over to
 * the card reveal as soon as the plan is also confirmed. [onDone] is the button shown only when
 * there's nothing further to reveal (a plan that starts later, or a confirmation still pending).
 */
@Composable
fun MembershipPaymentSuccess(
    receipt: PaidReceipt,
    phase: CheckoutPhase,
    onTickDone: () -> Unit,
    onDone: () -> Unit,
) {
    val view = LocalView.current
    val green = HaraanColors.Success

    val bg = remember { Animatable(0f) }
    val pop = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    val ripple = remember { Animatable(0f) }
    val words = remember { Animatable(0f) }

    // Nothing behind it is reachable while it's up; back only closes it once there's a Done.
    val finished = phase is CheckoutPhase.Succeeded && phase.startsOn != null || phase == CheckoutPhase.StillConfirming
    BackHandler { if (finished) onDone() }

    LaunchedEffect(Unit) {
        bg.animateTo(1f, tween(220))
        launch { pop.animateTo(1f, spring(dampingRatio = 0.48f, stiffness = 380f)) }
        delay(160)
        launch { ripple.animateTo(1f, tween(900, easing = LinearOutSlowInEasing)) }
        tick.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        view.performHapticFeedback(Feel.COMMIT)
        words.animateTo(1f, tween(320))
        delay(900)
        onTickDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = bg.value }
            .background(Color.White)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.8f))

            // ── The tick ──
            Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val base = size.minDimension * 0.27f
                    // Two ripples, the second a beat behind.
                    listOf(0f, 0.22f).forEach { lag ->
                        val p = ((ripple.value - lag) / (1f - lag)).coerceIn(0f, 1f)
                        if (p in 0.001f..0.999f) {
                            drawCircle(
                                color = green.copy(alpha = 0.30f * (1f - p)),
                                radius = base * (1f + 0.85f * p),
                                center = c,
                                style = Stroke(width = (6f * (1f - p) + 1f) * density),
                            )
                        }
                    }
                    // A soft halo, then the disc.
                    drawCircle(green.copy(alpha = 0.12f * pop.value), radius = base * 1.32f * pop.value, center = c)
                    drawCircle(green, radius = base * pop.value, center = c)

                    // The tick draws itself left to right.
                    if (tick.value > 0f) {
                        val r = base * pop.value
                        val path = Path().apply {
                            moveTo(c.x - r * 0.42f, c.y + r * 0.02f)
                            lineTo(c.x - r * 0.12f, c.y + r * 0.32f)
                            lineTo(c.x + r * 0.45f, c.y - r * 0.30f)
                        }
                        val measure = PathMeasure().apply { setPath(path, false) }
                        val part = Path()
                        measure.getSegment(0f, measure.length * tick.value, part, true)
                        drawPath(
                            part, Color.White,
                            style = Stroke(width = r * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Column(
                Modifier
                    .graphicsLayer {
                        alpha = words.value
                        translationY = (1f - words.value) * 24.dp.toPx()
                    }
                    .semantics { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Payment successful", color = HaraanColors.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    MembershipFormat.rupees(receipt.amountPaise),
                    color = HaraanColors.TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${receipt.planName} · ${MembershipFormat.termLabel(receipt.interval)}",
                    color = HaraanColors.TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                )

                Spacer(Modifier.height(22.dp))

                // What happens next, as the server answers.
                AnimatedContent(
                    targetState = when {
                        phase is CheckoutPhase.Succeeded && phase.startsOn != null -> "later:${phase.startsOn}"
                        phase is CheckoutPhase.Succeeded -> "on"
                        phase == CheckoutPhase.StillConfirming -> "pending"
                        else -> "working"
                    },
                    transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(140))) },
                    label = "paid-status",
                ) { s ->
                    when {
                        s == "working" -> Row(
                            Modifier.clip(RoundedCornerShape(50)).background(HaraanColors.SuccessTint).padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(color = green, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Switching on ${receipt.planName}…", color = green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        s == "on" -> Text(
                            "${receipt.planName} is on",
                            color = green, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(HaraanColors.SuccessTint).padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                        s.startsWith("later:") -> Text(
                            "${receipt.planName} starts on ${s.removePrefix("later:")}. You keep your current plan until then.",
                            color = HaraanColors.TextSecondary, fontSize = 13.5.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
                        )
                        else -> Text(
                            "Your bank is taking a moment to confirm. ${receipt.planName} switches on by itself shortly — you don't need to pay again.",
                            color = HaraanColors.TextSecondary, fontSize = 13.5.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            AnimatedVisibility(
                visible = finished,
                enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 2 },
            ) {
                Box(
                    Modifier
                        .pressable(haptic = Feel.SELECT) { onDone() }
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(HaraanColors.EventsBlue),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Done", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
