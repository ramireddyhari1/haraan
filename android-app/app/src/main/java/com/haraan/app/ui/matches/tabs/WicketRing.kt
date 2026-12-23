package com.haraan.app.ui.matches.tabs

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.ui.matches.Thud
import com.haraan.app.ui.matches.cricketThud
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val RingInk = Color(0xFF0B1B33)
private val RingNote = Color(0xFF475569)

/** Which slice a touch lands on: [degrees] clockwise from the top, slices drawn in order from there. */
internal fun sliceAt(degrees: Float, counts: List<Int>): Int? {
    val total = counts.sum()
    if (total <= 0) return null
    val turn = ((degrees % 360f) + 360f) % 360f
    var end = 0f
    counts.forEachIndexed { i, c ->
        end += c * 360f / total
        if (c > 0 && turn < end) return i
    }
    return counts.indexOfLast { it > 0 }
}

/**
 * An innings' wickets as a ring, one slice for each way they fell, the count on the slice and
 * the total in the middle. Touch a slice (or its name) and the middle answers for that one.
 */
@Composable
internal fun WicketRing(falls: List<Pair<HowOut, Int>>) {
    val total = falls.sumOf { it.second }
    if (total <= 0) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember(falls) { mutableStateOf<Int?>(null) }
    fun pick(i: Int?) {
        picked = if (i == null || i == picked) null else i
        scope.launch { cricketThud(ctx, Thud.WICKET) }
    }
    val sweep = remember(falls) { Animatable(0f) }
    LaunchedEffect(falls) { sweep.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val lift = falls.indices.map { i ->
        animateFloatAsState(if (picked == null || picked == i) 1f else 0.25f, tween(180), label = "slice").value
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val counts = falls.map { it.second }
    val onSlice = TextStyle(color = Color.White, fontSize = with(density) { 16.dp.toSp() }, fontWeight = FontWeight.Black)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(158.dp)
                .semantics { contentDescription = "$total wickets: " + falls.joinToString { "${it.first.label} ${it.second}" } }
                .pointerInput(falls) {
                    detectTapGestures { at ->
                        val dx = at.x - size.width / 2f
                        val dy = at.y - size.height / 2f
                        // The middle belongs to the total, so touching it lets go of the slice.
                        if (hypot(dx, dy) < size.width * 0.28f) pick(null)
                        else pick(sliceAt((atan2(dy, dx) * 180f / PI.toFloat()) + 90f, counts))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val thick = 32.dp.toPx()
                val r = (size.minDimension - thick) / 2f
                val box = Offset(center.x - r, center.y - r)
                // A lone slice is a whole ring: no gap, there is nothing to part it from.
                val gap = if (counts.count { it > 0 } > 1) 2.4f else 0f
                var from = -90f
                falls.forEachIndexed { i, (how, n) ->
                    val full = n * 360f / total
                    val turn = full * sweep.value
                    drawArc(
                        how.tint.copy(alpha = lift[i]), from + gap / 2f, (turn - gap).coerceAtLeast(0f), useCenter = false,
                        topLeft = box, size = Size(r * 2, r * 2), style = Stroke(thick, cap = StrokeCap.Butt),
                    )
                    if (sweep.value > 0.85f) {
                        // A whole ring carries its count at the top, where the eye starts.
                        val mid = if (gap == 0f) -PI / 2 else (from + turn / 2f) * PI / 180.0
                        val word = measurer.measure("$n", onSlice)
                        drawText(
                            word, alpha = if (lift[i] < 1f) lift[i] + 0.4f else 1f,
                            topLeft = Offset(
                                center.x + r * cos(mid).toFloat() - word.size.width / 2f,
                                center.y + r * sin(mid).toFloat() - word.size.height / 2f,
                            ),
                        )
                    }
                    from += turn
                }
            }
            val shown = picked?.let { falls.getOrNull(it) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${shown?.second ?: total}", color = shown?.first?.tint ?: RingInk,
                    fontSize = with(density) { 34.dp.toSp() }, lineHeight = with(density) { 36.dp.toSp() },
                    fontWeight = FontWeight.Black, style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    shown?.first?.label ?: if (total == 1) "wicket" else "wickets", color = RingNote,
                    fontSize = with(density) { 12.dp.toSp() }, lineHeight = with(density) { 14.dp.toSp() },
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.width(76.dp),
                )
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            falls.forEachIndexed { i, (how, n) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { pick(i) }
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(11.dp).clip(RoundedCornerShape(3.dp)).background(how.tint.copy(alpha = lift[i])))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        how.label, color = RingInk, fontSize = 14.sp, lineHeight = 17.sp,
                        fontWeight = if (picked == i) FontWeight.Black else FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${Math.round(n * 100f / total)}%", color = RingNote, fontSize = 13.sp,
                        fontWeight = FontWeight.Medium, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}
