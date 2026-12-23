package com.haraan.app.ui.matches.tabs

import com.haraan.app.ui.matches.CrexColors
import android.annotation.SuppressLint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haraan.app.R
import com.haraan.app.ui.matches.MatchMilestone
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.matches.MvpPlayer
import java.text.NumberFormat
import java.util.Locale

/**
 * Milestones: what this match meant beyond its scorecard.
 *
 * Two kinds, read off the server (`milestones` on the match payload):
 *  · **Career marks** crossed in this match — 500 runs, 25 wickets, 10 matches — with the
 *    road to the next one drawn under it, because "427 to go" is what makes a player open
 *    the app again.
 *  · **The day's feats**, cut to the format: in box cricket 25 runs or two wickets is the
 *    knock everyone talks about, so those count; in longer games only fifties and hauls do.
 *
 * Each one wears the badge artwork of its tier (bronze to legend), never a drawn stand-in.
 */

private val Ink = Color(0xFF14161A)
private val Muted = Color(0xFF6B7280)
private val Blue = Color(0xFF2563EB)
private val num = TextStyle(fontFeatureSettings = "tnum")

/** How one milestone reads and looks, worked out once. */
internal data class MilestoneLook(
    /** Short title, e.g. "1,500 career runs" or "Two-for". */
    val title: String,
    /** The number set large. */
    val figure: String,
    /** What the number counts, in capitals. */
    val unit: String,
    /** One sentence in plain words. */
    val line: String,
    /** "CAREER" or "TODAY". */
    val kicker: String,
    /** Badge artwork tier and icon: "gold" / "bat". */
    val tier: String,
    val icon: String,
    /** 0..1 along the road to [nextLabel]; null for a feat. */
    val progress: Float?,
    val nextLabel: String?,
    /** Lines offered when congratulating. */
    val cheers: List<String>,
)

private fun fmt(n: Int): String = NumberFormat.getIntegerInstance(Locale("en", "IN")).format(n)

private fun tierFor(stat: String, mark: Int): String {
    val steps = when (stat) {
        "runs" -> listOf(100, 500, 1500, 5000)
        "wickets" -> listOf(10, 50, 150, 300)
        "matches" -> listOf(10, 50, 150, 300)
        else -> listOf(25, 100, 200, 400) // sixes
    }
    return when {
        mark <= steps[0] -> "bronze"
        mark <= steps[1] -> "silver"
        mark <= steps[2] -> "gold"
        mark <= steps[3] -> "platinum"
        else -> "legend"
    }
}

internal fun MatchMilestone.look(): MilestoneLook {
    val first = name.trim().split(Regex("\\s+")).firstOrNull().orEmpty().ifBlank { name }
    if (kind == "career") {
        val (unit, icon, noun) = when (stat) {
            "runs" -> Triple("CAREER RUNS", "bat", "runs")
            "wickets" -> Triple("CAREER WICKETS", "stumps", "wickets")
            "matches" -> Triple("MATCHES PLAYED", "star", "matches")
            else -> Triple("CAREER SIXES", "launch", "sixes")
        }
        val line = when (stat) {
            "matches" -> "Their ${ordinal(mark)} match on Haraan."
            else -> "Went past ${fmt(mark)} career $noun in this match."
        }
        val progress = next?.let { n -> ((total - mark).toFloat() / (n - mark).coerceAtLeast(1)).coerceIn(0.04f, 1f) }
        val nextLabel = next?.let { n -> "Next ${fmt(n)} · ${fmt(n - total)} to go" }
        val cheers = when (stat) {
            "runs" -> listOf("${fmt(mark)} career runs, $first! Massive.", "Congrats on ${fmt(mark)} runs!", "On to ${next?.let(::fmt) ?: "the next one"}!")
            "wickets" -> listOf("${fmt(mark)} wickets, $first! Brilliant.", "Congrats on ${fmt(mark)} career wickets!", "Keep them coming!")
            "matches" -> listOf("${ordinal(mark)} match, $first! Congrats.", "${fmt(mark)} matches and counting!", "Here's to many more!")
            else -> listOf("${fmt(mark)} career sixes, $first!", "Congrats on ${fmt(mark)} sixes!", "Out of the ground again!")
        }
        return MilestoneLook(
            title = if (stat == "matches") "${ordinal(mark)} match" else "${fmt(mark)} career $noun",
            figure = fmt(mark), unit = unit, line = line, kicker = "CAREER",
            tier = tierFor(stat, mark), icon = icon, progress = progress, nextLabel = nextLabel, cheers = cheers,
        )
    }
    // The day's feats. mark = runs or wickets; total = balls faced or runs conceded.
    fun feat(title: String, figure: String, unit: String, line: String, tier: String, icon: String, cheers: List<String>) =
        MilestoneLook(title, figure, unit, line, "TODAY", tier, icon, null, null, cheers)
    return when (stat) {
        "hundred" -> feat("Hundred", "$mark", "RUNS · $total BALLS", "A hundred off $total balls.", "platinum", "crown",
            listOf("A hundred, $first! Take a bow.", "What a knock — $mark off $total!", "Century! Brilliant."))
        "fifty" -> feat("Fifty", "$mark", "RUNS · $total BALLS", "A fifty off $total balls.", "gold", "bat",
            listOf("Fifty up, $first! Great knock.", "$mark off $total — superb!", "Raise the bat!"))
        "box_25" -> feat("Top knock", "$mark", "RUNS · $total BALLS", "$mark off $total in a box game — that's the knock of the day.", "silver", "bat",
            listOf("$mark off $total, $first! Great knock.", "Top knock today!", "Carried the bat!"))
        "blitz" -> feat("Blitz", "$mark", "RUNS · $total BALLS", "Strike rate ${if (total > 0) mark * 100 / total else 0} — no time wasted.", "silver", "bolt",
            listOf("What a blitz, $first!", "$mark off $total — rapid!", "No mercy today!"))
        "sixes" -> feat("Six hitter", "$mark", "SIXES IN THE MATCH", "$mark sixes in one match.", if (mark >= 5) "gold" else "silver", "launch",
            listOf("$mark sixes, $first! Out of the ground.", "Six machine today!", "Clean hitting!"))
        "hattrick" -> feat("Hat-trick", "3", "WICKETS IN 3 BALLS", "Three wickets in three balls.", "gold", "flame",
            listOf("Hat-trick, $first! Unreal.", "Three in three — brilliant!", "What a moment!"))
        "five_for" -> feat("Five-for", "$mark", "WICKETS · $total RUNS", "$mark for $total — a five-wicket haul.", "gold", "stumps",
            listOf("Five-for, $first! Brilliant spell.", "$mark for $total — superb!", "Ran through them!"))
        "three_for" -> feat("Three-for", "$mark", "WICKETS · $total RUNS", "$mark for $total.", "silver", "stumps",
            listOf("$mark wickets, $first! Great spell.", "$mark for $total — top bowling!", "Well bowled!"))
        else -> feat("Two-for", "$mark", "WICKETS · $total RUNS", "$mark for $total — in a box game that wins matches.", "bronze", "ball",
            listOf("$mark for $total, $first! Well bowled.", "Great spell today!", "Kept it tight!"))
    }
}

private fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "${fmt(n)}$suffix"
}

/** The tier's ink, taken from the badge artwork's ribbon. */
internal fun tierAccent(tier: String): Color = when (tier) {
    "bronze" -> Color(0xFF9A5B2A)
    "silver" -> Color(0xFF2F5FA8)
    "gold" -> Color(0xFFB7791F)
    "platinum" -> Color(0xFF1F86B8)
    else -> Color(0xFF6D3BC0)
}

/** The badge artwork for a tier/icon, or null if this build doesn't carry it. */
@SuppressLint("DiscouragedApi")
@Composable
private fun badgeRes(tier: String, icon: String): Int? {
    val ctx = LocalContext.current
    return remember(tier, icon) {
        ctx.resources.getIdentifier("badge_${tier}_$icon", "drawable", ctx.packageName).takeIf { it != 0 }
    }
}

@Composable
internal fun MilestoneBadge(look: MilestoneLook, size: Dp, modifier: Modifier = Modifier) {
    MedalCoin(look, size, modifier)
}

/** Metal for a tier: light face, deep edge, rim highlight. */
private data class Metal(val light: Color, val mid: Color, val deep: Color, val ink: Color)

private fun metalFor(tier: String): Metal = when (tier) {
    "bronze" -> Metal(Color(0xFFF2B98A), Color(0xFFC77A44), Color(0xFF7A3E17), Color(0xFF5A2A0C))
    "silver" -> Metal(Color(0xFFF4F6FA), Color(0xFFB9C2D0), Color(0xFF6B778A), Color(0xFF3B4555))
    "gold" -> Metal(Color(0xFFFFD66B), Color(0xFFF29A1F), Color(0xFFB4560A), Color(0xFF7A3404))
    "platinum" -> Metal(Color(0xFFD9F2FB), Color(0xFF7CC3E3), Color(0xFF2B7DA8), Color(0xFF0F4766))
    else -> Metal(Color(0xFFD7C4FF), Color(0xFF9466E8), Color(0xFF4E22A0), Color(0xFF2E0F6B))
}

/**
 * The milestone as a medal: a struck coin in the tier's metal with the number cut into its
 * face and what it counts under it. A notched rim, a sunburst on the field and a lit upper
 * edge make it read as metal rather than a flat disc.
 */
@Composable
internal fun MedalCoin(look: MilestoneLook, size: Dp, modifier: Modifier = Modifier) {
    // A career mark says so on the medal itself, so "50 SIXES" is never read as this match's.
    val career = look.kicker != "TODAY"
    val word = if (!career) look.title.uppercase()
        else look.unit.split(' ').firstOrNull { it in setOf("RUNS", "WICKETS", "MATCHES", "SIXES") } ?: look.unit
    MedalCoin(look.figure, word, look.tier, career, size, modifier)
}

/** The same medal from its parts: [figure] on the face, [word] under it, CAREER over it when [career].
 *  No [word] = the number alone, larger: for a list row, where the word would be too small to read. */
@Composable
fun MedalCoin(figure: String, word: String, tier: String, career: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val metal = metalFor(tier)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val r = this.size.minDimension / 2f
            val c = center
            // Notched rim: a ring of small teeth around the edge.
            val teeth = 36
            val rim = androidx.compose.ui.graphics.Path().apply {
                for (i in 0 until teeth * 2) {
                    val a = Math.PI * 2 * i / (teeth * 2) - Math.PI / 2
                    val rr = if (i % 2 == 0) r else r * 0.94f
                    val x = c.x + rr * kotlin.math.cos(a).toFloat()
                    val y = c.y + rr * kotlin.math.sin(a).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(rim, Brush.linearGradient(listOf(metal.light, metal.mid, metal.deep), start = androidx.compose.ui.geometry.Offset(c.x - r, c.y - r), end = androidx.compose.ui.geometry.Offset(c.x + r, c.y + r)))
            // Raised face.
            val face = r * 0.84f
            drawCircle(metal.deep.copy(alpha = 0.55f), radius = face + r * 0.03f, center = c)
            drawCircle(
                Brush.radialGradient(listOf(metal.light, metal.mid, metal.deep), center = androidx.compose.ui.geometry.Offset(c.x - face * 0.35f, c.y - face * 0.45f), radius = face * 1.7f),
                radius = face, center = c,
            )
            // Sunburst on the field.
            val rays = 24
            for (i in 0 until rays) {
                val a = Math.PI * 2 * i / rays
                drawLine(
                    Color.White.copy(alpha = if (i % 2 == 0) 0.16f else 0.07f),
                    start = c,
                    end = androidx.compose.ui.geometry.Offset(c.x + face * kotlin.math.cos(a).toFloat(), c.y + face * kotlin.math.sin(a).toFloat()),
                    strokeWidth = face * 0.05f,
                )
            }
            // Inner engraved ring and the lit upper edge.
            drawCircle(metal.ink.copy(alpha = 0.35f), radius = face * 0.86f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.025f))
            drawArc(
                Color.White.copy(alpha = 0.55f), startAngle = 200f, sweepAngle = 120f, useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(c.x - face * 0.95f, c.y - face * 0.95f),
                size = androidx.compose.ui.geometry.Size(face * 1.9f, face * 1.9f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.035f, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
        val density = androidx.compose.ui.platform.LocalDensity.current
        val figSize = with(density) { (size * (if (figure.length <= 3) 0.32f else if (figure.length <= 5) 0.25f else 0.2f) * (if (word.isBlank() && figure.length <= 3) 1.25f else 1f)).toSp() }
        val wordSize = with(density) { (size * 0.085f).toSp() }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (career) Text(
                "CAREER", color = metal.ink, fontSize = wordSize, fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp, maxLines = 1, lineHeight = wordSize,
            )
            Text(
                figure, lineHeight = figSize, color = Color.White, fontSize = figSize, fontWeight = FontWeight.Black, maxLines = 1,
                style = num.copy(shadow = androidx.compose.ui.graphics.Shadow(metal.ink.copy(alpha = 0.85f), androidx.compose.ui.geometry.Offset(0f, 3f), 4f)),
            )
            if (word.isNotBlank()) Text(
                word, color = metal.ink, fontSize = wordSize, fontWeight = FontWeight.ExtraBold,
                letterSpacing = if (word.length > 8) 0.2.sp else 1.sp, maxLines = 1,
            )
        }
    }
}

@Composable
private fun Face(photoUrl: String, name: String, size: Dp, ring: Dp, accent: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color.White).padding(ring).clip(CircleShape)
            .background(accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        if (photoUrl.isNotBlank()) {
            AsyncImage(model = photoUrl, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        } else {
            Text(
                name.trim().split(Regex("\\s+")).take(2).joinToString("") { it.take(1) }.uppercase(),
                color = accent, fontSize = (size.value / 3.2f).sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Finds the scorecard player a milestone belongs to: by id, then by name. */
internal fun MatchUiState.playerFor(m: MatchMilestone): MvpPlayer? =
    mvp.firstOrNull { m.playerId.isNotBlank() && it.playerId == m.playerId }
        ?: mvp.firstOrNull { it.name.equals(m.name, ignoreCase = true) }

/**
 * The section: a label and a row of cards you swipe through. Biggest news first (the
 * server orders them).
 */
@Composable
internal fun MilestonesRow(
    state: MatchUiState,
    milestones: List<MatchMilestone>,
    congratulated: Collection<String>,
    onShare: (MatchMilestone) -> Unit,
    onCongratulate: (MatchMilestone, MvpPlayer) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            // A lone card fills the row. Inside a scroll "fill" means nothing: the card shrank
            // to its medal and the player's name and feat got no width at all.
            .then(if (milestones.size > 1) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        milestones.forEach { m ->
            val p = state.playerFor(m)
            MilestoneCard(
                m = m,
                p = p,
                single = milestones.size == 1,
                sent = "${m.playerId}|${m.stat}|${m.mark}" in congratulated,
                onShare = { onShare(m) },
                onCongratulate = p?.takeIf { it.showCongratulate() }?.let { pl -> { onCongratulate(m, pl) } },
            )
        }
    }
}

/**
 * The player on a little stage in the tier's colour: their Haraan AI avatar standing on it
 * (the cut-out, so it reads like a player card), the plain avatar or profile photo filling
 * it when there is no cut-out, initials when there is nothing. The badge sits in its corner.
 */
@Composable
internal fun AvatarStage(
    m: MatchMilestone,
    photoUrl: String,
    look: MilestoneLook,
    badge: Dp,
    modifier: Modifier = Modifier,
) {
    val accent = tierAccent(look.tier)
    val dark = Color(red = accent.red * 0.38f, green = accent.green * 0.38f, blue = accent.blue * 0.38f, alpha = 1f)
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .padding(top = badge * 0.32f, start = badge * 0.32f)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(accent, dark))),
        ) {
            // A soft spotlight behind the head.
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 6.dp).fillMaxWidth(0.95f)
                    .aspectRatio(1f).clip(CircleShape).background(Color.White.copy(alpha = 0.10f))
            )
            val photo = photoUrl
            when {
                m.avatarCut.isNotBlank() -> AsyncImage(
                    model = m.avatarCut, contentDescription = m.name, contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomCenter,
                    modifier = Modifier.matchParentSize().padding(top = 10.dp),
                )
                m.avatar.isNotBlank() -> AsyncImage(
                    model = m.avatar, contentDescription = m.name, contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter, modifier = Modifier.matchParentSize(),
                )
                photo.isNotBlank() -> FaceCropImage(photo, m.name, Modifier.matchParentSize())
                else -> Text(
                    m.name.trim().split(Regex("\\s+")).take(2).joinToString("") { it.take(1) }.uppercase(),
                    color = Color.White.copy(alpha = 0.9f), fontSize = 34.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            // The stage floor, so a cut-out stands on something rather than floating.
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, dark.copy(alpha = 0.85f))))
            )
        }
        MilestoneBadge(look, badge, Modifier.align(Alignment.TopStart))
    }
}

@Composable
private fun MilestoneCard(
    m: MatchMilestone,
    p: MvpPlayer?,
    single: Boolean,
    sent: Boolean,
    onShare: () -> Unit,
    onCongratulate: (() -> Unit)?,
) {
    val look = remember(m) { m.look() }
    val accent = tierAccent(look.tier)
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .then(if (single) Modifier.fillMaxWidth() else Modifier.width(316.dp))
            .clip(shape)
            .background(CrexColors.Surface)
            .border(1.dp, Color(0xFFE7E9EE), shape)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 14.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The medal in front, the player's face tucked behind it.
            val photo = m.avatar.ifBlank { p?.photoUrl.orEmpty() }
            Box(Modifier.width(150.dp).height(92.dp)) {
                Face(photo, m.name, size = 86.dp, ring = 3.dp, accent = accent, modifier = Modifier.align(Alignment.CenterEnd))
                MedalCoin(look, 92.dp, Modifier.align(Alignment.CenterStart))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    look.kicker,
                    color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(accent).padding(horizontal = 7.dp, vertical = 2.dp),
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    look.title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp,
                )
                Spacer(Modifier.height(3.dp))
                Text(look.line, color = Color(0xFF374151), fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (look.progress != null && look.nextLabel != null) {
                    Spacer(Modifier.height(8.dp))
                    ProgressRoad(look.progress, accent)
                    Spacer(Modifier.height(3.dp))
                    Text(look.nextLabel, color = Muted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, style = num, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF0F1F4)))
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                m.name, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (onCongratulate != null) {
                SmallCongrats(sent, onCongratulate)
                Spacer(Modifier.width(8.dp))
            }
            RoundShare(onShare)
        }
    }
}

@Composable
internal fun ProgressRoad(progress: Float, accent: Color) {
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFEDEFF3))) {
        Box(
            Modifier.fillMaxWidth(progress).height(6.dp).clip(RoundedCornerShape(3.dp))
                .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.55f), accent)))
        )
    }
}

@Composable
internal fun SmallCongrats(sent: Boolean, onClick: () -> Unit) {
    val view = LocalView.current
    Row(
        Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(if (sent) Color(0xFFEFF4FF) else Blue)
            .clickable(enabled = !sent) {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (sent) Icons.Outlined.Check else Icons.Outlined.Celebration,
            contentDescription = null, tint = if (sent) Blue else Color.White, modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        // Sized in dp: a bigger system font grew this pill until the player's name beside it
        // read "Sai kumarre…" on a narrow phone.
        Text(
            if (sent) "Sent" else "Congratulate", color = if (sent) Blue else Color.White,
            fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { 12.5.dp.toSp() },
            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        )
    }
}

@Composable
internal fun RoundShare(onClick: () -> Unit) {
    val view = LocalView.current
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color(0xFFF3F4F6))
            .clickable {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) { Icon(ForwardShareIcon, contentDescription = "Share", tint = Ink, modifier = Modifier.size(17.dp)) }
}

// ─────────────────────────── Sharing ───────────────────────────

@Composable
internal fun MilestoneShareSheet(state: MatchUiState, matchId: String, m: MatchMilestone, onDismiss: () -> Unit) {
    val p = state.playerFor(m)
    val t1 = state.team1FullName.ifBlank { state.team1 }
    val t2 = state.team2FullName.ifBlank { state.team2 }
    MilestoneShareSheet(
        m = m,
        matchId = matchId,
        photoUrl = p?.photoUrl.orEmpty(),
        teamName = p?.teamName.orEmpty(),
        matchTitle = "$t1 vs $t2",
        result = if (state.isLive) "In progress" else state.resultLabel,
        onDismiss = onDismiss,
    )
}

/** The same share, from anywhere that knows the match only by its title (the profile). */
@Composable
internal fun MilestoneShareSheet(
    m: MatchMilestone,
    matchId: String,
    photoUrl: String,
    teamName: String,
    matchTitle: String,
    result: String,
    onDismiss: () -> Unit,
) {
    val look = remember(m) { m.look() }
    val url = if (matchId.isNotBlank()) matchShareUrl(matchId) else ""
    val caption = buildString {
        append("${m.name}: ${look.title}")
        if (look.kicker == "TODAY") append(" — ${look.line.trimEnd('.')}")
        if (matchTitle.isNotBlank()) append(". $matchTitle")
        if (result.isNotBlank()) append(", $result")
        if (url.isNotBlank()) append("\nOn Haraan: $url")
    }
    ShareCardSheet(
        chooserTitle = "Share milestone",
        caption = caption,
        url = url,
        fileStem = "Haraan_milestone_${m.name.replace(' ', '_')}",
        onDismiss = onDismiss,
        cardWidth = 280.dp,
    ) { MilestoneShareCard(m, look, photoUrl, teamName, matchTitle, result) }
}

/**
 * The picture that gets sent. Built to be read in a chat thumbnail: the badge and the
 * player's face up top on the tier's colour, the number big, one sentence, the road to the
 * next mark, and the match it happened in.
 */
@Composable
private fun MilestoneShareCard(
    m: MatchMilestone,
    look: MilestoneLook,
    photoUrl: String,
    teamName: String,
    matchTitle: String,
    result: String,
) {
    val accent = tierAccent(look.tier)
    val dark = Color(
        red = accent.red * 0.42f, green = accent.green * 0.42f, blue = accent.blue * 0.42f, alpha = 1f,
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            look.kicker + " MILESTONE", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp, modifier = Modifier.padding(top = 16.dp, bottom = 10.dp),
        )
        AvatarStage(m, photoUrl, look, badge = 74.dp, modifier = Modifier.padding(horizontal = 26.dp).fillMaxWidth().height(250.dp))
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier.padding(horizontal = 18.dp).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(m.name, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val team = teamName
            if (team.isNotBlank()) {
                Text(team.uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, maxLines = 1)
            }
            Spacer(Modifier.height(10.dp))
            Text(look.figure, color = accent, fontSize = 46.sp, fontWeight = FontWeight.Black, style = num, lineHeight = 48.sp)
            Text(look.unit, color = Ink, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(8.dp))
            Text(look.line, color = Color(0xFF374151), fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
            if (look.progress != null && look.nextLabel != null) {
                Spacer(Modifier.height(10.dp))
                ProgressRoad(look.progress, accent)
                Spacer(Modifier.height(4.dp))
                Text(look.nextLabel, color = Muted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, style = num)
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFF3F4F6))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    matchTitle, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (result.isNotBlank()) {
                    Text(result, color = Color(0xFF0F766E), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Scored on ", color = Muted, fontSize = 9.5.sp)
                Image(painterResource(R.drawable.haraan_logo), contentDescription = "Haraan", modifier = Modifier.height(13.dp))
            }
        }
    }
}
