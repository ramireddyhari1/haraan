package com.haraan.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A team saved once in Create Match and reused — by its maker or by anyone who finds it. */
data class SavedTeam(
  val id: Long,
  val name: String,
  val sport: String,
  /** Index into the wizard's team emblems. */
  val emblem: Int,
  val members: List<SquadMember>,
  val isMine: Boolean,
  val madeBy: String?,
  val madeByDistrict: String?,
)

/** [enabled] false: /control has switched saved teams off — hide every trace of them. */
data class SavedTeamsPage(val enabled: Boolean, val teams: List<SavedTeam>)

sealed class SaveTeamResult {
  data class Saved(val team: SavedTeam) : SaveTeamResult()
  data class Failed(val message: String) : SaveTeamResult()
}

/** What the Create Match wizard needs, with the token already in hand. */
interface SavedTeamsAccess {
  /** Under 2 letters → the player's own teams; otherwise every team with [query] in its name. Null offline. */
  suspend fun search(query: String, sport: String): SavedTeamsPage?
  /** [id] null saves a new team; otherwise changes that one (its maker only). */
  suspend fun save(id: Long?, name: String, sport: String, emblem: Int, members: List<SquadMember>): SaveTeamResult
  /** A match was created with this team. */
  suspend fun markUsed(id: Long)

  object None : SavedTeamsAccess {
    override suspend fun search(query: String, sport: String): SavedTeamsPage? = SavedTeamsPage(false, emptyList())
    override suspend fun save(id: Long?, name: String, sport: String, emblem: Int, members: List<SquadMember>) =
      SaveTeamResult.Failed("Sign in to save teams.")
    override suspend fun markUsed(id: Long) = Unit
  }
}

/** /api/teams — see SavedTeamsController on the server. */
class SavedTeamRepository(
  private val baseUrl: String = ApiConfig.BASE_URL,
) {
  suspend fun search(token: String, query: String, sport: String): SavedTeamsPage? = withContext(Dispatchers.IO) {
    val q = URLEncoder.encode(query.trim(), "UTF-8")
    val s = URLEncoder.encode(sport.lowercase(), "UTF-8")
    val c = open("/api/teams?q=$q&sport=$s", "GET", token)
    try {
      if (c.responseCode !in 200..299) return@withContext null
      val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
      SavedTeamsPage(
        enabled = json.optBoolean("enabled", true),
        teams = parseTeams(json.optJSONArray("teams")),
      )
    } catch (_: Exception) {
      null
    } finally {
      c.disconnect()
    }
  }

  suspend fun save(
    token: String,
    id: Long?,
    name: String,
    sport: String,
    emblem: Int,
    members: List<SquadMember>,
  ): SaveTeamResult = withContext(Dispatchers.IO) {
    val body = JSONObject()
      .put("name", name.trim())
      .put("sport", sport.lowercase())
      .put("emblem", emblem)
      .put("members", JSONArray().apply {
        members.forEach { m ->
          put(JSONObject()
            .put("id", if (m.isGuest) "" else m.id)
            .put("name", m.name)
            .put("isGuest", m.isGuest)
            .put("isCaptain", m.isCaptain)
            .put("isViceCaptain", m.isViceCaptain)
            .put("isBench", m.isBench))
        }
      })
    val c = open(if (id == null) "/api/teams" else "/api/teams/$id", "POST", token)
    try {
      c.doOutput = true
      c.setRequestProperty("Content-Type", "application/json")
      c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
      val code = c.responseCode
      val text = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
      val json = runCatching { JSONObject(text) }.getOrNull()
      val team = json?.optJSONObject("team")?.let { parseTeam(it) }
      if (code in 200..299 && team != null) {
        SaveTeamResult.Saved(team)
      } else {
        SaveTeamResult.Failed(
          json?.optString("error", "")?.takeIf { it.isNotBlank() }
            ?: json?.optString("message", "")?.takeIf { it.isNotBlank() }
            ?: "Couldn't save the team. Try again.",
        )
      }
    } catch (_: Exception) {
      SaveTeamResult.Failed("Couldn't reach Haraan. Check your connection and try again.")
    } finally {
      c.disconnect()
    }
  }

  /** Deletes a team (its maker only). False when it didn't go through. */
  suspend fun delete(token: String, id: Long): Boolean = withContext(Dispatchers.IO) {
    val c = open("/api/teams/$id", "DELETE", token)
    try {
      c.responseCode in 200..299
    } catch (_: Exception) {
      false
    } finally {
      c.disconnect()
    }
  }

  suspend fun markUsed(token: String, id: Long) = withContext(Dispatchers.IO) {
    val c = open("/api/teams/$id/used", "POST", token)
    try {
      c.doOutput = true
      c.outputStream.use { it.write(ByteArray(0)) }
      c.responseCode
    } catch (_: Exception) {
    } finally {
      c.disconnect()
    }
    Unit
  }

  private fun open(path: String, method: String, token: String): HttpURLConnection =
    (URL("${baseUrl.trimEnd('/')}$path").openConnection() as HttpURLConnection).apply {
      requestMethod = method
      connectTimeout = 10000
      readTimeout = 15000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }

  private fun parseTeams(arr: JSONArray?): List<SavedTeam> = buildList {
    if (arr == null) return@buildList
    for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { parseTeam(it) }?.let { add(it) }
  }

  private fun parseTeam(o: JSONObject): SavedTeam? {
    val id = o.optLong("id", 0L).takeIf { it > 0 } ?: return null
    val members = buildList {
      val arr = o.optJSONArray("members") ?: JSONArray()
      for (i in 0 until arr.length()) {
        val m = arr.optJSONObject(i) ?: continue
        val name = m.optString("name", "").trim()
        if (name.isBlank()) continue
        val guest = m.optBoolean("isGuest", false)
        add(
          SquadMember(
            id = if (guest) "" else m.optString("id", ""),
            name = name,
            avatar = m.optString("avatar", "").takeIf { it != "null" }.orEmpty(),
            username = m.optString("username", "").takeIf { it.isNotBlank() && it != "null" },
            isGuest = guest,
            isCaptain = m.optBoolean("isCaptain", false),
            isViceCaptain = m.optBoolean("isViceCaptain", false),
            isBench = m.optBoolean("isBench", false),
            playerAvatarCut = m.optString("playerAvatarCut", "").takeIf { it != "null" }.orEmpty(),
            memberBadge = m.optString("memberBadge", "").takeIf { it.isNotBlank() && it != "null" },
          ),
        )
      }
    }
    val by = o.optJSONObject("created_by")
    return SavedTeam(
      id = id,
      name = o.optString("name", ""),
      sport = o.optString("sport", "cricket"),
      emblem = o.optInt("emblem", 0),
      members = members,
      isMine = o.optBoolean("is_mine", false),
      madeBy = by?.optString("name", "")?.takeIf { it.isNotBlank() && it != "null" },
      madeByDistrict = by?.optString("district", "")?.takeIf { it.isNotBlank() && it != "null" },
    )
  }
}
