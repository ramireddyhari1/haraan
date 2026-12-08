package com.haraan.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One ranked row from GET /api/leaderboards/{scope}. */
data class LeaderboardRow(
  val rank: Int,
  val playerId: String,
  val name: String,
  val avatar: String?,
  /** The AI player-card avatar; null until the player makes one. */
  val playerAvatar: String? = null,
  /** That avatar with no background (transparent PNG); null until it's been cut out. */
  val playerAvatarCut: String? = null,
  val district: String?,
  val state: String?,
  val xp: Int,
  val matches: Int,
  /** Cricket bat/ball boards only (`board=batting|bowling`); zero on the XP board. */
  val runs: Int = 0,
  val balls: Int = 0,
  val wickets: Int = 0,
  val runsConceded: Int = 0,
  /** Runs per over on the ball board; null when no overs were recorded for him. */
  val economy: Double? = null,
)

/**
 * Public ranked leaderboards. The monthly board is ranked by RANKED XP (a single
 * list per scope — not split by batting/bowling). Returns an empty list on any
 * failure so callers can fall back to demo content.
 */
class LeaderboardRepository(
  private val baseUrl: String = ApiConfig.BASE_URL,
) {
  /**
   * @param scope "district" | "state" | "india"
   * @param location district or state name (required for district/state)
   */
  /**
   * @param sport one sport key ("volleyball"), or "All"/null for the cross-sport board.
   *   The ledger only learned which sport an XP award came from on 2026-08-20, so rows
   *   awarded before that all read as cricket — which is what they were.
   */
  suspend fun fetchBoard(
    scope: String,
    location: String?,
    limit: Int = 50,
    sport: String? = null,
    /** "batting" | "bowling" for the cricket bat/ball boards; null = the XP board. */
    board: String? = null,
  ): List<LeaderboardRow> =
    withContext(Dispatchers.IO) {
      try {
        val q = StringBuilder("?limit=$limit")
        if (!location.isNullOrBlank()) {
          q.append("&location=").append(URLEncoder.encode(location, "UTF-8"))
        }
        if (!sport.isNullOrBlank() && !sport.equals("All", ignoreCase = true)) {
          q.append("&sport=").append(URLEncoder.encode(sport.lowercase(), "UTF-8"))
        }
        if (!board.isNullOrBlank()) q.append("&board=").append(board)
        val connection = (URL("${baseUrl.trimEnd('/')}/api/leaderboards/$scope$q").openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 15000
          readTimeout = 15000
          setRequestProperty("Accept", "application/json")
        }
        val code = connection.responseCode
        val body = if (code >= 400) "" else BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
        connection.disconnect()
        if (code !in 200..299) return@withContext emptyList()

        val arr = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
        (0 until arr.length()).map { i ->
          val o = arr.getJSONObject(i)
          LeaderboardRow(
            rank = o.optInt("rank", i + 1),
            playerId = o.optString("player_id", ""),
            name = o.optString("name", ""),
            avatar = o.optString("avatar", null)?.takeIf { it.isNotBlank() && it != "null" },
            playerAvatar = o.optString("player_avatar", null)?.takeIf { it.isNotBlank() && it != "null" },
            playerAvatarCut = o.optString("player_avatar_cut", null)?.takeIf { it.isNotBlank() && it != "null" },
            district = o.optString("district", null)?.takeIf { it.isNotBlank() && it != "null" },
            state = o.optString("state", null)?.takeIf { it.isNotBlank() && it != "null" },
            xp = o.optInt("xp", 0),
            matches = o.optInt("matches", 0),
            runs = o.optInt("runs", 0),
            balls = o.optInt("balls", 0),
            wickets = o.optInt("wickets", 0),
            runsConceded = o.optInt("runs_conceded", 0),
            economy = o.optDouble("economy", Double.NaN).takeIf { !it.isNaN() },
          )
        }
      } catch (_: Exception) {
        emptyList()
      }
    }
}
