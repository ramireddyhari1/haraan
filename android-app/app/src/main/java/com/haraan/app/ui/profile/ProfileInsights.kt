package com.haraan.app.ui.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.haraan.app.data.CareerGroup
import com.haraan.app.data.CareerVisual
import com.haraan.app.data.DismissalTally
import com.haraan.app.data.FormBlock
import com.haraan.app.data.PlayerForm
import com.haraan.app.data.PlayerProfile
import com.haraan.app.data.PlayerRepository
import com.haraan.app.data.RecentMatch
import com.haraan.app.data.SportRecord
import com.haraan.app.ui.Feel
import com.haraan.app.ui.membership.blurredForPaywall
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import com.haraan.app.ui.theme.premiumCardShadow

// ─────────────────────────────────────────────────────────────────────────────
//  THE INSIGHTS TAB
//
//  One player's own game, read back to them — where the Stats tab is the scorebook
//  (every figure, in a table), this is what those figures look like: recent form as
//  bars, how the runs came, where they went, how the wickets fell, and the AI read.
//
//  Everything drawn here is a figure the server counted off the ball log:
//    · recent form       /api/players/{id}/form  (PlayerFormService replay)
//    · career visuals    career_book groups' `visual` (PlayersController::careerBook)
//    · wagon wheel       career_book wagon (only boundaries the scorer placed)
//    · dismissals        /form `dismissals` (the scorer's own dismissal key)
//    · results           the profile's settled match ledger
//  A section with nothing real behind it is left out, never filled in.
// ─────────────────────────────────────────────────────────────────────────────

private val Surface = HaraanColors.Surface
private val Blue = HaraanColors.EventsBlue
private val Text1 = HaraanColors.TextPrimary
private val Text2 = HaraanColors.TextSecondary
private val Text3 = HaraanColors.TextMuted
private val Hairline = Color(0xFFEDF1F6)
private val Track = Color(0xFFEEF2F7)
private val Win = Color(0xFF1E9E5A)
private val Loss = Color(0xFFD64545)
private val Amber = Color(0xFFF2A516)
private val Tabular = TextStyle(fontFeatureSettings = "tnum")
private val Navy = Color(0xFF0E2A4F)
private val Gold = Color(0xFFF5C542)

/** Who to draw on the form chart: an image URL when there is one, else an initial. */
internal class Face(val model: String?, val initial: String)

/** The profile's own face: the AI player avatar first, then the photo, then the initial. */
internal fun profileFace(p: com.haraan.app.data.PlayerProfile): Face =
    Face(mediaModel(p.playerAvatar) ?: mediaModel(p.avatar), p.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?")

internal fun mediaModel(raw: String?): String? {
    val s = raw?.trim().orEmpty()
    if (s.isBlank() || s == "null") return null
    return if (s.startsWith("http")) s else com.haraan.app.data.ApiConfig.BASE_URL.trimEnd('/') + "/" + s.trimStart('/')
}

/** The player's face in a ring — gold for the best innings, white otherwise. */
@Composable
internal fun FaceBadge(face: Face, size: androidx.compose.ui.unit.Dp, best: Boolean) {
    Box(
        Modifier
            .size(size)
            .premiumCardShadow(radius = size / 2, ambient = 8.dp, contact = 2.dp)
            .clip(CircleShape)
            .background(if (best) Gold else Color.White)
            .padding(if (best) 2.5.dp else 2.dp)
            .clip(CircleShape)
            .background(Navy),
        contentAlignment = Alignment.Center,
    ) {
        if (face.model != null) {
            coil.compose.AsyncImage(
                model = face.model,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                // The avatar is a head-and-shoulders portrait: keep the face, not the chest.
                alignment = androidx.compose.ui.BiasAlignment(0f, -0.55f),
                // Zoomed onto the head, so a 40dp badge still reads as a face.
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1.55f; scaleY = 1.55f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.28f)
                },
            )
        } else {
            Text(face.initial, color = Color.White, fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Segment inks for a split bar, in the server's segment order. */
private val SplitInks = listOf(Blue, Amber, Color(0xFF8FA3BF), Color(0xFF5BC0A8), Color(0xFFB58BE0))

@Composable
fun PlayerInsights(
    p: PlayerProfile,
    isSelf: Boolean,
    onOpenMatch: ((String) -> Unit)? = null,
) {
    val sports = p.careerBook?.sports.orEmpty().filter { it.matches > 0 || it.groups.isNotEmpty() }
    var pick by rememberSaveable(p.playerId) { mutableStateOf(sports.firstOrNull()?.key ?: "") }
    val record = sports.firstOrNull { it.key == pick } ?: sports.firstOrNull()

    // The player themself, for the form chart: AI avatar first (the Crex-style portrait),
    // then their photo, then their initial.
    val face = remember(p.playerAvatar, p.avatar, p.name) {
        Face(mediaModel(p.playerAvatar) ?: mediaModel(p.avatar), p.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?")
    }

    // Recent form is cricket's alone (the replay reads the ball log); fetched once per player.
    val playsCricket = sports.any { it.key == "cricket" }
    var form by remember(p.playerId) { mutableStateOf<PlayerForm?>(null) }
    var formState by remember(p.playerId) { mutableStateOf(if (playsCricket) FormState.Loading else FormState.Done) }
    LaunchedEffect(p.playerId, playsCricket) {
        if (!playsCricket) return@LaunchedEffect
        val fetched = PlayerRepository().fetchForm(p.playerId)
        form = fetched
        formState = if (fetched == null) FormState.Failed else FormState.Done
    }

    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        if (record == null) {
            InsightEmpty(
                if (isSelf) "Your insights start with your first scored match." else "No insights yet",
                if (isSelf) "Play a match that's scored ball by ball and your form, scoring and dismissals appear here."
                else "This player hasn't finished a scored match yet.",
            )
            return@Column
        }

        if (sports.size > 1) {
            SportChips(sports, record.key) { pick = it }
            Spacer(Modifier.height(16.dp))
        }

        var cards = 0
        val results = resultsFor(p.recentMatches, record.key, primary = sports.first().key)
        // The viewer's plan, not the player's: without it every card below the player card
        // is drawn for real and blurred under its own Get plan lock (as a match's Insights).
        val lock = p.insightsLock
        if (lock != null) {
            com.haraan.app.ui.membership.InsightsLockedHeader(lock.message, lock.code)
            Spacer(Modifier.height(14.dp))
        }

        // The few numbers the sport is judged on, as the opening line.
        // The player's card: their portrait, their career figures, their run of results.
        if (record.headline.isNotEmpty() || results.size >= 2) {
            PlayerHeroCard(record, results, face)
            Spacer(Modifier.height(14.dp)); cards++
        }

        if (record.key == "cricket") {
            when (formState) {
                FormState.Loading -> Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), Alignment.Center) {
                    CircularProgressIndicator(color = Blue, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                }
                FormState.Failed -> {
                    QuietLine("Couldn't load recent form. Pull down to refresh.")
                    Spacer(Modifier.height(14.dp))
                }
                FormState.Done -> Unit
            }
            // Batting first, as a scorecard is read: form, how the runs came, where, how out.
            form?.batting?.let { Gate(lock) { FormBars("Batting form", it, face) }; Spacer(Modifier.height(14.dp)); cards++ }
            record.groups.firstOrNull { it.title == "Batting" }?.visual?.let { v ->
                Gate(lock) { if (v.kind == "split" && v.segments.any { it.label == "Sixes" }) RunsCameCard(v, face) else VisualCard(v) }
                Spacer(Modifier.height(14.dp)); cards++
            }
            record.wagon?.let { Gate(lock) { WagonWheelCard(it) }; Spacer(Modifier.height(14.dp)); cards++ }
            form?.dismissals?.let { Gate(lock) { DismissalCard(it, face) }; Spacer(Modifier.height(14.dp)); cards++ }
            form?.partnerships?.let { Gate(lock) { PartnershipsCard(it, face, p.name) }; Spacer(Modifier.height(14.dp)); cards++ }
            // Then the ball.
            form?.bowling?.let { Gate(lock) { SpellTiles(it, face) }; Spacer(Modifier.height(14.dp)); cards++ }
            record.groups.firstOrNull { it.title == "Bowling" }?.visual?.let { v ->
                Gate(lock) { if (v.kind == "meter") EconomyDial(v, face) else VisualCard(v) }
                Spacer(Modifier.height(14.dp)); cards++
            }
            record.groups.firstOrNull { it.title == "Fielding" }?.visual?.let { v ->
                Gate(lock) { if (v.kind == "split") FieldingCard(v, face) else VisualCard(v) }
                Spacer(Modifier.height(14.dp)); cards++
            }
        } else {
            record.groups.forEach { g -> g.visual?.let { Gate(lock) { VisualCard(it, g) }; Spacer(Modifier.height(14.dp)); cards++ } }
        }

        // The written read last: it describes the figures above, so it follows them.
        record.analysis?.let { Gate(lock) { AiReadCard(it, face, p.name) }; Spacer(Modifier.height(14.dp)) }
        if (record.analysis == null && record.analysisLocked && isSelf && record.groups.isNotEmpty()) {
            LockedCareerReadCard(); Spacer(Modifier.height(14.dp))
        }

        if (cards == 0 && formState != FormState.Loading) {
            InsightEmpty(
                "Nothing to read yet",
                record.note ?: if (isSelf) "Insights build from matches scored ball by ball." else "This player has no scored ${record.label.lowercase()} figures yet.",
            )
        }
    }
}

private enum class FormState { Loading, Failed, Done }

/**
 * One card when the viewer's plan doesn't cover player insights: the real card, blurred,
 * with its own Get plan chip in the middle — wherever a reader stops scrolling, what they
 * see says it is locked and how to open it. Sharp and untouched when [lock] is null.
 */
@Composable
private fun Gate(lock: com.haraan.app.data.membership.InsightsLock?, content: @Composable () -> Unit) {
    if (lock == null) { content(); return }
    Box {
        Box(Modifier.blurredForPaywall()) { content() }
        com.haraan.app.ui.membership.SectionLockChip(lock.code, Modifier.align(Alignment.Center))
    }
}

/** The player's settled results in this sport, newest first, as W / L / T. */
private fun resultsFor(matches: List<RecentMatch>, sport: String, primary: String): List<Char> =
    matches.filter { m ->
        val s = m.card?.sport?.lowercase()?.replace(' ', '_')
        // A row from an older server has no card: it can only be counted for the main sport.
        if (s == null) sport == primary else s == sport
    }.mapNotNull { m ->
        when (m.outcome) {
            "won" -> 'W'
            "lost" -> 'L'
            "tied" -> 'T'
            else -> null
        }
    }

// ── Pieces ──────────────────────────────────────────────────────────────────

@Composable
private fun InsightCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .premiumCardShadow(radius = 20.dp, ambient = 16.dp, contact = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Surface)
            .border(1.dp, Hairline, RoundedCornerShape(20.dp))
            .padding(20.dp),
    ) { content() }
}

@Composable
private fun CardTitle(title: String, trailing: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(15.dp).clip(RoundedCornerShape(2.dp)).background(Blue))
        Spacer(Modifier.width(9.dp))
        Text(title, color = Text1, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, color = Text3, fontSize = 12.5.sp)
    }
}

@Composable
private fun SportChips(sports: List<SportRecord>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        sports.forEach { s ->
            val on = s.key == selected
            Text(
                s.label,
                color = if (on) Color.White else Text2,
                fontSize = 13.5.sp,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (on) Blue else Track)
                    .pressable(haptic = Feel.SELECT) { onSelect(s.key) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

private val HeroTop = Color(0xFF0F2D55)
private val HeroBottom = Color(0xFF0A1F3D)
private val WinInk = Color(0xFF22C55E)
private val LossInk = Color(0xFFEF4444)

/**
 * The opening card: the player on a dark card — their AI portrait standing on the right,
 * fading into the card — with the sport's real career figures and win rate over them,
 * and their last results as a strip of W / L tiles along the bottom.
 */
@Composable
private fun PlayerHeroCard(record: SportRecord, results: List<Char>, face: Face) {
    // "Matches" is said in the subtitle, so the figures row keeps its room for the rest.
    val figures = record.headline.filterNot { it.label.equals("Matches", ignoreCase = true) }.take(2)
    val wins = results.count { it == 'W' }
    val losses = results.count { it == 'L' }
    val ties = results.count { it == 'T' }
    val shown = results.take(10)
    Box(
        Modifier
            .fillMaxWidth()
            .premiumCardShadow(radius = 22.dp, ambient = 18.dp, contact = 3.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(HeroTop, HeroBottom))),
    ) {
        if (face.model != null) {
            Box(Modifier.align(Alignment.TopEnd).width(176.dp).height(184.dp)) {
                coil.compose.AsyncImage(
                    model = face.model,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
                // Fade the portrait into the card on its left and bottom edges.
                Box(
                    Modifier.fillMaxSize().background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(0f to HeroTop, 0.25f to HeroTop.copy(alpha = 0.85f), 0.7f to HeroTop.copy(alpha = 0f)),
                    ),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(0f to HeroTop.copy(alpha = 0.35f), 0.2f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color(0xFF0C2446)),
                    ),
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                record.label.uppercase() + " CAREER",
                color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${record.matches}", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (record.matches == 1) "match" else "matches",
                    color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, modifier = Modifier.padding(bottom = 7.dp),
                )
                // Innings batted, as the career book counts it (cricket only; absent elsewhere).
                val innings = record.groups.firstOrNull { it.title == "Batting" }
                    ?.stats?.firstOrNull { it.label.equals("Innings", ignoreCase = true) }?.value
                    ?.takeIf { it.isNotBlank() && it != "-" }
                if (innings != null) {
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.padding(bottom = 10.dp).width(1.dp).height(22.dp).background(Color.White.copy(alpha = 0.25f)))
                    Spacer(Modifier.width(14.dp))
                    Text(innings, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "innings",
                        color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, modifier = Modifier.padding(bottom = 7.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(0.68f)) {
                figures.forEach { f ->
                    HeroFigure(f.value, f.label, Modifier.weight(1f))
                }
                if (results.size >= 2) {
                    HeroFigure("${wins * 100 / results.size}%", "Win rate", Modifier.weight(1f))
                }
            }
            if (shown.size >= 2) {
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Last ${shown.size}", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(
                        "$wins won · $losses lost" + if (ties > 0) " · $ties tied" else "",
                        color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, style = Tabular,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    shown.forEachIndexed { i, r ->
                        val ink = when (r) { 'W' -> WinInk; 'L' -> LossInk; else -> Color(0xFF64748B) }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(ink.copy(alpha = if (i == 0) 1f else 0.85f))
                                .then(if (i == 0) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(7.dp)) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(r.toString(), color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    // Fewer than ten keeps the tiles the same size rather than stretching.
                    repeat(10 - shown.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(6.dp))
                Text("Latest first", color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun HeroFigure(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(
            value,
            color = if (value == "0" || value == "-") Color.White.copy(alpha = 0.55f) else Color.White,
            fontSize = 22.sp, fontWeight = FontWeight.Bold, style = Tabular, maxLines = 1,
        )
        Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1)
    }
}

private val SixInk = Color(0xFFF2A516)
private val FourInk = Color(0xFF2F6FED)
private val RunInk = Color(0xFF9AAAC0)

/**
 * How the runs came, as a ring around the player's own face: sixes, fours and runs
 * between the wickets, each said as the shots behind it ("2 sixes → 12 runs") so the
 * reader sees the innings, not a percentage. Same inks as the wagon wheel (fours blue,
 * sixes amber). Every count is the server's: runs from sixes / 6 is the number of sixes.
 */
@Composable
private fun RunsCameCard(v: CareerVisual, face: Face) {
    fun seg(label: String) = v.segments.firstOrNull { it.label == label }?.value?.toInt() ?: 0
    val six = seg("Sixes"); val four = seg("Fours"); val run = seg("Running")
    val total = six + four + run
    if (total <= 0) { VisualCard(v); return }
    val boundaryPct = (six + four) * 100 / total
    val sweep = remember(v) { Animatable(0f) }
    LaunchedEffect(v) { sweep.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    InsightCard {
        CardTitle("How the runs came")
        Spacer(Modifier.height(4.dp))
        Text(
            if (boundaryPct >= 50) "$boundaryPct% of the runs came in boundaries"
            else "${100 - boundaryPct}% of the runs came between the wickets",
            color = Text2, fontSize = 12.5.sp,
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val stroke = 14.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                    val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                    drawArc(Track, 0f, 360f, false, topLeft, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                    val parts = listOf(six to SixInk, four to FourInk, run to RunInk).filter { it.first > 0 }
                    val gap = if (parts.size > 1) 3f else 0f
                    var start = -90f
                    parts.forEach { (n, ink) ->
                        val full = 360f * n / total
                        val arc = ((full - gap) * sweep.value).coerceAtLeast(0f)
                        drawArc(ink, start + gap / 2, arc, false, topLeft, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                        start += full
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FaceBadge(face, size = 64.dp, best = false)
                    Text(
                        "$total runs",
                        color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, style = Tabular,
                        modifier = Modifier.offset(y = (-8).dp).clip(RoundedCornerShape(999.dp)).background(Navy)
                            .border(1.5.dp, Color.White, RoundedCornerShape(999.dp)).padding(horizontal = 7.dp, vertical = 1.dp),
                    )
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RunsLine(SixInk, six, if (six / 6 == 1) "1 six" else "${six / 6} sixes", six * 100 / total)
                RunsLine(FourInk, four, if (four / 4 == 1) "1 four" else "${four / 4} fours", four * 100 / total)
                RunsLine(RunInk, run, "between the wickets", run * 100 / total)
            }
        }
    }
}

@Composable
private fun RunsLine(ink: Color, runs: Int, how: String, pct: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(ink))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$runs", color = if (runs == 0) Text3 else Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold, style = Tabular)
                Spacer(Modifier.width(4.dp))
                Text("runs", color = Text2, fontSize = 11.5.sp, modifier = Modifier.padding(bottom = 3.dp))
            }
            Text(how, color = Text2, fontSize = 12.sp, maxLines = 1)
        }
        Text("$pct%", color = Text1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = Tabular)
    }
}

/**
 * Economy as a dial: a half-circle from 0 to the server's scale, the needle at the
 * player's figure and their face on the pivot. The band edges (5 / 7 / 9) are the same
 * ones PlayersController uses for its verdict word, so the colour under the needle and
 * the word on the chip always agree; the word itself is the server's.
 */
@Composable
private fun EconomyDial(v: CareerVisual, face: Face) {
    val max = if (v.max > 0f) v.max else 15f
    val verdict = v.caption?.substringAfterLast("— ", "")?.trim().orEmpty()
    val needle = remember(v) { Animatable(0f) }
    LaunchedEffect(v) { needle.animateTo((v.value / max).coerceIn(0f, 1f), tween(1100, easing = FastOutSlowInEasing)) }
    val bands = listOf(0f to WinInk, 5f to FourInk, 7f to SixInk, 9f to LossInk)
    val verdictInk = bands.last { v.value >= it.first }.second
    InsightCard {
        CardTitle("Economy", "runs an over")
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.BottomCenter) {
            androidx.compose.foundation.Canvas(Modifier.width(260.dp).height(150.dp)) {
                val stroke = 16.dp.toPx()
                val r = size.width / 2 - stroke
                val c = androidx.compose.ui.geometry.Offset(size.width / 2, size.height - 24.dp.toPx())
                val tl = androidx.compose.ui.geometry.Offset(c.x - r, c.y - r)
                val sz = androidx.compose.ui.geometry.Size(r * 2, r * 2)
                bands.forEachIndexed { i, (from, ink) ->
                    val to = bands.getOrNull(i + 1)?.first ?: max
                    val a0 = 180f + 180f * from / max
                    val sweep = 180f * (to - from) / max - 1.5f
                    drawArc(ink.copy(alpha = 0.9f), a0, sweep, false, tl, sz, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                }
                // Needle.
                val ang = Math.toRadians((180.0 + 180.0 * needle.value))
                val tip = androidx.compose.ui.geometry.Offset(
                    c.x + (r - stroke) * kotlin.math.cos(ang).toFloat(),
                    c.y + (r - stroke) * kotlin.math.sin(ang).toFloat(),
                )
                drawLine(Navy, c, tip, strokeWidth = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            Box(Modifier.padding(bottom = 2.dp)) { FaceBadge(face, size = 46.dp, best = false) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp)) {
            Text("0", color = Text3, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(fmt(max), color = Text3, fontSize = 11.sp)
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("%.2f".format(v.value), color = Text1, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
            if (verdict.isNotBlank()) {
                Spacer(Modifier.width(10.dp))
                Text(
                    verdict.replaceFirstChar { it.uppercase() },
                    color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(verdictInk).padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("Tight" to WinInk, "Steady" to FourInk, "Gettable" to SixInk, "Expensive" to LossInk).forEach { (w, ink) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(ink))
                    Spacer(Modifier.width(4.dp))
                    Text(w, color = Text3, fontSize = 10.5.sp)
                }
            }
        }
    }
}

/** Fielding: the player's face and the dismissals they made, by how — zeros stay quiet. */
@Composable
private fun FieldingCard(v: CareerVisual, face: Face) {
    val parts = v.segments
    val total = parts.sumOf { it.value.toInt() }
    InsightCard {
        CardTitle("In the field")
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FaceBadge(face, size = 58.dp, best = false)
            Spacer(Modifier.width(14.dp))
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$total", color = Text1, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
                    Spacer(Modifier.width(6.dp))
                    Text(if (total == 1) "dismissal" else "dismissals", color = Text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
                Text("made in the field", color = Text3, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            parts.forEach { seg ->
                val n = seg.value.toInt()
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (n > 0) FourInk.copy(alpha = 0.10f) else Track)
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("$n", color = if (n > 0) FourInk else Text3, fontSize = 22.sp, fontWeight = FontWeight.Bold, style = Tabular)
                    Text(seg.label, color = if (n > 0) Text1 else Text3, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

/**
 * The AI read, on the same dark card as the player card: their face, then each line
 * as its own numbered point. The source line stays — the reader is told these words
 * were written, not counted.
 */
@Composable
private fun AiReadCard(a: com.haraan.app.data.CareerAnalysis, face: Face, name: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .premiumCardShadow(radius = 22.dp, ambient = 18.dp, contact = 3.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(HeroTop, HeroBottom)))
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FaceBadge(face, size = 46.dp, best = false)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.title.ifBlank { "The read on your game" }, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Haraan AI on " + name.trim().split(" ").first().lowercase().replaceFirstChar { it.uppercase() },
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                )
            }
            Text(
                "AI", color = Navy, fontSize = 11.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Gold).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        a.lines.forEachIndexed { i, line ->
            if (i > 0) Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.07f)).padding(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(FourInk), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Text(line, color = Color.White.copy(alpha = 0.92f), fontSize = 13.5.sp, lineHeight = 19.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(a.source, color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp)
    }
}

/** First name, as a person is called on the field ("SAI KUMAR" → "Sai"). */
private fun firstName(name: String): String =
    name.trim().split(" ").firstOrNull { it.isNotBlank() }?.lowercase()?.replaceFirstChar { it.uppercase() } ?: name

private fun partnerFace(pt: com.haraan.app.data.Partner): Face =
    Face(mediaModel(pt.playerAvatar) ?: mediaModel(pt.avatar), pt.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?")

/**
 * Partnerships: the best stands as two faces joined by the runs they added — the player's
 * share in blue from their end, the partner's in grey from the other, extras in between —
 * then the partners they bat best with. Every partner is a real player with their own face.
 */
@Composable
private fun PartnershipsCard(book: com.haraan.app.data.PartnershipBook, face: Face, name: String) {
    val me = firstName(name)
    val grow = remember(book) { Animatable(0f) }
    LaunchedEffect(book) { grow.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    val top = book.best.maxOf { it.runs }.coerceAtLeast(1)
    InsightCard {
        CardTitle("Partnerships", "${book.stands} ${if (book.stands == 1) "stand" else "stands"}")
        Spacer(Modifier.height(4.dp))
        Text("${book.runs} runs added together in recent matches", color = Text2, fontSize = 12.5.sp, style = Tabular)
        Spacer(Modifier.height(16.dp))
        Text("BEST STANDS", color = Text3, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        book.best.forEachIndexed { i, st ->
            if (i > 0) Spacer(Modifier.height(14.dp))
            val pf = partnerFace(st.partner)
            val extras = (st.runs - st.mine - st.theirs).coerceAtLeast(0)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FaceBadge(face, size = if (i == 0) 44.dp else 38.dp, best = i == 0)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Text("${st.mine}", color = FourInk, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = Tabular)
                        Spacer(Modifier.weight(1f))
                        Text("${st.runs}", color = Text1, fontSize = if (i == 0) 20.sp else 17.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
                        Text(" (${st.balls})", color = Text3, fontSize = 11.5.sp, style = Tabular, modifier = Modifier.padding(bottom = 2.dp))
                        Spacer(Modifier.weight(1f))
                        Text("${st.theirs}", color = Text2, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = Tabular)
                    }
                    Spacer(Modifier.height(4.dp))
                    // The bar is as long as the stand, against the best one; the parts inside it are who made the runs.
                    val frac = (st.runs.toFloat() / top).coerceIn(0.12f, 1f) * grow.value
                    Box(Modifier.fillMaxWidth().height(10.dp), contentAlignment = Alignment.Center) {
                        Row(Modifier.fillMaxWidth(frac.coerceAtLeast(0.01f)).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(Track)) {
                            val total = (st.mine + extras + st.theirs).coerceAtLeast(1)
                            if (st.mine > 0) Box(Modifier.weight(st.mine.toFloat() / total).fillMaxHeight().background(FourInk))
                            if (extras > 0) Box(Modifier.weight(extras.toFloat() / total).fillMaxHeight().background(Color(0xFFD5DEEA)))
                            if (st.theirs > 0) Box(Modifier.weight(st.theirs.toFloat() / total).fillMaxHeight().background(Color(0xFF8FA3BF)))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Text(me, color = Text2, fontSize = 11.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        Text(st.date, color = Text3, fontSize = 10.5.sp, maxLines = 1)
                        Text(firstName(st.partner.name), color = Text2, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.width(8.dp))
                FaceBadge(pf, size = if (i == 0) 44.dp else 38.dp, best = false)
            }
        }
        if (book.partners.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Spacer(Modifier.height(14.dp))
            Text("BATS BEST WITH", color = Text3, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                book.partners.forEach { pt ->
                    Column(
                        Modifier.width(96.dp).clip(RoundedCornerShape(14.dp)).background(Track).padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        FaceBadge(partnerFace(pt.partner), size = 46.dp, best = false)
                        Spacer(Modifier.height(6.dp))
                        Text(firstName(pt.partner.name), color = Text1, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${pt.runs} runs", color = FourInk, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = Tabular)
                        Text("${pt.stands} ${if (pt.stands == 1) "stand" else "stands"}", color = Text3, fontSize = 10.5.sp, maxLines = 1)
                        Text("best ${pt.best}", color = Text3, fontSize = 10.5.sp, maxLines = 1, style = Tabular)
                    }
                }
            }
        }
    }
}

/** The sport's lead figures, big, in one row. */
@Composable
private fun HeadlineStrip(record: SportRecord) {
    InsightCard {
        CardTitle("${record.label} career", "${record.matches} ${if (record.matches == 1) "match" else "matches"}")
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            record.headline.take(3).forEach { f ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(f.value, color = if (f.value == "-") Text3 else Text1, fontSize = 24.sp, fontWeight = FontWeight.Bold, style = Tabular, maxLines = 1)
                    Text(f.label, color = Text2, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

/** Won / lost over the recent settled matches, plus the run of results oldest → newest. */
@Composable
private fun ResultsCard(results: List<Char>) {
    val wins = results.count { it == 'W' }
    val losses = results.count { it == 'L' }
    val ties = results.count { it == 'T' }
    val pct = if (results.isNotEmpty()) wins * 100 / results.size else 0
    InsightCard {
        CardTitle("Results", "last ${results.size}")
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$pct%", color = Text1, fontSize = 28.sp, fontWeight = FontWeight.Bold, style = Tabular)
            Spacer(Modifier.width(8.dp))
            Text(
                "won · $wins W, $losses L" + if (ties > 0) ", $ties T" else "",
                color = Text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 5.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            results.take(10).forEach { r ->
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(
                        when (r) { 'W' -> Win; 'L' -> Loss; else -> Text3 },
                    ),
                    Alignment.Center,
                ) { Text(r.toString(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Latest on the left, as on the Matches tab.", color = Text3, fontSize = 11.5.sp)
    }
}

/**
 * The last innings as columns, oldest left → latest right. Each bar is the runs scored,
 * and on top of it stands the player themself — their AI avatar (or photo) as a face
 * badge with the score on a pill under the chin, the way the cricket apps players
 * already know show a batter's knock. The best innings is lifted: bigger face, gold
 * ring, a BEST tag, and a line saying what it was.
 */
@Composable
private fun FormBars(title: String, block: FormBlock, face: Face, batting: Boolean = true) {
    val innings = block.innings.reversed() // server sends newest first
    val top = (innings.maxOfOrNull { it.leadValue ?: 0 } ?: 0).coerceAtLeast(if (batting) 10 else 2)
    val best = innings.maxOfOrNull { it.leadValue ?: 0 } ?: 0
    // The first of the best scores, so two equal tops don't both wear the crown.
    val bestIndex = innings.indexOfFirst { (it.leadValue ?: 0) == best && best > 0 }
    val grow = remember(block) { Animatable(0f) }
    val pop = remember(block) { Animatable(0f) }
    LaunchedEffect(block) {
        grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(block) {
        kotlinx.coroutines.delay(380)
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 380f))
    }
    InsightCard {
        CardTitle(title, "last ${innings.size} innings")
        innings.getOrNull(bestIndex)?.let { b ->
            Spacer(Modifier.height(6.dp))
            Text(
                "Best: ${b.headline} off ${b.support.trim('(', ')')} balls" + (b.date.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                color = Text2, fontSize = 12.5.sp, style = Tabular,
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().height(236.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            innings.forEachIndexed { i, inn ->
                val v = inn.leadValue ?: 0
                val isBest = i == bestIndex
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Box(
                        // Drawn 10dp lower than laid out, so the score pill sits on the bar's top edge.
                        Modifier.offset(y = 10.dp).graphicsLayer {
                            scaleX = pop.value; scaleY = pop.value
                            alpha = pop.value.coerceIn(0f, 1f)
                        },
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FaceBadge(face, size = if (isBest) 52.dp else 40.dp, best = isBest)
                            // The score pill tucks up under the chin of the badge.
                            Text(
                                inn.headline,
                                color = Color.White,
                                fontSize = if (isBest) 15.sp else 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                style = Tabular,
                                maxLines = 1,
                                modifier = Modifier
                                    .offset(y = (-8).dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isBest) Blue else Navy)
                                    .border(1.5.dp, Color.White, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        if (isBest) {
                            Text(
                                "BEST",
                                color = Navy, fontSize = 8.5.sp, fontWeight = FontWeight.Black, letterSpacing = 0.6.sp,
                                modifier = Modifier
                                    .offset(y = (-17).dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Gold)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    val frac = (v.toFloat() / top).coerceIn(0f, 1f) * grow.value
                    Box(
                        Modifier
                            .fillMaxWidth(0.62f)
                            .height((110 * frac).dp.coerceAtLeast(4.dp))
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(
                                if (isBest) {
                                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Blue, Navy))
                                } else {
                                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Blue.copy(alpha = 0.45f), Blue.copy(alpha = 0.18f)))
                                },
                            ),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            innings.forEach { inn ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (batting) inn.support else inn.headline,
                        color = Text2, fontSize = 10.5.sp, style = Tabular, maxLines = 1, overflow = TextOverflow.Clip, textAlign = TextAlign.Center,
                    )
                    Text(
                        // "Home vs Away" never fits a fifth of the card; the date does.
                        inn.date.ifBlank { inn.match },
                        color = Text3, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        TotalsStrip(block)
        Efficiency(block)
    }
}

/**
 * A bowler's last spells as tiles rather than bars: most spells take no wicket, and a
 * row of zero-height bars reads as a broken chart. Wickets big, the figures under them.
 */
@Composable
private fun SpellTiles(block: FormBlock, face: Face) {
    val spells = block.innings.reversed()
    val figs = spells.map { spellFigures(it.headline) }
    // Best = most wickets; on a tie (or a run of wicketless spells) the cheapest one.
    // Only spells with real figures can be best, and a single spell isn't "best" of anything.
    val bestIndex = if (spells.size < 2) -1 else figs.indices
        .filter { figs[it] != null && figs[it]!!.balls > 0 }
        .sortedWith(compareByDescending<Int> { figs[it]!!.wickets }.thenBy { figs[it]!!.runs * 6f / figs[it]!!.balls })
        .firstOrNull() ?: -1
    val pop = remember(block) { Animatable(0f) }
    LaunchedEffect(block) {
        kotlinx.coroutines.delay(200)
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 380f))
    }
    InsightCard {
        CardTitle("Bowling form", "last ${spells.size} ${if (spells.size == 1) "spell" else "spells"}")
        figs.getOrNull(bestIndex)?.let { f ->
            Spacer(Modifier.height(6.dp))
            Text(
                "Best: ${f.wickets}/${f.runs} in ${f.overs} overs" + (spells[bestIndex].date.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                color = Text2, fontSize = 12.5.sp, style = Tabular,
            )
        }
        Spacer(Modifier.height(22.dp))
        // Equal-height tiles: the best spell's bigger badge must not make its tile taller.
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            spells.forEachIndexed { i, sp ->
                val f = figs[i]
                val isBest = i == bestIndex
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isBest) androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Blue.copy(alpha = 0.16f), Blue.copy(alpha = 0.04f)))
                            else androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Track, Track)),
                        )
                        .padding(top = 14.dp, bottom = 12.dp, start = 4.dp, end = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Box(
                        Modifier.graphicsLayer {
                            scaleX = pop.value; scaleY = pop.value
                            alpha = pop.value.coerceIn(0f, 1f)
                        },
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FaceBadge(face, size = if (isBest) 52.dp else 44.dp, best = isBest)
                            // Wickets/runs, the way a spell is said aloud.
                            Text(
                                f?.let { "${it.wickets}/${it.runs}" } ?: sp.headline,
                                color = Color.White,
                                fontSize = if (isBest) 15.sp else 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                style = Tabular,
                                maxLines = 1,
                                modifier = Modifier
                                    .offset(y = (-8).dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isBest) Blue else Navy)
                                    .border(1.5.dp, Color.White, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        if (isBest) {
                            Text(
                                "BEST",
                                color = Navy, fontSize = 8.5.sp, fontWeight = FontWeight.Black, letterSpacing = 0.6.sp,
                                modifier = Modifier
                                    .offset(y = (-17).dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Gold)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(
                        f?.let { "${it.overs} ov" + if (it.maidens > 0) " · ${it.maidens} m" else "" } ?: "",
                        color = Text1, fontSize = 11.sp, fontWeight = FontWeight.Medium, style = Tabular, maxLines = 1,
                    )
                    Text(sp.date, color = Text3, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Wickets/runs in each spell, oldest on the left.", color = Text3, fontSize = 11.5.sp)
        TotalsStrip(block)
        Efficiency(block)
    }
}

/** A spell's figures, read back out of its "overs-maidens-runs-wickets" line. */
private class SpellFigures(val overs: String, val balls: Int, val maidens: Int, val runs: Int, val wickets: Int)

private fun spellFigures(line: String): SpellFigures? {
    val parts = line.split('-')
    if (parts.size != 4) return null
    val overs = parts[0]
    val o = overs.split('.')
    val balls = (o[0].toIntOrNull() ?: return null) * 6 + (o.getOrNull(1)?.toIntOrNull() ?: 0)
    return SpellFigures(
        overs = overs,
        balls = balls,
        maidens = parts[1].toIntOrNull() ?: return null,
        runs = parts[2].toIntOrNull() ?: return null,
        wickets = parts[3].toIntOrNull() ?: return null,
    )
}

@Composable
private fun TotalsStrip(block: FormBlock) {
    if (block.totals.isEmpty()) return
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Track).padding(vertical = 10.dp)) {
        block.totals.forEach { t ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t.value, color = if (t.value == "-") Text3 else Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = Tabular, maxLines = 1)
                Text(totalWord(t.label), color = Text2, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Efficiency(block: FormBlock) {
        block.efficiency.forEach { e ->
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(e.label, color = Text2, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(e.value, color = Text1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = Tabular)
            }
        }
}

/** Scorecard shorthand spelt out, so a first-time player can read the strip. */
private fun totalWord(label: String): String = when (label) {
    "R" -> "Runs"
    "Avg" -> "Average"
    "SR" -> "Strike rate"
    "NO" -> "Not outs"
    "W" -> "Wickets"
    "Eco" -> "Economy"
    else -> label
}

/** One ink per way of getting out, so the pips, tiles and ring all agree. */
private fun dismissalInk(label: String): Color = when (label.lowercase()) {
    "caught", "caught behind", "caught & bowled", "caught and bowled" -> Color(0xFF2F6FED)
    "bowled" -> Color(0xFFD64545)
    "lbw" -> Color(0xFFF2A516)
    "run out" -> Color(0xFF8B5CF6)
    "stumped" -> Color(0xFF14A38B)
    "hit wicket" -> Color(0xFFE76F51)
    else -> Color(0xFF9AAAC0)
}

/**
 * How the player got out. The face sits in a ring of every innings (green: still in at the end,
 * the other colours: how the wicket fell), next to the two counts; then a row of pips, one per
 * innings, and a tile per way of getting out with its share of the dismissals.
 */
@Composable
private fun DismissalCard(t: DismissalTally, face: Face) {
    val notOut = (t.innings - t.outs).coerceAtLeast(0)
    val kinds = t.kinds.sortedByDescending { it.count }
    val grow = remember(t) { Animatable(0f) }
    LaunchedEffect(t) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    InsightCard {
        CardTitle("How they got out", "last ${t.innings} innings")
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val stroke = 9.dp.toPx()
                    val inset = stroke / 2
                    val arc = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                    val tl = androidx.compose.ui.geometry.Offset(inset, inset)
                    drawArc(Track, 0f, 360f, false, tl, arc, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                    val total = t.innings.coerceAtLeast(1).toFloat()
                    val gap = if (t.innings > 1) 3f else 0f
                    var at = -90f
                    val parts = buildList {
                        if (notOut > 0) add(WinInk to notOut)
                        kinds.forEach { add(dismissalInk(it.label) to it.count) }
                    }
                    parts.forEach { (ink, n) ->
                        val sweep = 360f * n / total
                        drawArc(ink, at + gap / 2, ((sweep - gap) * grow.value).coerceAtLeast(0f), false, tl, arc,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Butt))
                        at += sweep
                    }
                }
                FaceBadge(face, size = 72.dp, best = false)
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$notOut", color = WinInk, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
                    Spacer(Modifier.width(6.dp))
                    Text("not out", color = Text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 5.dp))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${t.outs}", color = Text1, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
                    Spacer(Modifier.width(6.dp))
                    Text(if (t.outs == 1) "dismissal" else "dismissals", color = Text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 5.dp))
                }
                if (t.innings > 0) {
                    Text(
                        "Still there at the end in ${Math.round(notOut * 100f / t.innings)}% of innings",
                        color = Text3, fontSize = 11.5.sp, lineHeight = 15.sp,
                    )
                }
            }
        }
        // One pip per innings: the not-outs first, then each way they fell.
        if (t.innings in 1..30) {
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val pips = List(notOut) { WinInk } + kinds.flatMap { k -> List(k.count) { dismissalInk(k.label) } }
                pips.take(t.innings).forEach { ink ->
                    Box(Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(4.dp)).background(ink))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Each block is one innings", color = Text3, fontSize = 10.5.sp)
        }
        if (kinds.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.take(4).forEachIndexed { i, k ->
                    val ink = dismissalInk(k.label)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(ink.copy(alpha = 0.08f))
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.width(22.dp).height(4.dp).clip(RoundedCornerShape(999.dp)).background(ink))
                        Spacer(Modifier.height(8.dp))
                        Text("${k.count}", color = Text1, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
                        Text(k.label, color = Text1, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (t.outs > 0) Text("${Math.round(k.count * 100f / t.outs)}% of outs", color = Text3, fontSize = 10.5.sp, maxLines = 1, style = Tabular)
                        if (i == 0 && kinds.size > 1 && k.count > kinds[1].count) {
                            Spacer(Modifier.height(6.dp))
                            Text("MOST", color = ink, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("From the scorer's record of each wicket.", color = Text3, fontSize = 11.sp)
    }
}

/** A server-chosen picture of a group's figures: a split bar, or one value on a scale. */
@Composable
private fun VisualCard(v: CareerVisual, group: CareerGroup? = null) {
    InsightCard {
        CardTitle(v.title, group?.title?.takeIf { it != v.title })
        Spacer(Modifier.height(14.dp))
        when (v.kind) {
            "meter" -> Meter(v)
            else -> Split(v)
        }
        v.caption?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = Text2, fontSize = 12.5.sp)
        }
    }
}

@Composable
private fun Split(v: CareerVisual) {
    val parts = v.segments.filter { it.value > 0f }
    val total = parts.sumOf { it.value.toDouble() }.toFloat()
    if (total <= 0f) { Text("Nothing to split yet.", color = Text3, fontSize = 13.sp); return }
    Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(999.dp))) {
        parts.forEach { s ->
            val ink = SplitInks[v.segments.indexOf(s) % SplitInks.size]
            Box(Modifier.weight(s.value / total).fillMaxHeight().background(ink))
        }
    }
    Spacer(Modifier.height(12.dp))
    v.segments.forEachIndexed { i, s ->
        if (i > 0) Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(SplitInks[i % SplitInks.size]))
            Spacer(Modifier.width(8.dp))
            Text(s.label, color = Text1, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(
                fmt(s.value) + "  ·  " + (s.value * 100 / total).toInt() + "%",
                color = Text2, fontSize = 13.sp, style = Tabular,
            )
        }
    }
}

@Composable
private fun Meter(v: CareerVisual) {
    val max = if (v.max > 0f) v.max else 1f
    val frac = (v.value / max).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(fmt(v.value), color = Text1, fontSize = 26.sp, fontWeight = FontWeight.Bold, style = Tabular)
        Spacer(Modifier.width(6.dp))
    }
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(999.dp)).background(Track)) {
        Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(Blue))
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth()) {
        Text("0", color = Text3, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(fmt(max), color = Text3, fontSize = 11.sp)
    }
}

private fun fmt(f: Float): String = if (f == f.toInt().toFloat()) f.toInt().toString() else "%.2f".format(f)

@Composable
private fun QuietLine(text: String) {
    Text(text, color = Text2, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), textAlign = TextAlign.Center)
}

@Composable
private fun InsightEmpty(title: String, sub: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Track.copy(alpha = 0.6f))
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(sub, color = Text2, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}
