package com.haraan.app.ui.matches.tabs

import com.haraan.app.ui.matches.opensPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.ui.res.painterResource
import com.haraan.app.R
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import coil.compose.AsyncImage
import com.haraan.app.data.ApiConfig
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.ui.matches.CommentaryLine
import com.haraan.app.ui.matches.CrexColors
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.matches.RecentOver
import com.haraan.app.ui.theme.HaraanColors
import com.haraan.app.ui.membership.MemberTierChip
import com.haraan.app.ui.membership.memberFrame
import com.haraan.app.ui.membership.memberTierOf

// SIX → green, FOUR → blue, WICKET → solid red. Dots/singles stay neutral grey.
private val SixGreen = HaraanColors.Success
private val FourBlue = HaraanColors.EventsBlue

// The wicket card is WHITE with one red edge and a drawn scene, not a dark or red slab —
// a filled slab is the loudest "generated UI" tell there is, and it read as cheap.
private val WicketRed = Color(0xFFE5484D)
// One amber for every extra (wd/nb/b/lb) instead of a pair of raw hex literals.
private val ExtraAmber = Color(0xFFB45309)

/**
 * A dp that grows with the phone's font-size setting, the way sp text already does — so a
 * ball chip or a face never ends up smaller than the text beside it on a phone set to large
 * text. Capped so the biggest accessibility scales don't blow the feed apart.
 */
@Composable
private fun Dp.fontScaled(): Dp = this * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

@Composable
fun BallCircle(ball: String) {
    val isW = ball == "W"
    // An extra with runs ("WD+1", "NB+4", "2LB") is wider than a disc: it becomes a
    // one-line pill instead of wrapping "WD+" over "1" inside a 22dp circle.
    val up = ball.uppercase()
    val isExtra = !isW && up.any { it.isLetter() }
    val accent = when {
        ball == "6" -> SixGreen
        ball == "4" -> FourBlue
        isExtra -> Color(0xFFB45309)
        else -> null
    }
    val shape = if (ball.length > 2) RoundedCornerShape(11.dp) else CircleShape
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 22.dp)
            .height(22.dp)
            .clip(shape)
            .then(
                when {
                    isW -> Modifier.background(CrexColors.AccentRed)
                    isExtra -> Modifier.background(Color(0xFFFFF7E6)).border(1.dp, Color(0xFFF5D48A), shape)
                    accent != null -> Modifier.background(accent.copy(alpha = 0.15f)).border(1.5.dp, accent, shape)
                    else -> Modifier.background(CrexColors.Background).border(1.dp, CrexColors.Border, shape)
                }
            )
            .padding(horizontal = if (ball.length > 2) 5.dp else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = ball,
            color = if (isW) Color.White else accent ?: CrexColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = if (isW || accent != null) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            // Strip the default font padding / line spacing so a single glyph sits dead
            // centre in the small circle instead of riding high.
            style = TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            )
        )
    }
}

/**
 * A player's real face — the one thing on these cards that no generic template could
 * produce, and the reason they stop reading as coloured boxes. Falls back to the initial
 * on a tinted disc: never a stock silhouette, and never a letter floating in a
 * translucent circle, which is the placeholder look these cards had before they carried
 * a photo at all. The ring is a real ring (the disc underneath), so the photo is inset
 * by it rather than painted over it.
 */
@Composable
private fun PlayerFace(
    photoUrl: String,
    name: String,
    size: Dp,
    ring: Color,
    ringWidth: Dp,
    faceBg: Color,
    initialColor: Color,
    playerId: String = "",
) {
    val url = remember(photoUrl) { ApiConfig.mediaUrl(photoUrl) }
    val inner = size - ringWidth * 2
    val tier = memberTierOf(name, playerId)
    Box(
        // A member's own frame replaces the plain ring — two rings would fight.
        modifier = Modifier.opensPlayer(name).memberFrame(tier).size(size).clip(CircleShape)
            .background(if (tier.isMember) faceBg else ring),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(inner).clip(CircleShape).background(faceBg),
            contentAlignment = Alignment.Center
        ) {
            if (url != null) {
                AsyncImage(
                    model = url,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(inner).clip(CircleShape)
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.ic_default_player_avatar),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(inner).clip(CircleShape)
                )
            }
        }
    }
}

@Composable
fun CommentaryTab(state: MatchUiState, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CrexColors.Background),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        // No result pill here: `status` holds the score ("52/1"), not the result, and the
        // scoreboard above already says who won. A pill repeating the score read as noise.
        item { Spacer(Modifier.height(6.dp)) }

        // Over Tracker — premium scrolling over-chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CrexColors.Background)
                    .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // recentOvers already includes the in-progress over (last item), so just
                // render it and mark the last one as current — no separate "this over" chip
                // (that was the duplicate). Fall back to thisOver only if there's no history.
                if (state.recentOvers.isNotEmpty()) {
                    state.recentOvers.forEachIndexed { i, over ->
                        OverChip(
                            label = over.label, balls = over.balls, runs = over.runs,
                            current = state.isLive && i == state.recentOvers.lastIndex
                        )
                    }
                } else if (state.thisOver.isNotEmpty()) {
                    val currentOverNum = ((state.overs.toDoubleOrNull() ?: 0.0).toInt() + 1).toString()
                    val thisOverRuns = state.thisOver.sumOf { ball ->
                        val r = ball.toIntOrNull()
                        if (r != null) r else if (ball.startsWith("wd", ignoreCase = true) || ball.startsWith("nb", ignoreCase = true)) 1 else 0
                    }
                    OverChip(label = currentOverNum, balls = state.thisOver, runs = thisOverRuns, current = true)
                }
            }
        }

        // Batter + Partnership + Bowler unified into a single card so the whole
        // "mini-scorecard" reads as one consistent surface (not two floating strips).
        item {
            val pShipText = state.partnership?.takeIf { it.balls > 0 || it.runs > 0 }?.let { "P'Ship: ${it.runs} (${it.balls})" }
            val lastWktText = state.lastWicket?.takeIf { it.name.isNotBlank() }?.let { "Last wkt: ${it.name} ${it.runs} (${it.balls})" }

            Column(
                modifier = Modifier
                    .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CrexColors.Surface)
                    .border(1.dp, CrexColors.Border, RoundedCornerShape(16.dp))
            ) {
                // ── Batter ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind { drawLine(color = CrexColors.Border, start = Offset(0f, size.height), end = Offset(size.width, size.height), strokeWidth = 1.dp.toPx()) }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("BATTER", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("R", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(38.dp), textAlign = TextAlign.Center)
                        Text("B", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
                        Text("4S", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center)
                        Text("6S", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.width(24.dp))
                    }
                }

                val allSquad = remember(state.homeSquad, state.awaySquad) { state.homeSquad + state.awaySquad }
                fun findPhoto(pName: String): String {
                    val clean = pName.trimEnd('*', ' ').trim()
                    return allSquad.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.avatar.orEmpty()
                }
                // The real admin-granted blue tick from the squad — never assumed.
                fun isVerified(pName: String): Boolean {
                    val clean = pName.trimEnd('*', ' ').trim()
                    return allSquad.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.isVerified == true
                }

                if (state.striker.isNotEmpty()) {
                    val stats = state.strikerStats
                    val runs = stats?.runs?.toString() ?: "0"
                    val balls = stats?.balls?.toString() ?: "0"
                    val fours = stats?.fours?.toString() ?: "0"
                    val sixes = stats?.sixes?.toString() ?: "0"
                    val sr = if (stats != null && stats.balls > 0) {
                        String.format("%.2f", (stats.runs.toFloat() / stats.balls) * 100)
                    } else "0.00"
                    BatterRow(name = state.striker + " *", runs = runs, balls = balls, fours = fours, sixes = sixes, sr = sr, photoUrl = findPhoto(state.striker))
                }
                if (state.nonStriker.isNotEmpty()) {
                    val stats = state.nonStrikerStats
                    val runs = stats?.runs?.toString() ?: "0"
                    val balls = stats?.balls?.toString() ?: "0"
                    val fours = stats?.fours?.toString() ?: "0"
                    val sixes = stats?.sixes?.toString() ?: "0"
                    val sr = if (stats != null && stats.balls > 0) {
                        String.format("%.2f", (stats.runs.toFloat() / stats.balls) * 100)
                    } else "0.00"
                    BatterRow(name = state.nonStriker, runs = runs, balls = balls, fours = fours, sixes = sixes, sr = sr, photoUrl = findPhoto(state.nonStriker))
                }

                // ── Partnership / last wicket — only real values ──
                if (pShipText != null || lastWktText != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CrexColors.Background)
                            .drawBehind { drawLine(color = CrexColors.Border, start = Offset(0f, size.height), end = Offset(size.width, size.height), strokeWidth = 1.dp.toPx()) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(pShipText ?: "", color = CrexColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        Text(lastWktText ?: "", color = CrexColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // ── Bowler ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind { drawLine(color = CrexColors.Border, start = Offset(0f, size.height), end = Offset(size.width, size.height), strokeWidth = 1.dp.toPx()) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("BOWLER", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("W-R", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
                        Text("OV", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
                        Text("ECON", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.width(24.dp))
                    }
                }

                if (state.bowler.isNotEmpty()) {
                    val stats = state.bowlerStats
                    val wickets = stats?.wickets ?: 0
                    val runs = stats?.runs ?: 0
                    val balls = stats?.balls ?: 0
                    val oversDecimal = "${balls / 6}.${balls % 6}"
                    val econ = if (balls > 0) {
                        String.format("%.2f", (runs.toFloat() / balls) * 6)
                    } else "0.00"
                    BowlerRow(name = state.bowler, figures = "$wickets-$runs", overs = oversDecimal, econ = econ, photoUrl = findPhoto(state.bowler), verified = isVerified(state.bowler))
                }
            }
        }

        // ── Ball-by-ball commentary feed ──
        if (state.commentary.isNotEmpty()) {
            item {
                Text(
                    "COMMENTARY",
                    color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                    modifier = Modifier.fillMaxWidth().background(CrexColors.Background).padding(start = 16.dp, top = 16.dp, bottom = 4.dp)
                )
            }
            items(state.commentary) { line ->
                when {
                    line.kind == "header" -> CommentaryHeader(line.text)
                    line.kind == "milestone" && line.milestoneKind == "target" -> MatchResultCard(line, state)
                    line.kind == "milestone" -> MilestoneBanner(line)
                    line.kind == "batter_in" -> NewBatterRow(line)
                    line.wicket -> WicketBanner(line, state)
                    else -> CommentaryRow(line)
                }
            }
        }

        // Nothing-yet state — shown only when there's no real scoring data at all.
        if (state.commentary.isEmpty() && state.striker.isBlank() && state.thisOver.isEmpty() && state.recentOvers.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No commentary yet — it'll appear here once scoring begins.",
                        color = CrexColors.TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/** An innings/over divider — a titled rule, not another full-width tinted band. */
@Composable
private fun CommentaryHeader(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CrexColors.Background)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text.uppercase(),
            color = CrexColors.TextSecondary, fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(CrexColors.Border))
    }
}

/**
 * A dismissal, laid out the way CREX does it: a deep-red banner for the batter who is out
 * (face with an OUT tag, name, runs (balls) in yellow, the wicket number, the dismissal in
 * scorecard notation, 4s/6s and SR), then the ball itself as a plain feed entry: the over
 * with "<bowler> to <batter>", and the commentary beside a red W. Every figure comes from
 * the replayed innings (fall-of-wickets -> batting card); a part that isn't there yet is
 * left out rather than guessed.
 */
@Composable
private fun WicketBanner(line: CommentaryLine, state: MatchUiState) {
    val card = state.inningsCards.firstOrNull { it.number == line.innings }
    val fow = card?.fallOfWickets?.firstOrNull { it.over == line.over }
    val batterName = fow?.batter?.takeIf { it.isNotBlank() }
    val bat = batterName?.let { name -> card?.batters?.firstOrNull { it.name == name } }
    val name = batterName ?: line.battingName.ifBlank { "Batter" }
    val notation = bat?.dismissal?.trim().orEmpty().takeUnless { it.equals("not out", ignoreCase = true) }.orEmpty()
    // The feed text reads "<bowler> to <batter>, OUT! <how>": the head goes on the over
    // line, the tail is the commentary. Without that shape, the bowler comes from the
    // scorecard's "... b <bowler>".
    val hasOut = line.text.contains("OUT!")
    val story = line.text.substringAfter("OUT!", line.text).trim().removePrefix(",").trim()
    val head = if (hasOut) line.text.substringBefore("OUT!").trim().removeSuffix(",").trim() else ""
    val bowler = notation.substringAfterLast(" b ", "").ifBlank { notation.removePrefix("b ").takeIf { notation.startsWith("b ") }.orEmpty() }
    val ballLine = head.ifBlank { if (bowler.isNotBlank()) "$bowler to $name" else "" }

    Column(
        Modifier
            .fillMaxWidth()
            .background(CrexColors.Surface)
            .drawBehind { drawLine(CrexColors.Border, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(top = 12.dp, bottom = 14.dp)
    ) {
        // The banner.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .opensPlayer(batterName)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.horizontalGradient(listOf(OutMaroon, OutRed)))
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.padding(bottom = 8.dp)) {
                    PlayerFace(
                        playerId = line.playerId,
                        photoUrl = line.photoUrl,
                        name = name,
                        size = 50.dp.fontScaled(),
                        ring = Color.White.copy(alpha = 0.35f),
                        ringWidth = 1.5.dp,
                        faceBg = OutMaroonDeep,
                        initialColor = Color.White
                    )
                }
                Text(
                    "OUT",
                    color = OutYellow, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(OutMaroonDeep)
                        .border(1.dp, OutYellow.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.width(if (memberTierOf(name, line.playerId).isMember) 16.dp else 12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (bat != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${bat.runs} (${bat.balls})", color = OutYellow, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (notation.isNotBlank()) {
                        Text(
                            notation, color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    if (fow != null) {
                        Text(
                            "Wkt #${fow.wicketNo}", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier
                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (bat != null) {
                Spacer(Modifier.width(10.dp))
                OutStat("4s/6s", "${bat.fours}/${bat.sixes}")
                Spacer(Modifier.width(14.dp))
                OutStat("SR", bat.strikeRate)
            }
        }
        // The ball, as a plain feed entry under the banner.
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                line.over, color = CrexColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.width(44.dp.fontScaled())
            )
            if (ballLine.isNotBlank()) {
                Text(ballLine, color = CrexColors.TextMuted, fontSize = 13.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        if (story.isNotBlank()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                Box(Modifier.width(44.dp.fontScaled())) {
                    Box(
                        Modifier.padding(top = 1.dp).size(24.dp.fontScaled()).clip(CircleShape).background(WicketRed),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "W", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                        )
                    }
                }
                Text(
                    story, color = CrexColors.TextPrimary, fontSize = 15.sp, lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun OutStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.End) {
        Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Text(
            value, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1
        )
    }
}

private val OutMaroon = Color(0xFF6E1111)
private val OutRed = Color(0xFFA31A1A)
private val OutMaroonDeep = Color(0xFF5A0E0E)
private val OutYellow = Color(0xFFFACC15)

/** A small leather ball with its stitched seam — the dot-ball mark. */
private fun DrawScope.drawCricketBall(color: Color) {
    val r = size.minDimension / 2
    val c = center
    drawCircle(color.copy(alpha = 0.55f), radius = r, center = c)
    // The seam: two parallel arcs across the ball, slightly tilted, in the chip's light.
    val seam = Stroke(width = r * 0.16f, cap = StrokeCap.Round)
    rotate(-30f, pivot = c) {
        for (dx in listOf(-r * 0.16f, r * 0.16f)) {
            val path = Path().apply {
                moveTo(c.x + dx - r * 0.12f, c.y - r * 0.92f)
                quadraticBezierTo(c.x + dx + r * 0.32f, c.y, c.x + dx - r * 0.12f, c.y + r * 0.92f)
            }
            drawPath(path, Color.White.copy(alpha = 0.9f), style = seam)
        }
    }
}

/**
 * A batter walking in is a fact, not a moment — so it's a feed ROW, sharing the over
 * gutter and the ball column with every other delivery, and only the wicket above it
 * gets a card. That difference in FORM is what stops the pair reading as one template
 * printed in two colours, and it costs one row instead of two cards per dismissal.
 */
/**
 * A fifty, hundred or fifty stand, laid out the way CREX does it: one solid banner in the
 * batting side's dark colour, the face on the left, the name with "Scored 50 in 28 balls"
 * under it, and the figure large in gold on the right. Name and balls are read from the
 * server's own line ("<name> brings up a FIFTY", "52 off 28 · 3x4 · 2x6"), so nothing here
 * is invented.
 */
@Composable
private fun MilestoneBanner(line: CommentaryLine) {
    val isStand = line.milestoneKind == "partnership"
    val name = if (isStand) {
        line.text.substringBefore(" — ").substringBefore(" - ").trim()
    } else {
        line.text.substringBefore(" brings up").substringBefore(" moves to").trim()
    }
    val runs = line.detail.substringBefore(" off ", "").trim().toIntOrNull()
    val balls = Regex("""off (\d+)""").find(line.detail)?.groupValues?.get(1)
    val shots = line.detail.split("·").drop(1).joinToString("  ") { it.trim() }
    val sub = when {
        isStand && balls != null -> "${line.label} stand in $balls balls"
        isStand -> "${line.label} partnership"
        balls != null -> "Scored ${line.label} in $balls balls"
        else -> line.detail
    }
    // CREX colours the banner by team; each innings' batting side gets its own dark tone.
    val bg = if (line.innings % 2 == 1) MilestoneBrown else MilestoneMaroon

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .then(if (!isStand) Modifier.opensPlayer(name) else Modifier)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .padding(start = 14.dp, end = 18.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isStand) {
            Box(
                Modifier.size(52.dp.fontScaled()).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    name.split("&").joinToString("") { it.trim().take(1).uppercase() },
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
            }
        } else {
            PlayerFace(
                playerId = line.playerId,
                photoUrl = line.photoUrl,
                name = name,
                size = 52.dp.fontScaled(),
                ring = Color.Transparent,
                ringWidth = 0.dp,
                faceBg = Color.White.copy(alpha = 0.10f),
                initialColor = Color.White
            )
        }
        Spacer(Modifier.width(if (!isStand && memberTierOf(name, line.playerId).isMember) 18.dp else 14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name.ifBlank { line.text }, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(sub, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1)
            if (!isStand && (shots.isNotBlank() || (runs != null && runs != line.label.toIntOrNull()))) {
                Spacer(Modifier.height(2.dp))
                Text(
                    listOfNotNull(runs?.takeIf { it != line.label.toIntOrNull() }?.let { "$it runs" }, shots.ifBlank { null })
                        .joinToString("  ·  "),
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            line.label, color = MilestoneGold, fontSize = 34.sp, fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1
        )
    }
}

private val MilestoneBrown = Color(0xFF4E3532)
private val MilestoneMaroon = Color(0xFF6B2A30)
private val MilestoneGold = Color(0xFFEBCB7A)

/** The end of the match in the feed: a raised final-score card. */
@Composable
private fun MatchResultCard(line: CommentaryLine, state: MatchUiState) {
    com.haraan.app.ui.matches.FinalScoreCard(
        state = state,
        headerRight = line.detail,
        fallbackResult = line.text,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun NewBatterRow(line: CommentaryLine) {
    // Only a career with real deliveries behind it counts — an all-zero row is the same
    // as having none, and printing zeroes would invent a career not yet played.
    val c = line.career?.takeIf { it.innings > 0 || it.balls > 0 }
    val name = line.text.ifBlank { "New batter" }
    // ONE true line, not a six-column stat strip. What you want to know about a batter
    // walking in is whether they can bat, and runs + strike rate answer that.
    val note = when {
        c == null -> "first innings"
        c.sr != null -> "${c.runs} runs · SR ${String.format("%.0f", c.sr)}"
        c.highScore > 0 -> "${c.runs} runs · HS ${c.highScore}"
        else -> "${c.runs} runs"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .opensPlayer(name)
            .background(CrexColors.Surface)
            .drawBehind { drawLine(color = CrexColors.Border, start = Offset(0f, size.height), end = Offset(size.width, size.height), strokeWidth = 1.dp.toPx()) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            line.over,
            color = CrexColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.width(38.dp.fontScaled())
        )
        // A walk-in is about the person — the face is bigger than a ball chip on purpose.
        PlayerFace(
            playerId = line.playerId,
            photoUrl = line.photoUrl,
            name = name,
            size = 44.dp.fontScaled(),
            ring = CrexColors.AccentBlue.copy(alpha = 0.55f),
            ringWidth = 1.5.dp,
            faceBg = CrexColors.Background,
            initialColor = CrexColors.TextSecondary
        )
        // A member's frame (and a Hero's laurels) hangs outside the face — give it room.
        Spacer(Modifier.width(if (memberTierOf(name, line.playerId).isMember) 20.dp else 12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name, color = CrexColors.TextPrimary, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text("walks in · $note", color = CrexColors.TextSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun CommentaryRow(line: CommentaryLine) {
    val (bg, fg) = when {
        line.wicket -> CrexColors.AccentRed to Color.White
        line.boundary -> CrexColors.SixBall.copy(alpha = 0.15f) to CrexColors.SixBall
        line.label == "0" -> CrexColors.Background to CrexColors.TextMuted
        line.label.lowercase() in setOf("wd", "nb", "b", "lb") -> ExtraAmber.copy(alpha = 0.12f) to ExtraAmber
        else -> CrexColors.Background to CrexColors.TextSecondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CrexColors.Surface)
            .drawBehind { drawLine(color = CrexColors.Border, start = Offset(0f, size.height), end = Offset(size.width, size.height), strokeWidth = 1.dp.toPx()) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            line.over,
            color = CrexColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.width(38.dp.fontScaled())
        )
        val chip = 34.dp.fontScaled()
        Box(
            modifier = Modifier.size(chip).clip(CircleShape).background(bg),
            contentAlignment = Alignment.Center
        ) {
            if (line.label == "0") {
                // A dot ball IS the ball coming back untouched — so draw the ball.
                Canvas(Modifier.size(chip * 0.5f)) { drawCricketBall(CrexColors.TextMuted) }
            } else {
                Text(
                    line.label,
                    color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            line.text,
            color = if (line.wicket) CrexColors.AccentRed else CrexColors.TextPrimary,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            fontWeight = if (line.wicket || line.boundary) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun BatterRow(
    name: String,
    runs: String,
    balls: String,
    fours: String,
    sixes: String,
    sr: String,
    photoUrl: String = "",
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .opensPlayer(name)
            .drawBehind { drawLine(color = CrexColors.Border, start = Offset(0f, size.height), end = Offset(size.width, size.height), strokeWidth = 1.dp.toPx()) }
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val tier = memberTierOf(name)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tier.isMember) 18.dp else 12.dp)) {
            val url = remember(photoUrl) { if (photoUrl.isNotBlank()) ApiConfig.mediaUrl(photoUrl) else null }
            Box(
                modifier = Modifier
                    .memberFrame(tier)
                    .size(46.dp.fontScaled())
                    .clip(CircleShape)
                    .background(CrexColors.Background),
                contentAlignment = Alignment.Center
            ) {
                if (url != null) {
                    AsyncImage(
                        model = url,
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.ic_default_player_avatar),
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                }
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name, color = CrexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    MemberTierChip(tier, compact = true)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("SR $sr", color = CrexColors.TextSecondary, fontSize = 10.sp, letterSpacing = 1.sp)
                    XpChip((runs.toIntOrNull() ?: 0) + (fours.toIntOrNull() ?: 0) + (sixes.toIntOrNull() ?: 0) * 2)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(runs, color = CrexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.width(38.dp), textAlign = TextAlign.Center)
            Text(balls, color = CrexColors.TextSecondary, fontSize = 14.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
            Text(fours, color = CrexColors.TextSecondary, fontSize = 14.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center)
            Text(sixes, color = CrexColors.TextSecondary, fontSize = 14.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.width(24.dp))
        }
    }
}

@Composable
fun BowlerRow(
    name: String,
    figures: String,
    overs: String,
    econ: String,
    photoUrl: String = "",
    verified: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .opensPlayer(name)
            .drawBehind { drawLine(color = CrexColors.Border, start = Offset(0f, size.height), end = Offset(size.width, size.height), strokeWidth = 1.dp.toPx()) }
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val tier = memberTierOf(name)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tier.isMember) 18.dp else 12.dp)) {
            val url = remember(photoUrl) { if (photoUrl.isNotBlank()) ApiConfig.mediaUrl(photoUrl) else null }
            Box(
                modifier = Modifier
                    .memberFrame(tier)
                    .size(46.dp.fontScaled())
                    .clip(CircleShape)
                    .background(CrexColors.Background),
                contentAlignment = Alignment.Center
            ) {
                if (url != null) {
                    AsyncImage(
                        model = url,
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.ic_default_player_avatar),
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                }
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name, color = CrexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    if (verified) {
                        Icon(
                            imageVector = Icons.Outlined.Verified,
                            contentDescription = "Verified",
                            tint = CrexColors.AccentBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    MemberTierChip(tier, compact = true)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("BOWLER", color = CrexColors.TextSecondary, fontSize = 10.sp, letterSpacing = 1.sp)
                    XpChip((figures.split("-").getOrNull(0)?.toIntOrNull() ?: 0) * 20 + 5)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(figures, color = CrexColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
            Text(overs, color = CrexColors.TextSecondary, fontSize = 13.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
            Text(econ, color = CrexColors.TextSecondary, fontSize = 13.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.width(24.dp))
        }
    }
}

/** Premium over summary: OVER label · ball circles · runs pill. Highlighted when current. */
@Composable
private fun OverChip(label: String, balls: List<String>, runs: Int, current: Boolean) {
    Row(
        modifier = Modifier
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(12.dp))
            .background(if (current) CrexColors.AccentBlue.copy(alpha = 0.06f) else CrexColors.Surface)
            .border(
                1.dp,
                if (current) CrexColors.AccentBlue.copy(alpha = 0.40f) else CrexColors.Border,
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Fixed-width label so the divider lands in the same place for "1" and "10",
        // and the number sits centred beside the full-height divider line.
        Column(
            modifier = Modifier.widthIn(min = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("OVER", color = CrexColors.TextMuted, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            Text(label, color = CrexColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(CrexColors.Border))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            balls.forEach { BallCircle(ball = it) }
        }
        // Over total — plain black "= N", not a coloured pill.
        Text(
            "= $runs",
            color = CrexColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black
        )
    }
}

/** Small green XP credit chip shown on batter/bowler rows. */
@Composable
private fun XpChip(xp: Int) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(CrexColors.AccentGreen.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    ) {
        Text("+$xp XP", color = CrexColors.AccentGreen, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}
