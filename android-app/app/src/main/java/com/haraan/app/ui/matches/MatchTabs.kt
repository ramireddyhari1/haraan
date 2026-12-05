package com.haraan.app.ui.matches

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.R

// Kept for sizing/indexing (e.g. pager page count); the visible labels are localized.
val tabsList = listOf("Info", "Commentary", "Live", "Scorecard", "MVP", "Insights", "Squads")

@Composable
private fun tabLabel(index: Int): String = stringResource(
    when (index) {
        0 -> R.string.tab_info
        1 -> R.string.tab_commentary
        2 -> R.string.tab_live
        3 -> R.string.tab_scorecard
        4 -> R.string.tab_mvp
        5 -> R.string.tab_insights
        else -> R.string.tab_squads
    }
)

@Composable
fun MatchTabs(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    // When the match is in progress, the "Live" tab (index 2) gets a pulsing red dot.
    liveActive: Boolean = false
) {
    val view = LocalView.current

    // One shared pulse so the live dot breathes rather than sits static.
    val pulse = rememberInfiniteTransition(label = "livePulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "liveDotAlpha"
    )

    val count = tabsList.size
    val indicatorWidth = 22.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(CrexColors.Background)
    ) {
        // Seven tabs no longer fit a phone at a readable width, so the bar scrolls: each
        // tab keeps at least 68dp (room for "Commentary") and the selected one is kept in view.
        val tabWidth = maxOf(maxWidth / count, 68.dp)
        val contentWidth = tabWidth * count
        val scroll = rememberScrollState()
        val density = LocalDensity.current
        val viewport = maxWidth
        LaunchedEffect(selectedTabIndex, tabWidth) {
            val target = with(density) { (tabWidth * selectedTabIndex - (viewport - tabWidth) / 2).toPx() }
            scroll.animateScrollTo(target.toInt().coerceIn(0, scroll.maxValue.coerceAtLeast(0)))
        }
        // The 2dp underline slides to sit centred under the selected tab, rather than
        // snapping between tabs — the single biggest "premium" tell on a tab bar.
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * selectedTabIndex + (tabWidth - indicatorWidth) / 2,
            animationSpec = tween(260),
            label = "tabIndicator"
        )

        Column(modifier = Modifier.horizontalScroll(scroll).width(contentWidth)) {
            Row(modifier = Modifier.width(contentWidth)) {
                tabsList.forEachIndexed { index, _ ->
                    val title = tabLabel(index)
                    val isSelected = selectedTabIndex == index
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) CrexColors.TextPrimary else CrexColors.TextSecondary,
                        label = "tabText"
                    )
                    // Only the Live tab (index 2) shows the pulsing dot, and only while live.
                    val showLiveDot = index == 2 && liveActive

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(tabWidth)
                            .clickable {
                                if (index != selectedTabIndex) hapticTick(view)
                                onTabSelected(index)
                            }
                            .padding(top = 9.dp, bottom = 8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // The Live glyph breathes with the pulse while the match is on.
                            Box(Modifier.alpha(if (showLiveDot) 0.55f + 0.45f * dotAlpha else 1f)) {
                                MatchTabIcon(index = index, selected = isSelected, live = showLiveDot)
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = title,
                                color = textColor,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Underline lane: full-width hairline with the sliding red indicator on top.
            Box(modifier = Modifier.width(contentWidth).height(2.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .align(Alignment.BottomCenter)
                        .background(CrexColors.Border)
                )
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(indicatorWidth)
                        .height(2.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(CrexColors.AccentRed)
                )
            }
        }
    }
}
