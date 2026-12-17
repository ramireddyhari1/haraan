package com.haraan.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * What a tournament page shows beyond its announcement, as the server's `board` block
 * describes it: the teams entered, the fixtures (real matches) and the points table.
 */
data class TournamentBoard(
  /** The viewer is the host: may add teams and games and start fixtures. */
  val canManage: Boolean,
  val supportsFixtures: Boolean,
  /** Why fixtures aren't offered here, when they aren't. */
  val fixturesNote: String?,
  val hasTable: Boolean,
  val stages: List<Pair<String, String>>,
  val teams: List<TournamentTeamEntry>,
  val fixtures: List<TournamentFixture>,
  val table: List<PointsRow>,
  /** The winner, once the final (or a whole league) is played. */
  val champion: BoardTeam? = null,
  /** Host only: the knockout round ready to draw. */
  val nextRound: NextRound? = null,
  /** Host only: why the next round can't be drawn yet. */
  val nextRoundNote: String? = null,
  val stats: TournamentStats = TournamentStats(),
)

data class BoardTeam(val teamId: String, val name: String, val short: String, val emblem: String?)

data class NextRound(
  /** "Draw the semi-finals". */
  val title: String,
  val pairs: List<Pair<BoardTeam, BoardTeam>>,
  /** The team that goes straight through when the count is odd. */
  val bye: BoardTeam?,
)

/** One row of a leaders list; [value] is the number the list is ranked by. */
data class StatLeader(
  val name: String,
  val team: String,
  val emblem: String?,
  val value: Int,
  /** The figures beside it: "12 inn · SR 142.3 · HS 54*". */
  val detail: String,
)

data class TournamentStats(
  val runs: List<StatLeader> = emptyList(),
  val wickets: List<StatLeader> = emptyList(),
  val sixes: List<StatLeader> = emptyList(),
) {
  val isEmpty get() = runs.isEmpty() && wickets.isEmpty() && sixes.isEmpty()
}

data class TournamentTeamEntry(
  val id: String,
  val name: String,
  val short: String,
  /** A built-in crest key ("action3"), or null. */
  val emblem: String?,
  val logo: String?,
  val members: List<SquadMember>,
)

data class FixtureSide(
  val teamId: String?,
  val name: String,
  val short: String,
  val emblem: String?,
  /** "87/3 (8.0)" once batted; null before. */
  val score: String?,
)

data class TournamentFixture(
  val matchId: String,
  /** "Match 4", "Semi-final 1", "Final". */
  val label: String,
  val stage: String,
  /** scheduled · live · won · tied · no_result */
  val state: String,
  /** The match's own status line: "Kadapa Kings won by 12 runs". */
  val status: String,
  val home: FixtureSide,
  val away: FixtureSide,
  val winnerTeamId: String?,
  val venue: String,
  /** Host only, and only before the toss: what the toss screen needs. */
  val squadA: List<SquadMember>,
  val squadB: List<SquadMember>,
)

data class PointsRow(
  val position: Int,
  val teamId: String,
  val name: String,
  val short: String,
  val emblem: String?,
  val played: Int,
  val won: Int,
  val lost: Int,
  /** Ties and no-results together, as CREX's NR column. */
  val noResult: Int,
  val points: Int,
  /** "+1.250", or "-" before a result with a run rate. */
  val nrr: String,
  /** Oldest to newest, at most five: W, L, T, N. */
  val form: List<String>,
)

/** A host action the server refused, in its own words. */
class TournamentActionException(message: String) : Exception(message)

internal object TournamentBoardParser {
  private fun JSONObject.str(key: String): String? =
    optString(key).takeIf { has(key) && !isNull(key) && it.isNotBlank() && it != "null" }

  fun squad(arr: JSONArray?): List<SquadMember> = buildList {
    for (i in 0 until (arr?.length() ?: 0)) {
      val o = arr!!.optJSONObject(i) ?: continue
      val name = o.str("name") ?: continue
      add(
        SquadMember(
          id = o.str("id").orEmpty(),
          name = name,
          isCaptain = o.optBoolean("isCaptain"),
          isViceCaptain = o.optBoolean("isViceCaptain"),
          isBench = o.optBoolean("isBench"),
          isGuest = o.str("id") == null,
        )
      )
    }
  }

  private fun side(o: JSONObject?): FixtureSide = FixtureSide(
    teamId = o?.str("team_id"),
    name = o?.str("name").orEmpty(),
    short = o?.str("short").orEmpty(),
    emblem = o?.str("emblem"),
    score = o?.str("score"),
  )

  private fun team(o: JSONObject?): BoardTeam? = o?.let {
    BoardTeam(teamId = it.optString("team_id"), name = it.optString("name"), short = it.optString("short"), emblem = it.str("emblem"))
  }

  private fun leaders(arr: JSONArray?, value: String, detail: (JSONObject) -> String): List<StatLeader> = buildList {
    for (i in 0 until (arr?.length() ?: 0)) {
      val r = arr!!.optJSONObject(i) ?: continue
      add(StatLeader(name = r.optString("name"), team = r.optString("team"), emblem = r.str("emblem"), value = r.optInt(value), detail = detail(r)))
    }
  }

  private fun stats(o: JSONObject?): TournamentStats {
    if (o == null) return TournamentStats()
    val inn = { r: JSONObject -> r.optInt("innings").let { if (it == 1) "1 inn" else "$it inn" } }
    return TournamentStats(
      runs = leaders(o.optJSONArray("runs"), "runs") { "${inn(it)} · SR ${it.optString("strike_rate")} · HS ${it.optString("best")}" },
      wickets = leaders(o.optJSONArray("wickets"), "wickets") { "${inn(it)} · Econ ${it.optString("economy")} · Best ${it.optString("best")}" },
      sixes = leaders(o.optJSONArray("sixes"), "sixes") { "${it.optInt("runs")} runs · ${it.optInt("fours")} fours" },
    )
  }

  fun parse(o: JSONObject?): TournamentBoard? {
    if (o == null) return null
    val stages = o.optJSONArray("stages")
    val teams = o.optJSONArray("teams")
    val fixtures = o.optJSONArray("fixtures")
    val table = o.optJSONArray("points_table")
    return TournamentBoard(
      canManage = o.optBoolean("can_manage"),
      supportsFixtures = o.optBoolean("supports_fixtures"),
      fixturesNote = o.str("fixtures_note"),
      hasTable = o.optBoolean("has_table"),
      stages = buildList {
        for (i in 0 until (stages?.length() ?: 0)) {
          val s = stages!!.optJSONObject(i) ?: continue
          add(s.optString("key") to s.optString("label"))
        }
      },
      teams = buildList {
        for (i in 0 until (teams?.length() ?: 0)) {
          val t = teams!!.optJSONObject(i) ?: continue
          add(
            TournamentTeamEntry(
              id = t.optString("id"),
              name = t.optString("name"),
              short = t.optString("short"),
              emblem = t.str("emblem"),
              logo = t.str("logo"),
              members = squad(t.optJSONArray("members")),
            )
          )
        }
      },
      fixtures = buildList {
        for (i in 0 until (fixtures?.length() ?: 0)) {
          val f = fixtures!!.optJSONObject(i) ?: continue
          add(
            TournamentFixture(
              matchId = f.optString("match_id"),
              label = f.optString("label"),
              stage = f.optString("stage"),
              state = f.optString("state"),
              status = f.optString("status"),
              home = side(f.optJSONObject("home")),
              away = side(f.optJSONObject("away")),
              winnerTeamId = f.str("winner_team_id"),
              venue = f.optString("venue"),
              squadA = squad(f.optJSONArray("squad_a")),
              squadB = squad(f.optJSONArray("squad_b")),
            )
          )
        }
      },
      table = buildList {
        for (i in 0 until (table?.length() ?: 0)) {
          val r = table!!.optJSONObject(i) ?: continue
          val form = r.optJSONArray("form")
          add(
            PointsRow(
              position = r.optInt("position"),
              teamId = r.optString("team_id"),
              name = r.optString("name"),
              short = r.optString("short"),
              emblem = r.str("emblem"),
              played = r.optInt("played"),
              won = r.optInt("won"),
              lost = r.optInt("lost"),
              noResult = r.optInt("no_result") + r.optInt("tied"),
              points = r.optInt("points"),
              nrr = r.optString("nrr", "-"),
              form = List(form?.length() ?: 0) { form!!.optString(it) },
            )
          )
        }
      },
      champion = team(o.optJSONObject("champion")),
      nextRound = o.optJSONObject("next_round")?.let { n ->
        val pairs = n.optJSONArray("pairs")
        NextRound(
          title = n.optString("title"),
          pairs = buildList {
            for (i in 0 until (pairs?.length() ?: 0)) {
              val p = pairs!!.optJSONObject(i) ?: continue
              val h = team(p.optJSONObject("home")) ?: continue
              val a = team(p.optJSONObject("away")) ?: continue
              add(h to a)
            }
          },
          bye = team(n.optJSONObject("bye")),
        )
      },
      nextRoundNote = o.str("next_round_note"),
      stats = stats(o.optJSONObject("stats")),
    )
  }
}

/** The host's writes. Each answers with the whole tournament, board included. */
class TournamentBoardRepository(private val baseUrl: String = ApiConfig.BASE_URL) {
  private val repo = TournamentRepository(baseUrl)

  suspend fun addTeam(token: String, tournamentId: String, name: String, emblem: String?, members: List<SquadMember>): Tournament {
    val arr = JSONArray()
    members.forEach { m ->
      arr.put(
        JSONObject()
          .put("id", m.id.ifBlank { JSONObject.NULL })
          .put("name", m.name)
          .put("isCaptain", m.isCaptain)
          .put("isViceCaptain", m.isViceCaptain)
          .put("isBench", m.isBench)
      )
    }
    val body = JSONObject().put("name", name.trim()).put("emblem", emblem ?: JSONObject.NULL).put("members", arr)
    return send(token, "POST", "/api/tournaments/${enc(tournamentId)}/teams", body)
  }

  suspend fun removeTeam(token: String, tournamentId: String, teamId: String): Tournament =
    send(token, "DELETE", "/api/tournaments/${enc(tournamentId)}/teams/${enc(teamId)}", null)

  suspend fun generateFixtures(token: String, tournamentId: String): Tournament =
    send(token, "POST", "/api/tournaments/${enc(tournamentId)}/fixtures/generate", JSONObject())

  suspend fun drawNextRound(token: String, tournamentId: String): Tournament =
    send(token, "POST", "/api/tournaments/${enc(tournamentId)}/fixtures/next-round", JSONObject())

  suspend fun addFixture(token: String, tournamentId: String, homeTeamId: String, awayTeamId: String, stage: String): Tournament =
    send(
      token, "POST", "/api/tournaments/${enc(tournamentId)}/fixtures",
      JSONObject().put("home_team_id", homeTeamId.toLong()).put("away_team_id", awayTeamId.toLong()).put("stage", stage),
    )

  suspend fun removeFixture(token: String, tournamentId: String, matchId: String): Tournament =
    send(token, "DELETE", "/api/tournaments/${enc(tournamentId)}/fixtures/${enc(matchId)}", null)

  private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

  private suspend fun send(token: String, method: String, path: String, body: JSONObject?): Tournament = withContext(Dispatchers.IO) {
    val c = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
      requestMethod = method
      connectTimeout = 15000
      readTimeout = 20000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
      if (body != null) {
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
      }
    }
    try {
      if (body != null) c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
      val code = c.responseCode
      val text = ((if (code >= 400) c.errorStream else c.inputStream) ?: null)?.bufferedReader()?.use { it.readText() }.orEmpty()
      if (code !in 200..299) throw TournamentActionException(errorOf(code, text))
      repo.parsePublic(JSONObject(text).getJSONObject("data"))
    } catch (e: TournamentActionException) {
      throw e
    } catch (e: Exception) {
      throw TournamentActionException("Couldn't reach Haraan. Check your connection and try again.")
    } finally {
      c.disconnect()
    }
  }

  private fun errorOf(code: Int, body: String): String {
    val fallback = if (code == 403) "Only the host can change this tournament." else "That didn't work. Try again."
    return runCatching {
      val json = JSONObject(body)
      val errors = json.optJSONObject("errors")
      val first = errors?.keys()?.asSequence()?.firstOrNull()?.let { errors.optJSONArray(it)?.optString(0) }
      first?.takeIf { it.isNotBlank() }
        ?: json.optString("error").takeIf { it.isNotBlank() }
        ?: json.optString("message").takeIf { it.isNotBlank() }
    }.getOrNull() ?: fallback
  }
}
