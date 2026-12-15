package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AvTimer
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.i18n.appStr
import com.example.ui.theme.ClockAccentOrange
import com.example.ui.theme.ClockInactiveGray
import com.example.ui.theme.ClockTabActivePill
import com.example.ui.theme.ClockTabBarBorder
import com.example.ui.theme.ClockTabBarContainer

enum class ClockTab(val testTag: String) {
    WORLD_CLOCK("clock_tab_world_clock"),
    ALARMS("clock_tab_alarms"),
    STOPWATCH("clock_tab_stopwatch"),
    TIMERS("clock_tab_timers")
}

data class ClockTabItem<T>(
    val id: T,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

@Composable
fun rememberDefaultClockTabs(): List<ClockTabItem<ClockTab>> {
    val worldClockLabel = appStr(R.string.clock_tab_world_clock)
    val alarmsLabel = appStr(R.string.clock_tab_alarms)
    val stopwatchLabel = appStr(R.string.clock_tab_stopwatch)
    val timersLabel = appStr(R.string.clock_tab_timers)
    return listOf(
        ClockTabItem(
            id = ClockTab.WORLD_CLOCK,
            label = worldClockLabel,
            icon = Icons.Outlined.Language,
            testTag = ClockTab.WORLD_CLOCK.testTag
        ),
        ClockTabItem(
            id = ClockTab.ALARMS,
            label = alarmsLabel,
            icon = Icons.Outlined.Alarm,
            testTag = ClockTab.ALARMS.testTag
        ),
        ClockTabItem(
            id = ClockTab.STOPWATCH,
            label = stopwatchLabel,
            icon = Icons.Outlined.Timer,
            testTag = ClockTab.STOPWATCH.testTag
        ),
        ClockTabItem(
            id = ClockTab.TIMERS,
            label = timersLabel,
            icon = Icons.Outlined.AvTimer,
            testTag = ClockTab.TIMERS.testTag
        )
    )
}

/**
 * Reusable floating pill-shaped bottom tab bar styled like the iOS Clock navigation bar.
 */
@Composable
fun <T> ClockBottomTabBar(
    tabs: List<ClockTabItem<T>>,
    selectedTab: T,
    onSelectTab: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .testTag("clock_bottom_tab_bar"),
            shape = RoundedCornerShape(32.dp),
            color = ClockTabBarContainer,
            border = BorderStroke(1.dp, ClockTabBarBorder),
            tonalElevation = 6.dp,
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { item ->
                    val isSelected = item.id == selectedTab
                    val pillColor by animateColorAsState(
                        targetValue = if (isSelected) ClockTabActivePill else Color.Transparent,
                        animationSpec = spring(),
                        label = "clockTabPill"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) ClockAccentOrange else ClockInactiveGray,
                        animationSpec = spring(),
                        label = "clockTabContent"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(26.dp))
                            .background(pillColor)
                            .clickable(
                                role = Role.Tab,
                                onClick = { onSelectTab(item.id) }
                            )
                            .minimumInteractiveComponentSize()
                            .semantics { selected = isSelected }
                            .testTag(item.testTag)
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = item.label,
                                color = contentColor,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
