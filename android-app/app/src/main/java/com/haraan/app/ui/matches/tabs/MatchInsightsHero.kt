package com.haraan.app.ui.matches.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haraan.app.data.SquadMember
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.theme.premiumCardShadow

// ─────────────────────────────────────────────────────────────────────────────
//  The match Insights tab in the player profile's language: a dark opening card
//  that tells the match through the players who decided it, then every section
//  in its own white card with the title inside it.
// ─────────────────────────────────────────────────────────────────────────────

/** True inside an [InsightShell]: the board's own card chrome steps aside for the shell's. */
internal val LocalInShell = compositionLocalOf { false }

private val ShellHair = Color(0xFFE6EAF0)

/** One section of the board as one white card — the profile Insights card. */
@Composable
internal fun InsightShell(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .premiumCardShadow(radius = 20.dp, ambient = 16.dp, contact = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .border(1.dp, ShellHair, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        CompositionLocalProvider(LocalInShell provides true) { content() }
    }
}

/**
 * The player's AI portrait first (the Crex-style likeness), then their photo. Blank for a
 * guest. [cut] asks for the background-free figure, for a portrait standing on a card.
 */
internal fun faceOf(name: String, squad: List<SquadMember>, cut: Boolean = false): String? {
    val key = name.trim().trimEnd('*').trim()
    if (key.isEmpty()) return null
    val m = squad.firstOrNull { it.name.trim().equals(key, ignoreCase = true) }
        ?: squad.firstOrNull { it.name.trim().startsWith(key, ignoreCase = true) || key.startsWith(it.name.trim(), ignoreCase = true) }
        ?: return null
    val pick = if (cut) m.playerAvatarCut.ifBlank { m.playerAvatar } else m.playerAvatar
    val raw = pick.ifBlank { m.avatar }.trim()
    if (raw.isBlank() || raw == "null") return null
    // Stored paths are relative to the server, as the Live tab resolves them.
    return com.haraan.app.data.ApiConfig.mediaUrl(raw)
}

private val HeroTop = Color(0xFF0F2D55)
private val HeroBottom = Color(0xFF0A1F3D)
private val Tnum = TextStyle(fontFeatureSettings = "tnum")

private data class BatHero(val name: String, val runs: Int, val balls: Int, val fours: Int, val sixes: Int, val out: Boolean)
private data class BowlHero(val name: String, val wickets: Int, val runs: Int, val overs: String)

/**
 * The opening card: the match told by its players. The top scorer stands on the right,
 * fading into the card as the profile's player card does; the result and both totals sit
 * over them; along the bottom, the best bat and the best ball, each beside their face.
 */
@Composable
internal fun MatchStoryHero(state: MatchUiState) {
    val cards = state.inningsCards.sortedBy { it.number }
    if (cards.isEmpty()) return
    val squad = state.homeSquad + state.awaySquad

    val bat = cards.flatMap { c -> c.batters }
        .filter { it.balls > 0 || it.runs > 0 }
        .maxWithOrNull(compareBy({ it.runs }, { -it.balls }))
        ?.let { BatHero(it.name, it.runs, it.balls, it.fours, it.sixes, it.out) }
    val bowl = cards.flatMap { c -> c.bowlers }
        .filter { it.balls > 0 }
        .maxWithOrNull(compareBy({ it.wickets }, { -it.runs }))
        ?.let { BowlHero(it.name, it.wickets, it.runs, it.overs) }
    val fours = cards.sumOf { c -> c.batters.sumOf { it.fours } }
    val sixes = cards.sumOf { c -> c.batters.sumOf { it.sixes } }

    val portrait = bat?.let { faceOf(it.name, squad, cut = true) }
    val headline = state.resultLabel.ifBlank { if (state.isLive) "Live now" else "Full time" }

    Box(
        Modifier
            .fillMaxWidth()
            .premiumCardShadow(radius = 22.dp, ambient = 18.dp, contact = 3.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(HeroTop, HeroBottom))),
    ) {
        if (portrait != null) {
            Box(Modifier.align(Alignment.TopEnd).width(160.dp).height(178.dp)) {
                AsyncImage(
                    model = portrait,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(0f to HeroTop, 0.22f to HeroTop.copy(alpha = 0.8f), 0.65f to HeroTop.copy(alpha = 0f)),
                    ),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0f to Color.Transparent, 0.6f to Color.Transparent, 1f to Color(0xFF0C2446)),
                    ),
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                "MATCH STORY",
                color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                headline,
                color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 25.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(if (portrait != null) 0.62f else 1f),
            )
            Spacer(Modifier.height(14.dp))
            Column(Modifier.fillMaxWidth(if (portrait != null) 0.62f else 1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                cards.forEach { c ->
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            c.battingName, color = Color.White.copy(alpha = 0.8f), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Text("${c.runs}/${c.wickets}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, style = Tnum)
                        Text(" (${c.overs})", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, style = Tnum, modifier = Modifier.padding(bottom = 2.dp))
                    }
                }
            }
            if (fours + sixes > 0) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "$fours four${if (fours == 1) "" else "s"} · $sixes six${if (sixes == 1) "" else "es"}",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, style = Tnum,
                )
            }

            if (bat != null || bowl != null) {
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    bat?.let {
                        HeroPlayer(
                            role = "Top score",
                            name = it.name,
                            figure = "${it.runs}${if (it.out) "" else "*"}",
                            sub = "${it.balls} balls" + if (it.fours + it.sixes > 0) " · ${it.fours}×4 ${it.sixes}×6" else "",
                            face = faceOf(it.name, squad),
                            ring = Color(0xFF60A5FA),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    bowl?.let {
                        HeroPlayer(
                            role = "Best bowling",
                            name = it.name,
                            figure = "${it.wickets}-${it.runs}",
                            sub = "${it.overs} overs",
                            face = faceOf(it.name, squad),
                            ring = Color(0xFF34D399),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** A player and the one figure that made them matter, face first. */
@Composable
private fun HeroPlayer(role: String, name: String, figure: String, sub: String, face: String?, ring: Color, modifier: Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeroFace(name, face, ring, 46.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(role.uppercase(), color = Color.White.copy(alpha = 0.5f), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, maxLines = 1)
            Text(
                name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(figure, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, style = Tnum, maxLines = 1)
            Text(sub, color = Color.White.copy(alpha = 0.55f), fontSize = 10.5.sp, style = Tnum, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HeroFace(name: String, face: String?, ring: Color, size: Dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" },
            color = Color.White, fontSize = (size.value * 0.34f).sp, fontWeight = FontWeight.Bold,
        )
        if (face != null) {
            AsyncImage(
                model = face, contentDescription = name, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                modifier = Modifier.matchParentSize().clip(CircleShape),
            )
        }
    }
}
