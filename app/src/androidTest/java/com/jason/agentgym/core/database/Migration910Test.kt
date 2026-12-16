package com.jason.agentgym.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.domain.model.QuestionSnapshotCodec
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration910Test {
    private val context: android.content.Context = ApplicationProvider.getApplicationContext()
    private val name="migration_910.db"
    @Test fun G_realV9UpgradeRetainsUserFactsAndReconstructsOnlyProvableAnswers() = runBlocking {
        context.deleteDatabase(name)
        val path=context.getDatabasePath(name);path.parentFile?.mkdirs()
        SQLiteDatabase.openDatabase(path.path,null,SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY).use { old ->
            V9SchemaFixture.CREATE_SQL.forEach { old.execSQL(it) }
            V8SchemaFixture.INSERT_SQL.forEach { old.execSQL(it) }
            old.execSQL("INSERT INTO user_block_note VALUES ('note','fixture-kp','Fixture','fixture-card','fixture-block','paragraph','frozen text','my note','1.1',1000,2000)")
            old.execSQL("INSERT INTO user_block_highlight VALUES ('highlight','fixture-kp','Fixture','fixture-card','fixture-block','paragraph','frozen text','1.1',1000,2000)")
            old.execSQL("INSERT INTO user_answer VALUES ('missing-answer','fixture-practice','missing-question','fixture-kp',1,'lost-version','[\"x\"]','[\"y\"]',0,2500)")
            old.execSQL("UPDATE question SET type='single_choice', difficulty='easy', reviewStatus='reviewed'")
            old.version=9
            assertEquals(9,old.version)
            old.rawQuery("PRAGMA table_info(user_answer)",null).use { c -> val names=mutableListOf<String>();while(c.moveToNext()) names+=c.getString(1);assertFalse("questionSnapshotJson" in names) }
        }
        val db=Room.databaseBuilder(context,AppDatabase::class.java,name).addMigrations(MIGRATION_9_10, MIGRATION_10_11).build()
        try {
            assertEquals(11,db.useReaderConnection { c -> c.usePrepared("PRAGMA user_version") { it.step();it.getLong(0).toInt() } })
            val answer=db.practiceDao().findAnswer("fixture-practice","fixture-question")!!
            assertEquals("fixture-answer",answer.id);assertTrue(answer.isCorrect);assertEquals("fixture-question",answer.assessmentKey)
            assertEquals("RECONSTRUCTED_LEGACY",answer.snapshotProvenance)
            val snapshot=QuestionSnapshotCodec.decode(answer.questionSnapshotJson)!!
            assertEquals("fixture-question",snapshot.question.questionId);assertEquals(listOf("fixture-option-a"),snapshot.selectedOptionIds)
            val unknown=db.practiceDao().findAnswer("fixture-practice","missing-question")!!
            assertEquals("UNAVAILABLE",unknown.snapshotProvenance);assertNull(unknown.questionSnapshotJson);assertFalse(unknown.isCorrect)
            val schedule=db.reviewDao().findSchedule("fixture-review")!!
            assertEquals(2,schedule.stage);assertEquals(2,schedule.reviewCount);assertEquals("fixture-question",schedule.assessmentKey)
            assertEquals(2,db.masteryDao().find("fixture-kp")?.algorithmVersion);assertEquals(1,db.masteryDao().find("fixture-kp")?.questionCountAtCalculation)
            assertEquals(80,db.masteryDao().find("fixture-kp")?.score)
            assertEquals("COMPLETED",db.learningProgressDao().findKnowledgeProgress("fixture-kp")?.status)
            db.useReaderConnection { c -> for(table in listOf("practice_session","user_knowledge_progress","user_card_progress","study_session","chapter_test_attempt","chapter_test_answer","user_block_note","user_block_highlight")) c.usePrepared("SELECT COUNT(*) FROM $table") { st ->st.step();assertEquals("preserve $table",1L,st.getLong(0)) } }
        } finally { db.close() }
        val reopened=Room.databaseBuilder(context,AppDatabase::class.java,name).build()
        try { assertEquals("RECONSTRUCTED_LEGACY",reopened.practiceDao().findAnswer("fixture-practice","fixture-question")?.snapshotProvenance) } finally { reopened.close();context.deleteDatabase(name) }
    }
}
