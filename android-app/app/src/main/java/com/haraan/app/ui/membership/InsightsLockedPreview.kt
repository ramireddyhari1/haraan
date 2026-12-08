package com.haraan.app.ui.membership

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.membership.MembershipNav

/**
 * The paywall over a match's Insights tab: the tab's own figures, drawn and then blurred,
 * with the lock on top.
 *
 * A card that only *says* "advanced insights is part of Pro" reads as a placeholder — as
 * though nothing had been built behind it. Blurring the real board says the opposite: the
 * charts are there, this match has them, and the only thing in the way is the plan. What is
 * blurred is the figures alone; the written read, which is what the plan actually buys, is
 * never sent to a viewer who isn't entitled, so there is nothing here to un-blur.
 *
 * `Modifier.blur` needs API 31. Below that it does nothing at all, which would leave the
 * figures legible, so those devices get the same content faded well down instead.
 */
@Composable
fun InsightsLockedPreview(
    message: String,
    code: String?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val choose = code == "selection_required"
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val swallow = remember { MutableInteractionSource() }

    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .heightIn(min = 420.dp, max = 540.dp)
            .clip(RoundedCornerShape(18.dp)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                // Enough blur that no figure can be read off it, little enough that the
                // charts are plainly charts — the whole point is that the tab is BUILT.
                .then(if (canBlur) Modifier.blur(9.dp) else Modifier.alpha(0.28f)),
        ) {
            content()
        }

        // A soft wash over the blur so the lock reads cleanly and the edges of the
        // charts fade out rather than being cut off mid-stroke.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.18f),
                            Color.White.copy(alpha = 0.62f),
                            Color.White.copy(alpha = 0.88f),
                        ),
                    ),
                )
                // Nothing under the blur is touchable: it is a picture of the tab, not the tab.
                .clickable(interactionSource = swallow, indication = null) {},
        )

        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .background(InsightNavy.Ground),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "ADVANCED INSIGHTS",
                    color = Color(0xFF64748B),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                message,
                color = Color(0xFF0A1322),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(InsightNavy.Blue)
                    .clickable { if (choose) MembershipNav.openInsightSports() else MembershipNav.open() }
                    .padding(horizontal = 22.dp, vertical = 12.dp),
            ) {
                Text(
                    if (choose) "Choose sports" else "Get plan",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
