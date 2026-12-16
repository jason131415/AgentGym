package com.jason.agentgym.data.insights

import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.KnowledgePointPrerequisiteEntity
import com.jason.agentgym.core.database.PracticeSessionEntity
import com.jason.agentgym.core.database.ReviewScheduleEntity
import com.jason.agentgym.core.database.StudySessionEntity
import com.jason.agentgym.core.database.UserAnswerEntity
import com.jason.agentgym.core.database.UserKnowledgeProgressEntity
import com.jason.agentgym.core.database.UserMasteryEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.mastery.MasteryUpdater
import com.jason.agentgym.data.repository.ContentRepositoryImpl
import com.jason.agentgym.data.repository.LearningInsightsRepositoryImpl
import com.jason.agentgym.data.repository.MasteryRepositoryImpl
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LearningInsightsRepositoryTest {
    private val courseId = "hello-agents.zh-cn"
    private val kp = "ha.ch01.s01.kp01"
    private lateinit var db: AppDatabase
    private lateinit var insights: LearningInsightsRepositoryImpl
    private lateinit var mastery: MasteryRepositoryImpl

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val contentDao = db.contentDao()
        val importer = ContentImporter(db, contentDao)
        val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
            .bufferedReader().use { it.readText() }
        assertTrue(importer.import(raw) is ContentImportResult.Imported)
        val updater = MasteryUpdater(contentDao, db.learningProgressDao(), db.practiceDao(), db.reviewDao(), db.masteryDao())
        mastery = MasteryRepositoryImpl(db, contentDao, db.masteryDao(), updater, object : TimeProvider {
            override fun nowMillis(): Long = 1L
        })
        insights = LearningInsightsRepositoryImpl(
            ContentRepositoryImpl(context, contentDao, importer),
            contentDao, mastery, db.learningProgressDao(), db.practiceDao(), db.reviewDao(),
        )
    }

    @After fun tearDown() { db.close() }

    @Test fun bundledMapAndEmptyStats() = runBlocking {
        val map = insights.observeKnowledgeMap(courseId).first()
        val nodes = map.chapters.flatMap { it.sections }.flatMap { it.nodes }
        assertEquals(8, map.totalKnowledgePoints)
        assertEquals(8, nodes.size)
        assertEquals(7, nodes.sumOf { it.prerequisiteIds.size })
        assertEquals(0, map.averageMastery)
        assertTrue(nodes.all { it.masteryScore == 0 && it.masteryBand.label == "未开始" })
        assertEquals(kp, nodes.first().knowledgePointId)
        assertEquals(0, nodes.first().prerequisiteIds.size)
        val stats = insights.observeLearningStats(courseId).first()
        assertEquals(8, stats.totalKnowledgePoints)
        assertEquals(0, stats.startedKnowledgePoints)
        assertEquals(0, stats.completedKnowledgePoints)
        assertEquals(0, stats.averageMastery)
        assertEquals(0, stats.highMasteryKnowledgePoints)
        assertEquals(0, stats.checkpointAnsweredCount)
        assertEquals(null, stats.checkpointAccuracyPercent)
        assertEquals(0, stats.activeReviewSchedules)
        assertEquals(0, stats.completedReviewCycles)
        assertEquals(0L, stats.totalStudyDurationMillis)
        assertTrue(mastery.observeKnowledgePointMasteryFor(emptyList()).first().isEmpty())
    }

    @Test fun aggregateFiltersReviewAnswersAndUsesPersistedDuration() = runBlocking {
        seedUserFacts()
        val map = insights.observeKnowledgeMap(courseId).first()
        assertEquals(10, map.averageMastery) // 80 / 8, missing mastery rows = zero
        val first = map.chapters.flatMap { it.sections }.flatMap { it.nodes }.first()
        assertEquals(80, first.masteryScore)
        assertEquals("巩固中", first.masteryBand.label)
        assertEquals("COMPLETED", first.readingStatus.name)
        val stats = insights.observeLearningStats(courseId).first()
        assertEquals(1, stats.startedKnowledgePoints)
        assertEquals(1, stats.completedKnowledgePoints)
        assertEquals(10, stats.averageMastery)
        assertEquals(0, stats.highMasteryKnowledgePoints)
        assertEquals(2, stats.checkpointAnsweredCount)
        assertEquals(1, stats.checkpointCorrectCount)
        assertEquals(50, stats.checkpointAccuracyPercent)
        assertEquals(1, stats.activeReviewSchedules)
        assertEquals(1, stats.completedReviewCycles)
        assertEquals(90_000L, stats.totalStudyDurationMillis)
    }

    @Test fun averagesAndAccuracyUseIntegerHalfUpRounding() = runBlocking {
        seedUserFacts()
        db.masteryDao().upsert(masteryRow(70).copy(knowledgePointId = "ha.ch01.s01.kp02"))
        db.practiceDao().insertAnswer(answer("a4", "checkpoint", true))
        val stats = insights.observeLearningStats(courseId).first()
        assertEquals(19, stats.averageMastery) // (80 + 70 + 4) / 8 = 19 rounded
        assertEquals(3, stats.checkpointAnsweredCount)
        assertEquals(2, stats.checkpointCorrectCount)
        assertEquals(67, stats.checkpointAccuracyPercent)
    }

    @Test fun contentRemovalAndSameIdRestoreKeepUserHistory() = runBlocking {
        seedUserFacts()
        val content = db.contentDao()
        val original = content.observeKnowledgePoint(kp).first()!!
        val edges = content.observePrerequisitesForKnowledgePoints(content.knowledgePointIdsForCourse(courseId)).first()
        db.useWriterConnection { connection ->
            connection.usePrepared("DELETE FROM knowledge_point WHERE id = '$kp'") { it.step() }
        }
        assertEquals(7, insights.observeKnowledgeMap(courseId).first().totalKnowledgePoints)
        val stats = insights.observeLearningStats(courseId).first()
        assertEquals(7, stats.totalKnowledgePoints)
        assertEquals(0, stats.averageMastery)
        assertEquals(0, stats.checkpointAnsweredCount)
        assertEquals(0, stats.activeReviewSchedules)
        assertEquals(0L, stats.totalStudyDurationMillis)
        assertNotNull(db.masteryDao().find(kp))
        assertNotNull(db.learningProgressDao().findKnowledgeProgress(kp))
        assertEquals(2, db.practiceDao().findAnswersForSession("checkpoint").size)
        assertNotNull(db.reviewDao().findSchedule("active"))
        assertNotNull(db.learningProgressDao().findSession("study"))
        content.insertKnowledgePoints(listOf(original))
        content.insertPrerequisites(edges.filter { it.knowledgePointId == kp || it.prerequisiteId == kp })
        assertEquals(8, insights.observeKnowledgeMap(courseId).first().totalKnowledgePoints)
        assertEquals(80, insights.observeKnowledgeMap(courseId).first().chapters.flatMap { it.sections }.flatMap { it.nodes }.first().masteryScore)
        assertEquals(2, insights.observeLearningStats(courseId).first().checkpointAnsweredCount)
    }

    @Test fun activeFlowsReactToMasteryAndProgressWithoutRestart() = runBlocking {
        val mapChange = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(10_000) { insights.observeKnowledgeMap(courseId).first { it.averageMastery == 11 } }
        }
        val statsChange = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(10_000) { insights.observeLearningStats(courseId).first { it.startedKnowledgePoints == 1 && it.highMasteryKnowledgePoints == 1 } }
        }
        db.masteryDao().upsert(masteryRow(90))
        db.learningProgressDao().upsertKnowledgeProgress(progressRow())
        assertEquals(90, mapChange.await().chapters.flatMap { it.sections }.flatMap { it.nodes }.first().masteryScore)
        assertEquals(1, statsChange.await().highMasteryKnowledgePoints)
    }

    @Test fun activeFlowsReactToAnswersReviewsDurationAndPrerequisites() = runBlocking {
        val statsChange = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(10_000) {
                insights.observeLearningStats(courseId).first {
                    it.checkpointAnsweredCount == 1 && it.activeReviewSchedules == 1 &&
                        it.totalStudyDurationMillis == 60_000L
                }
            }
        }
        val mapChange = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(10_000) {
                insights.observeKnowledgeMap(courseId).first { snapshot ->
                    snapshot.chapters.flatMap { it.sections }.flatMap { it.nodes }
                        .first { it.knowledgePointId == "ha.ch01.s01.kp02" }.prerequisiteIds.size == 2
                }
            }
        }
        db.practiceDao().insertSession(session("checkpoint", "CHECKPOINT"))
        db.practiceDao().insertAnswer(answer("reactive", "checkpoint", true))
        db.reviewDao().upsertSchedule(schedule("active", "ACTIVE"))
        db.learningProgressDao().insertSession(StudySessionEntity("study", kp, null, 1, null, 999_999, 60_000, 1, 1))
        db.contentDao().insertPrerequisites(listOf(KnowledgePointPrerequisiteEntity(
            "ha.ch01.s01.kp02", "ha.ch01.s01.kp03", 3,
        )))
        assertEquals(100, statsChange.await().checkpointAccuracyPercent)
        assertTrue(mapChange.await().chapters.flatMap { it.sections }.flatMap { it.nodes }
            .first { it.knowledgePointId == "ha.ch01.s01.kp02" }.prerequisiteTitles.isNotEmpty())
    }

    private suspend fun seedUserFacts() {
        db.masteryDao().upsert(masteryRow(80))
        db.learningProgressDao().upsertKnowledgeProgress(progressRow())
        db.practiceDao().insertSession(session("checkpoint", "CHECKPOINT"))
        db.practiceDao().insertSession(session("review", "REVIEW"))
        db.practiceDao().insertAnswer(answer("a1", "checkpoint", true))
        db.practiceDao().insertAnswer(answer("a2", "checkpoint", false))
        db.practiceDao().insertAnswer(answer("a3", "review", true))
        db.reviewDao().upsertSchedule(schedule("active", "ACTIVE"))
        db.reviewDao().upsertSchedule(schedule("complete", "COMPLETED"))
        db.learningProgressDao().insertSession(StudySessionEntity("study", kp, null, 1, null, 9_999_999, 90_000, 1, 1))
    }

    private fun masteryRow(score: Int) = UserMasteryEntity(kp, score, 20, 40, score - 60, 1, 1, null, 1, 1)
    private fun progressRow() = UserKnowledgeProgressEntity(kp, "COMPLETED", 1, 1, 1, "1", null, null, 1)
    private fun session(id: String, mode: String) = PracticeSessionEntity(
        id, mode, kp, null, "1", "[]", 0, "COMPLETED", 1, 1, 1,
        if (mode == "REVIEW") "active" else null,
    )
    private fun answer(id: String, sessionId: String, correct: Boolean) = UserAnswerEntity(
        id, sessionId, id, kp, 1, "1", "[]", "[]", correct, 1,
    )
    private fun schedule(id: String, status: String) = ReviewScheduleEntity(
        id, kp, id, status, 0, if (status == "ACTIVE") 2 else null,
        1, null, if (status == "COMPLETED") 2 else null, 0, null, 1,
    )
}
