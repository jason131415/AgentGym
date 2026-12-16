package com.jason.agentgym.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase

/** Remove only F0A columns from tests seeded with current entities before rewinding old user_version. */
fun rewindF0AColumns(context: Context, name: String) {
    SQLiteDatabase.openDatabase(context.getDatabasePath(name).path,null,SQLiteDatabase.OPEN_READWRITE).use { db ->
        db.execSQL("PRAGMA foreign_keys=OFF")
        for(table in listOf("content_package", "question", "user_answer", "review_schedule", "practice_session")) {
            val columns=mutableListOf<String>()
            db.rawQuery("PRAGMA table_info(`$table`)",null).use { c -> while(c.moveToNext()) columns+=c.getString(1) }
            if(columns.none { it in listOf("lastBundledPayloadSha256", "assessmentKey","questionSnapshotJson","snapshotProvenance","questionSnapshotsJson") }) continue
            val sql=V9SchemaFixture.CREATE_SQL.first { it.startsWith("CREATE TABLE IF NOT EXISTS `$table`") }
            db.execSQL(sql.replace("`$table`", "`${table}_old_fixture`"))
            val names=mutableListOf<String>()
            db.rawQuery("PRAGMA table_info(`${table}_old_fixture`)",null).use { c -> while(c.moveToNext()) names+=c.getString(1) }
            val shared=names.filter { it in columns }.joinToString(",") { "`$it`" }
            db.execSQL("INSERT INTO `${table}_old_fixture` ($shared) SELECT $shared FROM `$table`")
            db.execSQL("DROP TABLE `$table`")
            db.execSQL("ALTER TABLE `${table}_old_fixture` RENAME TO `$table`")
            V9SchemaFixture.CREATE_SQL.filter { it.startsWith("CREATE ") && !it.startsWith("CREATE TABLE") && it.contains("ON `$table`") }.forEach { db.execSQL(it) }
        }
        db.execSQL("DROP TABLE IF EXISTS question_lineage")
        // AG-BEG-02: strip the v11-only misconception column from question_option
        // so pre-v11 migration chains never ALTER-add a duplicate column.
        val optionColumns = mutableListOf<String>()
        db.rawQuery("PRAGMA table_info(`question_option`)", null).use { c -> while (c.moveToNext()) optionColumns += c.getString(1) }
        if ("misconception" in optionColumns) {
            val v9Sql = V9SchemaFixture.CREATE_SQL.first { it.startsWith("CREATE TABLE IF NOT EXISTS `question_option`") }
            db.execSQL(v9Sql.replace("`question_option`", "`question_option_v10`"))
            db.execSQL("INSERT INTO `question_option_v10` (`questionId`, `optionId`, `orderIndex`, `text`, `isCorrect`) SELECT `questionId`, `optionId`, `orderIndex`, `text`, `isCorrect` FROM `question_option`")
            db.execSQL("DROP TABLE `question_option`")
            db.execSQL("ALTER TABLE `question_option_v10` RENAME TO `question_option`")
        }
    }
}
