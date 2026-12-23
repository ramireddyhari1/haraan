package com.haraan.app.ui.matches

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A finished match: a raised card holding the two final scores — the winner in full ink with
 * a "Won" tag, the other side muted — and the result under a hairline. Closes the
 * commentary feed. It replaced a red slab with a "WON" disc and a giant faded "WON" (read as
 * decoration), then a flat bordered box (read as cheap: no depth, no scores).
 */
@Composable
internal fun FinalScoreCard(
    state: MatchUiState,
    headerRight: String = "",
    fallbackResult: String = "",
    modifier: Modifier = Modifier,
) {
    val win = Color(0xFF2563EB) // brand blue
    val shape = RoundedCornerShape(20.dp)
    // Each side's last innings, from the replayed scorecards.
    fun inningsOf(team: Int) = state.inningsCards.lastOrNull { it.battingTeam == team }
    val rows = listOf(1, 2).mapNotNull { team ->
        val inn = inningsOf(team) ?: return@mapNotNull null
        val name = if (team == 1) state.team1FullName.ifBlank { state.team1 } else state.team2FullName.ifBlank { state.team2 }
        val logo = if (team == 1) state.team1Logo else state.team2Logo
        val code = if (team == 1) state.team1 else state.team2
        FinalRow(team, name, code, logo, "${inn.runs}/${inn.wickets}", inn.overs)
    }.sortedBy { if (it.team == state.winnerTeam) 0 else 1 }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(modifier)
            .shadow(elevation = 10.dp, shape = shape, ambientColor = Color(0x330F172A), spotColor = Color(0x400F172A))
            .clip(shape)
            .background(Color.White)
    ) {
        // Header band: one quiet line that says the match is over.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFF7F8FA))
                .padding(horizontal = 18.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // A drawn tick, not an icon font glyph or emoji.
            Canvas(Modifier.size(16.dp)) {
                drawCircle(win, radius = size.minDimension / 2)
                val tick = Path().apply {
                    moveTo(size.width * 0.28f, size.height * 0.52f)
                    lineTo(size.width * 0.44f, size.height * 0.67f)
                    lineTo(size.width * 0.73f, size.height * 0.36f)
                }
                drawPath(tick, Color.White, style = Stroke(width = size.width * 0.13f, cap = StrokeCap.Round))
            }
            Spacer(Modifier.width(8.dp))
            Text("Match over", color = CrexColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (headerRight.isNotBlank()) {
                Text(
                    headerRight, color = CrexColors.TextSecondary, fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEEF0F3)))

        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            rows.forEach { r ->
                val won = r.team == state.winnerTeam
                val strong = won || state.winnerTeam == 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).graphicsLayer { alpha = if (strong) 1f else 0.75f }) {
                        HeroCrest(r.code, Modifier.fillMaxSize(), iconRef = r.logo)
                    }
                    Spacer(Modifier.width(12.dp))
                    // Name and tag share the free width; the scores keep a fixed right edge.
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            r.name,
                            color = if (strong) CrexColors.TextPrimary else CrexColors.TextSecondary,
                            fontSize = 15.5.sp,
                            fontWeight = if (won) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (won) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Won", color = win, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(win.copy(alpha = 0.10f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        r.score,
                        color = if (strong) CrexColors.TextPrimary else CrexColors.TextSecondary,
                        fontSize = 19.sp,
                        fontWeight = if (won) FontWeight.Black else FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        "(${r.overs})", color = CrexColors.TextMuted, fontSize = 12.5.sp,
                        textAlign = TextAlign.End, maxLines = 1, softWrap = false,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        // Fixed so the scores line up, but grown with the reader's font size.
                        modifier = Modifier.width(46.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale)
                    )
                }
            }
            val result = state.resultLabel.ifBlank { fallbackResult }
            if (result.isNotBlank()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEEF0F3)))
                Text(result, color = win, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private data class FinalRow(val team: Int, val name: String, val code: String, val logo: String, val score: String, val overs: String)
