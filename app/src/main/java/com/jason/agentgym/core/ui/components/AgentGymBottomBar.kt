package com.jason.agentgym.core.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.navigation3.runtime.NavKey
import com.jason.agentgym.core.navigation.HomeRoute
import com.jason.agentgym.core.navigation.LearnRoute
import com.jason.agentgym.core.navigation.PracticeRoute
import com.jason.agentgym.core.navigation.ProfileRoute
import com.jason.agentgym.core.navigation.ReviewRoute

/** Data for one bottom-navigation tab. */
private data class TabItem(
    val route: NavKey,
    val label: String,
    val icon: ImageVector,
    val testTag: String,
)

private val TabItems = listOf(
    TabItem(HomeRoute, "首页", AppIcons.Home, "tab_home"),
    TabItem(LearnRoute, "学习", AppIcons.Learn, "tab_learn"),
    TabItem(PracticeRoute, "练习", AppIcons.Practice, "tab_practice"),
    TabItem(ReviewRoute, "复习", AppIcons.Review, "tab_review"),
    TabItem(ProfileRoute, "我的", AppIcons.Profile, "tab_profile"),
)

/**
 * The fixed 5-tab bottom navigation bar.
 *
 * Tapping the already-selected tab is intentionally a no-op (handled by the caller).
 */
@Composable
fun AgentGymBottomBar(
    selectedRoute: NavKey?,
    onTabSelected: (NavKey) -> Unit,
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        TabItems.forEach { tab ->
            NavigationBarItem(
                modifier = Modifier.testTag(tab.testTag),
                selected = selectedRoute == tab.route,
                onClick = { onTabSelected(tab.route) },
                icon = { Icon(imageVector = tab.icon, contentDescription = tab.label, modifier = Modifier.size(24.dp).testTag("${tab.testTag}_icon")) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
