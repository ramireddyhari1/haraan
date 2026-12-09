package com.haraan.app.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SportsKabaddi
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.SportsVolleyball
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.BadgeBook
import com.haraan.app.data.BadgeLadder
import com.haraan.app.data.BadgeRung
import com.haraan.app.data.CareerTag
import com.haraan.app.data.Trophy
import com.haraan.app.data.TrophyCase
import com.haraan.app.ui.Feel
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The profile's career layer, written the way a scorebook app writes it (checked screen by
 * screen against the cricket-profile apps players already use): plain type, scorecard
 * notation, real figures, and one drawn object — the badge coin. No icon tiles, no coloured
 * edge rules, no progress-bar dashboards.
 */

private val Surface = HaraanColors.Surface
private val Accent = HaraanColors.EventsBlue
private val Text1 = HaraanColors.TextPrimary
private val Text2 = HaraanColors.TextSecondary
private val Text3 = HaraanColors.TextMuted
private val Hairline = Color(0xFFE7EBF1)

private val Tnum = TextStyle(fontFeatureSettings = "tnum")

internal fun tierColor(tier: String): Color = when (tier.lowercase()) {
    "gold" -> Color(0xFFB8860B)
    "silver" -> Color(0xFF8E99A8)
    else -> Color(0xFFCD7F32)
}

/** The glyph a badge names (same keys as /control → Rewards → Badges). */
internal fun badgeGlyph(key: String): ImageVector = when (key) {
    "SportsCricket" -> Icons.Filled.SportsCricket
    "SportsSoccer" -> Icons.Filled.SportsSoccer
    "SportsBasketball" -> Icons.Filled.SportsBasketball
    "SportsKabaddi" -> Icons.Filled.SportsKabaddi
    "SportsTennis" -> Icons.Filled.SportsTennis
    "SportsVolleyball" -> Icons.Filled.SportsVolleyball
    "Star" -> Icons.Filled.Star
    "WorkspacePremium" -> Icons.Filled.WorkspacePremium
    "MilitaryTech" -> Icons.Filled.MilitaryTech
    "Whatshot" -> Icons.Filled.Whatshot
    "Shield" -> Icons.Filled.Shield
    "TrendingUp" -> Icons.Filled.TrendingUp
    else -> Icons.Filled.EmojiEvents
}

private fun compact(n: Int): String = when {
    n >= 1000 && n % 1000 == 0 -> "${n / 1000}k"
    n >= 1000 -> String.format(java.util.Locale.US, "%.1fk", n / 1000f)
    else -> n.toString()
}

// ─────────────────────────────────────────────────────────────────────── Tags ──────

/** A soft tint and its ink, by what the tag is about — batting warm, bowling violet, the rest teal. */
/** What a tag means, in a line — the figures that earned it follow from the server. */
private fun tagMeaning(key: String): String? = when (key) {
    "hard_hitter" -> "Scores quickly."
    "six_hitter" -> "Clears the rope often."
    "anchor" -> "Bats long and is hard to get out."
    "strike_bowler" -> "Takes wickets often."
    "economical" -> "Hard to score off."
    "safe_hands" -> "Holds on to catches."
    "all_rounder" -> "Counts with bat and ball."
    "goal_scorer" -> "Finds the net."
    "playmaker" -> "Sets up goals."
    "scorer" -> "Puts up points."
    "raider" -> "Scores on the raid."
    "defender" -> "Stops raiders."
    "ace_server" -> "Wins points on serve."
    "winner" -> "Ends up on the winning side."
    "regular" -> "Turns up and plays."
    "rising" -> "New and playing often."
    else -> null
}

/**
 * The tags a player's figures earned — two at most, plain outlined pills. They sit on the
 * identity's credentials line beside "Rank #"; tap one for what it means ([CareerTagMeaning]).
 */
@Composable
internal fun CareerTagPills(tags: List<CareerTag>, open: String?, onToggle: (String) -> Unit) {
    // Same outlined pill as "Rank #" beside them: one quiet style, no candy tints.
    tags.take(2).forEach { t ->
        val on = open == t.key
        Text(
            t.label,
            color = Text1, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            // The same plain style as the Rank pill, so the three read as one row of equals.
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .border(1.dp, if (on) Text1 else HaraanColors.BorderLight, RoundedCornerShape(999.dp))
                .pressable(haptic = Feel.SELECT) { onToggle(t.key) }
                .padding(horizontal = 11.dp, vertical = 4.dp),
        )
    }
}

/** What the open tag means and the figures behind it, under the credentials line. */
@Composable
internal fun CareerTagMeaning(tags: List<CareerTag>, open: String?) {
    val tag = tags.firstOrNull { it.key == open }
    AnimatedVisibility(tag != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Text(
            listOfNotNull(tag?.let { tagMeaning(it.key) }, tag?.why?.takeIf { it.isNotBlank() }?.let { "$it." })
                .joinToString(" "),
            color = Color.White, fontSize = 12.5.sp, lineHeight = 17.sp, style = Tnum,
            modifier = Modifier
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF3B4250))
                .padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}

// ──────────────────────────────────────────────────────────────── Trophies tab ──────

/** The header tint of a trophy card — a soft wash, never a loud rule. */
private fun awardTint(award: String): Color = when (award) {
    "best_batter", "top_scorer", "best_raider", "most_points" -> Color(0xFFFBE3D8)
    "best_bowler", "best_defender" -> Color(0xFFEDE0F1)
    "player_of_match" -> Color(0xFFF8EDCB)
    else -> Color(0xFFDDEFEA)
}

private val TrophyDate = java.time.format.DateTimeFormatter.ofPattern("dd MMM, yyyy", java.util.Locale.ENGLISH)

private fun trophyDate(iso: String?): String? = iso?.let {
    runCatching { java.time.OffsetDateTime.parse(it).toLocalDate().format(TrophyDate) }.getOrNull()
}

@Composable
internal fun TrophiesContent(case: TrophyCase) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        // One plain line of what's in the cabinet; the cards are the content.
        val order = case.trophies.map { it.award to it.title }.distinct()
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Text1, fontWeight = FontWeight.Bold)) {
                    append("${case.total} ${if (case.total == 1) "trophy" else "trophies"}")
                }
                order.forEach { (award, title) ->
                    append("   ·   $title ${case.counts[award] ?: 0}")
                }
            },
            color = Text2, fontSize = 13.sp, lineHeight = 19.sp, style = Tnum,
        )
        Spacer(Modifier.height(12.dp))
        case.trophies.forEach { t ->
            TrophyCard(t)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TrophyCard(t: Trophy) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Surface).border(1.dp, Hairline, shape),
    ) {
        Text(
            t.title,
            color = Text1, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().background(awardTint(t.award)).padding(horizontal = 16.dp, vertical = 12.dp),
        )
        Column(Modifier.padding(horizontal = 16.dp)) {
            if (t.sections.isEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(t.figures, color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold, style = Tnum)
            }
            t.sections.forEach { sec ->
                Spacer(Modifier.height(12.dp))
                Text(sec.title, color = Text1, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                ScoreLine(sec.items)
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Spacer(Modifier.height(10.dp))
            // "Kadapa Kings vs Rayachoti Riders", then the competition and the date.
            Text(
                buildAnnotatedString {
                    val mine = t.team
                    val them = t.opponent
                    if (mine != null && them != null) {
                        append(mine)
                        withStyle(SpanStyle(color = Text3)) { append("  vs  ") }
                        append(them)
                    } else {
                        append(t.matchTitle)
                    }
                },
                color = Text1, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val date = trophyDate(t.date)
            if (t.competition != null || date != null) {
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    t.competition?.let {
                        Text(
                            it, color = Text1, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    date?.let {
                        Text(
                            if (t.competition != null) "   $it" else it,
                            color = Text3, fontSize = 13.sp, maxLines = 1, softWrap = false, style = Tnum,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

/** 63* (41) | 4 4s | 2 6s | 153.66 SR — bold value, grey unit, a hairline between. */
@Composable
private fun ScoreLine(items: List<Pair<String, String>>) {
    Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { i, (v, u) ->
            if (i > 0) {
                Box(Modifier.padding(horizontal = 10.dp).width(1.dp).fillMaxHeight().padding(vertical = 2.dp).background(Hairline))
            }
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Text1, fontWeight = FontWeight.Bold)) { append(v) }
                    if (u.isNotBlank()) withStyle(SpanStyle(color = Text3)) { append(" $u") }
                },
                fontSize = 15.sp, style = Tnum, maxLines = 1, softWrap = false,
            )
        }
    }
}

/** What a player does to win their first trophy, in their own sport. */
internal fun firstTrophyHint(sport: String?): String = when (sport) {
    "football" -> "Score the most goals or set up the most in a match to win one."
    "basketball" -> "Be the top scorer of a match to win one."
    "kabaddi" -> "Be the best raider or the best defender of a match to win one."
    "tennis", "badminton", "table_tennis", "volleyball" -> "Win the most points in a match to win one."
    else -> "Top-score or take the most wickets in a match to win one."
}

// ────────────────────────────────────────────────────────────────── Badges tab ──────

/** What one unit of a metric is called, plural. */
private fun unitFor(metric: String): String = when (metric) {
    "runs", "high_score" -> "runs"
    "wickets", "career_wickets" -> "wickets"
    "sixes" -> "sixes"
    "fifties" -> "fifties"
    "hundreds" -> "hundreds"
    "catches" -> "catches"
    "goals" -> "goals"
    "assists" -> "assists"
    "points", "points_won" -> "points"
    "raid_points" -> "raid points"
    "tackle_points" -> "tackle points"
    "aces" -> "aces"
    "sport_matches", "matches_played" -> "matches"
    "sport_wins", "wins" -> "wins"
    "player_of_match" -> "player of the match awards"
    "best_win_streak" -> "wins in a row"
    "play_streak_weeks" -> "weeks in a row"
    else -> ""
}

/** What a rung asks for, when /control left its description blank. */
private fun rungAsk(l: BadgeLadder, r: BadgeRung): String {
    val sport = l.sport?.let { sportName(it) }
    val inSport = if (sport != null) " in $sport" else ""
    return when (l.metric) {
        "high_score" -> "Score ${r.threshold} in one innings."
        "district_rank" -> "Reach #${r.threshold} in your district."
        "best_win_streak" -> "Win ${r.threshold} matches in a row."
        "play_streak_weeks" -> "Play ${r.threshold} weeks in a row."
        else -> "${r.threshold} ${unitFor(l.metric)}$inSport.".replaceFirstChar { it.uppercase() }
    }
}

@Composable
internal fun BadgesContent(book: BadgeBook) {
    var sheet by remember { mutableStateOf<Pair<BadgeLadder, BadgeRung>?>(null) }
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Text1, fontWeight = FontWeight.Bold)) { append("${book.unlocked}") }
                append(" of ${book.total} badges unlocked")
            },
            color = Text2, fontSize = 13.sp, style = Tnum,
        )
        // Grouped by sport, all-sports first, each under a plain heading.
        book.ladders.groupBy { it.sport }.forEach { (sport, ladders) ->
            Spacer(Modifier.height(18.dp))
            Text(
                if (sport == null) "Career badges" else "${sportName(sport) ?: sport} badges",
                color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            )
            ladders.forEach { l ->
                Spacer(Modifier.height(12.dp))
                LadderCard(l) { r -> sheet = l to r }
            }
        }
    }
    sheet?.let { (l, r) -> BadgeSheet(l, r) { sheet = null } }
}

@Composable
private fun LadderCard(l: BadgeLadder, onOpen: (BadgeRung) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    // The coin in focus: the next one to earn, or the top one once they're all earned.
    val focus = l.rungs.indexOfFirst { !it.unlocked }.let { if (it < 0) l.rungs.lastIndex else it }.coerceAtLeast(0)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Surface).border(1.dp, Hairline, shape).padding(vertical = 14.dp),
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Text1, fontWeight = FontWeight.Bold)) { append(l.title) }
                withStyle(SpanStyle(color = Text3)) { append("  (${l.unlocked} of ${l.rungs.size} unlocked)") }
            },
            fontSize = 14.sp, style = Tnum, modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val big = 124.dp
            val small = 86.dp
            val side = ((maxWidth - big) / 2).coerceAtLeast(16.dp)
            val list = rememberLazyListState(initialFirstVisibleItemIndex = focus)
            LazyRow(
                state = list,
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                itemsIndexed(l.rungs, key = { _, r -> r.key }) { i, r ->
                    val isFocus = i == focus
                    Column(
                        Modifier.width(if (isFocus) big else small).pressable(haptic = Feel.SELECT) { onOpen(r) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.height(big), contentAlignment = Alignment.Center) {
                            BadgeCoin(r, glyph = badgeGlyph(r.icon), size = if (isFocus) big else small)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            r.label,
                            color = if (isFocus || r.unlocked) Text1 else Text3,
                            fontSize = if (isFocus) 13.5.sp else 12.sp,
                            fontWeight = if (isFocus) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center, maxLines = 2, lineHeight = 16.sp,
                        )
                        // Only the coin being worked towards says how far along the player is.
                        val v = l.value
                        if (isFocus && !r.unlocked && v != null && l.metric != "district_rank") {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (l.metric == "high_score") "Best $v" else "${compact(v)} / ${compact(r.threshold)}",
                                color = Text3, fontSize = 12.sp, style = Tnum,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * A badge coin, drawn: a metal disc (bronze, silver or gold by tier) with a stamped rosette,
 * the sport's mark and the target number. A coin still to be earned is struck in plain grey
 * with a lock on its rim.
 */
@Composable
private fun BadgeCoin(r: BadgeRung, glyph: ImageVector, size: Dp) {
    val (light, mid, dark) = when {
        // Not earned: a flat, pale blank — nothing like a silver coin.
        !r.unlocked -> Triple(Color(0xFFF3F5F8), Color(0xFFEDF0F4), Color(0xFFCDD3DB))
        r.tier.lowercase() == "gold" -> Triple(Color(0xFFFFF1B8), Color(0xFFE9C25A), Color(0xFFB07F12))
        r.tier.lowercase() == "silver" -> Triple(Color(0xFFFAFBFC), Color(0xFFCDD3DA), Color(0xFF8C96A3))
        else -> Triple(Color(0xFFF8D7B4), Color(0xFFD99A5E), Color(0xFF9A5A23))
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val R = this.size.minDimension / 2
            // The disc: lit from the upper left.
            drawCircle(
                Brush.radialGradient(listOf(light, mid, dark), center = Offset(c.x - R * 0.35f, c.y - R * 0.4f), radius = R * 1.7f),
                R, c,
            )
            // The stamped rosette: a 16-point burst, a shade under the disc.
            val burst = Path()
            val n = 16
            for (k in 0 until n * 2) {
                val a = (PI * k / n - PI / 2).toFloat()
                val rr = if (k % 2 == 0) R * 0.84f else R * 0.72f
                val p = Offset(c.x + rr * cos(a), c.y + rr * sin(a))
                if (k == 0) burst.moveTo(p.x, p.y) else burst.lineTo(p.x, p.y)
            }
            burst.close()
            drawPath(burst, dark.copy(alpha = 0.16f))
            // Rim: a dark edge and a bright inner bead.
            drawCircle(dark.copy(alpha = 0.85f), R - 1.2.dp.toPx(), c, style = Stroke(2.2.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.55f), R * 0.9f, c, style = Stroke(1.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val ink = if (r.unlocked) Color.White else Color(0xFFB4BCC7)
            Icon(glyph, null, tint = ink.copy(alpha = 0.9f), modifier = Modifier.size(size * 0.26f))
            Text(
                compact(r.threshold),
                color = ink,
                fontSize = (size.value * if (compact(r.threshold).length > 3) 0.2f else 0.25f).sp,
                fontWeight = FontWeight.ExtraBold, style = Tnum.copy(
                    shadow = if (r.unlocked) androidx.compose.ui.graphics.Shadow(dark.copy(alpha = 0.7f), Offset(0f, 2f), 3f) else null,
                ),
            )
        }
        if (!r.unlocked) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(size * 0.28f).clip(CircleShape)
                    .background(Color(0xFF9AA2AD)).border(2.dp, Surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.size(size * 0.14f)) }
        }
    }
}

private val UnlockDate = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH)

/** Tap a coin: the coin large, its name, whether it's earned (and when), and what it asks for. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BadgeSheet(l: BadgeLadder, r: BadgeRung, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Badge", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(20.dp))
            BadgeCoin(r, glyph = badgeGlyph(r.icon), size = 188.dp)
            Spacer(Modifier.height(18.dp))
            Text(r.label, color = Text1, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            val when_ = r.unlockedAt?.let {
                runCatching { java.time.OffsetDateTime.parse(it).toLocalDate().format(UnlockDate) }.getOrNull()
            }
            Text(
                when {
                    r.unlocked && when_ != null -> "Unlocked on $when_"
                    r.unlocked -> "Unlocked"
                    else -> "Not unlocked yet"
                },
                color = if (r.unlocked) HaraanColors.Success else Text2, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(6.dp))
            Text(r.description ?: rungAsk(l, r), color = Text2, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
            val v = l.value
            if (!r.unlocked && v != null && l.metric != "district_rank") {
                Spacer(Modifier.height(6.dp))
                Text(
                    if (l.metric == "high_score") "Your best: $v" else "You have ${compact(v)} of ${compact(r.threshold)}",
                    color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = Tnum,
                )
            }
        }
    }
}
