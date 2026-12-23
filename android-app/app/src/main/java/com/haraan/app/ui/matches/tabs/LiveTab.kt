package com.haraan.app.ui.matches.tabs

import com.haraan.app.ui.matches.opensPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.haraan.app.data.AdItem
import com.haraan.app.data.ApiConfig
import com.haraan.app.R
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.haraan.app.ui.matches.*

@Composable
fun LiveTab(state: MatchUiState, modifier: Modifier = Modifier, ads: List<AdItem> = emptyList(), matchId: String = "") {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CrexColors.Background)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        // Realtime win % — first thing under the tabs, only when it can actually be known.
        val winPct = liveWinPct(state)
        if (winPct != null) {
            item { RealtimeWinBar(state, winPct) }
        }

        // Chase tracker — only when the win bar can't be shown; the scorebug above already
        // says what they need.
        if (winPct == null && state.inningsCards.size >= 2 && state.isLive) {
            item { ChaseCard(state) }
        }

        // Main live card: batting + bowler + this over + last 3 overs
        item { LiveActionCard(state) }

        // "Who will win?" — the viewers' pick, just above the overs.
        if (state.winPoll != null) {
            item { WinPollCard(state, matchId) }
        }

        // Over-by-over: every over of the innings, newest first — bowler, batters, score.
        if (state.overLog.isNotEmpty()) {
            item {
                Text(
                    "Recent overs", color = CrexColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(state.overLog.size) { i -> OverLogRow(state.overLog[i]) }
        } else if (state.recentOvers.isNotEmpty()) {
            item { RecentOversCard(state.recentOvers.takeLast(3)) }
        }

        // Sponsor spot — the "match_live" sponsor, else the AdMob banner (both set in /control).
        // Scrolls in below the live content so it never covers the score; nothing when neither.
        if (com.haraan.app.ui.ads.matchSponsorSpotHasAd(ads.firstOrNull())) {
            item { com.haraan.app.ui.ads.MatchSponsorSpot(ads.firstOrNull()) }
        }
    }
}

@Composable
private fun ChaseCard(state: MatchUiState) {
    val first = state.inningsCards.first()
    val chase = state.inningsCards.last()
    val target = first.runs + 1
    val maxOvers = Regex("(\\d+)").find(state.competition)?.value?.toIntOrNull()?.takeIf { it > 0 } ?: 20
    val ballsBowled = chase.overs.split(".").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 6 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
    val totalBalls = maxOvers * 6
    val ballsLeft = (totalBalls - ballsBowled).coerceAtLeast(0)
    val need = (target - chase.runs).coerceAtLeast(0)
    val crr = if (ballsBowled > 0) chase.runs * 6.0 / ballsBowled else 0.0
    val rrr = if (ballsLeft > 0) need * 6.0 / ballsLeft else null
    // True from the two rates alone: scoring faster than they need to, or not.
    val ahead = rrr != null && ballsBowled > 0 && crr >= rrr
    val statusColor = if (ahead) Color(0xFF16A34A) else CrexColors.AccentRed
    val runFrac = (chase.runs.toFloat() / target).coerceIn(0f, 1f)
    val ballFrac = (ballsBowled.toFloat() / totalBalls).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CrexColors.Surface)
            .border(1.dp, CrexColors.Border, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp)
    ) {
        // The equation, said the way a commentator says it.
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = CrexColors.TextPrimary, fontWeight = FontWeight.Bold)) { append(chase.battingName) }
                withStyle(SpanStyle(color = CrexColors.TextSecondary)) { append(" need ") }
                withStyle(SpanStyle(color = CrexColors.TextPrimary, fontWeight = FontWeight.Black, fontSize = 20.sp)) { append("$need") }
                withStyle(SpanStyle(color = CrexColors.TextSecondary)) { append(if (need == 1) " run from " else " runs from ") }
                withStyle(SpanStyle(color = CrexColors.TextPrimary, fontWeight = FontWeight.Black, fontSize = 20.sp)) { append("$ballsLeft") }
                withStyle(SpanStyle(color = CrexColors.TextSecondary)) { append(if (ballsLeft == 1) " ball" else " balls") }
            },
            fontSize = 15.sp,
        )

        Spacer(Modifier.height(14.dp))
        // Runs: how much of the target is already on the board.
        ChaseTrack(
            label = "Runs", done = "${chase.runs}", of = "$target",
            frac = runFrac, color = CrexColors.AccentBlue,
        )
        Spacer(Modifier.height(10.dp))
        // Balls: how much of the innings is used up.
        ChaseTrack(
            label = "Balls", done = "$ballsBowled", of = "$totalBalls",
            frac = ballFrac, color = Color(0xFF94A3B8),
        )

        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(CrexColors.Border))
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RateFigure("CRR", String.format("%.2f", crr))
            Spacer(Modifier.width(18.dp))
            RateFigure("REQ", rrr?.let { String.format("%.2f", it) } ?: "—")
            Spacer(Modifier.weight(1f))
            if (rrr != null && ballsBowled > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(statusColor))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (ahead) "Ahead of the rate" else "Behind the rate",
                        color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/** One line of the chase: a label, a thin track filled to [frac], and "done / of". */
@Composable
private fun ChaseTrack(label: String, done: String, of: String, frac: Float, color: Color) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = CrexColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(42.dp))
        Box(
            modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(CrexColors.DotBall)
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(frac).clip(RoundedCornerShape(3.dp)).background(color))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = CrexColors.TextPrimary, fontWeight = FontWeight.Bold)) { append(done) }
                withStyle(SpanStyle(color = CrexColors.TextMuted)) { append(" / $of") }
            },
            fontSize = 12.sp,
            modifier = Modifier.widthIn(min = 52.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
private fun RateFigure(label: String, value: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(label, color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
        Spacer(Modifier.width(5.dp))
        Text(value, color = CrexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * The last few overs as a cricket app shows them: one line per over, newest first — the
 * over number, every ball as it went, and what the over cost.
 */
@Composable
private fun RecentOversCard(overs: List<RecentOver>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CrexColors.Surface)
            .border(1.dp, CrexColors.Border, RoundedCornerShape(16.dp))
            .padding(top = 14.dp, bottom = 6.dp)
    ) {
        Text(
            "RECENT OVERS", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(6.dp))
        overs.reversed().forEachIndexed { i, over ->
            if (i > 0) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(CrexColors.Border))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.width(44.dp)) {
                    Text("OVER", color = CrexColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                    Text(over.label.ifBlank { "—" }, color = CrexColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (over.balls.isEmpty()) {
                        Text("—", color = CrexColors.TextMuted, fontSize = 12.sp)
                    } else {
                        over.balls.forEach { RecentBall(it) }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text("${over.runs}", color = CrexColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text(if (over.runs == 1) "run" else "runs", color = CrexColors.TextMuted, fontSize = 10.sp)
                }
            }
        }
    }
}

/**
 * One over: "Ov 12" and the score when it ended on the left; the bowler, who faced him and
 * every ball in the middle; what the over cost in a shaded column on the right.
 */
@Composable
private fun OverLogRow(over: OverLogEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(14.dp))
            .background(CrexColors.Surface)
            .border(1.dp, CrexColors.Border, RoundedCornerShape(14.dp))
            // The over belongs to its bowler: tapping it opens theirs.
            .opensPlayer(over.bowler),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(70.dp).padding(start = 14.dp, top = 12.dp, bottom = 12.dp)) {
            Text("Ov ${over.over}", color = CrexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (over.score.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(over.score, color = CrexColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            val who = buildAnnotatedString {
                if (over.bowler.isNotBlank()) {
                    withStyle(SpanStyle(color = CrexColors.TextPrimary, fontWeight = FontWeight.SemiBold)) { append(over.bowler) }
                    if (over.batters.isNotEmpty()) append(" to ")
                }
                append(over.batters.joinToString(", "))
            }
            if (who.isNotEmpty()) {
                Text(who, color = CrexColors.TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                over.balls.forEach { OverLogBall(it) }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(
            // The players' jersey blue (the AI avatars), deepening downwards.
            modifier = Modifier
                .fillMaxHeight()
                .width(62.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFF1E6AD0), Color(0xFF1452A6)))),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("${over.runs}", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text("Runs", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
        }
    }
}

/** A ball in the over list: soft tints — red for a wicket, amber for four, green for six, grey for extras. */
@Composable
private fun OverLogBall(raw: String) {
    val b = raw.trim()
    val up = b.uppercase()
    val wicket = up == "W" || (up.startsWith("W") && !up.startsWith("WD"))
    val extra = !wicket && up.any { it.isLetter() }
    val (bg, fg) = when {
        wicket -> Color(0xFFFDE8E8) to Color(0xFFDC2626)
        up == "6" -> Color(0xFFDCFCE7) to Color(0xFF15803D)
        up == "4" -> Color(0xFFFEF3C7) to Color(0xFFB45309)
        extra -> Color(0xFFEEF1F5) to Color(0xFF475569)
        up == "0" || up == "•" || up == "." -> Color(0xFFF5F6F8) to Color(0xFF9AA3AF)
        else -> Color(0xFFF1F3F6) to CrexColors.TextPrimary
    }
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 30.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = if (b.length > 1) 7.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (up == "0") "•" else b, color = fg,
            fontSize = if (b.length > 2) 10.sp else if (up == "0") 16.sp else 12.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, softWrap = false,
        )
    }
}

/** One delivery: a boundary or wicket is filled in its colour; everything else is quiet. */
@Composable
private fun RecentBall(raw: String) {
    val b = raw.trim()
    val up = b.uppercase()
    val wicket = up == "W" || (up.startsWith("W") && !up.startsWith("WD"))
    val extra = !wicket && up.any { it.isLetter() }
    val (bg, fg, edge) = when {
        wicket -> Triple(CrexColors.AccentRed, Color.White, Color.Transparent)
        up == "6" -> Triple(Color(0xFF16A34A), Color.White, Color.Transparent)
        up == "4" -> Triple(CrexColors.AccentBlue, Color.White, Color.Transparent)
        extra -> Triple(Color(0xFFFFF7E6), Color(0xFFB45309), Color(0xFFF5D48A))
        up == "0" || up == "•" || up == "." -> Triple(CrexColors.Background, CrexColors.TextMuted, CrexColors.Border)
        else -> Triple(CrexColors.Surface, CrexColors.TextPrimary, CrexColors.NormalBall)
    }
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 26.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, edge, CircleShape)
            .padding(horizontal = if (b.length > 1) 6.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (up == "0") "•" else b, color = fg, fontSize = if (b.length > 2) 9.sp else 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}


@Composable
private fun OverBallChip(ball: String) {
    val extra = ball != "W" && ball.any { it.isLetter() }
    val (bg, fg) = when {
        ball == "6" -> Color(0xFF16A34A) to Color.White
        ball == "4" -> Color(0xFF2563EB) to Color.White
        ball == "W" -> CrexColors.AccentRed to Color.White
        extra -> Color(0xFFFFF7E6) to Color(0xFFB45309)
        else -> CrexColors.DotBall to CrexColors.TextMuted
    }
    // "WD+1" is wider than a 24dp disc: a one-line pill, never "WD" over "+1".
    val shape = if (ball.length > 2) RoundedCornerShape(12.dp) else CircleShape
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 24.dp)
            .height(24.dp)
            .clip(shape)
            .background(bg)
            .padding(horizontal = if (ball.length > 2) 6.dp else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(ball, color = fg, fontSize = if (ball.length > 2) 10.sp else 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun LiveActionCard(state: MatchUiState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CrexColors.Surface)
            .border(1.dp, CrexColors.Border, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        // Batting header
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("BATTING", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            Text("R (B)", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(62.dp))
            Text("4s", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(26.dp))
            Text("6s", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(26.dp))
            Text("SR", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(44.dp))
        }
        Spacer(Modifier.height(10.dp))

        // The live feed's batter line is only "runs (balls)": the boundaries come from the
        // live innings' scorecard, replayed from the same ball log.
        val liveCard = state.inningsCards.maxByOrNull { it.number }
        BatterLine(state.striker, withBoundaries(state.strikerStats, liveCard, state.striker), isStriker = true, avatar = liveAvatarFor(state, state.striker))
        if (state.nonStriker.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            BatterLine(state.nonStriker, withBoundaries(state.nonStrikerStats, liveCard, state.nonStriker), isStriker = false, avatar = liveAvatarFor(state, state.nonStriker))
        }

        // Live partnership (real values only).
        state.partnership?.takeIf { it.balls > 0 || it.runs > 0 }?.let { p ->
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Partnership", color = CrexColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${p.runs} (${p.balls})", color = CrexColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Last wicket, small: the batter's innings and the team score when they fell.
        state.lastWicket?.takeIf { it.name.isNotBlank() }?.let { w ->
            val fow = liveCard?.fallOfWickets?.lastOrNull { it.batter.trim().equals(w.name.trim(), ignoreCase = true) }
                ?: liveCard?.fallOfWickets?.lastOrNull()
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Last wkt", color = CrexColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = CrexColors.TextPrimary, fontWeight = FontWeight.SemiBold)) { append(w.name) }
                        append("  ${w.runs} (${w.balls})")
                    },
                    color = CrexColors.TextSecondary, fontSize = 11.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (fow != null) {
                    Text(
                        "${fow.score}-${fow.wicketNo}" + if (fow.over.isNotBlank()) " (${fow.over})" else "",
                        color = CrexColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(CrexColors.Border))
        Spacer(Modifier.height(14.dp))

        // Bowler
        Row(modifier = Modifier.fillMaxWidth().opensPlayer(state.bowler), verticalAlignment = Alignment.CenterVertically) {
            if (state.bowler.isNotBlank()) {
                LiveAvatar(liveAvatarFor(state, state.bowler), state.bowler)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("BOWLER", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                if (state.bowler.isNotBlank()) {
                    val bt = com.haraan.app.ui.membership.memberTierOf(state.bowler)
                    if (bt.isMember) {
                        Spacer(Modifier.height(4.dp))
                        com.haraan.app.ui.membership.MemberTierChip(bt, compact = true)
                    }
                }
            }
            val figures = state.bowlerStats?.let { "${it.wickets}-${it.runs} (${it.overs})" } ?: ""
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = CrexColors.TextPrimary, fontWeight = FontWeight.Bold)) { append(state.bowler.ifBlank { "—" }) }
                    if (figures.isNotEmpty()) {
                        append("  ")
                        withStyle(SpanStyle(color = CrexColors.TextSecondary)) { append(figures) }
                    }
                },
                fontSize = 13.sp
            )
        }

        if (state.thisOver.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(CrexColors.Border))
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("THIS OVER", color = CrexColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.thisOver.forEach { OverBallChip(it) }
                }
            }
        }

    }
}

/** [stats] with the batter's fours and sixes filled in from the live innings card, by name. */
private fun withBoundaries(stats: BatterStats?, card: com.haraan.app.ui.matches.InningsCard?, name: String): BatterStats? {
    val key = name.trim().trimEnd('*').trim()
    val row = card?.batters?.lastOrNull { it.name.trim().equals(key, ignoreCase = true) } ?: return stats
    val base = stats ?: BatterStats(row.runs, row.balls, 0, 0)
    return base.copy(fours = maxOf(base.fours, row.fours), sixes = maxOf(base.sixes, row.sixes))
}

@Composable
private fun BatterLine(name: String, stats: BatterStats?, isStriker: Boolean, avatar: String = "") {
    val sr = if (stats != null && stats.balls > 0) String.format("%.1f", stats.runs.toFloat() / stats.balls * 100) else "0.0"
    // Fixed columns, so the figures are sized in dp: "104 (58)" must hold one line at any font size.
    val figure = with(androidx.compose.ui.platform.LocalDensity.current) { 13.dp.toSp() }
    Row(modifier = Modifier.fillMaxWidth().opensPlayer(name), verticalAlignment = Alignment.CenterVertically) {
        Row(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LiveAvatar(avatar, name)
            Text(
                name + if (isStriker) "*" else "",
                color = if (isStriker) CrexColors.AccentGreen else CrexColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = if (isStriker) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            com.haraan.app.ui.membership.MemberTierChip(com.haraan.app.ui.membership.memberTierOf(name), compact = true)
        }
        Text(
            stats?.let { "${it.runs} (${it.balls})" } ?: "0 (0)",
            color = CrexColors.TextPrimary, fontSize = figure, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.width(62.dp)
        )
        Text("${stats?.fours ?: 0}", color = CrexColors.TextSecondary, fontSize = figure, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(26.dp))
        Text("${stats?.sixes ?: 0}", color = CrexColors.TextSecondary, fontSize = figure, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(26.dp))
        Text(sr, color = CrexColors.TextSecondary, fontSize = figure, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(44.dp))
    }
}

/**
 * Team1's win chance (0..100) for the Live tab's bar. During play it is [WinProbability];
 * once the match is over it is simply the result (100 / 0, 50 for a tie). Null when it
 * can't honestly be known — the first innings, a match with no result.
 */
private fun liveWinPct(state: MatchUiState): Int? {
    if (state.sport != "cricket") return null
    if (state.isLive) return WinProbability.estimate(state)
    val cards = state.inningsCards.sortedBy { it.number }
    if (cards.size < 2) return null
    val first = cards.first(); val chase = cards.last()
    if (first.battingTeam == chase.battingTeam) return null
    val winnerTeam = when {
        chase.runs > first.runs -> chase.battingTeam
        chase.runs < first.runs -> first.battingTeam
        else -> return 50
    }
    return if (winnerTeam == 1) 100 else 0
}

/**
 * "DC 19% ━━━━━━━━ 81% GG": team1 on the left in coral, team2 on the right in gold, the
 * bar split at the win chance and sliding as each ball moves it.
 */
@Composable
private fun RealtimeWinBar(state: MatchUiState, pct: Int) {
    val left = pct.coerceIn(0, 100)
    val right = 100 - left
    val frac by androidx.compose.animation.core.animateFloatAsState(
        targetValue = left / 100f,
        animationSpec = androidx.compose.animation.core.tween(600),
        label = "winFrac",
    )
    val leftColor = Color(0xFFE2626B)
    val rightColor = Color(0xFFD6C27F)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CrexColors.Surface)
            .border(1.dp, CrexColors.Border, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(state.team1, color = CrexColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Outlined.Info, contentDescription = null,
                    tint = CrexColors.TextMuted, modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (state.isLive) "Realtime Win %" else "Win %", color = CrexColors.TextMuted, fontSize = 12.sp)
            }
            Text(state.team2, color = CrexColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("$left%", color = Color(0xFF7A2E34), fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { 18.dp.toSp() }, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold,
                modifier = Modifier.width(58.dp))
            Row(
                modifier = Modifier.weight(1f).height(5.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (frac > 0.005f) Box(Modifier.weight(frac).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(leftColor))
                if (frac < 0.995f) Box(Modifier.weight(1f - frac).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(rightColor))
            }
            Text("$right%", color = Color(0xFF5C4F1E), fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { 18.dp.toSp() }, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(58.dp))
        }
    }
}

/**
 * The AI player avatar of whoever is at the crease / bowling, by their squad entry. Blank
 * when they have none (guests, players who never made one).
 */
private fun liveAvatarFor(state: MatchUiState, name: String): String {
    val key = name.trim().trimEnd('*').trim()
    if (key.isEmpty()) return ""
    val all = state.homeSquad + state.awaySquad
    val m = all.firstOrNull { it.name.trim().equals(key, ignoreCase = true) }
        ?: all.firstOrNull { it.name.trim().startsWith(key, ignoreCase = true) || key.startsWith(it.name.trim(), ignoreCase = true) }
    // The background-free cut-out sits on the white card; the full avatar only if that is missing.
    return m?.playerAvatarCut?.ifBlank { m.playerAvatar }.orEmpty()
}

/**
 * Their AI avatar, big and cut out on the white card: no ring, no circle, no background.
 * With none, a face-less head in the same blue polo (no background, so it sits the same way).
 */
@Composable
private fun LiveAvatar(avatar: String, name: String, size: androidx.compose.ui.unit.Dp = 56.dp) {
    val url = androidx.compose.runtime.remember(avatar) { if (avatar.isBlank()) null else ApiConfig.mediaUrl(avatar) }
    val mod = Modifier.size(size)
    if (url != null) {
        AsyncImage(model = url, contentDescription = name, contentScale = ContentScale.Fit, modifier = mod)
    } else {
        Image(
            painter = painterResource(id = R.drawable.ic_player_avatar_blank),
            contentDescription = name, contentScale = ContentScale.Fit, modifier = mod,
        )
    }
}
