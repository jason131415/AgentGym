package com.jason.agentgym

import androidx.room3.useWriterConnection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.ReviewScheduleEntity
import com.jason.agentgym.core.database.StudySessionEntity
import com.jason.agentgym.core.database.UserKnowledgeProgressEntity
import com.jason.agentgym.core.database.UserMasteryEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val db get() = ApplicationProvider.getApplicationContext<AgentGymApp>().database
    private val first = "ha.beg.p1"
    private val second = "ha.beg.p2"

    private fun awaitHome() {
        clearUserFixtures()
        rule.waitUntil(60_000) {
            rule.onAllNodesWithText("今日待复习 0").fetchSemanticsNodes().isNotEmpty() &&
                rule.onAllNodesWithText("什么是智能体——从一台扫地机器人说起").fetchSemanticsNodes().isNotEmpty() &&
                rule.onAllNodesWithText("阅读：未开始").fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * The path mode is a persisted user preference, so a previous test (or a manual
     * device session) can leave "full course" selected. Use the real control on the
     * learn tab to get back to the recommended path instead of injecting preferences.
     */
    private fun ensureRecommendedMode() {
        if (rule.onAllNodesWithTag("home_station_strip").fetchSemanticsNodes().isNotEmpty()) return
        rule.onNodeWithTag("tab_learn").performClick()
        rule.waitUntil(60_000) {
            rule.onAllNodesWithTag("learn_path_mode_recommended").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("learn_path_mode_recommended").performClick()
        rule.onNodeWithTag("tab_home").performClick()
        rule.waitUntil(60_000) {
            rule.onAllNodesWithTag("home_station_strip").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @After fun cleanUp() {
        clearUserFixtures()
    }

    private fun clearUserFixtures() {
        runBlocking {
            db.learningProgressDao().deleteAllKnowledgeProgress()
            db.reviewDao().deleteAllReviewSchedules()
            db.learningProgressDao().deleteAllSessions()
            db.useWriterConnection { connection ->
                connection.usePrepared("DELETE FROM user_mastery") { it.step() }
            }
        }
    }

    @Test fun firstInProgressTakesPriorityOverEarlierNotStarted() {
        awaitHome()
        runBlocking { db.learningProgressDao().upsertKnowledgeProgress(progress(second, "IN_PROGRESS")) }
        rule.waitUntil(60_000) { rule.onAllNodesWithText("当大语言模型成为“大脑”——它能干什么、不能干什么").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("继续学习").assertIsDisplayed()
    }

    @Test fun notStartedFallbackAndHomeReaderReturnsToLearn() {
        awaitHome()
        rule.onNodeWithText("阅读：未开始").assertIsDisplayed()
        rule.onNodeWithText("什么是智能体——从一台扫地机器人说起").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("home_task_context").assertTextEquals("第一章 初识智能体 / 什么是智能体")
        rule.onNodeWithText("今天继续进步").assertDoesNotExist()
        rule.onNodeWithText("开始学习").performClick()
        rule.waitUntil(60_000) { rule.onAllNodesWithTag("reader_screen").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("reader_back").performClick()
        rule.onNodeWithTag("learn_screen").assertIsDisplayed()
    }

    @Test fun currentTargetShowsCourseContextAndIndependentPersistedMastery() {
        awaitHome()
        val now = System.currentTimeMillis()
        runBlocking {
            db.learningProgressDao().upsertKnowledgeProgress(progress(first, "IN_PROGRESS"))
            db.masteryDao().upsert(UserMasteryEntity(first, 70, 20, 40, 10, 1, 1, "1", now, now))
        }
        rule.waitUntil(60_000) { rule.onAllNodesWithText("掌握 70 / 100 · 巩固中").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("阅读：学习中").assertIsDisplayed()
        rule.onNodeWithTag("home_task_context").assertTextEquals("第一章 初识智能体 / 什么是智能体")
        rule.onNodeWithText("掌握 70 / 100 · 巩固中").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("继续学习").performScrollTo().assertIsDisplayed()
    }

    @Test fun allCompletedShowsPracticeAction() {
        awaitHome()
        runBlocking {
            db.contentDao().knowledgePointIdsForCourse("hello-agents.zh-cn")
                .forEach { db.learningProgressDao().upsertKnowledgeProgress(progress(it, "COMPLETED")) }
        }
        rule.waitUntil(60_000) { rule.onAllNodesWithText("阅读阶段已完成").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("阅读已完成").assertIsDisplayed()
        rule.onNodeWithTag("home_task_mastery").assertDoesNotExist()
        rule.onNodeWithText("去练习").performClick()
        rule.onNodeWithTag("practice_screen").assertIsDisplayed()
    }

    @Test fun dueReviewAndRealStatsRespondWithoutRestart() {
        awaitHome()
        val now = System.currentTimeMillis()
        runBlocking {
            db.learningProgressDao().upsertKnowledgeProgress(progress(first, "COMPLETED"))
            db.masteryDao().upsert(UserMasteryEntity(first, 80, 20, 40, 20, 1, 1, "1", now, now))
            db.learningProgressDao().insertSession(StudySessionEntity("home-study", first, null, now - 60_000, null, now, 60_000, now, now))
            db.reviewDao().upsertSchedule(ReviewScheduleEntity("home-due", first, "missing-question", "ACTIVE", 0,
                0, now - 86_400_000, null, null, 0, null, now))
        }
        rule.waitUntil(60_000) { rule.onAllNodesWithText("今日待复习 1").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("home_growth_progress").performScrollTo().assertTextContains("1 / 176")
        rule.onNodeWithTag("home_growth_mastery").assertTextContains("0 / 100")
        rule.onNodeWithTag("home_growth_duration").assertTextContains("1 分钟")
        rule.onNodeWithText("去复习").performScrollTo().performClick()
        rule.onNodeWithTag("review_screen").assertIsDisplayed()
    }

    @Test fun pathHeaderFollowsRecommendedAndFullCourseModes() {
        awaitHome()
        ensureRecommendedMode()
        rule.onNodeWithTag("home_path_header").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("第 1 / 14 站 · 认识智能体").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("第 1 / 8 步").assertIsDisplayed()
        rule.onNodeWithText("本站 0 / 8").performScrollTo().assertIsDisplayed()
        // The strip is driven by the real path asset: all 14 stations, current one marked.
        rule.onAllNodesWithTag("home_station").assertCountEquals(14)
        rule.onNodeWithContentDescription("第 1 站 · 0 / 8 步（当前）").assertIsDisplayed()
        rule.onNodeWithContentDescription("第 2 站 · 0 / 8 步").assertExists()
        rule.onNodeWithTag("home_step_segments").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("完成本站 8 步，点亮「认识智能体」").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("初学者推荐路径 · 全程 14 站").assertIsDisplayed()
        rule.onNodeWithTag("tab_learn").performClick()
        rule.waitUntil(60_000) { rule.onAllNodesWithTag("learn_path_mode_full").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("learn_path_mode_full").performClick()
        rule.onNodeWithTag("tab_home").performClick()
        rule.waitUntil(60_000) { rule.onAllNodesWithText("完整课程 · 第一章 初识智能体").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("第 1 / 14 站 · 认识智能体").assertDoesNotExist()
        rule.onNodeWithText("第 1 / 8 步").assertDoesNotExist()
        // Full course keeps chapter semantics only: no station dots, no step segments.
        rule.onAllNodesWithTag("home_station").assertCountEquals(0)
        rule.onNodeWithTag("home_step_segments").assertDoesNotExist()
        rule.onNodeWithText("智能体入门 · 全课程").assertIsDisplayed()
    }

    private fun progress(id: String, status: String) = UserKnowledgeProgressEntity(
        id, status, 1, 1, if (status == "COMPLETED") 1 else null, "1", null, null, 1,
    )
}
