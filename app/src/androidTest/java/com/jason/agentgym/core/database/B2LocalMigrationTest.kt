package com.jason.agentgym.core.database

import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** LOCAL-VALIDATION-01: synthetic DB9 only. Never opens agentgym.db. */
@RunWith(AndroidJUnit4::class)
class B2LocalMigrationTest {
    private val context: android.content.Context = ApplicationProvider.getApplicationContext()
    private val name = "b2_synthetic_migration_910.db"
    private val facts = listOf("user_knowledge_progress", "user_card_progress", "study_session",
        "practice_session", "user_answer", "review_schedule", "chapter_test_attempt",
        "chapter_test_answer", "user_knowledge_favorite", "user_block_note", "user_block_highlight")
    private fun raw() = SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE)
    private fun rows(db: SQLiteDatabase, sql: String): List<List<String?>> = db.rawQuery(sql, null).use { c ->
        buildList { while (c.moveToNext()) add((0 until c.columnCount).map { if(c.isNull(it)) null else c.getString(it) }) }
    }
    private fun dump(db: SQLiteDatabase, table: String, columns: List<String>? = null) =
        rows(db, "SELECT ${columns?.joinToString(",") { "`$it`" } ?: "*"} FROM `$table` ORDER BY 1")
    private fun columns(db: SQLiteDatabase, table: String) = rows(db,"PRAGMA table_info(`$table`)").map { it[1]!! }
    private fun seed() {
        context.deleteDatabase(name)
        context.getDatabasePath(name).parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            V9SchemaFixture.CREATE_SQL.forEach(db::execSQL)
            V8SchemaFixture.INSERT_SQL.forEach(db::execSQL)
            db.execSQL("UPDATE question SET type='single_choice', difficulty='easy', reviewStatus='reviewed'")
            db.execSQL("INSERT INTO user_card_progress VALUES ('b2-card-same-kp','fixture-kp',7,NULL,1234567890123)")
            db.execSQL("INSERT INTO user_card_progress VALUES ('b2-card-other-kp','retired-kp',9,1234567890001,1234567890002)")
            db.execSQL("INSERT INTO user_knowledge_favorite VALUES ('fixture-kp','Fixture','Section','Chapter','1.1',1000,2000)")
            db.execSQL("INSERT INTO user_block_note VALUES ('b2-note','fixture-kp','fixture-card','Fixture','Card','paragraph','frozen text','my note','1.1',1000,2000)")
            db.execSQL("INSERT INTO user_block_highlight VALUES ('b2-highlight','fixture-kp','fixture-card','Fixture','Card','paragraph','frozen text','1.1',1000,2000)")
            db.version=9
            assertEquals(listOf(listOf("ok")),rows(db,"PRAGMA integrity_check"))
            assertTrue(rows(db,"PRAGMA foreign_key_check").isEmpty())
        }
    }
    @Test fun nonzeroCardsAndRelatedFactsSurviveRealRoomMigrationAndReopen() = runBlocking<Unit> {
        seed()
        val cols=raw().use { db -> facts.associateWith { columns(db,it) } }
        val before=raw().use { db -> facts.associateWith { dump(db,it,cols[it]) } }
        assertEquals(3,before.getValue("user_card_progress").size)
        val db=Room.databaseBuilder(context,AppDatabase::class.java,name).addMigrations(MIGRATION_9_10, MIGRATION_10_11).build()
        try { assertEquals(11L,db.useReaderConnection { c -> c.usePrepared("PRAGMA user_version") { it.step();it.getLong(0) } }) }
        finally { db.close() }
        raw().use { check ->
            for(t in facts) assertEquals("original fields $t",before[t],dump(check,t,cols[t]))
            assertEquals(listOf(listOf("ok")),rows(check,"PRAGMA integrity_check"))
            assertTrue(rows(check,"PRAGMA foreign_key_check").isEmpty())
            assertEquals(listOf("cardId","knowledgePointId","lastBlockIndex","completedAt","updatedAt"),columns(check,"user_card_progress"))
            assertEquals("1",rows(check,"PRAGMA table_info(user_card_progress)").first()[5])
            Log.i("B2_PR04","SYNTHETIC_FIXTURE cards="+dump(check,"user_card_progress")+"; facts="+facts.associateWith { dump(check,it,cols[it]) })
        }
        val reopened=Room.databaseBuilder(context,AppDatabase::class.java,name).build()
        try { assertEquals(3L,reopened.useReaderConnection { c -> c.usePrepared("SELECT COUNT(*) FROM user_card_progress") { it.step();it.getLong(0) } }) }
        finally { reopened.close() }
        raw().use { check -> for(t in facts) assertEquals("reopen $t",before[t],dump(check,t,cols[t])) }
        Log.i("B2_PR04","PASS real Room9->10; 3 card PK/five-field equality; 11 original user fact tables; reopen; integrity/FK")
    }
    @Test fun roomRollsBackAllMigrationWritesWhenRealSqlFails() = runBlocking<Unit> {
        seed()
        // The real migration reaches this late INSERT only after its ALTER/UPDATE/lineage writes.
        // SQLite raises inside the production MIGRATION_9_10, which Room must roll back.
        raw().use { it.execSQL("CREATE TRIGGER b2_controlled_failure BEFORE INSERT ON user_mastery BEGIN SELECT RAISE(ABORT, 'B2_CONTROLLED_FAILURE_IN_REAL_MIGRATION'); END") }
        val tables=raw().use { rows(it,"SELECT name FROM sqlite_master WHERE type='table' ORDER BY name").map { r -> r[0]!! } }
        val before=raw().use { db -> tables.associateWith { dump(db,it) } }
        val schema=raw().use { rows(it,"SELECT type,name,tbl_name,sql FROM sqlite_master ORDER BY type,name") }
        val db=Room.databaseBuilder(context,AppDatabase::class.java,name).addMigrations(MIGRATION_9_10, MIGRATION_10_11).build()
        var thrown: Throwable?=null
        try { db.useReaderConnection { c -> c.usePrepared("PRAGMA user_version") { it.step() } } }
        catch(t:Throwable) { thrown=t;Log.i("B2_PR04","EXPECTED controlled failure",t) }
        finally { db.close() }
        assertNotNull(thrown)
        assertTrue(generateSequence(thrown) { it.cause }.any { it.message?.contains("B2_CONTROLLED_FAILURE_IN_REAL_MIGRATION")==true })
        raw().use { check ->
            assertEquals(9,check.version)
            assertEquals(schema,rows(check,"SELECT type,name,tbl_name,sql FROM sqlite_master ORDER BY type,name"))
            for(t in tables) assertEquals("rollback all $t",before[t],dump(check,t))
            assertEquals(listOf(listOf("ok")),rows(check,"PRAGMA integrity_check"))
            assertTrue(rows(check,"PRAGMA foreign_key_check").isEmpty())
            check.execSQL("DROP TRIGGER b2_controlled_failure")
        }
        val retry=Room.databaseBuilder(context,AppDatabase::class.java,name).addMigrations(MIGRATION_9_10, MIGRATION_10_11).build()
        try { assertEquals(11L,retry.useReaderConnection { c -> c.usePrepared("PRAGMA user_version") { it.step();it.getLong(0) } }) }
        finally { retry.close() }
        Log.i("B2_PR04","PASS Room transaction rollback: DB9 version/schema/all tables unchanged; ordinary reopen/migration succeeds")
    }
}
