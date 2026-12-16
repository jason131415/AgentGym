package com.jason.agentgym.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.data.content.util.StringListCodec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration78Test {
    private val context: android.content.Context = ApplicationProvider.getApplicationContext()
    private val name = "migration_78.db"

    private fun upgrade(): AppDatabase {
        context.deleteDatabase(name)
        // Seed through Room, then reconstruct the exact v7 practice_session table
        // and set user_version=7 before opening the v8 database under test.
        val original = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        runBlocking {
            original.practiceDao().insertSession(PracticeSessionEntity(
                "checkpoint", "CHECKPOINT", "kp-a", "card-a", "v7", "[\"q-a\"]",
                1, "COMPLETED", 10, 20, 21, null,
            ))
            original.practiceDao().insertSession(PracticeSessionEntity(
                "review", "REVIEW", "kp-b", null, "v7", "[\"q-b\"]",
                0, "IN_PROGRESS", 30, null, 31, "review:kp-b:q-b",
            ))
            original.practiceDao().insertAnswer(UserAnswerEntity(
                "answer", "checkpoint", "q-a", "kp-a", 1, "v7",
                StringListCodec.encode(listOf("a")), StringListCodec.encode(listOf("b")), false, 20,
            ))
            original.reviewDao().upsertSchedule(ReviewScheduleEntity(
                "review:kp-b:q-b", "kp-b", "q-b", "ACTIVE", 0, 86_400_000,
                30, null, null, 0, null, 31,
            ))
            original.masteryDao().upsert(UserMasteryEntity(
                "kp-a", 50, 50, 50, 50, 1, 1, "v7", 20, 21,
            ))
            original.learningProgressDao().upsertKnowledgeProgress(UserKnowledgeProgressEntity(
                "kp-a", "COMPLETED", 1, 2, 3, "v7", "card-a", 1, 4,
            ))
            original.learningProgressDao().upsertCardProgress(UserCardProgressEntity(
                "card-a", "kp-a", 1, 3, 4,
            ))
            original.learningProgressDao().insertSession(StudySessionEntity(
                "study", "kp-a", "card-a", 1, null, 4, 3, 1, 4,
            ))
            original.chapterTestDao().insertAttempt(ChapterTestAttemptEntity(
                "attempt", "chapter-a", "Chapter A", "v7", "[\"q-c\"]", "[]",
                1, "COMPLETED", 1, 0, 0, false, 10, 20, 21,
            ))
            original.chapterTestDao().insertAnswer(ChapterTestAnswerEntity(
                "chapter-answer", "attempt", "q-c", "[\"kp-a\"]", "[\"a\"]", "[\"b\"]", false, 20,
            ))
        }
        original.close()
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("""CREATE TABLE practice_session_v7 (
                id TEXT NOT NULL PRIMARY KEY, mode TEXT NOT NULL, knowledgePointId TEXT NOT NULL,
                cardId TEXT, contentVersion TEXT NOT NULL, questionIdsJson TEXT NOT NULL,
                currentQuestionIndex INTEGER NOT NULL, status TEXT NOT NULL, startedAt INTEGER NOT NULL,
                completedAt INTEGER, updatedAt INTEGER NOT NULL, reviewScheduleId TEXT)""")
            db.execSQL("""INSERT INTO practice_session_v7 SELECT id, mode, knowledgePointId,
                cardId, contentVersion, questionIdsJson, currentQuestionIndex, status,
                startedAt, completedAt, updatedAt, reviewScheduleId FROM practice_session""")
            db.execSQL("DROP TABLE practice_session")
            db.execSQL("ALTER TABLE practice_session_v7 RENAME TO practice_session")
            db.execSQL("CREATE INDEX idx_practice_session_kp ON practice_session (knowledgePointId)")
            db.version = 7
        }
        rewindF0AColumns(context, name)
        return Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11).build()
    }

    @Test fun migrate7To8PreservesExistingCheckpointAndReviewSessions() = runBlocking {
        val db = upgrade()
        try {
            val checkpoint = db.practiceDao().findSession("checkpoint")!!
            val review = db.practiceDao().findSession("review")!!
            assertEquals("KNOWLEDGE_POINT", checkpoint.sessionKind)
            assertEquals("REVIEW", review.sessionKind)
            assertEquals("[]", checkpoint.questionKnowledgePointIdsJson)
            assertEquals("[]", review.questionKnowledgePointIdsJson)
            assertEquals("kp-a", checkpoint.knowledgePointId)
            assertEquals("card-a", checkpoint.cardId)
            assertEquals("[\"q-a\"]", checkpoint.questionIdsJson)
            assertEquals(1, checkpoint.currentQuestionIndex)
            assertEquals("COMPLETED", checkpoint.status)
            assertEquals(10, checkpoint.startedAt)
            assertEquals(20L, checkpoint.completedAt)
            assertEquals(21, checkpoint.updatedAt)
            assertEquals("kp-b", review.knowledgePointId)
            assertEquals("REVIEW", review.mode)
            assertEquals("v7", review.contentVersion)
            assertEquals("[\"q-b\"]", review.questionIdsJson)
            assertEquals(0, review.currentQuestionIndex)
            assertEquals("IN_PROGRESS", review.status)
            assertEquals(30, review.startedAt)
            assertEquals(null, review.completedAt)
            assertEquals(31, review.updatedAt)
            assertEquals("review:kp-b:q-b", review.reviewScheduleId)
            assertNotNull(db.practiceDao().findAnswer("checkpoint", "q-a"))
            assertNotNull(db.reviewDao().findScheduleByKey("kp-b", "q-b"))
            assertNotNull(db.masteryDao().find("kp-a"))
            assertEquals("COMPLETED", db.learningProgressDao().findKnowledgeProgress("kp-a")?.status)
            assertEquals("card-a", db.learningProgressDao().findCardProgress("card-a")?.cardId)
            assertEquals(3L, db.learningProgressDao().findSession("study")?.durationMillis)
            assertEquals("Chapter A", db.chapterTestDao().findAttempt("attempt")?.chapterTitleSnapshot)
            assertEquals("chapter-answer", db.chapterTestDao().findAnswer("attempt", "q-c")?.id)
        } finally { db.close(); context.deleteDatabase(name) }
    }

    @Test fun migration7To8CreatesExpectedNullableAndMetadataSchema() = runBlocking {
        val db = upgrade()
        db.practiceDao().findSession("checkpoint")
        db.close()
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
            val nullable = mutableMapOf<String, Int>()
            sqlite.rawQuery("PRAGMA table_info(practice_session)", null).use { cursor ->
                while (cursor.moveToNext()) nullable[cursor.getString(1)] = cursor.getInt(3)
            }
            assertEquals(0, nullable["knowledgePointId"])
            assertEquals(1, nullable["sessionKind"])
            assertEquals(1, nullable["questionKnowledgePointIdsJson"])
            sqlite.rawQuery("PRAGMA index_list(practice_session)", null).use { cursor ->
                val names = mutableListOf<String>()
                while (cursor.moveToNext()) names += cursor.getString(1)
                assertTrue(names.contains("idx_practice_session_kp"))
            }
        }
        context.deleteDatabase(name)
        Unit
    }
}
