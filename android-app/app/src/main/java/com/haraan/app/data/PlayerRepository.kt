package com.haraan.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL

/** A registered player resolved from a Player ID or username. */
data class PlayerLite(
  val playerId: String,
  val name: String,
  val district: String?,
  /** The @handle, when they've chosen one. Accounts created before usernames have none. */
  val username: String? = null,
  val avatar: String? = null,
  /** Their AI player avatar without its background, when they have made one. */
  val playerAvatarCut: String = "",
  /** "pro" / "hero" while their plan includes the member badge; null otherwise. */
  val memberBadge: String? = null,
)

/**
 * A player as they appear in social discovery — richer than [PlayerLite] because a
 * search result that is only a name reads dead. Kept as its own type so the squad
 * pickers that consume [PlayerLite] are untouched by the social surface.
 */
data class DiscoveredPlayer(
  val playerId: String,
  val name: String,
  val username: String?,
  val avatar: String?,
  val district: String?,
  val state: String?,
  val primarySport: String?,
  val matches: Int,
  val xp: Int,
  /** Null when nobody is signed in — the button renders as "Sign in to follow". */
  val isFollowing: Boolean?,
) {
  /** "@virat" when they have a handle, otherwise their HRN id. */
  val handleOrId: String get() = username?.let { "@$it" } ?: playerId

  /** "YSR Kadapa · 12 matches" — whichever halves actually exist. */
  val subtitle: String
    get() = listOfNotNull(
      district?.takeIf { it.isNotBlank() },
      matches.takeIf { it > 0 }?.let { "$it ${if (it == 1) "match" else "matches"}" },
    ).joinToString(" · ")
}

/** One "Players to follow" card: the discovery card plus career runs and wickets. */
data class SpotlightPlayer(
  val player: DiscoveredPlayer,
  val runs: Int,
  val wickets: Int,
  /** "pro" / "hero" while their plan includes the badge, else null — same rule as the profile. */
  val memberBadge: String? = null,
  /**
   * The two numbers under the name, in the player's own sport (R/W, G/A, PTS/REB, Won/Lost),
   * as the server chose them. Empty from an older server — the card then falls back.
   */
  val stats: List<Pair<String, Int>> = emptyList(),
)

/** The /api/players/spotlight answer — the row's heading, where it shows, and its cards. */
/** One week's featured player for the Home feed (see weeklySpotlight()). Every figure is real. */
data class WeeklySpotlight(
  val weekLabel: String,
  val area: String,
  /** This post's place in the week (1 = the best), out of [of]. */
  val rank: Int,
  val of: Int,
  val headline: String,
  /** bat | bowl | allround */
  val kind: String,
  val playerId: String?,
  val first: String,
  val last: String,
  /** The player's own photo; [avatar] (their Haraan player avatar) stands in without one. */
  val photo: String?,
  val avatar: String?,
  val verified: Boolean,
  val figure: String,
  val figureSub: String,
  val detail: String,
  val won: Boolean,
  val matchId: Int?,
  val matchTitle: String,
  val matchFormat: String,
  val place: String,
  val date: String,
  /** "<week start>:<player id>" — addresses this post's likes, comments and shares. */
  val key: String = "",
  val likeCount: Int = 0,
  val liked: Boolean = false,
  val commentCount: Int = 0,
  val shareCount: Int = 0,
)

data class PlayerSpotlight(
  val title: String,
  val liveEnabled: Boolean,
  val homeEnabled: Boolean,
  val players: List<SpotlightPlayer>,
)

/**
 * Outcome of a directory search.
 *
 * `Unauthorized` exists because collapsing it into an empty list is a lie: the app
 * would tell someone "No players for hari" when the truth is their session expired.
 * A stored token can be present and still be rejected, so "we have a token" is not
 * the same as "we are signed in" — cf. the guest-token gate.
 */
sealed interface DiscoveryOutcome {
  data class Success(val players: List<DiscoveredPlayer>) : DiscoveryOutcome
  data object Unauthorized : DiscoveryOutcome
  data object Failed : DiscoveryOutcome
}

/**
 * One photo on a player's profile grid.
 *
 * [image] is the server's root-relative path ("/storage/posts/x.jpg"), exactly the shape
 * avatars come back in — run it through [ApiConfig.mediaUrl] before handing it to a loader.
 *
 * [mine] is the SERVER's answer to "may this viewer delete it", not a local comparison of
 * ids. The grid is public, so it renders for guests too; only the owner gets the delete
 * affordance, and only the owner's DELETE is honoured.
 */
data class PlayerPost(
  val id: Long,
  val image: String,
  val caption: String?,
  val createdAt: String?,
  val mine: Boolean,
)

/** One post in the Instagram-style Home feed: the photo plus its author and like state. */
data class FeedPost(
  val id: Long,
  val image: String,
  /** All carousel images in order (at least [image]); size > 1 renders a swipeable carousel. */
  val images: List<String>,
  val caption: String?,
  val createdAt: String?,
  val likeCount: Int,
  val liked: Boolean,
  val commentCount: Int,
  val saved: Boolean,
  val mine: Boolean,
  val authorPlayerId: String?,
  val authorName: String,
  val authorUsername: String?,
  val authorAvatar: String?,
  /** Pinned to the top of the feed from /control. */
  val pinned: Boolean = false,
  /** Featured by Haraan from /control. */
  val featured: Boolean = false,
)

/** One comment on a post. */
data class FeedComment(
  val id: Long,
  val body: String,
  val createdAt: String?,
  val authorPlayerId: String?,
  val authorName: String,
  val authorUsername: String?,
  val authorAvatar: String?,
)

/** One bubble in the Home feed's stories strip — a recent public poster. */
data class FeedStory(
  val playerId: String?,
  val name: String,
  val username: String?,
  val avatar: String?,
  val image: String?,
)

/** The Home feed payload: a stories strip on top and the vertical post feed below. */
data class HomeFeed(
  val stories: List<FeedStory>,
  val posts: List<FeedPost>,
  val rules: HomeFeedRules = HomeFeedRules(),
)

/**
 * The feed switches an admin flips in /control → ActionBoard Home → Feed rules. Defaults are
 * "everything on", which is also what a server older than the rules sends (no `rules` key).
 */
data class HomeFeedRules(
  val enabled: Boolean = true,
  val message: String? = null,
  val postingEnabled: Boolean = true,
  val commentsEnabled: Boolean = true,
)

/** Report reasons, keyed as the server's PostReport::REASONS. */
val POST_REPORT_REASONS: List<Pair<String, String>> = listOf(
  "spam" to "Spam",
  "nudity" to "Nudity or sexual content",
  "violence" to "Violence or dangerous acts",
  "harassment" to "Harassment or bullying",
  "hate" to "Hate speech",
  "false_info" to "False information",
  "not_sport" to "Not about sport",
  "other" to "Something else",
)

/** One member of a team squad. Registered players have a Player ID; guests have a name only. */
/**
 * One innings in a form line.
 *
 * [headline] and [support] are already shaped for display — "31" and "(34)" for a
 * batter, "4.0-0-38-2" and "4.0 ov" for a bowler — because the two disciplines are
 * read in completely different notations and a single numeric model would only be
 * unpacked into these two strings at every call site.
 */
data class FormInnings(
    val headline: String,
    val support: String,
    val match: String,
    val date: String,
    /**
     * The one number this innings is judged by — runs for a batter, wickets for a
     * bowler. Carried separately from [headline] because that is a formatted string
     * ("31*", "4.0-0-38-2") and the UI needs to rank innings against each other.
     */
    val leadValue: Int? = null,
)

data class FormTotal(val label: String, val value: String)

/** One discipline's form: the innings, what they total, and any measured rates. */
data class FormBlock(
    val innings: List<FormInnings>,
    val totals: List<FormTotal>,
    val efficiency: List<FormTotal> = emptyList(),
)

data class PlayerForm(
    val battingStyle: String,
    val bowlingStyle: String,
    val batting: FormBlock?,
    val bowling: FormBlock?,
    /** How the player got out across their recent innings. Null from an older server or with no dismissal. */
    val dismissals: DismissalTally? = null,
    /** The stands they put on and who with, across recent matches. Null from an older server or none. */
    val partnerships: PartnershipBook? = null,
    /** The player's own line in each recent match, by match id. Empty from an older server. */
    val matches: Map<Long, MatchLine> = emptyMap(),
)

/** What the player did in one match: their batting and bowling, each null when they didn't. */
data class MatchLine(val bat: BatLine?, val bowl: BowlLine?)
data class BatLine(val runs: Int, val balls: Int, val fours: Int, val sixes: Int, val notOut: Boolean)
data class BowlLine(val overs: String, val runs: Int, val wickets: Int)

/** A batting partner: a registered player, with their own photo / AI avatar when they have one. */
data class Partner(val id: String, val name: String, val avatar: String, val playerAvatar: String)

/** One of the player's stands: [runs] the pair added off [balls] (extras included), [mine] / [theirs] off the bat. */
data class PlayerStand(
    val partner: Partner,
    val runs: Int,
    val balls: Int,
    val mine: Int,
    val theirs: Int,
    val matchId: Long,
    val date: String,
)

/** A partner across every stand with them. */
data class PartnerTotal(val partner: Partner, val runs: Int, val balls: Int, val stands: Int, val best: Int)

data class PartnershipBook(val stands: Int, val runs: Int, val best: List<PlayerStand>, val partners: List<PartnerTotal>)

/** One way of getting out ("Caught") and how many times it happened. */
data class DismissalKind(val label: String, val count: Int)

/** [outs] dismissals in [innings] batted innings, by how they happened, most frequent first. */
data class DismissalTally(val innings: Int, val outs: Int, val kinds: List<DismissalKind>)

data class SquadMember(
  val id: String,
  val name: String,
  /**
   * Their profile photo, when the squad entry is linked to a real account. Blank for a
   * guest or a free-hand name — which is most of grassroots cricket, so every caller has
   * to have a monogram ready rather than treating this as normally present.
   */
  val avatar: String = "",
  /** Admin-granted blue tick. Shown beside the name wherever this player is named. */
  val isVerified: Boolean = false,
  /** "pro" / "hero" while their plan includes the member badge; null otherwise. Server-decided. */
  val memberBadge: String? = null,
  val isGuest: Boolean = false,
  val isCaptain: Boolean = false,
  val isViceCaptain: Boolean = false,
  /** Their @handle when picked from search, so the squad list can show it. Display only. */
  val username: String? = null,
  /** Their AI player avatar, when they have made one. Blank otherwise. */
  val playerAvatar: String = "",
  /** The same avatar without its background (transparent PNG), for screens on white. */
  val playerAvatarCut: String = "",
  /** A substitute kept with a saved team: loads onto the bench, not into the playing side. */
  val isBench: Boolean = false,
  /** What they play, from their profile ("Batter · RH bat"); blank when unknown. Display only. */
  val role: String = "",
)

/**
 * Player directory lookups. Mirrors [MatchRepository]'s HttpURLConnection + JWT style.
 */
class PlayerRepository(
  private val baseUrl: String = ApiConfig.BASE_URL,
) {
  /**
   * Resolve a registered player by Player ID. Returns null when not found (404)
   * or on any error, so callers can treat it as "not a valid player".
   */
  /**
   * A player's last five innings with bat and ball.
   *
   * No token: a player's recent scores are public, and the Insights tab is read by
   * people watching a match who may not be signed in.
   */
  suspend fun fetchForm(playerId: String): PlayerForm? = withContext(Dispatchers.IO) {
    val trimmed = playerId.trim()
    if (trimmed.isEmpty()) return@withContext null

    val encoded = URLEncoder.encode(trimmed, "UTF-8")
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/$encoded/form").openConnection()
      as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 15000
      readTimeout = 20000
      setRequestProperty("Accept", "application/json")
    }

    try {
      if (connection.responseCode !in 200..299) return@withContext null
      val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      val data = JSONObject(body).optJSONObject("data") ?: return@withContext null
      PlayerForm(
        battingStyle = data.optString("battingStyle"),
        bowlingStyle = data.optString("bowlingStyle"),
        batting = parseFormBlock(data.optJSONObject("batting"), batting = true),
        bowling = parseFormBlock(data.optJSONObject("bowling"), batting = false),
        dismissals = data.optJSONObject("dismissals")?.let { d ->
          val arr = d.optJSONArray("kinds")
          val kinds = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
            arr?.optJSONObject(i)?.let { DismissalKind(it.optString("label"), it.optInt("count")) }
          }.filter { it.label.isNotBlank() && it.count > 0 }
          if (kinds.isEmpty()) null else DismissalTally(d.optInt("innings"), d.optInt("outs"), kinds)
        },
        matches = data.optJSONObject("matches")?.let { mj ->
          mj.keys().asSequence().mapNotNull { k ->
            val id = k.toLongOrNull() ?: return@mapNotNull null
            val o = mj.optJSONObject(k) ?: return@mapNotNull null
            val bat = o.optJSONObject("bat")?.let { b ->
              BatLine(b.optInt("runs"), b.optInt("balls"), b.optInt("fours"), b.optInt("sixes"), b.optBoolean("notOut"))
            }
            val bowl = o.optJSONObject("bowl")?.let { w -> BowlLine(w.optString("overs"), w.optInt("runs"), w.optInt("wickets")) }
            if (bat == null && bowl == null) null else id to MatchLine(bat, bowl)
          }.toMap()
        }.orEmpty(),
        partnerships = data.optJSONObject("partnerships")?.let { pj ->
          fun who(o: JSONObject?): Partner? {
            if (o == null) return null
            val id = o.optString("id")
            if (id.isBlank()) return null
            fun clean(k: String) = o.optString(k).takeIf { it.isNotBlank() && it != "null" }.orEmpty()
            return Partner(id, o.optString("name").ifBlank { id }, clean("avatar"), clean("playerAvatar"))
          }
          val best = pj.optJSONArray("best")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
              val o = a.optJSONObject(i) ?: return@mapNotNull null
              val partner = who(o.optJSONObject("partner")) ?: return@mapNotNull null
              PlayerStand(partner, o.optInt("runs"), o.optInt("balls"), o.optInt("mine"), o.optInt("theirs"), o.optLong("matchId"), o.optString("date"))
            }
          }.orEmpty()
          val partners = pj.optJSONArray("partners")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
              val o = a.optJSONObject(i) ?: return@mapNotNull null
              val partner = who(o.optJSONObject("partner")) ?: return@mapNotNull null
              PartnerTotal(partner, o.optInt("runs"), o.optInt("balls"), o.optInt("stands"), o.optInt("best"))
            }
          }.orEmpty()
          if (best.isEmpty()) null else PartnershipBook(pj.optInt("stands"), pj.optInt("runs"), best, partners)
        },
      )
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  /**
   * The two disciplines read in different notations, and the shaping happens here so
   * the UI never has to know which one it is holding: a batter's innings is "31" over
   * "(34)", a bowler's spell is "4.0-0-38-2" over "4.0 ov".
   */
  private fun parseFormBlock(json: JSONObject?, batting: Boolean): FormBlock? {
    if (json == null) return null
    val arr = json.optJSONArray("innings") ?: return null
    val innings = mutableListOf<FormInnings>()
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      if (batting) {
        val runs = o.optInt("runs")
        val notOut = o.optBoolean("notOut")
        innings += FormInnings(
          headline = "$runs" + if (notOut) "*" else "",
          support = "(" + o.optInt("balls") + ")",
          match = o.optString("match"),
          date = o.optString("date"),
          leadValue = runs,
        )
      } else {
        val overs = o.optString("overs")
        innings += FormInnings(
          headline = overs + "-" + o.optInt("maidens") + "-" + o.optInt("runs") + "-" + o.optInt("wickets"),
          support = "$overs ov",
          match = o.optString("match"),
          date = o.optString("date"),
          leadValue = o.optInt("wickets"),
        )
      }
    }
    if (innings.isEmpty()) return null

    fun totals(key: String): List<FormTotal> {
      val list = mutableListOf<FormTotal>()
      json.optJSONArray(key)?.let { t ->
        for (i in 0 until t.length()) {
          val o = t.optJSONObject(i) ?: continue
          list += FormTotal(o.optString("label"), o.optString("value"))
        }
      }
      return list
    }

    return FormBlock(innings = innings, totals = totals("totals"), efficiency = totals("efficiency"))
  }

  suspend fun lookup(token: String, playerId: String): PlayerLite? = withContext(Dispatchers.IO) {
    val trimmed = playerId.trim()
    if (trimmed.isEmpty()) return@withContext null

    val encoded = URLEncoder.encode(trimmed, "UTF-8")
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/lookup?playerId=$encoded").openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }

    try {
      val code = connection.responseCode
      if (code !in 200..299) return@withContext null
      val stream = connection.inputStream ?: return@withContext null
      val body = BufferedReader(InputStreamReader(stream)).use { it.readText() }
      parsePlayer(JSONObject(body), fallbackId = trimmed)
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  /**
   * Find players to add to a squad, by @username or name (an exact Player ID also works).
   *
   * This exists because the old flow demanded a teammate's Player ID (HRN-000123) typed
   * from memory — which meant in practice you could only build a squad with people
   * standing next to you. Returns empty for anything under 2 characters, and on any
   * failure, so the picker just shows nothing rather than an error mid-typing.
   */
  suspend fun search(token: String, query: String, includeSelf: Boolean = false): List<PlayerLite> = withContext(Dispatchers.IO) {
    val q = query.trim()
    if (q.length < 2) return@withContext emptyList()

    val encoded = URLEncoder.encode(q, "UTF-8")
    // The server hides the viewer by default (social search); the squad picker opts in
    // because the match creator is usually one of the players.
    val self = if (includeSelf) "&include_self=1" else ""
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/find?q=$encoded$self").openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }

    try {
      val code = connection.responseCode
      if (code !in 200..299) return@withContext emptyList()
      val stream = connection.inputStream ?: return@withContext emptyList()
      val body = BufferedReader(InputStreamReader(stream)).use { it.readText() }
      val arr = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
      buildList {
        for (i in 0 until arr.length()) {
          parsePlayer(arr.getJSONObject(i), fallbackId = "")?.let { add(it) }
        }
      }
    } catch (_: Exception) {
      emptyList()
    } finally {
      connection.disconnect()
    }
  }

  /**
   * Social search — the same `/api/players/find` endpoint the squad picker uses,
   * but parsed into the richer [DiscoveredPlayer] shape (follow state, matches, XP).
   *
   * The server resolves follow state for the whole page in one query, so a 20-result
   * search costs one round trip rather than twenty.
   */
  suspend fun discover(token: String, query: String): DiscoveryOutcome = withContext(Dispatchers.IO) {
    val q = query.trim()
    if (q.length < 2) return@withContext DiscoveryOutcome.Success(emptyList())

    val encoded = URLEncoder.encode(q, "UTF-8")
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/find?q=$encoded").openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }

    try {
      val code = connection.responseCode
      // A stored token can be expired or issued against another environment. Say so
      // rather than reporting an empty directory.
      if (code == 401 || code == 403) return@withContext DiscoveryOutcome.Unauthorized
      if (code !in 200..299) return@withContext DiscoveryOutcome.Failed

      val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      val arr = JSONObject(body).optJSONArray("results")
        ?: return@withContext DiscoveryOutcome.Success(emptyList())

      DiscoveryOutcome.Success(buildList {
        for (i in 0 until arr.length()) parseDiscovered(arr.getJSONObject(i))?.let { add(it) }
      })
    } catch (_: Exception) {
      DiscoveryOutcome.Failed
    } finally {
      connection.disconnect()
    }
  }

  /**
   * Who follows [playerId], or who they follow — `relation` is "followers" or
   * "following".
   *
   * Reuses [DiscoveryOutcome] and [parseDiscovered] because the server returns the
   * same player-card shape here as it does for search, so a follower row and a search
   * row are the same object and can share one row composable.
   */
  suspend fun followList(token: String?, playerId: String, relation: String): DiscoveryOutcome =
    withContext(Dispatchers.IO) {
      val encoded = URLEncoder.encode(playerId.trim(), "UTF-8")
      val connection = (URL("${baseUrl.trimEnd('/')}/api/players/$encoded/$relation").openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10000
        readTimeout = 10000
        setRequestProperty("Accept", "application/json")
        if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
      }

      try {
        val code = connection.responseCode
        if (code == 401 || code == 403) return@withContext DiscoveryOutcome.Unauthorized
        if (code !in 200..299) return@withContext DiscoveryOutcome.Failed

        val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
        val arr = JSONObject(body).optJSONArray("results")
          ?: return@withContext DiscoveryOutcome.Success(emptyList())

        DiscoveryOutcome.Success(buildList {
          for (i in 0 until arr.length()) parseDiscovered(arr.getJSONObject(i))?.let { add(it) }
        })
      } catch (_: Exception) {
        DiscoveryOutcome.Failed
      } finally {
        connection.disconnect()
      }
    }

  /**
   * Follow or unfollow, returning the state the SERVER settled on rather than what
   * we optimistically assumed. Null means the call failed and the caller should roll
   * its optimistic toggle back — silently leaving a filled "Following" button on a
   * request that never landed is the worst outcome here.
   *
   * POST for both directions: Android's HttpURLConnection has no dependable
   * DELETE path, which is why the API exposes a POST `/unfollow` twin.
   */
  suspend fun setFollowing(token: String, playerId: String, follow: Boolean): Boolean? =
    withContext(Dispatchers.IO) {
      val path = if (follow) "follow" else "unfollow"
      val encoded = URLEncoder.encode(playerId.trim(), "UTF-8")
      val connection = (URL("${baseUrl.trimEnd('/')}/api/players/$encoded/$path").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 10000
        readTimeout = 10000
        doOutput = true
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Authorization", "Bearer $token")
      }

      try {
        connection.outputStream.use { it.write("{}".toByteArray()) }
        if (connection.responseCode !in 200..299) return@withContext null
        val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
        JSONObject(body).optBoolean("is_following", follow)
      } catch (_: Exception) {
        null
      } finally {
        connection.disconnect()
      }
    }

  /**
   * Block or unblock a player. Returns the block state the SERVER settled on, or null
   * if the call never landed — the caller rolls its optimistic toggle back on null,
   * because a screen that says "Blocked" when nothing was blocked is a safety lie.
   *
   * A block also severs the follow in both directions server-side, so callers should
   * treat their cached follow state as stale afterwards.
   */
  suspend fun setBlocked(token: String, playerId: String, blocked: Boolean): Boolean? =
    withContext(Dispatchers.IO) {
      val path = if (blocked) "block" else "unblock"
      val encoded = URLEncoder.encode(playerId.trim(), "UTF-8")
      val connection = (URL("${baseUrl.trimEnd('/')}/api/players/$encoded/$path").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 10000
        readTimeout = 10000
        doOutput = true
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Authorization", "Bearer $token")
      }
      try {
        connection.outputStream.use { it.write("{}".toByteArray()) }
        if (connection.responseCode !in 200..299) return@withContext null
        val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
        JSONObject(body).optBoolean("is_blocked", blocked)
      } catch (_: Exception) {
        null
      } finally {
        connection.disconnect()
      }
    }

  /**
   * Stop (or restart) a player's posts in my Home feed. Returns the state the server
   * settled on, or null when the call failed so the bell can roll back.
   */
  suspend fun setFeedMuted(token: String, playerId: String, muted: Boolean): Boolean? =
    withContext(Dispatchers.IO) {
      val encoded = URLEncoder.encode(playerId.trim(), "UTF-8")
      val connection = (URL("${baseUrl.trimEnd('/')}/api/players/$encoded/feed-mute").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 10000
        readTimeout = 10000
        doOutput = true
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Authorization", "Bearer $token")
      }
      try {
        connection.outputStream.use { it.write(JSONObject().put("muted", muted).toString().toByteArray()) }
        if (connection.responseCode !in 200..299) return@withContext null
        val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
        JSONObject(body).optBoolean("feed_muted", muted)
      } catch (_: Exception) {
        null
      } finally {
        connection.disconnect()
      }
    }

  /**
   * Report a player to the moderation queue. [reason] is one of the machine keys the
   * server accepts (spam / harassment / fake_profile / inappropriate / cheating /
   * other) — the human wording lives in the app so it can change without a deploy.
   *
   * Reporting the same person twice while the first report is still open updates it
   * rather than queueing a duplicate, so the caller never has to guard against repeats.
   */
  suspend fun reportPlayer(token: String, playerId: String, reason: String, details: String?): Boolean =
    withContext(Dispatchers.IO) {
      val encoded = URLEncoder.encode(playerId.trim(), "UTF-8")
      val connection = (URL("${baseUrl.trimEnd('/')}/api/players/$encoded/report").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 10000
        readTimeout = 10000
        doOutput = true
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Authorization", "Bearer $token")
      }
      try {
        val payload = JSONObject().apply {
          put("reason", reason)
          if (!details.isNullOrBlank()) put("details", details.trim())
        }
        connection.outputStream.use { it.write(payload.toString().toByteArray()) }
        connection.responseCode in 200..299
      } catch (_: Exception) {
        false
      } finally {
        connection.disconnect()
      }
    }

  /**
   * The photo grid on [playerId]'s profile, newest first.
   *
   * Token is optional because the grid is public — a guest opening a shared profile still
   * sees the photos. Passing it when we have one is what makes `mine` true on your own
   * profile, so don't drop it. Null means the call failed; an empty list means "no posts
   * yet", and the two must stay distinguishable or a network blip renders as an empty
   * state that invites you to post something you already posted.
   */
  suspend fun posts(token: String?, playerId: String): List<PlayerPost>? = withContext(Dispatchers.IO) {
    val encoded = URLEncoder.encode(playerId.trim(), "UTF-8")
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/$encoded/posts").openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
    }

    try {
      if (connection.responseCode !in 200..299) return@withContext null
      val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      val arr = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
      buildList {
        for (i in 0 until arr.length()) parsePost(arr.getJSONObject(i))?.let { add(it) }
      }
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  /**
   * Add a photo to your OWN grid — the server takes the poster from the token, so there is
   * no player id to pass and no way to post onto someone else's profile.
   *
   * Multipart by hand, mirroring [ProfileRepository.uploadAvatar]; the field name `image`
   * has to match the controller's validation key. Returns the created post so the caller
   * can prepend it without a refetch, or null on failure.
   */
  suspend fun uploadPost(
    token: String,
    imageBytes: ByteArray,
    mimeType: String,
    caption: String? = null,
  ): PlayerPost? = withContext(Dispatchers.IO) {
    val boundary = "----HaraanBoundary${System.currentTimeMillis()}"
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/posts").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 30000
      readTimeout = 30000
      setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    val ext = when (mimeType.lowercase()) {
      "image/png" -> "png"
      "image/webp" -> "webp"
      else -> "jpg"
    }
    val lineEnd = "\r\n"
    val dashes = "--"

    try {
      connection.outputStream.use { out ->
        out.write("$dashes$boundary$lineEnd".toByteArray())
        out.write("Content-Disposition: form-data; name=\"image\"; filename=\"post.$ext\"$lineEnd".toByteArray())
        out.write("Content-Type: $mimeType$lineEnd$lineEnd".toByteArray())
        out.write(imageBytes)
        out.write(lineEnd.toByteArray())
        if (!caption.isNullOrBlank()) {
          out.write("$dashes$boundary$lineEnd".toByteArray())
          out.write("Content-Disposition: form-data; name=\"caption\"$lineEnd$lineEnd".toByteArray())
          out.write(caption.trim().toByteArray(Charsets.UTF_8))
          out.write(lineEnd.toByteArray())
        }
        out.write("$dashes$boundary$dashes$lineEnd".toByteArray())
      }
      if (connection.responseCode !in 200..299) return@withContext null
      val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      parsePost(JSONObject(body))
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  /**
   * Upload a carousel post: one or more JPEG images as `images[]`, plus an optional caption.
   * The server stores them in order (first = cover). Returns the created post (cover) or null.
   */
  suspend fun uploadPost(
    token: String,
    images: List<ByteArray>,
    caption: String? = null,
  ): PlayerPost? = withContext(Dispatchers.IO) {
    if (images.isEmpty()) return@withContext null
    val boundary = "----HaraanBoundary${System.currentTimeMillis()}"
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/posts").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 30000
      readTimeout = 60000
      setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    val lineEnd = "\r\n"
    val dashes = "--"
    try {
      connection.outputStream.use { out ->
        images.forEachIndexed { i, bytes ->
          out.write("$dashes$boundary$lineEnd".toByteArray())
          // Laravel reads a repeated `images[]` field as a file array.
          out.write("Content-Disposition: form-data; name=\"images[]\"; filename=\"post$i.jpg\"$lineEnd".toByteArray())
          out.write("Content-Type: image/jpeg$lineEnd$lineEnd".toByteArray())
          out.write(bytes)
          out.write(lineEnd.toByteArray())
        }
        if (!caption.isNullOrBlank()) {
          out.write("$dashes$boundary$lineEnd".toByteArray())
          out.write("Content-Disposition: form-data; name=\"caption\"$lineEnd$lineEnd".toByteArray())
          out.write(caption.trim().toByteArray(Charsets.UTF_8))
          out.write(lineEnd.toByteArray())
        }
        out.write("$dashes$boundary$dashes$lineEnd".toByteArray())
      }
      if (connection.responseCode !in 200..299) return@withContext null
      val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      parsePost(JSONObject(body))
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  /**
   * Delete one of your own posts. The server re-checks ownership, so a wrong id fails
   * there rather than deleting someone else's photo.
   *
   * Hits the POST twin `/posts/{id}/delete`, not the DELETE verb, for the same reason
   * [setFollowing] uses a POST `/unfollow`: HttpURLConnection has no dependable
   * DELETE-with-body path. (A method-override header would not help — Laravel only honours
   * overrides via a `_method` form field, and only once explicitly enabled.)
   */
  suspend fun deletePost(token: String, postId: Long): Boolean = withContext(Dispatchers.IO) {
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/posts/$postId/delete").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      connection.outputStream.use { it.write("{}".toByteArray()) }
      connection.responseCode in 200..299
    } catch (_: Exception) {
      false
    } finally {
      connection.disconnect()
    }
  }

  /**
   * The Instagram-style Home feed: recent posts from public accounts + a stories strip.
   * Optional auth — a token makes `liked`/`mine` accurate; without one the feed still loads.
   * Null means the call failed; an empty feed is a real, distinguishable state.
   */
  /**
   * The "Players to follow" cards for the ActionBoard Live tab and Home feed. /control
   * decides everything about the row (where it shows, heading, order, pinned players), so
   * the app only draws what comes back. Null on any failure — the row just doesn't show.
   */
  /**
   * Haraan Weekly Spotlight: last week's best nearby performance (district for a signed-in
   * player, else the device's last fix). Null when the area had nothing, or on any failure,
   * and the Home feed simply leaves the post out.
   */
  private fun spotlightUrl(key: String, tail: String) =
    URL("${baseUrl.trimEnd('/')}/api/actionboard/weekly-spotlight/${java.net.URLEncoder.encode(key, "UTF-8")}/$tail")

  /** One JSON call for the spotlight post endpoints; null on any failure. */
  private suspend fun spotlightCall(url: URL, token: String?, method: String, body: JSONObject? = null): JSONObject? = withContext(Dispatchers.IO) {
    val c = (url.openConnection() as HttpURLConnection).apply {
      requestMethod = method
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
      if (method == "POST") {
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
      }
    }
    try {
      if (method == "POST") c.outputStream.use { it.write((body ?: JSONObject()).toString().toByteArray(Charsets.UTF_8)) }
      if (c.responseCode !in 200..299) return@withContext null
      JSONObject(BufferedReader(InputStreamReader(c.inputStream)).use { it.readText() })
    } catch (_: Exception) {
      null
    } finally {
      c.disconnect()
    }
  }

  /** Like / unlike a spotlight post: the server's (liked, count), or null. */
  suspend fun setSpotlightLike(token: String, key: String, liked: Boolean): Pair<Boolean, Int>? =
    spotlightCall(spotlightUrl(key, if (liked) "like" else "unlike"), token, "POST")
      ?.let { it.optBoolean("liked") to it.optInt("like_count") }

  suspend fun spotlightComments(token: String?, key: String): List<FeedComment>? =
    spotlightCall(spotlightUrl(key, "comments"), token, "GET")?.optJSONArray("results")?.let { arr ->
      buildList { for (i in 0 until arr.length()) parseComment(arr.getJSONObject(i))?.let { add(it) } }
    }

  suspend fun addSpotlightComment(token: String, key: String, body: String): FeedComment? =
    spotlightCall(spotlightUrl(key, "comments"), token, "POST", JSONObject().put("body", body.trim()))?.let { parseComment(it) }

  /** Counts a share; the new total, or null. */
  suspend fun spotlightShared(token: String?, key: String): Int? =
    spotlightCall(spotlightUrl(key, "share"), token, "POST")?.optInt("share_count")

  suspend fun weeklySpotlight(token: String?, lat: Double?, lng: Double?): List<WeeklySpotlight>? = withContext(Dispatchers.IO) {
    val q = if (lat != null && lng != null) "?lat=%.4f&lng=%.4f".format(java.util.Locale.US, lat, lng) else ""
    val connection = (URL("${baseUrl.trimEnd('/')}/api/actionboard/weekly-spotlight$q").openConnection() as HttpURLConnection).apply {
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      if (connection.responseCode !in 200..299) return@withContext null
      val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      val items = JSONObject(body).optJSONArray("items") ?: return@withContext emptyList()
      (0 until items.length()).mapNotNull { i ->
      val d = items.optJSONObject(i) ?: return@mapNotNull null
      val p = d.optJSONObject("player") ?: return@mapNotNull null
      val m = d.optJSONObject("match")
      WeeklySpotlight(
        weekLabel = d.optString("week_label"),
        area = d.optString("area"),
        rank = d.optInt("rank", i + 1),
        of = d.optInt("of", items.length()),
        headline = d.optString("headline"),
        kind = d.optString("kind", "bat"),
        playerId = p.optString("player_id", null).clean(),
        first = p.optString("first"),
        last = p.optString("last"),
        photo = p.optString("photo", null).clean()?.let { ApiConfig.mediaUrl(it) ?: it },
        avatar = p.optString("avatar", null).clean()?.let { ApiConfig.mediaUrl(it) ?: it },
        verified = p.optBoolean("verified"),
        figure = d.optString("figure"),
        figureSub = d.optString("figure_sub"),
        detail = d.optString("detail"),
        won = d.optBoolean("won"),
        matchId = m?.optInt("id", 0)?.takeIf { it > 0 },
        matchTitle = m?.optString("title").orEmpty(),
        matchFormat = m?.optString("format").orEmpty(),
        place = m?.optString("place").orEmpty(),
        date = m?.optString("date", null).clean().orEmpty(),
        key = d.optString("key"),
        likeCount = d.optInt("like_count"),
        liked = d.optBoolean("liked"),
        commentCount = d.optInt("comment_count"),
        shareCount = d.optInt("share_count"),
      )
      }
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  suspend fun spotlight(token: String?): PlayerSpotlight? = withContext(Dispatchers.IO) {
    // Phone-book players (already matched on this device, opt-in) go first in the row. They
    // travel in the body, never the URL, and the server keeps nothing.
    val contacts = if (token.isNullOrBlank()) emptyList() else ContactFriends.names.value.keys.take(500)
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/spotlight").openConnection() as HttpURLConnection).apply {
      requestMethod = if (contacts.isEmpty()) "GET" else "POST"
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
      if (contacts.isNotEmpty()) {
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
      }
    }
    try {
      if (contacts.isNotEmpty()) {
        connection.outputStream.use {
          it.write(JSONObject().put("contacts", org.json.JSONArray(contacts)).toString().toByteArray())
        }
      }
      if (connection.responseCode !in 200..299) return@withContext null
      val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      val root = JSONObject(body)
      val arr = root.optJSONArray("players")
      PlayerSpotlight(
        title = root.optString("title", null).clean() ?: "Players to follow",
        liveEnabled = root.optBoolean("live_enabled", true),
        homeEnabled = root.optBoolean("home_enabled", true),
        players = buildList {
          if (arr != null) for (i in 0 until arr.length()) {
            val json = arr.getJSONObject(i)
            parseDiscovered(json)?.let {
              add(
                SpotlightPlayer(
                  it,
                  runs = json.optInt("runs", 0),
                  wickets = json.optInt("wickets", 0),
                  memberBadge = json.optString("member_badge", null).clean(),
                  stats = json.optJSONArray("stats")?.let { s ->
                    buildList {
                      for (j in 0 until s.length()) {
                        val o = s.optJSONObject(j) ?: continue
                        val label = o.optString("label", "").trim()
                        if (label.isNotEmpty()) add(label to o.optInt("value", 0))
                      }
                    }
                  }.orEmpty(),
                )
              )
            }
          }
        },
      )
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  suspend fun homeFeed(token: String?): HomeFeed? = withContext(Dispatchers.IO) {
    val connection = (URL("${baseUrl.trimEnd('/')}/api/posts/feed").openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      if (connection.responseCode !in 200..299) return@withContext null
      val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      val root = JSONObject(body)
      val storyArr = root.optJSONArray("stories")
      val postArr = root.optJSONArray("posts")
      val stories = buildList {
        if (storyArr != null) for (i in 0 until storyArr.length()) parseStory(storyArr.getJSONObject(i))?.let { add(it) }
      }
      val posts = buildList {
        if (postArr != null) for (i in 0 until postArr.length()) parseFeedPost(postArr.getJSONObject(i))?.let { add(it) }
      }
      val rulesJson = root.optJSONObject("rules")
      val rules = if (rulesJson == null) HomeFeedRules() else HomeFeedRules(
        enabled = rulesJson.optBoolean("enabled", true),
        message = rulesJson.optString("message", null).clean(),
        postingEnabled = rulesJson.optBoolean("posting_enabled", true),
        commentsEnabled = rulesJson.optBoolean("comments_enabled", true),
      )
      HomeFeed(stories = stories, posts = posts, rules = rules)
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  /**
   * Like or unlike a post. Hits the POST twins (`/like`, `/unlike`) rather than the DELETE
   * verb, same reason [deletePost] does. Returns the server-authoritative (liked, count) so
   * a double-tap on a slow line settles the heart from the server, not a local guess; null
   * on failure so the caller can roll the optimistic toggle back.
   */
  suspend fun setLike(token: String, postId: Long, liked: Boolean): Pair<Boolean, Int>? = withContext(Dispatchers.IO) {
    val path = if (liked) "like" else "unlike"
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/posts/$postId/$path").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      connection.outputStream.use { it.write("{}".toByteArray()) }
      if (connection.responseCode !in 200..299) return@withContext null
      val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      val root = JSONObject(body)
      root.optBoolean("liked", liked) to root.optInt("like_count", 0)
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  /** Edit your own post's caption. Returns true on success. */
  suspend fun updateCaption(token: String, postId: Long, caption: String?): Boolean = withContext(Dispatchers.IO) {
    val payload = JSONObject().put("caption", caption?.trim() ?: "")
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/posts/$postId/caption").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
      connection.responseCode in 200..299
    } catch (_: Exception) {
      false
    } finally {
      connection.disconnect()
    }
  }

  /** Save / unsave (bookmark) a post. Returns true on success. Uses the POST twins. */
  suspend fun setSave(token: String, postId: Long, saved: Boolean): Boolean = withContext(Dispatchers.IO) {
    val path = if (saved) "save" else "unsave"
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/posts/$postId/$path").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      connection.outputStream.use { it.write("{}".toByteArray()) }
      connection.responseCode in 200..299
    } catch (_: Exception) {
      false
    } finally {
      connection.disconnect()
    }
  }

  /**
   * Report a post to Haraan's moderators. Returns null on failure, else whether the report
   * took the post down (enough people reported it), so the caller can drop it from the list.
   */
  suspend fun reportPost(token: String, postId: Long, reason: String, details: String?): Boolean? = withContext(Dispatchers.IO) {
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/posts/$postId/report").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      val body = JSONObject().put("reason", reason)
      if (!details.isNullOrBlank()) body.put("details", details)
      connection.outputStream.use { it.write(body.toString().toByteArray()) }
      if (connection.responseCode !in 200..299) return@withContext null
      val text = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      JSONObject(text).optBoolean("hidden", false)
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  /** A post's comment thread (oldest first). Null on failure. */
  suspend fun postComments(token: String?, postId: Long): List<FeedComment>? = withContext(Dispatchers.IO) {
    val connection = (URL("${baseUrl.trimEnd('/')}/api/posts/$postId/comments").openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      if (connection.responseCode !in 200..299) return@withContext null
      val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      val arr = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
      buildList {
        for (i in 0 until arr.length()) parseComment(arr.getJSONObject(i))?.let { add(it) }
      }
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  /** Post a comment. Returns the created comment (prepend/append without a refetch), or null. */
  suspend fun addComment(token: String, postId: Long, body: String): FeedComment? = withContext(Dispatchers.IO) {
    val payload = JSONObject().put("body", body.trim())
    val connection = (URL("${baseUrl.trimEnd('/')}/api/players/posts/$postId/comments").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 10000
      readTimeout = 10000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
      if (connection.responseCode !in 200..299) return@withContext null
      val respBody = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
      parseComment(JSONObject(respBody))
    } catch (_: Exception) {
      null
    } finally {
      connection.disconnect()
    }
  }

  private fun parseComment(json: JSONObject): FeedComment? {
    val id = json.optLong("id", 0L).takeIf { it > 0L } ?: return null
    val body = json.optString("body", "").clean() ?: return null
    val author = json.optJSONObject("author")
    return FeedComment(
      id = id,
      body = body,
      createdAt = json.optString("created_at", null).clean(),
      authorPlayerId = author?.optString("player_id", null).clean(),
      authorName = author?.optString("name", null).clean() ?: "Player",
      authorUsername = author?.optString("username", null).clean(),
      authorAvatar = author?.optString("avatar", null).clean(),
    )
  }

  private fun parsePost(json: JSONObject): PlayerPost? {
    val id = json.optLong("id", 0L).takeIf { it > 0L } ?: return null
    val image = json.optString("image", "").clean() ?: return null
    return PlayerPost(
      id = id,
      image = image,
      caption = json.optString("caption", null).clean(),
      createdAt = json.optString("created_at", null).clean(),
      mine = json.optBoolean("mine", false),
    )
  }

  private fun parseFeedPost(json: JSONObject): FeedPost? {
    val id = json.optLong("id", 0L).takeIf { it > 0L } ?: return null
    val image = json.optString("image", "").clean() ?: return null
    val author = json.optJSONObject("author")
    val imagesArr = json.optJSONArray("images")
    val images = buildList {
      if (imagesArr != null) for (i in 0 until imagesArr.length()) imagesArr.optString(i, null).clean()?.let { add(it) }
    }.ifEmpty { listOf(image) }
    return FeedPost(
      id = id,
      image = image,
      images = images,
      caption = json.optString("caption", null).clean(),
      createdAt = json.optString("created_at", null).clean(),
      likeCount = json.optInt("like_count", 0),
      liked = json.optBoolean("liked", false),
      commentCount = json.optInt("comment_count", 0),
      saved = json.optBoolean("saved", false),
      mine = json.optBoolean("mine", false),
      authorPlayerId = author?.optString("player_id", null).clean(),
      authorName = author?.optString("name", null).clean() ?: "Player",
      authorUsername = author?.optString("username", null).clean(),
      authorAvatar = author?.optString("avatar", null).clean(),
      pinned = json.optBoolean("pinned", false),
      featured = json.optBoolean("featured", false),
    )
  }

  private fun parseStory(json: JSONObject): FeedStory? {
    val name = json.optString("name", null).clean() ?: "Player"
    return FeedStory(
      playerId = json.optString("player_id", null).clean(),
      name = name,
      username = json.optString("username", null).clean(),
      avatar = json.optString("avatar", null).clean(),
      image = json.optString("image", null).clean(),
    )
  }

  private fun parseDiscovered(json: JSONObject): DiscoveredPlayer? {
    val id = json.optString("player_id", "").takeIf { it.isNotBlank() } ?: return null
    return DiscoveredPlayer(
      playerId = id,
      name = json.optString("name", "").takeIf { it.isNotBlank() } ?: "Player",
      username = json.optString("username", null).clean(),
      avatar = json.optString("avatar", null).clean(),
      district = json.optString("district", null).clean(),
      state = json.optString("state", null).clean(),
      primarySport = json.optString("primary_sport", null).clean(),
      matches = json.optInt("matches", 0),
      xp = json.optInt("xp", 0),
      // `optBoolean` can't distinguish false from absent, so read the raw value.
      isFollowing = if (json.isNull("is_following")) null else json.optBoolean("is_following"),
    )
  }

  private fun parsePlayer(json: JSONObject, fallbackId: String): PlayerLite? {
    val id = json.optString("player_id", fallbackId).takeIf { it.isNotBlank() } ?: return null
    return PlayerLite(
      playerId = id,
      name = json.optString("name", ""),
      district = json.optString("district", null).clean(),
      username = json.optString("username", null).clean(),
      avatar = json.optString("avatar", null).clean(),
      playerAvatarCut = json.optString("player_avatar_cut", null).clean().orEmpty(),
      memberBadge = json.optString("member_badge", null).clean(),
    )
  }

  private fun String?.clean(): String? = this?.takeIf { it.isNotBlank() && it != "null" }
}
