package com.jason.agentgym.data.progress

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.progress.dao.LearningProgressDao
import com.jason.agentgym.data.repository.LearningProgressRepositoryImpl
import com.jason.agentgym.domain.model.KnowledgeProgressStatus
import com.jason.agentgym.domain.repository.LearningProgressRepository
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
 * User learning progress repository tests (P1-03 §30) on a fresh Room3 database.
 *
 * Uses a controllable [FakeClock] so firstStartedAt / completedAt assertions are
 * deterministic. Content is imported from the bundled sample pack when a chapter
 * progress assertion needs the real 8-KP chapter.
 */
@RunWith(AndroidJUnit4::class)
class ProgressRepositoryInstrumentedTest {

    private class FakeClock(var now: Long = 1_000L) : TimeProvider {
        override fun nowMillis(): Long = now

        fun advance(millis: Long) {
            now += millis
        }
    }

    private lateinit var db: AppDatabase
    private lateinit var contentDao: ContentDao
    private lateinit var progressDao: LearningProgressDao
    private lateinit var clock: FakeClock
    private lateinit var repository: LearningProgressRepository
    private lateinit var importer: ContentImporter

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        contentDao = db.contentDao()
        progressDao = db.learningProgressDao()
        clock = FakeClock()
        repository = LearningProgressRepositoryImpl(
            database = db,
            contentDao = contentDao,
            learningProgressDao = progressDao,
            timeProvider = clock,
        )
        importer = ContentImporter(database = db, dao = contentDao)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun bundledRaw(): String {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        return context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun firstStartCreatesInProgressWithTimestamps() = runBlocking {
        repository.startKnowledgePoint("ha.ch01.s01.kp01", "1.0+v1")

        val row = progressDao.findKnowledgeProgress("ha.ch01.s01.kp01")
        assertNotNull(row)
        assertEquals("IN_PROGRESS", row?.status)
        assertEquals(1_000L, row?.firstStartedAt)
        assertEquals(1_000L, row?.lastStudiedAt)
        assertNull(row?.completedAt)
        assertNull(row?.currentCardId)
    }

    @Test
    fun secondStartDoesNotResetFirstStartedAt() = runBlocking {
        repository.startKnowledgePoint("ha.ch01.s01.kp01", "1.0+v1")
        clock.advance(60_000)
        repository.startKnowledgePoint("ha.ch01.s01.kp01", "1.0+v1")

        val row = progressDao.findKnowledgeProgress("ha.ch01.s01.kp01")
        assertEquals("firstStartedAt must never reset", 1_000L, row?.firstStartedAt)
        assertEquals("lastStudiedAt must refresh", 61_000L, row?.lastStudiedAt)
        assertEquals("IN_PROGRESS", row?.status)
    }

    @Test
    fun saveReadingPositionCanBeReadBack() = runBlocking {
        repository.startKnowledgePoint("ha.ch01.s01.kp01", "1.0+v1")
        repository.saveReadingPosition(
            knowledgePointId = "ha.ch01.s01.kp01",
            cardId = "ha.ch01.s01.kp01.card01",
            blockIndex = 2,
        )

        val progress = repository.observeKnowledgeProgress("ha.ch01.s01.kp01").first()
        assertEquals("ha.ch01.s01.kp01.card01", progress.currentCardId)
        assertEquals(2, progress.currentBlockIndex)
        assertEquals(KnowledgeProgressStatus.IN_PROGRESS, progress.status)
    }

    @Test
    fun completeCardIsIdempotent() = runBlocking {
        repository.startKnowledgePoint("ha.ch01.s01.kp01", "1.0+v1")
        repository.completeCard("ha.ch01.s01.kp01", "ha.ch01.s01.kp01.card01")
        val firstCompletedAt = progressDao.findCardProgress("ha.ch01.s01.kp01.card01")?.completedAt
        assertNotNull(firstCompletedAt)

        clock.advance(5_000)
        repository.completeCard("ha.ch01.s01.kp01", "ha.ch01.s01.kp01.card01")
        repository.completeCard("ha.ch01.s01.kp01", "ha.ch01.s01.kp01.card01")

        assertEquals("completedAt must not be overwritten", firstCompletedAt, progressDao.findCardProgress("ha.ch01.s01.kp01.card01")?.completedAt)
        assertEquals("no duplicate rows", 1, progressDao.findAllCardProgress().size)
    }

    @Test
    fun completeKnowledgePointMarksCompletedWithAtAndVersion() = runBlocking {
        repository.startKnowledgePoint("ha.ch01.s01.kp01", "1.0+v1")
        clock.advance(10_000)
        repository.completeKnowledgePoint("ha.ch01.s01.kp01", "1.0+bcfac6b01120")

        val row = progressDao.findKnowledgeProgress("ha.ch01.s01.kp01")
        assertEquals("COMPLETED", row?.status)
        assertEquals(11_000L, row?.completedAt)
        assertEquals("1.0+bcfac6b01120", row?.completedContentVersion)
    }

    @Test
    fun reopeningCompletedDoesNotDowngrade() = runBlocking {
        repository.completeKnowledgePoint("ha.ch01.s01.kp01", "1.0+v1")

        clock.advance(30_000)
        repository.startKnowledgePoint("ha.ch01.s01.kp01", "1.0+v1")
        repository.saveReadingPosition("ha.ch01.s01.kp01", "ha.ch01.s01.kp01.card01", 1)

        val progress = repository.observeKnowledgeProgress("ha.ch01.s01.kp01").first()
        assertEquals(KnowledgeProgressStatus.COMPLETED, progress.status)
        assertEquals(1_000L, progress.completedAt)
        assertEquals("1.0+v1", progress.completedContentVersion)
        // position still tracked while re-reading a completed KP
        assertEquals("ha.ch01.s01.kp01.card01", progress.currentCardId)
        assertEquals(1, progress.currentBlockIndex)
    }

    @Test
    fun chapterReadingProgressGoesFromZeroToOneEighth() = runBlocking {
        assertTrue(importer.import(bundledRaw()) is com.jason.agentgym.data.content.importer.ContentImportResult.Imported)

        val before = repository.observeChapterReadingProgress("ha.ch01").first()
        assertEquals(0, before.completedKnowledgePoints)
        assertEquals(8, before.totalKnowledgePoints)
        assertEquals("0%", before.percentLabel)

        repository.completeKnowledgePoint("ha.ch01.s01.kp01", "1.0+bcfac6b01120")

        val after = repository.observeChapterReadingProgress("ha.ch01").first()
        assertEquals(1, after.completedKnowledgePoints)
        assertEquals(8, after.totalKnowledgePoints)
        assertEquals("12.5%", after.percentLabel)
    }

    @Test
    fun observeAllKnowledgeProgressListsStatuses() = runBlocking {
        assertTrue(importer.import(bundledRaw()) is com.jason.agentgym.data.content.importer.ContentImportResult.Imported)

        repository.startKnowledgePoint("ha.ch01.s01.kp01", "1.0+bcfac6b01120")
        repository.completeKnowledgePoint("ha.ch01.s01.kp02", "1.0+bcfac6b01120")

        val map = repository.observeAllKnowledgeProgress("ha.ch01").first()
        assertEquals(8, map.size)
        assertEquals(KnowledgeProgressStatus.IN_PROGRESS, map["ha.ch01.s01.kp01"]?.status)
        assertEquals(KnowledgeProgressStatus.COMPLETED, map["ha.ch01.s01.kp02"]?.status)
        assertEquals(KnowledgeProgressStatus.NOT_STARTED, map["ha.ch01.s01.kp03"]?.status)
    }

    @Test
    fun progressSurvivesDatabaseReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "progress_reopen_test.db"
        context.deleteDatabase(name)

        val first = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        val firstImporter = ContentImporter(database = first, dao = first.contentDao())
        assertTrue(firstImporter.import(bundledRaw()) is com.jason.agentgym.data.content.importer.ContentImportResult.Imported)
        val firstRepo = LearningProgressRepositoryImpl(
            database = first,
            contentDao = first.contentDao(),
            learningProgressDao = first.learningProgressDao(),
            timeProvider = FakeClock(5_000L),
        )
        firstRepo.startKnowledgePoint("ha.ch01.s01.kp01", "1.0+bcfac6b01120")
        firstRepo.completeKnowledgePoint("ha.ch01.s01.kp01", "1.0+bcfac6b01120")
        first.close()

        // Simulates app restart: a fresh database instance over the same file.
        val reopened = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            val progress = reopened.learningProgressDao().findKnowledgeProgress("ha.ch01.s01.kp01")
            assertEquals("COMPLETED", progress?.status)
            assertEquals("1.0+bcfac6b01120", progress?.completedContentVersion)
            val chapter = LearningProgressRepositoryImpl(
                database = reopened,
                contentDao = reopened.contentDao(),
                learningProgressDao = reopened.learningProgressDao(),
                timeProvider = FakeClock(0L),
            ).observeChapterReadingProgress("ha.ch01").first()
            assertEquals(1, chapter.completedKnowledgePoints)
        } finally {
            reopened.close()
            context.deleteDatabase(name)
        }
    }
}
