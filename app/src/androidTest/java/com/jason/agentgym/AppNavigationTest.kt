package com.jason.agentgym

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Top-level navigation tests (instrumented):
 *  - default destination is Home
 *  - all five tabs are reachable and switchable
 *  - Learn renders the imported course and Knowledge Map -> Back returns correctly
 *  - repeated tap on the current tab does not duplicate the stack
 *
 * The runner clears package data before each test, so the Learn assertions
 * always exercise the real bundled import path.
 */
@RunWith(AndroidJUnit4::class)
class AppNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun waitForCourseContent() {
        composeRule.waitUntil(timeoutMillis = 60_000) {
            composeRule.onAllNodesWithText("AgentGym 智能体入门（全课程）").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun defaultDestinationIsHome() {
        composeRule.onNodeWithText("AgentGym").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_home").assertIsDisplayed()
    }

    @Test
    fun bottomBarShowsExactlyFiveTabs() {
        composeRule.onAllNodesWithTag("tab_home").assertCountEquals(1)
        composeRule.onAllNodesWithTag("tab_learn").assertCountEquals(1)
        composeRule.onAllNodesWithTag("tab_practice").assertCountEquals(1)
        composeRule.onAllNodesWithTag("tab_review").assertCountEquals(1)
        composeRule.onAllNodesWithTag("tab_profile").assertCountEquals(1)
    }

    @Test
    fun canSwitchBetweenAllTabs() {
        composeRule.onNodeWithTag("tab_learn").performClick()
        waitForCourseContent()
        composeRule.onNodeWithText("AgentGym 智能体入门（全课程）").assertIsDisplayed()

        composeRule.onNodeWithTag("tab_practice").performClick()
        // The Practice screen is rendered when it composes — wait for a stable
        // first-screen element before asserting (tab switch is asynchronous on
        // slow emulators). Since P4-04A/B the screen starts with the wrong-answer
        // history and random-practice cards, followed by 16 chapter-test cards;
        // per-chapter checkpoint headers ("第一章 …") live far below the fold and
        // are not composed until scrolled into view.
        composeRule.waitUntil(timeoutMillis = 60_000) {
            composeRule.onAllNodesWithText("随机练习").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("practice_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("tab_review").performClick()
        composeRule.onNodeWithTag("review_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("tab_profile").performClick()
        composeRule.onNodeWithTag("profile_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("tab_home").performClick()
        composeRule.onNodeWithText("AgentGym").assertIsDisplayed()
    }

    @Test
    fun learnToKnowledgeMapAndBackReturnsToLearn() {
        composeRule.onNodeWithTag("tab_learn").performClick()
        waitForCourseContent()

        // Enter Knowledge Map (second-level page). The entry button is tagged so
        // the click is deterministic on slow devices (no text-node merge timing).
        composeRule.onNodeWithTag("learn_screen").performScrollToNode(hasTestTag("knowledge_map_open"))
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("knowledge_map_open").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("knowledge_map_open").performClick()
        composeRule.onNodeWithText("知识地图").assertIsDisplayed()

        // System back returns to Learn with the course still rendered (scroll back
        // to the top so the course header is on screen again).
        Espresso.pressBack()
        composeRule.onNodeWithTag("learn_screen").performScrollToNode(hasText("AgentGym 智能体入门（全课程）"))
        composeRule.onAllNodesWithText("AgentGym 智能体入门（全课程）").onFirst().assertIsDisplayed()
    }

    @Test
    fun tappingCurrentTabDoesNotDuplicateStack() {
        composeRule.onNodeWithTag("tab_home").performClick()
        composeRule.onNodeWithTag("tab_home").performClick()
        // Still exactly one Home content instance (no duplicate push).
        composeRule.onNodeWithText("AgentGym").assertIsDisplayed()
        composeRule.onAllNodesWithText("AgentGym").assertCountEquals(1)
    }

    @Test
    fun learnSearchIsSecondaryAndBackReturnsToLearn() {
        composeRule.onNodeWithTag("tab_learn").performClick()
        waitForCourseContent()
        composeRule.onNodeWithTag("learn_screen").performScrollToNode(hasTestTag("learn_search_open"))
        composeRule.onNodeWithTag("learn_search_open").performClick()
        composeRule.waitUntil(60_000) { composeRule.onAllNodesWithTag("search_screen").fetchSemanticsNodes().isNotEmpty() }
        listOf("home", "learn", "practice", "review", "profile").forEach {
            composeRule.onAllNodesWithTag("tab_$it").assertCountEquals(1)
        }
        composeRule.onNodeWithTag("search_back").performClick()
        composeRule.waitUntil(60_000) { composeRule.onAllNodesWithTag("learn_screen").fetchSemanticsNodes().isNotEmpty() }
    }

    /** P5-02D §22: Profile -> LearningTools -> each second-level page -> Back chain. */
    @Test
    fun profileToLearningToolsAndBackChainAcrossSecondaryPages() {
        composeRule.onNodeWithTag("tab_profile").performClick()
        composeRule.waitUntil(60_000) {
            composeRule.onAllNodesWithTag("profile_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("profile_screen").performScrollToNode(hasTestTag("profile_learning_tools"))
        composeRule.onNodeWithTag("profile_learning_tools").performClick()
        composeRule.waitUntil(60_000) {
            composeRule.onAllNodesWithTag("learning_tools_screen").fetchSemanticsNodes().isNotEmpty()
        }

        // Favorites -> Back to LearningTools.
        composeRule.onNodeWithTag("learning_tools_favorites").performClick()
        composeRule.waitUntil(60_000) {
            composeRule.onAllNodesWithTag("favorites_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("favorites_back").performClick()
        composeRule.waitUntil(60_000) {
            composeRule.onAllNodesWithTag("learning_tools_screen").fetchSemanticsNodes().isNotEmpty()
        }

        // Notes -> Back to LearningTools.
        composeRule.onNodeWithTag("learning_tools_notes").performClick()
        composeRule.waitUntil(60_000) {
            composeRule.onAllNodesWithTag("notes_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notes_back").performClick()
        composeRule.waitUntil(60_000) {
            composeRule.onAllNodesWithTag("learning_tools_screen").fetchSemanticsNodes().isNotEmpty()
        }

        // Highlights -> Back to LearningTools.
        composeRule.onNodeWithTag("learning_tools_highlights").performClick()
        composeRule.waitUntil(60_000) {
            composeRule.onAllNodesWithTag("highlights_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("highlights_back").performClick()
        composeRule.waitUntil(60_000) {
            composeRule.onAllNodesWithTag("learning_tools_screen").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("learning_tools_screen").performScrollToNode(hasTestTag("learning_tools_search"))
        composeRule.onNodeWithTag("learning_tools_search").performClick()
        composeRule.waitUntil(60_000) { composeRule.onAllNodesWithTag("search_screen").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("search_back").performClick()
        composeRule.waitUntil(60_000) { composeRule.onAllNodesWithTag("learning_tools_screen").fetchSemanticsNodes().isNotEmpty() }

        // LearningTools -> Back to Profile (never Home, never a sixth tab).
        composeRule.onNodeWithTag("learning_tools_back").performClick()
        composeRule.waitUntil(60_000) {
            composeRule.onAllNodesWithTag("profile_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("profile_screen").assertIsDisplayed()
        // Still exactly five tabs.
        composeRule.onAllNodesWithTag("tab_home").assertCountEquals(1)
        composeRule.onAllNodesWithTag("tab_learn").assertCountEquals(1)
        composeRule.onAllNodesWithTag("tab_practice").assertCountEquals(1)
        composeRule.onAllNodesWithTag("tab_review").assertCountEquals(1)
        composeRule.onAllNodesWithTag("tab_profile").assertCountEquals(1)
    }
}
