package com.jason.agentgym

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.longClick
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * AG-BEG-02 closeout: high-value UI protection for the beginner learning loop
 * (pack shape, reader rendering incl. the numbered-list regression, wrong-answer
 * feedback + first-answer record retention, long-press annotation persistence,
 * glossary). One class, five tests; the runner clears app data per test so each
 * starts from a fresh bundled import.
 */
@RunWith(AndroidJUnit4::class)
class BeginnerLoopUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val course = "AgentGym 智能体入门（全课程）"
    private val kp1 = "ha.beg.p1"
    private val kp1Title = "什么是智能体——从一台扫地机器人说起"
    private val kp1Block = "ha.beg.p1.card.main.block.002"
    private val advancedCard = "ha.beg.p1.card.advanced"
    private val q1Wrong = "商场自动感应门：人靠近就自动开门"
    private val numberedItem = "传感器从环境拿到信息（感知）"

    private fun openLearn() {
        // A previous test in the same instrumentation run (or a prior session
        // of this one) may have left an immersive reader/practice page open,
        // hiding the tab bar — pop it with system back before switching tabs.
        repeat(3) {
            if (rule.onAllNodesWithTag("tab_learn").fetchSemanticsNodes().isEmpty()) {
                Espresso.pressBack()
                rule.waitForIdle()
            }
        }
        rule.onNodeWithTag("tab_learn").performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithText(course).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun openKp1() {
        openLearn()
        rule.onNodeWithTag("learn_screen")
            .performScrollToNode(hasText(kp1Title))
        rule.onNodeWithText(kp1Title).performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithTag("reader_screen").fetchSemanticsNodes().isNotEmpty()
        }
        // The reader may restore a deep saved position; performScrollToNode
        // only scrolls FORWARD, so reach the top with backward swipes first.
        repeat(10) {
            rule.onNodeWithTag("reader_screen").performTouchInput {
                swipe(start = center, end = center + Offset(0f, 900f))
            }
        }
        rule.waitForIdle()
    }

    private fun completeKp1Reading() {
        openKp1()
        // Reading may already be complete when this KP was finished in an
        // earlier session of the same test (retake flow).
        rule.onNodeWithTag("reader_screen").performScrollToNode(
            hasTestTag("reader_complete_button").or(hasTestTag("reader_completed_label")),
        )
        if (rule.onAllNodesWithTag("reader_complete_button").fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithTag("reader_complete_button").performClick()
            rule.waitUntil(30_000) {
                rule.onAllNodesWithTag("reader_completed_label").fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    /** One CHECKPOINT session for KP1: q1 answered [q1Correct], q2 correct. */
    private fun runKp1Practice(q1Correct: Boolean) {
        completeKp1Reading()
        rule.onNodeWithTag("reader_screen")
            .performScrollToNode(hasTestTag("reader_start_practice"))
        rule.onNodeWithTag("reader_start_practice").performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithTag("practice_session_screen").fetchSemanticsNodes().isNotEmpty()
        }
        // Q1: correct = b (扫地机器人), deliberate wrong = a (感应门).
        rule.onNodeWithTag(if (q1Correct) "practice_option_b" else "practice_option_a").performClick()
        rule.onNodeWithTag("practice_submit").performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithTag(if (q1Correct) "practice_result_correct" else "practice_result_wrong")
                .fetchSemanticsNodes().isNotEmpty()
        }
        if (!q1Correct) {
            // Wrong Q1 answer must surface the misconception behind THAT option.
            rule.onNodeWithTag("practice_misconception_section")
                .performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("practice_misconception_a")
                .assertTextContains("感应门确实有传感器", substring = true)
        }
        rule.onNodeWithTag("practice_next").performClick()
        // Q2: correct = c (两人都不对).
        rule.onNodeWithTag("practice_option_c").performScrollTo().performClick()
        rule.onNodeWithTag("practice_submit").performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithTag("practice_result_correct").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("practice_finish").performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithTag("practice_completed").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("practice_completed_back").performClick()
    }

    private fun openPracticeKp1Row() {
        // 完成练习 returns to the READER the session was launched from, restored
        // to the saved (bottom) position where the top bar is not composed —
        // pop the immersive reader with SYSTEM BACK, then switch tabs.
        Espresso.pressBack()
        rule.waitUntil(10_000) {
            rule.onAllNodesWithTag("tab_practice").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("tab_practice").performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithText("各章节随堂练习").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("practice_screen")
            .performScrollToNode(hasTestTag("practice_history_$kp1"))
    }

    @Test fun beginnerPackShipsFiveKnowledgePointsOnLearn() {
        openLearn()
        listOf(
            "什么是智能体——从一台扫地机器人说起",
            "当大语言模型成为“大脑”——它能干什么、不能干什么",
            "开工之前先说清楚——用 PEAS 给智能体“立规矩”",
            "智能是“会算符号”吗？——一场跨越数十年的路线之争",
            "从奖惩中学会做事——强化学习是怎么一回事",
        ).forEach { title ->
            rule.onNodeWithTag("learn_screen").performScrollToNode(hasText(title))
            rule.onNodeWithText(title).assertIsDisplayed()
        }
    }

    @Test fun readerRendersNumberedListOnceAndAdvancedCollapsesByDefault() {
        openKp1()
        // Numbered steps render the item exactly once (regression: duplicated text).
        rule.onNodeWithTag("reader_screen")
            .performScrollToNode(hasTestTag("reader_numbered_list"))
        rule.onAllNodesWithText(numberedItem).assertCountEquals(1)
        rule.onNodeWithText("1.", substring = true).assertIsDisplayed()

        // 进阶补充 is collapsed by default: body hidden, expandable, collapsible.
        rule.onNodeWithTag("reader_screen")
            .performScrollToNode(hasTestTag("reader_collapsible_header_$advancedCard"))
        val advancedFirstParagraph = "把这个判断放进真实一些的软件场景"
        val advancedParagraph = hasText(advancedFirstParagraph, substring = true)
        rule.onAllNodes(advancedParagraph).assertCountEquals(0)
        rule.onNodeWithTag("reader_collapsible_header_$advancedCard").performClick()
        rule.waitUntil(10_000) {
            rule.onAllNodes(advancedParagraph).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("reader_collapsible_header_$advancedCard").performClick()
        rule.waitUntil(10_000) {
            rule.onAllNodes(advancedParagraph).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test fun wrongAnswerShowsMisconceptionAndRetakeKeepsFirstRecord() {
        // Session 1: Q1 answered WRONG — the in-session explanation shows the
        // misconception behind that option (asserted inside runKp1Practice).
        runKp1Practice(q1Correct = false)

        openPracticeKp1Row()
        rule.onNodeWithTag("practice_history_$kp1")
            .assertTextContains("首次答错", substring = true)

        // Retake, all correct: latest flips to 答对, FIRST record stays 答错.
        runKp1Practice(q1Correct = true)
        openPracticeKp1Row()
        rule.onNodeWithTag("practice_history_$kp1")
            .assertTextContains("首次答错", substring = true)
            .assertTextContains("最新答对", substring = true)
    }

    @Test fun longPressHighlightAndNoteSurviveActivityRecreate() {
        openKp1()
        val block = rule.onNodeWithTag("reader_block_$kp1Block")
        block.performScrollTo().performTouchInput { longClick() }
        rule.waitUntil(10_000) {
            rule.onAllNodesWithTag("reader_menu_highlight_$kp1Block").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("reader_menu_highlight_$kp1Block").performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithTag("reader_block_highlighted_$kp1Block").fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithTag("reader_block_$kp1Block")
            .performTouchInput { longClick() }
        rule.waitUntil(10_000) {
            rule.onAllNodesWithTag("reader_menu_note_$kp1Block").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("reader_menu_note_$kp1Block").performClick()
        rule.waitUntil(10_000) {
            rule.onAllNodesWithTag("reader_note_input").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("reader_note_input").performTextReplacement("重点：四要素闭环")
        rule.onNodeWithTag("reader_note_save").performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithTag("reader_note_indicator_$kp1Block").fetchSemanticsNodes().isNotEmpty()
        }

        // Activity recreate must restore the persisted annotation state.
        rule.activityRule.scenario.recreate()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithTag("reader_screen").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("reader_block_$kp1Block").performScrollTo()
        rule.onNodeWithTag("reader_block_highlighted_$kp1Block").assertIsDisplayed()
        rule.onNodeWithTag("reader_note_indicator_$kp1Block").assertIsDisplayed()
    }

    @Test fun glossaryListsFullCourseTermsAndSearchFilters() {
        openLearn()
        rule.onNodeWithTag("learn_glossary_open").performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodesWithTag("glossary_screen").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("glossary_count").assertTextContains("共 322 个术语", substring = true)
        rule.onNodeWithTag("glossary_search").performTextReplacement("无状态调用")
        rule.waitUntil(10_000) {
            rule.onAllNodesWithText("共 1 个术语").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("无状态调用（Stateless Call）").assertIsDisplayed()
    }
}
