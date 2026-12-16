package com.jason.agentgym

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.DatabaseAccessEntryPoint
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.data.repository.QuestionRepositoryImpl
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RandomPracticeUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    private fun db(): AppDatabase = EntryPointAccessors.fromApplication(
        ApplicationProvider.getApplicationContext<Context>(), DatabaseAccessEntryPoint::class.java,
    ).appDatabase()

    @Before fun clearPractice() = runBlocking {
        db().practiceDao().deleteAllUserAnswers()
        db().practiceDao().deleteAllPracticeSessions()
    }

    private fun waitFor(tag: String) = composeRule.waitUntil(30_000) {
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openPractice() {
        composeRule.onNodeWithTag("tab_practice").performClick()
        waitFor("random_practice_pool")
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText("题库 352 题 · 每组 10 题").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("random_practice_resume").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun start() {
        openPractice()
        composeRule.onNodeWithTag("random_practice_start").performClick()
        waitFor("practice_session_screen")
    }

    private fun active() = runBlocking { db().practiceDao().findInProgressRandomSession()!! }

    private fun answerCurrent(correct: Boolean = false) {
        waitFor("practice_submit")
        val session = active()
        val id = StringListCodec.decode(session.questionIdsJson)[session.currentQuestionIndex]
        val question = runBlocking { QuestionRepositoryImpl(db().contentDao()).getQuestion(id)!! }
        val selected = if (correct) question.correctOptionIds else setOf(question.optionIds.first { it !in question.correctOptionIds })
        selected.forEach { option ->
            composeRule.onNodeWithTag("practice_session_screen")
                .performScrollToNode(hasTestTag("practice_option_$option"))
            composeRule.onNodeWithTag("practice_option_$option").performClick()
        }
        composeRule.onNodeWithTag("practice_submit").performClick()
        waitFor(if (correct) "practice_result_correct" else "practice_result_wrong")
    }

    @Test fun practiceTabShowsRandomPoolAndStartsTenQuestionSession() {
        openPractice()
        composeRule.onNodeWithText("随机练习").assertIsDisplayed()
        composeRule.onNodeWithText("题库 352 题 · 每组 10 题").assertIsDisplayed()
        composeRule.onNodeWithTag("random_practice_start").performClick()
        waitFor("practice_session_screen")
        composeRule.onNodeWithTag("practice_mode").assertTextEquals("随机练习").assertIsDisplayed()
        composeRule.onNodeWithTag("practice_question_position").assertTextEquals("第 1 / 10 题").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_practice").assertDoesNotExist()
    }

    @Test fun backFromRandomSessionShowsContinueAndResumesSameSession() {
        start()
        val before = active()
        composeRule.onNodeWithTag("practice_back").performClick()
        waitFor("random_practice_resume")
        composeRule.onNodeWithText("继续随机练习").assertIsDisplayed()
        composeRule.onNodeWithTag("random_practice_resume").performClick()
        waitFor("practice_session_screen")
        assertEquals(before.id, active().id)
        assertEquals(before.currentQuestionIndex, active().currentQuestionIndex)
    }

    @Test fun randomWrongExplanationUsesOwningKnowledgePointAndRelearnReturnsToExplanation() {
        start()
        val session = active()
        val owner = StringListCodec.decode(session.questionKnowledgePointIdsJson).first()
        val title = runBlocking { db().contentDao().observeKnowledgePointsByIds(listOf(owner)).first().single().title }
        answerCurrent()
        composeRule.onNodeWithTag("practice_session_screen").performScrollToNode(hasTestTag("practice_kp_title"))
        composeRule.onNodeWithText(title).assertIsDisplayed()
        composeRule.onNodeWithTag("practice_session_screen").performScrollToNode(hasTestTag("practice_relearn"))
        composeRule.onNodeWithTag("practice_relearn").performClick()
        waitFor("reader_screen")
        composeRule.onNodeWithTag("reader_back").performClick()
        waitFor("practice_result_wrong")
        assertEquals(session.id, active().id)
    }

    @Test fun advanceToSecondRandomQuestionThenRecreateKeepsSecondQuestion() {
        start()
        answerCurrent()
        composeRule.onNodeWithTag("practice_next").performClick()
        composeRule.onNodeWithTag("practice_mode").assertTextEquals("随机练习").assertIsDisplayed()
        composeRule.onNodeWithTag("practice_question_position").assertTextEquals("第 2 / 10 题").assertIsDisplayed()
        val secondId = StringListCodec.decode(active().questionIdsJson)[1]
        composeRule.activityRule.scenario.recreate()
        waitFor("practice_session_screen")
        composeRule.onNodeWithTag("practice_mode").assertTextEquals("随机练习").assertIsDisplayed()
        composeRule.onNodeWithTag("practice_question_position").assertTextEquals("第 2 / 10 题").assertIsDisplayed()
        assertEquals(secondId, StringListCodec.decode(active().questionIdsJson)[1])
    }

    @Test fun completeRandomSessionShowsSummaryAndNextStartCreatesNewSession() {
        start()
        val oldId = active().id
        repeat(10) { index ->
            answerCurrent(correct = true)
            composeRule.onNodeWithTag(if (index == 9) "practice_finish" else "practice_next").performClick()
        }
        waitFor("practice_completed")
        composeRule.onNodeWithText("随机练习完成").assertIsDisplayed()
        composeRule.onNodeWithText("共 10 题", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("正确率", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("practice_completed_back").performClick()
        waitFor("random_practice_start")
        composeRule.onNodeWithTag("random_practice_resume").assertDoesNotExist()
        composeRule.onNodeWithTag("random_practice_start").performClick()
        waitFor("practice_session_screen")
        assertNotEquals(oldId, active().id)
    }
}
