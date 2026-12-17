package com.haraan.app.ui.tournaments

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.BoardTeam
import com.haraan.app.data.NextRound
import com.haraan.app.data.PlayerLite
import com.haraan.app.data.StatLeader
import com.haraan.app.data.PlayerRepository
import com.haraan.app.data.PointsRow
import com.haraan.app.data.SavedTeam
import com.haraan.app.data.SavedTeamRepository
import com.haraan.app.data.SquadMember
import com.haraan.app.data.TokenStore
import com.haraan.app.data.TournamentBoard
import com.haraan.app.data.TournamentFixture
import com.haraan.app.data.TournamentTeamEntry
import com.haraan.app.ui.Feel
import com.haraan.app.ui.matches.create.teamEmblems
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import kotlinx.coroutines.delay

private val Surface = HaraanColors.Surface
private val Blue = HaraanColors.EventsBlue
private val BlueTint = HaraanColors.AccentTint
private val Text1 = HaraanColors.TextPrimary
private val Text2 = HaraanColors.TextSecondary
private val Text3 = HaraanColors.TextMuted
private val Stroke = HaraanColors.BorderLight
private val Hair = Color(0xFFEEF1F5)
private val Red = Color(0xFFDC2626)
private val Gold = Color(0xFFB7791F)

// ── Pieces shared by the tabs ───────────────────────────────────────────────────

/** A team's crest: the built-in emblem it was given, else its initials in a plain circle. */
@Composable
internal fun TeamCrest(emblem: String?, short: String, size: Dp = 28.dp) {
    val res = teamEmblems.firstOrNull { it.key == emblem }?.resId
    Box(
        Modifier.size(size).clip(CircleShape).background(if (res != null) Color.White else Color(0xFFE8EDF4))
            .border(1.dp, Hair, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (res != null) {
            Image(painterResource(res), null, Modifier.size(size))
        } else {
            Text(short.take(3), color = Text2, fontSize = (size.value * 0.34f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CardBox(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(16.dp)),
    ) { content() }
}

@Composable
private fun PrimaryButton(label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (enabled) Blue else Blue.copy(alpha = 0.4f))
            .pressable(enabled = enabled, haptic = Feel.SELECT, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun OutlineButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, Blue.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .pressable(haptic = Feel.SELECT, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Add, null, tint = Blue, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Blue, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EmptyNote(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, color = Text2, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
    }
}

// ── Matches ─────────────────────────────────────────────────────────────────────

@Composable
internal fun MatchesTab(
    board: TournamentBoard,
    busy: Boolean,
    onGenerate: () -> Unit,
    onNextRound: () -> Unit,
    onAddGame: () -> Unit,
    onStart: (TournamentFixture) -> Unit,
    onRemove: (TournamentFixture) -> Unit,
    onOpen: (TournamentFixture) -> Unit,
) {
    if (!board.supportsFixtures) {
        EmptyNote("No fixtures here yet", board.fixturesNote ?: "Fixtures aren't available for this tournament.")
        return
    }
    if (board.fixtures.isEmpty()) {
        if (board.canManage) {
            EmptyNote(
                "Draw up the fixtures",
                if (board.teams.size < 2) "Add at least two teams in the Teams tab, then draw the fixtures here."
                else "Every game is made at once from the ${board.teams.size} teams entered. Each one starts like any match: toss, then score.",
            )
            if (board.teams.size >= 2) {
                PrimaryButton(if (busy) "Drawing…" else "Draw fixtures", enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = onGenerate)
                Spacer(Modifier.height(10.dp))
                OutlineButton("Add a game by hand", Modifier.fillMaxWidth(), onAddGame)
            }
        } else {
            EmptyNote("No fixtures yet", "The host hasn't drawn up the games. They'll appear here.")
        }
        return
    }

    board.champion?.let { ChampionCard(it) ; Spacer(Modifier.height(12.dp)) }
    board.nextRound?.let { NextRoundCard(it, busy, onNextRound); Spacer(Modifier.height(12.dp)) }
    board.nextRoundNote?.let {
        Text(it, color = Text2, fontSize = 13.5.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(12.dp))
    }
    if (board.canManage) {
        OutlineButton("Add a game", Modifier.fillMaxWidth(), onAddGame)
        Spacer(Modifier.height(12.dp))
    }
    // Live first, then what's next, then results.
    val order = mapOf("live" to 0, "scheduled" to 1)
    board.fixtures.sortedBy { order[it.state] ?: 2 }.forEach { f ->
        FixtureCard(f, board.canManage, onStart = { onStart(f) }, onRemove = { onRemove(f) }, onOpen = { onOpen(f) })
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun FixtureCard(f: TournamentFixture, host: Boolean, onStart: () -> Unit, onRemove: () -> Unit, onOpen: () -> Unit) {
    val decided = f.state == "won"
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(16.dp))
            .pressable(haptic = Feel.SELECT, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                f.label + (if (f.venue.isNotBlank()) " · ${f.venue}" else ""),
                color = Text3, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (f.state == "live") {
                Text("LIVE", color = Red, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        listOf(f.home, f.away).forEach { side ->
            val lost = decided && f.winnerTeamId != null && side.teamId != f.winnerTeamId
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TeamCrest(side.emblem, side.short, 26.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    side.name, color = if (lost) Text2 else Text1, fontSize = 15.sp,
                    fontWeight = if (lost) FontWeight.Medium else FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                side.score?.let {
                    Text(it, color = if (lost) Text2 else Text1, fontSize = 15.sp, fontWeight = if (lost) FontWeight.Medium else FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        when (f.state) {
            "scheduled" -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Yet to start", color = Text2, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                if (host) {
                    Text(
                        "Remove", color = Text2, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable(onClick = onRemove).padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(Blue)
                            .pressable(haptic = Feel.SELECT, onClick = onStart).padding(horizontal = 16.dp, vertical = 8.dp),
                    ) { Text("Start", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
            }
            "live" -> Text("In progress", color = Red, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            "no_result" -> Text("No result", color = Text2, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            else -> Text(f.status, color = Blue, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The winner, said plainly: crest, name, one line under it. */
@Composable
private fun ChampionCard(team: BoardTeam) {
    CardBox {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            TeamCrest(team.emblem, team.short, 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("CHAMPIONS", color = Gold, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
                Spacer(Modifier.height(2.dp))
                Text(team.name, color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Host only: the knockout round that can be drawn now, its pairings shown before the tap. */
@Composable
private fun NextRoundCard(next: NextRound, busy: Boolean, onDraw: () -> Unit) {
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(next.title, color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            next.pairs.forEach { (a, b) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    TeamCrest(a.emblem, a.short, 22.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(a.name, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("v", color = Text3, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp))
                    Text(b.name, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    TeamCrest(b.emblem, b.short, 22.dp)
                }
            }
            next.bye?.let {
                Spacer(Modifier.height(4.dp))
                Text("${it.name} goes straight through.", color = Text2, fontSize = 13.sp)
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(if (busy) "Drawing…" else next.title, enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = onDraw)
        }
    }
}

// ── Stats ───────────────────────────────────────────────────────────────────────

@Composable
internal fun StatsTab(board: TournamentBoard) {
    val st = board.stats
    if (st.isEmpty) {
        EmptyNote("No stats yet", "The leaders show here once games are scored ball by ball.")
        return
    }
    LeaderList("Most runs", "R", st.runs)
    LeaderList("Most wickets", "W", st.wickets)
    LeaderList("Most sixes", "6s", st.sixes)
}

@Composable
private fun LeaderList(title: String, unit: String, rows: List<StatLeader>) {
    if (rows.isEmpty()) return
    Text(title, color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    CardBox {
        rows.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", color = Text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(20.dp))
                TeamCrest(r.emblem, r.team, 26.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name, color = Text1, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${r.team} · ${r.detail}", color = Text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Text("${r.value}", color = Text1, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(" $unit", color = Text3, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            if (i < rows.lastIndex) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Hair))
        }
    }
    Spacer(Modifier.height(18.dp))
}

// ── Points table ────────────────────────────────────────────────────────────────

@Composable
internal fun PointsTableTab(board: TournamentBoard) {
    if (board.table.isEmpty()) {
        EmptyNote("No table yet", "Teams appear here once they're entered, and the table fills in as league games finish.")
        return
    }
    CardBox {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("TEAM", color = Text3, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, modifier = Modifier.weight(1f))
            listOf("P", "W", "L", "NR", "PTS").forEach { TableHead(it, 30.dp) }
            TableHead("NRR", 58.dp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
        board.table.forEachIndexed { i, r ->
            PointsLine(r)
            if (i < board.table.lastIndex) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Hair))
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(
        "Two points for a win, one for a tie or no result. Level teams are split by net run rate.",
        color = Text3, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun TableHead(text: String, width: Dp) {
    Text(text, color = Text3, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(width))
}

@Composable
private fun PointsLine(r: PointsRow) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${r.position}", color = Text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(18.dp))
        TeamCrest(r.emblem, r.short, 24.dp)
        Spacer(Modifier.width(8.dp))
        Text(r.name, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        listOf(r.played, r.won, r.lost, r.noResult).forEach {
            Text("$it", color = Text1, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.width(30.dp))
        }
        Text("${r.points}", color = Text1, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(30.dp))
        Text(r.nrr, color = Text2, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.width(58.dp))
    }
}

// ── Teams ───────────────────────────────────────────────────────────────────────

@Composable
internal fun TeamsTab(board: TournamentBoard, onAddTeam: () -> Unit, onRemove: (TournamentTeamEntry) -> Unit) {
    if (board.canManage) {
        OutlineButton("Add a team", Modifier.fillMaxWidth(), onAddTeam)
        Spacer(Modifier.height(12.dp))
    }
    if (board.teams.isEmpty()) {
        EmptyNote(
            "No teams yet",
            if (board.canManage) "Add each team with its squad. A saved team from Create Match loads in one tap."
            else "The host hasn't entered the teams yet.",
        )
        return
    }
    CardBox {
        board.teams.forEachIndexed { i, t ->
            TeamLine(t, board.canManage, onRemove = { onRemove(t) })
            if (i < board.teams.lastIndex) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Hair))
        }
    }
}

@Composable
private fun TeamLine(t: TournamentTeamEntry, host: Boolean, onRemove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().pressable(haptic = Feel.SELECT) { open = !open }.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamCrest(t.emblem, t.short, 34.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.name, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val captain = t.members.firstOrNull { it.isCaptain }?.name
                val playing = t.members.count { !it.isBench }
                Text(
                    listOfNotNull("$playing ${if (playing == 1) "player" else "players"}", captain?.let { "Captain $it" }).joinToString(" · "),
                    color = Text2, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (host) {
                Text(
                    "Remove", color = Text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable(onClick = onRemove).padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
        if (open && t.members.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            t.members.forEach { m ->
                Row(Modifier.padding(start = 46.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(m.name, color = Text1, fontSize = 14.sp, modifier = Modifier.weight(1f, fill = false))
                    val tag = when { m.isCaptain -> " (C)"; m.isViceCaptain -> " (VC)"; m.isBench -> " · bench"; else -> "" }
                    if (tag.isNotEmpty()) Text(tag, color = Text3, fontSize = 13.sp)
                }
            }
        }
    }
}

// ── Host sheets ─────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddTeamSheet(
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, emblem: String?, members: List<SquadMember>) -> Unit,
) {
    val context = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var emblem by remember { mutableStateOf<String?>(teamEmblems.first().key) }
    val members = remember { mutableStateListOf<SquadMember>() }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlayerLite>>(emptyList()) }
    var saved by remember { mutableStateOf<List<SavedTeam>>(emptyList()) }

    // Saved teams: the host's own until they type a name, then every team with it in its name.
    LaunchedEffect(name) {
        delay(300)
        val token = TokenStore.getSignedInToken(context) ?: return@LaunchedEffect
        saved = SavedTeamRepository().search(token, if (name.trim().length >= 2) name.trim() else "", "cricket")?.teams.orEmpty().take(6)
    }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
        delay(300)
        val token = TokenStore.getSignedInToken(context) ?: return@LaunchedEffect
        results = runCatching { PlayerRepository().search(token, query.trim(), includeSelf = true) }.getOrDefault(emptyList()).take(6)
    }

    fun add(m: SquadMember) {
        if (members.none { (m.id.isNotBlank() && it.id == m.id) || it.name.equals(m.name, ignoreCase = true) }) {
            members.add(if (members.isEmpty()) m.copy(isCaptain = true) else m)
        }
        query = ""
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                .padding(horizontal = 20.dp).padding(bottom = 20.dp),
        ) {
            Text("Add a team", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                label = { Text("Team name") }, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blue, focusedLabelColor = Blue),
            )

            if (saved.isNotEmpty() && members.isEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(if (name.trim().length >= 2) "Saved teams" else "Your saved teams", color = Text3, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                saved.forEach { st ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pressable(haptic = Feel.SELECT) {
                            name = st.name
                            emblem = teamEmblems.getOrNull(st.emblem)?.key ?: emblem
                            members.clear()
                            members.addAll(st.members)
                        }.padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TeamCrest(teamEmblems.getOrNull(st.emblem)?.key, st.name.take(2).uppercase(), 30.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(st.name, color = Text1, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            Text("${st.members.size} players" + (st.madeBy?.let { " · by $it" } ?: ""), color = Text2, fontSize = 12.5.sp)
                        }
                        Text("Load", color = Blue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("Crest", color = Text3, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                teamEmblems.forEach { e ->
                    Box(
                        Modifier.size(46.dp).clip(CircleShape)
                            .border(if (emblem == e.key) 2.dp else 1.dp, if (emblem == e.key) Blue else Hair, CircleShape)
                            .pressable(haptic = Feel.SELECT) { emblem = e.key },
                        contentAlignment = Alignment.Center,
                    ) { Image(painterResource(e.resId), null, Modifier.size(40.dp)) }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text("Squad · ${members.size}", color = Text3, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(40) }, singleLine = true,
                label = { Text("Find a player by name or @username") }, modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blue, focusedLabelColor = Blue),
            )
            results.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pressable(haptic = Feel.SELECT) {
                        add(SquadMember(id = p.playerId, name = p.name, avatar = p.avatar.orEmpty(), username = p.username))
                    }.padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = Text1, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(listOfNotNull(p.username?.let { "@$it" }, p.district).joinToString(" · "), color = Text2, fontSize = 12.5.sp)
                    }
                    Text("Add", color = Blue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (query.trim().length >= 2) {
                Text(
                    "Add \"${query.trim()}\" as a guest", color = Blue, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .pressable { add(SquadMember(id = "", name = query.trim(), isGuest = true)) }.padding(vertical = 10.dp),
                )
            }

            members.forEachIndexed { i, m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", color = Text3, fontSize = 13.sp, modifier = Modifier.width(24.dp))
                    Text(m.name + if (m.id.isBlank()) " · guest" else "", color = Text1, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    // Tap to cycle: player → captain → vice-captain → player.
                    val role = when { m.isCaptain -> "C"; m.isViceCaptain -> "VC"; else -> "–" }
                    Box(
                        Modifier.size(width = 40.dp, height = 30.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (role != "–") BlueTint else Color.Transparent)
                            .border(1.dp, if (role != "–") Blue.copy(alpha = 0.4f) else Hair, RoundedCornerShape(8.dp))
                            .pressable(haptic = Feel.SELECT) {
                                val next = when (role) { "–" -> "C"; "C" -> "VC"; else -> "–" }
                                for (j in members.indices) {
                                    val o = members[j]
                                    members[j] = when {
                                        j == i -> o.copy(isCaptain = next == "C", isViceCaptain = next == "VC")
                                        next == "C" && o.isCaptain -> o.copy(isCaptain = false)
                                        next == "VC" && o.isViceCaptain -> o.copy(isViceCaptain = false)
                                        else -> o
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text(role, color = if (role != "–") Blue else Text3, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(30.dp).clip(CircleShape).pressable { members.removeAt(i) }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, "Remove ${m.name}", tint = Text3, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            val playing = members.count { !it.isBench }
            PrimaryButton(
                when {
                    busy -> "Adding…"
                    name.trim().length < 2 -> "Name the team"
                    playing < 2 -> "Add at least two players"
                    else -> "Add team · $playing players"
                },
                enabled = !busy && name.trim().length >= 2 && playing >= 2,
                modifier = Modifier.fillMaxWidth(),
            ) { onSave(name.trim(), emblem, members.toList()) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddGameSheet(board: TournamentBoard, busy: Boolean, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var home by remember { mutableStateOf<String?>(null) }
    var away by remember { mutableStateOf<String?>(null) }
    var stage by remember { mutableStateOf(if (board.hasTable) "league" else "semi_final") }

    @Composable
    fun TeamPicker(title: String, picked: String?, other: String?, onPick: (String) -> Unit) {
        Text(title, color = Text3, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
            board.teams.filter { it.id != other }.forEach { t ->
                val on = picked == t.id
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) BlueTint else Color.Transparent)
                        .border(1.dp, if (on) Blue.copy(alpha = 0.45f) else Hair, RoundedCornerShape(10.dp))
                        .pressable(haptic = Feel.SELECT) { onPick(t.id) }.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TeamCrest(t.emblem, t.short, 24.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(t.name, color = if (on) Blue else Text1, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Text("Add a game", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Text("Stage", color = Text3, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                board.stages.filter { (k, _) -> board.hasTable || k != "league" }.forEach { (key, label) ->
                    val on = stage == key
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(if (on) Blue else Color.Transparent)
                            .border(1.dp, if (on) Blue else Stroke, RoundedCornerShape(999.dp))
                            .pressable(haptic = Feel.SELECT) { stage = key }.padding(horizontal = 14.dp, vertical = 8.dp),
                    ) { Text(label, color = if (on) Color.White else Text1, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
            Spacer(Modifier.height(16.dp))
            TeamPicker("First team", home, away) { home = it }
            Spacer(Modifier.height(14.dp))
            TeamPicker("Second team", away, home) { away = it }
            Spacer(Modifier.height(18.dp))
            PrimaryButton(
                if (busy) "Adding…" else "Add game", enabled = !busy && home != null && away != null,
                modifier = Modifier.fillMaxWidth(),
            ) { onSave(home!!, away!!, stage) }
        }
    }
}

@Composable
internal fun ConfirmRemove(title: String, body: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(body, color = Text2) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text("Remove", color = Red, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep", color = Text1) } },
    )
}
