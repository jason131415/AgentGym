package com.jason.agentgym

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * AG-UI-02 About page coverage.
 *
 * The page must state the bundled beginner course that actually ships today
 * (16 chapters / 78 sections / 176 knowledge points / 352 questions / 14 path
 * stations / 322 terms), never the retired 369-question full-course numbers.
 * The version comes from the build, and About stays a second-level page: top
 * back action only, no repeated 5-tab bar.
 */
@RunWith(AndroidJUnit4::class)
class AboutUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun profileToAboutShowsCurrentCourseFactsAndBackReturnsToProfile() {
        openAbout()
        composeRule.onNodeWithTag("about_screen").assertIsDisplayed()
        composeRule.onNodeWithText("关于").assertIsDisplayed()
        composeRule.onNodeWithTag("about_brand").assertIsDisplayed()
        // Version follows the build; the old hard-coded 1.2.0 must be gone.
        composeRule.onNodeWithTag("about_version")
            .assertTextContains("版本 ${BuildConfig.VERSION_NAME}", substring = true)
        // Second-level page: the five main tabs are not repeated here.
        composeRule.onAllNodesWithTag("tab_home").assertCountEquals(0)
        composeRule.onAllNodesWithTag("tab_profile").assertCountEquals(0)

        // Learning content: facts of the bundled beginner course.
        scrollToText("学习内容")
        composeRule.onNodeWithTag("about_content").assertIsDisplayed()
        scrollToTag("about_stat_chapters")
        composeRule.onNodeWithTag("about_stat_chapters").assertTextEquals("16")
        composeRule.onNodeWithText("章").assertIsDisplayed()
        scrollToTag("about_stat_knowledge_points")
        composeRule.onNodeWithTag("about_stat_knowledge_points").assertTextEquals("176")
        composeRule.onNodeWithText("知识点").assertIsDisplayed()
        scrollToTag("about_stat_questions")
        composeRule.onNodeWithTag("about_stat_questions").assertTextEquals("352")
        composeRule.onNodeWithText("道练习").assertIsDisplayed()
        scrollToTag("about_stat_stations")
        composeRule.onNodeWithTag("about_stat_stations").assertTextEquals("14")
        composeRule.onNodeWithText("站推荐路径").assertIsDisplayed()
        scrollToTag("about_stat_terms")
        composeRule.onNodeWithTag("about_stat_terms").assertTextEquals("322")
        composeRule.onNodeWithText("条术语").assertIsDisplayed()
        composeRule.onNodeWithText("基于 Datawhale《Hello-Agents》改编", substring = true).assertIsDisplayed()

        // Retired full-course statistics and their headline must not come back.
        composeRule.onAllNodesWithText("Hello-Agents 完整课程").assertCountEquals(0)
        composeRule.onAllNodesWithText("369", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("209", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("160", substring = true).assertCountEquals(0)

        // Privacy & data.
        scrollToText("隐私与数据")
        composeRule.onNodeWithTag("about_privacy_offline").assertIsDisplayed()
        composeRule.onNodeWithText("离线学习").assertIsDisplayed()
        scrollToTag("about_data")
        composeRule.onNodeWithTag("about_data").assertIsDisplayed()
        composeRule.onNodeWithText("数据保存在本机").assertIsDisplayed()
        scrollToTag("about_data_warning")
        composeRule.onNodeWithText("卸载应用或清除应用数据会删除本地学习记录。").assertIsDisplayed()

        // Project & credits.
        scrollToText("项目与致谢")
        scrollToTag("about_source")
        composeRule.onNodeWithTag("about_source").assertIsDisplayed()
        composeRule.onNodeWithText("Hello-Agents · Datawhale").assertIsDisplayed()
        scrollToTag("about_license")
        composeRule.onNodeWithTag("about_license").assertIsDisplayed()
        composeRule.onNodeWithText("CC BY-NC-SA 4.0").assertIsDisplayed()
        // The content license must not be stated as applying to the app source.
        scrollToText("不适用于 AgentGym 应用源代码")
        composeRule.onNodeWithText("不适用于 AgentGym 应用源代码", substring = true).assertIsDisplayed()
        scrollToTag("about_open_source")
        composeRule.onNodeWithTag("about_open_source").assertHasClickAction()
        scrollToTag("about_license_link")
        composeRule.onNodeWithTag("about_license_link").assertHasClickAction()

        // Footer note and scroll end.
        scrollToTag("about_footer")
        composeRule.onNodeWithTag("about_footer").assertIsDisplayed()

        // Back -> Profile, with the tab bar restored.
        Espresso.pressBack()
        waitTag("profile_screen")
        composeRule.onNodeWithTag("profile_screen").assertIsDisplayed()
        composeRule.onAllNodesWithTag("tab_profile").assertCountEquals(1)
    }

    @Test
    fun aboutPageIsReadableInDarkTheme() {
        openProfile()
        composeRule.onNodeWithTag("profile_screen").performScrollToNode(hasText("深色"))
        composeRule.onNodeWithText("深色").performClick()
        openAbout()
        composeRule.onNodeWithTag("about_version")
            .assertTextContains("版本 ${BuildConfig.VERSION_NAME}", substring = true)
        scrollToTag("about_stat_questions")
        composeRule.onNodeWithTag("about_stat_questions").assertTextEquals("352")
        scrollToText("隐私与数据")
        composeRule.onNodeWithTag("about_privacy_offline").assertIsDisplayed()
        scrollToTag("about_license")
        composeRule.onNodeWithText("CC BY-NC-SA 4.0").assertIsDisplayed()
        // Back -> Profile (theme switch persists).
        Espresso.pressBack()
        waitTag("profile_screen")
        composeRule.onNodeWithTag("profile_screen").performScrollToNode(hasText("浅色"))
        composeRule.onNodeWithText("浅色").performClick()
    }

    @Test
    fun aboutPageIsReadableAtFontScale130() {
        try {
            shell("settings put system font_scale 1.3")
            // font_scale change recreates the activity; poll until stable.
            composeRule.waitUntil(30_000) {
                runCatching {
                    composeRule.activity.resources.configuration.fontScale >= 1.29f &&
                        composeRule.onAllNodesWithTag("tab_profile").fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
            }
            openAbout()
            composeRule.onNodeWithTag("about_version")
                .assertTextContains("版本 ${BuildConfig.VERSION_NAME}", substring = true)
            scrollToTag("about_stat_terms")
            composeRule.onNodeWithTag("about_stat_terms").assertTextEquals("322")
            scrollToText("项目与致谢")
            scrollToTag("about_source")
            composeRule.onNodeWithTag("about_source").assertIsDisplayed()
            scrollToTag("about_open_source")
            composeRule.onNodeWithTag("about_open_source").assertHasClickAction()
            scrollToTag("about_footer")
            composeRule.onNodeWithTag("about_footer").assertIsDisplayed()
        } finally {
            shell("settings put system font_scale 1.0")
        }
    }

    private fun scrollToText(value: String) {
        composeRule.onNodeWithTag("about_scroll").performScrollToNode(hasText(value, substring = true))
    }

    private fun scrollToTag(tag: String) {
        composeRule.onNodeWithTag("about_scroll").performScrollToNode(hasTestTag(tag))
    }

    private fun openProfile() {
        waitTag("tab_profile")
        composeRule.onNodeWithTag("tab_profile").performClick()
        waitTag("profile_screen")
        // Statistics expand the page after its loading row. Wait for that
        // layout before scrolling to controls below the learning-tools entry.
        composeRule.onNodeWithTag("profile_screen").performScrollToIndex(0)
        waitTag("profile_stats")
    }

    private fun openAbout() {
        openProfile()
        // At 1.3 font scale the LazyColumn can dispose/recompose the target
        // between scroll and click; retry the scroll+click pair a few times.
        var attempts = 0
        while (true) {
            attempts++
            composeRule.onNodeWithTag("profile_screen").performScrollToNode(hasTestTag("profile_about"))
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("profile_about").fetchSemanticsNodes().isNotEmpty() }
            val clicked = runCatching {
                composeRule.onNodeWithTag("profile_about").performClick()
            }.isSuccess
            if (clicked) break
            if (attempts >= 3) throw AssertionError("profile_about not clickable after 3 attempts")
        }
        waitTag("about_screen")
    }

    private fun waitTag(tag: String) {
        composeRule.waitUntil(20_000) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
    ).bufferedReader().use { it.readText() }
}
