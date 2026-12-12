package com.haraan.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.ApiConfig
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.matches.MatchMilestone
import com.haraan.app.ui.matches.tabs.AvatarStage
import com.haraan.app.ui.matches.tabs.MilestoneBadge
import com.haraan.app.ui.matches.tabs.MilestoneShareSheet
import com.haraan.app.ui.matches.tabs.ProgressRoad
import com.haraan.app.ui.matches.tabs.RoundShare
import com.haraan.app.ui.matches.tabs.look
import com.haraan.app.ui.matches.tabs.tierAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The profile's Milestones tab: every career mark and match feat the player has reached,
 * newest first, grouped by the match it happened in — and, on top, the road to each next
 * mark with the player's own AI avatar beside it.
 *
 * Same server rules as the match's MVP tab (CricketMilestones on the server), so a card
 * there and a row here always say the same thing.
 */

/** Where one career total stands: [last] mark passed, [next] mark ahead (null at the top). */
data class MilestoneRoad(val stat: String, val total: Int, val last: Int, val next: Int?)

data class PlayerMilestones(
    val name: String,
    val avatar: String,
    val avatarCut: String,
    val road: List<MilestoneRoad>,
    val milestones: List<MatchMilestone>,
)

/** GET /api/players/{id}/milestones; null on any failure (the tab then says so). */
suspend fun fetchPlayerMilestones(token: String?, playerId: String): PlayerMilestones? = withContext(Dispatchers.IO) {
    runCatching {
        val url = ApiConfig.BASE_URL.trimEnd('/') + "/api/players/" + URLEncoder.encode(playerId.trim(), "UTF-8") + "/milestones"
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
            if (TokenStore.isSignedIn(token)) setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            if (c.responseCode !in 200..299) return@runCatching null
            val o = JSONObject(BufferedReader(InputStreamReader(c.inputStream)).use { it.readText() })
            fun JSONObject.s(k: String) = optString(k).takeUnless { it == "null" }.orEmpty()
            val road = o.optJSONArray("road")
            val list = o.optJSONArray("milestones")
            PlayerMilestones(
                name = o.s("name"),
                avatar = o.s("avatar"),
                avatarCut = o.s("avatarCut"),
                road = (0 until (road?.length() ?: 0)).mapNotNull { i ->
                    road!!.optJSONObject(i)?.let {
                        MilestoneRoad(it.s("stat"), it.optInt("total"), it.optInt("last"), if (it.isNull("next")) null else it.optInt("next"))
                    }
                },
                milestones = (0 until (list?.length() ?: 0)).mapNotNull { i ->
                    list!!.optJSONObject(i)?.let { m ->
                        MatchMilestone(
                            playerId = m.s("playerId"), name = m.s("name"), kind = m.s("kind"), stat = m.s("stat"),
                            mark = m.optInt("mark"), total = m.optInt("total"),
                            next = if (m.isNull("next")) null else m.optInt("next"),
                            avatar = m.s("avatar"), avatarCut = m.s("avatarCut"),
                            matchId = m.optLong("matchId"), date = m.s("date"), matchTitle = m.s("title"),
                        )
                    }
                },
            )
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}

private val Ink = Color(0xFF14161A)
private val Muted = Color(0xFF6B7280)
private val num = TextStyle(fontFeatureSettings = "tnum")
private fun fmt(n: Int): String = NumberFormat.getIntegerInstance(Locale("en", "IN")).format(n)

private fun prettyDate(iso: String): String = runCatching {
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
}.getOrDefault(iso)

private fun roadLabel(stat: String) = when (stat) {
    "runs" -> "Runs"
    "wickets" -> "Wickets"
    "matches" -> "Matches"
    else -> "Sixes"
}

@Composable
internal fun ProfileMilestonesContent(
    data: PlayerMilestones,
    photoUrl: String,
    onOpenMatch: ((String) -> Unit)?,
) {
    var sharing by remember { mutableStateOf<MatchMilestone?>(null) }
    sharing?.let { m ->
        MilestoneShareSheet(
            m = m, matchId = if (m.matchId > 0) m.matchId.toString() else "", photoUrl = photoUrl,
            teamName = "", matchTitle = m.matchTitle, result = prettyDate(m.date),
            onDismiss = { sharing = null },
        )
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RoadCard(data, photoUrl)

        if (data.milestones.isEmpty()) {
            Text(
                "Milestones show up here as you play: career marks like 50 runs or 5 wickets, and the big days — a 25 in box cricket, a two-for, a fifty.",
                color = Muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 4.dp),
            )
            return@Column
        }

        Text(
            "REACHED  ·  ${data.milestones.size}",
            color = Muted, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp,
            modifier = Modifier.padding(start = 2.dp, top = 4.dp),
        )
        // One card per match, its milestones inside — the date and the game are the context.
        data.milestones.groupBy { it.matchId }.forEach { (matchId, list) ->
            val first = list.first()
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)
                    .border(1.dp, Color(0xFFE7E9EE), RoundedCornerShape(18.dp))
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (onOpenMatch != null && matchId > 0) Modifier.clickable { onOpenMatch(matchId.toString()) } else Modifier)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(first.matchTitle.ifBlank { "Match" }, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(prettyDate(first.date), color = Muted, fontSize = 11.sp)
                    }
                    if (onOpenMatch != null && matchId > 0) Text("View match", color = Color(0xFF2563EB), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                list.forEach { m ->
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF0F1F4)))
                    MilestoneRow(m, onShare = { sharing = m })
                }
            }
        }
    }
}

@Composable
private fun MilestoneRow(m: MatchMilestone, onShare: () -> Unit) {
    val look = remember(m) { m.look() }
    val accent = tierAccent(look.tier)
    Row(
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MilestoneBadge(look, 58.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    look.kicker, color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
                    modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(accent).padding(horizontal = 6.dp, vertical = 1.dp),
                )
                Spacer(Modifier.width(6.dp))
                // A career mark is already said by figure + unit; a feat's name is not.
                if (look.kicker == "TODAY") Text(look.title, color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(look.figure, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Black, style = num)
                Spacer(Modifier.width(6.dp))
                Text(look.unit, color = Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, modifier = Modifier.padding(bottom = 5.dp), maxLines = 1)
            }
            Text(look.line, color = Color(0xFF374151), fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        RoundShare(onShare)
    }
}

/**
 * The top card: the player's AI avatar on its stage, and each career total against its
 * next mark — the closest one first, because "1 run to 250" is the line that matters today.
 */
@Composable
private fun RoadCard(data: PlayerMilestones, photoUrl: String) {
    val road = data.road.sortedBy { r -> r.next?.let { n -> (n - r.total).toFloat() / (n - r.last).coerceAtLeast(1) } ?: 2f }
    val lead = road.firstOrNull()
    // A stand-in milestone, only to dress the stage in the closest mark's tier and badge.
    val stageLook = MatchMilestone(
        playerId = "", name = data.name, kind = "career", stat = lead?.stat ?: "runs",
        mark = lead?.next ?: lead?.last ?: 50, total = lead?.total ?: 0, next = null,
        avatar = data.avatar, avatarCut = data.avatarCut,
    )
    val look = remember(stageLook) { stageLook.look() }
    val accent = tierAccent(look.tier)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.10f), Color.White)))
            .border(1.dp, Color(0xFFE7E9EE), RoundedCornerShape(20.dp))
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AvatarStage(stageLook, photoUrl, look, badge = 46.dp, modifier = Modifier.width(118.dp).height(150.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("ROAD TO NEXT", color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(6.dp))
                road.forEach { r ->
                    val next = r.next
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(roadLabel(r.stat), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(
                            if (next != null) "${fmt(r.total)} / ${fmt(next)}" else fmt(r.total),
                            color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, style = num,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    val c = tierAccent(MatchMilestone("", "", "career", r.stat, next ?: r.last.coerceAtLeast(1), r.total, null).look().tier)
                    ProgressRoad(
                        if (next == null) 1f else ((r.total - r.last).toFloat() / (next - r.last).coerceAtLeast(1)).coerceIn(0.03f, 1f),
                        c,
                    )
                    if (next != null && r == lead) {
                        Text("${fmt(next - r.total)} to go", color = c, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
                    }
                    Spacer(Modifier.height(7.dp))
                }
            }
        }
    }
}
