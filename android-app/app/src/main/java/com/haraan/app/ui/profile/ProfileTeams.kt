package com.haraan.app.ui.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.haraan.app.data.PlayerRepository
import com.haraan.app.data.SaveTeamResult
import com.haraan.app.data.SavedTeam
import com.haraan.app.data.SavedTeamRepository
import com.haraan.app.data.SquadMember
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.Feel
import com.haraan.app.ui.matches.create.SportSpec
import com.haraan.app.ui.matches.create.TeamBlock
import com.haraan.app.ui.matches.create.teamEmblems
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import kotlinx.coroutines.launch

// The profile's Teams tab: the player's saved teams (the ones Create Match loads), and the
// editor that makes a new one or changes one they made.

private val TText1 = HaraanColors.TextPrimary
private val TText2 = HaraanColors.TextSecondary
private val TText3 = HaraanColors.TextMuted
private val TBlue = HaraanColors.EventsBlue
private val TRule = HaraanColors.BorderLight

/** Starters a saved team can hold; with the bench of 5 this is the server's default cap of 30. */
private const val MAX_STARTERS = 25

/** What the editor is open on: null = a new team. */
internal class TeamEditorTarget(val team: SavedTeam?)

private fun sportName(key: String): String =
    SportSpec.supported.firstOrNull { it.key == key.lowercase() }?.displayName
        ?: key.replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
internal fun ProfileTeamsContent(
    teams: List<SavedTeam>,
    onNew: () -> Unit,
    onOpen: (SavedTeam) -> Unit,
) {
    val mine = teams.filter { it.isMine }
    val playsIn = teams.filterNot { it.isMine }
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("My teams", color = TText1, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Row(
                Modifier
                    .pressable(haptic = Feel.SELECT) { onNew() }
                    .clip(RoundedCornerShape(10.dp))
                    .background(TBlue)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("New team", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (mine.isEmpty()) {
            Text(
                "No saved teams yet. Save a team once, then load its name and players in one tap when you create a match.",
                color = TText2, fontSize = 13.5.sp, lineHeight = 19.sp,
            )
        } else {
            TeamList(mine, action = "Edit", onOpen = onOpen)
        }
        if (playsIn.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text("Teams you're in", color = TText1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text("Made by other players. Save a copy to change it.", color = TText2, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            TeamList(playsIn, action = "Copy", onOpen = onOpen)
        }
    }
}

@Composable
private fun TeamList(teams: List<SavedTeam>, action: String, onOpen: (SavedTeam) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(1.dp, TRule, RoundedCornerShape(16.dp)),
    ) {
        teams.forEachIndexed { i, team ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(TRule))
            val starters = team.members.filterNot { it.isBench }
            val bench = team.members.size - starters.size
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressable(haptic = Feel.SELECT) { onOpen(team) }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painterResource((teamEmblems.getOrNull(team.emblem) ?: teamEmblems.first()).resId), null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        team.name, color = TText1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        listOfNotNull(
                            sportName(team.sport),
                            if (starters.size == 1) "1 player" else "${starters.size} players",
                            if (bench > 0) "$bench bench" else null,
                            team.madeBy?.takeIf { !team.isMine }?.let { "by $it" },
                        ).joinToString(" · "),
                        color = TText2, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        starters.joinToString(", ") { m ->
                            m.name.substringBefore(' ') + if (m.isCaptain) " (C)" else if (m.isViceCaptain) " (VC)" else ""
                        },
                        color = TText3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(action, color = TBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Full-screen editor for one saved team, built from the same team block as Create Match.
 * [team] null makes a new one; somebody else's team is saved as the player's own copy,
 * because only its maker can change the original.
 */
@Composable
internal fun SavedTeamEditor(
    team: SavedTeam?,
    defaultSport: String?,
    onDismiss: () -> Unit,
    onSaved: (SavedTeam) -> Unit,
    onDeleted: (Long) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { SavedTeamRepository() }
    val players = remember { PlayerRepository() }
    val editId = team?.takeIf { it.isMine }?.id

    val firstSport = remember {
        team?.sport ?: SportSpec.supported.firstOrNull { it.key == defaultSport }?.key ?: SportSpec.Cricket.key
    }
    val firstSquad = remember { team?.members.orEmpty().filterNot { it.isBench } }
    val firstBench = remember { team?.members.orEmpty().filter { it.isBench }.map { it.copy(isBench = false) } }
    val firstEmblem = remember { (team?.emblem ?: 0).coerceIn(0, teamEmblems.lastIndex) }

    var sport by remember { mutableStateOf(firstSport) }
    var name by remember { mutableStateOf(team?.name.orEmpty()) }
    var emblem by remember { mutableStateOf(firstEmblem) }
    val squad = remember { mutableStateListOf<SquadMember>().apply { addAll(firstSquad) } }
    val bench = remember { mutableStateListOf<SquadMember>().apply { addAll(firstBench) } }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var askDiscard by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    // Who is in the side and their role — not faces, which the block fills in by itself.
    fun key(list: List<SquadMember>) = list.map { listOf(it.id, it.name, it.isCaptain, it.isViceCaptain) }
    fun changed() = name.trim() != team?.name.orEmpty().trim() || sport != firstSport || emblem != firstEmblem ||
        key(squad) != key(firstSquad) || key(bench) != key(firstBench)
    fun close() {
        if (busy) return
        if (changed()) askDiscard = true else onDismiss()
    }

    val ready = name.trim().length >= 2 && squad.isNotEmpty()

    fun save() {
        busy = true
        error = null
        scope.launch {
            val token = TokenStore.getSignedInToken(context)
            val result = if (token == null) SaveTeamResult.Failed("Sign in to save teams.") else repo.save(
                token = token,
                id = editId,
                name = name,
                sport = sport,
                emblem = emblem,
                members = squad.toList() + bench.map { it.copy(isBench = true, isCaptain = false, isViceCaptain = false) },
            )
            busy = false
            when (result) {
                is SaveTeamResult.Saved -> onSaved(result.team)
                is SaveTeamResult.Failed -> error = result.message
            }
        }
    }

    Dialog(
        onDismissRequest = { close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            Modifier.fillMaxSize().background(HaraanColors.Background).statusBarsPadding().navigationBarsPadding().imePadding(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.pressable { close() }.size(44.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, "Close", tint = TText1, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    when {
                        team == null -> "New team"
                        editId != null -> "Edit team"
                        else -> "Save a copy"
                    },
                    color = TText1, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                )
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            ) {
                Text(
                    "Any player can find a saved team by name and use it in a match. Only you can change yours.",
                    color = TText2, fontSize = 13.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(16.dp))
                Text("Sport", color = TText1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SportSpec.supported.forEach { s ->
                        val on = s.key == sport
                        Text(
                            s.displayName,
                            color = if (on) Color.White else TText2,
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .pressable(haptic = Feel.SELECT) { sport = s.key }
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) TBlue else Color.White)
                                .border(1.dp, if (on) TBlue else TRule, RoundedCornerShape(10.dp))
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                TeamBlock(
                    heading = "Name, icon and players",
                    noun = "Team",
                    name = name,
                    onName = { name = it.take(60) },
                    emblemIndex = emblem,
                    onEmblem = { emblem = it },
                    photoUri = null,
                    onPhoto = {},
                    squad = squad,
                    bench = bench,
                    limit = maxOf(MAX_STARTERS, firstSquad.size),
                    searchPlayers = { q ->
                        TokenStore.getSignedInToken(context)?.let { players.search(it, q, includeSelf = true) }.orEmpty()
                    },
                    allowPhoto = false,
                )
                if (editId != null) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "Delete team",
                        color = HaraanColors.Danger, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .pressable(enabled = !busy) { askDelete = true }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
            Column(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 12.dp)) {
                val note = error ?: when {
                    name.trim().length < 2 -> "Name the team to save it."
                    squad.isEmpty() -> "Add at least one player to save it."
                    else -> null
                }
                if (note != null) {
                    Text(note, color = if (error != null) HaraanColors.Danger else TText2, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                }
                val on = ready && !busy
                Box(
                    Modifier
                        .fillMaxWidth()
                        .pressable(enabled = on) { save() }
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on || busy) TBlue else TRule)
                        .height(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (busy) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Text(
                            if (editId != null) "Save changes" else if (team != null) "Save as my team" else "Save team",
                            color = if (on) Color.White else TText3, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        if (askDiscard) {
            ConfirmDialog(
                title = "Discard changes?",
                body = "This team hasn't been saved.",
                confirm = "Discard",
                cancel = "Keep editing",
                onConfirm = { askDiscard = false; onDismiss() },
                onCancel = { askDiscard = false },
            )
        }
        if (askDelete && editId != null) {
            ConfirmDialog(
                title = "Delete ${team?.name}?",
                body = "It goes from your teams and from search. Matches already played with it stay as they are.",
                confirm = "Delete",
                cancel = "Cancel",
                onConfirm = {
                    askDelete = false
                    busy = true
                    error = null
                    scope.launch {
                        val ok = TokenStore.getSignedInToken(context)?.let { repo.delete(it, editId) } == true
                        busy = false
                        if (ok) onDeleted(editId) else error = "Couldn't delete the team. Try again."
                    }
                },
                onCancel = { askDelete = false },
            )
        }
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    cancel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title, color = TText1, fontWeight = FontWeight.Bold) },
        text = { Text(body, color = TText2, fontSize = 14.sp) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = HaraanColors.Danger, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(cancel, color = TText2) } },
        containerColor = Color.White,
    )
}
