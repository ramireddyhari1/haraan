package com.haraan.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.MatchLine
import com.haraan.app.data.RecentMatch
import com.haraan.app.ui.Feel
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors

// The profile's Matches tab, laid out like a scorebook rather than a feed: a one-line form
// strip of the player's own scores, then the matches grouped by day, one ruled row each —
// who it was against, how it ended, what the player made, and the result letter.

private val MText1 = HaraanColors.TextPrimary
private val MText2 = HaraanColors.TextSecondary
private val MText3 = HaraanColors.TextMuted
private val MRule = Color(0xFFE8EDF3)
private val WonInk = Color(0xFF168A4E)
private val LostInk = Color(0xFFC8372D)
private val TieInk = Color(0xFF64748B)
private val LiveInk = Color(0xFFE5383B)
private val Tnum = TextStyle(fontFeatureSettings = "tnum")

private fun resultOf(m: RecentMatch): Char? = when (m.outcome) {
    "won" -> 'W'
    "lost" -> 'L'
    "tied" -> 'T'
    null -> if (m.xpPending) null else if (m.won) 'W' else 'L'
    else -> null
}

private fun inkFor(r: Char?): Color = when (r) {
    'W' -> WonInk
    'L' -> LostInk
    else -> TieInk
}

/** The other side (short name, full name, logo), when we know which side was the player's. */
private fun opponentOf(m: RecentMatch): Triple<String, String, String>? {
    val c = m.card ?: return null
    return when (m.side) {
        "home" -> Triple(c.team2, c.team2Full, c.team2Logo.ifBlank { c.team2Emblem })
        "away" -> Triple(c.team1, c.team1Full, c.team1Logo.ifBlank { c.team1Emblem })
        else -> null
    }
}

private fun batText(l: com.haraan.app.data.BatLine) = "${l.runs}${if (l.notOut) "*" else ""}"

private fun dayOf(raw: String): java.time.LocalDate? = runCatching { java.time.LocalDate.parse(raw.take(10)) }.getOrNull()

/** "Tue, 9 Dec" (and the year when it isn't this one). */
private fun dayLabel(d: java.time.LocalDate): String {
    val f = if (d.year == java.time.LocalDate.now().year) "EEE, d MMM" else "EEE, d MMM yyyy"
    return d.format(java.time.format.DateTimeFormatter.ofPattern(f, java.util.Locale.ENGLISH))
}

/**
 * The last five results as one ruled strip: the player's own score in each (runs, or wickets
 * when they only bowled) with the result letter under it. Latest on the left.
 */
@Composable
internal fun FormGuide(matches: List<RecentMatch>, lines: Map<Long, MatchLine>) {
    val decided = matches.mapNotNull { m -> resultOf(m)?.let { m to it } }.take(5)
    if (decided.isEmpty()) return
    val wins = decided.count { it.second == 'W' }
    val losses = decided.count { it.second == 'L' }
    val ties = decided.count { it.second == 'T' }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(1.dp, MRule, RoundedCornerShape(16.dp)),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Last ${decided.size}", color = MText1, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(
                buildString {
                    append("$wins won · $losses lost")
                    if (ties > 0) append(" · $ties tied")
                },
                color = MText2, fontSize = 12.5.sp, style = Tnum,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MRule))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            decided.forEachIndexed { i, (m, r) ->
                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(MRule))
                val line = lines[m.matchId]
                Column(
                    Modifier.weight(1f).padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val bat = line?.bat
                    val bowl = line?.bowl
                    val main = when {
                        bat != null -> batText(bat)
                        bowl != null -> "${bowl.wickets}/${bowl.runs}"
                        lines.isEmpty() -> "·"
                        else -> "DNB"
                    }
                    Text(main, color = MText1, fontSize = 17.sp, fontWeight = FontWeight.Bold, style = Tnum, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        when {
                            bat != null && bowl != null -> "& ${bowl.wickets}/${bowl.runs}"
                            bat != null -> "(${bat.balls})"
                            bowl != null -> "${bowl.overs} ov"
                            else -> " "
                        },
                        color = MText3, fontSize = 10.5.sp, style = Tnum, maxLines = 1,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(r.toString(), color = inkFor(r), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    // The newest result is underlined: where the strip starts.
                    Box(Modifier.padding(top = 3.dp).width(14.dp).height(2.dp).background(if (i == 0) inkFor(r) else Color.Transparent))
                }
            }
        }
    }
}

/**
 * The match history as a scorebook: grouped under the day they were played, one ruled row per
 * match. The row reads left to right the way a player recalls a game — who it was against and
 * how it ended, what they made, and whether they won.
 */
@Composable
internal fun MatchLedger(
    matches: List<RecentMatch>,
    lines: Map<Long, MatchLine>?,
    onOpen: ((RecentMatch) -> Unit)?,
) {
    val groups = matches.groupBy { dayOf(it.awardedAt) }
    Column(Modifier.fillMaxWidth()) {
        groups.entries.forEachIndexed { gi, (day, list) ->
            if (gi > 0) Spacer(Modifier.height(18.dp))
            val place = list.firstNotNullOfOrNull { it.card?.venue?.ifBlank { it.card.locality }?.takeIf { v -> v.isNotBlank() } }
            Row(Modifier.padding(start = 2.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                Text(day?.let { dayLabel(it) } ?: "Earlier", color = MText1, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (place != null) {
                    Text("  ·  $place", color = MText3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                if (list.size > 1) Text("${list.size} matches", color = MText3, fontSize = 11.5.sp)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .border(1.dp, MRule, RoundedCornerShape(16.dp)),
            ) {
                list.forEachIndexed { i, m ->
                    if (i > 0) Box(Modifier.padding(start = 58.dp).fillMaxWidth().height(1.dp).background(MRule))
                    LedgerRow(m, lines, onOpen)
                }
            }
        }
    }
}

@Composable
private fun LedgerRow(m: RecentMatch, lines: Map<Long, MatchLine>?, onOpen: ((RecentMatch) -> Unit)?) {
    val card = m.card
    val live = m.outcome == "live" || card?.isLive == true
    val r = resultOf(m)
    val opp = opponentOf(m)
    val cricket = card?.sport.equals("cricket", ignoreCase = true)
    val line = lines?.get(m.matchId)
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onOpen != null && m.matchId > 0) Modifier.pressable(haptic = Feel.SELECT) { onOpen(m) } else Modifier)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The other side's crest: the thing a player remembers a game by.
        val logoTeam = opp?.first ?: card?.team2.orEmpty()
        val logo = opp?.third ?: card?.let { it.team2Logo.ifBlank { it.team2Emblem } }.orEmpty()
        com.haraan.app.ui.matches.TeamLogo(logoTeam, logo, Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                opp?.let { "vs ${it.second.ifBlank { it.first }}" } ?: m.title,
                color = MText1, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val status = card?.status?.trim().orEmpty()
                .takeIf { it.isNotBlank() && it.lowercase() !in setOf("completed", "finished", "live", "scheduled", "upcoming") }
            Text(
                listOfNotNull(
                    if (live) "Live now" else status,
                    when {
                        live -> null
                        m.xpPending -> "XP pending"
                        else -> "+${m.xp} XP"
                    },
                ).joinToString("  ·  "),
                color = if (live) LiveInk else MText2, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            // The two totals in scorecard notation, the player's side first.
            if (card != null && (card.score1.isNotBlank() || card.score2.isNotBlank())) {
                fun side(short: String, score: String, overs: String) =
                    "$short ${score.ifBlank { "–" }}${if (overs.isNotBlank()) " ($overs)" else ""}"
                val home = side(card.team1, card.score1, card.overs1)
                val away = side(card.team2, card.score2, card.overs2)
                Text(
                    if (m.side == "away") "$away  ·  $home" else "$home  ·  $away",
                    color = MText3, fontSize = 11.5.sp, style = Tnum, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (m.mom) {
                Text("Player of the match", color = Color(0xFFB7791F), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        // What the player made, in scorebook notation.
        if (cricket && lines != null) {
            Spacer(Modifier.width(10.dp))
            Column(Modifier.widthIn(min = 52.dp), horizontalAlignment = Alignment.End) {
                val bat = line?.bat
                val bowl = line?.bowl
                if (bat == null && bowl == null) {
                    Text("DNB", color = MText3, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (bat != null) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(batText(bat), color = MText1, fontSize = 16.sp, fontWeight = FontWeight.Bold, style = Tnum)
                        Text(" (${bat.balls})", color = MText3, fontSize = 11.sp, style = Tnum, modifier = Modifier.padding(bottom = 1.dp))
                    }
                }
                if (bowl != null) {
                    Text(
                        "${bowl.wickets}/${bowl.runs}" + if (bat == null) " (${bowl.overs})" else "",
                        color = if (bat == null) MText1 else MText2,
                        fontSize = if (bat == null) 16.sp else 12.5.sp,
                        fontWeight = if (bat == null) FontWeight.Bold else FontWeight.SemiBold,
                        style = Tnum, textAlign = TextAlign.End,
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            if (live) "•" else r?.toString() ?: "–",
            color = if (live) LiveInk else inkFor(r),
            fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center, modifier = Modifier.width(14.dp),
        )
    }
}
