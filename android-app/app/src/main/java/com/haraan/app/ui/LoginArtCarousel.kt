package com.haraan.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.haraan.app.R
import com.haraan.app.ui.theme.PlusJakartaSans
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.max
import kotlin.math.min

/*
 * The pictures above the phone / email form: one panel that pages through the four things the
 * account is for — the turf you book, a slot picked on the board, ball tracking on your phone,
 * and a show you hold a ticket for. Each is drawn in the app's own light palette, with no text
 * and no numbers in them (a picture that prints figures is inventing them). The panel takes
 * whatever height it is given, so it shrinks smoothly with the keyboard and still reads small.
 */

private val SkyTop = Color(0xFFD6E6FF)
private val SkyLow = Color(0xFFEFF5FF)
private val Haze = Color(0xFFF8FBFF)
private val Ink = Color(0xFF1E293B)
private val Steel = Color(0xFF3B4656)
private val Brand = Color(0xFF2563EB)
private val Hair = Color(0xFFD5DEEA)

/**
 * Archivo Black for the picture titles: a heavy sports-poster grotesque with real character,
 * where the app's default Plus Jakarta Sans read as generic. Kept to these headlines only.
 */
private val ArchivoBlack = FontFamily(Font(R.font.archivo_black))

/** Small tracked label above each title in the roomy state, in carousel order. */
private val ArtKickers = listOf("TURFS · NETS", "BOOKINGS", "BALL TRACKING", "EVENTS")

/** One line per picture, in carousel order. */
private val ArtTitles = listOf(
    "Book turfs and nets near you",
    "Pick a slot. Pay by UPI.",
    "Track your bowling on your phone",
    "Tickets for shows and matches",
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LoginArtCarousel(
    pager: androidx.compose.foundation.pager.PagerState,
    target: androidx.compose.runtime.MutableIntState,
    modifier: Modifier = Modifier,
) {
    val pages = 4
    val scope = rememberCoroutineScope()
    // The page we MEAN to be on, kept apart from the pager's own scroll position. When the
    // keyboard resizes the panel mid-scroll, the pager cancels the scroll and settles on
    // whichever page is nearest — sometimes the one it was leaving, so the set stepped
    // backwards. Resizes and rebuilds now snap straight to [target] instead.
    var autoScrolling by remember { mutableStateOf(false) }
    LaunchedEffect(pager) {
        if (pager.settledPage != target.intValue) pager.scrollToPage(target.intValue)
        while (true) {
            delay(3000)
            if (pager.isScrollInProgress) continue // a finger is on it; don't fight
            target.intValue += 1
            autoScrolling = true
            try {
                pager.animateScrollToPage(target.intValue)
            } finally {
                autoScrolling = false
            }
        }
    }
    // A swipe by hand moves where we mean to be.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { settled ->
            if (!autoScrolling && !pager.isScrollInProgress) target.intValue = settled
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(SkyTop, SkyLow, Haze)))
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.75f), Color.Transparent),
                        center = Offset(size.width / 2f, size.height * 0.62f),
                        radius = size.width * 0.75f
                    ),
                    radius = size.width * 0.75f,
                    center = Offset(size.width / 2f, size.height * 0.62f)
                )
            }
    ) {
        HorizontalPager(
            state = pager,
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged {
                    // Keyboard in or out: land on the intended page, not the nearest one.
                    scope.launch { pager.scrollToPage(target.intValue) }
                }
        ) { page ->
            val i = page % pages
            BoxWithConstraints(Modifier.fillMaxSize()) {
            // The title scales with the panel: a one-line caption when the keyboard has
            // squeezed it, a two-line headline with its kicker when it has the room.
            val t = ((maxHeight.value - 200f) / 220f).coerceIn(0f, 1f)
            val large = t > 0.45f
            val titleSize = (15f + 13f * t).sp
            Column(Modifier.fillMaxSize()) {
                if (large) {
                    // Kicker: tracked micro-caps, the same voice as the login posters.
                    Text(
                        text = ArtKickers[i],
                        color = Brand,
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 2.2.sp,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)
                    )
                }
                // What the picture is, in the app's own words — it travels with its page.
                Text(
                    text = ArtTitles[i],
                    color = Ink,
                    fontFamily = ArchivoBlack,
                    fontSize = titleSize,
                    lineHeight = titleSize * 1.08f,
                    letterSpacing = (-0.2f - 0.4f * t).sp,
                    maxLines = if (large) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 20.dp, end = if (large) 48.dp else 20.dp, top = if (large) 6.dp else 14.dp)
                )
                val art = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 16.dp)
                when (i) {
                    0 -> LoginTurfScene(progress = 1f, lit = 1f, modifier = art)
                    1 -> SlotBoardScene(art)
                    2 -> PhoneTrackScene(art)
                    else -> StageTicketScene(art)
                }
            }
            }
        }
        // Where you are in the set: short bars, bottom-right, out of the way of the art.
        Row(
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            repeat(pages) { i ->
                val on = pager.currentPage % pages == i
                Box(
                    Modifier
                        .height(3.dp)
                        .width(if (on) 14.dp else 5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (on) Brand else Steel.copy(alpha = 0.25f))
                )
            }
        }
    }
}

/** Ball tracking, on the phone: the app's own delivery picture inside a handset. */
@Composable
private fun PhoneTrackScene(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxHeight(0.96f)
                .aspectRatio(0.50f)
                .drawBehind {
                    // Soft contact shadow under the handset.
                    drawOval(
                        Color.Black.copy(alpha = 0.10f),
                        topLeft = Offset(size.width * 0.05f, size.height * 0.96f),
                        size = Size(size.width * 0.9f, size.height * 0.06f)
                    )
                }
                .clip(RoundedCornerShape(18.dp))
                .background(Ink)
                .padding(5.dp)
        ) {
            Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))) { drawPhonePitch() }
            // The camera punch-hole.
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 5.dp)
                    .width(6.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Ink)
            )
        }
    }
}

/**
 * What the phone's screen shows while tracking: the pitch from behind the bowler, the ball's
 * path traced in the app's blue, where it pitched, and the ball at the stumps.
 */
private fun DrawScope.drawPhonePitch() {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFFBFE0C8), Color(0xFFDDEFE2))))
    val cx = w / 2f
    val farY = h * 0.18f
    val nearY = h * 1.0f
    val farHalf = w * 0.09f
    val nearHalf = w * 0.36f
    val strip = Path().apply {
        moveTo(cx - farHalf, farY); lineTo(cx + farHalf, farY)
        lineTo(cx + nearHalf, nearY); lineTo(cx - nearHalf, nearY); close()
    }
    drawPath(strip, Brush.verticalGradient(listOf(Color(0xFFD8C293), Color(0xFFEBD9B2)), startY = farY, endY = nearY))
    // Creases.
    val creaseW = max(1.5f, w * 0.012f)
    drawLine(Color.White, Offset(cx - farHalf * 1.25f, farY + h * 0.035f), Offset(cx + farHalf * 1.25f, farY + h * 0.035f), creaseW)
    drawLine(Color.White, Offset(cx - nearHalf * 0.85f, h * 0.86f), Offset(cx + nearHalf * 0.85f, h * 0.86f), creaseW)
    // Far stumps.
    val sH = h * 0.07f
    val sW = max(1.5f, w * 0.014f)
    val base = Offset(cx, farY + h * 0.035f)
    for (k in -1..1) {
        drawLine(Color(0xFF9C7B47), Offset(base.x + k * sW * 2.2f, base.y), Offset(base.x + k * sW * 2.2f, base.y - sH), sW, StrokeCap.Round)
    }
    // The tracked path: from the bottom of the frame, pitching, into the stumps.
    val release = Offset(cx - w * 0.06f, h * 0.80f)
    val bounce = Offset(cx - w * 0.01f, h * 0.42f)
    val arrive = Offset(cx, base.y - sH * 0.5f)
    val path = Path().apply {
        moveTo(release.x, release.y)
        quadraticTo(cx - w * 0.05f, h * 0.58f, bounce.x, bounce.y)
        quadraticTo(bounce.x + w * 0.005f, h * 0.34f, arrive.x, arrive.y)
    }
    drawPath(
        path,
        Brush.verticalGradient(listOf(Brand, Brand.copy(alpha = 0.15f)), startY = arrive.y, endY = release.y),
        style = Stroke(max(2f, w * 0.022f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    // Where it pitched.
    drawOval(Brand, Offset(bounce.x - w * 0.07f, bounce.y - h * 0.012f), Size(w * 0.14f, h * 0.024f), style = Stroke(max(1.5f, w * 0.012f)))
    // The ball at the stumps, with its seam.
    val r = w * 0.035f
    drawCircle(Color(0xFFC8102E), r, arrive)
    drawLine(Color.White.copy(alpha = 0.85f), Offset(arrive.x - r * 0.7f, arrive.y + r * 0.2f), Offset(arrive.x + r * 0.7f, arrive.y - r * 0.2f), max(1f, r * 0.18f))
    // A recording dot, top-left: it's filming.
    drawCircle(Color(0xFFE11D48), w * 0.025f, Offset(w * 0.12f, h * 0.06f))
}

/** Booking: a day picked and one slot chosen on the board, the rest open or taken. */
@Composable
private fun SlotBoardScene(modifier: Modifier) {
    Canvas(modifier) { drawSlotBoard() }
}

private fun DrawScope.drawSlotBoard() {
    val w = min(size.width, size.height * 1.25f)
    val h = w / 1.25f
    val ox = (size.width - w) / 2f
    val oy = (size.height - h) / 2f
    val r = w * 0.05f

    // The card, lifted off the sky.
    drawRoundRect(Color.Black.copy(alpha = 0.07f), Offset(ox + w * 0.02f, oy + h * 0.05f), Size(w * 0.96f, h * 0.95f), CornerRadius(r))
    drawRoundRect(Color.White, Offset(ox, oy), Size(w, h * 0.94f), CornerRadius(r))

    // Day pills: five days, the third chosen.
    val pillY = oy + h * 0.08f
    val pillH = h * 0.12f
    val pillW = w * 0.15f
    val pillGap = (w * 0.88f - pillW * 5) / 4f
    for (i in 0 until 5) {
        val x = ox + w * 0.06f + i * (pillW + pillGap)
        val chosen = i == 2
        drawRoundRect(
            if (chosen) Brand else Color(0xFFF1F5FB),
            Offset(x, pillY), Size(pillW, pillH), CornerRadius(pillH * 0.3f)
        )
        // Two short strokes standing in for the day and date.
        val tone = if (chosen) Color.White else Color(0xFF94A3B8)
        drawLine(tone.copy(alpha = 0.8f), Offset(x + pillW * 0.3f, pillY + pillH * 0.35f), Offset(x + pillW * 0.7f, pillY + pillH * 0.35f), max(1.5f, h * 0.012f), StrokeCap.Round)
        drawLine(tone, Offset(x + pillW * 0.35f, pillY + pillH * 0.66f), Offset(x + pillW * 0.65f, pillY + pillH * 0.66f), max(2f, h * 0.02f), StrokeCap.Round)
    }

    // Slot grid: 4 x 3. Taken slots are hatched, one is picked.
    val gx = ox + w * 0.06f
    val gy = oy + h * 0.28f
    val cols = 4; val rows = 3
    val gap = w * 0.025f
    val cw = (w * 0.88f - gap * (cols - 1)) / cols
    val ch = (h * 0.58f - gap * (rows - 1)) / rows
    val taken = setOf(1, 4, 6, 11)
    val picked = 9
    for (row in 0 until rows) for (col in 0 until cols) {
        val i = row * cols + col
        val tl = Offset(gx + col * (cw + gap), gy + row * (ch + gap))
        val cr = CornerRadius(ch * 0.22f)
        when {
            i == picked -> {
                drawRoundRect(Brand, tl, Size(cw, ch), cr)
                val c = Offset(tl.x + cw / 2f, tl.y + ch / 2f)
                val s = ch * 0.22f
                val tick = Path().apply {
                    moveTo(c.x - s, c.y)
                    lineTo(c.x - s * 0.3f, c.y + s * 0.7f)
                    lineTo(c.x + s, c.y - s * 0.6f)
                }
                drawPath(tick, Color.White, style = Stroke(max(2f, ch * 0.09f), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            i in taken -> {
                drawRoundRect(Color(0xFFF1F3F7), tl, Size(cw, ch), cr)
                // Hatching for "taken".
                val step = cw / 5f
                for (k in 1..5) {
                    val x0 = tl.x + k * step
                    drawLine(Color(0xFFDCE1EA), Offset(x0, tl.y + ch * 0.18f), Offset(x0 - step * 0.9f, tl.y + ch * 0.82f), max(1f, ch * 0.03f))
                }
            }
            else -> {
                drawRoundRect(Color.White, tl, Size(cw, ch), cr)
                drawRoundRect(Hair, tl, Size(cw, ch), cr, style = Stroke(max(1f, ch * 0.03f)))
                drawLine(Color(0xFF94A3B8), Offset(tl.x + cw * 0.3f, tl.y + ch / 2f), Offset(tl.x + cw * 0.7f, tl.y + ch / 2f), max(1.5f, ch * 0.06f), StrokeCap.Round)
            }
        }
    }
}

/** Events: a lit stage, the crowd in front of it, and the ticket in your hand. */
@Composable
private fun StageTicketScene(modifier: Modifier) {
    Canvas(modifier) { drawStage() }
}

private fun DrawScope.drawStage() {
    val w = min(size.width, size.height * 1.33f)
    val h = w / 1.33f
    val ox = (size.width - w) / 2f
    val oy = (size.height - h) / 2f
    fun p(x: Float, y: Float) = Offset(ox + x * w, oy + y * h)

    // The stage: a deep backdrop inside a proscenium, a warm floor in perspective.
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF283B78), Color(0xFF4C5FA8)), startY = p(0f, 0.08f).y, endY = p(0f, 0.62f).y),
        p(0.10f, 0.08f), Size(w * 0.80f, h * 0.54f), CornerRadius(w * 0.03f)
    )
    val floor = Path().apply {
        moveTo(p(0.10f, 0.62f).x, p(0.10f, 0.62f).y); lineTo(p(0.90f, 0.62f).x, p(0.90f, 0.62f).y)
        lineTo(p(0.98f, 0.74f).x, p(0.98f, 0.74f).y); lineTo(p(0.02f, 0.74f).x, p(0.02f, 0.74f).y); close()
    }
    drawPath(floor, Brush.verticalGradient(listOf(Color(0xFFE4C796), Color(0xFFCFA86C)), startY = p(0f, 0.62f).y, endY = p(0f, 0.74f).y))
    // Two spot beams crossing onto the stage.
    for ((from, to) in listOf(p(0.16f, 0.08f) to p(0.58f, 0.64f), p(0.84f, 0.08f) to p(0.42f, 0.64f))) {
        val beam = Path().apply {
            moveTo(from.x - w * 0.01f, from.y); lineTo(from.x + w * 0.01f, from.y)
            lineTo(to.x + w * 0.09f, to.y); lineTo(to.x - w * 0.09f, to.y); close()
        }
        drawPath(beam, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f)), startY = from.y, endY = to.y))
    }
    // Pools of light where the beams land.
    for (c in listOf(p(0.42f, 0.66f), p(0.58f, 0.66f))) {
        drawOval(Color.White.copy(alpha = 0.35f), Offset(c.x - w * 0.09f, c.y - h * 0.025f), Size(w * 0.18f, h * 0.05f))
    }
    // The crowd: two rows of heads and shoulders in silhouette.
    for ((row, y) in listOf(0 to 0.80f, 1 to 0.90f)) {
        val n = if (row == 0) 9 else 8
        for (i in 0 until n) {
            val x = 0.06f + (i + if (row == 1) 0.5f else 0f) * (0.88f / (n - 1 + if (row == 1) 1 else 0))
            val c = p(x, y)
            val rr = w * (if (row == 0) 0.028f else 0.034f)
            val tone = Steel.copy(alpha = if (row == 0) 0.55f else 0.85f)
            drawCircle(tone, rr, c)
            drawRoundRect(tone, Offset(c.x - rr * 1.7f, c.y + rr * 0.9f), Size(rr * 3.4f, rr * 2.2f), CornerRadius(rr))
        }
    }
    // The ticket, held up in the foreground, tilted.
    val tc = p(0.74f, 0.70f)
    val tw = w * 0.34f
    val th = h * 0.24f
    rotate(-10f, pivot = tc) {
        val tl = Offset(tc.x - tw / 2f, tc.y - th / 2f)
        drawRoundRect(Color.Black.copy(alpha = 0.12f), tl + Offset(w * 0.006f, h * 0.012f), Size(tw, th), CornerRadius(th * 0.12f))
        drawRoundRect(Color.White, tl, Size(tw, th), CornerRadius(th * 0.12f))
        drawRoundRect(Brand, tl, Size(tw * 0.22f, th), CornerRadius(th * 0.12f))
        drawRect(Brand, tl + Offset(tw * 0.11f, 0f), Size(tw * 0.11f, th))
        // Stub notches and the perforation.
        val stubX = tl.x + tw * 0.70f
        drawCircle(SkyLow, th * 0.09f, Offset(stubX, tl.y))
        drawCircle(SkyLow, th * 0.09f, Offset(stubX, tl.y + th))
        drawLine(Hair, Offset(stubX, tl.y + th * 0.14f), Offset(stubX, tl.y + th * 0.86f), max(1f, th * 0.02f),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(th * 0.06f, th * 0.05f)))
        // Lines standing in for the show and the seat.
        drawLine(Ink.copy(alpha = 0.8f), Offset(tl.x + tw * 0.30f, tl.y + th * 0.34f), Offset(tl.x + tw * 0.62f, tl.y + th * 0.34f), max(2f, th * 0.07f), StrokeCap.Round)
        drawLine(Color(0xFF94A3B8), Offset(tl.x + tw * 0.30f, tl.y + th * 0.56f), Offset(tl.x + tw * 0.52f, tl.y + th * 0.56f), max(1.5f, th * 0.05f), StrokeCap.Round)
        // A barcode on the stub.
        for (k in 0 until 7) {
            val bx = stubX + tw * 0.05f + k * tw * 0.028f
            drawLine(Ink, Offset(bx, tl.y + th * 0.25f), Offset(bx, tl.y + th * 0.75f), if (k % 3 == 0) max(1.5f, tw * 0.012f) else max(1f, tw * 0.006f))
        }
    }
}
