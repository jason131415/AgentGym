package com.jason.agentgym.data.practice

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.CardCheckpointQuestionEntity
import com.jason.agentgym.core.database.LearningCardEntity
import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.core.database.QuestionKnowledgePointEntity
import com.jason.agentgym.core.database.QuestionOptionEntity
import com.jason.agentgym.core.database.SourceRefEntity
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.repository.QuestionRepositoryImpl
import com.jason.agentgym.domain.model.QuestionDifficulty
import com.jason.agentgym.domain.model.QuestionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * QuestionRepository instrumented tests (P1-04 §49-51, §50) against the REAL
 * bundled content:
 *  - checkpoint question order for all 8 knowledge points (001,002 / 003 /
 *    004 / 005 / 006,007 / 008 / 009 / 010,011) comes from learning_card
 *    order + card_checkpoint_question order;
 *  - full field mapping (stem / scenarioContext / options / isCorrect /
 *    explanation / sourceRefs / knowledgePointIds / difficulty / version /
 *    shuffleOptions / estimatedSeconds);
 *  - ONLY reviewed questions reach the user (draft inserted by hand is
 *    invisible to both the list and the count).
 */
@RunWith(AndroidJUnit4::class)
class QuestionRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: ContentDao
    private lateinit var importer: ContentImporter
    private lateinit var repository: QuestionRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.contentDao()
        importer = ContentImporter(database = db, dao = dao)
        repository = QuestionRepositoryImpl(contentDao = dao)
        runBlocking {
            val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            val result = importer.import(raw)
            assertTrue("expected Imported, got $result", result is ContentImportResult.Imported)
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ---- §49: checkpoint question ORDER per knowledge point ----

    @Test
    fun checkpointQuestionOrderMatchesBaseline() = runBlocking {
        val expectations = mapOf(
            "ha.ch01.s01.kp01" to listOf("ha.q.ch01.001", "ha.q.ch01.002"),
            "ha.ch01.s01.kp02" to listOf("ha.q.ch01.003"),
            "ha.ch01.s01.kp03" to listOf("ha.q.ch01.004"),
            "ha.ch01.s02.kp01" to listOf("ha.q.ch01.005"),
            "ha.ch01.s02.kp02" to listOf("ha.q.ch01.006", "ha.q.ch01.007"),
            "ha.ch01.s02.kp03" to listOf("ha.q.ch01.008"),
            "ha.ch01.s04.kp01" to listOf("ha.q.ch01.009"),
            "ha.ch01.s04.kp02" to listOf("ha.q.ch01.010", "ha.q.ch01.011"),
        )
        expectations.forEach { (kpId, expectedIds) ->
            val actual = repository.getCheckpointQuestions(kpId).map { it.questionId }
            assertEquals("wrong order for $kpId", expectedIds, actual)
        }
        // Total reviewed checkpoint questions across all KPs = 11 (no dupes).
        val all = expectations.keys.flatMap { repository.getCheckpointQuestions(it) }
        assertEquals(11, all.map { it.questionId }.toSet().size)
    }

    @Test
    fun unknownKnowledgePointReturnsEmpty() = runBlocking {
        assertTrue(repository.getCheckpointQuestions("ha.ch01.no-such-kp").isEmpty())
    }

    // ---- §50: full field mapping on a real question ----

    @Test
    fun getQuestionMapsEveryField() = runBlocking {
        val question = repository.getQuestion("ha.q.ch01.004")
        assertNotNull(question)
        question!!
        assertEquals("ha.q.ch01.004", question.questionId)
        assertEquals(listOf("ha.ch01.s01.kp03"), question.knowledgePointIds)
        assertEquals(QuestionType.MULTIPLE_CHOICE, question.type)
        assertEquals(QuestionDifficulty.MEDIUM, question.difficulty)
        assertEquals("LLM 驱动的旅行助手收到一个模糊目标后，哪些行为体现了 Agent 能力？", question.stem)
        assertEquals(4, question.options.size)
        assertEquals(setOf("a", "b", "c"), question.correctOptionIds)
        assertTrue(question.explanation.isNotBlank())
        assertTrue(question.sourceRefs.isNotEmpty())
        assertEquals(
            listOf("第一章 初识智能体", "1.1 什么是智能体？", "1.1.2 大语言模型驱动的新范式"),
            question.sourceRefs[0].headingPath,
        )
        assertTrue(question.sourceRefs[0].url!!.startsWith("https://github.com/jason131415/hello-agents"))
        assertEquals(1, question.version)
        assertTrue(question.shuffleOptions)
        assertNotNull(question.estimatedSeconds)
    }

    @Test
    fun scenarioQuestionCarriesScenarioContext() = runBlocking {
        val question = repository.getQuestion("ha.q.ch01.007")
        assertNotNull(question)
        assertEquals(QuestionType.SCENARIO, question!!.type)
        assertEquals("一个智能体刚通过天气 API 得到“明天有暴雨”的结果，但仍沿用之前的户外行程建议。", question.scenarioContext)
    }

    @Test
    fun trueFalseQuestionKeepsBaseOrder() = runBlocking {
        val question = repository.getQuestion("ha.q.ch01.002")
        assertNotNull(question)
        assertEquals(QuestionType.TRUE_FALSE, question!!.type)
        assertTrue(!question.shuffleOptions)
        // Base order must be orderIndex order (the repository never reorders).
        assertEquals(listOf("true", "false"), question.options.map { it.optionId })
    }

    // ---- §51: only reviewed questions reach the user ----

    @Test
    fun draftQuestionIsInvisibleToUser() = runBlocking {
        // Hand-insert a DRAFT question mapped to kp01 with a checkpoint ref.
        dao.insertQuestions(
            listOf(
                QuestionEntity(
                    id = "ha.q.ch01.draft001",
                    type = "single_choice",
                    difficulty = "easy",
                    scenarioContext = null,
                    stem = "draft stem",
                    explanation = "draft explanation",
                    reviewStatus = "draft",
                    reviewedBy = null,
                    version = 1,
                    shuffleOptions = false,
                    estimatedSeconds = 30,
                ),
            ),
        )
        dao.insertQuestionKnowledgePoints(
            listOf(QuestionKnowledgePointEntity("ha.q.ch01.draft001", "ha.ch01.s01.kp01", 0)),
        )
        dao.insertCheckpointRefs(
            listOf(
                CardCheckpointQuestionEntity(
                    cardId = "ha.ch01.s01.kp01.card01",
                    questionId = "ha.q.ch01.draft001",
                    orderIndex = 99,
                ),
            ),
        )

        val ids = repository.getCheckpointQuestions("ha.ch01.s01.kp01").map { it.questionId }
        assertEquals("draft must be filtered out", listOf("ha.q.ch01.001", "ha.q.ch01.002"), ids)
        assertNull(repository.getQuestion("ha.q.ch01.draft001"))
        assertEquals(2, repository.countCheckpointQuestions("ha.ch01.s01.kp01"))

        val counts = repository.observeQuestionCountByKnowledgePoint("ha.ch01").first()
        assertEquals(2, counts["ha.ch01.s01.kp01"])
    }

    // ---- P1-04 Reader entry: observable per-KP count (re-emits when content
    // becomes available, fixing the first-run import race). ----

    @Test
    fun observeCheckpointQuestionCountEmitsBaseline() = runBlocking {
        assertEquals(2, repository.observeCheckpointQuestionCount("ha.ch01.s01.kp01").first())
        assertEquals(1, repository.observeCheckpointQuestionCount("ha.ch01.s01.kp02").first())
        assertEquals(2, repository.observeCheckpointQuestionCount("ha.ch01.s04.kp02").first())
        assertEquals(0, repository.observeCheckpointQuestionCount("ha.ch01.s01.unknown").first())
    }
}
