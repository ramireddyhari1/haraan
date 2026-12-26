package com.haraan.app.ui.matches

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SportsBaseball
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.haraan.app.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import android.widget.Toast
import com.haraan.app.data.MatchRepository
import com.haraan.app.data.SquadMember
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.membership.memberFrame
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.haraan.app.data.ScoreQueue
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import kotlin.math.roundToInt

// ── palette ──
//
// Light, matching the rest of the app. The scorer used to be the one dark screen in a
// light product — a scorer stands in daylight at a ground, and the dark slab was both
// harder to read there and visibly a different app from the board it feeds.
private val ScDark = Color(0xFFF4F7FB)      // page
private val ScPanel = Color(0xFFFFFFFF)     // raised strips, dialogs
private val ScLine = Color(0xFFE2E8F0)      // hairlines and key borders
private val ScInk = Color(0xFF0F172A)       // primary text
private val ScInk2 = Color(0xFF64748B)      // secondary text
private val ScTeal = Color(0xFF2563EB)      // on-strike / bowler accent (brand blue)
private val ScOlive = Color(0xFF15803D)     // innings-state green, legible on white
private val ScKey = Color(0xFFEEF2F7)       // keypad bed
private val ScKeyText = Color(0xFF0F172A)
private val ScRed = Color(0xFFDC2626)
// A four and a six were both drawn olive - the two most exciting outcomes in the game,
// rendered identically. They now take the board's own ink, so the colour a scorer taps
// is the colour a viewer sees land.
private val ScFour = Color(0xFF2563EB)
private val ScSix = Color(0xFFD97706)

/**
 * A recorded shot: which region, exactly where inside it, and which stroke it was. Any of
 * them may be absent — the scorer can skip either question.
 */
data class ShotPlot(val zone: Int? = null, val x: Float? = null, val y: Float? = null, val stroke: String? = null)

internal data class ScorerBatter(val name: String, val runs: Int, val balls: Int)
internal data class ScorerBowler(val name: String, val balls: Int, val runs: Int, val wickets: Int)
internal data class ScorerState(
    val title: String,
    val toss: String,
    val runs: Int,
    val wickets: Int,
    val balls: Int,
    val maxOvers: Int,
    val striker: ScorerBatter,
    val nonStriker: ScorerBatter,
    val bowler: ScorerBowler,
    val thisOver: List<String>,
    /** Both sides' crests, so the header can show whoever is batting. */
    val team1Logo: String = "",
    val team2Logo: String = "",
    val team1Code: String = "",
    val team2Code: String = "",
    val team1Name: String = "",
    val team2Name: String = "",
    /**
     * Which side batted FIRST (1 or 2), straight from the server's `battingTeam` at seed.
     * Everything that swaps at the innings break keys off this rather than assuming team 1
     * opened — plenty of matches are won at the toss by the side that fields.
     */
    val battedFirst: Int = 1,
    /**
     * Whether this match may record where boundaries went.
     *
     * Reserved for matches created by a VERIFIED account. Shot direction is the one figure
     * on the whole board that cannot be checked against anything else — a scorecard can be
     * argued with, a wagon wheel cannot — so it is only collected where there is a name
     * attached to its accuracy. Everyone else scores exactly as before, with no extra tap.
     */
    val shotPlotting: Boolean = false,
    /** Whether the scorer is also asked WHICH stroke each boundary was (its own plan feature). */
    val shotTypes: Boolean = false,
    /** Box cricket: the "where it landed" picker draws the cage instead of an open ground. */
    val boxGround: Boolean = false,
    /** Where and when — shown under the toss line so the scorer can confirm the fixture. */
    val venue: String = "",
    val startLabel: String = "",
    val startIsScheduled: Boolean = false,
    // Names of batters already dismissed this innings — they can't be sent back in.
    val dismissed: Set<String> = emptySet(),
    /**
     * Every bowler's spell so far this innings, by name. A bowler coming back for another
     * over carries on from these figures instead of starting again at 0.0 - 0 - 0.
     */
    val spells: Map<String, ScorerBowler> = emptyMap(),
    /**
     * Gully "last man stands": the side is down to one batter and the scorer chose to let
     * them bat on alone. There is no non-striker (its name is blank), the strike never
     * changes, and the side is all out one wicket later than usual.
     */
    val lastMan: Boolean = false,
    /**
     * The match settings from the scorer's sheet: what a wide and a no-ball are worth, whether
     * either counts as a ball, and when to ask where the ball went. Each extra is stamped with
     * these when it is scored ([stampExtra]), so a change applies from the next ball on.
     */
    val rules: CricketMatchRules = CricketMatchRules(),
)

private fun oversText(balls: Int) = "${balls / 6}.${balls % 6}"

/**
 * The squad entry behind a name on the board.
 *
 * A name join, which is normally the wrong tool — but the crease names came OUT of this
 * exact list (the pickers write them), so it is the same join the scorer already made by
 * hand, not a guess across two datasets. Returns null for a free-hand or placeholder name
 * ("New Batter"), and every caller degrades to a monogram.
 */
private fun memberFor(squad: List<SquadMember>, name: String): SquadMember? {
    val key = name.trim()
    if (key.isEmpty()) return null
    return squad.firstOrNull { it.name.trim().equals(key, ignoreCase = true) }
}

/**
 * A crease name that fits beside a 58dp portrait.
 *
 * Two cells share the width, so a full "Sandeep Varma" was ellipsing to "Sandeep Var…" —
 * which is neither the player's name nor a recognised short form. Cricket already has a
 * convention for this, so use it: keep the given name and initialise the surname. Never
 * touches the stored name, only what is drawn.
 */
private fun creaseName(full: String): String {
    val n = full.trim()
    if (n.length <= 12) return n
    val parts = n.split(Regex("\\s+")).filter { it.isNotBlank() }
    // A single long name has nothing to initialise - let it ellipsis rather than inventing.
    if (parts.size < 2) return n
    return parts[0] + " " + parts[1].take(1).uppercase() + "."
}

/** The blue tick, wherever a verified player is named. Matches the profile screen's. */
@Composable
private fun VerifiedTick(size: Dp = 14.dp) {
    Icon(
        Icons.Default.Verified,
        contentDescription = "Verified",
        tint = ScTeal,
        modifier = Modifier.size(size),
    )
}

@Composable
fun ScoringScreen(
    matchId: String,
    code: String = "",
    onBack: () -> Unit = {},
    viewModel: MatchDetailsViewModel = viewModel()
) {
    val ctx = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(matchId, code) {
        ScoreQueue.init(ctx)
        val token = com.haraan.app.data.TokenStore.getToken(ctx)
        // With no data the scorer opens on the copy saved at its last good load, so losing
        // signal never locks a scorer out of their own match.
        if (code.isBlank() && matchId.isNotBlank()) {
            viewModel.loadForScoring(id = matchId, token = token, cache = scorerFile(ctx, matchId, "match"))
        } else {
            viewModel.load(id = matchId, code = code, token = token)
        }
    }

    val data = (uiState as? MatchScreenState.Success)?.data
    if (data == null) {
        Box(Modifier.fillMaxSize().background(ScDark), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = ScTeal)
        }
        return
    }

    // A finished match is locked. The scorer used to open on it anyway: `isLive` is false
    // once it ends, so the first ball re-sent "start" and wiped the innings to zero. The
    // server refuses that now too; here the scorer simply never opens on it.
    if (!data.canScore) {
        Column(
            Modifier.fillMaxSize().background(ScDark).padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Ink, not white: the page (ScDark) turned light when the scorer did.
            Text("This match has finished", color = ScInk, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Its score is locked, so nothing can be added or changed.",
                color = ScInk2, fontSize = 14.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = ScTeal)) {
                Text("Back to match", color = ScDark, fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    // ── Persistence ── every keypad press is written to the backend so the score
    // actually updates (and shows on the match detail / feed). The innings is started
    // lazily on the first action, with striker/non-striker/bowler taken from the squads.
    val scope = rememberCoroutineScope()
    val repo = remember { MatchRepository() }
    val persistLock = remember { Mutex() }
    /*
     * The board this phone saved as it scored. Used instead of the server's copy while
     * there are actions still to upload (the server is behind), or with no connection (the
     * saved copy of the match may be older than the last ball scored here).
     */
    val boardFile = remember(matchId) { scorerFile(ctx, matchId, "board") }
    val restore = remember(matchId) {
        val behind = ScoreQueue.pendingFor(matchId).actions > 0 || !ScoreQueue.online.value
        if (behind) readSnapshot(boardFile) else { boardFile.delete(); null }
    }
    val started = remember { mutableStateOf(restore?.started ?: data.isLive) }

    // A queued action the server refused when it finally landed (the innings had already
    // closed, say). It is dropped; the scorer hears why.
    LaunchedEffect(matchId) {
        ScoreQueue.refusals.collect { (id, why) ->
            if (id == matchId) Toast.makeText(ctx, why, Toast.LENGTH_LONG).show()
        }
    }
    // Anything left from earlier goes up as soon as the scorer is back on the match.
    LaunchedEffect(matchId) { ScoreQueue.kick(matchId) }

    // Finishing, pausing and the rewards all need the server to hold every ball first.
    suspend fun allSynced(waitMs: Long): Boolean {
        if (ScoreQueue.pendingFor(matchId).actions == 0) return true
        if (!ScoreQueue.online.value) return false
        ScoreQueue.kick(matchId)
        return kotlinx.coroutines.withTimeoutOrNull(waitMs) {
            ScoreQueue.pending.first { (it[matchId]?.actions ?: 0) == 0 }
        } != null
    }
    fun notSyncedYet() {
        val n = ScoreQueue.pendingFor(matchId).balls
        val what = if (n > 0) "$n ${if (n == 1) "ball" else "balls"}" else "Your last changes"
        Toast.makeText(ctx, "$what still to sync. Try again once you have signal.", Toast.LENGTH_LONG).show()
    }

    val battingSquad = if (data.battingTeam == 2) data.awaySquad else data.homeSquad
    val bowlingSquad = if (data.battingTeam == 2) data.homeSquad else data.awaySquad

    // For the chase, batting and bowling sides swap. The button that starts the 2nd
    // innings only appears during the 1st, so `data.battingTeam` here is the first
    // innings' batting side — the other team bats second.
    val secondBattingTeam = if (data.battingTeam == 2) 1 else 2
    val secondBattingSquad = if (secondBattingTeam == 2) data.awaySquad else data.homeSquad
    val secondBowlingSquad = if (secondBattingTeam == 2) data.homeSquad else data.awaySquad

    // When resuming mid-chase, the 1st-innings total (for the target) comes from the data:
    // the first innings card, else the opponent's score line.
    val initialFirstInningsTotal: Int? = if (data.innings >= 2) {
        data.inningsCards.firstOrNull()?.runs
            ?: data.opponentScore.substringBefore("/").trim().toIntOrNull()
    } else null

    // Every scoring action needs a REAL session. A guest holds the non-blank
    // "skipped_guest" token, so the old `getToken(ctx) ?: return@launch` let them
    // through to a 401 that surfaced as "check connection". Fail loudly instead.
    val scoringToken: () -> String? = {
        TokenStore.getSignedInToken(ctx).also {
            if (it == null) {
                Toast.makeText(ctx, "Please sign in to score this match.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Lazily start the innings before the first ball — or before the first BALL signal,
    // which the server refuses while the match isn't live yet. Call inside persistLock.
    suspend fun ensureStarted(token: String, after: ScorerState): Boolean {
        if (started.value) return true
        // The opening bowler is the one the scorer picked before the first
        // ball (carried on `after.bowler`); fall back to the squad lead.
        val openingBowler = bowlingSquad.firstOrNull { it.name == after.bowler.name }
            ?: bowlingSquad.getOrNull(0)
        // Openers honour any pre-first-ball batter swaps (resolved from the
        // current crease names), falling back to the squad order.
        val openStriker = battingSquad.firstOrNull { it.name == after.striker.name } ?: battingSquad.getOrNull(0)
        val openNonStriker = battingSquad.firstOrNull { it.name == after.nonStriker.name } ?: battingSquad.getOrNull(1)
        val start = JSONObject()
            .put("type", "start")
            .put("batting_team", data.battingTeam)
            .put("striker_id", playerRef(openStriker) ?: after.striker.name.ifBlank { "Batter 1" })
            .put("non_striker_id", playerRef(openNonStriker) ?: after.nonStriker.name.ifBlank { "Batter 2" })
            .put("bowler_id", playerRef(openingBowler) ?: after.bowler.name.ifBlank { "Bowler" })
        // Rides on the first ball: undoing that ball leaves the innings started.
        ScoreQueue.enqueue(matchId, start, undoStep = false)
        started.value = true
        return true
    }

    // Once the server has stamped the finish, take the scorer to their post-match rewards.
    // Returns true when the rewards screen opened.
    suspend fun openRewards(): Boolean {
        val token = TokenStore.getSignedInToken(ctx) ?: return false
        val rewards = com.haraan.app.data.rewards.RewardsRepository()
        repeat(8) {
            kotlinx.coroutines.delay(1500)
            val outcome = runCatching { rewards.forMatch(token, matchId) }
            if (outcome.isSuccess) {
                com.haraan.app.data.rewards.RewardsNav.open(matchId)
                return true
            }
            val err = outcome.exceptionOrNull() as? com.haraan.app.data.rewards.RewardsException
            // Only "not finished yet" is worth waiting on. Not a player in this match
            // (404) or rewards off: stay on the scorer rather than open an error.
            if (err?.code != "match_not_finished") return false
        }
        return false
    }

    ScorerLoaded(
        seed = remember(matchId) { seedFrom(data) },
        matchId = matchId,
        onBack = onBack,
        // The last ball of the chase: once it has been saved and the server has stamped the
        // finish, take the scorer to their post-match rewards — the same moment the other
        // sports get from their Finish button. Cricket never had one, so it never opened.
        onMatchOver = {
            scope.launch {
                persistLock.withLock { }
                // The finish is the server's to stamp, so it waits for the last ball to land.
                ScoreQueue.pending.first { (it[matchId]?.actions ?: 0) == 0 }
                openRewards()
            }
        },
        // Ended early by the scorer: every ball already sent lands first, then the finish.
        onEndMatch = { outcome, done ->
            scope.launch {
                val token = scoringToken()
                if (token == null) { done(false); return@launch }
                persistLock.withLock { }
                if (!allSynced(20_000)) { done(false); notSyncedYet(); return@launch }
                val ok = repo.completeMatch(token, matchId, outcome)
                done(ok)
                if (!ok) {
                    Toast.makeText(ctx, "Couldn't end the match — check connection.", Toast.LENGTH_LONG).show()
                    return@launch
                }
                // A scorer who isn't a player in it has no rewards to open; the match is
                // over either way, so leave the scorer for the match screen.
                if (!openRewards()) onBack()
            }
        },
        initialPause = data.paused,
        rulesEditable = data.rulesEditable,
        // The settings land on the server before the board takes them, so every viewer and
        // the next ball agree on the overs and the rules.
        onSaveSettings = { overs, rules, done ->
            scope.launch {
                val token = scoringToken()
                if (token == null) { done("Sign in again to change the settings."); return@launch }
                if (overs == null && rules == null) { done(null); return@launch }
                // Every ball already scored lands first, so the server checks the overs
                // against the same innings and count the phone shows.
                persistLock.withLock { }
                if (!allSynced(20_000)) { done("Some balls are still sending — try again in a moment."); return@launch }
                done(repo.updateCricketSettings(token, matchId, overs, rules?.json()))
            }
        },
        onSetPause = { reason, done ->
            scope.launch {
                val token = scoringToken()
                if (token == null) { done(false); return@launch }
                persistLock.withLock { }
                if (!allSynced(20_000)) { done(false); notSyncedYet(); return@launch }
                val payload = JSONObject().put(
                    "paused",
                    if (reason == null) JSONObject.NULL
                    else JSONObject().put("reason", reason).put("at", System.currentTimeMillis()),
                )
                val ok = repo.updateSportState(token, matchId, payload)
                done(ok)
                if (!ok) Toast.makeText(ctx, "Couldn't reach the server — try again.", Toast.LENGTH_LONG).show()
            }
        },
        alreadyStarted = restore?.started ?: data.isLive,
        initialInnings = data.innings,
        restore = restore,
        dataBattingTeam = data.battingTeam,
        onSnapshot = { snap ->
            val withStart = snap.copy(started = started.value)
            scope.launch(kotlinx.coroutines.Dispatchers.IO) { writeSnapshot(boardFile, withStart) }
        },
        initialFirstInningsTotal = initialFirstInningsTotal,
        battingSquad = battingSquad,
        bowlingSquad = bowlingSquad,
        secondBattingSquad = secondBattingSquad,
        secondBowlingSquad = secondBowlingSquad,
        onDelivery = { after, cancel ->
            // BALL: the bowler is running in. Viewers animate a delivery until the result
            // lands. Best-effort — a lost signal costs the viewer an animation, never a run,
            // so a failure is not worth a toast that interrupts the scorer mid-over.
            scope.launch {
                val token = scoringToken() ?: return@launch
                val tappedAt = android.os.SystemClock.uptimeMillis()
                persistLock.withLock {
                    if (!cancel && !ensureStarted(token, after)) return@withLock
                    // A live signal, not a ball: never queued. Behind on uploads it would
                    // reach viewers out of order, so it is simply not sent until caught up.
                    if (ScoreQueue.pendingFor(matchId).actions > 0 || !ScoreQueue.online.value) return@withLock
                    val action = JSONObject().put("type", if (cancel) "delivery_cancel" else "delivery")
                    /*
                     * A paired camera films on this signal, so one dropped request on
                     * ground data is a ball nobody filmed. Tried again — but only in the
                     * first couple of seconds, while the bowler is still running in: a
                     * BALL landing after the result would start a ball nobody is bowling.
                     */
                    var outcome = repo.sendScoreAction(token, matchId, action)
                    // A refusal (the match finished, not live) is the same on every try:
                    // only a lost request or a server hiccup is worth sending again.
                    fun retryable() = !outcome.ok && (outcome.status !in 400..499 || outcome.status == 408 || outcome.status == 429)
                    while (retryable() && android.os.SystemClock.uptimeMillis() - tappedAt < DELIVERY_RETRY_WINDOW_MS) {
                        kotlinx.coroutines.delay(DELIVERY_RETRY_GAP_MS)
                        outcome = repo.sendScoreAction(token, matchId, action)
                    }
                }
            }
        },
        onMoment = { moment ->
            // A live caption, like BALL: best-effort, never queued, never retried. A late
            // "catch dropped" after the result would be a caption on the wrong ball.
            scope.launch {
                val token = scoringToken() ?: return@launch
                if (ScoreQueue.pendingFor(matchId).actions > 0 || !ScoreQueue.online.value) return@launch
                repo.sendScoreAction(token, matchId, JSONObject().put("type", "moment").put("moment", moment))
            }
        },
        onStartSecondInnings = { strikerName, nonStrikerName, bowlerName ->
            scope.launch {
                val token = scoringToken() ?: return@launch
                persistLock.withLock {
                    val payload = JSONObject()
                        .put("type", "start")
                        .put("innings", 2)
                        .put("batting_team", secondBattingTeam)
                        .put("striker_id", playerRef(secondBattingSquad.firstOrNull { it.name == strikerName }) ?: strikerName.ifBlank { "Batter 1" })
                        .put("non_striker_id", playerRef(secondBattingSquad.firstOrNull { it.name == nonStrikerName }) ?: nonStrikerName.ifBlank { "Batter 2" })
                        .put("bowler_id", playerRef(secondBowlingSquad.firstOrNull { it.name == bowlerName }) ?: bowlerName.ifBlank { "Bowler" })
                    // The chase opens with an empty undo history on the phone: not a step.
                    ScoreQueue.enqueue(matchId, payload, undoStep = false)
                }
            }
        },
        onEvent = { event, after, plot ->
            scope.launch {
                val token = scoringToken() ?: return@launch
                persistLock.withLock {
                    if (event != "UNDO" && !ensureStarted(token, after)) return@withLock
                    if (event == "UNDO") { ScoreQueue.undo(matchId); return@withLock }
                    val action = scoreActionFor(event, after, battingSquad, plot?.zone, plot?.x, plot?.y, plot?.stroke) ?: return@withLock
                    ScoreQueue.enqueue(matchId, action)
                }
            }
        },
        onBowlerChange = { member, bowlerType, reason, undoStep ->
            // End of over → a new bowler must come on; this also rolls the over server-side.
            // Mid-over (injury etc.) the server only swaps the bowler: it rolls the over
            // solely when the last one already has six legal balls.
            // Before the innings 'start' is sent there is nothing to change server-side:
            // the lazily-sent 'start' carries whoever is bowling by then.
            if (!started.value) return@ScorerLoaded
            scope.launch {
                val token = scoringToken() ?: return@launch
                persistLock.withLock {
                    val payload = JSONObject()
                        .put("type", "change_bowler")
                        .put("bowler_id", playerRef(member) ?: "Bowler")
                        // Pace or spin, recorded on the SPELL rather than on the player:
                        // a gully all-rounder bowls both, and a profile field could never
                        // say which one this over was. Written from today so that a
                        // wicket split becomes computable later — it is the one thing
                        // about a delivery that cannot be reconstructed afterwards.
                        .also { if (bowlerType != null) it.put("bowler_type", bowlerType) }
                        // Why a bowler left mid-over ("injury", "suspended", ...). Null for a
                        // change at an over boundary, which needs no reason.
                        .also { if (reason != null) it.put("reason", reason) }
                    // The over-end change rides on the over's last ball: UNDO takes both back,
                    // as the phone does, and the picker comes up again after the corrected ball.
                    ScoreQueue.enqueue(matchId, payload, undoStep)
                }
            }
        },
        onSwapStrike = { undoStep ->
            // Before the first ball the swap rides in the lazily-sent 'start' (it reads
            // whoever is on strike by then), so there is nothing to send yet.
            if (started.value) {
                scope.launch {
                    val token = scoringToken() ?: return@launch
                    persistLock.withLock {
                        ScoreQueue.enqueue(matchId, JSONObject().put("type", "swap_strike"), undoStep)
                    }
                }
            }
        },
        onChangeBatsman = { role, member ->
            // Only meaningful once the innings has started; before the first ball the swap
            // is carried into the lazily-sent 'start' payload, so nothing to persist yet.
            if (started.value) {
                scope.launch {
                    val token = scoringToken() ?: return@launch
                    persistLock.withLock {
                        val payload = JSONObject()
                            .put("type", "change_batsman")
                            .put("role", role)
                            .put("id", playerRef(member) ?: member.name)
                        // Not an undo step on the phone: it rides on the ball before it.
                        ScoreQueue.enqueue(matchId, payload, undoStep = false)
                    }
                }
            }
        },
        onWicket = { newBatsman, dismissal, fielder, outRole, ranRuns, lastMan ->
            // Wicket → persist with the chosen incoming batsman, how the batter was out,
            // and who made it happen. The fielder is what turns four wickets into four
            // wickets AND the two catches that took them; it is omitted, never guessed,
            // when the dismissal belongs to the bowler alone or the scorer skipped it.
            scope.launch {
                val token = scoringToken() ?: return@launch
                persistLock.withLock {
                    val payload = JSONObject()
                        .put("type", "wicket")
                        .put("new_batsman_id", playerRef(newBatsman) ?: "")
                        .put("dismissal", dismissal)
                        // Which batter went: only a run-out can take the non-striker, and the
                        // server then replaces that end instead of the striker's.
                        .put("out_role", outRole)
                        // Runs completed before a run-out (the server ignores it otherwise).
                        .also { if (ranRuns > 0) it.put("runs", ranRuns) }
                        // Last man stands: no one walks in, the survivor (named above as the
                        // "new" batter) holds both ends, so every replay keeps them on strike.
                        .also { if (lastMan) it.put("last_man", true) }
                    playerRef(fielder)?.let { payload.put("fielder_id", it) }
                    ScoreQueue.enqueue(matchId, payload)
                }
            }
        }
    )
}

/** A player's backend reference — registered id when present, otherwise the name (guests). */
private fun playerRef(member: SquadMember?): String? {
    if (member == null) return null
    val id = member.id.takeIf { it.isNotBlank() && !it.equals("null", true) }
    return (id ?: member.name).takeIf { it.isNotBlank() && !it.equals("null", true) }
}

/** Map a keypad event to the backend score-action payload. */
private fun scoreActionFor(
    event: String,
    after: ScorerState,
    battingSquad: List<SquadMember>,
    /**
     * Which of the eight regions the shot went to, 0-7, or null when it was not captured.
     * Absent is the normal case — every ball scored before the picker existed, and every
     * boundary where the scorer tapped Skip. Nothing downstream may assume it is present.
     */
    zone: Int? = null,
    /** Exact landing point, fractions of the ground radius. Null when not captured. */
    shotX: Float? = null,
    shotY: Float? = null,
    /** The stroke the scorer named, a ShotKind key. The server ignores unknown keys. */
    stroke: String? = null,
): JSONObject? =
    when (event) {
        "0", "1", "2", "3", "4", "5", "6", "7" -> JSONObject().put("type", "runs").put("value", event.toInt())
            .also {
                if (zone != null && zone in 0..7) {
                    it.put("zone", zone)
                    if (shotX != null && shotY != null) {
                        // Three places is finer than a thumb on a 268dp circle can express,
                        // and it keeps the ball log small.
                        it.put("x", Math.round(shotX * 1000f) / 1000.0)
                        it.put("y", Math.round(shotY * 1000f) / 1000.0)
                    }
                }
                if (stroke != null && event != "0" && ShotKind.of(stroke) != null) it.put("shot", stroke)
            }
        "WD" -> JSONObject().put("type", "wide").put("value", 1)
        "NB" -> JSONObject().put("type", "noball").put("runs_off_bat", 0)
        "BYE" -> JSONObject().put("type", "bye").put("value", 1)
        "LB" -> JSONObject().put("type", "legbye").put("value", 1)
        "OUT" -> JSONObject().put("type", "wicket")
            .put("new_batsman_id", playerRef(battingSquad.getOrNull(after.wickets + 1)) ?: "")
        "UNDO" -> JSONObject().put("type", "undo")
        // An extra with runs on it, built in the combo box: "WD+1" is a wide the batters
        // ran one off, "NB+4" a no-ball hit for four. The server already takes the totals.
        else -> comboOf(event)?.let { (kind, n) ->
            // A stamped extra carries the match rule it was bowled under (see stampExtra).
            val st = stampOf(event)
            when (kind) {
                "WD" -> JSONObject().put("type", "wide").put("value", st.penalty + n)
                    .also { if (event.contains('~')) it.put("penalty", st.penalty).put("legal", st.legal) }
                "NB" -> JSONObject().put("type", "noball").put("runs_off_bat", n)
                    .also { if (event.contains('~')) it.put("penalty", st.penalty).put("legal", st.legal) }
                "BYE" -> JSONObject().put("type", "bye").put("value", n.coerceAtLeast(1))
                else -> JSONObject().put("type", "legbye").put("value", n.coerceAtLeast(1))
            }
        }
    }

/**
 * "WD+1" → ("WD", 1); the server's "2B" / "2LB" → ("BYE", 2) / ("LB", 2). Null for anything
 * that is not an extra-plus-runs ball.
 */
private fun comboOf(token: String): Pair<String, Int>? {
    val ev = token.substringBefore('~')
    Regex("^([0-9]+)(B|LB)$").matchEntire(ev.trim().uppercase())?.let { m ->
        return (if (m.groupValues[2] == "B") "BYE" else "LB") to m.groupValues[1].toInt()
    }
    val i = ev.indexOf('+')
    if (i <= 0) return null
    val kind = ev.substring(0, i).trim().uppercase()
    val n = ev.substring(i + 1).trim().toIntOrNull() ?: return null
    if (n < 0) return null
    return when (kind) {
        "WD", "NB", "BYE", "LB" -> kind to n
        "B" -> "BYE" to n
        else -> null
    }
}

/**
 * The match rule an extra was bowled under, stamped on its token: "WD+0~p0~L" is a wide
 * worth no run that counts as a ball. An unstamped token is the standard rule: one run,
 * bowled again. The stamp rides on the ball from the keypad to the over row, the reducer and
 * the payload, so a rule changed later never rewrites it.
 */
private data class ExtraStamp(val penalty: Int, val legal: Boolean)

private fun stampOf(token: String): ExtraStamp {
    val parts = token.split('~').drop(1)
    val penalty = parts.firstOrNull { it.startsWith("p") }?.drop(1)?.toIntOrNull()?.coerceIn(0, 5) ?: 1
    return ExtraStamp(penalty, parts.any { it == "L" })
}

/** "~p0~L" from "WD+0~p0~L"; "" for an unstamped token. */
private fun stampSuffix(token: String): String = token.indexOf('~').let { if (it < 0) "" else token.substring(it) }

/**
 * A wide or no-ball scored under non-standard match rules gets the rule written on it.
 * Already-stamped tokens, other balls, and the standard rule (1 run, not a ball) are left as
 * they are, so a match with default settings scores exactly as before.
 */
private fun stampExtra(ev: String, rules: CricketMatchRules): String {
    if (ev.contains('~')) return ev
    val combo = comboOf(ev)
    val kind = combo?.first ?: ev.trim().uppercase()
    val (penalty, legal) = when (kind) {
        "WD" -> rules.wideRuns to rules.wideLegal
        "NB" -> rules.noballRuns to rules.noballLegal
        else -> return ev
    }
    if (penalty == 1 && !legal) return ev
    val base = if (combo == null) "$kind+0" else ev
    return base + "~p$penalty" + if (legal) "~L" else ""
}

/**
 * The drag in flight from the keypad to the combo box beside the over. The box holds one
 * extra and one run; when both have landed it hands back the combined event. Internal for its
 * unit test.
 */
internal class ComboDrag {
    var dragging by mutableStateOf<String?>(null)
    var pointer by mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
    var zone by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var extra by mutableStateOf<String?>(null)
    var runs by mutableStateOf<Int?>(null)

    val overZone: Boolean get() = dragging != null && zone?.contains(pointer) == true

    fun clear() { extra = null; runs = null }

    /** Drop [value] in the box. Returns the event to score once the box is complete. */
    fun drop(value: String): String? {
        // 5 and then 2 is seven off the bat, one ball: the pad has no 7 key, and scoring the
        // 5 and the 2 on their own would count two balls.
        if (extra == null && runs == 5 && value == "2") {
            clear()
            return "7"
        }
        if (value in setOf("WD", "NB", "BYE", "LB")) extra = value
        else runs = value.toIntOrNull() ?: return null
        val e = extra ?: return null
        val r = runs ?: return null
        clear()
        return if (r == 0) e else "$e+$r"
    }
}

private fun seedFrom(d: MatchUiState): ScorerState {
    val ov = d.overs.toFloatOrNull() ?: 0f
    val legalBalls = ov.toInt() * 6 + ((ov - ov.toInt()) * 10).roundToInt()
    val parts = d.score.split("/")
    // Over quota comes from the match format ("20 Over Match"); default to 20.
    val maxOvers = Regex("(\\d+)").find(d.competition)?.value?.toIntOrNull()?.takeIf { it > 0 } ?: 20
    // On resume, carry forward who's already out this innings so they can't bat again.
    val dismissed = d.inningsCards.lastOrNull()?.batters
        ?.filter { it.out && it.name.isNotBlank() }
        ?.map { it.name }?.toSet() ?: emptySet()
    // Each bowler's spell this innings, from the scorecard (built from the ball log, so it
    // is right even when the live bowler entry was reset by a change of bowler).
    val spells = d.inningsCards.lastOrNull()?.bowlers
        ?.filter { it.name.isNotBlank() }
        ?.associate { it.name to ScorerBowler(it.name, it.balls, it.runs, it.wickets) } ?: emptyMap()
    val liveBowler = ScorerBowler(d.bowler.ifBlank { "Bowler" }, d.bowlerStats?.balls ?: 0, d.bowlerStats?.runs ?: 0, d.bowlerStats?.wickets ?: 0)
    val cardBowler = spells[liveBowler.name]
    return ScorerState(
        title = d.team1FullName.ifBlank { d.team1 },
        // NOT d.status - that field carries a score string on this endpoint ("41/2"),
        // which rendered as a stale second scoreline directly under the live one.
        toss = d.toss.ifBlank { "${d.team1} elected to bat." },
        runs = parts.getOrNull(0)?.toIntOrNull() ?: 0,
        wickets = parts.getOrNull(1)?.toIntOrNull()?.coerceAtMost(10) ?: 0,
        balls = legalBalls,
        maxOvers = maxOvers,
        striker = ScorerBatter(d.striker.ifBlank { "Batter 1" }, d.strikerStats?.runs ?: 0, d.strikerStats?.balls ?: 0),
        nonStriker = if (d.lastMan) ScorerBatter("", 0, 0)
            else ScorerBatter(d.nonStriker.ifBlank { "Batter 2" }, d.nonStrikerStats?.runs ?: 0, d.nonStrikerStats?.balls ?: 0),
        bowler = if (cardBowler != null && cardBowler.balls > liveBowler.balls) cardBowler else liveBowler,
        thisOver = d.thisOver,
        team1Logo = d.team1Logo,
        team2Logo = d.team2Logo,
        team1Code = d.team1,
        team2Code = d.team2,
        team1Name = d.team1FullName.ifBlank { d.team1 },
        team2Name = d.team2FullName.ifBlank { d.team2 },
        battedFirst = d.battingTeam.takeIf { it == 1 || it == 2 } ?: 1,
        shotPlotting = d.shotPlotting,
        shotTypes = d.shotTypes,
        rules = d.cricketRules,
        boxGround = d.groundLabel.equals("Box cricket", ignoreCase = true),
        venue = d.venue,
        startLabel = d.startLabel,
        startIsScheduled = d.startIsScheduled,
        dismissed = dismissed,
        spells = spells,
        lastMan = d.lastMan,
    )
}

@Composable
private fun ScorerLoaded(
    seed: ScorerState,
    matchId: String = "",
    onBack: () -> Unit,
    /** The match ended while scoring here (2nd innings complete). */
    onMatchOver: () -> Unit = {},
    /** Casual match: the scorer may change the overs and the wide / no-ball rules. */
    rulesEditable: Boolean = false,
    /** Save the match settings; done(null) when saved, else the reason to show. */
    onSaveSettings: (overs: Int?, rules: CricketMatchRules?, done: (String?) -> Unit) -> Unit = { _, _, done -> done(null) },
    alreadyStarted: Boolean = false,
    initialInnings: Int = 1,
    initialFirstInningsTotal: Int? = null,
    /** The board this phone saved, when it is ahead of the server's. */
    restore: ScorerSnapshot? = null,
    /** The batting side the match data names — tells whether a restored chase already swapped. */
    dataBattingTeam: Int = 1,
    /** Every change to the board, to be saved on the phone. */
    onSnapshot: (ScorerSnapshot) -> Unit = {},
    battingSquad: List<SquadMember> = emptyList(),
    bowlingSquad: List<SquadMember> = emptyList(),
    secondBattingSquad: List<SquadMember> = emptyList(),
    secondBowlingSquad: List<SquadMember> = emptyList(),
    onEvent: (event: String, after: ScorerState, shot: ShotPlot?) -> Unit = { _, _, _ -> },
    /** The bowler coming on, and whether they bowl pace or spin ("pace"/"spin"/null). */
    /** [undoStep]: the phone pushed an undo step for this change (a voluntary one mid-innings). */
    onBowlerChange: (SquadMember?, String?, reason: String?, undoStep: Boolean) -> Unit = { _, _, _, _ -> },
    /** [lastMan]: the side's last batter bats on alone; [newBatsman] is then that survivor. */
    onWicket: (newBatsman: SquadMember?, dismissal: String, fielder: SquadMember?, outRole: String, runs: Int, lastMan: Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onStartSecondInnings: (striker: String, nonStriker: String, bowler: String) -> Unit = { _, _, _ -> },
    onChangeBatsman: (role: String, member: SquadMember) -> Unit = { _, _ -> },
    /** The scorer swapped ends by hand; one undo step, like the server's swap_strike. */
    onSwapStrike: (undoStep: Boolean) -> Unit = {},
    /** BALL tapped (cancel = false) or the ball in play called off (cancel = true). */
    onDelivery: (after: ScorerState, cancel: Boolean) -> Unit = { _, _ -> },
    /** A moment on the ball in play for viewers: "air", "dropped", "misfield"… */
    onMoment: (String) -> Unit = {},
    /**
     * The scorer ends the match before it finished itself: "home"/"away"/"tie"/"no_result".
     * [done] reports whether the server took it.
     */
    onEndMatch: (outcome: String, done: (Boolean) -> Unit) -> Unit = { _, done -> done(false) },
    /** Paused when the scorer opened (rain etc.), from the server. */
    initialPause: MatchPause? = null,
    /** Stop play with a reason, or resume with null. [done] reports whether the server took it. */
    onSetPause: (reason: String?, done: (Boolean) -> Unit) -> Unit = { _, done -> done(false) },
) {
    val ctx = LocalContext.current
    var showEndMatch by remember { mutableStateOf(false) }
    var ending by remember { mutableStateOf(false) }
    var pause by remember { mutableStateOf(initialPause) }
    var pauseBusy by remember { mutableStateOf(false) }
    // A board saved on the phone keeps its balls, but the overs and the match rules are the
    // server's: they only change through a save there (the settings sheet).
    var state by remember {
        mutableStateOf(restore?.state?.copy(rules = seed.rules, maxOvers = seed.maxOvers) ?: seed)
    }
    var showSettings by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(restore?.history ?: listOf<ScorerState>()) }
    // Between balls the keypad steps aside for BALL / UNDO. BALL tells viewers the bowler
    // is running in (they get the delivery animation); the keypad then takes the result.
    // Starts true: every ball, the first included, begins with BALL.
    var awaitingBall by remember { mutableStateOf(true) }
    // BALL was tapped and the result isn't in yet — what viewers are watching right now.
    var ballInPlay by remember { mutableStateOf(false) }
    // A paired camera phone is checking in. Only then does REVIEW appear: without a camera
    // there is no clip to review, and a button that always says so is clutter.
    var cameraLive by remember { mutableStateOf(false) }
    // A paired phone whose camera isn't good enough: no clip will come, so it is said here.
    var cameraCannotFilm by remember { mutableStateOf(false) }
    var showReview by remember { mutableStateOf(false) }
    var pickBatsman by remember { mutableStateOf(false) }
    // Wicket flow: first pick HOW the batter was out, then who comes in.
    var pickDismissal by remember { mutableStateOf(false) }
    var pendingDismissal by remember { mutableStateOf("bowled") }
    // Who took the catch / ran him out / stumped him. Null for bowled and LBW, and for
    // a scorer who genuinely did not see which fielder it was.
    var pendingFielder by remember { mutableStateOf<SquadMember?>(null) }
    // Run out: "striker" or "non_striker" — either batter can be run out, at either end.
    var pendingOutRole by remember { mutableStateOf("striker") }
    var pickRunOutBatter by remember { mutableStateOf(false) }
    var pendingRunOutRuns by remember { mutableStateOf(0) }
    var pickRunOutRuns by remember { mutableStateOf(false) }
    var showDevices by remember { mutableStateOf(false) }
    var showClips by remember { mutableStateOf(false) }
    var pickFielder by remember { mutableStateOf(false) }
    // Swap a batter who hasn't faced a ball (wrong batter picked).
    var pickChangeBatsman by remember { mutableStateOf(false) }
    var changeRole by remember { mutableStateOf("striker") }
    // Tapping a batter's name asks for confirmation before opening the picker; holds the
    // role ("striker"/"nonStriker") pending confirmation, or null when nothing is pending.
    var confirmChangeRole by remember { mutableStateOf<String?>(null) }
    // A bowler must be on before any ball: at the over-end the next bowler is forced, and
    // for a fresh innings the opening bowler is forced before the first delivery.
    // Reopened after a restart when the app was closed with the over-end picker up: with no
    // bowler change sent, the next ball landed on the server as a seventh ball of that over.
    var pickBowler by remember { mutableStateOf(restore?.awaitingBowler ?: false) }
    // The over's last ball is scored: the scorer confirms it (or undoes it) before the
    // next-bowler picker comes up, so a mis-tapped sixth ball can't roll the over silently.
    var confirmOverEnd by remember { mutableStateOf(restore?.confirmOverEnd ?: false) }
    // The six balls of the over just finished, shown in the over strip until CONFIRM -
    // the state itself has already rolled to the next, empty over.
    var finishedOver by remember { mutableStateOf(restore?.finishedOver ?: emptyList()) }
    // The scorer chose to change the bowler (tap on the bowling panel), not the over-end
    // prompt: the picker can be cancelled, and nothing about the over rolls.
    var voluntaryChange by remember { mutableStateOf(false) }
    // Mid-over, a reason is asked first (injury etc.); held for the change_bowler action.
    var askChangeReason by remember { mutableStateOf(false) }
    var changeReason by remember { mutableStateOf<String?>(null) }
    // Held so the innings 'start' action can carry the opening bowler's type too — that
    // spell is sent lazily on the first ball, long after the picker has closed.
    var pendingBowlerType by remember { mutableStateOf<String?>(null) }
    // Asked ONCE per bowler per match, not once per over. A scorer between overs has a
    // fielding side waiting on them, and a question they have already answered about
    // this bowler is the kind of friction that gets a feature switched off.
    val bowlerTypes = remember { mutableStateMapOf<String, String>() }
    var showLanguage by remember { mutableStateOf(false) }
    // The boundary waiting on a direction. Null when nothing is pending.
    var pendingShot by remember { mutableStateOf<String?>(null) }
    val shotPlotting = seed.shotPlotting
    val shotTypes = seed.shotTypes
    var pickingOpening by remember { mutableStateOf(false) }

    // Innings tracking. `transitioned` = the user started the 2nd innings in THIS session,
    // which is when batting/bowling sides swap to the second squads.
    var currentInnings by remember { mutableStateOf(restore?.innings ?: initialInnings.coerceAtLeast(1)) }
    // A restored chase swapped squads only if the match data still names the first
    // innings' batting side; once the server has the 2nd 'start', its data already swapped.
    var transitioned by remember { mutableStateOf(restore?.let { it.transitioned && it.dataBattingTeam == dataBattingTeam } ?: false) }
    var firstInningsTotal by remember { mutableStateOf(restore?.let { it.firstInningsTotal } ?: initialFirstInningsTotal) }
    var pendingSecondStart by remember { mutableStateOf(restore?.pendingSecondStart ?: false) }

    val activeBattingSquad = if (transitioned) secondBattingSquad else battingSquad
    val activeBowlingSquad = if (transitioned) secondBowlingSquad else bowlingSquad

    // Have we already locked in the opening bowler? (Resuming a live innings counts as yes.)
    var openingBowlerSet by remember { mutableStateOf(restore?.openingBowlerSet ?: (alreadyStarted || bowlingSquad.isEmpty())) }

    // Every change to the board is saved on the phone, so a killed app reopens on it.
    // The over-end picker is up (not a voluntary change, not the opening bowler's).
    val awaitingBowler = pickBowler && !voluntaryChange && !pickingOpening
    LaunchedEffect(state, history, currentInnings, firstInningsTotal, transitioned, openingBowlerSet, confirmOverEnd, finishedOver, pendingSecondStart, awaitingBowler) {
        onSnapshot(
            ScorerSnapshot(
                state = state, history = history.takeLast(60), innings = currentInnings,
                firstInningsTotal = firstInningsTotal, transitioned = transitioned,
                dataBattingTeam = dataBattingTeam, openingBowlerSet = openingBowlerSet,
                pendingSecondStart = pendingSecondStart, confirmOverEnd = confirmOverEnd,
                finishedOver = finishedOver, started = false,
                awaitingBowler = awaitingBowler,
            )
        )
    }

    // Force the opening-bowler chooser the moment a fresh innings is opened.
    LaunchedEffect(Unit) {
        if (!openingBowlerSet && bowlingSquad.isNotEmpty()) {
            pickingOpening = true
            pickBowler = true
        }
    }

    // In the chase, the match is won the instant the target is passed.
    fun chaseWonAt(runs: Int) = currentInnings >= 2 && firstInningsTotal != null && runs > firstInningsTotal!!
    val chaseWon = chaseWonAt(state.runs)
    // "All out" depends on how many batters the side actually has — a 7-a-side gully team
    // is all out at 6 wickets, not 10. Fall back to 10 when no squad was entered (guests).
    val squadAllOut = activeBattingSquad.size.takeIf { it >= 2 }?.let { (it - 1).coerceIn(1, 10) }
    // Last man stands: the lone batter is the side's last wicket, one later than usual.
    val allOutWickets = (squadAllOut ?: 10) + if (state.lastMan) 1 else 0
    // The wicket that leaves one batter: carry on with them, or close the innings.
    var askLastMan by remember { mutableStateOf(false) }
    // Innings is done once the over quota is bowled, the side is all out, or the chase is won.
    val inningsDone = state.balls >= state.maxOvers * 6 || state.wickets >= allOutWickets || chaseWon
    // The last over's sixth ball waits for CONFIRM like every other over, so a mis-tapped
    // final ball can still be undone before the innings (or the match) closes on it.
    val inningsOver = inningsDone && !confirmOverEnd
    // After the 1st innings closes (but not a won chase), the scorer rolls into the chase.
    val canStartSecondInnings = inningsOver && currentInnings < 2

    // The match is over when the second innings is. Only a finish scored HERE hands off to
    // the rewards — reopening an already-finished match must not replay it every time.
    val matchOver = currentInnings >= 2 && inningsOver
    val overWhenOpened = remember { matchOver }
    LaunchedEffect(matchOver) {
        if (matchOver && !overWhenOpened) onMatchOver()
    }

    fun startSecondInnings() {
        firstInningsTotal = state.runs
        val s = secondBattingSquad.getOrNull(0)?.name?.takeIf { it.isNotBlank() } ?: "Batter 1"
        val ns = secondBattingSquad.getOrNull(1)?.name?.takeIf { it.isNotBlank() } ?: "Batter 2"
        state = state.copy(
            runs = 0, wickets = 0, balls = 0,
            striker = ScorerBatter(s, 0, 0),
            nonStriker = ScorerBatter(ns, 0, 0),
            bowler = ScorerBowler("Bowler", 0, 0, 0),
            thisOver = emptyList(),
            spells = emptyMap(),
            lastMan = false,
        )
        history = emptyList()
        currentInnings = 2
        transitioned = true
        awaitingBall = true
        ballInPlay = false
        // Force the opening bowler for the chase; the 'start' is sent once he's chosen.
        openingBowlerSet = false
        pendingSecondStart = true
        if (secondBowlingSquad.isNotEmpty()) {
            pickingOpening = true
            pickBowler = true
        } else {
            // No squad to pick from — start immediately with a placeholder bowler.
            openingBowlerSet = true
            pendingSecondStart = false
            onStartSecondInnings(s, ns, "Bowler")
        }
    }

    // Apply the wicket once the incoming batsman is chosen, then roll the over if it ended.
    fun finishWicket(newBatsman: SquadMember?, lastMan: Boolean = false) {
        history = history + state
        val before = state.balls
        val runOut = pendingDismissal == "runout"
        // Runs completed before a run-out: off the bat, the striker's and the bowler's.
        val ran = if (runOut) pendingRunOutRuns else 0
        // Who is out, by who was where when the ball was bowled.
        val ballStrikerOut = !(runOut && pendingOutRole == "non_striker")
        val outName = if (ballStrikerOut) state.striker.name else state.nonStriker.name
        val willBeAllOut = !lastMan && state.wickets + 1 >= allOutWickets
        // When the side is all out there's no incoming batter; keep the crease as-is.
        val newName = if (willBeAllOut) outName else (newBatsman?.name?.takeIf { it.isNotBlank() } ?: "New Batter")
        // A run-out is the fielders' wicket, never the bowler's (as the server counts it).
        val bowlerWicket = if (runOut) 0 else 1
        val afterBall = state.copy(
            runs = state.runs + ran,
            wickets = (state.wickets + 1).coerceAtMost(allOutWickets + if (lastMan) 1 else 0),
            balls = state.balls + 1,
            bowler = state.bowler.copy(balls = state.bowler.balls + 1, runs = state.bowler.runs + ran, wickets = state.bowler.wickets + bowlerWicket),
            striker = state.striker.copy(runs = state.striker.runs + ran, balls = state.striker.balls + 1),
            thisOver = state.thisOver + "W",
            dismissed = if (outName.isNotBlank()) state.dismissed + outName else state.dismissed
        )
        // An odd number run → the batters crossed. The server reads `out_role` as the end
        // AFTER that crossing, exactly like this: swap first, then refill the out batter's end.
        val crossed = ran % 2 == 1 && !state.lastMan
        val swapped = if (crossed) afterBall.copy(striker = afterBall.nonStriker, nonStriker = afterBall.striker) else afterBall
        val outAtStrikerEnd = ballStrikerOut != crossed
        // Last man stands: the batter left at the other end takes strike, alone, for good.
        val survivor = if (outAtStrikerEnd) swapped.nonStriker else swapped.striker
        var next = when {
            lastMan -> swapped.copy(striker = survivor, nonStriker = ScorerBatter("", 0, 0), lastMan = true)
            outAtStrikerEnd -> swapped.copy(striker = ScorerBatter(newName, 0, 0))
            else -> swapped.copy(nonStriker = ScorerBatter(newName, 0, 0))
        }
        if (next.balls > 0 && next.balls % 6 == 0) {
            finishedOver = afterBall.thisOver
            next = if (next.lastMan) next.copy(thisOver = emptyList())
                else next.copy(striker = next.nonStriker, nonStriker = next.striker, thisOver = emptyList())
        }
        state = next
        val incoming = if (lastMan) memberFor(activeBattingSquad, survivor.name) ?: SquadMember(id = "", name = survivor.name)
            else newBatsman
        onWicket(incoming, pendingDismissal, pendingFielder, if (outAtStrikerEnd) "striker" else "non_striker", ran, lastMan)
        pickBatsman = false
        ballInPlay = false
        awaitingBall = true
        val closedOtherwise = next.wickets >= allOutWickets + (if (lastMan) 1 else 0) || chaseWonAt(next.runs)
        if (next.balls > before && next.balls % 6 == 0 && !closedOtherwise) {
            confirmOverEnd = true
        }
    }

    // Extra + runs built by dragging keys into the box beside the over.
    val combo = remember { ComboDrag() }

    fun confirmOver() {
        confirmOverEnd = false
        // The innings' last over: confirming it closes the innings, no next bowler.
        if (inningsDone) return
        if (activeBowlingSquad.isNotEmpty()) pickBowler = true else onBowlerChange(null, null, null, false)
    }

    fun apply(evIn: String, shot: ShotPlot? = null, asked: Boolean = false) {
        // A wide or no-ball takes the match rules in force now (the settings sheet).
        val ev = if (evIn == "UNDO") evIn else stampExtra(evIn, state.rules)
        if (ev == "UNDO") {
            // Nothing left to take back on the phone: send nothing. An undo sent anyway took
            // back something on the server (a chase's 'start', a ball beyond the saved history)
            // that the scorer's board still showed.
            val previous = history.lastOrNull() ?: run {
                // A BALL already signalled still gets called off for the viewers.
                if (ballInPlay) { ballInPlay = false; onDelivery(state, true) }
                awaitingBall = false
                return
            }
            confirmOverEnd = false
            // Taking a ball back never takes back a settings change made since.
            state = previous.copy(rules = state.rules, maxOvers = state.maxOvers)
            history = history.dropLast(1)
            onEvent("UNDO", state, null)
            // Straight to the keypad to re-enter the corrected ball. No BALL first: a
            // correction must not show viewers a delivery that never happened. The undo
            // also ends any ball in play server-side.
            ballInPlay = false
            awaitingBall = false
            return
        }
        // Block scoring once the innings is complete (over quota / all out / chase won).
        if (inningsDone) {
            val msg = if (chaseWon) "Match won — target chased." else "Innings complete — ${state.maxOvers} overs."
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            return
        }
        // No ball can be scored until a bowler is chosen for a fresh innings.
        if (!openingBowlerSet) {
            pickingOpening = true
            pickBowler = true
            Toast.makeText(ctx, "Select the opening bowler first.", Toast.LENGTH_SHORT).show()
            return
        }
        if (ev == "OUT") {
            // Ask HOW out first; the new-batsman step follows.
            pickDismissal = true
            return
        }
        // A boundary asks where it went, once, before it is scored. `zone` being non-null
        // means that question has already been answered (or skipped with -1), so this does
        // not loop.
        // The match settings can also ask on dot balls and on 1s, 2s and 3s.
        val asksHere = ev == "4" || ev == "6" ||
            (ev == "0" && state.rules.wwDots) || (ev in setOf("1", "2", "3") && state.rules.wwRuns)
        val boundary = ev == "4" || ev == "6"
        if (asksHere && shot == null && !asked &&
            (shotPlotting || (boundary && shotTypes && state.rules.shotTypes))) {
            pendingShot = ev
            return
        }
        history = history + state
        val before = state.balls
        // The same ball scored as if mid-over, so its token lands in the list un-rolled.
        if (state.balls % 6 == 5) finishedOver = reduce(state.copy(balls = 1), ev).thisOver
        val next = reduce(state, ev)
        state = next
        onEvent(ev, next, shot)
        ballInPlay = false
        awaitingBall = true
        // A legal delivery just completed the over → bring on a new bowler (and roll the
        // over). Skip the prompt when that ball also ended the innings.
        // ...the innings' last over included; only an all-out or a won chase closes at once.
        val closedOtherwise = next.wickets >= allOutWickets || chaseWonAt(next.runs)
        if (next.balls > before && next.balls % 6 == 0 && !closedOtherwise) {
            confirmOverEnd = true
        }
    }

    pendingShot?.let { shot ->
        WagonZonePicker(
            shot = shot,
            askZone = shotPlotting,
            // Naming the stroke: boundaries only, and only while the setting is on.
            askStroke = shotTypes && state.rules.shotTypes && (shot == "4" || shot == "6"),
            box = state.boxGround || seed.boxGround,
            onDone = { plot ->
                pendingShot = null
                // A full skip scores exactly as before, with nothing attached and no second prompt.
                apply(shot, plot, asked = true)
            },
        )
    }

    // Continues a wicket once the fielder question is settled (asked or skipped).
    fun continueWicket() {
        val willBeAllOut = state.wickets + 1 >= allOutWickets
        // The wicket that leaves ONE batter (a real squad, not the guest fallback): gully
        // cricket often lets them bat on alone, so ask instead of closing the innings.
        if (willBeAllOut && !state.lastMan && squadAllOut != null) {
            askLastMan = true
            return
        }
        // Last wicket → no new batter to pick; close the innings straight away.
        if (!willBeAllOut && activeBattingSquad.isNotEmpty()) pickBatsman = true else finishWicket(null)
    }

    // Is a camera paired? Re-asked on a slow cadence, and at once when the devices sheet
    // closes — that is where a camera gets paired or removed.
    LaunchedEffect(matchId, showDevices) {
        if (matchId.isBlank() || showDevices) return@LaunchedEffect
        val deviceRepo = com.haraan.app.data.MatchDeviceRepository()
        while (true) {
            val token = TokenStore.getSignedInToken(ctx)
            if (token != null) {
                runCatching { deviceRepo.devices(token, matchId) }.onSuccess { devices ->
                    cameraLive = devices.any { it.isFilming }
                    // With another camera filming, the clips come from that one: nothing to fix.
                    cameraCannotFilm = !cameraLive && devices.any { it.isLive && it.cannotFilm }
                }
            }
            kotlinx.coroutines.delay(20_000)
        }
    }

    if (showReview) {
        LastBallReviewSheet(matchId = matchId, onDismiss = { showReview = false })
    }

    if (showClips) {
        MatchClipsSheet(matchId = matchId, onDismiss = { showClips = false })
    }

    if (showDevices) {
        MatchDevicesSheet(
            matchId = matchId,
            onDismiss = { showDevices = false },
            onOpenClips = { showDevices = false; showClips = true },
        )
    }

    if (pickDismissal) {
        DismissalPicker(
            onPick = { type ->
                pendingDismissal = type
                pendingFielder = null
                pendingOutRole = "striker"
                pendingRunOutRuns = 0
                pickDismissal = false
                // A run-out: how many runs they completed first, then which batter went.
                if (type == "runout") {
                    pickRunOutRuns = true
                    return@DismissalPicker
                }
                // Only three dismissals have a fielder to name. Asking after a bowled
                // one would be a question with no right answer, and the scorer is
                // standing at the boundary with a game waiting on them.
                val fielded = type == "caught" || type == "runout" || type == "stumped"
                if (fielded && activeBowlingSquad.isNotEmpty()) pickFielder = true else continueWicket()
            }
        )
    }

    if (pickRunOutRuns) {
        RunOutRunsPicker(
            onPick = { n ->
                pendingRunOutRuns = n
                pickRunOutRuns = false
                if (state.lastMan) {
                    // Batting alone, the lone batter is the only one who can be run out.
                    pendingOutRole = "striker"
                    if (activeBowlingSquad.isNotEmpty()) pickFielder = true else continueWicket()
                } else {
                    pickRunOutBatter = true
                }
            },
            onBack = {
                pickRunOutRuns = false
                pickDismissal = true
            },
        )
    }

    if (pickRunOutBatter) {
        RunOutBatterPicker(
            striker = state.striker.name,
            nonStriker = state.nonStriker.name,
            onPick = { role ->
                pendingOutRole = role
                pickRunOutBatter = false
                if (activeBowlingSquad.isNotEmpty()) pickFielder = true else continueWicket()
            },
            onBack = {
                // Back to "how many runs".
                pickRunOutBatter = false
                pickRunOutRuns = true
            },
        )
    }

    if (pickFielder) {
        FielderPicker(
            squad = activeBowlingSquad,
            dismissal = pendingDismissal,
            onPick = { member ->
                pendingFielder = member
                pickFielder = false
                continueWicket()
            },
            onSkip = {
                // Skipping is a real answer in gully cricket — a run-out off a deflection
                // often has no one player to credit. The wicket still stands; only the
                // fielding line goes unclaimed.
                pendingFielder = null
                pickFielder = false
                continueWicket()
            },
        )
    }

    if (pickBatsman) {
        BatsmanPicker(
            squad = activeBattingSquad,
            atCrease = setOf(state.striker.name, state.nonStriker.name),
            dismissed = state.dismissed,
            onPick = { member -> finishWicket(member) }
        )
    }

    if (askLastMan) {
        // Who is left standing once this wicket falls (a run-out may take either end).
        val outIsNonStriker = pendingDismissal == "runout" && pendingOutRole == "non_striker"
        val survivor = if (outIsNonStriker) state.striker else state.nonStriker
        val goingOut = if (outIsNonStriker) state.nonStriker.name else state.striker.name
        LastManPrompt(
            survivor = survivor,
            survivorMember = memberFor(activeBattingSquad, survivor.name),
            // Everyone out once this wicket stands, in batting order: the squad's order,
            // which is the order they were picked from.
            out = (state.dismissed + goingOut).filter { it.isNotBlank() }.distinct()
                .map { name -> name to memberFor(activeBattingSquad, name) },
            scoreAfter = "${state.runs + (if (pendingDismissal == "runout") pendingRunOutRuns else 0)}/${state.wickets + 1}",
            onContinue = { askLastMan = false; finishWicket(null, lastMan = true) },
            onComplete = { askLastMan = false; finishWicket(null) },
            // Backing out cancels the wicket itself: nothing has been scored yet.
            onDismiss = { askLastMan = false },
        )
    }

    if (pickChangeBatsman) {
        BatsmanPicker(
            squad = activeBattingSquad,
            atCrease = setOf(state.striker.name, state.nonStriker.name),
            dismissed = state.dismissed,
            tag = "CHANGE BATTER", headline = "Replace this batter", tagColor = ScTeal,
            dismissable = true, onDismiss = { pickChangeBatsman = false },
            onPick = { member ->
                if (changeRole == "striker") state = state.copy(striker = ScorerBatter(member.name, 0, 0))
                else state = state.copy(nonStriker = ScorerBatter(member.name, 0, 0))
                onChangeBatsman(changeRole, member)
                pickChangeBatsman = false
            }
        )
    }

    // Second confirmation before swapping a batter that was tapped by name.
    confirmChangeRole?.let { role ->
        val current = if (role == "striker") state.striker else state.nonStriker
        ChangeBatterConfirm(
            batterName = current.name,
            hasFaced = current.balls > 0,
            onConfirm = {
                changeRole = role
                pickChangeBatsman = true
                confirmChangeRole = null
            },
            onDismiss = { confirmChangeRole = null },
        )
    }

    // Language switch, the same dialog the match-detail header opens - the scorer is one
    // of only two screens localised so far, so it belongs here more than most.
    if (showLanguage) {
        com.haraan.app.ui.LanguageDialog(onDismiss = { showLanguage = false })
    }

    if (askChangeReason) {
        BowlerChangeReasonPicker(
            bowlerName = state.bowler.name,
            onPick = { reason ->
                askChangeReason = false
                changeReason = reason
                voluntaryChange = true
                pickBowler = true
            },
            onDismiss = { askChangeReason = false },
        )
    }

    if (pickBowler) {
        val voluntary = voluntaryChange && !pickingOpening
        BowlerPicker(
            squad = activeBowlingSquad,
            currentName = state.bowler.name,
            opening = pickingOpening,
            knownTypes = bowlerTypes,
            voluntary = voluntary,
            reason = changeReason,
            onDismiss = {
                pickBowler = false
                voluntaryChange = false
                changeReason = null
            },
            onPick = { member, bowlerType ->
                // A change the scorer made after the innings got going is one undo step,
                // matching the server, whose undo pops the change_bowler action.
                val undoStep = voluntary && (state.balls > 0 || state.thisOver.isNotEmpty())
                if (undoStep) history = history + state
                // Bank the outgoing bowler's spell, and bring the new one on with theirs -
                // a bowler back for a second over carries on from their figures.
                val banked = if (state.bowler.name == "Bowler" && state.bowler.balls == 0) state.spells
                    else state.spells + (state.bowler.name to state.bowler)
                state = state.copy(
                    bowler = banked[member.name] ?: ScorerBowler(member.name, 0, 0, 0),
                    spells = banked
                )
                pendingBowlerType = bowlerType
                if (bowlerType != null) bowlerTypes[member.name] = bowlerType
                if (pickingOpening) {
                    // Opening bowler locked in.
                    openingBowlerSet = true
                    pickingOpening = false
                    if (pendingSecondStart) {
                        // 2nd innings: now that the opening bowler is chosen, persist the
                        // innings 'start' so the backend swaps the batting side.
                        pendingSecondStart = false
                        onStartSecondInnings(state.striker.name, state.nonStriker.name, member.name)
                    }
                    // Otherwise (1st innings) the 'start' is sent lazily on the first ball.
                } else {
                    onBowlerChange(member, bowlerType, if (voluntary) changeReason else null, undoStep)
                }
                pickBowler = false
                voluntaryChange = false
                changeReason = null
            }
        )
    }

    if (showSettings) {
        var saving by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        val chasing = currentInnings >= 2
        MatchSettingsSheet(
            overs = state.maxOvers,
            // The batting side can't be given fewer overs than it has already faced. In the
            // chase, not even exactly that: it would end the match from a settings screen
            // (ending early is Stop play, which records a result). The server says the same.
            minOvers = (if (chasing) state.balls / 6 + 1 else (state.balls + 5) / 6).coerceAtLeast(1),
            chasing = chasing,
            rules = state.rules,
            canPlot = shotPlotting,
            canNameShot = shotTypes,
            busy = saving,
            error = error,
            onDismiss = { if (!saving) showSettings = false },
            onSave = { overs, rules ->
                saving = true
                error = null
                // The innings had run its quota and the last over was confirmed: no bowler
                // was asked for, because there was no next over. Now there is.
                val quotaWasDone = state.balls >= state.maxOvers * 6 && !confirmOverEnd
                onSaveSettings(overs.takeIf { it != state.maxOvers }, rules.takeIf { it != state.rules }) { err ->
                    saving = false
                    if (err == null) {
                        state = state.copy(maxOvers = overs, rules = rules)
                        showSettings = false
                        val reopened = quotaWasDone && overs * 6 > state.balls &&
                            state.wickets < allOutWickets && !chaseWonAt(state.runs)
                        if (reopened) {
                            if (activeBowlingSquad.isNotEmpty()) pickBowler = true
                            else onBowlerChange(null, null, null, false)
                        }
                    } else {
                        error = err
                    }
                }
            },
        )
    }

    if (showEndMatch) {
        val battingSide = if (currentInnings >= 2) 3 - state.battedFirst else state.battedFirst
        val battingName = if (battingSide == 2) state.team2Name else state.team1Name
        val target = firstInningsTotal?.let { it + 1 }
        val situation = buildString {
            append("$battingName ${state.runs}/${state.wickets} (${oversText(state.balls)} of ${state.maxOvers} ov)")
            if (currentInnings >= 2 && target != null) {
                val need = (target - state.runs).coerceAtLeast(0)
                val left = (state.maxOvers * 6 - state.balls).coerceAtLeast(0)
                append(" · need $need off $left")
            } else if (currentInnings < 2) {
                append(" · 1st innings")
            }
        }
        StopPlaySheet(
            team1 = state.team1Name.ifBlank { state.team1Code.ifBlank { "Team 1" } },
            team2 = state.team2Name.ifBlank { state.team2Code.ifBlank { "Team 2" } },
            situation = situation,
            // Already paused: the sheet was opened from "End match" on the paused panel.
            canPause = pause == null,
            busy = ending || pauseBusy,
            onDismiss = { if (!ending && !pauseBusy) showEndMatch = false },
            onPause = { reason ->
                pauseBusy = true
                onSetPause(reason) { ok ->
                    pauseBusy = false
                    if (ok) {
                        pause = MatchPause(reason, System.currentTimeMillis())
                        showEndMatch = false
                    }
                }
            },
            onEnd = { outcome ->
                ending = true
                onEndMatch(outcome) { ok ->
                    ending = false
                    if (ok) showEndMatch = false
                }
            },
        )
    }

    // Play stopped: the keypad is covered until the scorer resumes (or ends it).
    val currentPause = pause
    if (currentPause != null && !showEndMatch) {
        PausedSheet(
            pause = currentPause,
            busy = pauseBusy,
            onResume = {
                pauseBusy = true
                onSetPause(null) { ok ->
                    pauseBusy = false
                    if (ok) pause = null
                }
            },
            onStopOptions = { showEndMatch = true },
            onBack = onBack,
        )
    }

    Column(Modifier.fillMaxSize().background(ScDark)) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScCircleIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", onClick = onBack)
            // Whoever is batting NOW. This used to be pinned to team 1's name for the whole
            // match, so the scorer's header still named the side that had already finished
            // batting once the chase began.
            val battingSide = if (currentInnings >= 2) 3 - state.battedFirst else state.battedFirst
            val battingName = if (battingSide == 2) state.team2Name else state.team1Name
            Text(
                battingName.ifBlank { state.title }, color = ScInk, fontSize = 17.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            // Both of these were dead: ScCircleIcon defaults onClick to {}, so the two
            // controls in the scorer's header had never done anything at all.
            // Attach another phone to this match — a camera down the pitch, a camera on
            // the bowler, and whatever the next assisted feature needs. Sits before Share
            // because it is about running THIS match, not about telling people about it.
            // End the match early — rain, light, people leaving. Without it a cut-short game
            // sat Live until the server abandoned it, and an abandoned game counts for no one.
            // Match settings: overs, what a wide / no-ball is worth, when to ask where it went.
            // A sheet, never a keypad page — the keypad stays exactly as the scorer knows it.
            if (!matchOver && rulesEditable) {
                ScCircleIcon(Icons.Outlined.Tune, "Match settings") { showSettings = true }
                Spacer(Modifier.width(10.dp))
            }
            if (!matchOver) {
                ScCircleIcon(Icons.Outlined.Flag, "Stop play") { showEndMatch = true }
                Spacer(Modifier.width(10.dp))
            }
            // Live commentary (Hero): the scorer's voice to everyone on the match screen.
            // Stays while on air even after the last ball, so End is always reachable.
            if (!matchOver || com.haraan.app.commentary.CommentaryBroadcaster.isOnAir(matchId)) {
                com.haraan.app.commentary.ScorerMicButton(
                    matchId = matchId,
                    matchTitle = state.title,
                    background = ScPanel,
                    ink = ScInk,
                )
                Spacer(Modifier.width(10.dp))
            }
            ScCircleIcon(Icons.Outlined.Add, "Add match device") { showDevices = true }
            Spacer(Modifier.width(10.dp))
            ScCircleIcon(Icons.Outlined.Share, "Share") {
                // A link to WATCH, not to score. This is what a scorer sends to the group
                // so people who aren't at the ground can follow the innings.
                val url = "https://haraan.app/gamehub/actionboard/match/$matchId"
                val text = "${state.title} — ${state.runs}/${state.wickets} (${oversText(state.balls)})" +
                    "\nWatch live on Haraan: $url"
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, text)
                }
                ctx.startActivity(android.content.Intent.createChooser(send, "Share match"))
            }
            Spacer(Modifier.width(10.dp))
            ScCircleIcon(Icons.Outlined.Translate, stringResource(R.string.language)) {
                showLanguage = true
            }
        }

        // On air: time, voice meter, listeners, Mute / End. Nothing when off air.
        com.haraan.app.commentary.OnAirStrip(matchId = matchId)

        // Offline: how much is saved on the phone. Nothing when everything is on the server.
        SyncLine(matchId = matchId)

        if (cameraCannotFilm && !matchOver) CameraCannotFilmLine { showDevices = true }

        // Hero score.
        //
        // Left-anchored and DENSE: what the score is, how far in, how fast, and what is
        // being chased — as a scoreboard prints it, figures on one line with no boxes. Four
        // grey pills in a row is the house style of dashboards with nothing to say.
        val crr = if (state.balls > 0) state.runs * 6.0 / state.balls else 0.0
        val ballsLeft = (state.maxOvers * 6 - state.balls).coerceAtLeast(0)
        val target = firstInningsTotal?.let { it + 1 }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    // The number turns over like a scoreboard plate when a run lands, rather
                    // than silently becoming a different number.
                    RollingFigure(state.runs, fontSize = 48.sp, color = ScInk)
                    Text(
                        "/", color = ScInk.copy(alpha = 0.35f), fontSize = 48.sp,
                        fontFamily = com.haraan.app.theme.ArchivoDisplay,
                    )
                    RollingFigure(state.wickets, fontSize = 48.sp, color = ScInk)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.padding(bottom = 9.dp)) {
                        Text(
                            oversText(state.balls), color = ScInk, fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                        )
                        Text(
                            "of ${state.maxOvers} overs", color = ScInk2, fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Every figure is derived from the innings on screen — nothing asserted.
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    when {
                        currentInnings >= 2 && target != null && !chaseWon && !inningsOver -> {
                            val need = (target - state.runs).coerceAtLeast(0)
                            val rrr = if (ballsLeft > 0) need * 6.0 / ballsLeft else 0.0
                            Figure("NEED", "$need off $ballsLeft", ScTeal)
                            Figure("REQ", String.format(java.util.Locale.US, "%.2f", rrr), ScTeal)
                            Figure("CRR", String.format(java.util.Locale.US, "%.2f", crr))
                        }
                        else -> {
                            Figure("CRR", String.format(java.util.Locale.US, "%.2f", crr))
                            Figure("BALLS LEFT", "$ballsLeft")
                        }
                    }
                }

                val statusLine = when {
                    chaseWon -> "Target chased · won by ${(allOutWickets - state.wickets).coerceAtLeast(0)} wickets" to ScOlive
                    canStartSecondInnings -> "1st innings complete · ${state.runs}/${state.wickets}" to ScOlive
                    inningsOver -> stringResource(R.string.innings_complete_fmt, state.maxOvers) to ScOlive
                    else -> state.toss to ScInk2
                }
                // Toss, ground and start on ONE quiet line. A scorer arriving at a phone left
                // on the bench confirms the fixture here before touching a key; it needs to be
                // findable, not to compete with the score.
                val fixture = listOfNotNull(
                    statusLine.first.takeIf { it.isNotBlank() && statusLine.second != ScOlive },
                    state.venue.takeIf { it.isNotBlank() },
                    state.startLabel.takeIf { it.isNotBlank() }
                ).joinToString("  ·  ")
                if (statusLine.second == ScOlive) {
                    Spacer(Modifier.height(8.dp))
                    Text(statusLine.first, color = ScOlive, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
                if (fixture.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        // One line: on a small phone a wrapped second line was taken straight out
                        // of the keypad's height.
                        fixture, color = ScInk2, fontSize = 11.5.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, lineHeight = 15.sp,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            // The batting side's crest, alone. The Haraan wordmark used to sit under it at
            // caption size, where it read as the TEAM's name ("Haroon") — a label under a
            // crest is always taken to be whose crest it is.
            val side = if (currentInnings >= 2) 3 - state.battedFirst else state.battedFirst
            TeamLogo(
                team = if (side == 2) state.team2Code else state.team1Code,
                logoUrl = if (side == 2) state.team2Logo else state.team1Logo,
                modifier = Modifier.size(60.dp)
            )
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(ScLine))

        // The crease. Tap a batter to change them (a confirmation is asked first).
        Crease(
            striker = state.striker,
            nonStriker = state.nonStriker,
            squad = activeBattingSquad,
            lastMan = state.lastMan,
            onTap = if (activeBattingSquad.isNotEmpty()) { role -> confirmChangeRole = role } else null,
            onSwap = if (ballInPlay || inningsOver || state.lastMan) null else {
                {
                    // An undo step only once the server has an action to pop for it.
                    val undoStep = state.balls > 0 || state.thisOver.isNotEmpty()
                    if (undoStep) history = history + state
                    state = state.copy(striker = state.nonStriker, nonStriker = state.striker)
                    onSwapStrike(undoStep)
                }
            },
        )

        // Bowler + this over (panel)
        Column(
            Modifier
                .fillMaxWidth()
                .background(ScPanel)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Tap the bowler to change them at any time. Before a ball of this over is
            // bowled it swaps straight away; once one has, the scorer says why (injury...).
            val canChangeBowler = openingBowlerSet && !inningsOver && activeBowlingSquad.isNotEmpty()
            Row(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = canChangeBowler) {
                        when {
                            confirmOverEnd -> confirmOver()
                            ballInPlay -> Toast.makeText(ctx, "Score this ball first, then change the bowler.", Toast.LENGTH_SHORT).show()
                            state.thisOver.isEmpty() -> {
                                changeReason = null
                                voluntaryChange = true
                                pickBowler = true
                            }
                            else -> askChangeReason = true
                        }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                val bowlerMember = memberFor(activeBowlingSquad, state.bowler.name)
                ScorerFace(state.bowler.name, bowlerMember?.avatar.orEmpty(), ScTeal, size = 42.dp, tier = com.haraan.app.ui.membership.MemberTier.fromBadge(bowlerMember?.memberBadge))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "BOWLING", color = ScInk2, fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp
                        )
                        if (canChangeBowler) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "CHANGE", color = ScTeal, fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            creaseName(state.bowler.name), color = ScInk, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (bowlerMember?.isVerified == true) {
                            Spacer(Modifier.width(5.dp))
                            VerifiedTick()
                        }
                    }
                }
                // The spell as a scorecard prints it. No maidens column: maidens are not
                // tracked, and a column of permanent zeros is a number made up.
                val b = state.bowler
                val econ = if (b.balls > 0) b.runs * 6.0 / b.balls else 0.0
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    SpellFigure("O", oversText(b.balls))
                    SpellFigure("R", "${b.runs}")
                    SpellFigure("W", "${b.wickets}", if (b.wickets > 0) ScRed else ScInk)
                    SpellFigure("ECON", if (b.balls > 0) String.format(java.util.Locale.US, "%.1f", econ) else "–")
                }
            }

            // The over before the one on screen, read off this innings' undo history: the
            // board at that over's first ball and at the next over's first ball. Wides at an
            // over's start count to it, as on a scorecard. Unknown (history trimmed after a
            // restart) shows nothing rather than a guess.
            val shownOver = if (confirmOverEnd) state.balls / 6 else state.balls / 6 + 1
            val lastOver = (shownOver - 1).takeIf { it >= 1 }?.let { k ->
                val seq = history + state
                val from = seq.firstOrNull { it.balls == 6 * (k - 1) }
                val to = seq.firstOrNull { it.balls == 6 * k }
                if (from != null && to != null) (to.runs - from.runs) to (to.wickets - from.wickets) else null
            }
            ThisOver(
                overNumber = shownOver,
                lastOver = lastOver,
                tokens = if (confirmOverEnd) finishedOver else state.thisOver,
                // Only while the keypad is up — at the BALL gate there is nothing to drag.
                combo = combo.takeIf { !(awaitingBall && !inningsOver && openingBowlerSet) && !canStartSecondInnings && !inningsOver },
            )
        }

        // The keypad TAKES the remaining height rather than being pushed down by a Spacer.
        // That spacer left a fifth of the screen as dead air above a row of thin keys - the
        // surest sign of a layout that has not decided what it is for. The keys now grow
        // into whatever the device gives them.
        val bottom = when {
            canStartSecondInnings -> BottomMode.SECOND_INNINGS
            awaitingBall && !inningsOver && openingBowlerSet -> BottomMode.GATE
            else -> BottomMode.KEYPAD
        }
        // The gate and the keypad are one surface changing state, not two screens swapped.
        // BALL hands over by the keypad rising into place (the result is what's next), and
        // a scored ball hands back by the keypad sinking away under the next BALL. Quick —
        // ~200ms — because this happens every delivery and must never make a scorer wait.
        AnimatedContent(
            targetState = bottom,
            transitionSpec = {
                if (targetState == BottomMode.KEYPAD) {
                    (slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 4 } + fadeIn(tween(160)))
                        .togetherWith(fadeOut(tween(110)) + scaleOut(tween(160), targetScale = 0.97f))
                } else {
                    (fadeIn(tween(200, delayMillis = 40)) + scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = 0.96f))
                        .togetherWith(slideOutVertically(tween(200)) { it / 5 } + fadeOut(tween(140)))
                }.using(androidx.compose.animation.SizeTransform(clip = false)) // a key dragged up to the combo box must not be cut off
            },
            label = "scorerBottom",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { mode ->
            when (mode) {
                BottomMode.SECOND_INNINGS -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
                    StartSecondInningsButton(onClick = ::startSecondInnings)
                }
                BottomMode.GATE -> BallGate(
                    nextBall = "${state.balls / 6}.${state.balls % 6 + 1}",
                    overDone = confirmOverEnd,
                    inningsEnds = inningsDone,
                    onConfirmOver = ::confirmOver,
                    bowler = creaseName(state.bowler.name),
                    striker = creaseName(state.striker.name),
                    lastBall = (if (confirmOverEnd) finishedOver else state.thisOver).lastOrNull(),
                    canUndo = history.isNotEmpty(),
                    showReview = cameraLive,
                    onReview = { showReview = true },
                    onBall = {
                        awaitingBall = false
                        ballInPlay = true
                        onDelivery(state, false)
                    },
                    onUndo = { apply("UNDO") },
                    modifier = Modifier.fillMaxSize(),
                )
                BottomMode.KEYPAD -> Column(Modifier.fillMaxSize()) {
                    if (ballInPlay) {
                        BallInPlayStrip(
                            bowler = creaseName(state.bowler.name),
                            striker = creaseName(state.striker.name),
                            // Box cricket is played in a net: no catches in the deep, no
                            // overthrows to the rope — the strip stays as it was.
                            moments = !(state.boxGround || seed.boxGround),
                            onMoment = onMoment,
                            onCancel = {
                                // Dead ball, aborted run-up: nothing was bowled. Viewers'
                                // animation stops and the scorer is back at BALL.
                                ballInPlay = false
                                awaitingBall = true
                                onDelivery(state, true)
                            },
                        )
                    }
                    Keypad(onKey = ::apply, modifier = Modifier.weight(1f), combo = combo)
                }
            }
        }
    }
}

private enum class BottomMode { GATE, KEYPAD, SECOND_INNINGS }

/**
 * Between balls: BALL (the bowler is running in — viewers see the delivery) or UNDO the
 * ball just scored. BALL is the big target because it is tapped every delivery; UNDO is
 * the rare correction and sits beside it, smaller, where a thumb reaching for BALL won't
 * land on it.
 *
 * It names the actual contest — "Pillai to Sandeep" at 3.5 — because that is what the
 * scorer is about to watch, and a generic "bowler running in" could be any ball of any
 * match. With nothing to undo and no camera, the side column is gone rather than greyed:
 * a dead slab a quarter of the screen wide is the loudest thing on a quiet screen.
 */
@Composable
private fun BallGate(
    nextBall: String,
    /** The over's last ball is scored: the big key becomes CONFIRM OVER. */
    overDone: Boolean = false,
    /** The over just finished was the innings' last: CONFIRM closes the innings. */
    inningsEnds: Boolean = false,
    onConfirmOver: () -> Unit = {},
    bowler: String,
    striker: String,
    lastBall: String?,
    canUndo: Boolean,
    onBall: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    /** A camera phone is paired: offer the last ball's clip. */
    showReview: Boolean = false,
    onReview: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xFFF8FAFC), ScKey)))
            .navigationBarsPadding()
            .padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (overDone) "OVER ${nextBall.substringBefore('.')} COMPLETE" else "NEXT DELIVERY", color = ScInk2, fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
            )
            Spacer(Modifier.width(8.dp))
            if (!overDone) Text(
                nextBall, color = ScInk, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
            )
        }
        Row(
            Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val matchup = if (bowler.isNotBlank() && striker.isNotBlank()) "$bowler to $striker" else "Tap as the bowler runs in"
            key(overDone) {
                BallKey(
                    matchup = if (overDone) {
                        if (inningsEnds) "Confirm the last ball to close the innings" else "Confirm the last ball, then pick the next bowler"
                    } else matchup,
                    title = if (overDone) "CONFIRM" else "BALL",
                    modifier = Modifier.weight(2.2f).fillMaxHeight(),
                ) {
                    if (overDone) {
                        scope.launch { cricketThud(context, Thud.TICK) }
                        onConfirmOver()
                    } else {
                        scope.launch { cricketThud(context, Thud.DELIVERY) }
                        onBall()
                    }
                }
            }
            // With a camera paired, REVIEW and UNDO share the right column — both are about
            // the ball just gone, and BALL keeps its full-height target for the next one.
            if (showReview || canUndo) {
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showReview) {
                        SideKey(
                            label = "REVIEW",
                            sub = "Watch last ball",
                            icon = Icons.Filled.PlayArrow,
                            live = true,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) {
                            scope.launch { cricketThud(context, Thud.TICK) }
                            onReview()
                        }
                    }
                    if (canUndo) {
                        SideKey(
                            label = "UNDO",
                            // The ball it will take back, so nobody undoes the wrong one.
                            sub = lastBall?.let { "Last: ${ballWord(it)}" } ?: "Last ball",
                            icon = Icons.AutoMirrored.Filled.Undo,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) {
                            scope.launch { cricketThud(context, Thud.UNDO) }
                            onUndo()
                        }
                    }
                }
            }
        }
    }
}

/** "4" → "four", "W" → "wicket" — how a scorer would say the ball out loud. */
private fun ballWord(token: String): String = comboOf(token)?.let { (k, n) ->
    when (k) {
        "WD" -> if (n == 0) "wide" else "wide + $n"
        "NB" -> if (n == 0) "no-ball" else "no-ball + $n"
        "BYE" -> "$n bye${if (n == 1) "" else "s"}"
        else -> "$n leg bye${if (n == 1) "" else "s"}"
    }
} ?: when (token.trim().uppercase()) {
    "0", "•" -> "dot"
    "4" -> "four"
    "6" -> "six"
    "W" -> "wicket"
    "WD" -> "wide"
    "NB" -> "no-ball"
    else -> token.trim().lowercase()
}

/**
 * BALL, built like a physical key: a face sitting on a darker base, which it travels down
 * into under the thumb and springs back out of. A flat colour that only shrinks reads as a
 * picture of a button; one with travel reads as something you pressed.
 *
 * The ball on it turns slowly while waiting — the only motion on the gate, so the eye knows
 * where the next tap goes — and on the tap it is released: it shoots up and away as the
 * keypad rises, which is the delivery leaving the bowler's hand.
 */
@Composable
private fun BallKey(
    matchup: String,
    modifier: Modifier,
    title: String = "BALL",
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // One tap per gate. The key is leaving with the transition; a second tap during those
    // 200ms must not send a second BALL.
    var released by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val travel by animateDpAsState(
        targetValue = if (pressed || released) 5.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 1400f),
        label = "ballTravel"
    )
    val spinT = androidx.compose.animation.core.rememberInfiniteTransition(label = "ballIdle")
    val spin by spinT.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(5200, easing = androidx.compose.animation.core.LinearEasing)
        ),
        label = "ballSpin"
    )
    val flight = remember { androidx.compose.animation.core.Animatable(0f) }

    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1E3A8A))
            .clickable(interactionSource = interaction, indication = null, enabled = !released) {
                released = true
                // The feel and the signal go at once; the ball's flight is only the picture
                // of it and never holds the scorer up.
                onClick()
                scope.launch {
                    flight.animateTo(1f, tween(260, easing = androidx.compose.animation.core.FastOutLinearInEasing))
                }
            },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(bottom = 5.dp)
                .offset(y = travel)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        if (pressed) listOf(Color(0xFF2563EB), Color(0xFF1D4ED8))
                        else listOf(Color(0xFF3B82F6), ScTeal)
                    )
                )
                // A hairline of light along the top edge — the face catching the sky.
                .border(
                    1.dp,
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.Transparent)),
                    RoundedCornerShape(20.dp)
                ),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CricketBall(
                spin = spin,
                modifier = Modifier
                    .size(46.dp)
                    .graphicsLayer {
                        val t = flight.value
                        translationY = -t * size.height * 2.4f
                        scaleX = 1f - t * 0.45f
                        scaleY = 1f - t * 0.45f
                        alpha = 1f - t
                    }
            )
            Spacer(Modifier.height(14.dp))
            Text(
                title, color = Color.White,
                fontSize = 30.sp, fontWeight = FontWeight.Normal, letterSpacing = 4.sp,
                fontFamily = com.haraan.app.theme.ArchivoDisplay,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                matchup, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                fontWeight = FontWeight.Medium, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

/**
 * A white ball with a real seam: two stitched lines curving across it, turning with
 * [spin]. Drawn, not an emoji — it's the one object on the screen that IS cricket.
 */
@Composable
private fun CricketBall(spin: Float, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val r = size.minDimension / 2f
        // Shadow first, so the ball sits in the key rather than being stuck on it.
        drawCircle(Color.Black.copy(alpha = 0.2f), radius = r, center = center.copy(y = center.y + r * 0.12f))
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White, Color(0xFFD6E0F0)),
                center = center.copy(x = center.x - r * 0.35f, y = center.y - r * 0.35f),
                radius = r * 1.6f,
            ),
            radius = r,
        )
        rotate(spin, pivot = center) {
            val stitch = androidx.compose.ui.graphics.drawscope.Stroke(
                width = r * 0.08f,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(r * 0.13f, r * 0.09f)),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
            // Two parallel arcs a little off-centre: a seam seen at an angle.
            for (dx in listOf(-0.12f, 0.12f)) {
                drawArc(
                    color = ScTeal,
                    startAngle = -58f, sweepAngle = 116f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(center.x - r * 2.55f + dx * r, center.y - r * 1.15f),
                    size = androidx.compose.ui.geometry.Size(r * 2.3f, r * 2.3f),
                    style = stitch,
                )
            }
        }
    }
}

/** REVIEW / UNDO: tonal, with a glyph, and giving under the thumb like the keypad keys. */
@Composable
private fun SideKey(
    label: String,
    sub: String,
    icon: ImageVector,
    modifier: Modifier,
    live: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 900f),
        label = "sideScale"
    )
    val bg by animateColorAsState(
        targetValue = if (pressed) ScTeal.copy(alpha = 0.16f) else ScPanel,
        label = "sideBg"
    )
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, if (pressed) ScTeal.copy(alpha = 0.6f) else Color(0xFFCBD5E1), RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        if (live) {
            // The camera is actually checking in — green is "live", as everywhere else.
            Row(
                Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF16A34A)))
                Spacer(Modifier.width(4.dp))
                Text("CAM", color = ScInk2, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
            }
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(ScTeal.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = ScTeal, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(label, color = ScInk, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(1.dp))
            Text(
                sub, color = ScInk2, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Over the keypad while a ball is in play: who is bowling to whom, how long viewers have
 * been watching the run-up, and a way out. The clock matters — a ball "in play" for 40s
 * means the scorer forgot to enter it, and viewers are staring at a looping delivery.
 */
@Composable
private fun BallInPlayStrip(
    bowler: String,
    striker: String,
    onCancel: () -> Unit,
    moments: Boolean = false,
    onMoment: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "inPlay")
    val ring by pulse.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(1100, easing = androidx.compose.animation.core.LinearOutSlowInEasing)
        ),
        label = "ring"
    )
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1_000)
            seconds++
        }
    }
    val stale = seconds >= 30
    val bg by animateColorAsState(
        if (stale) Color(0xFFFFF7ED) else ScTeal.copy(alpha = 0.07f), label = "inPlayBg"
    )
    // The moment last sent for this ball. The strip lives for one ball, so it starts empty.
    var sent by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().background(bg)) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A dot sending out a ring, like a radar blip: live, without blinking at the scorer.
        Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(18.dp)
                    .graphicsLayer {
                        scaleX = 0.35f + ring * 0.65f
                        scaleY = 0.35f + ring * 0.65f
                        alpha = 1f - ring
                    }
                    .clip(CircleShape)
                    .background(ScTeal.copy(alpha = 0.5f))
            )
            Box(Modifier.size(7.dp).clip(CircleShape).background(ScTeal))
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "BALL IN PLAY", color = ScTeal, fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (seconds > 59) "1:00+" else "0:%02d".format(seconds),
                    color = if (stale) ScSix else ScInk2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }
            Text(
                when {
                    stale -> "Viewers are waiting — enter the result"
                    bowler.isNotBlank() && striker.isNotBlank() -> "$bowler to $striker"
                    else -> "Tap the result"
                },
                color = ScInk, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        Text(
            "Dead ball", color = ScInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(ScPanel)
                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(50))
                .clickable {
                    scope.launch { cricketThud(context, Thud.TICK) }
                    onCancel()
                }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
    if (moments) {
        // What is happening to the ball, told to viewers as it happens — the result still
        // comes from the keypad below. One tap; a second moment replaces the first.
        // One strip cut into equal cells, in the keypad's own ink and hairline: a row of
        // differently coloured pills read as decoration, not as keys on a scoring pad.
        val d = androidx.compose.ui.platform.LocalDensity.current
        val cellText = with(d) { 11.5.dp.toSp() }
        val shape = RoundedCornerShape(10.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                .height(IntrinsicSize.Min)
                .clip(shape)
                .background(Color.White)
                .border(1.dp, Color(0xFFCBD5E1), shape),
        ) {
            BallMoment.entries.forEachIndexed { i, m ->
                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFFE2E8F0)))
                val on = sent == m.key
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (on) ScInk else Color.Transparent)
                        .clickable {
                            if (sent == m.key) return@clickable
                            scope.launch { cricketThud(context, Thud.TICK) }
                            sent = m.key
                            onMoment(m.key)
                        }
                        .padding(horizontal = 2.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        m.short,
                        color = if (on) Color.White else ScInk,
                        fontSize = cellText, lineHeight = cellText * 1.15f,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
    }
}

/** A moment on the ball in play, as the scorer names it and viewers see it. */
internal enum class BallMoment(val key: String, val label: String, val caption: String, val color: Color, val short: String) {
    AIR("air", "In the air", "BALL IN AIR", Color(0xFF2563EB), "In air"),
    DROPPED("dropped", "Catch dropped", "CATCH DROPPED", Color(0xFFDC2626), "Dropped"),
    MISFIELD("misfield", "Misfield", "MISFIELD", Color(0xFFD97706), "Misfield"),
    OVERTHROW("overthrow", "Overthrow", "OVERTHROW", Color(0xFFD97706), "Overthrow"),
    BEATEN("beaten", "Beaten", "BEATEN", Color(0xFF475569), "Beaten"),
    RUNOUT_MISSED("runout_missed", "Run-out missed", "RUN-OUT MISSED", Color(0xFFDC2626), "Run-out missed");

    companion object {
        fun of(key: String?): BallMoment? = entries.firstOrNull { it.key == key }
    }
}

@Composable
private fun StartSecondInningsButton(onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(ScKey)
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ScTeal)
                .clickable(onClick = onClick)
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.SportsCricket, null, tint = ScInk, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.start_second_innings), color = ScInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * A number that turns over like a scoreboard plate: the old value slides out, the new one
 * in, upward when it grows and downward on an undo. The count going UP is something you
 * see happen, not a digit that is quietly different next time you look.
 */
@Composable
private fun RollingFigure(value: Int, fontSize: androidx.compose.ui.unit.TextUnit, color: Color) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) { if (up) it else -it } + fadeIn(tween(120)))
                .togetherWith(slideOutVertically(tween(160)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(100)))
                .using(androidx.compose.animation.SizeTransform(clip = true))
        },
        label = "rollingFigure",
    ) { v ->
        Text(
            "$v", color = color, fontSize = fontSize,
            fontFamily = com.haraan.app.theme.ArchivoDisplay,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

/** A labelled figure on the score line: small caps label, the value in ink. No box. */
@Composable
private fun Figure(label: String, value: String, accent: Color = ScInk) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = ScInk2, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
        Spacer(Modifier.width(6.dp))
        Text(
            value, color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

/** One column of the bowler's spell: the scorecard's own heading over its value. */
@Composable
private fun SpellFigure(label: String, value: String, color: Color = ScInk) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = ScInk2, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
        Spacer(Modifier.height(2.dp))
        Text(
            value, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

/**
 * The two batters, and which of them is on strike.
 *
 * The batters stay where they stand. The old layout always drew the striker on the left,
 * so every single swapped the two players across the screen — the eye had to re-find
 * both names after every odd run. Now each keeps their side (a new batter takes the
 * departed one's place) and the STRIKE moves: a lit plate slides across to whoever faces
 * next. Crossing for a run is the one thing on this row that should move, so it does.
 */
@Composable
private fun Crease(
    striker: ScorerBatter,
    nonStriker: ScorerBatter,
    squad: List<SquadMember>,
    onTap: ((role: String) -> Unit)?,
    /** Swap who is on strike: a missed single, a wrong rotation. */
    onSwap: (() -> Unit)? = null,
    /** Last man stands: one batter, alone, always on strike. */
    lastMan: Boolean = false,
) {
    if (lastMan) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .height(IntrinsicPlateHeight)
                .clip(RoundedCornerShape(16.dp))
                .background(ScTeal.copy(alpha = 0.07f))
                .border(1.dp, ScTeal.copy(alpha = 0.22f), RoundedCornerShape(16.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CreaseBatter(
                b = striker, onStrike = true, mirrored = false,
                member = memberFor(squad, striker.name),
                onClick = onTap?.let { tap -> { tap("striker") } },
                modifier = Modifier.weight(1f),
            )
            Column(Modifier.padding(end = 16.dp), horizontalAlignment = Alignment.End) {
                Text("LAST MAN", color = ScTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Batting alone", color = ScInk2, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
        }
        return
    }
    // Which name stands on which side. Plain memory, not state: it is a pure function of
    // the names seen so far, recomputed deterministically on every composition.
    val sides = remember { arrayOf(striker.name, nonStriker.name) }
    val names = listOf(striker.name, nonStriker.name)
    when {
        striker.name == nonStriker.name -> { sides[0] = striker.name; sides[1] = nonStriker.name }
        sides[0] in names && sides[1] in names && sides[0] != sides[1] -> Unit
        sides[0] in names -> sides[1] = names.first { it != sides[0] }
        sides[1] in names -> sides[0] = names.first { it != sides[1] }
        else -> { sides[0] = striker.name; sides[1] = nonStriker.name }
    }
    val strikerLeft = striker.name == sides[0]
    val left = if (strikerLeft) striker else nonStriker
    val right = if (strikerLeft) nonStriker else striker

    val plate by animateFloatAsState(
        targetValue = if (strikerLeft) 0f else 1f,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
        label = "strikePlate"
    )

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        val half = maxWidth / 2
        // The lit plate under the striker.
        Box(
            Modifier
                .offset(x = half * plate)
                .width(half)
                .height(IntrinsicPlateHeight)
                .padding(horizontal = 2.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ScTeal.copy(alpha = 0.07f))
                .border(1.dp, ScTeal.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
        )
        Row(Modifier.fillMaxWidth().height(IntrinsicPlateHeight), verticalAlignment = Alignment.CenterVertically) {
            CreaseBatter(
                b = left, onStrike = strikerLeft, mirrored = false,
                member = memberFor(squad, left.name),
                onClick = onTap?.let { tap -> { tap(if (strikerLeft) "striker" else "nonStriker") } },
                modifier = Modifier.weight(1f),
            )
            CreaseBatter(
                b = right, onStrike = !strikerLeft, mirrored = true,
                member = memberFor(squad, right.name),
                onClick = onTap?.let { tap -> { tap(if (strikerLeft) "nonStriker" else "striker") } },
                modifier = Modifier.weight(1f),
            )
        }
        if (onSwap != null) {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(1.dp, ScTeal.copy(alpha = 0.35f), CircleShape)
                    .clickable {
                        scope.launch { cricketThud(context, Thud.TICK) }
                        onSwap()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.SwapHoriz, contentDescription = "Swap strike",
                    tint = ScTeal, modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

private val IntrinsicPlateHeight = 84.dp

@Composable
private fun CreaseBatter(
    b: ScorerBatter,
    onStrike: Boolean,
    mirrored: Boolean,
    member: SquadMember?,
    onClick: (() -> Unit)?,
    modifier: Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.97f else 1f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "batterPress"
    )
    val nameColor by animateColorAsState(if (onStrike) ScTeal else ScInk, label = "batterName")

    val face: @Composable () -> Unit = {
        ScorerFace(b.name, member?.avatar.orEmpty(), if (onStrike) ScTeal else ScInk2, size = 46.dp, tier = com.haraan.app.ui.membership.MemberTier.fromBadge(member?.memberBadge))
    }
    val text: @Composable () -> Unit = {
        Column(horizontalAlignment = if (mirrored) Alignment.End else Alignment.Start) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onStrike && mirrored) BatGlyph()
                Text(
                    creaseName(b.name), color = nameColor, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 104.dp)
                )
                if (member?.isVerified == true) VerifiedTick(12.dp)
                if (onStrike && !mirrored) BatGlyph()
            }
            Row(verticalAlignment = Alignment.Bottom) {
                RollingFigure(b.runs, fontSize = 22.sp, color = ScInk)
                Text(
                    " (${b.balls})", color = ScInk2, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 3.dp),
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }
            Text(
                if (b.balls > 0) "SR " + String.format(java.util.Locale.US, "%.1f", b.runs * 100.0 / b.balls) else "Yet to face",
                color = ScInk2, fontSize = 10.5.sp, fontWeight = FontWeight.Medium,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }

    Row(
        modifier
            .fillMaxHeight()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 10.dp),
        horizontalArrangement = if (mirrored) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mirrored) { text(); Spacer(Modifier.width(10.dp)); face() }
        else { face(); Spacer(Modifier.width(10.dp)); text() }
    }
}

/**
 * A small cricket bat beside the striker's name, leaning as a bat rests against a
 * batter's pad: a long blade with a square shoulder and a thin handle. Drawn upright it
 * read as a bottle; the lean and the proportions are what make it a bat.
 */
@Composable
private fun BatGlyph() {
    androidx.compose.foundation.Canvas(Modifier.size(12.dp, 16.dp)) {
        val h = size.height
        val bladeW = h * 0.26f
        rotate(28f, pivot = center) {
            val x = center.x - bladeW / 2f
            // Handle: thin, rounded, the top third.
            drawRoundRect(
                ScTeal,
                topLeft = androidx.compose.ui.geometry.Offset(center.x - bladeW * 0.18f, 0f),
                size = androidx.compose.ui.geometry.Size(bladeW * 0.36f, h * 0.36f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(bladeW * 0.18f),
            )
            // Blade: square shoulders, rounded toe.
            drawRoundRect(
                ScTeal,
                topLeft = androidx.compose.ui.geometry.Offset(x, h * 0.33f),
                size = androidx.compose.ui.geometry.Size(bladeW, h * 0.67f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(bladeW * 0.22f),
            )
        }
    }
}

/**
 * The over as six places. Every legal ball fills the next place; a wide or no-ball sits
 * between them without taking one, because it has to be bowled again — which is exactly
 * how an over is counted, and why the old "last six tokens" strip dropped real balls off
 * the front whenever the bowler sprayed a wide. The empty places are the balls still to
 * come, so the scorer sees at a glance that this is ball four, not "some balls".
 */
@Composable
private fun ThisOver(
    overNumber: Int,
    tokens: List<String>,
    combo: ComboDrag? = null,
    /** The over before this one, as runs to wickets; null in the first over or when unknown. */
    lastOver: Pair<Int, Int>? = null,
) {
    val legal = tokens.count { !isIllegal(it) }
    val runs = tokens.sumOf { t ->
        val c = comboOf(t)
        when {
            c != null -> if (c.first == "WD" || c.first == "NB") stampOf(t).penalty + c.second else c.second
            else -> when (t.trim().uppercase()) {
                "W" -> 0
                "WD", "NB" -> 1
                else -> t.trim().toIntOrNull() ?: 0
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "OVER $overNumber", color = ScInk2, fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp
            )
            if (lastOver != null) {
                val (r, w) = lastOver
                Spacer(Modifier.width(10.dp))
                Box(Modifier.size(3.dp).clip(CircleShape).background(Color(0xFFCBD5E1)))
                Spacer(Modifier.width(10.dp))
                Text(
                    "LAST OVER", color = ScInk2, fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "$r ${if (r == 1) "run" else "runs"}" + if (w > 0) " · $w ${if (w == 1) "wkt" else "wkts"}" else "",
                    color = if (w > 0) ScRed else ScInk, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "$runs ${if (runs == 1) "run" else "runs"}",
                color = ScInk, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
            )
        }
        val scroll = rememberScrollState()
        // A long over (wides) runs past the edge; keep the ball just bowled in view.
        LaunchedEffect(tokens.size) { scroll.animateScrollTo(scroll.maxValue) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).horizontalScroll(scroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tokens.forEachIndexed { i, token ->
                    BallBubble(token, newest = i == tokens.lastIndex)
                }
                repeat((6 - legal).coerceAtLeast(0)) { EmptyBall() }
            }
            if (combo != null) {
                Spacer(Modifier.width(8.dp))
                ComboBox(combo)
            }
        }
    }
}

/**
 * The combo box: drag an extra (WD, NB, BYE, LB) and a run key into it, in either order,
 * and the two are scored as ONE ball — a wide the batters ran one off, a no-ball hit for
 * four. 5 and then 2 is the one pair without an extra: 7 runs off one ball. Tap it to
 * empty it.
 */
@Composable
private fun ComboBox(combo: ComboDrag) {
    val hot = combo.overZone
    val filled = combo.extra != null || combo.runs != null
    val ring = when {
        hot -> ScTeal
        filled -> ScSix.copy(alpha = 0.7f)
        else -> Color(0xFFCBD5E1)
    }
    val scale by animateFloatAsState(if (hot) 1.08f else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "comboScale")
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(
        Modifier
            .width(84.dp)
            .height(38.dp)
            // The drop target is a little larger than the box: a thumb dragging a key
            // cannot see the box under it, so near enough counts.
            .onGloballyPositioned { combo.zone = it.boundsInRoot().inflate(with(density) { 18.dp.toPx() }) }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(10.dp))
            .background(if (hot) ScTeal.copy(alpha = 0.12f) else if (filled) ScSix.copy(alpha = 0.10f) else Color.Transparent)
            .then(
                if (filled) Modifier.border(1.5.dp, ring, RoundedCornerShape(10.dp))
                else Modifier.dashedBorder(ring)
            )
            .clickable(enabled = filled) { combo.clear() },
        contentAlignment = Alignment.Center,
    ) {
        if (!filled) {
            Text(
                if (hot) "Drop" else "Extra + run",
                color = if (hot) ScTeal else ScInk2, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, lineHeight = 11.sp,
            )
        } else {
            val e = combo.extra?.let { comboWord(it) } ?: "?"
            val r = combo.runs?.toString() ?: "?"
            Text(
                "$e + $r", color = Color(0xFFB45309), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
    }
}

private fun comboWord(extra: String) = when (extra) {
    "WD" -> "wd"; "NB" -> "nb"; "BYE" -> "b"; "LB" -> "lb"; else -> extra.lowercase()
}

private fun Modifier.dashedBorder(color: Color): Modifier = this.then(
    Modifier.drawBehind {
        drawRoundRect(
            color,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
            )
        )
    }
)

private fun isIllegal(token: String) = !stampOf(token).legal && token.trim().uppercase().let {
    it == "WD" || it == "NB" || it.startsWith("WD+") || it.startsWith("NB+")
}

/** A ball still to be bowled: a dashed ring, the shape of what will fill it. */
@Composable
private fun EmptyBall() {
    androidx.compose.foundation.Canvas(Modifier.size(38.dp)) {
        drawCircle(
            Color(0xFFCBD5E1),
            radius = size.minDimension / 2f - 1.dp.toPx(),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
            )
        )
    }
}

@Composable
private fun BallBubble(token: String, newest: Boolean = false) {
    val combo = comboOf(token)
    val t = combo?.first?.let { if (it == "BYE") "B" else it } ?: token.trim().uppercase()
    // Scorecard notation, lower-case for extras so they never shout louder than runs.
    // An extra with runs reads as the total it added, extra first: "wd2", "nb5", "2b".
    val label = if (combo != null) when (combo.first) {
        "WD", "NB" -> {
            val total = stampOf(token).penalty + combo.second
            if (combo.second == 0 && total <= 1) combo.first.lowercase() else "${combo.first.lowercase()}$total"
        }
        "BYE" -> "${combo.second.coerceAtLeast(1)}b"
        else -> "${combo.second.coerceAtLeast(1)}lb"
    } else when (t) {
        "0", "•" -> "•"
        "WD" -> "wd"
        "NB" -> "nb"
        "B", "BYE" -> "b"
        "LB" -> "lb"
        else -> token.trim()
    }
    // Every kind has a surface. Runs used to be white on a white panel — text floating in
    // space, with nothing to say "this is a ball".
    val bg: Color
    val fg: Color
    var ring: Color = Color.Transparent
    when (t) {
        "6" -> { bg = ScSix; fg = Color.White }
        "4" -> { bg = ScFour; fg = Color.White }
        "W" -> { bg = ScRed; fg = Color.White }
        "0", "•" -> { bg = Color(0xFFEEF2F7); fg = ScInk2 }
        "WD", "NB" -> { bg = ScSix.copy(alpha = 0.12f); fg = Color(0xFFB45309); ring = ScSix.copy(alpha = 0.45f) }
        "B", "BYE", "LB" -> { bg = Color(0xFFEEF2F7); fg = ScInk2; ring = Color(0xFFCBD5E1) }
        else -> { bg = ScPanel; fg = ScInk; ring = Color(0xFF94A3B8) }
    }

    // The ball just entered lands rather than appears: it punches in slightly oversized and
    // settles — the on-screen half of the key's knock.
    val scale = remember(token, newest) { androidx.compose.animation.core.Animatable(if (newest) 0.55f else 1f) }
    LaunchedEffect(newest, token) {
        if (newest) scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 700f))
    }

    Box(
        modifier = Modifier
            .size(38.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(CircleShape)
            .background(bg)
            .border(1.5.dp, ring, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = fg,
            fontSize = if (label.length > 1) 12.sp else 15.sp,
            fontWeight = FontWeight.Bold,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

/**
 * What each key MEANS, which is what decides how it looks and how it feels.
 *
 * The keypad used to be sixteen identical white rectangles that differed only in their
 * label: a six and a dot ball were drawn the same way, so the most thrilling event in
 * cricket looked exactly like the most routine one. A scorer taps this well over a hundred
 * times a match, usually while watching the game rather than the screen — so the classes
 * are separated by COLOUR, by WEIGHT, and by the number of knocks they return, and a
 * thumb can find "runs" without reading a single label.
 */
private enum class KeyKind { DOT, RUN, FOUR, SIX, EXTRA, UNDO, OUT }

private fun KeyKind.thud(): Thud = when (this) {
    KeyKind.DOT -> Thud.TICK
    KeyKind.RUN -> Thud.RUN
    KeyKind.FOUR -> Thud.FOUR
    KeyKind.SIX -> Thud.SIX
    KeyKind.EXTRA -> Thud.EXTRA
    KeyKind.UNDO -> Thud.UNDO
    KeyKind.OUT -> Thud.WICKET
}

/** Ink for each class. Four and six take the SAME blue and amber the board uses. */
private fun KeyKind.accent(): Color = when (this) {
    KeyKind.DOT -> ScInk2
    KeyKind.RUN -> ScInk
    KeyKind.FOUR -> ScFour
    KeyKind.SIX -> ScSix
    KeyKind.EXTRA -> ScInk2
    KeyKind.UNDO -> ScTeal
    KeyKind.OUT -> ScRed
}

@Composable
private fun Keypad(onKey: (String) -> Unit, modifier: Modifier = Modifier, combo: ComboDrag? = null) {
    // A dark instrument panel rather than a white slab. The board above it is dark, and the
    // old light keypad read as a form stapled to the bottom of a scoreboard; unified, the
    // coloured keys carry real luminance instead of being tints on white.
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xFFF8FAFC), ScKey)))
            // Clear of the system navigation. OUT sat directly against the gesture bar and
            // the hardware button row, which on a key that ends a batter's innings is the
            // difference between scoring a wicket and leaving the screen.
            .navigationBarsPadding()
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 10.dp)
    ) {
        // Runs carry the most weight, extras the least - the rows are proportioned by how
        // often a thumb lands on them over an innings, not split evenly.
        KeyRow(Modifier.weight(1.1f)) {
            Key("0", KeyKind.DOT, Modifier.weight(1f), onKey, combo = combo)
            Key("1", KeyKind.RUN, Modifier.weight(1f), onKey, combo = combo)
            Key("2", KeyKind.RUN, Modifier.weight(1f), onKey, combo = combo)
            Key("3", KeyKind.RUN, Modifier.weight(1f), onKey, combo = combo)
        }
        Spacer(Modifier.height(8.dp))
        KeyRow(Modifier.weight(1.1f)) {
            Key("4", KeyKind.FOUR, Modifier.weight(1f), onKey, sub = "FOUR", combo = combo)
            Key("6", KeyKind.SIX, Modifier.weight(1f), onKey, sub = "SIX", combo = combo)
            Key("5", KeyKind.RUN, Modifier.weight(1f), onKey, combo = combo)
            Key("UNDO", KeyKind.UNDO, Modifier.weight(1f), onKey)
        }
        Spacer(Modifier.height(8.dp))
        KeyRow(Modifier.weight(0.8f)) {
            Key("WD", KeyKind.EXTRA, Modifier.weight(1f), onKey, combo = combo)
            Key("NB", KeyKind.EXTRA, Modifier.weight(1f), onKey, combo = combo)
            Key("BYE", KeyKind.EXTRA, Modifier.weight(1f), onKey, combo = combo)
            Key("LB", KeyKind.EXTRA, Modifier.weight(1f), onKey, combo = combo)
        }
        Spacer(Modifier.height(8.dp))
        KeyRow(Modifier.weight(0.86f)) {
            Key(stringResource(R.string.out), KeyKind.OUT, Modifier.weight(1f), onKey, value = "OUT")
        }
    }
}

@Composable
private fun KeyRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
private fun Key(
    label: String,
    kind: KeyKind,
    modifier: Modifier,
    onKey: (String) -> Unit,
    sub: String? = null,
    value: String = label,
    combo: ComboDrag? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    // Drag to the combo box. A tap still scores the key as before; only a drag past the
    // touch slop lifts it, so nothing about ordinary scoring changes.
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var lift by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val back = remember { androidx.compose.animation.core.Animatable(androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset.VectorConverter) }
    val dragging = combo != null && combo.dragging == value && lift != androidx.compose.ui.geometry.Offset.Zero
    val dragMod = if (combo == null) Modifier else Modifier
        .onGloballyPositioned { origin = it.positionInRoot() }
        .pointerInput(value) {
            detectDragGestures(
                onDragStart = { at ->
                    combo.dragging = value
                    combo.pointer = origin + at
                    lift = androidx.compose.ui.geometry.Offset.Zero
                },
                onDrag = { change, amount ->
                    change.consume()
                    lift += amount
                    combo.pointer += amount
                },
                onDragEnd = {
                    val landed = combo.overZone
                    combo.dragging = null
                    val from = lift
                    lift = androidx.compose.ui.geometry.Offset.Zero
                    if (landed) {
                        scope.launch { cricketThud(context, kind.thud()) }
                        combo.drop(value)?.let { onKey(it) }
                    } else {
                        // Missed the box: the key springs home, nothing is scored.
                        scope.launch {
                            back.snapTo(from)
                            back.animateTo(androidx.compose.ui.geometry.Offset.Zero, spring(dampingRatio = 0.6f, stiffness = 500f))
                        }
                    }
                },
                onDragCancel = {
                    combo.dragging = null
                    lift = androidx.compose.ui.geometry.Offset.Zero
                },
            )
        }

    val accent = kind.accent()
    val tinted = kind == KeyKind.FOUR || kind == KeyKind.SIX || kind == KeyKind.OUT || kind == KeyKind.UNDO
    // Key faces are sized in dp, not sp: a key's height is fixed by the pad, so a phone set to
    // large text grew the digits past it and cut FOUR/SIX off at the bottom. And the small
    // caption only shows when the key is tall enough to hold it under the digit.
    val density = androidx.compose.ui.platform.LocalDensity.current
    fun dpSp(v: Float) = with(density) { v.dp.toSp() }
    var keyHeightPx by remember { mutableStateOf(0) }
    val roomForSub = keyHeightPx == 0 || with(density) { keyHeightPx.toDp() } >= 62.dp

    // The key gives under the thumb and springs back. On a screen used at arm's length,
    // half-watched, this is what confirms the tap actually landed — a ripple alone is easy
    // to miss and impossible to feel.
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 900f),
        label = "keyScale"
    )
    // OUT is SOLID, not a pale wash. It ends a batter's innings; a tinted outline made the
    // single most consequential key on the pad the faintest thing on screen.
    val solid = kind == KeyKind.OUT
    val bg by animateColorAsState(
        targetValue = when {
            solid && pressed -> Color(0xFFB91C1C)
            solid -> accent
            pressed && tinted -> accent.copy(alpha = 0.42f)
            pressed -> Color(0xFFE2E8F0)
            tinted -> accent.copy(alpha = 0.20f)
            kind == KeyKind.EXTRA -> Color(0xFFE9EEF5)
            else -> ScPanel
        },
        label = "keyBg"
    )

    Column(
        modifier = modifier
            .zIndex(if (dragging) 10f else 0f)
            .then(dragMod)
            .fillMaxHeight()
            .graphicsLayer {
                val off = if (dragging) lift else back.value
                translationX = off.x
                translationY = off.y
                val s = if (dragging) 0.86f else scale
                scaleX = s; scaleY = s
                shadowElevation = if (dragging) 12.dp.toPx() else 0f
                shape = RoundedCornerShape(14.dp)
            }
            .onSizeChanged { keyHeightPx = it.height }
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                if (tinted && !solid) 1.5.dp else 1.dp,
                when {
                    solid -> Color.Transparent
                    tinted -> accent.copy(alpha = 0.75f)
                    // A hairline the same value as the gap between keys made the pad read as
                    // a wireframe. This is dark enough for each key to be an object.
                    else -> Color(0xFFCBD5E1)
                },
                RoundedCornerShape(14.dp)
            )
            .clickable(interactionSource = interaction, indication = null) {
                // Fire the feel FIRST, then the scoring. The vibration is what the thumb is
                // waiting on, and it must not queue behind a network write.
                scope.launch { cricketThud(context, kind.thud()) }
                // With the combo box half-filled (WD already in it), a TAP on a run finishes
                // it — "wd + 1" — instead of scoring the 1 on its own. Dragging the second
                // key in was the only way before, and a tapped 1 silently scored a plain run.
                if (combo != null && (combo.extra != null || combo.runs != null)) {
                    combo.drop(value)?.let { onKey(it) }
                } else {
                    onKey(value)
                }
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label,
            color = if (solid) Color.White else accent,
            // Runs get the display face at scoreboard scale; extras stay deliberately
            // smaller, so the two classes never compete for the same glance.
            fontSize = when (kind) {
                KeyKind.EXTRA -> dpSp(15f)
                KeyKind.OUT -> dpSp(18f)
                KeyKind.UNDO -> dpSp(14f)
                else -> if (sub == null || !roomForSub) dpSp(30f) else dpSp(28f)
            },
            maxLines = 1,
            softWrap = false,
            fontFamily = if (kind == KeyKind.EXTRA || kind == KeyKind.UNDO || kind == KeyKind.OUT)
                null else com.haraan.app.theme.ArchivoDisplay,
            fontWeight = if (kind == KeyKind.EXTRA || kind == KeyKind.UNDO || kind == KeyKind.OUT)
                FontWeight.Bold else FontWeight.Normal,
            letterSpacing = if (kind == KeyKind.OUT) 2.sp else 0.sp,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        )
        if (sub != null && roomForSub) {
            Spacer(Modifier.height(1.dp))
            Text(
                sub,
                color = accent.copy(alpha = 0.9f),
                fontSize = dpSp(9f),
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp
            )
        }
    }
}

/**
 * A player's face in a picker row.
 *
 * Every row used to carry the same generic bat icon, so choosing a batter was reading a
 * list of strings — the one moment in scoring where you are picking a PERSON looked like
 * picking a value from a dropdown. Their real photo when the squad is linked to an
 * account; otherwise their initials struck in the row's accent.
 *
 * The monogram is not a placeholder to be embarrassed about: grassroots squads are
 * overwhelmingly typed in free-hand and carry no account at all, so this is the normal
 * case and has to look deliberate rather than like a failed image load.
 */
@Composable
private fun ScorerFace(
    name: String,
    photoUrl: String,
    accent: Color,
    size: Dp = 38.dp,
    /** Pro / Hero: their metal ring and medallion (the profile's frame) replace the accent ring. */
    tier: com.haraan.app.ui.membership.MemberTier = com.haraan.app.ui.membership.MemberTier.REGULAR,
) {
    val member = tier.isMember
    Box(
        modifier = Modifier
            .memberFrame(tier)
            .size(size)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.14f))
            // The ring scales with the circle. A 1dp hairline that reads fine at 34dp
            // disappears at 58dp and the face starts looking like a flat sticker.
            .then(
                if (member) Modifier
                else Modifier.border(if (size >= 48.dp) 2.dp else 1.5.dp, accent.copy(alpha = 0.55f), CircleShape)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            scorerInitials(name), color = accent,
            fontSize = (size.value * 0.34f).sp, fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
        )
        if (photoUrl.isNotBlank()) {
            coil.compose.AsyncImage(
                model = photoUrl,
                contentDescription = name,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        }
    }
}

/** "Suresh Pillai" -> "SP"; a single name falls back to its first two letters. */
private fun scorerInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

@Composable
private fun ScCircleIcon(icon: ImageVector, desc: String, onClick: () -> Unit = {}) {
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).background(ScPanel).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = ScInk, modifier = Modifier.size(20.dp))
    }
}

// Tapped a batter's name → confirm before opening the replace-batter picker. Guards an
// accidental tap, and warns when the batter has already faced balls (their score resets).
@Composable
private fun ChangeBatterConfirm(
    batterName: String,
    hasFaced: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(18.dp)).background(ScPanel).padding(20.dp)
        ) {
            Text("CHANGE BATTER", color = ScTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Replace $batterName?", color = ScInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                if (hasFaced)
                    "This batter has already faced balls — replacing them starts the new batter at 0(0)."
                else
                    "Pick another player to bat in this spot.",
                color = ScInk2, fontSize = 13.sp, lineHeight = 18.sp
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ScDark)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text("Cancel", color = ScInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ScTeal)
                        .clickable(onClick = onConfirm)
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text("Change", color = ScInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * The wicket that leaves one batter standing. Gully sides of three or four often let the
 * last batter carry on alone ("last man stands"), so the scorer is asked rather than the
 * innings being closed on them.
 */
@Composable
private fun LastManPrompt(
    survivor: ScorerBatter,
    survivorMember: SquadMember?,
    out: List<Pair<String, SquadMember?>>,
    scoreAfter: String,
    onContinue: () -> Unit,
    onComplete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val who = creaseName(survivor.name.trim().ifBlank { "The last batter" })
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(ScPanel)
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("LAST BATTER LEFT", color = ScTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(16.dp))

            // The side at a glance: who is out (faded, a red W on each), and the one left.
            Row(verticalAlignment = Alignment.CenterVertically) {
                out.forEach { (name, member) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(54.dp)) {
                        Box {
                            Box(Modifier.graphicsLayer { alpha = 0.45f }) {
                                ScorerFace(name, member?.avatar.orEmpty(), ScInk2, size = 40.dp)
                            }
                            Box(
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(17.dp)
                                    .clip(CircleShape)
                                    .background(ScRed)
                                    .border(1.5.dp, ScPanel, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "W", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                    style = androidx.compose.ui.text.TextStyle(
                                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                                        lineHeight = 9.sp,
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            creaseName(name), color = ScInk2, fontSize = 10.5.sp, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough,
                        )
                    }
                }
                if (out.isNotEmpty()) Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        ScorerFace(
                            survivor.name, survivorMember?.avatar.orEmpty(), ScTeal, size = 72.dp,
                            tier = com.haraan.app.ui.membership.MemberTier.fromBadge(survivorMember?.memberBadge),
                        )
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(ScPanel)
                                .border(1.5.dp, ScTeal.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { BatGlyph() }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(who, color = ScInk, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(
                        "${survivor.runs} (${survivor.balls}) · not out", color = ScInk2, fontSize = 11.sp,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                "$who is the only one left", color = ScInk, fontSize = 18.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Let them bat on alone, or close the innings.",
                color = ScInk2, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))

            LastManChoice(
                title = "Continue with last player",
                detail = "$who bats alone · always on strike",
                primary = true,
                onClick = onContinue,
            )
            Spacer(Modifier.height(10.dp))
            LastManChoice(
                title = "Innings completed",
                detail = "All out at $scoreAfter",
                primary = false,
                onClick = onComplete,
            )
        }
    }
}

@Composable
private fun LastManChoice(title: String, detail: String, primary: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (primary) ScTeal else ScDark)
            .then(if (primary) Modifier else Modifier.border(1.dp, ScLine, RoundedCornerShape(14.dp)))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = if (primary) Color.White else ScInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(
            detail, color = if (primary) Color.White.copy(alpha = 0.82f) else ScInk2,
            fontSize = 12.sp, fontWeight = FontWeight.Medium,
        )
    }
}

// Wicket → how was the batter out? Drives the correct scorecard notation (b / c b / lbw…).
/**
 * The scorer's match settings, from the slider icon in the header: overs a side, what a wide
 * and a no-ball are worth and whether either counts as a ball, and when the wagon wheel asks.
 * Casual matches only. Each extra is stamped with the rule in force when it is scored, so a
 * change never rewrites a ball already bowled.
 */
@Composable
private fun MatchSettingsSheet(
    overs: Int,
    minOvers: Int,
    rules: CricketMatchRules,
    canPlot: Boolean,
    canNameShot: Boolean,
    chasing: Boolean,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (overs: Int, rules: CricketMatchRules) -> Unit,
) {
    val view = androidx.compose.ui.platform.LocalView.current
    var o by remember { mutableStateOf(overs) }
    var r by remember { mutableStateOf(rules) }
    val changed = o != overs || r != rules

    BottomSheetFrame(dismissable = !busy, onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Match settings", color = ScInk, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
                Spacer(Modifier.height(3.dp))
                Text(
                    "Applies from the next ball. Balls already scored stay as they are.",
                    color = ScInk2, fontSize = 13.sp, lineHeight = 18.sp,
                )
            }
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(ScDark)
                    .clickable(enabled = !busy, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Close, "Close", tint = ScInk2, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(14.dp))

        Column(Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState())) {
            SettingsLabel("OVERS")
            SettingsGroup {
                StepperRow(
                    title = "Overs a side",
                    sub = when {
                        chasing && minOvers > 1 -> "At least $minOvers in the chase"
                        minOvers > 1 -> "At least $minOvers — already bowled"
                        else -> null
                    },
                    value = o, min = minOvers, max = 50, busy = busy,
                ) { o = it; view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT) }
            }

            Spacer(Modifier.height(16.dp))
            SettingsLabel("WIDE")
            SettingsGroup {
                StepperRow("Runs for a wide", null, r.wideRuns, 0, 5, busy) {
                    r = r.copy(wideRuns = it); view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                }
                SettingsDivider()
                ToggleRow("Counts as a ball", "Not bowled again", r.wideLegal, busy) {
                    r = r.copy(wideLegal = it); view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                }
            }

            Spacer(Modifier.height(16.dp))
            SettingsLabel("NO-BALL")
            SettingsGroup {
                StepperRow("Runs for a no-ball", "Plus whatever the batter scores", r.noballRuns, 0, 5, busy) {
                    r = r.copy(noballRuns = it); view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                }
                SettingsDivider()
                ToggleRow("Counts as a ball", "Not bowled again", r.noballLegal, busy) {
                    r = r.copy(noballLegal = it); view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                }
            }

            if (canPlot || canNameShot) {
                Spacer(Modifier.height(16.dp))
                SettingsLabel("WAGON WHEEL")
                SettingsGroup {
                    var first = true
                    if (canPlot) {
                        ToggleRow("Ask on dot balls", null, r.wwDots, busy) {
                            r = r.copy(wwDots = it); view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                        }
                        SettingsDivider()
                        ToggleRow("Ask on 1s, 2s and 3s", "Fours and sixes always ask", r.wwRuns, busy) {
                            r = r.copy(wwRuns = it); view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                        }
                        first = false
                    }
                    if (canNameShot) {
                        if (!first) SettingsDivider()
                        ToggleRow("Ask which shot", "Cover drive, pull, sweep… on boundaries", r.shotTypes, busy) {
                            r = r.copy(shotTypes = it); view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                        }
                    }
                }
            }

            // Standard cricket in one tap, for a match that drifted into house rules.
            if (r != CricketMatchRules()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Reset to standard rules", color = ScTeal, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !busy) { r = CricketMatchRules() }
                        .padding(vertical = 6.dp),
                )
            }
        }

        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(error, color = ScRed, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))
                .background(if (changed) ScTeal else ScTeal.copy(alpha = 0.35f))
                .clickable(enabled = changed && !busy) {
                    view.performHapticFeedback(com.haraan.app.ui.Feel.COMMIT)
                    onSave(o, r)
                },
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
                Text("Save settings", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingsLabel(text: String) {
    Text(text, color = ScInk2, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
    Spacer(Modifier.height(8.dp))
}

/** One grouped list with hairlines, like the End-match result list. */
@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, ScLine, RoundedCornerShape(14.dp))
            .background(ScPanel),
        content = content,
    )
}

@Composable
private fun SettingsDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(ScLine))
}

@Composable
private fun StepperRow(
    title: String,
    sub: String?,
    value: Int,
    min: Int,
    max: Int,
    busy: Boolean,
    onChange: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = ScInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, color = ScInk2, fontSize = 12.sp, lineHeight = 16.sp)
        }
        StepButton("−", enabled = !busy && value > min) { onChange(value - 1) }
        Text(
            "$value", color = ScInk, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.width(40.dp),
        )
        StepButton("+", enabled = !busy && value < max) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(sign: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .background(if (enabled) ScDark else ScDark.copy(alpha = 0.5f))
            .border(1.dp, ScLine, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            sign, color = if (enabled) ScInk else ScInk2.copy(alpha = 0.4f),
            fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ToggleRow(title: String, sub: String?, on: Boolean, busy: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = !busy) { onChange(!on) }
            .heightIn(min = 56.dp).padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = ScInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, color = ScInk2, fontSize = 12.sp, lineHeight = 16.sp)
        }
        // A plain track and thumb in the scorer's blue — no Material chrome.
        val track by animateColorAsState(if (on) ScTeal else Color(0xFFCBD5E1), label = "toggleTrack")
        val x by animateDpAsState(if (on) 20.dp else 2.dp, label = "toggleThumb")
        Box(Modifier.width(44.dp).height(26.dp).clip(RoundedCornerShape(13.dp)).background(track)) {
            Box(
                Modifier.offset(x = x, y = 2.dp).size(22.dp).clip(CircleShape).background(Color.White)
            )
        }
    }
}

/**
 * The flag in the scorer's header: stop play. Two different things live behind it, and the
 * sheet keeps them apart:
 *  - Pause — rain, bad light, a drinks break. The match stays live; viewers see "Play
 *    stopped · <reason>" in the scorer's own words until play resumes.
 *  - End match — for good. "No result" leads because it is what a game cut short usually
 *    IS. Every choice keeps everyone's runs and wickets.
 */
@Composable
private fun StopPlaySheet(
    team1: String,
    team2: String,
    situation: String,
    canPause: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onPause: (reason: String) -> Unit,
    onEnd: (outcome: String) -> Unit,
) {
    val view = androidx.compose.ui.platform.LocalView.current
    var mode by remember { mutableStateOf(if (canPause) "pause" else "end") }
    var reason by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf("no_result") }

    BottomSheetFrame(dismissable = !busy, onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Stop play", color = ScInk, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
                Spacer(Modifier.height(3.dp))
                Text(situation, color = ScInk2, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(ScDark)
                    .clickable(enabled = !busy, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Close, "Close", tint = ScInk2, modifier = Modifier.size(18.dp))
            }
        }

        if (canPause) {
            Spacer(Modifier.height(16.dp))
            // Segmented: a tint + border marks the pick, so it never reads as a second button.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ScDark).padding(3.dp),
            ) {
                listOf("pause" to "Pause for now", "end" to "End match").forEach { (key, label) ->
                    val on = mode == key
                    Box(
                        Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (on) ScPanel else Color.Transparent)
                            .then(if (on) Modifier.border(1.dp, ScTeal.copy(alpha = 0.55f), RoundedCornerShape(10.dp)) else Modifier)
                            .clickable(enabled = !busy) {
                                if (mode != key) view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                                mode = key
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, color = if (on) ScTeal else ScInk2, fontSize = 14.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        AnimatedContent(
            targetState = mode,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
            label = "stopMode",
        ) { m ->
            if (m == "pause") {
                PauseForm(reason = reason, onReason = { reason = it.take(60) }, busy = busy)
            } else {
                EndForm(team1 = team1, team2 = team2, picked = picked, onPick = {
                    if (picked != it) view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                    picked = it
                }, busy = busy)
            }
        }

        Spacer(Modifier.height(18.dp))
        val ready = mode == "end" || reason.isNotBlank()
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))
                .background(if (ready) ScTeal else ScTeal.copy(alpha = 0.35f))
                .clickable(enabled = ready && !busy) {
                    view.performHapticFeedback(com.haraan.app.ui.Feel.COMMIT)
                    if (mode == "pause") onPause(reason.trim()) else onEnd(picked)
                },
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
                Text(
                    if (mode == "pause") "Pause match" else "End match for good",
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private val PauseReasons = listOf("Rain", "Bad light", "Drinks break", "Injury", "Wet outfield")
private val PauseAmber = Color(0xFFF59E0B)
private val PauseInkDark = Color(0xFF92400E)

@Composable
private fun PauseForm(reason: String, onReason: (String) -> Unit, busy: Boolean) {
    Column {
        Text("WHAT HAPPENED", color = ScInk2, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PauseReasons.forEach { r ->
                val on = reason.trim().equals(r, ignoreCase = true)
                Box(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (on) ScTeal.copy(alpha = 0.08f) else ScPanel)
                        .border(1.dp, if (on) ScTeal else ScLine, RoundedCornerShape(18.dp))
                        .clickable(enabled = !busy) { onReason(r) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(r, color = if (on) ScTeal else ScInk, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Free text: whatever the chips don't cover ("Rain — back at 6:15").
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                .background(ScPanel).border(1.dp, ScLine, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 13.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (reason.isEmpty()) {
                Text("Or type it — e.g. Rain, back by 6:15", color = ScInk2.copy(alpha = 0.7f), fontSize = 15.sp)
            }
            androidx.compose.foundation.text.BasicTextField(
                value = reason,
                onValueChange = onReason,
                enabled = !busy,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = ScInk, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(ScTeal),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(14.dp))
        // What viewers will actually see — the real line, not a description of it.
        Text("VIEWERS SEE", color = ScInk2, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFFFFBEB))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(3.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(PauseAmber))
            Spacer(Modifier.width(10.dp))
            Text(
                "Play stopped · " + reason.trim().ifBlank { "…" },
                color = PauseInkDark, fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "The match stays live. Resume and the next ball carries on from here.",
            color = ScInk2, fontSize = 12.5.sp, lineHeight = 17.sp,
        )
    }
}

@Composable
private fun EndForm(team1: String, team2: String, picked: String, onPick: (String) -> Unit, busy: Boolean) {
    val options = listOf(
        Triple("no_result", "No result", "Nobody wins"),
        Triple("home", "$team1 won", null),
        Triple("away", "$team2 won", null),
        Triple("tie", "Tie", "Scores level"),
    )
    Column {
        Text("RESULT", color = ScInk2, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(10.dp))
        // One grouped list with hairlines — a choice, not four floating cards.
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, ScLine, RoundedCornerShape(14.dp)),
        ) {
            options.forEachIndexed { i, (key, label, sub) ->
                val on = picked == key
                if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(ScLine))
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (on) ScTeal.copy(alpha = 0.05f) else ScPanel)
                        .clickable(enabled = !busy) { onPick(key) }
                        .heightIn(min = 54.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            label, color = if (on) ScTeal else ScInk, fontSize = 15.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        if (sub != null) Text(sub, color = ScInk2, fontSize = 12.sp)
                    }
                    Box(
                        Modifier.size(22.dp).clip(CircleShape)
                            .background(if (on) ScTeal else Color.Transparent)
                            .border(if (on) 0.dp else 1.5.dp, if (on) ScTeal else ScLine, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Runs and wickets still go on everyone's career. Scoring stops and can't be reopened.",
            color = ScInk2, fontSize = 12.5.sp, lineHeight = 17.sp,
        )
    }
}

/**
 * While play is stopped the keypad is out of reach: this sits over it, says why, and
 * offers the one thing the scorer is waiting to do — resume. The score stays visible above.
 */
@Composable
private fun PausedSheet(
    pause: MatchPause,
    busy: Boolean,
    onResume: () -> Unit,
    onStopOptions: () -> Unit,
    onBack: () -> Unit,
) {
    val view = androidx.compose.ui.platform.LocalView.current
    val since = remember(pause.atMs) {
        if (pause.atMs > 0) java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(pause.atMs)) else null
    }
    BottomSheetFrame(dismissable = true, onDismiss = onBack, scrim = 0.25f, tapOutside = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.size(width = 3.dp, height = 11.dp).background(PauseInkDark))
                Box(Modifier.size(width = 3.dp, height = 11.dp).background(PauseInkDark))
            }
            Spacer(Modifier.width(8.dp))
            Text("PLAY STOPPED", color = PauseInkDark, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            pause.reason, color = ScInk, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp,
            maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            (if (since != null) "Since $since · " else "") + "everyone watching sees this",
            color = ScInk2, fontSize = 13.sp,
        )
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.height(52.dp).clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !busy, onClick = onStopOptions)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("End match", color = ScInk2, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(ScTeal)
                    .clickable(enabled = !busy) {
                        view.performHapticFeedback(com.haraan.app.ui.Feel.COMMIT)
                        onResume()
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (busy) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Resume play", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** A bottom sheet in a Dialog: full width, top corners rounded, lifts with the keyboard. */
@Composable
private fun BottomSheetFrame(
    dismissable: Boolean,
    onDismiss: () -> Unit,
    scrim: Float = 0.45f,
    tapOutside: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = dismissable,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrim))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = dismissable && tapOutside,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(ScPanel)
                    // Swallow taps so touching the sheet never dismisses it.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp),
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp)
                        .clip(RoundedCornerShape(2.dp)).background(ScLine)
                )
                Spacer(Modifier.height(14.dp))
                content()
            }
        }
    }
}

@Composable
private fun DismissalPicker(onPick: (String) -> Unit) {
    val options = listOf(
        "Bowled" to "bowled",
        "Caught" to "caught",
        "LBW" to "lbw",
        "Run out" to "runout",
        "Stumped" to "stumped",
    )
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Column(
            Modifier.clip(RoundedCornerShape(18.dp)).background(ScPanel).padding(20.dp)
        ) {
            Text("WICKET", color = ScRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("How was the batter out?", color = ScInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (label, value) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ScDark)
                            .clickable { onPick(value) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.SportsCricket, null, tint = ScRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(label, color = ScInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** Run out, step one: runs completed before the wicket. Counted off the bat. */
@Composable
private fun RunOutRunsPicker(onPick: (Int) -> Unit, onBack: () -> Unit) {
    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        Column(Modifier.clip(RoundedCornerShape(18.dp)).background(ScPanel).padding(20.dp)) {
            Text("RUN OUT", color = ScRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Runs completed before the run out?", color = ScInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("0 if out going for the first run.", color = ScInk2, fontSize = 12.5.sp)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                (0..3).forEach { n ->
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ScDark)
                            .clickable { onPick(n) }
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("$n", color = ScInk, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Back", color = ScInk2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(8.dp))
                    .clickable { onBack() }.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/** Run out: which batter — the striker or the non-striker. Either can be run out. */
@Composable
private fun RunOutBatterPicker(
    striker: String,
    nonStriker: String,
    onPick: (role: String) -> Unit,
    onBack: () -> Unit,
) {
    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        Column(Modifier.clip(RoundedCornerShape(18.dp)).background(ScPanel).padding(20.dp)) {
            Text("RUN OUT", color = ScRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Who was run out?", color = ScInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple(striker.ifBlank { "Striker" }, "On strike", "striker"),
                    Triple(nonStriker.ifBlank { "Non-striker" }, "Non-striker", "non_striker"),
                ).forEach { (name, sub, role) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ScDark)
                            .clickable { onPick(role) }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(name, color = ScInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Spacer(Modifier.height(2.dp))
                            Text(sub, color = ScInk2, fontSize = 11.5.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Back", color = ScInk2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(8.dp))
                    .clickable { onBack() }.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/**
 * Who made the dismissal — asked only for a catch, run-out or stumping, from the
 * FIELDING side. Skippable, because a scorer who did not see it must not be forced
 * to name someone: a wrong catch on a career is worse than a missing one.
 */
@Composable
private fun FielderPicker(
    squad: List<SquadMember>,
    dismissal: String,
    onPick: (SquadMember) -> Unit,
    onSkip: () -> Unit,
) {
    val headline = when (dismissal) {
        "caught" -> "Who took the catch?"
        "runout" -> "Who ran them out?"
        else -> "Who stumped him?"
    }
    PickerSheet(
        tag = "FIELDING", tagColor = ScRed, headline = headline,
        count = squad.size, onDismiss = onSkip, dismissable = true,
        // Closing means "Not sure" (no fielder credited): a stray tap outside must not say that.
        dismissOnOutside = false,
    ) {
        squad.forEach { member ->
            PickPlayerRow(member, accent = ScRed, action = "Credit") { onPick(member) }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onSkip)
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            Text("Not sure", color = ScInk.copy(alpha = 0.6f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// Batsman chooser — used both for a wicket (forced) and to swap a not-out batter who
// hasn't faced a ball yet (dismissable).
@Composable
private fun BatsmanPicker(
    squad: List<SquadMember>,
    atCrease: Set<String>,
    dismissed: Set<String> = emptySet(),
    onPick: (SquadMember) -> Unit,
    tag: String? = null,
    headline: String? = null,
    tagColor: Color = ScRed,
    dismissable: Boolean = false,
    onDismiss: () -> Unit = {},
) {
    // Drop anyone already at the crease (the not-out batter stays on) and anyone
    // already dismissed this innings — a batter who is out can't come back in.
    val options = squad.filter { it.name !in atCrease && it.name !in dismissed }
    PickerSheet(
        tag = tag ?: stringResource(R.string.wicket),
        tagColor = tagColor,
        headline = headline ?: stringResource(R.string.select_new_batsman),
        count = options.size,
        onDismiss = onDismiss,
        dismissable = dismissable,
    ) {
        options.forEach { member ->
            PickPlayerRow(member, accent = ScTeal, action = "Send in") { onPick(member) }
        }
    }
}

/**
 * Over-end bowler chooser. Forced (can't dismiss) so the over always rolls with a bowler.
 *
 * Two steps, and the second is skipped for anyone already bowled this match: pick the
 * bowler, then say whether they bowl pace or spin. That second answer is the only fact
 * about a delivery that cannot be recovered afterwards — a profile's "bowling style"
 * cannot say which of the two an all-rounder used for THIS over — so it is collected
 * now, even though nothing reads it yet.
 */
@Composable
private fun BowlerPicker(
    squad: List<SquadMember>,
    currentName: String,
    opening: Boolean = false,
    knownTypes: Map<String, String> = emptyMap(),
    /** The scorer asked for this change (not the over-end prompt): it can be cancelled. */
    voluntary: Boolean = false,
    /** Why the bowler is leaving mid-over, shown in the heading. */
    reason: String? = null,
    onDismiss: () -> Unit = {},
    onPick: (SquadMember, String?) -> Unit,
) {
    var awaitingType by remember { mutableStateOf<SquadMember?>(null) }
    // A bowler can't bowl consecutive overs, so drop the one who just finished — but
    // at the innings start there's no previous bowler, so show the whole squad.
    // A voluntary change always drops the bowler already on - picking them changes nothing.
    val options = if (opening) squad else squad.filter { it.name != currentName }.ifEmpty { squad }
    PickerSheet(
        tag = if (voluntary) {
            reason?.let { "CHANGE BOWLER · ${bowlerChangeReasonLabel(it).uppercase()}" } ?: "CHANGE BOWLER"
        } else {
            stringResource(if (opening) R.string.innings_start else R.string.over_complete)
        },
        tagColor = ScTeal,
        headline = if (voluntary) {
            if (reason != null) "Who bowls the rest of this over?" else "Who bowls this over?"
        } else {
            stringResource(if (opening) R.string.select_opening_bowler else R.string.select_next_bowler)
        },
        count = options.size,
        onDismiss = onDismiss,
        dismissable = voluntary,
    ) {
        options.forEach { member ->
            PickPlayerRow(
                member,
                accent = ScTeal,
                action = "Bowl",
                note = knownTypes[member.name]?.replaceFirstChar { it.uppercase() },
            ) {
                // Already answered for this bowler in this match: do not
                // ask a scorer the same question every over.
                val known = knownTypes[member.name]
                if (known != null) onPick(member, known) else awaitingType = member
            }
        }
    }

    awaitingType?.let { member ->
        BowlerTypePicker(member) { chosen ->
            awaitingType = null
            onPick(member, chosen)
        }
    }
}

/**
 * The scorer's "who's next" sheet: a wide white card with the moment (tag), the question,
 * how many can be picked, and a list of player rows. Close shows only when it can be skipped.
 */
@Composable
private fun PickerSheet(
    tag: String,
    tagColor: Color,
    headline: String,
    count: Int,
    onDismiss: () -> Unit,
    dismissable: Boolean,
    /** A tap outside the card closes it too. Off where closing records an answer. */
    dismissOnOutside: Boolean = dismissable,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = { if (dismissable) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = dismissable,
            dismissOnClickOutside = dismissOnOutside,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(ScPanel)
                .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(tagColor.copy(alpha = 0.10f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(tag, color = tagColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
                }
                Spacer(Modifier.weight(1f))
                if (dismissable) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(ScDark)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Close, "Close", tint = ScInk.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(headline, color = ScInk, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp)
            Text(
                if (count == 1) "1 player to choose from" else "$count players to choose from",
                color = ScInk.copy(alpha = 0.5f), fontSize = 12.sp,
            )
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

/**
 * One player to pick: their AI avatar standing at the left of the card (the live tab's
 * face-less figure when they have none), name with tick / C / VC, a role line, and the action.
 */
@Composable
private fun PickPlayerRow(
    member: SquadMember,
    accent: Color,
    action: String,
    note: String? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.09f), ScDark)))
            .border(1.dp, ScLine, shape)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The figure stands on the card's bottom edge.
        Box(Modifier.size(width = 62.dp, height = 74.dp), contentAlignment = Alignment.BottomCenter) {
            PickFigure(member, Modifier.size(width = 60.dp, height = 66.dp))
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    member.name, color = ScInk, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (member.isVerified) {
                    Spacer(Modifier.width(5.dp))
                    VerifiedTick()
                }
                if (member.isCaptain || member.isViceCaptain) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(accent)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(if (member.isCaptain) "C" else "VC", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            val role = listOfNotNull(
                when {
                    member.isCaptain -> "Captain"
                    member.isViceCaptain -> "Vice-captain"
                    member.isGuest -> "Guest player"
                    else -> "Haraan player"
                },
                note,
            ).joinToString(" · ")
            Text(role, color = ScInk.copy(alpha = 0.5f), fontSize = 12.sp, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accent)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Text(action, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Their AI avatar cut-out, or the live tab's face-less figure in the blue polo. */
@Composable
private fun PickFigure(member: SquadMember, modifier: Modifier) {
    val stand = painterResource(R.drawable.ic_player_avatar_blank)
    val url = com.haraan.app.data.ApiConfig.mediaUrl(member.playerAvatarCut.ifBlank { member.playerAvatar }.ifBlank { null })
    if (url == null) {
        Image(stand, member.name, contentScale = ContentScale.Fit, alignment = Alignment.BottomCenter, modifier = modifier)
    } else {
        coil.compose.AsyncImage(
            model = url, contentDescription = member.name,
            placeholder = stand, error = stand, fallback = stand,
            contentScale = ContentScale.Fit, alignment = Alignment.BottomCenter, modifier = modifier,
        )
    }
}

private val BowlerChangeReasons = listOf(
    "injury" to "Injured",
    "suspended" to "Barred by umpire",
    "tactical" to "Captain's call",
    "other" to "Other",
)

private fun bowlerChangeReasonLabel(key: String): String =
    BowlerChangeReasons.firstOrNull { it.first == key }?.second ?: key

/**
 * Mid-over change: the over has started, so say why the bowler is leaving. Sent with the
 * change_bowler action. Cancelling leaves the bowler on.
 */
@Composable
private fun BowlerChangeReasonPicker(bowlerName: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.clip(RoundedCornerShape(18.dp)).background(ScPanel).padding(20.dp)) {
            Text("MID-OVER CHANGE", color = ScTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Why is ${bowlerName.ifBlank { "the bowler" }} leaving the over?",
                color = ScInk, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BowlerChangeReasons.forEach { (key, label) ->
                    Text(
                        label, color = ScInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ScDark)
                            .clickable { onPick(key) }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Cancel", color = ScInk2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(8.dp))
                    .clickable { onDismiss() }.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/** Pace, spin, or an honest "not sure" — which is a real answer, not a skipped one. */
@Composable
private fun BowlerTypePicker(member: SquadMember, onPick: (String?) -> Unit) {
    val who = creaseName(member.name.trim().ifBlank { "this bowler" })
    Dialog(
        onDismissRequest = { onPick(null) },
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(ScPanel)
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("BOWLING TYPE", color = ScTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(14.dp))
            ScorerFace(
                member.name, member.avatar, ScTeal, size = 64.dp,
                tier = com.haraan.app.ui.membership.MemberTier.fromBadge(member.memberBadge),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "How does $who bowl?", color = ScInk, fontSize = 18.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Asked once per bowler.",
                color = ScInk2, fontSize = 12.5.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BowlTypeTile(
                    title = "Pace", detail = "Fast · medium · seam", accent = ScSix, spin = false,
                    onClick = { onPick("pace") }, modifier = Modifier.weight(1f),
                )
                BowlTypeTile(
                    title = "Spin", detail = "Off · leg · orthodox", accent = ScTeal, spin = true,
                    onClick = { onPick("spin") }, modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Not sure — skip",
                color = ScInk2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onPick(null) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun BowlTypeTile(
    title: String,
    detail: String,
    accent: Color,
    spin: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.07f))
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BowlTypeGlyph(accent = accent, spin = spin)
        Spacer(Modifier.height(10.dp))
        Text(title, color = ScInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(detail, color = ScInk2, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/**
 * A drawn ball, not an icon: pace leaves straight speed streaks behind it, spin curls in on
 * a looping path. Flat strokes in the tile's own colour, like the bat on the crease.
 */
@Composable
private fun BowlTypeGlyph(accent: Color, spin: Boolean) {
    androidx.compose.foundation.Canvas(Modifier.size(64.dp, 40.dp)) {
        val r = size.height * 0.26f
        val ball = androidx.compose.ui.geometry.Offset(size.width - r - 4f, size.height / 2f)
        val stroke = size.height * 0.07f
        if (spin) {
            // The ball's path: a loop that drifts, dips and turns in.
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(2f, size.height * 0.72f)
                cubicTo(
                    size.width * 0.25f, size.height * 0.05f,
                    size.width * 0.55f, size.height * 0.05f,
                    ball.x - r * 1.1f, ball.y,
                )
            }
            drawPath(
                path, accent.copy(alpha = 0.55f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(stroke * 1.6f, stroke * 1.6f)),
                ),
            )
        } else {
            // Speed streaks, longest through the middle.
            listOf(-0.55f to 0.55f, 0f to 0.85f, 0.55f to 0.55f).forEach { (dy, len) ->
                val y = ball.y + dy * r
                val endX = ball.x - r * 1.25f
                drawLine(
                    accent.copy(alpha = 0.55f),
                    start = androidx.compose.ui.geometry.Offset(endX - (endX - 2f) * len, y),
                    end = androidx.compose.ui.geometry.Offset(endX, y),
                    strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
        }
        drawCircle(accent, radius = r, center = ball)
        // The seam, a pale band across the ball.
        rotate(if (spin) -35f else 35f, pivot = ball) {
            drawLine(
                Color.White.copy(alpha = 0.85f),
                start = androidx.compose.ui.geometry.Offset(ball.x, ball.y - r * 0.82f),
                end = androidx.compose.ui.geometry.Offset(ball.x, ball.y + r * 0.82f),
                strokeWidth = stroke * 0.8f, cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
    }
}

// ── scoring reducer ──
internal fun reduce(s: ScorerState, ev: String): ScorerState {
    // A lone last batter keeps the strike: there is no one at the other end to cross with.
    fun rotate(x: ScorerState) = if (x.lastMan) x else x.copy(striker = x.nonStriker, nonStriker = x.striker)
    fun overEnd(x: ScorerState) =
        if (x.balls > 0 && x.balls % 6 == 0) rotate(x).copy(thisOver = emptyList()) else x

    return when (ev) {
        "0", "1", "2", "3", "4", "5", "6", "7" -> {
            val r = ev.toInt()
            var ns = s.copy(
                runs = s.runs + r,
                balls = s.balls + 1,
                striker = s.striker.copy(runs = s.striker.runs + r, balls = s.striker.balls + 1),
                bowler = s.bowler.copy(balls = s.bowler.balls + 1, runs = s.bowler.runs + r),
                thisOver = s.thisOver + ev
            )
            if (r % 2 == 1) ns = rotate(ns)
            overEnd(ns)
        }
        "WD", "NB" -> s.copy(
            runs = s.runs + 1,
            bowler = s.bowler.copy(runs = s.bowler.runs + 1),
            thisOver = s.thisOver + if (ev == "WD") "Wd" else "Nb"
        )
        "BYE", "LB" -> {
            var ns = s.copy(
                runs = s.runs + 1,
                balls = s.balls + 1,
                striker = s.striker.copy(balls = s.striker.balls + 1),
                bowler = s.bowler.copy(balls = s.bowler.balls + 1),
                thisOver = s.thisOver + if (ev == "BYE") "B" else "Lb"
            )
            ns = rotate(ns)
            overEnd(ns)
        }
        "OUT" -> {
            val ns = s.copy(
                wickets = (s.wickets + 1).coerceAtMost(10),
                balls = s.balls + 1,
                bowler = s.bowler.copy(balls = s.bowler.balls + 1, wickets = s.bowler.wickets + 1),
                striker = ScorerBatter("New Batter", 0, 0),
                thisOver = s.thisOver + "W"
            )
            overEnd(ns)
        }
        // An extra with runs, from the combo box. Mirrors the server's scoring of the same
        // payload (CricketRules::runsRun): runs taken on a wide are extras, but the batters
        // still crossed, so an odd number swaps the strike. The two must agree on who is on strike.
        else -> comboOf(ev)?.let { (kind, n) ->
            when (kind) {
                // The rule it was bowled under rides on the token: its penalty runs, and
                // whether it counts as a ball (then it can end the over, like any ball).
                "WD" -> {
                    val st = stampOf(ev)
                    val ball = if (st.legal) 1 else 0
                    var ns = s.copy(
                        runs = s.runs + st.penalty + n,
                        balls = s.balls + ball,
                        bowler = s.bowler.copy(runs = s.bowler.runs + st.penalty + n, balls = s.bowler.balls + ball),
                        thisOver = s.thisOver + ("Wd+$n" + stampSuffix(ev))
                    )
                    if (n % 2 == 1) ns = rotate(ns)
                    if (st.legal) overEnd(ns) else ns
                }
                "NB" -> {
                    val st = stampOf(ev)
                    val ball = if (st.legal) 1 else 0
                    var ns = s.copy(
                        runs = s.runs + st.penalty + n,
                        balls = s.balls + ball,
                        striker = s.striker.copy(runs = s.striker.runs + n, balls = s.striker.balls + 1),
                        bowler = s.bowler.copy(runs = s.bowler.runs + st.penalty + n, balls = s.bowler.balls + ball),
                        thisOver = s.thisOver + ("Nb+$n" + stampSuffix(ev))
                    )
                    if (n % 2 == 1) ns = rotate(ns)
                    if (st.legal) overEnd(ns) else ns
                }
                else -> {
                    val r = n.coerceAtLeast(1)
                    var ns = s.copy(
                        runs = s.runs + r,
                        balls = s.balls + 1,
                        striker = s.striker.copy(balls = s.striker.balls + 1),
                        bowler = s.bowler.copy(balls = s.bowler.balls + 1),
                        thisOver = s.thisOver + (if (kind == "BYE") "B+$r" else "Lb+$r")
                    )
                    if (r % 2 == 1) ns = rotate(ns)
                    overEnd(ns)
                }
            }
        } ?: s
    }
}

/** How long after BALL a lost delivery signal is still worth resending, and the gap between tries. */
private const val DELIVERY_RETRY_WINDOW_MS = 2_500L
private const val DELIVERY_RETRY_GAP_MS = 500L


// ── Offline scoring ─────────────────────────────────────────────────────────────────────

/** Where the scorer keeps its own copies for [matchId]: "match" (server data), "board" (this phone's). */
private fun scorerFile(ctx: android.content.Context, matchId: String, kind: String): java.io.File =
    java.io.File(java.io.File(ctx.filesDir, "scorer"), "${matchId.filter { it.isLetterOrDigit() || it == '-' }}.$kind.json")

/** Everything the scorer needs to carry on exactly where it was. */
private data class ScorerSnapshot(
    val state: ScorerState,
    val history: List<ScorerState>,
    val innings: Int,
    val firstInningsTotal: Int?,
    val transitioned: Boolean,
    val dataBattingTeam: Int,
    val openingBowlerSet: Boolean,
    val pendingSecondStart: Boolean,
    val confirmOverEnd: Boolean,
    val finishedOver: List<String>,
    val started: Boolean,
    val awaitingBowler: Boolean = false,
)

private fun JSONObject.strings(key: String): List<String> =
    optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()

private fun ScorerBatter.json() = JSONObject().put("n", name).put("r", runs).put("b", balls)
private fun batterOf(o: JSONObject?) = ScorerBatter(o?.optString("n").orEmpty(), o?.optInt("r") ?: 0, o?.optInt("b") ?: 0)
private fun ScorerBowler.json() = JSONObject().put("n", name).put("b", balls).put("r", runs).put("w", wickets)
private fun bowlerOf(o: JSONObject?) = ScorerBowler(o?.optString("n").orEmpty(), o?.optInt("b") ?: 0, o?.optInt("r") ?: 0, o?.optInt("w") ?: 0)

private fun ScorerState.json(): JSONObject = JSONObject()
    .put("title", title).put("toss", toss).put("runs", runs).put("wickets", wickets).put("balls", balls)
    .put("maxOvers", maxOvers).put("striker", striker.json()).put("nonStriker", nonStriker.json())
    .put("bowler", bowler.json()).put("thisOver", org.json.JSONArray(thisOver))
    .put("team1Logo", team1Logo).put("team2Logo", team2Logo).put("team1Code", team1Code).put("team2Code", team2Code)
    .put("team1Name", team1Name).put("team2Name", team2Name).put("battedFirst", battedFirst)
    .put("shotPlotting", shotPlotting).put("shotTypes", shotTypes).put("boxGround", boxGround).put("venue", venue)
    .put("startLabel", startLabel).put("startIsScheduled", startIsScheduled)
    .put("dismissed", org.json.JSONArray(dismissed.toList()))
    .put("spells", org.json.JSONArray(spells.values.map { it.json() }))
    .put("lastMan", lastMan)
    .put("rules", rules.json())

private fun scorerStateOf(o: JSONObject): ScorerState = ScorerState(
    title = o.optString("title"), toss = o.optString("toss"), runs = o.optInt("runs"),
    wickets = o.optInt("wickets"), balls = o.optInt("balls"), maxOvers = o.optInt("maxOvers", 20),
    striker = batterOf(o.optJSONObject("striker")), nonStriker = batterOf(o.optJSONObject("nonStriker")),
    bowler = bowlerOf(o.optJSONObject("bowler")), thisOver = o.strings("thisOver"),
    team1Logo = o.optString("team1Logo"), team2Logo = o.optString("team2Logo"),
    team1Code = o.optString("team1Code"), team2Code = o.optString("team2Code"),
    team1Name = o.optString("team1Name"), team2Name = o.optString("team2Name"),
    battedFirst = o.optInt("battedFirst", 1), shotPlotting = o.optBoolean("shotPlotting"),
    shotTypes = o.optBoolean("shotTypes"), boxGround = o.optBoolean("boxGround"), venue = o.optString("venue"),
    startLabel = o.optString("startLabel"), startIsScheduled = o.optBoolean("startIsScheduled"),
    dismissed = o.strings("dismissed").toSet(),
    spells = o.optJSONArray("spells")?.let { a -> (0 until a.length()).map { bowlerOf(a.optJSONObject(it)) } }
        ?.associateBy { it.name } ?: emptyMap(),
    lastMan = o.optBoolean("lastMan"),
    rules = CricketMatchRules.of(o.optJSONObject("rules")),
)

private fun writeSnapshot(file: java.io.File, s: ScorerSnapshot) {
    runCatching {
        val o = JSONObject()
            .put("state", s.state.json())
            .put("history", org.json.JSONArray(s.history.map { it.json() }))
            .put("innings", s.innings)
            .put("firstInningsTotal", s.firstInningsTotal ?: JSONObject.NULL)
            .put("transitioned", s.transitioned).put("dataBattingTeam", s.dataBattingTeam)
            .put("openingBowlerSet", s.openingBowlerSet).put("pendingSecondStart", s.pendingSecondStart)
            .put("confirmOverEnd", s.confirmOverEnd).put("finishedOver", org.json.JSONArray(s.finishedOver))
            .put("started", s.started).put("awaitingBowler", s.awaitingBowler)
        file.parentFile?.mkdirs()
        val tmp = java.io.File(file.parentFile, file.name + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }
}

/** A paired phone that will never send a clip, and the way to fix it. Opens the cameras. */
@Composable
private fun CameraCannotFilmLine(onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFB45309)))
        Spacer(Modifier.width(8.dp))
        Text(
            "Camera phone not supported. No clips will come.",
            color = ScInk, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Text("Change phone", color = Color(0xFF2563EB), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
    }
}

private fun readSnapshot(file: java.io.File): ScorerSnapshot? = runCatching {
    val o = JSONObject(file.readText())
    val h = o.getJSONArray("history")
    ScorerSnapshot(
        state = scorerStateOf(o.getJSONObject("state")),
        history = (0 until h.length()).map { scorerStateOf(h.getJSONObject(it)) },
        innings = o.optInt("innings", 1),
        firstInningsTotal = if (o.isNull("firstInningsTotal")) null else o.optInt("firstInningsTotal"),
        transitioned = o.optBoolean("transitioned"),
        dataBattingTeam = o.optInt("dataBattingTeam", 1),
        openingBowlerSet = o.optBoolean("openingBowlerSet", true),
        pendingSecondStart = o.optBoolean("pendingSecondStart"),
        confirmOverEnd = o.optBoolean("confirmOverEnd"),
        finishedOver = o.strings("finishedOver"),
        started = o.optBoolean("started"),
        awaitingBowler = o.optBoolean("awaitingBowler"),
    )
}.getOrNull()

/**
 * One quiet line under the header while the phone holds actions the server doesn't have
 * yet. Offline it says how many balls are saved; once they are all up it says "Synced" for a
 * moment and goes. A normal ball that uploads in a blink never shows it at all.
 */
@Composable
private fun SyncLine(matchId: String) {
    val pendingAll by ScoreQueue.pending.collectAsState()
    val online by ScoreQueue.online.collectAsState()
    val p = pendingAll[matchId] ?: ScoreQueue.Pending(0, 0)
    // Shown only once something has been waiting a while; then "Synced" closes it.
    var backlog by remember { mutableStateOf(false) }
    var synced by remember { mutableStateOf(false) }
    LaunchedEffect(p.actions > 0, online) {
        if (p.actions > 0) {
            synced = false
            if (online) kotlinx.coroutines.delay(2_500)
            backlog = true
        } else if (backlog) {
            backlog = false
            synced = true
            kotlinx.coroutines.delay(2_500)
            synced = false
        }
    }
    val what = when {
        p.balls > 0 -> "${p.balls} ${if (p.balls == 1) "ball" else "balls"}"
        else -> "changes"
    }
    val text = when {
        backlog && p.actions > 0 && !online -> "Offline — $what saved, will sync"
        backlog && p.actions > 0 -> "Syncing — $what to send"
        synced -> "Synced"
        else -> return
    }
    val dot = when {
        synced -> ScOlive
        !online -> Color(0xFFB45309)
        else -> ScTeal
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 2.dp)
            .clickable { ScoreQueue.kick(matchId) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(dot, androidx.compose.foundation.shape.CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(text, color = ScInk2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
