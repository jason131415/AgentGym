package com.jason.agentgym.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.data.mastery.MasteryUpdater
import com.jason.agentgym.data.repository.MasteryRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** v5 physical schema plus six populated user tables -> v6, then missing-only backfill. */
@RunWith(AndroidJUnit4::class)
class Migration56Test {
    private val name = "mastery_migration_56.db"
    private lateinit var context: android.content.Context
    private var db: AppDatabase? = null
    private val kp = "ha.ch01.s01.kp02"
    private val q = "ha.q.ch01.003"

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(name)
    }

    @After fun tearDown() {
        db?.close()
        context.deleteDatabase(name)
    }

    @Test fun v5ToV6PreservesAllUserHistoryAndBackfillsOnce() = runBlocking {
        // Build the exact v5 table layout from the current schema by removing
        // only the v6 addition before reopening. This retains populated v5 rows.
        val initial = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
            .bufferedReader().use { it.readText() }
        assertTrue(ContentImporter(initial, initial.contentDao()).import(raw) is ContentImportResult.Imported)
        initial.learningProgressDao().upsertKnowledgeProgress(UserKnowledgeProgressEntity(
            kp, "COMPLETED", 1_000L, 2_000L, 2_000L, "v5", null, null, 2_000L,
        ))
        initial.learningProgressDao().upsertCardProgress(UserCardProgressEntity(
            "ha.ch01.s01.kp02.card01", kp, 1, 2_000L, 2_000L,
        ))
        initial.learningProgressDao().insertSession(StudySessionEntity(
            "study-v5", kp, null, 1_000L, null, 2_000L, 1_000L, 1_000L, 2_000L,
        ))
        initial.practiceDao().insertSession(PracticeSessionEntity(
            "practice-v5", "CHECKPOINT", kp, null, "v5", StringListCodec.encode(listOf(q)),
            1, "COMPLETED", 1_000L, 2_000L, 2_000L, null,
        ))
        initial.practiceDao().insertAnswer(UserAnswerEntity(
            "answer-v5", "practice-v5", q, kp, 1, "v5",
            StringListCodec.encode(listOf("d")), StringListCodec.encode(listOf("d")), true, 2_000L,
        ))
        initial.reviewDao().upsertSchedule(ReviewScheduleEntity(
            "review:$kp:$q", kp, q, "ACTIVE", 2, 9_000L, 2_000L, 3_000L,
            null, 2, "answer-v5", 3_000L,
        ))
        initial.close()

        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { sqlite ->
            sqlite.execSQL("DROP TABLE user_mastery")
            sqlite.version = 5
        }
        rewindF0AColumns(context, name)
        val upgraded = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11).build()
        db = upgraded
        assertEquals("COMPLETED", upgraded.learningProgressDao().findKnowledgeProgress(kp)?.status)
        assertEquals(1, upgraded.learningProgressDao().findCardProgressForKnowledgePoint(kp).size)
        assertEquals(1, upgraded.learningProgressDao().findAllSessions().size)
        assertEquals("COMPLETED", upgraded.practiceDao().findSession("practice-v5")?.status)
        assertEquals(true, upgraded.practiceDao().findAnswersForSession("practice-v5").single().isCorrect)
        assertEquals(2, upgraded.reviewDao().findSchedule("review:$kp:$q")?.stage)
        assertEquals(2, upgraded.masteryDao().find(kp)?.algorithmVersion)
        val fkCount = upgraded.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA foreign_key_list(`user_mastery`)") { statement ->
                var count = 0
                while (statement.step()) count++
                count
            }
        }
        assertEquals(0, fkCount)
        val clock = object : TimeProvider { override fun nowMillis() = 10_000L }
        val updater = MasteryUpdater(upgraded.contentDao(), upgraded.learningProgressDao(), upgraded.practiceDao(), upgraded.reviewDao(), upgraded.masteryDao())
        val repository = MasteryRepositoryImpl(upgraded, upgraded.contentDao(), upgraded.masteryDao(), updater, clock)
        repository.ensureMissingForCourse("hello-agents.zh-cn")
        val mastery = repository.getKnowledgePointMastery(kp)
        assertNotNull(mastery)
        assertEquals(80, mastery?.score)
        assertEquals(2, mastery?.algorithmVersion)
        repository.ensureMissingForCourse("hello-agents.zh-cn")
        assertEquals(mastery, repository.getKnowledgePointMastery(kp))

        // ---- P4-01: v6 -> v7 (chapter test tables), ALL v6 rows preserved ----
        val upgradedDb = upgraded
        upgradedDb.close()
        val v7 = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .build()
        db = v7
        assertEquals("COMPLETED", v7.learningProgressDao().findKnowledgeProgress(kp)?.status)
        assertEquals(1, v7.learningProgressDao().findCardProgressForKnowledgePoint(kp).size)
        assertEquals(1, v7.learningProgressDao().findAllSessions().size)
        assertEquals("COMPLETED", v7.practiceDao().findSession("practice-v5")?.status)
        assertEquals(true, v7.practiceDao().findAnswersForSession("practice-v5").single().isCorrect)
        assertEquals(2, v7.reviewDao().findSchedule("review:$kp:$q")?.stage)
        assertNotNull(v7.masteryDao().find(kp))
        assertEquals(80, v7.masteryDao().find(kp)?.score)
        val tables = v7.useReaderConnection { connection ->
            connection.usePrepared("SELECT name FROM sqlite_master WHERE type = 'table'") { statement ->
                val names = mutableListOf<String>()
                while (statement.step()) names += statement.getText(0)
                names
            }
        }
        listOf("chapter_test_question", "chapter_test_attempt", "chapter_test_answer").forEach { table ->
            assertTrue("missing v7 table: $table", tables.contains(table))
        }
        listOf("chapter_test_attempt", "chapter_test_answer").forEach { table ->
            val fks = v7.useReaderConnection { connection ->
                connection.usePrepared("PRAGMA foreign_key_list(`$table`)") { statement ->
                    var count = 0
                    while (statement.step()) count++
                    count
                }
            }
            assertEquals("$table must have no FK to content tables", 0, fks)
        }
        assertEquals(11, v7.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA user_version") { statement ->
                statement.step()
                statement.getLong(0).toInt()
            }
        })
    }
}
