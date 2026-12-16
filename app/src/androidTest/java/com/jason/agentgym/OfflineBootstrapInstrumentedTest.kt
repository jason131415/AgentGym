package com.jason.agentgym

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Offline-first verification (P1-02 §21 + P1-03 §32): the course ships as a
 * bundled asset, so "Clear App Data + no network" must still produce a fully
 * working Learn tab, reader and completion flow. The instrumented runner is
 * configured with clearPackageData=perTest, which wipes the app data before
 * every test — the equivalent of "Clear App Data"; the command-line device
 * pass additionally toggles the network off.
 *
 * AG-BEG-03: the bundled course is the full 16-chapter pack. The Learn tab
 * boots into the recommended path (default mode), and this test also switches
 * to the full-course mode so both path views are exercised. ha.beg.p2 is used
 * for the completion flow so the test stays independent of state leaked by
 * other tests in the shared app process.
 */
@RunWith(AndroidJUnit4::class)
class OfflineBootstrapInstrumentedTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun clearedDataStillImportsBundledCourseOffline() {
        ActivityScenario.launch(MainActivity::class.java).use { _ ->
            composeRule.waitUntil(timeoutMillis = 60_000) {
                composeRule.onAllNodesWithText("学习").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("tab_learn").performClick()

            // Full-course import is larger than the pilot; give the cold
            // offline import enough room before asserting course chrome.
            composeRule.waitUntil(timeoutMillis = 60_000) {
                composeRule.onAllNodesWithText("AgentGym 智能体入门（全课程）").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("AgentGym 智能体入门（全课程）").assertIsDisplayed()
            // Default mode is the recommended path: its selector and the first
            // stop of the first curated unit are visible.
            composeRule.onNodeWithTag("learn_path_selector").assertIsDisplayed()
            composeRule.waitUntil(timeoutMillis = 20_000) {
                composeRule.onAllNodesWithTag("path_stop_ha.beg.p1").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("path_stop_ha.beg.p1").assertIsDisplayed()
            // Switching to the full-course mode reveals the chapter list.
            composeRule.onNodeWithTag("learn_path_mode_full").performClick()
            composeRule.waitUntil(timeoutMillis = 20_000) {
                composeRule.onAllNodesWithTag("learn_chapter_ha.beg.ch01").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("learn_chapter_ha.beg.ch01").assertIsDisplayed()
        }
    }

    @Test
    fun offlineReaderReadsAndCompletesKnowledgePoint() {
        ActivityScenario.launch(MainActivity::class.java).use { _ ->
            composeRule.waitUntil(timeoutMillis = 60_000) {
                composeRule.onAllNodesWithText("学习").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("tab_learn").performClick()
            composeRule.waitUntil(timeoutMillis = 60_000) {
                composeRule.onAllNodesWithText("AgentGym 智能体入门（全课程）").fetchSemanticsNodes().isNotEmpty()
            }

            // Open ha.beg.p2 from the full-course list (no network involved;
            // never completed by other tests).
            composeRule.onNodeWithTag("learn_path_mode_full").performClick()
            composeRule.onNodeWithTag("learn_screen").performScrollToNode(hasTestTag("knowledge_point_ha.beg.p2"))
            composeRule.onNodeWithTag("knowledge_point_ha.beg.p2").performClick()
            composeRule.waitUntil(timeoutMillis = 20_000) {
                composeRule.onAllNodesWithTag("reader_screen").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("reader_screen").performScrollToNode(hasTestTag("reader_block_ha.beg.p2.card.main.block.003"))
            composeRule.onNode(
                hasTestTag("reader_paragraph") and
                    androidx.compose.ui.test.hasAnyAncestor(hasTestTag("reader_block_ha.beg.p2.card.main.block.003")),
                useUnmergedTree = true,
            ).assertIsDisplayed()

            // Complete offline.
            composeRule.onNodeWithTag("reader_screen").performScrollToNode(hasTestTag("reader_complete_button"))
            composeRule.onNodeWithTag("reader_complete_button").performClick()
            composeRule.waitUntil(timeoutMillis = 20_000) {
                composeRule.onAllNodesWithTag("reader_completed_label").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("reader_completed_label").assertIsDisplayed()
        }
    }
}
