package com.jason.agentgym

import android.content.Context
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room3.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.DatabaseAccessEntryPoint
import com.jason.agentgym.core.database.ChapterTestAnswerEntity
import com.jason.agentgym.core.database.ChapterTestAttemptEntity
import com.jason.agentgym.core.database.PracticeSessionEntity
import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.core.database.UserAnswerEntity
import com.jason.agentgym.data.chaptertest.ChapterTestSnapshotCodec
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.domain.model.ChapterTestQuestionSnapshot
import com.jason.agentgym.domain.model.QuestionDifficulty
import com.jason.agentgym.domain.model.QuestionType
import com.jason.agentgym.domain.model.PracticeQuestion
import com.jason.agentgym.domain.model.HistoricalQuestionSnapshot
import com.jason.agentgym.domain.model.QuestionSnapshotCodec
import kotlinx.coroutines.runBlocking
import dagger.hilt.android.EntryPointAccessors
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WrongAnswerHistoryUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    private fun db(): AppDatabase = EntryPointAccessors.fromApplication(
        ApplicationProvider.getApplicationContext<Context>(), DatabaseAccessEntryPoint::class.java,
    ).appDatabase()

    private suspend fun <T> withDb(block: suspend (AppDatabase) -> T): T {
        return block(db())
    }

    @Before fun clearHistory() {
        runBlocking {
            withDb { database ->
                database.practiceDao().deleteAllUserAnswers()
                database.practiceDao().deleteAllPracticeSessions()
                database.chapterTestDao().deleteAllAnswers()
                database.chapterTestDao().deleteAllAttempts()
                database.useWriterConnection { c ->
                    c.usePrepared("DELETE FROM question WHERE id = 'p404-ui-q'") { it.step() }
                }
            }
        }
    }

    @After fun cleanUp() { clearHistory() }

    private fun waitFor(tag: String) = composeRule.waitUntil(20_000) {
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openHistory() {
        composeRule.onNodeWithTag("tab_practice").performClick()
        waitFor("wrong_history_entry")
        composeRule.onNodeWithTag("wrong_history_entry").performClick()
        waitFor("wrong_history_screen")
    }

    private suspend fun practice(id: String, mode: String, at: Long, withSnapshot: Boolean = false) {
        // Immutable E4 Git blob: 72cb574ef188fbc1b0f5aacd95ae18f74137205f; asset SHA256 7e4e8da59b21314198c77b798ad0db93dffcb339354078deb898253c17c4aad9.
        val question = if (withSnapshot) kotlinx.serialization.json.Json.decodeFromString(PracticeQuestion.serializer(), """{"questionId":"ha.q.ch01.001","knowledgePointIds":["ha.ch01.s01.kp01"],"type":"SINGLE_CHOICE","difficulty":"EASY","scenarioContext":null,"stem":"下面哪一项最能体现一个系统的“自主性”？","options":[{"optionId":"a","orderIndex":0,"text":"拥有很高的计算性能","isCorrect":false},{"optionId":"b","orderIndex":1,"text":"能根据感知和内部状态自行选择行动","isCorrect":true},{"optionId":"c","orderIndex":2,"text":"能够显示自然语言界面","isCorrect":false},{"optionId":"d","orderIndex":3,"text":"使用云端 API","isCorrect":false}],"explanation":"自主性关注系统是否能围绕目标，根据当前感知与内部状态独立做出行动选择，而不是算力、界面或是否联网。","sourceRefs":[{"repository":"jason131415/hello-agents","path":"docs/chapter1/第一章 初识智能体.md","headingPath":["第一章 初识智能体","1.1 什么是智能体？"],"lineStart":14,"lineEnd":20,"url":"https://github.com/jason131415/hello-agents/blob/main/docs/chapter1/%E7%AC%AC%E4%B8%80%E7%AB%A0%20%E5%88%9D%E8%AF%86%E6%99%BA%E8%83%BD%E4%BD%93.md","attribution":"Based on Hello-Agents by Datawhale contributors","license":"CC BY-NC-SA 4.0"}],"shuffleOptions":true,"estimatedSeconds":45,"version":1,"assessmentKey":"ha.q.ch01.001"}""") else null
        val snapshot = question?.let { HistoricalQuestionSnapshot(it, "3.0+5caceca4e4c9.p6-02e4-ch13-ch16", listOf("a"), listOf("b"), "SNAPSHOT_FIXTURE") }
        withDb { database ->
            database.practiceDao().insertSession(PracticeSessionEntity(
                "ui-session-$id", mode, "ui-kp", null, "v1", "[]", 1, "COMPLETED", at, at, at,
                if (mode == "REVIEW") "review-$id" else null,
            ))
            database.practiceDao().insertAnswer(UserAnswerEntity(
                id, "ui-session-$id", question?.questionId ?: "p404-ui-q", "ui-kp", question?.version ?: 1,
                snapshot?.contentVersion ?: "v1", if (withSnapshot) StringListCodec.encode(listOf("a")) else "[]", if (withSnapshot) StringListCodec.encode(listOf("b")) else "[]", false, at,
                assessmentKey = question?.assessmentKey ?: "p404-ui-q",
                questionSnapshotJson = snapshot?.let(QuestionSnapshotCodec::encode),
                snapshotProvenance = if (withSnapshot) "SNAPSHOT_FIXTURE" else "UNAVAILABLE",
            ))
        }
    }

    private suspend fun chapter(recoverable: Boolean = true) {
        val snapshot = ChapterTestQuestionSnapshot(
            "p404-ui-q", listOf("ui-kp"), QuestionType.SINGLE_CHOICE, QuestionDifficulty.EASY,
            null, "冻结的章节测试题干", emptyList(), "", emptyList(), false, null, 1,
        )
        withDb { database ->
            database.chapterTestDao().insertAttempt(ChapterTestAttemptEntity(
                "ui-attempt", "ui-chapter", "测试章节", "v1", StringListCodec.encode(listOf("p404-ui-q")),
                ChapterTestSnapshotCodec.encode(if (recoverable) listOf(snapshot) else emptyList()), 1, "COMPLETED", 1, 0, 0, false,
                300, 300, 300,
            ))
            database.chapterTestDao().insertAnswer(ChapterTestAnswerEntity(
                "ui-chapter-answer", "ui-attempt", "p404-ui-q", StringListCodec.encode(listOf("ui-kp")),
                "[]", "[]", false, 300,
            ))
        }
    }

    @Test fun emptyHistoryShowsIndependentEmptyState() {
        openHistory()
        waitFor("wrong_history_empty")
        composeRule.onNodeWithText("暂无错题记录").assertIsDisplayed()
        composeRule.onNodeWithText("随堂练习、复习与章节测试中的答错记录会保留在这里").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_practice").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").performClick()
        waitFor("practice_screen")
    }

    @Test fun practiceEntryShowsWrongEventAndUniqueQuestionCounts() {
        runBlocking { practice("ui-a1", "CHECKPOINT", 100); practice("ui-a2", "REVIEW", 200) }
        composeRule.onNodeWithTag("tab_practice").performClick()
        waitFor("wrong_history_summary")
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText("错题记录 2 次 · 涉及 1 道题", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("wrong_history_entry").performClick()
        waitFor("wrong_history_screen")
        composeRule.onNodeWithTag("wrong_history_event_practice:ui-a1").assertExists()
    }

    @Test fun historyShowsCheckpointReviewAndChapterTestSourceLabels() {
        runBlocking { practice("ui-a1", "CHECKPOINT", 100); practice("ui-a2", "REVIEW", 200); chapter() }
        // Verify the original seed and production aggregation before diagnosing UI publication.
        val database = db()
        val eventsBefore = runBlocking {
            listOf("ui-a1", "ui-a2").map { id -> database.practiceDao().findAnswersForSession("ui-session-$id").single() }
        }
        val chapterBefore = runBlocking { database.chapterTestDao().findAnswersForAttempt("ui-attempt").single() }
        val sessionsBefore = runBlocking {
            listOf("ui-a1", "ui-a2").map { id -> requireNotNull(database.practiceDao().findSession("ui-session-$id")) }
        }
        assertEquals(listOf("CHECKPOINT", "REVIEW"), sessionsBefore.map { it.mode })
        assertEquals(listOf("ui-a1", "ui-a2"), eventsBefore.map { it.id })
        assertEquals("ui-chapter-answer", chapterBefore.id)
        class FirstHistory(val value: com.jason.agentgym.domain.model.WrongAnswerHistory) : RuntimeException()
        val history = runBlocking {
            kotlinx.coroutines.withTimeout(20_000) {
                try {
                    com.jason.agentgym.data.repository.WrongAnswerHistoryRepositoryImpl(
                        database.practiceDao(), database.chapterTestDao(), database.contentDao(),
                    ).observeHistory().collect(object : kotlinx.coroutines.flow.FlowCollector<com.jason.agentgym.domain.model.WrongAnswerHistory> {
                        override suspend fun emit(value: com.jason.agentgym.domain.model.WrongAnswerHistory) { throw FirstHistory(value) }
                    })
                    error("History Flow ended without a value")
                } catch (first: FirstHistory) { first.value }
            }
        }
        assertEquals(3, history.wrongEventCount)
        assertEquals(1, history.uniqueQuestionCount)
        assertEquals(listOf("CHAPTER_TEST", "REVIEW", "CHECKPOINT"), history.items.map { it.source.name })
        android.util.Log.i("CB04_W14", "DB=3 events/1 question; Flow=${history.items.map { it.historyId to it.source }}")
        openHistory()
        android.util.Log.i("CB04_W14", "atEntry chapterTagCount=" + composeRule.onAllNodesWithTag(
            "wrong_history_source_chapter-test:ui-chapter-answer", useUnmergedTree = true,
        ).fetchSemanticsNodes().size)
        // The screen/list container exists during the initial null Flow. Its summary
        // and first event prove that the real LazyColumn has published all three rows.
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText("错题记录 3 次 · 涉及 1 道题", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("wrong_history_source_chapter-test:ui-chapter-answer", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("错题记录 3 次 · 涉及 1 道题").assertIsDisplayed()
        composeRule.onNodeWithTag("wrong_history_source_chapter-test:ui-chapter-answer")
            .assertExists()
        composeRule.onNodeWithTag("wrong_history_list")
            .performScrollToNode(hasTestTag("wrong_history_source_practice:ui-a2"))
        composeRule.onNodeWithTag("wrong_history_source_practice:ui-a2").assertExists()
        composeRule.onNodeWithTag("wrong_history_list")
            .performScrollToNode(hasTestTag("wrong_history_source_practice:ui-a1"))
        composeRule.onNodeWithTag("wrong_history_source_practice:ui-a1").assertExists()
        composeRule.onNodeWithText("随堂练习").assertExists()
        assertEquals(eventsBefore, runBlocking { listOf("ui-a1", "ui-a2").map { database.practiceDao().findAnswersForSession("ui-session-$it").single() } })
        assertEquals(chapterBefore, runBlocking { database.chapterTestDao().findAnswersForAttempt("ui-attempt").single() })
        assertEquals(sessionsBefore, runBlocking { listOf("ui-a1", "ui-a2").map { database.practiceDao().findSession("ui-session-$it") } })
        android.util.Log.i("CB04_W14", "FINAL_ASSERTION original three events and source labels preserved")
    }

    @Test fun deletedPracticeQuestionShowsUnavailableButHistoryRemains() {
        runBlocking {
            withDb { database -> database.contentDao().insertQuestions(listOf(QuestionEntity(
                "p404-ui-q", "single_choice", "easy", null, "删除前的题干", "", "reviewed", null, 1, false, null,
            ))) }
            practice("ui-a1", "CHECKPOINT", 100)
        }
        openHistory()
        waitFor("wrong_history_unavailable_practice:ui-a1")
        val unavailableBefore = runBlocking { db().practiceDao().findAnswersForSession("ui-session-ui-a1").single() }
        assertEquals("p404-ui-q", unavailableBefore.questionId)
        assertEquals(100L, unavailableBefore.answeredAt)
        runBlocking {
            withDb { database -> database.useWriterConnection { c ->
                c.usePrepared("DELETE FROM question WHERE id = 'p404-ui-q'") { it.step() }
            } }
        }
        composeRule.onNodeWithContentDescription("返回").performClick()
        openHistory()
        waitFor("wrong_history_unavailable_practice:ui-a1")
        composeRule.onNodeWithTag("wrong_history_event_practice:ui-a1").assertExists()
        composeRule.onNodeWithText("题目内容暂不可用").assertIsDisplayed()
        composeRule.onNodeWithText("历史答错记录仍已保留").assertIsDisplayed()
        composeRule.onNodeWithText("错题记录 1 次 · 涉及 1 道题").assertIsDisplayed()
        assertEquals(unavailableBefore, runBlocking { db().practiceDao().findAnswersForSession("ui-session-ui-a1").single() })
        // Independent real-E4 snapshot branch: old001 is already replaced by current001.f2.
        composeRule.onNodeWithContentDescription("返回").performClick()
        clearHistory()
        runBlocking { practice("ui-a1", "CHECKPOINT", 100, withSnapshot = true) }
        val snapshotBefore = runBlocking { db().practiceDao().findAnswersForSession("ui-session-ui-a1").single() }
        val historical = checkNotNull(QuestionSnapshotCodec.decode(snapshotBefore.questionSnapshotJson))
        assertEquals("ha.q.ch01.001", historical.question.questionId)
        assertEquals(setOf("b"), historical.question.correctOptionIds)
        assertEquals(listOf("a"), historical.selectedOptionIds)
        assertEquals(listOf("b"), historical.correctOptionIds)
        assertEquals("ha.beg.q.p1.1", runBlocking { db().contentDao().currentQuestionForLineage("ha.beg.p1", "ha.beg.q.p1.1")!!.id })
        openHistory()
        waitFor("wrong_history_stem_practice:ui-a1")
        composeRule.onNodeWithTag("wrong_history_stem_practice:ui-a1").assertTextEquals(historical.question.stem)
        composeRule.onNodeWithTag("wrong_history_unavailable_practice:ui-a1").assertDoesNotExist()
        composeRule.onNodeWithTag("history_detail_practice:ui-a1").performClick()
        composeRule.onNodeWithTag("wrong_history_list").performScrollToNode(hasTestTag("history_explanation_practice:ui-a1"))
        composeRule.onNodeWithTag("history_explanation_practice:ui-a1").assertTextEquals(historical.question.explanation)
        historical.question.options.forEach { option ->
            val label = if (option.optionId == "a") "已选" else if (option.optionId == "b") "正确" else ""
            composeRule.onNodeWithTag("wrong_history_list").performScrollToNode(androidx.compose.ui.test.hasText("${option.text} $label"))
            composeRule.onNodeWithText("${option.text} $label").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("wrong_history_list").performScrollToNode(hasTestTag("history_verdict_practice:ui-a1"))
        composeRule.onNodeWithTag("history_verdict_practice:ui-a1").assertTextEquals("历史判定：答错")
        composeRule.onNodeWithContentDescription("返回").performClick()
        openHistory()
        waitFor("wrong_history_stem_practice:ui-a1")
        composeRule.onNodeWithText("错题记录 1 次 · 涉及 1 道题").assertIsDisplayed()
        assertEquals(snapshotBefore, runBlocking { db().practiceDao().findAnswersForSession("ui-session-ui-a1").single() })
    }
    @Test fun deletedChapterQuestionShowsUnavailableAndRetainsSnapshotAndEvent() {
        runBlocking {
            withDb { database -> database.contentDao().insertQuestions(listOf(QuestionEntity(
                "p404-ui-q", "single_choice", "easy", null, "当前章节题干", "", "reviewed", null, 1, false, null,
            ))) }
            chapter()
        }
        openHistory()
        waitFor("wrong_history_stem_chapter-test:ui-chapter-answer")
        composeRule.onNodeWithText("冻结的章节测试题干").assertIsDisplayed()
        val beforeAnswer = runBlocking { db().chapterTestDao().findAnswersForAttempt("ui-attempt").single() }
        val beforeAttempt = runBlocking { db().chapterTestDao().findAttempt("ui-attempt")!! }
        runBlocking { withDb { database -> database.useWriterConnection { c ->
            c.usePrepared("DELETE FROM question WHERE id = 'p404-ui-q'") { it.step() }
        } } }
        composeRule.onNodeWithContentDescription("返回").performClick()
        openHistory()
        waitFor("wrong_history_stem_chapter-test:ui-chapter-answer")
        composeRule.onNodeWithTag("wrong_history_unavailable_chapter-test:ui-chapter-answer").assertDoesNotExist()
        composeRule.onNodeWithText("错题记录 1 次 · 涉及 1 道题").assertIsDisplayed()
        composeRule.onNodeWithText("冻结的章节测试题干").assertIsDisplayed()
        assertEquals(beforeAnswer, runBlocking { db().chapterTestDao().findAnswersForAttempt("ui-attempt").single() })
        assertEquals(beforeAttempt, runBlocking { db().chapterTestDao().findAttempt("ui-attempt")!! })
        runBlocking { withDb { database ->
            assertEquals(1, database.chapterTestDao().findAnswersForAttempt("ui-attempt").size)
            assertEquals("冻结的章节测试题干", ChapterTestSnapshotCodec.decode(database.chapterTestDao().findAttempt("ui-attempt")!!.questionSnapshotsJson).single().stem)
        } }
        composeRule.onNodeWithContentDescription("返回").performClick()
        clearHistory()
        runBlocking { chapter(recoverable = false) }
        val unavailableAnswer = runBlocking { db().chapterTestDao().findAnswersForAttempt("ui-attempt").single() }
        val unavailableAttempt = runBlocking { db().chapterTestDao().findAttempt("ui-attempt")!! }
        openHistory()
        waitFor("wrong_history_unavailable_chapter-test:ui-chapter-answer")
        composeRule.onNodeWithText("题目内容暂不可用").assertIsDisplayed()
        composeRule.onNodeWithText("历史答错记录仍已保留").assertIsDisplayed()
        composeRule.onNodeWithText("错题记录 1 次 · 涉及 1 道题").assertIsDisplayed()
        assertEquals(unavailableAnswer, runBlocking { db().chapterTestDao().findAnswersForAttempt("ui-attempt").single() })
        assertEquals(unavailableAttempt, runBlocking { db().chapterTestDao().findAttempt("ui-attempt")!! })
    }
}
