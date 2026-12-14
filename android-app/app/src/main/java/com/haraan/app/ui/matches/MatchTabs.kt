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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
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

    // Text-only, like a broadcaster's tab bar: icons over every label read as clip-art and
    // made the row tall and busy. Each tab is as wide as its word; the bar scrolls.
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val tabX = remember { mutableStateMapOf<Int, Pair<Int, Int>>() } // index -> (x, width) px

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(CrexColors.Background)
    ) {
        val viewportPx = with(density) { maxWidth.toPx() }
        LaunchedEffect(selectedTabIndex, tabX[selectedTabIndex]) {
            val (x, w) = tabX[selectedTabIndex] ?: return@LaunchedEffect
            val target = (x - (viewportPx - w) / 2f).toInt()
            scroll.animateScrollTo(target.coerceIn(0, scroll.maxValue.coerceAtLeast(0)))
        }

        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .horizontalScroll(scroll)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                tabsList.forEachIndexed { index, _ ->
                    val title = tabLabel(index)
                    val isSelected = selectedTabIndex == index
                    val textColor by animateColorAsState(
                        // Unselected tabs in a solid slate, not the light secondary grey.
                        targetValue = if (isSelected) CrexColors.TextPrimary else androidx.compose.ui.graphics.Color(0xFF475569),
                        label = "tabText"
                    )
                    val lineColor by animateColorAsState(
                        targetValue = if (isSelected) CrexColors.AccentBlue else androidx.compose.ui.graphics.Color.Transparent,
                        label = "tabLine"
                    )
                    val showLiveDot = index == 2 && liveActive

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .onGloballyPositioned { c ->
                                tabX[index] = c.positionInParent().x.toInt() to c.size.width
                            }
                            .clickable {
                                if (index != selectedTabIndex) hapticTick(view)
                                onTabSelected(index)
                            }
                            .padding(horizontal = 14.dp)
                            .width(IntrinsicSize.Max)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 14.dp, bottom = 11.dp)
                        ) {
                            if (showLiveDot) {
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .alpha(0.35f + 0.65f * dotAlpha)
                                        .clip(CircleShape)
                                        .background(CrexColors.AccentRed)
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = title,
                                color = textColor,
                                fontSize = 15.sp,
                                fontFamily = com.haraan.app.ui.theme.PlusJakartaSans,
                                // Solid weights on both states: Medium grey read thin and washed out.
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                letterSpacing = 0.sp,
                                maxLines = 1
                            )
                        }
                        // The underline is exactly the word's width, rounded, in brand blue.
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .background(lineColor)
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(CrexColors.Border))
        }
    }
}
