package com.haraan.app.ui.matches

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.haraan.app.data.AdItem
import com.haraan.app.data.ContentRepository
import com.haraan.app.data.MatchRepository
import com.haraan.app.data.SquadMember
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class MatchDetailsViewModel : ViewModel() {

    private val repo = MatchRepository()
    private val contentRepo = ContentRepository()

    private val _uiState = MutableStateFlow<MatchScreenState>(MatchScreenState.Loading)
    val uiState: StateFlow<MatchScreenState> = _uiState.asStateFlow()

    /** Admin-controlled sponsored ads for the Live tab (GET /api/ads?placement=match_live). */
    private val _liveAds = MutableStateFlow<List<AdItem>>(emptyList())
    val liveAds: StateFlow<List<AdItem>> = _liveAds.asStateFlow()

    /**
     * How many people are watching this match right now, as the server counted them on our
     * last presence heartbeat. 0 until the first beat lands, and it holds its last value on
     * a failed beat rather than dropping to zero.
     */
    private val _watching = MutableStateFlow(0)
    val watching: StateFlow<Int> = _watching.asStateFlow()

    /**
     * Whether this viewer may open the audience — the server's answer, carried from the last
     * heartbeat. Verified accounts get the room; everybody else gets the number.
     */
    private val _canSeeViewers = MutableStateFlow(false)
    val canSeeViewers: StateFlow<Boolean> = _canSeeViewers.asStateFlow()

    /** The audience itself, loaded only when the viewer actually opens it. */
    private val _viewers = MutableStateFlow<List<com.haraan.app.data.MatchViewerItem>?>(null)
    val viewers: StateFlow<List<com.haraan.app.data.MatchViewerItem>?> = _viewers.asStateFlow()

    /**
     * Load a match for the detail screen. Pass a [code] to open a PRIVATE match by
     * its share code (no auth needed); otherwise it loads by [id] (the [token]
     * keeps a LOCAL match in the viewer's own district reachable).
     *
     * The legacy demo ids ("live-mi-csk", …) aren't real records, so when a fetch
     * returns nothing we fall back to mock data rather than erroring the screen.
     */
    fun load(id: String?, code: String?, token: String?) {
        _uiState.value = MatchScreenState.Loading
        val seq = ++fetchSeq
        viewModelScope.launch {
            val parsed = fetchParsed(id, code, token)
            // A refresh that started later already put newer data up.
            if (seq < appliedSeq) return@launch
            appliedSeq = seq
            _uiState.value = when {
                parsed != null -> MatchScreenState.Success(parsed)
                !code.isNullOrBlank() -> MatchScreenState.Error("That match code isn't valid.")
                else -> MatchScreenState.Error("Couldn't load this match.")
            }
        }
        // Load sponsored ads for the Live tab separately — a failure here must never
        // block or error the match itself, so it just leaves the list empty.
        viewModelScope.launch {
            _liveAds.value = runCatching { contentRepo.getAds("match_live", token) }.getOrDefault(emptyList())
        }
    }

    /**
     * The scorer's load: like [load], but every good answer is also saved to [cache], and with
     * no connection the saved copy opens instead, so a scorer who loses data can keep going.
     */
    fun loadForScoring(id: String, token: String?, cache: java.io.File) {
        _uiState.value = MatchScreenState.Loading
        viewModelScope.launch {
            val fresh = repo.getLiveMatchJson(id, token)
            val parsedFresh = fresh?.let { runCatching { parse(it) }.getOrNull() }
            if (parsedFresh != null) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { cache.parentFile?.mkdirs(); cache.writeText(fresh) }
                }
                _uiState.value = MatchScreenState.Success(parsedFresh)
                return@launch
            }
            val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { cache.readText() }.getOrNull()
            }?.let { runCatching { parse(it) }.getOrNull() }
            _uiState.value = if (saved != null) MatchScreenState.Success(saved)
                else MatchScreenState.Error("Couldn't load this match.")
        }
    }

    /**
     * Silently re-fetch and swap in fresh data WITHOUT a loading flicker — used by the
     * live auto-refresh poll so a LIVE match actually ticks. On any failure we keep the
     * last good data on screen rather than flashing an error.
     */
    fun refresh(id: String?, code: String?, token: String?) {
        val seq = ++fetchSeq
        viewModelScope.launch {
            val parsed = fetchParsed(id, code, token) ?: return@launch
            // The 12 s poll and the realtime nudge overlap: an older answer that arrives
            // after a newer one would put the score back a ball until the next tick.
            if (seq < appliedSeq) return@launch
            appliedSeq = seq
            _uiState.value = MatchScreenState.Success(parsed)
        }
    }

    /** Order of fetches started / the newest one whose answer is on screen (main thread only). */
    private var fetchSeq = 0
    private var appliedSeq = 0

    /**
     * Tell the server this viewer is on the match, and take back the current audience size.
     * Called on open and then on a timer while the match is live and the screen is
     * foregrounded; stopping the beats is how the viewer "leaves".
     *
     * [token] should be a real signed-in token or null — the guest placeholder would only
     * get rejected, and a guest is counted by [viewerKey] anyway.
     */
    fun heartbeat(id: String?, code: String?, viewerKey: String, token: String?) {
        viewModelScope.launch {
            val beat = repo.sendWatchHeartbeat(
                matchId = id.orEmpty(),
                code = code.orEmpty(),
                viewerKey = viewerKey,
                token = token,
            )
            if (beat != null) {
                _watching.value = beat.watching
                _canSeeViewers.value = beat.canSeeViewers
            }
        }
    }

    /**
     * Pull the list of people on this match right now.
     *
     * Only called when the viewer opens the sheet, and again while it is open — the audience
     * is a live thing, but nobody needs it fetched in the background for a sheet they never
     * opened. `null` means "not loaded / failed"; an empty list means the room really is
     * empty, and the sheet says two different things for the two.
     */
    fun loadViewers(id: String?, code: String?, token: String?) {
        viewModelScope.launch {
            _viewers.value = repo.getMatchViewers(
                matchId = id.orEmpty(),
                code = code.orEmpty(),
                token = token,
            )
        }
    }

    /** Drop the list when the sheet closes, so reopening never shows a stale room. */
    fun clearViewers() {
        _viewers.value = null
    }

    private suspend fun fetchParsed(id: String?, code: String?, token: String?): MatchUiState? {
        val json = when {
            !code.isNullOrBlank() -> repo.getLiveMatchByCode(code)
            !id.isNullOrBlank() -> repo.getLiveMatchJson(id, token)
            else -> null
        } ?: return null
        return runCatching { parse(json) }.getOrNull()
    }

    /**
     * Older servers don't send `winnerTeam`; read it from the cricket result line
     * ("KDW won by 3 wickets" / "KDW won · ended early"), the same way the server does.
     */
    private fun winnerFromStatus(o: JSONObject): Int {
        if (o.optBoolean("isLive", false)) return 0
        // The detail payload carries the result line in `inningsLabel`; `status` there is the score.
        val re = Regex("^(.*?) won(?: by | · )")
        val m = listOf("inningsLabel", "status").firstNotNullOfOrNull { k ->
            re.find(o.optString(k).trim().lowercase())
        } ?: return 0
        val who = m.groupValues[1].trim()
        fun named(vararg keys: String) = keys.any { o.optString(it).trim().lowercase().let { n -> n.isNotEmpty() && n == who } }
        return when {
            named("team1Full", "team1") -> 1
            named("team2Full", "team2") -> 2
            else -> 0
        }
    }

    /** Map the flat detail JSON from /api/live-matches/{id|code} onto [MatchUiState]. */
    private fun parse(body: String): MatchUiState {
        val o = JSONObject(body)
        return MatchUiState(
            team1 = o.optString("team1"),
            team1FullName = o.optString("team1Full", o.optString("team1")),
            // Uploaded logo URL wins; otherwise carry the default emblem key (action1..4)
            // so the hero/crest can render the chosen icon instead of a bare monogram.
            team1Logo = o.optString("team1Logo").ifBlank { o.optString("team1Emblem") },
            team2 = o.optString("team2"),
            team2FullName = o.optString("team2Full", o.optString("team2")),
            team2Logo = o.optString("team2Logo").ifBlank { o.optString("team2Emblem") },
            score = o.optString("score"),
            overs = o.optString("overs"),
            target = "",
            crr = o.optString("crr"),
            rrr = "",
            status = o.optString("status"),
            resultLabel = o.optString("inningsLabel").takeUnless { it == "null" }.orEmpty(),
            isLive = o.optBoolean("isLive", false),
            tournament = o.optJSONObject("tournament")?.let { t -> t.optString("id").takeIf { it.isNotBlank() }?.let { it to t.optString("name") } },
            // An older server doesn't send it: treat "not live" as finished, as before.
            isFinished = if (o.has("isFinished")) o.optBoolean("isFinished") else !o.optBoolean("isLive", false),
            winnerTeam = o.optInt("winnerTeam", -1).takeIf { it >= 0 } ?: winnerFromStatus(o),
            badgesUnlocked = o.optJSONArray("badgesUnlocked")?.let { arr ->
                fun JSONObject.s(k: String) = optString(k).takeUnless { it == "null" }.orEmpty()
                (0 until arr.length()).mapNotNull { i ->
                    val b = arr.optJSONObject(i) ?: return@mapNotNull null
                    MatchBadge(
                        playerId = b.s("playerId"), name = b.s("name"), photo = b.s("photo"),
                        avatar = b.s("avatar"), avatarCut = b.s("avatarCut"), key = b.s("key"),
                        label = b.s("label"), description = b.s("description"),
                        icon = b.s("icon"), tier = b.s("tier"),
                    )
                }
            }.orEmpty(),
            fanVote = FanVote.parse(o.optJSONObject("fanVote")),
            awardLikes = AwardLikes.parse(o.optJSONObject("awardLikes")),
            winPoll = WinPoll.parse(o.optJSONObject("winPoll")),
            milestones = o.optJSONArray("milestones")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val m = arr.optJSONObject(i) ?: return@mapNotNull null
                    MatchMilestone(
                        playerId = m.optString("playerId"),
                        name = m.optString("name"),
                        kind = m.optString("kind"),
                        stat = m.optString("stat"),
                        mark = m.optInt("mark"),
                        total = m.optInt("total"),
                        next = if (m.isNull("next")) null else m.optInt("next"),
                        avatar = m.optString("avatar").takeUnless { it == "null" }.orEmpty(),
                        avatarCut = m.optString("avatarCut").takeUnless { it == "null" }.orEmpty(),
                    )
                }
            },
            // Was never parsed, so MatchUiState.sport always fell back to "cricket" and
            // every match — football included — opened the cricket scorecard.
            sport = o.optString("sport", "cricket").ifBlank { "cricket" },
            football = parseFootball(o.optJSONObject("football")),
            board = parseSportBoard(o.optJSONObject("board")),

            // ── Rich live fields the backend already sends in the flat payload. ──
            // Stats arrive as strings ("34 (19)", "1-41 (3.5)"); MatchStatsMapper
            // turns them into the typed stats the hero + keypad render. Anything
            // absent stays blank/null, so the scrolling layer just hides itself.
            striker = o.optName("striker"),
            strikerStats = MatchStatsMapper.parseBatterStats(o.optString("strikerStats")),
            nonStriker = o.optName("nonStriker"),
            nonStrikerStats = MatchStatsMapper.parseBatterStats(o.optString("nonStrikerStats")),
            lastMan = o.optBoolean("lastMan", false),
            bowler = o.optName("bowler"),
            bowlerStats = MatchStatsMapper.parseBowlerStats(o.optString("bowlerStats")),
            thisOver = stringList(o.optJSONArray("thisOver")),
            ballInPlay = o.optBoolean("ballInPlay", false),
            ballMoment = o.optString("ballMoment").takeIf { it.isNotBlank() && it != "null" },
            recentOvers = recentOvers(o.optJSONArray("recentOvers")),
            overLog = overLog(o.optJSONArray("overLog")),
            partnership = o.optJSONObject("partnership")?.let { Partnership(it.optInt("runs"), it.optInt("balls")) },
            matchup = o.optJSONObject("matchup")?.let { matchup(it) },
            lastWicket = o.optJSONObject("lastWicket")?.let { LastWicket(it.optName("name"), it.optInt("runs"), it.optInt("balls")) },
            winProbability = o.optInt("winProbability", -1),
            canScore = o.optBoolean("canScore", false),
            opponentScore = o.optString("opponentScore"),
            toss = o.optString("toss"),
            venue = o.optString("venue"),
            venueBadgeName = o.optJSONObject("venueBadge")?.optString("name").orEmpty(),
            venueBadgeArea = o.optJSONObject("venueBadge")?.optString("area").orEmpty(),
            competition = o.optString("formatLabel"),
            groundLabel = o.optString("groundLabel"),
            battingTeam = o.optInt("battingTeam", 1),
            scoreBlocked = o.optName("scoreBlocked"),
            shotPlotting = o.optBoolean("shotPlotting", false),
            shotTypes = o.optBoolean("shotTypes", false),
            cricketRules = CricketMatchRules.of(o.optJSONObject("cricketRules")),
            rulesEditable = o.optBoolean("rulesEditable", false),
            commentaryOnAir = o.optJSONObject("liveCommentary")?.optBoolean("onAir", false) ?: false,
            commentaryBy = o.optJSONObject("liveCommentary")?.optName("by").orEmpty(),
            youtubeVideoId = o.optJSONObject("youtubeStream")
                ?.takeIf { it.optBoolean("live", false) }?.optName("videoId").orEmpty(),
            youtubeChannel = o.optJSONObject("youtubeStream")?.optName("channel").orEmpty(),
            isPrivate = o.optBoolean("isPrivate", false),
            innings = o.optInt("innings", 1),
            homeSquad = squad(o.optJSONArray("homeSquad")),
            awaySquad = squad(o.optJSONArray("awaySquad")),
            inningsCards = inningsCards(o.optJSONArray("inningsCards")),
            commentary = commentary(o.optJSONArray("commentary")),
            mvp = mvp(o.optJSONArray("mvp")),
            startLabel = o.optName("startLabel"),
            startIsScheduled = o.optBoolean("startIsScheduled", false),
            paused = o.optJSONObject("paused")?.let {
                MatchPause(it.optName("reason").ifBlank { "Play stopped" }, it.optLong("at", 0L))
            },
        )
    }

    /** Parse the backend's impact ranking for the MVP tab (already sorted, best first). */
    private fun mvp(arr: JSONArray?): List<MvpPlayer> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            MvpPlayer(
                name = o.optName("name"),
                playerId = o.optName("playerId"),
                photoUrl = o.optName("photo"),
                canFollow = o.optBoolean("canFollow"),
                isFollowing = o.optBoolean("isFollowing"),
                team = o.optInt("team", 1),
                teamName = o.optName("teamName"),
                points = o.optInt("points"),
                batPoints = o.optInt("batPoints"),
                bowlPoints = o.optInt("bowlPoints"),
                batLine = o.optName("batLine"),
                bowlLine = o.optName("bowlLine"),
                strikeRate = o.optName("strikeRate"),
                econ = o.optName("econ"),
                runs = o.optInt("runs"),
                ballsFaced = o.optInt("ballsFaced"),
                fours = o.optInt("fours"),
                sixes = o.optInt("sixes"),
                wickets = o.optInt("wickets"),
                ballsBowled = o.optInt("ballsBowled"),
                runsConceded = o.optInt("runsConceded"),
                maidens = o.optInt("maidens"),
            )
        }.filter { it.name.isNotBlank() }
    }

    /** Parse the ball-by-ball commentary feed. */
    private fun commentary(arr: JSONArray?): List<CommentaryLine> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val careerObj = o.optJSONObject("career")
            val career = careerObj?.let {
                CareerBatting(
                    innings = it.optInt("innings"),
                    runs = it.optInt("runs"),
                    balls = it.optInt("balls"),
                    highScore = it.optInt("highScore"),
                    avg = if (it.isNull("avg")) null else it.optDouble("avg"),
                    sr = if (it.isNull("sr")) null else it.optDouble("sr"),
                )
            }
            CommentaryLine(
                innings = o.optInt("innings", 1),
                over = o.optString("over"),
                kind = o.optString("kind", "ball"),
                text = o.optString("text"),
                label = o.optString("label"),
                runs = o.optInt("runs"),
                wicket = o.optBoolean("wicket"),
                boundary = o.optBoolean("boundary"),
                battingName = o.optString("battingName"),
                // optName, NOT optString: the server sends JSON null for a player with
                // no photo, and optString renders that as the literal string "null" —
                // non-blank, so every "has a photo?" check passed and the image loader
                // was handed "null" as a URL. Left an empty ring on every card.
                playerId = o.optName("playerId"),

                photoUrl = o.optName("photo"),
                milestoneKind = o.optString("milestoneKind"),
                detail = o.optString("detail"),
                career = career,
                bowler = o.optName("bowler"),
                striker = o.optName("striker"),
                // An older server sends no share: byes, leg-byes and wides are never the
                // batter's, and a no-ball is taken as one penalty run.
                batRuns = if (o.has("batRuns")) o.optInt("batRuns") else when (o.optString("label")) {
                    "wd", "b", "lb" -> 0
                    "nb" -> (o.optInt("runs") - 1).coerceAtLeast(0)
                    else -> o.optInt("runs")
                },
            )
        }
    }

    /** Parse the replayed per-innings scorecards from the detail payload. */
    private fun inningsCards(arr: JSONArray?): List<InningsCard> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val ex = o.optJSONObject("extras") ?: JSONObject()
            InningsCard(
                number = o.optInt("number", i + 1),
                battingTeam = o.optInt("battingTeam", 1),
                battingName = o.optString("battingName"),
                runs = o.optInt("runs"),
                wickets = o.optInt("wickets"),
                overs = o.optString("overs", "0.0"),
                runRate = o.optString("runRate", "0.00"),
                extras = InningsExtras(
                    total = ex.optInt("total"),
                    wides = ex.optInt("wd"),
                    noBalls = ex.optInt("nb"),
                    byes = ex.optInt("b"),
                    legByes = ex.optInt("lb"),
                ),
                batters = (o.optJSONArray("batters") ?: JSONArray()).let { ba ->
                    (0 until ba.length()).mapNotNull { j ->
                        val b = ba.optJSONObject(j) ?: return@mapNotNull null
                        ScorecardBatter(
                            name = b.optName("name"),
                            runs = b.optInt("runs"), balls = b.optInt("balls"),
                            fours = b.optInt("fours"), sixes = b.optInt("sixes"),
                            out = b.optBoolean("out"), dismissal = b.optString("dismissal", "not out"),
                        )
                    }.filter { it.name.isNotBlank() }
                },
                bowlers = (o.optJSONArray("bowlers") ?: JSONArray()).let { ba ->
                    (0 until ba.length()).mapNotNull { j ->
                        val b = ba.optJSONObject(j) ?: return@mapNotNull null
                        ScorecardBowler(
                            name = b.optName("name"),
                            balls = b.optInt("balls"), runs = b.optInt("runs"),
                            wickets = b.optInt("wickets"), maidens = b.optInt("maidens"),
                        )
                    }.filter { it.name.isNotBlank() }
                },
                fallOfWickets = (o.optJSONArray("fow") ?: JSONArray()).let { fa ->
                    (0 until fa.length()).mapNotNull { j ->
                        val f = fa.optJSONObject(j) ?: return@mapNotNull null
                        FallOfWicket(
                            wicketNo = f.optInt("wicketNo"),
                            score = f.optInt("score"),
                            over = f.optString("over"),
                            batter = f.optName("batter"),
                        )
                    }
                },
            )
        }
    }

    /** Like optString, but a JSON null (which Android stringifies to "null") becomes "". */
    private fun JSONObject.optName(key: String): String =
        optString(key).let { if (it.equals("null", ignoreCase = true)) "" else it }

    /** JSON string array -> non-blank Kotlin list (e.g. this-over balls). */
    private fun stringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }

    /** JSON array of {over, bowler, batters[], balls[], runs, score} -> [OverLogEntry] list (newest first). */
    private fun overLog(arr: JSONArray?): List<OverLogEntry> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val ov = arr.optJSONObject(i) ?: return@mapNotNull null
            OverLogEntry(
                over = ov.optInt("over"),
                bowler = ov.optString("bowler").takeUnless { it == "null" }.orEmpty(),
                batters = stringList(ov.optJSONArray("batters")),
                balls = stringList(ov.optJSONArray("balls")),
                runs = ov.optInt("runs"),
                score = ov.optString("score").takeUnless { it == "null" }.orEmpty(),
            )
        }
    }

    /** JSON array of {label/over, runs, balls[]} -> [RecentOver] list. */
    private fun recentOvers(arr: JSONArray?): List<RecentOver> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val ov = arr.optJSONObject(i) ?: JSONObject()
            RecentOver(
                label = ov.optString("label", ov.optString("over")),
                runs = ov.optInt("runs"),
                balls = stringList(ov.optJSONArray("balls")),
            )
        }
    }

    /** Squad arrives as either plain names or {id,name} objects. */
    private fun squad(arr: JSONArray?): List<SquadMember> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val ov = arr.optJSONObject(i)
            if (ov == null) {
                arr.optString(i).takeIf { it.isNotBlank() && !it.equals("null", true) }?.let { SquadMember("", it) }
            } else {
                val name = ov.optName("name")
                if (name.isBlank()) null
                else {
                    // Guests come through as {"id":null} — optString would stringify that to
                    // "null", which then gets sent back as a bogus player ref. Treat it as blank.
                    val id = ov.optName("id").ifBlank { ov.optName("player_id") }
                    SquadMember(
                        id = id,
                        name = name,
                        avatar = ov.optName("photo").ifBlank { ov.optName("avatar") },
                        isVerified = ov.optBoolean("is_verified", false),
                        memberBadge = ov.optName("member_badge").ifBlank { null },
                        isGuest = id.isBlank(),
                        playerAvatar = ov.optName("player_avatar"),
                        playerAvatarCut = ov.optName("player_avatar_cut"),
                        // Set when the creator marked them; most squads carry neither.
                        isCaptain = ov.optBoolean("isCaptain", false),
                        isViceCaptain = ov.optBoolean("isViceCaptain", false),
                        isBench = ov.optBoolean("isBench", false),
                        role = ov.optName("role"),
                        batStrikeRate = ov.optDouble("bat_sr").takeIf { it.isFinite() },
                        batStrikeRateSent = ov.has("bat_sr"),
                    )
                }
            }
        }
    }
}

private fun matchup(o: org.json.JSONObject): Matchup? {
    val teams = o.optJSONArray("teams") ?: return null
    if (teams.length() < 2) return null
    val parsed = (0 until 2).map { i ->
        val t = teams.optJSONObject(i) ?: org.json.JSONObject()
        val form = t.optJSONArray("form")
        MatchupTeam(
            form = (0 until (form?.length() ?: 0)).map { form!!.optJSONObject(it)?.optString("r").orEmpty() },
            compare = t.optJSONObject("compare")?.let {
                TeamCompare(it.optInt("played"), it.optInt("winPct"), it.optIntOrNull("avg"), it.optIntOrNull("high"), it.optIntOrNull("low"))
            },
        )
    }
    val h = o.optJSONObject("h2h") ?: org.json.JSONObject()
    val wins = h.optJSONArray("wins")
    val list = h.optJSONArray("matches")
    return Matchup(
        teams = parsed,
        h2hPlayed = h.optInt("played"),
        h2hWins = listOf(wins?.optInt(0) ?: 0, wins?.optInt(1) ?: 0),
        h2hMatches = (0 until (list?.length() ?: 0)).mapNotNull { i ->
            list!!.optJSONObject(i)?.let { m ->
                PastMatch(
                    id = m.optString("id"), title = m.optString("title"),
                    team1 = m.optString("team1"), team1Code = m.optString("team1Code"), team1Logo = m.optString("team1Logo"), score1 = m.optString("score1"),
                    team2 = m.optString("team2"), team2Code = m.optString("team2Code"), team2Logo = m.optString("team2Logo"), score2 = m.optString("score2"),
                    winner = m.optInt("winner"), result = m.optString("result"),
                )
            }
        },
    )
}

private fun org.json.JSONObject.optIntOrNull(key: String): Int? = if (isNull(key)) null else optInt(key)
