package com.jason.agentgym

import androidx.compose.foundation.layout.Arrangement
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.roundToInt
import com.jason.agentgym.core.datastore.ThemeMode
import com.jason.agentgym.core.navigation.HomeRoute
import com.jason.agentgym.core.ui.components.AgentGymBottomBar
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.core.ui.theme.AgentGymTheme
import com.jason.agentgym.core.ui.theme.AppTextStyles
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IconSmokeUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun bottomTabsOwnActualIconNodes() {
        rule.runOnUiThread {
            rule.activity.setContent { AgentGymTheme(ThemeMode.LIGHT) { AgentGymBottomBar(HomeRoute, {}) } }
        }
        listOf("home", "learn", "practice", "review", "profile").forEach { tab ->
            rule.onNodeWithTag("tab_${tab}_icon", useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test fun filledCatalogHasVisibleRasterContours() {
        val icons = listOf(
            "Home" to AppIcons.Home, "Learn" to AppIcons.Learn, "Practice" to AppIcons.Practice,
            "Review" to AppIcons.Review, "Profile" to AppIcons.Profile, "Back" to AppIcons.Back,
            "Chevron" to AppIcons.ChevronRight, "Favorite" to AppIcons.Favorite, "Note" to AppIcons.Note,
            "Highlight" to AppIcons.Highlight, "Search" to AppIcons.Search, "Check" to AppIcons.Check,
            "Error" to AppIcons.Error, "Warning" to AppIcons.Warning, "Info" to AppIcons.Info,
            "Clock" to AppIcons.Clock, "Map" to AppIcons.Map, "Play" to AppIcons.Play,
            "Target" to AppIcons.Target, "Stats" to AppIcons.Stats, "Book" to AppIcons.Book,
        )
        rule.runOnUiThread { rule.activity.setContent {
            AgentGymTheme(ThemeMode.LIGHT) {
                Surface(Modifier.fillMaxSize(), color = Color.White) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("P5-03C · Icon visibility", style = AppTextStyles.pageTitle)
                        icons.chunked(4).forEach { group ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                group.forEach { (name, icon) ->
                                    Column(Modifier.size(64.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(icon, contentDescription = name, modifier = Modifier.size(24.dp).testTag("icon_$name"))
                                        Text(name, style = AppTextStyles.metadata)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } }
        rule.waitForIdle()
        icons.forEach { (name, _) -> rule.onNodeWithTag("icon_$name").assertIsDisplayed() }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        android.os.SystemClock.sleep(100)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(
                "screencap -p /data/local/tmp/p503c-icon-catalog.png",
            ),
        ).use { it.readBytes() }
        val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        icons.forEach { (name, _) ->
            val bounds = rule.onNodeWithTag("icon_$name").assertIsDisplayed().fetchSemanticsNode().boundsInWindow
            // UiAutomation works on API24; Compose captureToImage uses a PixelCopy
            // overload introduced later. Smoke only: any ink in the actual icon.
            val ink = (bounds.left.roundToInt() until bounds.right.roundToInt()).sumOf { x ->
                (bounds.top.roundToInt() until bounds.bottom.roundToInt()).count { y ->
                    android.graphics.Color.red(bitmap.getPixel(x, y)) < 242
                }
            }
            assertTrue("$name: raster is blank; bounds=$bounds bitmap=${bitmap.width}x${bitmap.height}", ink > 0)
        }
        bitmap.recycle()
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(
                "screencap -p /data/local/tmp/p503c-icon-catalog.png",
            ),
        ).use { it.readBytes() }
    }
}
