package com.haraan.app.ui.matches

import androidx.compose.ui.graphics.Color
import com.haraan.app.data.SquadMember

data class BatterStats(val runs: Int, val balls: Int, val fours: Int, val sixes: Int)
data class BowlerStats(val wickets: Int, val runs: Int, val balls: Int) {
    /** Balls bowled rendered as cricket overs, e.g. 23 balls -> "3.5". */
    val overs: String get() = "${balls / 6}.${balls % 6}"
}
data class Partnership(val runs: Int, val balls: Int)

/** Info tab history (server `matchup`): form, head to head, last-ten comparison. */
data class Matchup(val teams: List<MatchupTeam>, val h2hPlayed: Int, val h2hWins: List<Int>, val h2hMatches: List<PastMatch>)
/** One side: its last five results newest first ("W", "L", "T", "-"), and a last-ten line. */
data class MatchupTeam(val form: List<String>, val compare: TeamCompare?)
data class TeamCompare(val played: Int, val winPct: Int, val avg: Int?, val high: Int?, val low: Int?)
data class PastMatch(
    val id: String, val title: String,
    val team1: String, val team1Code: String, val team1Logo: String, val score1: String,
    val team2: String, val team2Code: String, val team2Logo: String, val score2: String,
    /** 1 or 2 for the side that won, 0 for none. */
    val winner: Int, val result: String,
)
data class LastWicket(val name: String, val runs: Int, val balls: Int)
data class RecentOver(val label: String, val runs: Int, val balls: List<String>)

/** One over of the current innings for the "Recent overs" list: who bowled it, who faced, and the score when it ended. */
data class OverLogEntry(
    val over: Int,
    val bowler: String,
    val batters: List<String>,
    val balls: List<String>,
    val runs: Int,
    val score: String,
)
/** The scorer stopped play without ending the match. [atMs] is epoch ms, 0 if unknown. */
data class MatchPause(val reason: String, val atMs: Long)

// ── Full per-innings scorecard, replayed from the ball-by-ball log on the backend ──
data class ScorecardBatter(
    val name: String, val runs: Int, val balls: Int, val fours: Int, val sixes: Int,
    val out: Boolean, val dismissal: String
) {
    val strikeRate: String get() = if (balls <= 0) "—" else String.format("%.1f", runs * 100.0 / balls)
}
data class ScorecardBowler(
    val name: String, val balls: Int, val runs: Int, val wickets: Int, val maidens: Int
) {
    val overs: String get() = "${balls / 6}.${balls % 6}"
    val econ: String get() = if (balls <= 0) "—" else String.format("%.1f", runs * 6.0 / balls)
}
data class FallOfWicket(val wicketNo: Int, val score: Int, val over: String, val batter: String)

/** Real career batting for a player, aggregated from the ball log (null for guests / no history). */
data class CareerBatting(
    val innings: Int,
    val runs: Int,
    val balls: Int,
    val highScore: Int,
    val avg: Double?,   // null until they've been dismissed at least once
    val sr: Double?
)

/**
 * One line in the ball-by-ball commentary feed. [kind] is "ball", "header", or
 * "batter_in" (a new batter arriving — [career] carries their real career line).
 */
data class CommentaryLine(
    val innings: Int,
    val over: String,
    val kind: String,
    val text: String,
    val label: String,
    val runs: Int,
    val wicket: Boolean,
    val boundary: Boolean,
    val battingName: String,
    val playerId: String = "",
    /** The player's real profile photo, when they have one. Blank for guests. */
    val photoUrl: String = "",
    /** Milestone cards only: "fifty" | "century" | "partnership" | "target". */
    val milestoneKind: String = "",
    /** Milestone cards only: the supporting figures, e.g. "54 off 15 · 3x4 · 6x6". */
    val detail: String = "",
    val career: CareerBatting? = null,
    /** Balls only: who bowled it, who faced it, and the runs that came off the bat. */
    val bowler: String = "",
    val striker: String = "",
    val batRuns: Int = 0,
)
data class InningsExtras(val total: Int, val wides: Int, val noBalls: Int, val byes: Int, val legByes: Int)
data class InningsCard(
    val number: Int,
    val battingTeam: Int,
    val battingName: String,
    val runs: Int,
    val wickets: Int,
    val overs: String,
    val runRate: String,
    val extras: InningsExtras,
    val batters: List<ScorecardBatter>,
    val bowlers: List<ScorecardBowler>,
    val fallOfWickets: List<FallOfWicket>
) {
    val scoreLine: String get() = "$runs/$wickets"
}

/**
 * One row of the MVP (impact) ranking, computed on the backend from the same replayed
 * ball log the scorecard uses. [batLine] / [bowlLine] are pre-formatted and blank when
 * the player didn't bat / bowl. Fielding isn't included — the scorer never records the
 * fielder, so catches can't be credited to anyone.
 */
/**
 * One milestone from a finished match. [kind] "career": the player's career [stat] total
 * ("runs" | "wickets" | "matches" | "sixes") went past [mark] in this match; [total] is the
 * new total and [next] the next mark (null at the top). [kind] "feat": the day's [stat]
 * ("fifty" | "hundred" | "three_for" | "five_for" | "hattrick"); [mark] is the runs or
 * wickets and [total] the balls faced or runs conceded.
 */
/**
 * The fan vote on the MVP tab: viewers pick their own Player of the match after it ends.
 * [mine] is the name this viewer voted for (blank if none); [results] is best first.
 */
data class FanVote(
    val open: Boolean,
    val closesAtMillis: Long,
    val total: Int,
    val mine: String,
    val canVote: Boolean,
    val results: List<FanVoteResult>,
) {
    fun votesFor(name: String): Int =
        results.firstOrNull { it.name.equals(name, ignoreCase = true) }?.votes ?: 0

    companion object {
        /** Read the server's `fanVote` block; null when absent (live, switched off, old server). */
        fun parse(o: org.json.JSONObject?): FanVote? {
            if (o == null) return null
            fun org.json.JSONObject.s(k: String) = optString(k).takeUnless { it == "null" }.orEmpty()
            // ISO-8601 with offset ("2026-12-15T18:30:00+05:30"). SimpleDateFormat, not
            // java.time, because minSdk is 24.
            val closes = runCatching {
                java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US)
                    .parse(o.s("closesAt"))?.time ?: 0L
            }.getOrDefault(0L)
            val arr = o.optJSONArray("results")
            return FanVote(
                open = o.optBoolean("open", false),
                closesAtMillis = closes,
                total = o.optInt("total", 0),
                mine = o.s("mine"),
                canVote = o.optBoolean("canVote", false),
                results = if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { i ->
                    val r = arr.optJSONObject(i) ?: return@mapNotNull null
                    FanVoteResult(r.s("name"), r.s("playerId"), r.optInt("votes", 0))
                }.filter { it.name.isNotBlank() },
            )
        }
    }
}

data class FanVoteResult(val name: String, val playerId: String, val votes: Int)

/**
 * Likes on the MVP award cards: [counts] by player name (lower-cased), [mine] the players
 * this viewer likes (lower-cased). Any viewer can like every card once.
 */
data class AwardLikes(val canLike: Boolean, val counts: Map<String, Int>, val mine: Set<String>) {
    fun countFor(name: String): Int = counts[name.lowercase()] ?: 0
    fun likes(name: String): Boolean = name.lowercase() in mine

    companion object {
        /** Read the server's `awardLikes` block; null when absent (live, switched off, old server). */
        fun parse(o: org.json.JSONObject?): AwardLikes? {
            if (o == null) return null
            val c = o.optJSONObject("counts")
            val counts = buildMap {
                c?.keys()?.forEach { k -> put(k.lowercase(), (get(k.lowercase()) ?: 0) + c.optInt(k, 0)) }
            }
            val arr = o.optJSONArray("mine")
            val mine = if (arr == null) emptySet() else (0 until arr.length()).map { arr.optString(it).lowercase() }.toSet()
            return AwardLikes(o.optBoolean("canLike", false), counts, mine)
        }
    }
}

/**
 * "Who will win?" on the Live tab. [mine] is "home", "away" or null; the split is shown
 * once the viewer has voted or voting has closed.
 */
data class WinPoll(val open: Boolean, val canVote: Boolean, val home: Int, val away: Int, val mine: String?) {
    val total: Int get() = home + away
    val showSplit: Boolean get() = mine != null || !open

    companion object {
        /** Read the server's `winPoll` block; null when absent (switched off, old server). */
        fun parse(o: org.json.JSONObject?): WinPoll? {
            if (o == null) return null
            val mine = o.optString("mine", "").takeIf { it == "home" || it == "away" }
            return WinPoll(o.optBoolean("open", false), o.optBoolean("canVote", false), o.optInt("home", 0), o.optInt("away", 0), mine)
        }
    }
}

/** One badge a player unlocked with this match. [icon] and [tier] pick the medal artwork. */
data class MatchBadge(
    val playerId: String,
    val name: String,
    val photo: String,
    val avatar: String,
    val avatarCut: String,
    val key: String,
    val label: String,
    val description: String,
    val icon: String,
    val tier: String,
)

data class MatchMilestone(
    val playerId: String,
    val name: String,
    val kind: String,
    val stat: String,
    val mark: Int,
    val total: Int,
    val next: Int?,
    /** Their Haraan AI player avatar, and the same with its background cut away. */
    val avatar: String = "",
    val avatarCut: String = "",
    /** Profile list only: the match it happened in. */
    val matchId: Long = 0L,
    val date: String = "",
    val matchTitle: String = "",
)

data class MvpPlayer(
    val name: String,
    /**
     * The player's Haraan id, when the scorer picked them from a linked squad. Blank for a
     * name typed in free-hand, which is most of grassroots cricket - so everything keyed on
     * it ([photoUrl], the follow action) has to be optional rather than assumed.
     */
    val playerId: String = "",
    /** Their real profile photo. Blank for guests and anyone who hasn't uploaded one. */
    val photoUrl: String = "",
    /**
     * Whether a Follow button can honestly be offered: a real account behind the name, a
     * signed-in viewer, and not the viewer themselves. The server decides, because only it
     * knows who is asking.
     */
    val canFollow: Boolean = false,
    /** Whether the viewer already follows them — the button's resting state. */
    val isFollowing: Boolean = false,
    /** 1 = team1/home, 2 = team2/away — drives the row's team accent. */
    val team: Int,
    val teamName: String,
    val points: Int,
    val batPoints: Int,
    val bowlPoints: Int,
    val batLine: String,
    val bowlLine: String,
    val strikeRate: String,
    val econ: String,
    val runs: Int,
    val ballsFaced: Int,
    val fours: Int,
    val sixes: Int,
    val wickets: Int,
    val ballsBowled: Int,
    val runsConceded: Int,
    val maidens: Int
) {
    val didBat: Boolean get() = ballsFaced > 0
    val didBowl: Boolean get() = ballsBowled > 0
    /** "ALL-ROUND" / "BATTER" / "BOWLER" — what this player's impact actually came from. */
    val roleLabel: String
        get() = when {
            batPoints > 0 && bowlPoints > 0 -> "ALL-ROUND"
            bowlPoints > 0 && !didBat -> "BOWLER"
            bowlPoints > batPoints -> "BOWLER"
            else -> "BATTER"
        }
}

data class MatchUiState(
    val team1: String,
    val team1FullName: String,
    val team1Logo: String,
    val team2: String,
    val team2FullName: String,
    val team2Logo: String,
    val score: String,
    val overs: String,
    val target: String,
    val crr: String,
    val rrr: String,
    val status: String,
    /** The server's line for where the match stands, e.g. "Seethapuram won by 5 wickets". */
    val resultLabel: String = "",
    val isLive: Boolean = true,
    /** The tournament this match is a fixture of: (id, name), for the ⋮ menu's Go to tournament. */
    val tournament: Pair<String, String>? = null,
    /** Over for good (result or abandoned). A match that hasn't started is neither live nor finished. */
    val isFinished: Boolean = false,
    /** Which side won: 1 = team1, 2 = team2, 0 = live, tied or unknown. */
    val winnerTeam: Int = 0,
    /**
     * What the match meant beyond its scorecard (MVP tab, Milestones): career marks crossed
     * and the day's feats. Null when the server is too old to send them.
     */
    val milestones: List<MatchMilestone>? = null,
    /** Badges the players unlocked with this match (MVP tab, bottom). */
    val badgesUnlocked: List<MatchBadge> = emptyList(),
    /** Fan vote for Player of the match (MVP tab). Null while live or when switched off. */
    val fanVote: FanVote? = null,
    val awardLikes: AwardLikes? = null,
    val winPoll: WinPoll? = null,
    /** Sport code, e.g. "cricket", "football", "badminton". Drives which scorer/view opens. */
    val sport: String = "cricket",
    /**
     * Football's own state — scoreline, clock and timeline. Null for every other
     * sport. Held here rather than folded into the cricket fields above, because a
     * football match has no runs, overs or economy and blanking those out is how a
     * screen ends up showing cricket furniture with the numbers removed.
     */
    val football: FootballState? = null,

    /**
     * The scoreboard for volleyball, basketball, kabaddi, tennis and table tennis — the
     * sports that are neither cricket's ball-by-ball nor football's goal tally. Null for
     * those two, so a screen picks its board by which one is present.
     */
    val board: SportBoard? = null,

    // ── Result verification (create → verify → XP) ──
    /** Backend verification state: "" (n/a), "pending", "settled", or "expired". */
    val verificationStatus: String = "",
    /**
     * True when this match may record WHERE boundaries went — reserved for matches created
     * by a verified account. See LiveMatchController for why the gate exists.
     */
    val shotPlotting: Boolean = false,
    /** The scorer is asked which stroke each boundary was. Follows the creator's plan. */
    val shotTypes: Boolean = false,
    /** The scorer's match settings (wide / no-ball rules, wagon-wheel prompts). */
    val cricketRules: CricketMatchRules = CricketMatchRules(),
    /** Whether the scorer may change those settings and the overs: casual matches only. */
    val rulesEditable: Boolean = false,
    /** Someone is calling this match live right now (the header's speaker icon). */
    val commentaryOnAir: Boolean = false,
    /** Who is commentating, for the speaker's label and the listening notification. */
    val commentaryBy: String = "",
    /** The scorer's YouTube live video, once video is actually reaching YouTube. Blank otherwise. */
    val youtubeVideoId: String = "",
    /** The channel streaming it, for the player's "LIVE on …" line. */
    val youtubeChannel: String = "",
    /** A private match streams as an unlisted video; the Go live sheet says so. */
    val isPrivate: Boolean = false,
    /**
     * Why scoring would be refused despite [canScore] — currently only "profile_incomplete".
     * Blank when nothing is in the way. Lets the Score button explain itself instead of
     * opening a scorer that rejects every ball.
     */
    val scoreBlocked: String = "",
    /** True when the viewer is a captain who can still confirm this completed result. */
    val canConfirm: Boolean = false,
    /** Where the result settled once verified: "low"/"medium"/"high"/"verified". */
    val trustLevel: String = "low",
    val homeConfirmed: Boolean = false,
    val awayConfirmed: Boolean = false,

    val striker: String = "",
    val strikerStats: BatterStats? = null,
    val nonStriker: String = "",
    val nonStrikerStats: BatterStats? = null,
    /** Gully "last man stands": the current innings' last batter is batting on alone. */
    val lastMan: Boolean = false,
    val bowler: String = "",
    val bowlerStats: BowlerStats? = null,
    val partnership: Partnership? = null,
    val matchup: Matchup? = null,
    val lastWicket: LastWicket? = null,
    val thisOver: List<String> = emptyList(),
    /** The scorer tapped BALL and the result isn't in yet — the bowler is running in. */
    val ballInPlay: Boolean = false,
    /** What the scorer says is happening to the ball in play: "air", "dropped"… or null. */
    val ballMoment: String? = null,
    val recentOvers: List<RecentOver> = emptyList(),
    /** Every over of the current innings, newest first (server `overLog`). */
    val overLog: List<OverLogEntry> = emptyList(),
    val ballsLeft: Int? = null,
    val runsNeeded: Int? = null,
    /** Team1's win probability as a 0..100 percent sent by the backend; -1 = not supplied. */
    val winProbability: Int = -1,
    /** True only when the viewer created this match — gates the live-scoring "Score" button. */
    val canScore: Boolean = false,

    // ── Real match metadata (no placeholders) ──
    /** The non-batting side's score, e.g. "174/8"; blank until that innings exists. */
    val opponentScore: String = "",
    /** Toss outcome as sent by the backend, e.g. "ramiredy • Bowl"; blank if unknown. */
    val toss: String = "",
    /** Ground / turf name. */
    val venue: String = "",
    /**
     * The Haraan venue this match was BOOKED at - blank for every other match.
     * Server-resolved from the confirmed booking, never from the typed venue text.
     */
    val venueBadgeName: String = "",
    val venueBadgeArea: String = "",
    /** Format / competition label, e.g. "20 Over Match". */
    val competition: String = "",
    /** Ground type, e.g. "Box cricket" or "Matting pitch"; blank when not picked. */
    val groundLabel: String = "",
    /** "21 Aug 2026, 5:15 PM", or blank when the match records no time at all. */
    val startLabel: String = "",
    /** True when [startLabel] is a time the creator SET, false when it is when they began. */
    val startIsScheduled: Boolean = false,
    /** Play stopped by the scorer (rain, bad light…) on a match that is still live. */
    val paused: MatchPause? = null,

    // ── Live-scoring (ScoringWorkstation) state ──
    // 1 = team1 batting/chasing, 2 = team2. Drives which squad/colour the keypad uses.
    val battingTeam: Int = 1,
    /** How many innings have begun (1 during the first innings, 2 in the chase). */
    val innings: Int = 1,
    val team1Color: Color = Color(0xFF2563EB),   // brand blue
    val team2Color: Color = Color(0xFFEF4444),   // coral red
    val battingColor: Color = Color(0xFF2563EB), // mint — the on-strike accent
    val homeSquad: List<SquadMember> = emptyList(),
    val awaySquad: List<SquadMember> = emptyList(),

    /** Complete scorecard for every innings played so far (empty before any ball). */
    val inningsCards: List<InningsCard> = emptyList(),

    /** Ball-by-ball commentary feed, newest first. */
    val commentary: List<CommentaryLine> = emptyList(),

    /** Impact ranking for the MVP tab, highest points first (empty before any ball). */
    val mvp: List<MvpPlayer> = emptyList()
)

sealed class MatchScreenState {
    object Loading : MatchScreenState()
    data class Success(val data: MatchUiState) : MatchScreenState()
    data class Error(val message: String) : MatchScreenState()
    object Empty : MatchScreenState()
}

/**
 * Gully match settings the scorer can change mid-match (server: sport_state.cricket_rules,
 * CricketRules::matchRules). Defaults are standard cricket and the prompts as they always were.
 */
data class CricketMatchRules(
    /** Runs a wide is worth before any the batters run (0-5). */
    val wideRuns: Int = 1,
    /** A wide counts as one of the over's six balls. */
    val wideLegal: Boolean = false,
    val noballRuns: Int = 1,
    val noballLegal: Boolean = false,
    /** Ask where the ball went on a dot ball. */
    val wwDots: Boolean = false,
    /** Ask where the ball went on 1s, 2s and 3s. */
    val wwRuns: Boolean = false,
    /** Ask which stroke a boundary was. */
    val shotTypes: Boolean = true,
) {
    fun json(): org.json.JSONObject = org.json.JSONObject()
        .put("wide_runs", wideRuns).put("wide_legal", wideLegal)
        .put("noball_runs", noballRuns).put("noball_legal", noballLegal)
        .put("ww_dots", wwDots).put("ww_runs", wwRuns).put("shot_types", shotTypes)

    companion object {
        fun of(o: org.json.JSONObject?): CricketMatchRules {
            if (o == null) return CricketMatchRules()
            return CricketMatchRules(
                wideRuns = o.optInt("wide_runs", 1).coerceIn(0, 5),
                wideLegal = o.optBoolean("wide_legal", false),
                noballRuns = o.optInt("noball_runs", 1).coerceIn(0, 5),
                noballLegal = o.optBoolean("noball_legal", false),
                wwDots = o.optBoolean("ww_dots", false),
                wwRuns = o.optBoolean("ww_runs", false),
                shotTypes = o.optBoolean("shot_types", true),
            )
        }
    }
}
