package com.haraan.app.ui.matches

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.BitmapFactory

// ─────────────────────────────────────────────
//  DESIGN TOKENS
// ─────────────────────────────────────────────
object CrexColors {
    // One neutral off-white for the page AND its cards, the way CREX does it: a match page
    // reads as one calm sheet split by hairlines, not white boxes floating on a blue-grey
    // tint. Cards keep their borders, so they still read as cards.
    val Background      = Color(0xFFF7F7F7)
    val Surface         = Color(0xFFF7F7F7)
    val SurfaceElevated = Color(0xFFF7F7F7)
    val Border          = Color(0xFFE2E8F0) // Clean divider borders (was 0x1AFFFFFF)
    val AccentGreen     = Color(0xFF2563EB) // Haraan Green/Mint
    val AccentYellow    = Color(0xFFF59E0B) // Gold/Amber
    val AccentRed       = Color(0xFFEF4444) // Red/Coral
    val AccentBlue      = Color(0xFF2563EB) // Brand blue
    val TextPrimary     = Color(0xFF0F172A) // Midnight slate (was 0xFFFFFFFF)
    val TextSecondary   = Color(0xFF475569) // Cool grey (was 0xFFA0A5AD)
    val TextMuted       = Color(0xFF94A3B8) // Slate 400 (was 0xFF76777D)
    val LivePulse       = Color(0xFFEF4444)
    val SixBall         = Color(0xFFF59E0B)
    val FourBall        = Color(0xFF2563EB)
    val WicketBall      = Color(0xFFEF4444)
    val DotBall         = Color(0xFFE2E8F0)
    val NormalBall      = Color(0xFFCBD5E1)
}

@Composable
fun TeamLogo(team: String, logoUrl: String, modifier: Modifier = Modifier) {
    // logoUrl may be an uploaded image URL, a default emblem key (action1..4), or blank.
    val emblemRes = com.haraan.app.ui.matches.create.emblemDrawableFor(logoUrl)
    // Frame uploaded photos / emblems in a white roundel with a defined ring, so a logo with
    // a light background reads as a distinct crest against the card instead of blending in.
    if (logoUrl.startsWith("http", ignoreCase = true)) {
        Box(
            modifier = modifier
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, Color(0xFFCBD5E1), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            coil.compose.AsyncImage(
                model = logoUrl,
                contentDescription = team,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        }
        return
    }
    if (emblemRes != null) {
        Box(
            modifier = modifier
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, Color(0xFFCBD5E1), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(emblemRes),
                contentDescription = team,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        }
        return
    }
    val (bgColor, textColor) = when (team.uppercase()) {
        "GT"  -> Color(0xFF1B3F9E) to Color.White
        "RCB" -> Color(0xFF8B0000) to Color(0xFFFFD700)
        "RR"  -> Color(0xFF862D86) to Color(0xFFFFC0CB)
        "MI"  -> Color(0xFF005DA0) to Color(0xFFFFD700)
        "CSK" -> Color(0xFFF5A623) to Color(0xFF003E7E)
        "SRH" -> Color(0xFFEF5C1B) to Color.White
        "KKR" -> Color(0xFF3B1F6B) to Color(0xFFFFD700)
        "DC"  -> Color(0xFF004C97) to Color(0xFFEF1C21)
        "PBKS"-> Color(0xFFCC0001) to Color(0xFFFDB913)
        "PAK" -> Color(0xFF115740) to Color.White
        "AUS" -> Color(0xFF00843D) to Color(0xFFFFCD00)
        "IND" -> Color(0xFF003580) to Color(0xFFFF9933)
        else  -> Color(0xFF1B3F9E) to Color.White
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, Color(0x22FFFFFF), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = team.take(3),
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

/**
 * Guard against impossible scores reaching the hero (demo runaways / bad backend rows).
 * Clamps wickets to 0..10 so "504/30" can only ever render as "504/10".
 */
fun sanitizeScore(raw: String): String {
    val slash = raw.indexOf('/')
    if (slash < 0) return raw
    val runs = raw.substring(0, slash).trim()
    // Keep any trailing suffix (e.g. " (19.2)") that may follow the wickets.
    val rest = raw.substring(slash + 1).trim()
    val wktsStr = rest.takeWhile { it.isDigit() }
    val wkts = wktsStr.toIntOrNull() ?: return raw
    val suffix = rest.removePrefix(wktsStr)
    return "$runs/${wkts.coerceAtMost(10)}$suffix"
}

/**
 * Compact team code for the hero card, derived from whatever name the backend sends.
 * Multi-word names → initials ("Royal Strikers" → "RS"). Single mashed names get split
 * on common South-Indian place suffixes so e.g. "keerthipalle" → "KP", "payasampalle" →
 * "PP". Anything already short (≤4 chars, all caps) is passed through untouched, so a
 * code the server already shortened stays as-is.
 */
fun teamShortCode(raw: String): String {
    val name = raw.trim()
    if (name.isEmpty()) return "?"
    if (name.length <= 4 && name == name.uppercase()) return name

    val words = name.split(Regex("[\\s\\-_]+")).filter { it.isNotBlank() }
    // Only separators ("--"): nothing to shorten, and first() below would throw.
    if (words.isEmpty()) return "?"
    if (words.size >= 2) {
        return words.take(4).joinToString("") { it.first().uppercaseChar().toString() }
    }

    val w = words.first().lowercase().filter { it.isLetterOrDigit() }
    val suffixes = listOf(
        "palle", "palli", "pally", "halli", "nagaram", "nagar", "puram", "palem",
        "valasa", "cherla", "konda", "gudem", "peta", "pet", "wada", "vada",
        "giri", "puri", "pur", "bad"
    )
    for (suf in suffixes) {
        if (w.length > suf.length + 1 && w.endsWith(suf)) {
            val stem = w.dropLast(suf.length)
            return (stem.first().uppercaseChar().toString() + suf.first().uppercaseChar()).take(3)
        }
    }
    return w.take(3).uppercase()
}

/** Real team crest from bundled assets (logos/{code}.png) on a white roundel; monogram fallback. */
@Composable
fun HeroCrest(monogram: String, modifier: Modifier = Modifier, iconRef: String = "") {
    val context = LocalContext.current
    // A team icon chosen at create time wins: a default emblem key (action1..4) maps to a
    // bundled image; an uploaded logo arrives as an http URL.
    val emblemRes = com.haraan.app.ui.matches.create.emblemDrawableFor(iconRef)
    val code = monogram.lowercase().take(3)
    val bitmap = remember(code) {
        runCatching {
            context.assets.open("logos/$code.png").use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
        }.getOrNull()
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White)
            .border(1.5.dp, Color(0xFFCBD5E1), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            emblemRes != null -> androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(emblemRes),
                contentDescription = monogram,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = ContentScale.Crop
            )
            iconRef.startsWith("http", ignoreCase = true) -> coil.compose.AsyncImage(
                model = iconRef,
                contentDescription = monogram,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = ContentScale.Crop
            )
            bitmap != null -> androidx.compose.foundation.Image(
                bitmap = bitmap,
                contentDescription = monogram,
                modifier = Modifier.fillMaxSize().padding(7.dp),
                contentScale = ContentScale.Fit
            )
            else -> Text(monogram.take(3), color = CrexColors.AccentBlue, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun BattingScore(
    modifier: Modifier,
    name: String,
    logo: String,
    score: String,
    overs: String,
    stats: List<Pair<String, String>>,
    batting: Boolean = true,
    /** The side's full name ("Seethapuram"); the code is still used for the crest. */
    fullName: String = "",
) {
    val code = teamShortCode(name)
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroCrest(code, Modifier.size(26.dp), iconRef = logo)
            Spacer(Modifier.width(8.dp))
            Text(
                fullName.ifBlank { code }, color = HeroInk, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            // Once the match is over nobody is batting — the line just names the side.
            if (batting) Text("  ·  batting", color = HeroInk.copy(alpha = 0.6f), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(4.dp))
        val slash = score.indexOf('/')
        val runs = if (slash >= 0) score.substring(0, slash) else score
        val wkts = if (slash >= 0) score.substring(slash) else ""
        // Roll the runs up to the new total instead of hard-swapping, so a boundary reads
        // as the number *climbing*. Non-numeric scores fall through as-is.
        val runsInt = runs.toIntOrNull()
        val animatedRuns by androidx.compose.animation.core.animateIntAsState(
            targetValue = runsInt ?: 0,
            animationSpec = androidx.compose.animation.core.tween(550, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            label = "runsRoll"
        )
        val tnum = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (runsInt != null) animatedRuns.toString() else runs,
                color = HeroInk, fontSize = 46.sp,
                fontFamily = com.haraan.app.theme.ArchivoDisplay,
                letterSpacing = (-1.5).sp, style = tnum,
            )
            if (wkts.isNotEmpty()) {
                Text(
                    wkts, color = HeroInk.copy(alpha = 0.55f), fontSize = 24.sp,
                    fontFamily = com.haraan.app.theme.ArchivoDisplay,
                    modifier = Modifier.padding(bottom = 6.dp), style = tnum,
                )
            }
            if (overs.isNotBlank()) {
                Text(
                    "  ($overs)", color = HeroInk.copy(alpha = 0.75f), fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 9.dp), style = tnum,
                )
            }
        }
        if (stats.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                stats.forEach { (label, value) -> HeroStat(label, value) }
            }
        }
    }
}

/**
 * Both innings of a finished match side by side, the way CREX sets a result: the side that
 * batted first on the left, the chasers mirrored on the right, a bolt between them. The
 * winner keeps full ink and a WON tag; the other side is quieter. Then the result.
 */
@Composable
private fun FinishedScores(state: MatchUiState) {
    val win = Color(0xFF2563EB) // brand blue
    val rows = listOf(1, 2).map { team ->
        val inn = state.inningsCards.lastOrNull { it.battingTeam == team }
        val code = if (team == 1) state.team1 else state.team2
        val full = (if (team == 1) state.team1FullName else state.team2FullName).ifBlank { code }
        val logo = if (team == 1) state.team1Logo else state.team2Logo
        FinishedRow(
            team, code, full, logo,
            score = inn?.let { "${it.runs}/${it.wickets}" }.orEmpty(),
            overs = inn?.overs.orEmpty(),
        )
    }
    // Batting order, not team number: whoever batted first sits on the left.
    val firstBat = state.inningsCards.firstOrNull()?.battingTeam ?: 1
    val (left, right) = rows.sortedBy { if (it.team == firstBat) 0 else 1 }.let { it[0] to it[1] }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FinishedSides(left, right, state.winnerTeam, win, bolt = 26.dp)
        val result = state.resultLabel.trim()
        // The day it was played, from "11 Dec 2026, 2:50 PM".
        val date = state.startLabel.substringBefore(",").trim()
        if (result.isNotBlank() || date.isNotBlank()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(HeroInk.copy(alpha = 0.16f)))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    result, color = win, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (date.isNotBlank()) {
                    Spacer(Modifier.width(10.dp))
                    Text(date, color = HeroInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

/**
 * A finished match as the match page sets its result — format line, both sides with crests
 * and the bolt between, then the result and the day — for cards elsewhere (the Pulse
 * ActionBoard). [firstBat] is the team (1/2) that batted first; [winner] 1/2, 0 for a tie,
 * null when there was none.
 */
@Composable
fun FinishedResultCard(
    header: String,
    team1: String, team1Logo: String, score1: String, overs1: String,
    team2: String, team2Logo: String, score2: String, overs2: String,
    firstBat: Int,
    winner: Int?,
    result: String,
    date: String,
    modifier: Modifier = Modifier,
) {
    val win = Color(0xFF2563EB)
    val rows = listOf(
        FinishedRow(1, team1, team1, team1Logo, score1, overs1),
        FinishedRow(2, team2, team2, team2Logo, score2, overs2),
    )
    val (left, right) = rows.sortedBy { if (it.team == firstBat) 0 else 1 }.let { it[0] to it[1] }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFF7F9FD))
            .border(1.dp, Color(0xFFD5E0F2), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (header.isNotBlank()) Text(
            header.uppercase(), color = HeroInk, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        FinishedSides(left, right, winner, win, bolt = 22.dp)
        if (result.isNotBlank() || date.isNotBlank()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(HeroInk.copy(alpha = 0.12f)))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    result, color = win, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (date.isNotBlank()) {
                    Spacer(Modifier.width(10.dp))
                    Text(date, color = HeroInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

private data class FinishedRow(
    val team: Int, val code: String, val full: String, val logo: String, val score: String, val overs: String,
)

/**
 * Both sides and the bolt between them. On a narrow phone the pieces tighten and the figures
 * are sized in dp, so "187/10 (20.0)" always holds one line beside a round crest.
 */
@Composable
private fun FinishedSides(left: FinishedRow, right: FinishedRow, winner: Int?, win: Color, bolt: Dp) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth / androidx.compose.ui.platform.LocalDensity.current.fontScale < 390.dp
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FinishedSide(left, won = left.team == winner, compact = compact, mirrored = false, win = win, modifier = Modifier.weight(1f))
            Icon(
                androidx.compose.material.icons.Icons.Filled.Bolt,
                contentDescription = null,
                tint = HeroInk.copy(alpha = 0.18f),
                modifier = Modifier.padding(horizontal = if (compact) 3.dp else 6.dp).size(if (compact) 18.dp else bolt),
            )
            FinishedSide(right, won = right.team == winner, compact = compact, mirrored = true, win = win, modifier = Modifier.weight(1f))
        }
    }
}

/** One side of a finished result: crest, short code (+ WON), and the score with its overs. */
@Composable
private fun FinishedSide(r: FinishedRow, won: Boolean, compact: Boolean, mirrored: Boolean, win: Color, modifier: Modifier = Modifier) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scoreSize = if (compact) with(density) { 22.dp.toSp() } else 26.sp
    val oversSize = if (compact) with(density) { 11.5.dp.toSp() } else 12.5.sp
    val crestGap = if (compact) 8.dp else 10.dp
    // Both sides in full ink: the losing score is still a fact to read, not a footnote.
    val ink = HeroInk
    val code = teamShortCode(r.code)
    val tnum = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
    val crest: @Composable () -> Unit = { HeroCrest(code, Modifier.size(if (compact) 30.dp else 36.dp), iconRef = r.logo) }
    val text: @Composable () -> Unit = {
        Column(horizontalAlignment = if (mirrored) Alignment.End else Alignment.Start) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (mirrored && won) { WonTag(win); Spacer(Modifier.width(6.dp)) }
                Text(
                    code, color = HeroInk, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
                if (!mirrored && won) { Spacer(Modifier.width(6.dp)); WonTag(win) }
            }
            Spacer(Modifier.height(1.dp))
            if (r.score.isBlank()) {
                Text("Did not bat", color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            } else {
                val overs: @Composable () -> Unit = {
                    if (r.overs.isNotBlank()) Text(
                        "(${r.overs})", color = HeroInk, fontSize = oversSize,
                        fontWeight = FontWeight.Medium, style = tnum, maxLines = 1, softWrap = false,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    if (mirrored) { overs(); Spacer(Modifier.width(4.dp)) }
                    Text(
                        r.score, color = ink, fontSize = scoreSize, fontWeight = FontWeight.Black,
                        maxLines = 1, softWrap = false, style = tnum,
                    )
                    if (!mirrored) { Spacer(Modifier.width(4.dp)); overs() }
                }
            }
        }
    }
    Row(
        modifier,
        horizontalArrangement = if (mirrored) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mirrored) { text(); Spacer(Modifier.width(crestGap)); crest() }
        else { crest(); Spacer(Modifier.width(crestGap)); text() }
    }
}

@Composable
private fun WonTag(win: Color) {
    Text(
        "WON", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(win).padding(horizontal = 5.dp, vertical = 2.dp),
    )
}

/** The fielding side on one quiet line: crest, code, and its score or "Yet to bat". */
@Composable
private fun FieldingLine(name: String, logo: String, score: String, fullName: String = "") {
    val code = teamShortCode(name)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HeroCrest(code, Modifier.size(20.dp), iconRef = logo)
        Spacer(Modifier.width(8.dp))
        Text(
            fullName.ifBlank { code }, color = HeroInk.copy(alpha = 0.82f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            score.ifBlank { "Yet to bat" },
            color = HeroInk.copy(alpha = if (score.isBlank()) 0.6f else 0.85f),
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

private fun overBallInk(b: String): Color = when {
    b == "4" -> CrexColors.AccentBlue
    b == "6" -> Color(0xFF15803D)
    // "WD" / "WD+1" start with W too — a wide is an extra, not a wicket.
    b.uppercase().startsWith("WD") -> Color(0xFFB45309)
    b.startsWith("W") -> CrexColors.WicketBall
    b.any { it.isLetter() } -> Color(0xFFB45309)
    b == "•" || b == "0" -> Color(0xFF94A3B8)
    else -> Color(0xFF0F172A)
}

/**
 * The over so far, one disc per delivery and an empty ring for each ball still to come —
 * the same strip a scorer keeps in the book, so a viewer can read the over at a glance.
 */
@Composable
private fun ThisOverStrip(balls: List<String>) {
    val shown = balls.takeLast(7)
    val slots = maxOf(6, shown.size)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("THIS OVER", color = HeroInk.copy(alpha = 0.6f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Spacer(Modifier.width(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 0 until slots) {
                val b = shown.getOrNull(i)
                if (b == null) {
                    Box(Modifier.size(22.dp).border(1.dp, HeroInk.copy(alpha = 0.28f), CircleShape))
                } else {
                    val ink = overBallInk(b)
                    val boundary = b == "4" || b == "6" || (b.startsWith("W") && !b.uppercase().startsWith("WD"))
                    // "WD+1" won't fit a 22dp disc: a one-line pill instead.
                    val wide = b.length > 2
                    val shape = if (wide) androidx.compose.foundation.shape.RoundedCornerShape(11.dp) else CircleShape
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 22.dp)
                            .height(22.dp)
                            .clip(shape)
                            .background(Color.White)
                            .border(if (boundary) 1.5.dp else 1.dp, if (boundary) ink else HeroHairline, shape)
                            .padding(horizontal = if (wide) 5.dp else 0.dp),
                    ) {
                        Text(b, color = ink, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/**
 * How the latest wicket of the current innings fell, as an umpire's word: "RUN OUT",
 * "LBW", "BOWLED", "CAUGHT", "STUMPED", "HIT WICKET". Read from the batting card's
 * dismissal ("run out (X)", "lbw b Y", "c X b Y"…); null when the card has no wicket yet,
 * so the caller falls back to plain "OUT".
 */
internal fun lastDismissalKind(innings: List<InningsCard>): String? {
    val card = innings.lastOrNull() ?: return null
    val fow = card.fallOfWickets.lastOrNull() ?: return null
    val how = card.batters.lastOrNull { it.name == fow.batter && it.out }?.dismissal
        ?.trim()?.lowercase().orEmpty()
    return when {
        how.isBlank() -> null
        how.startsWith("run out") -> "RUN OUT"
        how.startsWith("lbw") -> "LBW"
        how.startsWith("st ") || how.startsWith("stumped") -> "STUMPED"
        how.startsWith("c & b") || how.startsWith("c and b") -> "CAUGHT & BOWLED"
        how.startsWith("c ") || how.startsWith("caught") -> "CAUGHT"
        how.startsWith("b ") || how.startsWith("bowled") -> "BOWLED"
        how.startsWith("hit wicket") || how.startsWith("hw") -> "HIT WICKET"
        how.startsWith("retired") -> "RETIRED"
        else -> null
    }
}

@Composable
private fun HeroLastBall(state: MatchUiState) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 6.dp)
    ) {
        val inPlay = state.ballInPlay && state.isLive
        val moment = if (inPlay) BallMoment.of(state.ballMoment) else null
        // In the air the ball itself rises into this space, so no label sits over it.
        if (inPlay && moment != BallMoment.AIR) {
            Text(
                if (moment != null) "LIVE" else "BOWLING",
                color = moment?.color ?: HeroInk,
                fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp
            )
            Spacer(Modifier.height(8.dp))
        }
        val lastBall = state.thisOver.lastOrNull() ?: "•"
        // Identity of the delivery, not its value: the screen refetches on a poll and on
        // every realtime nudge, and keyed on "6" a six would replay its burst every few
        // seconds. Overs advance per legal ball and the over's ball list grows per
        // delivery, so the pair moves exactly once per ball and never on a refetch.
        val ballKey = state.overs + "|" + state.thisOver.size + "|" + lastBall
        var burst by remember { mutableStateOf<BurstKind?>(null) }
        val fired = rememberBurst(ballKey = ballKey, lastBall = lastBall, isLive = state.isLive)
        // Keyed on the EVENT (kind + ball), not the kind: back-to-back sixes are two
        // moments, and keying on "SIX" would leave the second one silent.
        LaunchedEffect(fired?.ballKey) { if (fired != null) burst = fired.kind }

        // The burst tracker above stays composed through the delivery on purpose: if it
        // left with the glyph, it would re-seed on return and the FOUR that ends the
        // animation would land silently.
        Box(contentAlignment = Alignment.Center) {
            if (inPlay) {
                // The scorer tapped BALL: the bowler is running in. Loops until the result
                // lands, then the slot hands back to the last-ball glyph and its burst.
                when {
                    moment == null -> DeliveryInPlay(Modifier.size(width = 80.dp, height = 76.dp))
                    // Up in the air: the same ball, hanging high and slow — everyone waits.
                    // The words sit in the middle and the ball climbs out from behind them.
                    moment == BallMoment.AIR -> BallInAir(Modifier.size(width = 104.dp, height = 80.dp))
                    else -> MomentCaption(moment, Modifier.size(width = 92.dp, height = 76.dp))
                }
            } else {
                // The umpire gives the signal for the last ball; the caption under him
                // names it, or reads the runs when there is no signal to give.
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val call = UmpireCall.of(lastBall)
                    // No signal to give (0, 1, 2, 3, 5…): the runs stand in his place, at his size.
                    val runs = lastBall.trim().let { if (it == "•" || it == ".") "0" else it }
                    val plainRuns = state.thisOver.isNotEmpty() && call == UmpireCall.STAND
                    val dismissal = if (call == UmpireCall.OUT) lastDismissalKind(state.inningsCards) else null
                    if (dismissal?.startsWith("CAUGHT") == true) {
                        // Caught: the hands taking it out of the sky, not the finger.
                        CatchSignal(
                            ballKey = ballKey,
                            holdMs = HeroFlashMs,
                            modifier = Modifier.size(width = 80.dp, height = 92.dp),
                        )
                    } else if (plainRuns) {
                        RunsSignal(
                            runs = runs,
                            ballKey = ballKey,
                            color = HeroInk,
                            modifier = Modifier.size(width = 80.dp, height = 92.dp),
                        )
                    } else {
                        UmpireSignal(
                            ball = lastBall,
                            ballKey = ballKey,
                            holdMs = HeroFlashMs,
                            modifier = Modifier.size(width = 80.dp, height = 92.dp),
                        )
                    }
                    val caption = when {
                        state.thisOver.isEmpty() -> "LAST BALL"
                        // A wicket names how it fell, read from the scorecard's dismissal.
                        call == UmpireCall.OUT -> lastDismissalKind(state.inningsCards) ?: call.caption
                        call != UmpireCall.STAND -> call.caption
                        runs == "0" -> "DOT BALL"
                        runs == "1" -> "RUN"
                        else -> "RUNS"
                    }
                    Text(
                        caption, color = HeroInk,
                        fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp, maxLines = 1,
                    )
                }
            }
            // Overlaid, so the burst can spill past the centre column without moving any
            // of the hero's layout — a score that shifted sideways on every six would be
            // worse than no animation.
            BoundaryBurst(
                kind = burst,
                modifier = Modifier.size(190.dp),
                onFinished = { burst = null },
            )
        }
    }
}

/**
 * The ball is up in the air. The motion follows CREX's Live tab: the ball leaves the words,
 * climbs and GROWS as it comes at you with a thin swoosh behind it, then hangs bobbing, and
 * slips away to launch again every few seconds until the result lands. The words are set
 * like CREX's too (squared semi-condensed bold, [com.haraan.app.theme.SairaCondensed]).
 */
@Composable
private fun BallInAir(modifier: Modifier = Modifier) {
    // 0 = a dot on the "l", 1 = parked above "air".
    val launch = remember { Animatable(0f) }
    val life = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            launch.snapTo(0f)
            life.snapTo(1f)
            launch.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
            kotlinx.coroutines.delay(2300)
            // Slips away quickly, a beat of just the words, then up again.
            life.animateTo(0f, tween(140))
            kotlinx.coroutines.delay(260)
        }
    }
    val loop = rememberInfiniteTransition(label = "air")
    val bob by loop.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob"
    )
    val spin by loop.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "spin"
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        // Set the way live-score apps set it: squared semi-condensed bold, in the
        // scoreboard's ink. It sinks a hair as the ball goes up off it.
        Text(
            "Ball in Air",
            color = HeroInk,
            fontSize = 20.sp,
            fontFamily = com.haraan.app.theme.SairaCondensed,
            fontWeight = FontWeight.Bold,
            maxLines = 1, softWrap = false,
            modifier = Modifier
                .padding(top = 24.dp)
                .graphicsLayer { translationY = 2.dp.toPx() * launch.value * life.value },
        )
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val p = launch.value
            val alive = life.value
            if (alive <= 0.01f) return@Canvas
            // Out of the gap after "Ball", up one line, parking above "in" with its
            // underside just touching the tops of the letters.
            val s = Offset(w * 0.43f, h * 0.76f)
            val k = Offset(w * 0.42f, h * 0.50f)
            val e = Offset(w * 0.54f, h * 0.44f)
            fun at(u: Float): Offset {
                val a = 1f - u
                return Offset(a * a * s.x + 2 * a * u * k.x + u * u * e.x, a * a * s.y + 2 * a * u * k.y + u * u * e.y)
            }
            val rMax = h * 0.095f
            // A dot on the letter that swells to full size: coming towards the camera.
            val r = rMax * (0.16f + 0.84f * p)
            val hang = p >= 0.999f
            val lift = if (hang) bob * rMax * 0.22f else 0f
            val c = at(p) + Offset(0f, lift)

            // Swoosh: two thin speed-streaks curving away behind the ball along its path,
            // strongest at the ball and fading out. While it hangs, a short tail stays.
            val tail = if (hang) 0.75f else 0.85f
            val steps = 12
            val stroke = r * 0.16f
            for (side in listOf(-0.42f, 0.42f)) {
                var prev: Offset? = null
                for (i in 0..steps) {
                    val f = i / steps.toFloat()
                    val u = (p - tail * f).coerceAtLeast(0f)
                    val here = at(u)
                    val ahead = at((u + 0.02f).coerceAtMost(1f))
                    // Perpendicular to the path, so the streaks run either side of it.
                    val dx = ahead.x - here.x
                    val dy = ahead.y - here.y
                    val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
                    val n = Offset(-dy / len, dx / len) * (r * side * (1f - 0.5f * f))
                    val pt = here + n + Offset(0f, lift * (1f - f))
                    prev?.let {
                        drawLine(
                            HeroInk.copy(alpha = 0.42f * (1f - f) * alive),
                            it, pt,
                            strokeWidth = stroke * (1f - 0.6f * f),
                            cap = StrokeCap.Round,
                        )
                    }
                    prev = pt
                }
            }

            // The ball itself: lacquered leather, lit from the top left, seam turning.
            val life = alive
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFE5534B).copy(alpha = life), Color(0xFFB71C1C).copy(alpha = life), Color(0xFF6D0F0F).copy(alpha = life)),
                center = Offset(c.x - r * 0.35f, c.y - r * 0.4f),
                radius = r * 1.5f
            ),
            radius = r, center = c
        )
        rotate(spin, pivot = c) {
            val band = r * 0.16f
            for (side in listOf(-1f, 1f)) {
                drawLine(
                    Color(0xFFF5E9D6).copy(alpha = 0.95f * life),
                    Offset(c.x + side * band, c.y - r * 0.93f),
                    Offset(c.x + side * band, c.y + r * 0.93f),
                    strokeWidth = r * 0.08f
                )
            }
        }
        drawCircle(
            Color.White.copy(alpha = 0.35f * life),
            radius = r * 0.22f,
            center = Offset(c.x - r * 0.42f, c.y - r * 0.45f)
        )
        }
    }
}

/**
 * A moment on the ball in play — CATCH DROPPED, MISFIELD… — as the scorer calls it. The
 * words land with a small thump and then breathe, so a viewer glancing back sees it is
 * still happening; the result replaces it the moment it is scored.
 */
@Composable
private fun MomentCaption(moment: BallMoment, modifier: Modifier = Modifier) {
    val pop = remember(moment) { Animatable(0.6f) }
    LaunchedEffect(moment) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f)) }
    val loop = rememberInfiniteTransition(label = "moment")
    val breathe by loop.animateFloat(
        initialValue = 1f, targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe"
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(
            moment.caption.replace(" ", "\n"),
            color = moment.color,
            fontSize = 17.sp, lineHeight = 18.sp,
            fontFamily = com.haraan.app.theme.ArchivoDisplay,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.graphicsLayer {
                scaleX = pop.value; scaleY = pop.value
                alpha = breathe
            },
        )
    }
}

/**
 * The ball is in play: one cricket ball bouncing on the spot, like a chat "typing…" dot.
 *
 * It replaced a little pitch strip with a ball flying down it, which at 84dp read as a
 * cartoon and never looked like a real ball. A single ball that falls with real gravity
 * (a parabola in time, so it hangs at the top and hits hard), squashes for a beat on the
 * ground and spins a little each bounce reads as "waiting on this ball" without pretending
 * to show where it went.
 */
@Composable
private fun DeliveryInPlay(modifier: Modifier = Modifier, high: Boolean = false) {
    val loop = rememberInfiniteTransition(label = "delivery")
    // In the air it goes higher and hangs: a skier everyone is watching come down.
    val period = if (high) 1500 else 760
    val t by loop.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(period, easing = LinearEasing), RepeatMode.Restart),
        label = "t"
    )
    // The seam turns a half-turn per bounce, so the ball is visibly a ball and not a dot.
    val spin by loop.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(period * 2, easing = LinearEasing), RepeatMode.Restart),
        label = "spin"
    )
    val leather = Color(0xFFB71C1C)
    val leatherDark = Color(0xFF6D0F0F)
    val leatherLight = Color(0xFFE5534B)
    val seam = Color(0xFFF5E9D6)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val r = minOf(w, h) * (if (high) 0.16f else 0.20f)
        val groundY = h * 0.90f
        val rise = h * (if (high) 0.66f else 0.46f)

        // Height 0..1: a parabola in time is exactly how a thrown ball moves.
        val height = 4f * t * (1f - t)
        // Squash only in the instant around touching down, then spring back to round.
        val edge = minOf(t, 1f - t)
        val contact = (1f - edge / 0.07f).coerceIn(0f, 1f)
        val squashY = 1f - 0.22f * contact
        val stretchX = 1f + 0.16f * contact
        // A touch of stretch on the way through the middle of the fall, where it is fastest.
        val speedStretch = 1f + 0.06f * (1f - height) * (1f - contact)

        // Shadow: tight and dark on the ground, wide and faint when the ball is up.
        val shW = r * (2.1f - 0.9f * height) * stretchX
        val shH = r * 0.45f * (1f - 0.35f * height)
        drawOval(
            Color.Black.copy(alpha = 0.22f * (1f - 0.65f * height)),
            topLeft = androidx.compose.ui.geometry.Offset(cx - shW / 2f, groundY - shH / 2f),
            size = androidx.compose.ui.geometry.Size(shW, shH)
        )

        val ballBottom = groundY - rise * height
        val sy = squashY * speedStretch
        // Stretched taller is also a touch narrower, so the ball keeps its volume.
        val sx = stretchX / kotlin.math.sqrt(speedStretch)

        // Scaled about the point touching the ground, so a squash flattens onto the pitch
        // instead of shrinking in mid-air.
        withTransform({
            scale(sx, sy, pivot = androidx.compose.ui.geometry.Offset(cx, ballBottom))
        }) {
            val c = androidx.compose.ui.geometry.Offset(cx, ballBottom - r)
            // Lit from the top left: a lacquered leather ball, not a flat red disc.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(leatherLight, leather, leatherDark),
                    center = androidx.compose.ui.geometry.Offset(c.x - r * 0.35f, c.y - r * 0.4f),
                    radius = r * 1.5f
                ),
                radius = r, center = c
            )
            // The seam: a band across the ball, with its stitching, turning as it spins.
            rotate(spin, pivot = c) {
                val band = r * 0.16f
                for (side in listOf(-1f, 1f)) {
                    drawLine(
                        seam.copy(alpha = 0.95f),
                        androidx.compose.ui.geometry.Offset(c.x + side * band, c.y - r * 0.93f),
                        androidx.compose.ui.geometry.Offset(c.x + side * band, c.y + r * 0.93f),
                        strokeWidth = r * 0.07f
                    )
                }
                val stitches = 7
                for (i in 0 until stitches) {
                    val y = c.y - r * 0.75f + i * (r * 1.5f / (stitches - 1))
                    for (side in listOf(-1f, 1f)) {
                        drawLine(
                            seam.copy(alpha = 0.8f),
                            androidx.compose.ui.geometry.Offset(c.x + side * band * 1.0f, y),
                            androidx.compose.ui.geometry.Offset(c.x + side * band * 2.1f, y - r * 0.08f),
                            strokeWidth = r * 0.05f
                        )
                    }
                }
            }
            // A soft specular glint sells the shine.
            drawCircle(
                Color.White.copy(alpha = 0.35f),
                radius = r * 0.22f,
                center = androidx.compose.ui.geometry.Offset(c.x - r * 0.42f, c.y - r * 0.45f)
            )
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = HeroInk.copy(alpha = 0.62f), fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)) { append("$label  ") }
            withStyle(SpanStyle(color = HeroInk, fontWeight = FontWeight.Bold)) { append(value) }
        },
        fontSize = 10.5.sp
    )
}

/** Ink on the hero's pale blue wash — a deep navy so it stays in the blue family. */
private val HeroInk = Color(0xFF0F2A5C)
private val HeroHairline = Color(0xFFCFDDF6)
/** How long the card flashes on a 4, 6 or wicket before the umpire gives the signal. */
private const val HeroFlashMs = 1000L

// ─────────────────────────────────────────────
//  1. LIVE SCORE CARD
// ─────────────────────────────────────────────
@Composable
fun LiveScoreCard(state: MatchUiState, modifier: Modifier = Modifier) {
    val breathe = rememberInfiniteTransition(label = "breathe")
    val glow by breathe.animateFloat(
        initialValue = 0.15f, targetValue = 0.40f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "glow"
    )

    // ── Live-event reaction: when a new ball is a 4/6/W, the hero card flashes a colour
    // wash and gives a tiny scale "pop". The haptic itself is fired by ScoringRibbon, so
    // here we only add the visual payoff (keyed to the same thisOver signal). ──
    val pulse = remember { Animatable(0f) }
    var pulseColor by remember { mutableStateOf(Color.Transparent) }
    var firstBall by remember { mutableStateOf(true) }
    LaunchedEffect(state.thisOver) {
        if (firstBall) { firstBall = false; return@LaunchedEffect }
        val flash = when (UmpireCall.of(state.thisOver.lastOrNull().orEmpty())) {
            UmpireCall.FOUR -> CrexColors.FourBall
            UmpireCall.SIX -> Color(0xFF15803D)
            UmpireCall.OUT -> CrexColors.WicketBall
            else -> null
        }
        if (flash != null) {
            // One second of flash — two quick blinks, then a fade — and only then does the
            // umpire come up with the signal (he waits out [HeroFlashMs]).
            pulseColor = flash
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(80))
            pulse.animateTo(0.3f, tween(170))
            pulse.animateTo(1f, tween(100))
            pulse.animateTo(0f, tween(HeroFlashMs.toInt() - 350, easing = FastOutSlowInEasing))
        }
    }
    // 1f pulse → ~4% larger, settling back — a subtle heartbeat, not a bounce.
    val popScale = 1f + pulse.value * 0.02f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CrexColors.Background)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
      // The scrolling ribbon is a live-match thing: once the match is over the card loses
      // its band, the last-ball signal and the crawl, so it reads as a final score.
      val band = if (state.isLive) 18.dp else 0.dp
      Box(modifier = Modifier.fillMaxWidth()) {
        // White label band behind the card — the host for the scrolling event ribbon
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(RibbonCardRadius))
                .background(CrexColors.Surface)
                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(RibbonCardRadius))
        )
        // Gradient hero card, inset by `band` so the white ring shows around it
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(band)
                .graphicsLayer { scaleX = popScale; scaleY = popScale }
                .clip(RoundedCornerShape(RibbonCardRadius - band))
                .background(
                    // Live: brand blue thinned with white, a soft wash that still reads as
                    // Haraan. Finished: the page's own shade, a result card rather than a live board.
                    if (state.isLive) Brush.linearGradient(
                        0f to Color(0xFFF3F7FF),
                        1f to Color(0xFFE2ECFE),
                    ) else androidx.compose.ui.graphics.SolidColor(CrexColors.Surface)
                )
                .drawWithContent {
                    drawContent()
                    if (pulse.value > 0f) drawRect(pulseColor.copy(alpha = pulse.value * 0.42f))
                }
                .border(1.dp, HeroHairline, RoundedCornerShape(RibbonCardRadius - band))
                .padding(horizontal = 18.dp, vertical = if (state.isLive) 10.dp else 14.dp)
        ) {
                // Innings replayed from the ball log are the truth for who is in and what the
                // first side made; the flat score fields only guess the batting side from the
                // last over's tag, which in a chase can leave the first total on the wrong row.
                val cards = state.inningsCards
                val current = cards.lastOrNull()
                val battingIsTeam2 = (current?.battingTeam ?: state.battingTeam) == 2
                val firstInnings = if (current != null) cards.firstOrNull { it !== current && it.battingTeam != current.battingTeam } else null
                val battingScore = current?.let { "${it.runs}/${it.wickets}" } ?: sanitizeScore(state.score)
                val battingOvers = current?.overs?.ifBlank { null } ?: state.overs
                val fieldingScore = when {
                    firstInnings != null -> "${firstInnings.runs}/${firstInnings.wickets} (${firstInnings.overs})"
                    // Only one innings so far: the other side hasn't batted, whatever "0"
                    // the flat field carries.
                    current != null || state.innings <= 1 -> sanitizeScore(state.opponentScore).let {
                        if (it.trim() in setOf("", "0", "0/0")) "" else it
                    }
                    else -> sanitizeScore(state.opponentScore)
                }
                // The chase, worked from the same two innings the Live tab's chase card uses.
                val chase = if (firstInnings != null && current != null && state.isLive) {
                    val maxOvers = Regex("(\\d+)").find(state.competition)?.value?.toIntOrNull()?.takeIf { it > 0 } ?: 20
                    val bowled = current.overs.split(".").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 6 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
                    val need = (firstInnings.runs + 1 - current.runs).coerceAtLeast(0)
                    (need to (maxOvers * 6 - bowled).coerceAtLeast(0)).takeIf { it.first > 0 }
                } else null
                // Format on the left, toss on the right — the small print above a TV score.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOf(
                            state.competition.ifBlank { if (state.isLive) "Live" else state.status.ifBlank { "Match" } },
                            state.groundLabel,
                            // Where it is played: the venue's first part ("Siddhavattam").
                            state.venue.substringBefore(",").trim(),
                        ).filter { it.isNotBlank() }.joinToString("  ·  ").uppercase(),
                        // Full ink: the format / ground / place line is information, not decoration.
                        color = HeroInk, fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.toss.isNotBlank()) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Toss: " + state.toss, color = HeroInk,
                            fontSize = 10.5.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            // A long team name must not push the format line off the card.
                            modifier = Modifier.widthIn(max = 230.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (state.isLive) 4.dp else 10.dp))

                if (!state.isLive) {
                    // Finished: no side is batting any more, so neither owns the card. Both
                    // innings at the same size, the winner first in full ink with a WON tag,
                    // then the result.
                    FinishedScores(state)
                    return@Column
                }

                // The batting side owns the card; the last ball sits beside its score.
                val stats = buildList {
                    if (state.crr.isNotBlank()) add("CRR" to state.crr)
                    if (state.rrr.isNotEmpty()) add("RRR" to state.rrr)
                    if (chase != null) add("NEED" to "${chase.first} off ${chase.second}")
                    else if (state.runsNeeded != null && state.ballsLeft != null) add("NEED" to "${state.runsNeeded} off ${state.ballsLeft}")
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BattingScore(
                        modifier = Modifier.weight(1f),
                        name = if (battingIsTeam2) state.team2 else state.team1,
                        logo = if (battingIsTeam2) state.team2Logo else state.team1Logo,
                        score = battingScore,
                        overs = battingOvers,
                        stats = stats,
                        batting = state.isLive,
                        fullName = if (battingIsTeam2) state.team2FullName else state.team1FullName,
                    )
                    if (state.isLive) HeroLastBall(state = state)
                }

                Spacer(modifier = Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(HeroInk.copy(alpha = 0.16f)))
                Spacer(modifier = Modifier.height(8.dp))

                FieldingLine(
                    name = if (battingIsTeam2) state.team1 else state.team2,
                    logo = if (battingIsTeam2) state.team1Logo else state.team2Logo,
                    score = fieldingScore,
                    fullName = if (battingIsTeam2) state.team1FullName else state.team2FullName,
                )

                if (state.isLive) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ThisOverStrip(state.thisOver)
                } else {
                    val result = state.resultLabel.trim()
                    if (result.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            result,
                            color = HeroInk,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

        }
        if (state.isLive) ScoringRibbon(modifier = Modifier.matchParentSize(), state = state, band = band)
      }
    }
}

/**
 * Scrolling event word-mark that wraps the white band around the hero card, rotated per edge.
 * FOUR/SIX render green, WICKET red; otherwise a calm grey "HARAAN LIVE". The word alternates
 * with the brand monogram, cut in the same colour — see [drawSeamRibbon].
 */
@Composable
private fun ScoringRibbon(modifier: Modifier = Modifier, state: MatchUiState, band: Dp) {
    // The ribbon shows the boundary/wicket word while the MOST RECENT ball is a 4/6/W,
    // and reverts to the calm grey "HARAAN LIVE" on the next (non-boundary) ball.
    val (word, argb) = if (state.ballInPlay && state.isLive) {
        BallMoment.of(state.ballMoment)?.let { it.caption.replace(" ", "  ") to it.color.toArgb() }
            ?: ("BALL  IN  PLAY" to android.graphics.Color.rgb(37, 99, 235))
    } else when (state.thisOver.lastOrNull()) {
        "6" -> "SIX" to android.graphics.Color.rgb(22, 163, 74)
        "4" -> "FOUR" to android.graphics.Color.rgb(37, 99, 235)
        "W" -> "WICKET" to android.graphics.Color.rgb(214, 40, 40)
        else -> "HARAAN  LIVE" to android.graphics.Color.argb(135, 100, 116, 139)
    }
    val mark = rememberRibbonMark(word, argb)

    // Calm continuous crawl…
    val transition = rememberInfiniteTransition(label = "ribbon")
    val basePhase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    // …plus a one-shot fast burst synced to each new ball outcome. Visual only: the
    // PHYSICAL half of a boundary belongs to BoundaryBurst, which owns one haptic per
    // delivery with a signature per event. This used to fire its own confirm tick too,
    // and the two landed on the same ball a few milliseconds apart — on a real phone
    // that reads as one smeared buzz rather than two deliberate ones.
    val boost = remember { Animatable(0f) }
    var firstRun by remember { mutableStateOf(true) }
    LaunchedEffect(state.thisOver) {
        if (firstRun) { firstRun = false; return@LaunchedEffect }
        when (state.thisOver.lastOrNull()) {
            "4" -> boost.animateTo(boost.value + 2.2f, tween(950, easing = FastOutSlowInEasing))
            "6" -> boost.animateTo(boost.value + 3.0f, tween(1100, easing = FastOutSlowInEasing))
            "W" -> boost.animateTo(boost.value + 2.6f, tween(1000, easing = FastOutSlowInEasing))
            else -> {}
        }
        // Keep the accumulated offset bounded (period = 1 segment) so it never drifts off-path.
        boost.snapTo(boost.value.mod(1f))
    }

    Canvas(modifier = modifier) {
        drawSeamRibbon(
            word = word,
            argb = argb,
            band = band,
            phase = (basePhase + boost.value).mod(1f),
            mark = mark,
        )
    }
}
