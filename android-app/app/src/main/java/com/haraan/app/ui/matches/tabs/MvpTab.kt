package com.haraan.app.ui.matches.tabs

import com.haraan.app.ui.matches.opensPlayer
import com.haraan.app.ui.membership.MemberTierChip
import com.haraan.app.ui.membership.memberFrame
import com.haraan.app.ui.membership.memberTierOf
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.*
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.SportsBaseball
import androidx.compose.material.icons.outlined.Shield
import com.haraan.app.R
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.haraan.app.ui.matches.CrexColors
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.matches.MvpPlayer
import com.haraan.app.ui.matches.TeamLogo
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * MVP tab — who actually decided this match.
 *
 * The ranking is computed on the backend from the same replayed ball log as the scorecard
 * (see LiveMatchController::buildMvp), so the figures here can never drift from the
 * scorecard tab.
 *
 * The design is built on one judgement: **a cricketer is impressed by cricket, not by a
 * dashboard.** The previous version led with "IMPACT 87" — a unit that exists nowhere in
 * the sport, sized larger than the innings that earned it — and packed every fact into its
 * own bordered box, which is the house style of software that has nothing to say. So:
 *
 *  · The **innings leads**. `36* (12)` is set at display size, because that is the thing a
 *    player screenshots and sends to their group. Impact keeps its place as a ranking key
 *    but sits behind the card as a watermark, read second.
 *  · **Context, in words.** "48% of Kadapa Kings' runs" is worth more than any bar, and it
 *    is derived from the same innings cards on screen rather than asserted.
 *  · **Boundaries are drawn, not counted.** Four pips and six pips read as a shot map at a
 *    glance; "3x4 · 2x6" has to be parsed.
 *  · **One surface, hairline rules.** The chasing pack is a single card divided by rules,
 *    not eight floating boxes each with its own border.
 *  · **The face is the player's own.** A real photo when the squad was linked to a real
 *    account, a monogram struck in the team colour when it wasn't — never a stock
 *    silhouette, and never the team crest standing in for a person.
 */
@Composable
fun MvpTab(state: MatchUiState, matchId: String = "", modifier: Modifier = Modifier) {
    val players = state.mvp

    if (players.isEmpty()) {
        MvpEmpty(modifier)
        return
    }

    val leader = players.first()
    // The award being shared, if the sheet is open.
    var sharing by remember { mutableStateOf<AwardShare?>(null) }
    sharing?.let { AwardShareSheet(state, matchId, it, onDismiss = { sharing = null }) }
    val sharer: (String, MvpPlayer) -> Unit = { award, p -> sharing = AwardShare(award, p) }
    // Congratulating: the sheet, and who has already been sent one this visit.
    var congratulating by remember { mutableStateOf<AwardShare?>(null) }
    val congratulated = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    congratulating?.let { c ->
        CongratulateSheet(
            state, matchId, c.award,
            awardKey = when (c.award) {
                "Best batter" -> "bat"
                "Best bowler" -> "bowl"
                "Lone Warrior" -> "warrior"
                else -> "potm"
            },
            p = c.player,
            onSent = { congratulated += c.player.name },
            onDismiss = { congratulating = null },
        )
    }
    // Milestones: the one being shared, and the one being congratulated.
    var sharingMilestone by remember { mutableStateOf<com.haraan.app.ui.matches.MatchMilestone?>(null) }
    sharingMilestone?.let { MilestoneShareSheet(state, matchId, it, onDismiss = { sharingMilestone = null }) }
    var cheering by remember { mutableStateOf<Pair<com.haraan.app.ui.matches.MatchMilestone, MvpPlayer>?>(null) }
    cheering?.let { (m, p) ->
        val look = remember(m) { m.look() }
        CongratulateSheet(
            state, matchId, look.title, awardKey = "ms-${m.stat}-${m.mark}", p = p,
            onSent = { congratulated += "${m.playerId}|${m.stat}|${m.mark}" },
            onDismiss = { cheering = null },
            suggested = look.cheers,
        )
    }
    // Badges unlocked: the celebration (which badge it opened on), its share and its message.
    val badges = state.badgesUnlocked
    var celebrating by remember { mutableStateOf<Int?>(null) }
    var sharingBadge by remember { mutableStateOf<com.haraan.app.ui.matches.MatchBadge?>(null) }
    var cheeringBadge by remember { mutableStateOf<Pair<com.haraan.app.ui.matches.MatchBadge, MvpPlayer>?>(null) }
    celebrating?.let { start ->
        BadgeCelebration(
            state, matchId, badges, start, congratulated,
            onCongratulate = { b, p -> if (p.canBeMessaged()) cheeringBadge = b to p else sharingBadge = b },
            onShare = { sharingBadge = it },
            onDismiss = { celebrating = null },
        )
    }
    sharingBadge?.let { BadgeShareSheet(state, matchId, it, onDismiss = { sharingBadge = null }) }
    cheeringBadge?.let { (b, p) ->
        val first = b.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty().ifBlank { b.name }
        CongratulateSheet(
            state, matchId, b.label, awardKey = "bd-${b.key}", p = p,
            onSent = { congratulated += "badge|${b.playerId}|${b.key}" },
            onDismiss = { cheeringBadge = null },
            suggested = listOf("Congrats on ${b.label}, $first!", "${b.label} — well earned!", "Great game today, $first!"),
        )
    }
    // Likes on the award cards: any signed-in viewer can like every card once, and tap
    // again to take it back. Switched on and off in /control → Platform rules → Award likes.
    // Null = not offered (live match, switched off, old server).
    val likeCtx = androidx.compose.ui.platform.LocalContext.current
    val likeView = androidx.compose.ui.platform.LocalView.current
    val likeScope = androidx.compose.runtime.rememberCoroutineScope()
    var likes by remember(state.awardLikes) { mutableStateOf(state.awardLikes) }
    var liking by remember { mutableStateOf<String?>(null) }
    fun like(p: MvpPlayer) {
        val v = likes ?: return
        if (liking != null) return
        val token = if (v.canLike) com.haraan.app.data.TokenStore.getSignedInToken(likeCtx) else null
        if (token == null) {
            android.widget.Toast.makeText(likeCtx, "Sign in to like", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        liking = p.name
        likeView.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        likeScope.launch {
            when (val r = com.haraan.app.data.MatchRepository().toggleAwardLike(matchId, p.name, token)) {
                is com.haraan.app.data.FanVoteCast.Ok ->
                    com.haraan.app.ui.matches.AwardLikes.parse(r.fanVote)?.let { likes = it }
                is com.haraan.app.data.FanVoteCast.Failed ->
                    android.widget.Toast.makeText(likeCtx, r.message, android.widget.Toast.LENGTH_SHORT).show()
            }
            liking = null
        }
    }
    fun likeOf(p: MvpPlayer): AwardLike? = likes?.takeIf { !state.isLive }?.let { v ->
        AwardLike(count = v.countFor(p.name), mine = v.likes(p.name), onClick = { like(p) })
    }

    val topPoints = leader.points.coerceAtLeast(1)
    val chasing = players.drop(1)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CrexColors.Background)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 2.dp, bottom = 140.dp) // clears the floating "Your match rewards" pill
    ) {
        // ── The awards ──
        //
        // A match is remembered as a handful of NAMED performances, not as a leaderboard.
        // Best batter and best bowler are derived from the same batPoints/bowlPoints the
        // ranking already uses, so they cannot disagree with it.
        val bestBat = players.filter { it.didBat }.maxByOrNull { it.batPoints }
            ?.takeIf { it.batPoints > 0 }
        val bestBowl = players.filter { it.didBowl }.maxByOrNull { it.bowlPoints }
            ?.takeIf { it.bowlPoints > 0 }

        // Player of the match goes to the WINNING side — the best player on a side that
        // lost is honoured below as the Lone Warrior instead. Live, tied or unknown result:
        // the overall leader, because there is no winner to pick from yet.
        val winner = if (state.isLive) 0 else state.winnerTeam
        val potm = if (winner == 0) leader
            else players.filter { it.team == winner }.maxByOrNull { it.points } ?: leader
        val warrior = if (winner == 0) null
            else players.filter { it.team != winner && it.points > 0 }.maxByOrNull { it.points }
        val share: (String, MvpPlayer) -> Unit = { award, p -> sharer(award, p) }

        // ── Milestones: career marks crossed and the day's feats ──
        val milestones = state.milestones.orEmpty()
        if (!state.isLive && milestones.isNotEmpty()) {
            item(key = "milestones-label") { SectionLabel("Milestones") }
            item(key = "milestones") {
                MilestonesRow(
                    state = state,
                    milestones = milestones,
                    congratulated = congratulated,
                    onShare = { sharingMilestone = it },
                    onCongratulate = { m, p ->
                        if (p.canBeMessaged()) cheering = m to p else sharingMilestone = m
                    },
                )
            }
        }

        item(key = "heroes-label") {
            SectionLabel(if (state.isLive) "Leading the match" else "Heroes of the match")
        }
        fun congratulate(award: String, p: MvpPlayer) {
            if (p.canBeMessaged()) congratulating = AwardShare(award, p) else sharing = AwardShare(award, p)
        }
        val potmLabel = if (state.isLive) "Leading the match" else "Player of the match"
        item(key = "hero") {
            AwardHeroCard(
                state = state, p = potm, label = potmLabel, tag = TagPotm, icon = androidx.compose.material.icons.Icons.Outlined.EmojiEvents,
                caption = null,
                congratsLabel = if (state.isLive) null else "Congratulate",
                sent = potm.name in congratulated,
                like = likeOf(potm),
                onCongratulate = { congratulate(potmLabel, potm) },
                onShare = { share(potmLabel, potm) },
            )
        }
        val topRuns = players.maxOfOrNull { it.runs } ?: 0
        val topWkts = players.maxOfOrNull { it.wickets } ?: 0
        if (bestBat != null) {
            item(key = "award-bat") {
                AwardHeroCard(
                    state = state, p = bestBat, label = "Best batter", tag = TagBat, icon = androidx.compose.material.icons.Icons.Outlined.SportsCricket,
                    caption = if (bestBat.runs > 0 && bestBat.runs == topRuns) "Top score of the match" else null,
                    congratsLabel = if (state.isLive) null else "Congratulate",
                    sent = bestBat.name in congratulated,
                    like = likeOf(bestBat),
                    onCongratulate = { congratulate("Best batter", bestBat) },
                    onShare = { share("Best batter", bestBat) },
                )
            }
        }
        if (bestBowl != null) {
            item(key = "award-bowl") {
                AwardHeroCard(
                    state = state, p = bestBowl, label = "Best bowler", tag = TagBowl, icon = androidx.compose.material.icons.Icons.Outlined.SportsBaseball,
                    caption = if (bestBowl.wickets > 0 && bestBowl.wickets == topWkts) "Best figures of the match" else null,
                    congratsLabel = if (state.isLive) null else "Congratulate",
                    sent = bestBowl.name in congratulated,
                    like = likeOf(bestBowl),
                    onCongratulate = { congratulate("Best bowler", bestBowl) },
                    onShare = { share("Best bowler", bestBowl) },
                )
            }
        }
        if (warrior != null) {
            item(key = "award-warrior") {
                AwardHeroCard(
                    state = state, p = warrior, label = "Lone Warrior", tag = TagWarrior, icon = androidx.compose.material.icons.Icons.Outlined.Shield,
                    caption = "Top performer for ${warrior.teamName.ifBlank { "their side" }} in defeat",
                    congratsLabel = "Show respect",
                    sent = warrior.name in congratulated,
                    like = likeOf(warrior),
                    onCongratulate = { congratulate("Lone Warrior", warrior) },
                    onShare = { share("Lone Warrior", warrior) },
                )
            }
        }

        // ── Everyone else who did something ──
        val named = setOfNotNull(potm.name, bestBat?.name, bestBowl?.name, warrior?.name)
        val rest = players.filter { it.name !in named }
        if (rest.isNotEmpty()) {
            item(key = "star-label") { SectionLabel("Star performances") }
            items(rest.chunked(2), key = { it.first().name }) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { player ->
                        StarCard(state, player, Modifier.weight(1f), onShare = { share("Star performance", player) }, like = likeOf(player))
                    }
                    // A lone odd player keeps its half-width rather than stretching across
                    // the row and pretending to be a different kind of card.
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        // ── Badges unlocked with this match ──
        if (!state.isLive && badges.isNotEmpty()) {
            item(key = "badges-label") { SectionLabel("Badges unlocked") }
            item(key = "badges") { BadgesUnlockedRow(badges) { celebrating = it } }
        }

        item(key = "formula") { MvpFormula() }
    }
}

/** Team accent so a card reads as "which side" at a glance, matching the hero and keypad. */
private fun teamColor(state: MatchUiState, team: Int): Color =
    if (team == 2) state.team2Color else state.team1Color

// ─────────────────────────── Hero (rank 1) ───────────────────────────

@Composable
private fun HeroFigure(
    modifier: Modifier = Modifier,
    label: String,
    figure: String,
    detail: String,
    accent: Color
) {
    Column(modifier = modifier) {
        Text(
            label,
            color = CrexColors.TextMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.1.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            figure,
            color = accent,
            fontSize = 29.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Spacer(Modifier.height(4.dp))
        Text(
            detail,
            color = CrexColors.TextMuted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

/**
 * Boundaries as marks rather than a tally. A six is drawn wider and in the six colour, so
 * the shape of the innings — five fours, or two enormous overs — is legible before any
 * number is read. Capped so a long innings cannot run the row off the card.
 */
@Composable
private fun BoundaryPips(fours: Int, sixes: Int) {
    val maxPips = 14
    val shownSixes = minOf(sixes, maxPips)
    val shownFours = minOf(fours, (maxPips - shownSixes).coerceAtLeast(0))
    val hidden = (fours - shownFours) + (sixes - shownSixes)

    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(shownSixes) {
            Box(
                Modifier
                    .padding(end = 4.dp)
                    .width(16.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(CrexColors.SixBall)
            )
        }
        repeat(shownFours) {
            Box(
                Modifier
                    .padding(end = 4.dp)
                    .width(10.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(CrexColors.FourBall)
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            buildString {
                if (sixes > 0) append("$sixes six${if (sixes == 1) "" else "es"}")
                if (sixes > 0 && fours > 0) append("  ·  ")
                if (fours > 0) append("$fours four${if (fours == 1) "" else "s"}")
                if (hidden > 0) append("  ·  +$hidden more")
            },
            color = CrexColors.TextMuted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * The player's share of the match, in words, computed from the innings cards already on
 * screen. Nothing is asserted that the scorecard cannot be checked against — and when the
 * share is too small to mean anything, the line is simply left out rather than padded.
 */
private fun contributionLine(state: MatchUiState, p: MvpPlayer): String? {
    val parts = mutableListOf<String>()

    if (p.didBat && p.runs > 0) {
        val teamRuns = state.inningsCards.filter { it.battingTeam == p.team }.sumOf { it.runs }
        if (teamRuns > 0) {
            val share = ((p.runs * 100f) / teamRuns).roundToInt()
            if (share >= 10) {
                parts += "$share% of ${possessive(p.teamName.ifBlank { "their side" })} runs"
            }
        }
    }

    if (p.didBowl && p.wickets > 0) {
        // Wickets that fell to the side this player was bowling AT.
        val fell = state.inningsCards.filter { it.battingTeam != p.team }.sumOf { it.wickets }
        parts += if (fell > 0) "${p.wickets} of the $fell wickets to fall" else
            "${p.wickets} wicket${if (p.wickets == 1) "" else "s"}"
    }

    return parts.takeIf { it.isNotEmpty() }?.joinToString("   ·   ")
}

// ─────────────────────────── The chasing pack ───────────────────────────

/**
 * Everyone else, as one surface split by rules.
 *
 * The old version gave each player their own bordered, rounded card, which made eight
 * players read as eight unrelated widgets rather than one ranking. A table is the right
 * shape for a ranking, so this is a table.
 */
@Composable
private fun ChasingPack(state: MatchUiState, players: List<MvpPlayer>, topPoints: Int) {
    Column {
        Text(
            "The rest of the match",
            color = CrexColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(CrexColors.Surface)
                .border(1.dp, CrexColors.Border, RoundedCornerShape(18.dp))
        ) {
            players.forEachIndexed { index, player ->
                if (index > 0) Hairline(inset = 14.dp)
                MvpRow(
                    state = state,
                    player = player,
                    rank = index + 2,   // the leader is the hero card above
                    fraction = (player.points.toFloat() / topPoints).coerceIn(0f, 1f)
                )
            }
        }
    }
}

@Composable
private fun MvpRow(state: MatchUiState, player: MvpPlayer, rank: Int, fraction: Float) {
    val accent = teamColor(state, player.team)
    // The bar grows into place and re-animates as points move, so a refresh mid-match
    // reads as movement rather than a jump.
    val width by animateFloatAsState(targetValue = fraction, label = "impactBar")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .opensPlayer(player.name)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "$rank",
            color = CrexColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.width(18.dp)
        )
        val tier = memberTierOf(player.name, player.playerId)
        PlayerFace(name = player.name, photoUrl = player.photoUrl, accent = accent, size = 46.dp, playerId = player.playerId)
        Spacer(Modifier.width(if (tier.isMember) 18.dp else 11.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    player.name,
                    color = CrexColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (tier.isMember) {
                    Spacer(Modifier.width(5.dp))
                    MemberTierChip(tier, compact = true)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                // Only the lanes they actually featured in.
                listOfNotNull(
                    player.batLine.takeIf { it.isNotBlank() },
                    player.bowlLine.takeIf { it.isNotBlank() }
                ).joinToString("   ·   "),
                color = CrexColors.TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Spacer(Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(CrexColors.Border.copy(alpha = 0.7f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(width)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent)
                )
            }
        }

        Spacer(Modifier.width(12.dp))
        Text(
            "${player.points}",
            color = CrexColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Black,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

/**
 * A player as a PORTRAIT PANEL rather than a circle.
 *
 * The reference design (CricHeroes) gives each award a 16:9 photo slab. It leads with
 * identity, which is right — a grassroots cricketer wants to see themselves, and a name in
 * a table does not do that. But a cinematic frame wrapped around what is usually a casual
 * profile picture promises more than the content delivers, and it costs a whole screen per
 * award, leaving the FIGURES — the thing players actually screenshot — crammed into a
 * strip underneath.
 *
 * So: a tall portrait down the side of the card. Big enough to be the reason you stop
 * scrolling, small enough that the innings keeps its weight and the card stays one screen.
 *
 * The no-photo case is designed FIRST, not patched on. Roughly two thirds of squad entries
 * carry no linked account (they were typed in, or the player has none), so initials on a
 * team-coloured panel is the COMMON case and has to look like a decision. A circle that is
 * empty reads as a failed image load; a panel with the player's initials and their team's
 * colour reads as a card.
 */
@Composable
private fun PlayerPortrait(
    name: String,
    photoUrl: String,
    accent: Color,
    width: Dp,
    height: Dp,
) {
    Box(
        modifier = Modifier
            .opensPlayer(name)
            .size(width = width, height = height)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.12f))
                )
            )
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (photoUrl.isNotBlank()) {
            coil.compose.AsyncImage(
                model = photoUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)),
            )
        } else {
            Text(
                initialsOf(name),
                color = accent,
                fontSize = (height.value * 0.30f).sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
            )
        }
    }
}

/** "Suresh Pillai" -> "SP"; a single name falls back to its first two letters. */
private fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("[ ]+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

/**
 * The award's photo panel — the thing that makes the card feel like a moment.
 *
 * Built the way broadcast and the reference apps do it: the player's own photo fills the
 * frame, with a BLURRED, darkened copy of the same image behind it so a portrait-shaped
 * upload can sit in a landscape frame without cropping someone's head off. The award name
 * sits on a scrim along the bottom, where it reads against any photo.
 *
 * `Modifier.blur` is a no-op below API 31; there the backdrop is simply the cropped,
 * darkened image, which still fills the frame and still reads. Nothing is conditional on
 * version — it degrades on its own.
 *
 * With no photo — two thirds of squad entries have no linked account — the frame becomes a
 * deep team-colour field carrying the player's initials at display size. That case was
 * designed, not defaulted to: it has to look like the card it is, not like a photo that
 * failed to load.
 */
@Composable
private fun AwardPhotoPanel(
    name: String,
    photoUrl: String,
    accent: Color,
    label: String,
    height: Dp = 188.dp,
    labelSize: TextUnit = 19.sp,
    scrimHeight: Dp = 74.dp,
    initialsSize: TextUnit = 64.sp,
    onShare: (() -> Unit)? = null,
    shareSize: Dp = 40.dp,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .opensPlayer(name)
            .height(height)
            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(accent.copy(alpha = 0.22f))
    ) {
        if (photoUrl.isNotBlank()) {
            // The photo fills the frame, cropped from the top so faces stay in.
            coil.compose.AsyncImage(
                model = photoUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            listOf(accent.copy(alpha = 0.42f), accent.copy(alpha = 0.16f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    initialsOf(name),
                    color = accent,
                    fontSize = initialsSize,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                )
            }
        }

        // Pro / Hero plate, top-left on the photo — the card's own version of the face ring.
        com.haraan.app.ui.membership.MemberPlate(
            memberTierOf(name),
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
        )

        // The label needs to survive a bright photo AND a pale monogram panel, so it rides
        // its own gradient rather than trusting whatever is behind it.
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(scrimHeight)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xF2000000))
                    )
                )
        )
        Text(
            label,
            color = Color.White,
            fontSize = labelSize,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, end = 10.dp, bottom = 10.dp)
        )

        if (onShare != null) {
            ShareDot(
                onClick = onShare,
                size = shareSize,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            )
        }
    }
}

/** The round share button that sits on a photo panel's top-right corner. */
@Composable
private fun ShareDot(onClick: () -> Unit, size: Dp, modifier: Modifier = Modifier) {
    val view = LocalView.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.92f))
            .border(1.dp, Color.Black.copy(alpha = 0.08f), CircleShape)
            .clickable {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        // The thin curved forward arrow — the share glyph people now expect, not the old three-node one.
        androidx.compose.material3.Icon(
            ForwardShareIcon,
            contentDescription = "Share",
            tint = Color(0xFF1A1A1A),
            modifier = Modifier.size(size * 0.55f),
        )
    }
}

// ─────────────────────────── Awards ───────────────────────────

/** The two awards handed out beside the player of the match. */
private enum class Award { BATTER, BOWLER, WARRIOR }

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = CrexColors.TextPrimary,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
        modifier = Modifier.padding(start = 2.dp, top = 10.dp, bottom = 2.dp)
    )
}

/** The corner tag's two colours, light end first. */
private val TagPotm = Color(0xFFE0243A) to Color(0xFF8E0F22)
private val TagBat = Color(0xFFEB6A1E) to Color(0xFF8A3510)
private val TagBowl = Color(0xFF2E6BE6) to Color(0xFF183E8C)
private val TagWarrior = Color(0xFF14998B) to Color(0xFF0D4F48)

/**
 * One award: the player's photo filling the frame, the award as a tag in its corner, then
 * the name, team, figures and impact, and a Congratulate button.
 *
 * The photo is CROPPED to fill, anchored at the top so faces stay in — the earlier version
 * letterboxed it between blurred copies of itself, which is the look that read as fake.
 */
@Composable
private fun AwardHeroCard(
    state: MatchUiState,
    p: MvpPlayer,
    label: String,
    tag: Pair<Color, Color>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    caption: String?,
    /** Null hides the button (live match, or the viewer's own card). */
    congratsLabel: String?,
    sent: Boolean,
    onCongratulate: () -> Unit,
    onShare: () -> Unit,
    /** Null hides the heart. */
    like: AwardLike? = null,
) {
    val accent = teamColor(state, p.team)
    val tier = memberTierOf(p.name, p.playerId)
    val ink = Color(0xFF14161A)
    val muted = Color(0xFF6B7280)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(CrexColors.Surface)
            .border(1.dp, Color(0xFFE6E8EB), RoundedCornerShape(22.dp))
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(accent.copy(alpha = 0.18f))
                .opensPlayer(p.name)
        ) {
            if (p.photoUrl.isNotBlank()) {
                // The big card shows the whole photo as the player chose it — no face zoom
                // here; that is only for the small star tiles.
                coil.compose.AsyncImage(
                    model = p.photoUrl,
                    contentDescription = p.name,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                Text(
                    initialsOf(p.name),
                    color = accent,
                    fontSize = 88.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            // The award, as a medal ribbon hanging from the top edge of the photo.
            AwardBadge(
                label = label,
                tag = tag,
                icon = icon,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 6.dp),
            )
            ShareDot(
                onClick = onShare,
                size = 40.dp,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            )
        }

        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    p.name, color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).opensPlayer(p.name),
                )
                if (tier.isMember) {
                    Spacer(Modifier.width(8.dp))
                    MemberTierChip(tier, compact = true)
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    p.teamName.ifBlank { if (p.team == 2) state.team2FullName else state.team1FullName },
                    color = muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("Impact", color = muted, fontSize = 13.sp)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    figuresLine(p),
                    color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(bottom = 3.dp),
                )
                if (like != null) {
                    LikePill(like, Modifier.padding(start = 8.dp, end = 12.dp, bottom = 2.dp))
                }
                Text(
                    "${p.points}", color = Color(0xFF2563EB), fontSize = 28.sp,
                    fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            if (!caption.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(caption, color = muted, fontSize = 12.5.sp)
            }
            if (congratsLabel != null && p.showCongratulate()) {
                Spacer(Modifier.height(14.dp))
                CongratulateButton(label = congratsLabel, sent = sent, onClick = onCongratulate)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** A like on an award card: [count] likes so far, [mine] when this viewer's like is on it. */
private class AwardLike(val count: Int, val mine: Boolean, val onClick: () -> Unit)

@Composable
private fun LikePill(like: AwardLike, modifier: Modifier = Modifier, compact: Boolean = false) {
    val red = Color(0xFFE11D48)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (like.mine) red.copy(alpha = 0.10f) else Color(0xFFF3F4F6))
            .clickable(onClick = like.onClick)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            if (like.mine) androidx.compose.material.icons.Icons.Filled.Favorite
            else androidx.compose.material.icons.Icons.Outlined.FavoriteBorder,
            contentDescription = if (like.mine) "Liked" else "Like",
            tint = if (like.mine) red else Color(0xFF6B7280),
            modifier = Modifier.size(if (compact) 15.dp else 18.dp),
        )
        Spacer(Modifier.width(if (compact) 4.dp else 5.dp))
        Text(
            "${like.count}", color = if (like.mine) red else Color(0xFF374151),
            fontSize = if (compact) 12.5.sp else 14.sp, fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

/** The label plate follows the medal's colour (Lone Warrior's medal is purple, not teal). */
private fun plateColors(tag: Pair<Color, Color>): List<Color> =
    if (tag == TagWarrior) listOf(Color(0xFF3A1670), Color(0xFF7B3FC4)) else listOf(tag.second, tag.first)

/** Medal artwork per award, if it has been added under res/drawable-nodpi. */
private fun medalArtName(tag: Pair<Color, Color>): String = when (tag) {
    TagPotm -> "medal_potm"
    TagBat -> "medal_bat"
    TagBowl -> "medal_bowl"
    else -> "medal_warrior"
}

/**
 * The award mark on the photo: the medal, and behind it a plate in the award's colour carrying
 * its name. The medal is the artwork from res/drawable-nodpi when present, else the drawn one.
 */
@Composable
private fun AwardBadge(
    label: String,
    tag: Pair<Color, Color>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val art = remember(tag) {
        ctx.resources.getIdentifier(medalArtName(tag), "drawable", ctx.packageName)
    }
    val gold = Color(0xFFE9C46A)
    Box(modifier.height(84.dp)) {
        // The label plate, starting under the medal's centre and running right.
        Row(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 40.dp)
                .shadow(6.dp, RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp))
                .clip(RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp))
                .background(Brush.horizontalGradient(plateColors(tag)))
                .border(
                    1.2.dp,
                    Brush.horizontalGradient(listOf(gold.copy(alpha = 0.2f), gold)),
                    RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp),
                )
                .padding(start = 50.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label.uppercase(),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
                maxLines = 1,
            )
        }
        if (art != 0) {
            val shine by androidx.compose.animation.core.rememberInfiniteTransition(label = "medalArt")
                .animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                        androidx.compose.animation.core.tween(3200, easing = androidx.compose.animation.core.LinearEasing),
                    ),
                    label = "shine",
                )
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(art),
                contentDescription = label,
                modifier = Modifier
                    .size(84.dp)
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        // A band of light crosses the medal, then rests; SrcAtop keeps it on the medal.
                        val t = (shine / 0.4f).coerceIn(0f, 1f)
                        if (t in 0.001f..0.999f) {
                            val w = size.width
                            val x = -w * 0.6f + t * w * 2.2f
                            drawRect(
                                Brush.linearGradient(
                                    0f to Color.Transparent,
                                    0.42f to Color.White.copy(alpha = 0f),
                                    0.5f to Color.White.copy(alpha = 0.7f),
                                    0.58f to Color.White.copy(alpha = 0f),
                                    1f to Color.Transparent,
                                    start = androidx.compose.ui.geometry.Offset(x - w * 0.4f, 0f),
                                    end = androidx.compose.ui.geometry.Offset(x + w * 0.4f, w * 0.5f),
                                ),
                                blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop,
                            )
                        }
                    },
            )
        } else {
            AwardMedal(style = medalFor(tag), icon = icon)
        }
    }
}

private class MedalStyle(
    val light: Color, val mid: Color, val dark: Color,
    val disc: Pair<Color, Color>,
    val band: Pair<Color, Color>,
    val crown: Boolean = false,
    val glow: Color? = null,
)

private val GoldMetal = Triple(Color(0xFFFFF1B8), Color(0xFFF0C04A), Color(0xFF9C6A12))
private val SilverMetal = Triple(Color(0xFFF7FAFD), Color(0xFFC6D1DD), Color(0xFF6F7D8D))
private val BronzeMetal = Triple(Color(0xFFF8D3AE), Color(0xFFCB7F46), Color(0xFF6E3B1C))

private fun medalFor(tag: Pair<Color, Color>): MedalStyle = when (tag) {
    TagPotm -> MedalStyle(
        GoldMetal.first, GoldMetal.second, GoldMetal.third,
        disc = Color(0xFFD8283A) to Color(0xFF7A0D19),
        band = Color(0xFFE0313F) to Color(0xFF8E1220), crown = true,
    )
    TagBat -> MedalStyle(
        BronzeMetal.first, BronzeMetal.second, BronzeMetal.third,
        disc = Color(0xFF9A5428) to Color(0xFF4A230E),
        band = Color(0xFFB8662F) to Color(0xFF6A3415),
    )
    TagBowl -> MedalStyle(
        SilverMetal.first, SilverMetal.second, SilverMetal.third,
        disc = Color(0xFF2569B8) to Color(0xFF0D3264),
        band = Color(0xFF3A86D6) to Color(0xFF15497F),
    )
    else -> MedalStyle(
        GoldMetal.first, GoldMetal.second, GoldMetal.third,
        disc = Color(0xFF8445D0) to Color(0xFF3A1670),
        band = Color(0xFF8A4BD6) to Color(0xFF4A1F86), crown = true,
        glow = Color(0xFFB57BFF),
    )
}

/**
 * The award as a medal: a bevelled metal starburst with gem points between the rays, a rim,
 * a coloured centre carrying the award's icon, and a ribbon band with a gem across the foot.
 * Drawn here rather than shipped as an image so it stays sharp at any size.
 */
@Composable
private fun AwardMedal(
    style: MedalStyle,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    // A band of light sweeps across the medal, then it rests, on a loop.
    val shine by androidx.compose.animation.core.rememberInfiniteTransition(label = "medal")
        .animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(3200, easing = androidx.compose.animation.core.LinearEasing),
            ),
            label = "shine",
        )
    Box(modifier.size(84.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(
            Modifier
                .matchParentSize()
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        ) {
            val w = size.width
            val c = androidx.compose.ui.geometry.Offset(w / 2f, w * 0.48f)
            val R = w * 0.44f
            fun pt(r: Float, deg: Float): androidx.compose.ui.geometry.Offset {
                val a = Math.toRadians(deg.toDouble())
                return androidx.compose.ui.geometry.Offset(c.x + r * kotlin.math.cos(a).toFloat(), c.y + r * kotlin.math.sin(a).toFloat())
            }
            fun tri(a: androidx.compose.ui.geometry.Offset, b: androidx.compose.ui.geometry.Offset, d: androidx.compose.ui.geometry.Offset) =
                androidx.compose.ui.graphics.Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(d.x, d.y); close() }
            // One bevelled ray: lit left facet, shaded right facet.
            fun ray(len: Float, deg: Float, half: Float, lit: Color, shade: Color, edge: Color) {
                val tip = pt(len, deg)
                val l = pt(R * 0.42f, deg - half)
                val r = pt(R * 0.42f, deg + half)
                drawPath(tri(c, l, tip), lit)
                drawPath(tri(c, tip, r), shade)
                val outline = androidx.compose.ui.graphics.Path().apply { moveTo(l.x, l.y); lineTo(tip.x, tip.y); lineTo(r.x, r.y) }
                drawPath(outline, edge, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.012f))
            }

            style.glow?.let {
                drawCircle(
                    Brush.radialGradient(listOf(it.copy(alpha = 0.6f), Color.Transparent), c, R * 1.15f),
                    R * 1.15f, c,
                )
            }
            // Soft drop shadow so it lifts off any photo.
            drawCircle(
                Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), c + androidx.compose.ui.geometry.Offset(0f, w * 0.03f), R * 1.0f),
                R * 1.0f, c + androidx.compose.ui.geometry.Offset(0f, w * 0.03f),
            )
            // Gem points between the rays, in the award colour.
            for (i in 0 until 8) {
                ray(R * 0.74f, -90f + 22.5f + i * 45f, 9f, style.band.first, style.band.second, style.band.second)
            }
            // Medium diagonal rays, then the four long ones on top.
            for (i in 0 until 4) ray(R * 0.86f, -45f + i * 90f, 13f, style.light, style.mid, style.dark)
            for (i in 0 until 4) ray(R, -90f + i * 90f, 15f, style.light, style.mid, style.dark)

            // Rim.
            val rim = R * 0.58f
            drawCircle(
                Brush.linearGradient(listOf(style.light, style.mid, style.dark), c - androidx.compose.ui.geometry.Offset(rim, rim), c + androidx.compose.ui.geometry.Offset(rim, rim)),
                rim, c,
            )
            drawCircle(style.dark, rim, c, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.014f))
            // Centre disc with a stitched inner ring.
            val disc = R * 0.47f
            drawCircle(
                Brush.radialGradient(listOf(style.disc.first, style.disc.second), c - androidx.compose.ui.geometry.Offset(disc * 0.3f, disc * 0.35f), disc * 1.3f),
                disc, c,
            )
            drawCircle(style.dark.copy(alpha = 0.8f), disc, c, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.012f))
            for (i in 0 until 30) drawCircle(style.light.copy(alpha = 0.55f), w * 0.0075f, pt(disc * 0.86f, i * 12f))

            // Crown over the top ray.
            if (style.crown) {
                val cy = c.y - R * 0.98f
                val cw = R * 0.42f
                val crown = androidx.compose.ui.graphics.Path().apply {
                    moveTo(c.x - cw / 2f, cy + cw * 0.42f)
                    lineTo(c.x - cw / 2f, cy - cw * 0.05f)
                    lineTo(c.x - cw / 4f, cy + cw * 0.16f)
                    lineTo(c.x, cy - cw * 0.26f)
                    lineTo(c.x + cw / 4f, cy + cw * 0.16f)
                    lineTo(c.x + cw / 2f, cy - cw * 0.05f)
                    lineTo(c.x + cw / 2f, cy + cw * 0.42f)
                    close()
                }
                drawPath(crown, Brush.verticalGradient(listOf(style.light, style.mid, style.dark), cy - cw * 0.3f, cy + cw * 0.45f))
                drawPath(crown, style.dark, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.01f))
                drawCircle(style.band.first, w * 0.014f, androidx.compose.ui.geometry.Offset(c.x, cy + cw * 0.18f))
            }

            // Ribbon band across the foot: tails behind, then the band, then its gem.
            val by = c.y + R * 0.52f
            val bh = R * 0.26f
            val left = c.x - R * 0.82f
            val right = c.x + R * 0.82f
            for (side in listOf(-1f, 1f)) {
                val x0 = if (side < 0) left else right
                val tail = androidx.compose.ui.graphics.Path().apply {
                    moveTo(x0, by + bh * 0.15f)
                    lineTo(x0 + side * R * 0.3f, by + bh * 0.35f)
                    lineTo(x0 + side * R * 0.18f, by + bh * 0.85f)
                    lineTo(x0 + side * R * 0.32f, by + bh * 1.35f)
                    lineTo(x0 - side * R * 0.05f, by + bh * 1.15f)
                    close()
                }
                drawPath(tail, style.band.second)
            }
            val band = androidx.compose.ui.graphics.Path().apply {
                moveTo(left, by)
                quadraticBezierTo(c.x, by + bh * 0.55f, right, by)
                lineTo(right, by + bh)
                quadraticBezierTo(c.x, by + bh * 1.55f, left, by + bh)
                close()
            }
            drawPath(band, Brush.verticalGradient(listOf(style.band.first, style.band.second), by, by + bh * 1.4f))
            drawPath(band, style.dark, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.012f))
            val g = bh * 0.62f
            val gc = androidx.compose.ui.geometry.Offset(c.x, by + bh * 0.78f)
            drawRect(style.dark, gc - androidx.compose.ui.geometry.Offset(g * 0.72f, g * 0.72f), androidx.compose.ui.geometry.Size(g * 1.44f, g * 1.44f))
            drawRect(
                Brush.linearGradient(listOf(style.band.first.copy(alpha = 1f), Color.White.copy(alpha = 0.9f), style.band.second), gc - androidx.compose.ui.geometry.Offset(g / 2, g / 2), gc + androidx.compose.ui.geometry.Offset(g / 2, g / 2)),
                gc - androidx.compose.ui.geometry.Offset(g / 2, g / 2), androidx.compose.ui.geometry.Size(g, g),
            )

            // The shine: first 40% of each cycle it crosses corner to corner; it only lands on
            // the medal's own pixels (SrcAtop), so the photo behind never gets a white streak.
            val t = (shine / 0.4f).coerceIn(0f, 1f)
            if (t in 0.001f..0.999f) {
                val x = -w * 0.6f + t * w * 2.2f
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent,
                        0.42f to Color.White.copy(alpha = 0f),
                        0.5f to Color.White.copy(alpha = 0.75f),
                        0.58f to Color.White.copy(alpha = 0f),
                        1f to Color.Transparent,
                        start = androidx.compose.ui.geometry.Offset(x - w * 0.4f, 0f),
                        end = androidx.compose.ui.geometry.Offset(x + w * 0.4f, w * 0.5f),
                    ),
                    blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop,
                )
            }
        }
        androidx.compose.material3.Icon(
            icon,
            contentDescription = null,
            tint = Color(0xFFFFF3D6),
            modifier = Modifier.offset(y = (-4).dp).size(22.dp),
        )
    }
}

/**
 * A medal ribbon hanging off the top edge of the photo: a strip with a swallowtail notch,
 * a darker fold where it meets the edge, and the award's line icon. It marks the card the
 * way a medal marks a player, without a label stuck over their photo.
 */
@Composable
private fun AwardRibbon(
    color: Color,
    fold: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    val notch = androidx.compose.foundation.shape.GenericShape { size, _ ->
        val n = size.width * 0.32f
        moveTo(0f, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, size.height)
        lineTo(size.width / 2f, size.height - n)
        lineTo(0f, size.height)
        close()
    }
    Box(
        modifier = modifier
            .size(width = 46.dp, height = 66.dp)
            .shadow(6.dp, notch, clip = false)
            .clip(notch)
            .background(Brush.verticalGradient(listOf(fold, color, color))),
        contentAlignment = Alignment.TopCenter,
    ) {
        // The fold: a thin darker band where the ribbon goes over the edge.
        Box(Modifier.fillMaxWidth().height(5.dp).background(fold))
        androidx.compose.material3.Icon(
            icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.padding(top = 15.dp).size(22.dp),
        )
    }
}

/**
 * "50(33) 5 4s 3 6s | 3-6 (2.0)" — big numbers, small units, the way a scorecard app sets
 * them. The lane that earned the impact leads.
 */
private fun figuresLine(p: MvpPlayer): androidx.compose.ui.text.AnnotatedString {
    val big = androidx.compose.ui.text.SpanStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val small = androidx.compose.ui.text.SpanStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF6B7280))
    return androidx.compose.ui.text.buildAnnotatedString {
        fun bat() {
            withStyle(big) { append("${p.runs}") }
            withStyle(small) { append("(${p.ballsFaced})") }
            if (p.fours > 0 || p.sixes > 0) {
                append("  "); withStyle(big) { append("${p.fours}") }; withStyle(small) { append("4s") }
                append("  "); withStyle(big) { append("${p.sixes}") }; withStyle(small) { append("6s") }
            }
        }
        fun bowl() { withStyle(big) { append(p.bowlLine) } }
        val bowlFirst = p.didBowl && (!p.didBat || p.bowlPoints > p.batPoints)
        when {
            p.didBat && p.didBowl -> {
                if (bowlFirst) bowl() else bat()
                withStyle(small) { append("   |   ") }
                if (bowlFirst) bat() else bowl()
            }
            p.didBat -> bat()
            p.didBowl -> bowl()
        }
    }
}

/**
 * Everyone else who did something worth a line.
 *
 * Half-width so two sit side by side: these are contributions, not headlines, and giving
 * each of them a full-width card would flatten the difference between the match's best
 * performance and its sixth-best.
 */
@Composable
private fun StarCard(
    state: MatchUiState,
    p: MvpPlayer,
    modifier: Modifier = Modifier,
    onShare: (() -> Unit)? = null,
    /** Null hides the heart. */
    like: AwardLike? = null,
) {
    val accent = teamColor(state, p.team)
    val lines = listOfNotNull(
        p.batLine.takeIf { it.isNotBlank() },
        p.bowlLine.takeIf { it.isNotBlank() },
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(CrexColors.Surface)
            .border(1.dp, Color(0xFFE6E8EB), RoundedCornerShape(18.dp))
            .padding(6.dp)
    ) {
        // Same build as the award cards, one size down: the photo inset and framed on the
        // face, the name under it rather than over it.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(13.dp))
                .background(accent.copy(alpha = 0.16f))
                .opensPlayer(p.name)
        ) {
            if (p.photoUrl.isNotBlank()) {
                FaceCropImage(
                    url = p.photoUrl,
                    contentDescription = p.name,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                // No photo: the player's initials, sized to sit inside the frame.
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.linearGradient(listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.10f)))
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        initialsOf(p.name),
                        color = accent,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                    )
                }
            }
            com.haraan.app.ui.membership.MemberPlate(
                memberTierOf(p.name),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
            )
            if (onShare != null) {
                ShareDot(
                    onClick = onShare,
                    size = 32.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                )
            }
        }
        Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 9.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    p.name, color = CrexColors.TextPrimary, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (like != null) {
                    Spacer(Modifier.width(6.dp))
                    LikePill(like, compact = true)
                }
            }
            Spacer(Modifier.height(4.dp))
            lines.forEachIndexed { i, line ->
                if (i > 0) Spacer(Modifier.height(2.dp))
                Text(
                    line, color = CrexColors.TextPrimary, fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
            // A player with no line at all still gets a tile rather than vanishing — they
            // are in the ranking because they did something.
            if (lines.isEmpty()) {
                Text(
                    "${p.points} impact", color = CrexColors.TextSecondary, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

// ─────────────────────────── Pieces ───────────────────────────

/**
 * A player's face.
 *
 * Deliberately NOT the team crest helper this used to borrow: that one looks up
 * `logos/{monogram}.png`, so a player whose initials happened to collide with a team code
 * was shown a club badge instead of a person. A monogram struck in the team colour is an
 * honest stand-in; someone else's crest is not.
 */
@Composable
internal fun PlayerFace(
    name: String,
    photoUrl: String,
    accent: Color,
    size: Dp,
    /**
     * A soft ring of team colour set just outside the portrait. It reads as a spotlight
     * rather than a border, which is what lets the hero face carry the card at this size
     * without the flat pasted-in look a bare circle gets once it is large.
     */
    halo: Boolean = false,
    playerId: String = "",
) {
    val tier = memberTierOf(name, playerId)
    // A member's frame is their halo — the soft ring would clip it.
    if (halo && !tier.isMember) {
        Box(
            modifier = Modifier
                .size(size + 10.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center
        ) {
            PlayerFace(name = name, photoUrl = photoUrl, accent = accent, size = size)
        }
        return
    }

    Box(
        modifier = Modifier
            .opensPlayer(name)
            .memberFrame(tier)
            .size(size)
            .clip(CircleShape)
            .background(if (photoUrl.isBlank()) accent.copy(alpha = 0.10f) else Color.White)
            .border(1.5.dp, accent.copy(alpha = if (tier.isMember) 0f else 0.30f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (photoUrl.isNotBlank()) {
            coil.compose.AsyncImage(
                model = photoUrl,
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
}

/**
 * Follow, straight from the card.
 *
 * Optimistic, because a button that waits on a round trip before moving feels broken and
 * gets pressed twice — but it settles against what the SERVER returns and reverts if the
 * call fails, so the state on screen is never a hopeful guess.
 */
@Composable
private fun FollowPill(player: MvpPlayer) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    // Re-seeded when the payload's own answer changes, so a refresh that reports the truth
    // is allowed to correct an optimistic guess.
    var following by remember(player.playerId, player.isFollowing) {
        mutableStateOf(player.isFollowing)
    }
    var busy by remember(player.playerId) { mutableStateOf(false) }

    val bg = if (following) Color.Transparent else CrexColors.AccentBlue
    val fg = if (following) CrexColors.TextSecondary else Color.White

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .border(
                1.dp,
                if (following) CrexColors.Border else Color.Transparent,
                RoundedCornerShape(22.dp)
            )
            .clickable(enabled = !busy) {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
                val next = !following
                following = next          // move now
                busy = true
                scope.launch {
                    val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
                    val settled = if (token == null) null else
                        com.haraan.app.data.PlayerRepository()
                            .setFollowing(token, player.playerId, next)
                    // Whatever the server says wins; a failure puts the button back.
                    following = settled ?: !next
                    busy = false
                }
            }
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (following) "Following" else "Follow",
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp
        )
    }
}

@Composable
private fun Hairline(inset: Dp = 0.dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = inset)
            .height(1.dp)
            .background(CrexColors.Border)
    )
}

// ─────────────────────────── Footer / empty ───────────────────────────

/**
 * How the number was reached, folded away.
 *
 * It has to be available — a ranking that will not explain itself is just an assertion —
 * but it is reference material, and reference material pinned open under every match is
 * clutter. Closed by default, one tap from the answer.
 */
@Composable
private fun MvpFormula() {
    var open by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CrexColors.Surface)
            .border(1.dp, CrexColors.Border, RoundedCornerShape(14.dp))
            .clickable { open = !open }
            .animateContentSize()
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "HOW IMPACT IS SCORED",
                color = CrexColors.TextMuted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (open) "Hide" else "Show",
                color = CrexColors.AccentBlue,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (open) {
            Spacer(Modifier.height(12.dp))
            listOf(
                "Batting" to "1 per run, +1 per four, +2 per six, plus a strike-rate bonus after 10 balls faced.",
                "Bowling" to "20 per wicket, 8 per maiden, plus an economy bonus after a full over.",
                "Fielding" to "Not counted — the scorer doesn't record which fielder took the catch."
            ).forEachIndexed { i, (head, body) ->
                if (i > 0) Spacer(Modifier.height(7.dp))
                Row {
                    Text(
                        head, color = CrexColors.TextPrimary, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.width(58.dp)
                    )
                    Text(body, color = CrexColors.TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Figures come from the same ball-by-ball log as the scorecard.",
                color = CrexColors.TextMuted, fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun MvpEmpty(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CrexColors.Background)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "No impact yet",
                color = CrexColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Black
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Once the first ball is scored, every batter and bowler is ranked here by what they did with it.",
                color = CrexColors.TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * "Kadapa Kings" -> "Kadapa Kings'", "Nellore XI" -> "Nellore XI's".
 *
 * Team names ending in s are the norm in cricket - Kings, Warriors, Strikers - and
 * "Kadapa Kings's runs" is the kind of detail that quietly tells a reader nobody looked at
 * this screen.
 */
private fun possessive(name: String): String =
    if (name.trim().endsWith("s", ignoreCase = true)) "${name.trim()}'" else "${name.trim()}'s"

/** "Siva Kumar" -> "SK"; a single name falls back to its first two letters. */
private fun initials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}


