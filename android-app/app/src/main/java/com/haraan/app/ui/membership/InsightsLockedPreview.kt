package com.haraan.app.ui.membership

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.membership.MembershipNav

/**
 * The paywall over a match's Insights tab.
 *
 * A card that only *says* "advanced insights is part of Pro" reads as a placeholder — as
 * though nothing had been built behind it. So the tab draws its whole board, every
 * section of it, and blurs the lot: a reader can scroll the entire tab, see that the
 * charts are real and that this match has them, and decide on that. What is blurred is
 * the figures alone; the written read, which is what the plan actually buys, is never
 * sent to a viewer who isn't entitled, so there is nothing here to un-blur.
 */

/**
 * Enough blur that no figure can be read off the board, little enough that the charts are
 * plainly charts. `Modifier.blur` needs API 31 — below that it does nothing at all, which
 * would leave every number legible, so those devices fade the same content well down.
 */
fun Modifier.blurredForPaywall(): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) this.blur(9.dp, androidx.compose.ui.draw.BlurredEdgeTreatment(RoundedCornerShape(16.dp))) else this.alpha(0.3f)

/**
 * The lock a single section wears: small, centred on its own blurred card, and tappable
 * like the header is. One per section, so wherever a reader stops scrolling, what they
 * are looking at says plainly that it is locked and how to open it.
 */
@Composable
fun SectionLockChip(code: String?, modifier: Modifier = Modifier) {
    val choose = code == "selection_required"
    Row(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White)
            .clickable { if (choose) MembershipNav.openInsightSports() else MembershipNav.open() }
            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(InsightNavy.Ground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            if (choose) "Choose sports" else "Get plan",
            color = Color(0xFF0A1322),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * One sharp line at the top of a locked board: what is locked, and the way in. The
 * sections below say it again, each on its own.
 */
@Composable
fun InsightsLockedHeader(message: String, code: String?, modifier: Modifier = Modifier) {
    val choose = code == "selection_required"
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(InsightNavy.Ground),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "ADVANCED INSIGHTS",
                    color = Color(0xFF64748B),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    message,
                    color = Color(0xFF0A1322),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp,
                    maxLines = 2,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(InsightNavy.Blue)
                    .clickable { if (choose) MembershipNav.openInsightSports() else MembershipNav.open() }
                    .padding(horizontal = 18.dp, vertical = 11.dp),
            ) {
                Text(
                    if (choose) "Choose" else "Get plan",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
