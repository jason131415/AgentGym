package com.jason.agentgym.data.wronghistory

import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.ChapterTestAnswerEntity
import com.jason.agentgym.core.database.ChapterTestAttemptEntity
import com.jason.agentgym.core.database.PracticeSessionEntity
import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.core.database.UserAnswerEntity
import com.jason.agentgym.data.chaptertest.ChapterTestSnapshotCodec
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.data.repository.WrongAnswerHistoryRepositoryImpl
import com.jason.agentgym.domain.model.ChapterTestQuestionSnapshot
import com.jason.agentgym.domain.model.QuestionDifficulty
import com.jason.agentgym.domain.model.QuestionType
import com.jason.agentgym.domain.model.WrongAnswerSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WrongAnswerHistoryRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: WrongAnswerHistoryRepositoryImpl

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), AppDatabase::class.java,
        ).build()
        repository = WrongAnswerHistoryRepositoryImpl(db.practiceDao(), db.chapterTestDao(), db.contentDao())
    }

    @After fun tearDown() = db.close()

    private suspend fun question(id: String, stem: String = "current $id") {
        db.contentDao().insertQuestions(listOf(QuestionEntity(
            id, "single_choice", "easy", null, stem, "", "reviewed", null, 1, false, null,
        )))
    }

    private suspend fun practice(id: String, mode: String, questionId: String, correct: Boolean, at: Long) {
        db.practiceDao().insertSession(PracticeSessionEntity(
            "session-$id", mode, "kp-1", null, "v1", "[]", 1, "COMPLETED", at, at, at,
            if (mode == "REVIEW") "review-$id" else null,
        ))
        db.practiceDao().insertAnswer(UserAnswerEntity(
            id, "session-$id", questionId, "kp-1", 1, "v1", "[]", "[]", correct, at,
        ))
    }

    private suspend fun chapter(id: String, questionId: String, correct: Boolean, at: Long, stem: String = "frozen stem") {
        val snapshot = ChapterTestQuestionSnapshot(
            questionId, listOf("kp-1"), QuestionType.SINGLE_CHOICE, QuestionDifficulty.EASY,
            null, stem, emptyList(), "", emptyList(), false, null, 1,
        )
        db.chapterTestDao().insertAttempt(ChapterTestAttemptEntity(
            "attempt-$id", "chapter-1", "原章节", "v1", StringListCodec.encode(listOf(questionId)),
            ChapterTestSnapshotCodec.encode(listOf(snapshot)), 1, "COMPLETED", 1,
            if (correct) 1 else 0, if (correct) 100 else 0, correct, at, at, at,
        ))
        db.chapterTestDao().insertAnswer(ChapterTestAnswerEntity(
            id, "attempt-$id", questionId, StringListCodec.encode(listOf("kp-1")),
            "[]", "[]", correct, at,
        ))
    }

    @Test fun includesCheckpointReviewAndChapterTestWrongEventsInDescendingTime() = runBlocking {
        question("q1")
        practice("a1", "CHECKPOINT", "q1", false, 100)
        practice("a2", "REVIEW", "q1", false, 200)
        chapter("a3", "q1", false, 300)
        val history = repository.observeHistory().first()
        assertEquals(3, history.wrongEventCount)
        assertEquals(listOf(WrongAnswerSource.CHAPTER_TEST, WrongAnswerSource.REVIEW,
            WrongAnswerSource.CHECKPOINT), history.items.map { it.source })
        assertEquals(listOf(300L, 200L, 100L), history.items.map { it.answeredAt })
    }

    @Test fun randomPracticeWrongIsLabeledRandomPractice() = runBlocking {
        db.practiceDao().insertSession(PracticeSessionEntity(
            "random-session", "CHECKPOINT", null, null, "v1", "[\"q1\"]",
            1, "COMPLETED", 100, 100, 100, null,
            "RANDOM_COURSE", "[\"kp-1\"]",
        ))
        db.practiceDao().insertAnswer(UserAnswerEntity(
            "random-answer", "random-session", "q1", "kp-1", 1, "v1",
            "[]", "[]", false, 100,
        ))
        val history = repository.observeHistory().first()
        assertEquals(1, history.wrongEventCount)
        assertEquals(1, history.uniqueQuestionCount)
        assertEquals(WrongAnswerSource.RANDOM_PRACTICE, history.items.single().source)
        assertEquals("随机练习", history.items.single().contextLabel)
    }

    @Test fun laterCorrectAnswerDoesNotEraseEarlierWrongHistory() = runBlocking {
        practice("a1", "CHECKPOINT", "q1", false, 100)
        practice("a2", "REVIEW", "q1", true, 200)
        assertEquals(listOf("practice:a1"), repository.observeHistory().first().items.map { it.historyId })
    }

    @Test fun duplicateWrongsRemainSeparateEventsAndUniqueQuestionCountDedupes() = runBlocking {
        practice("a1", "CHECKPOINT", "q1", false, 100)
        practice("a2", "REVIEW", "q1", false, 100)
        val history = repository.observeHistory().first()
        assertEquals(2, history.wrongEventCount)
        assertEquals(1, history.uniqueQuestionCount)
        assertEquals(listOf("practice:a2", "practice:a1"), history.items.map { it.historyId })
    }

    @Test fun correctAnswersAreExcluded() = runBlocking {
        practice("a1", "CHECKPOINT", "q1", true, 100)
        chapter("a2", "q2", true, 200)
        assertTrue(repository.observeHistory().first().items.isEmpty())
    }

    @Test fun practiceWrongSurvivesQuestionDeletionWithUnavailableContent() = runBlocking {
        question("q1")
        practice("a1", "CHECKPOINT", "q1", false, 100)
        assertFalse(repository.observeHistory().first().items.single().questionAvailable)
        db.useWriterConnection { c -> c.usePrepared("DELETE FROM question WHERE id = 'q1'") { it.step() } }
        val item = repository.observeHistory().first().items.single()
        assertEquals("practice:a1", item.historyId)
        assertFalse(item.questionAvailable)
        assertEquals(null, item.questionStem)
    }

    @Test fun chapterTestWrongRetainsFrozenSnapshotButIsUnavailableAfterQuestionDeletion() = runBlocking {
        question("q1", "current stem")
        chapter("a1", "q1", false, 100, "original frozen stem")
        db.useWriterConnection { c -> c.usePrepared("DELETE FROM question WHERE id = 'q1'") { it.step() } }
        val item = repository.observeHistory().first().items.single()
        assertEquals("chapter-test:a1", item.historyId)
        assertTrue(item.questionAvailable)
        assertEquals("original frozen stem", item.questionStem)
        assertEquals(1, repository.observeHistory().first().wrongEventCount)
        assertEquals(1, repository.observeHistory().first().uniqueQuestionCount)
        assertEquals("original frozen stem", ChapterTestSnapshotCodec.decode(db.chapterTestDao().findAttempt("attempt-a1")!!.questionSnapshotsJson).single().stem)
    }
    @Test fun chapterOnlyHistoryUsesCurrentPresenceWithoutReplacingSnapshot() = runBlocking {
        chapter("a1", "q1", false, 100, "original frozen stem")
        val missing = repository.observeHistory().first()
        assertTrue(missing.items.single().questionAvailable)
        assertEquals("original frozen stem", missing.items.single().questionStem)
        question("q1", "new live stem")
        val restored = repository.observeHistory().first()
        assertTrue(restored.items.single().questionAvailable)
        assertEquals("original frozen stem", restored.items.single().questionStem)
        assertEquals(missing.items.single().historyId, restored.items.single().historyId)
        assertEquals(missing.wrongEventCount, restored.wrongEventCount)
        assertEquals(missing.uniqueQuestionCount, restored.uniqueQuestionCount)
        db.useWriterConnection { c -> c.usePrepared("UPDATE question SET stem = 'updated live stem' WHERE id = 'q1'") { it.step() } }
        assertEquals("original frozen stem", repository.observeHistory().first().items.single().questionStem)
    }
}
