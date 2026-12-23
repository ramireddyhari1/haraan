package com.haraan.app.ui.matches.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.FormBlock
import com.haraan.app.data.FormInnings
import com.haraan.app.data.PlayerForm
import com.haraan.app.data.PlayerRepository
import com.haraan.app.data.SquadMember
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.membership.memberTierOf
import com.haraan.app.ui.pressable

// ─────────────────────────────────────────────────────────────────────────────
//  PLAYER FORM
//
//  Pick a side, pick a player, and read their last five innings: who against, when, how
//  many. A plain list: the figure is the point, so nothing is drawn under it. Every figure is replayed from the ball log of the match named beside it.
//
//  Spin versus pace and batting position are absent because the scorer records neither.
// ─────────────────────────────────────────────────────────────────────────────

private val FormInk = Color(0xFF0B1B33)
private val FormNote = Color(0xFF475569)
private val FormHair = Color(0xFFE8ECF2)

/** "Lions vs Tigers" read from the Lions' side is "vs Tigers". Unknown sides keep the whole fixture. */
internal fun opponentOf(match: String, team: String): String {
    val sides = match.split(" vs ")
    val own = team.trim()
    if (sides.size != 2 || own.isEmpty()) return match
    val (home, away) = sides.map { it.trim() }
    return when {
        home.equals(own, ignoreCase = true) && away.isNotEmpty() -> "vs $away"
        away.equals(own, ignoreCase = true) && home.isNotEmpty() -> "vs $home"
        else -> match
    }
}

/** The server's "21/12/26" as "21 Dec 2026"; anything else is shown as it came. */
internal fun formDate(raw: String): String {
    val p = raw.split("/").map { it.toIntOrNull() ?: return raw }
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    if (p.size != 3 || p[1] !in 1..12) return raw
    return "${p[0]} ${months[p[1] - 1]} ${2000 + p[2]}"
}

/** An innings as its big figure and the small one beside it: "20*" / "12 balls", "2/38" / "4.0 overs". */
internal fun formFigures(line: FormInnings, bowling: Boolean): Pair<String, String> {
    if (bowling) {
        val p = line.headline.split("-") // overs-maidens-runs-wickets
        return if (p.size == 4) "${p[3]}/${p[2]}" to "${p[0]} overs" else line.headline to ""
    }
    val balls = line.support.trim('(', ')')
    return line.headline to if (balls.isEmpty()) "" else if (balls == "1") "1 ball" else "$balls balls"
}

/** The totals in reading order, named in full. */
internal fun formStats(block: FormBlock, bowling: Boolean): List<Pair<String, String>> {
    val names = if (bowling) listOf("W" to "Wickets", "R" to "Runs given", "Eco" to "Economy", "SR" to "Balls/wkt")
    else listOf("R" to "Runs", "Avg" to "Average", "SR" to "Strike rate", "NO" to "Not outs")
    return names.mapNotNull { (key, name) ->
        block.totals.firstOrNull { it.label == key }?.let { name to if (it.value == "-") "–" else it.value }
    }
}

@Composable
internal fun PlayerFormSection(matchId: String, state: MatchUiState) {
    // Only a registered player has a form line: a guest has no id to look up.
    val sides = remember(state.homeSquad, state.awaySquad) {
        listOf(1 to state.homeSquad, 2 to state.awaySquad)
            .map { (team, squad) -> team to squad.filter { it.id.isNotBlank() && !it.id.equals("null", true) } }
            .filter { it.second.isNotEmpty() }
    }
    if (sides.isEmpty()) return
    var side by rememberSaveable("form-side-$matchId") { mutableIntStateOf(0) }
    var mode by rememberSaveable("form-mode-$matchId") { mutableIntStateOf(0) }
    var pickedId by rememberSaveable("form-player-$matchId") { mutableStateOf("") }
    val (team, squad) = sides.getOrNull(side) ?: sides.first()
    val player = squad.firstOrNull { it.id == pickedId } ?: squad.first()

    // Kept per player, so one player's figures can never sit under another's name.
    val forms = remember(matchId) { mutableStateMapOf<String, PlayerForm>() }
    var failedId by remember(matchId) { mutableStateOf<String?>(null) }
    var attempt by remember(matchId) { mutableIntStateOf(0) }
    LaunchedEffect(player.id, attempt) {
        if (forms.containsKey(player.id)) return@LaunchedEffect
        failedId = null
        val got = PlayerRepository().fetchForm(player.id)
        if (got != null) forms[player.id] = got else failedId = player.id
    }

    SectionHead("Player form")
    if (sides.size > 1) {
        PillToggle(sides.map { sideName(it.first, state) }, side) { side = it }
        Spacer(Modifier.height(12.dp))
    }
    BoardCard {
        val tint = sideColour(team, state)
        PlayerRail(squad, player, tint) { pickedId = it.id }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(FormHair))
        Spacer(Modifier.height(14.dp))
        PlayerHeader(player, forms[player.id], mode) { mode = it }
        Spacer(Modifier.height(14.dp))
        FormBody(
            player, forms[player.id], bowling = mode == 1, failed = failedId == player.id,
            team = sideName(team, state), tint = tint,
        ) { attempt++ }
    }
}

/** Swiping the faces past their end stops there, instead of turning the page to the next tab. */
private val KeepSwipe = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = Offset(available.x, 0f)
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(available.x, 0f)
}

/** The side's players, face first. The one being read is ringed in the side's colour. */
@Composable
private fun PlayerRail(squad: List<SquadMember>, selected: SquadMember, tint: Color, onPick: (SquadMember) -> Unit) {
    val nameSize = with(LocalDensity.current) { 12.5.dp.toSp() }
    val badges = squad.any { memberTierOf(it.name).isMember }
    Row(
        Modifier.fillMaxWidth().nestedScroll(KeepSwipe).horizontalScroll(rememberScrollState())
            // A member's gold frame is drawn outside the face: room for it inside the scroll.
            .padding(horizontal = if (badges) 8.dp else 0.dp, vertical = if (badges) 4.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), // the next face peeks in: there are more
    ) {
        squad.forEach { member ->
            val on = member.id == selected.id
            // A member's face already wears a frame, so theirs is marked under the name instead of ringed.
            val framed = memberTierOf(member.name).isMember
            Column(
                Modifier.width(66.dp).pressable { onPick(member) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(62.dp).border(2.5.dp, if (on && !framed) tint else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { PlayerDot(member.name, faceOf(member.name, squad), tint, size = 52.dp) }
                Spacer(Modifier.height(if (badges) 11.dp else 6.dp))
                Text(
                    member.name.trim().split(" ").first(),
                    color = if (on) FormInk else FormNote,
                    fontSize = nameSize,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (badges) {
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.width(26.dp).height(2.5.dp).background(if (on && framed) tint else Color.Transparent, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun PlayerHeader(player: SquadMember, form: PlayerForm?, mode: Int, onMode: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                player.name, color = FormInk, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val style = if (mode == 0) form?.battingStyle else form?.bowlingStyle
            if (!style.isNullOrBlank() && style != "null") {
                Text(style, color = FormNote, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(172.dp)) { PillToggle(listOf("Batting", "Bowling"), mode, onMode) }
    }
}

@Composable
private fun FormBody(
    player: SquadMember, form: PlayerForm?, bowling: Boolean, failed: Boolean,
    team: String, tint: Color, onRetry: () -> Unit,
) {
    val block = if (bowling) form?.bowling else form?.batting
    val first = player.name.trim().split(" ").first()
    when {
        form == null && failed -> Text(
            "Couldn't load $first's form. Tap to try again.",
            color = FormInk, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onRetry).padding(vertical = 14.dp),
        )
        form == null -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = tint, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        }
        block == null || block.innings.isEmpty() -> Text(
            if (bowling) "$first hasn't bowled in a scored match yet." else "$first hasn't batted in a scored match yet.",
            color = FormNote, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp),
        )
        else -> Column {
            StatRow(formStats(block, bowling))
            Spacer(Modifier.height(18.dp))
            val n = block.innings.size
            val what = if (bowling) (if (n == 1) "spell" else "spells") else "innings"
            Text(
                if (n == 1) "Last $what" else "Last $n $what",
                color = FormInk, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            key(player.id, bowling) {
                block.innings.forEachIndexed { i, line ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(FormHair))
                    InningsRow(line, bowling, team)
                }
            }
            if (block.efficiency.isNotEmpty()) {
                block.efficiency.forEach { ShareRow(it.label, it.value) }
            }
        }
    }
}

/** Up to four figures across the card, each over its own full name. Sized in dp to hold one line. */
@Composable
internal fun StatRow(stats: List<Pair<String, String>>) {
    val density = LocalDensity.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        stats.forEach { (name, value) ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(
                    value, color = FormInk, fontSize = with(density) { 19.dp.toSp() }, fontWeight = FontWeight.Black,
                    maxLines = 1, softWrap = false, style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    name, color = FormNote, fontSize = with(density) { 12.dp.toSp() }, fontWeight = FontWeight.Medium,
                    maxLines = 1, softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun InningsRow(line: FormInnings, bowling: Boolean, team: String) {
    val (figure, beside) = formFigures(line, bowling)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    opponentOf(line.match, team), color = FormInk, fontSize = 14.sp, lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(formDate(line.date), color = FormNote, fontSize = 12.5.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    figure, color = FormInk, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                if (beside.isNotEmpty()) Text(beside, color = FormNote, fontSize = 12.5.sp, maxLines = 1)
            }
        }
    }
}

/** A measured percentage, as a line of the list. */
@Composable
private fun ShareRow(label: String, value: String) {
    val pct = Math.round(value.removeSuffix("%").toFloatOrNull() ?: return)
    Box(Modifier.fillMaxWidth().height(1.dp).background(FormHair))
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = FormInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text("$pct%", color = FormInk, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}
