package com.haraan.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The profile's career layer: earned tags + next milestones (sent with the profile), the
 * Trophies tab (match awards) and the Badges tab (milestone ladders). Every figure here comes
 * from the server's scorebook; the app only decides how it reads.
 */

/** A tag the player's figures earned ("Hard hitter"), with the figures that earned it. */
data class CareerTag(
  val key: String,
  val label: String,
  val sport: String?,
  val why: String,
  /** bat, bowl, field, all (all-rounder), attack, defence, any. */
  val kind: String = "any",
)

/** Style tags not unlocked yet: [matches] played of the [needed] the admin set (50). */
data class CareerTagsLocked(val sport: String, val matches: Int, val needed: Int)

/** The next locked badge on one ladder, with the player's real value against it. */
data class CareerGoal(
  val key: String,
  val label: String,
  val icon: String,
  val tier: String,
  val sport: String?,
  val metric: String,
  val value: Int,
  val threshold: Int,
)

data class CareerPath(val tags: List<CareerTag>, val next: List<CareerGoal>, val locked: CareerTagsLocked? = null)

/** Which career tabs the admin has switched on. */
data class CareerTabs(val trophies: Boolean = true, val badges: Boolean = true)

/** One scorecard line on a trophy card: "Batting" → 63* (41) | 4 4s | 2 6s | 153.66 SR. */
data class TrophySection(val title: String, val items: List<Pair<String, String>>)

data class Trophy(
  /** best_batter, best_bowler, player_of_match, top_scorer, playmaker, best_raider… */
  val award: String,
  val title: String,
  /** Scorecard notation: "63* (41)", "4/37 (5.5 ov)", "2 goals". */
  val figures: String,
  val sport: String,
  val matchId: Long,
  val matchTitle: String,
  /** The player's own side and the side they played against. */
  val team: String?,
  val opponent: String?,
  val competition: String?,
  /** win / loss / draw, or null when the match had no result. */
  val result: String?,
  val date: String?,
  val sections: List<TrophySection> = emptyList(),
)

data class TrophyCase(val total: Int, val counts: Map<String, Int>, val trophies: List<Trophy>)

data class BadgeRung(
  val key: String,
  val label: String,
  /** What the badge asks for, as written in /control; null when the admin left it blank. */
  val description: String?,
  val icon: String,
  val tier: String,
  val threshold: Int,
  val unlocked: Boolean,
  val unlockedAt: String?,
)

data class BadgeLadder(
  val sport: String?,
  val metric: String,
  val title: String,
  /** The player's value; null for a rank ladder (lower is better, so no bar). */
  val value: Int?,
  val nextThreshold: Int?,
  val unlocked: Int,
  val rungs: List<BadgeRung>,
)

data class BadgeBook(val unlocked: Int, val total: Int, val ladders: List<BadgeLadder>)

private fun JSONObject.str(key: String): String? =
  if (isNull(key)) null else optString(key, "").takeIf { it.isNotBlank() && it != "null" }

private inline fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> =
  if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it)?.let(f) }

fun parseCareerPath(o: JSONObject?): CareerPath? {
  o ?: return null
  return CareerPath(
    tags = o.optJSONArray("tags").mapObjects { t ->
      CareerTag(t.optString("key"), t.optString("label"), t.str("sport"), t.optString("why"), t.optString("kind", "any"))
    },
    locked = o.optJSONObject("locked")?.let { l ->
      CareerTagsLocked(l.optString("sport", "cricket"), l.optInt("matches", 0), l.optInt("needed", 50).coerceAtLeast(1))
    },
    next = o.optJSONArray("next").mapObjects { g ->
      CareerGoal(
        key = g.optString("key"), label = g.optString("label"), icon = g.optString("icon"),
        tier = g.optString("tier", "bronze"), sport = g.str("sport"), metric = g.optString("metric"),
        value = g.optInt("value", 0), threshold = g.optInt("threshold", 1).coerceAtLeast(1),
      )
    },
  )
}

fun parseCareerTabs(o: JSONObject?): CareerTabs =
  if (o == null) CareerTabs() else CareerTabs(o.optBoolean("trophies", true), o.optBoolean("badges", true))

class CareerRepository(private val baseUrl: String = ApiConfig.BASE_URL) {

  suspend fun trophies(token: String?, playerId: String): TrophyCase? = get(token, "/api/players/${enc(playerId)}/trophies")?.let { o ->
    val counts = o.optJSONObject("counts")
    TrophyCase(
      total = o.optInt("total", 0),
      counts = buildMap { counts?.keys()?.forEach { k -> put(k, counts.optInt(k, 0)) } },
      trophies = o.optJSONArray("trophies").mapObjects { t ->
        val m = t.optJSONObject("match") ?: JSONObject()
        Trophy(
          award = t.optString("award"), title = t.optString("title"), figures = t.optString("figures"),
          sport = t.optString("sport", "cricket"), matchId = m.optLong("id", 0L),
          matchTitle = m.optString("title", ""), team = m.str("team"), opponent = m.str("opponent"),
          competition = m.str("competition"), result = m.str("result"), date = m.str("date"),
          sections = t.optJSONArray("sections").mapObjects { sec ->
            TrophySection(
              title = sec.optString("title"),
              items = sec.optJSONArray("items").mapObjects { it.optString("v") to it.optString("u") },
            )
          },
        )
      },
    )
  }

  suspend fun badges(token: String?, playerId: String): BadgeBook? = get(token, "/api/players/${enc(playerId)}/badges")?.let { o ->
    BadgeBook(
      unlocked = o.optInt("unlocked", 0),
      total = o.optInt("total", 0),
      ladders = o.optJSONArray("ladders").mapObjects { l ->
        BadgeLadder(
          sport = l.str("sport"), metric = l.optString("metric"), title = l.optString("title"),
          value = if (l.isNull("value")) null else l.optInt("value"),
          nextThreshold = if (l.isNull("next_threshold")) null else l.optInt("next_threshold"),
          unlocked = l.optInt("unlocked", 0),
          rungs = l.optJSONArray("rungs").mapObjects { r ->
            BadgeRung(
              key = r.optString("key"), label = r.optString("label"), description = r.str("description"),
              icon = r.optString("icon"),
              tier = r.optString("tier", "bronze"), threshold = r.optInt("threshold", 0),
              unlocked = r.optBoolean("unlocked", false), unlockedAt = r.str("unlocked_at"),
            )
          },
        )
      },
    )
  }

  private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")

  /** null on any failure — the tab then says it couldn't load, never shows an empty case. */
  private suspend fun get(token: String?, path: String): JSONObject? = withContext(Dispatchers.IO) {
    runCatching {
      val c = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15000
        readTimeout = 15000
        setRequestProperty("Accept", "application/json")
        if (TokenStore.isSignedIn(token)) setRequestProperty("Authorization", "Bearer $token")
      }
      try {
        if (c.responseCode !in 200..299) return@runCatching null
        JSONObject(BufferedReader(InputStreamReader(c.inputStream)).use { it.readText() })
      } finally {
        c.disconnect()
      }
    }.getOrNull()
  }
}
