package com.jason.agentgym.core.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.domain.model.*
import com.jason.agentgym.domain.mastery.*

/** Explicit, non-destructive migration. Every historical verdict is preserved verbatim. */
val MIGRATION_9_10: Migration = Migration(9, 10) { db ->
    db.execSQL("ALTER TABLE content_package ADD COLUMN lastBundledPayloadSha256 TEXT")
    db.execSQL("ALTER TABLE question ADD COLUMN assessmentKey TEXT NOT NULL DEFAULT ''")
    db.execSQL("UPDATE question SET assessmentKey = id")
    db.execSQL("CREATE TABLE question_lineage (questionId TEXT NOT NULL PRIMARY KEY, assessmentKey TEXT NOT NULL, knowledgePointIdsJson TEXT NOT NULL)")
    db.execSQL("ALTER TABLE user_answer ADD COLUMN assessmentKey TEXT NOT NULL DEFAULT ''")
    db.execSQL("ALTER TABLE user_answer ADD COLUMN questionSnapshotJson TEXT")
    db.execSQL("ALTER TABLE user_answer ADD COLUMN snapshotProvenance TEXT NOT NULL DEFAULT 'UNAVAILABLE'")
    db.execSQL("ALTER TABLE practice_session ADD COLUMN questionSnapshotsJson TEXT NOT NULL DEFAULT '[]'")
    db.execSQL("ALTER TABLE review_schedule ADD COLUMN assessmentKey TEXT NOT NULL DEFAULT ''")
    val usedKeys = db.rows("SELECT assessmentKey FROM question").map { it.text("assessmentKey") }.toMutableSet()
    val unknownIds = (db.rows("SELECT questionId FROM user_answer").map { it.text("questionId") } + db.rows("SELECT questionId FROM review_schedule").map { it.text("questionId") }).distinct().sorted().filter { it !in usedKeys }
    val fallback = unknownIds.associateWith { id ->
        var key = "legacy-unmapped:$id"
        while (key in usedKeys) key += ":unmapped"
        usedKeys += key
        key
    }
    db.execSQL("UPDATE user_answer SET assessmentKey = COALESCE((SELECT assessmentKey FROM question WHERE id = questionId), questionId)")
    db.execSQL("UPDATE review_schedule SET assessmentKey = COALESCE((SELECT assessmentKey FROM question WHERE id = questionId), questionId)")
    fallback.forEach { (id,key) ->
        db.write("UPDATE user_answer SET assessmentKey=? WHERE questionId=?", key,id)
        db.write("UPDATE review_schedule SET assessmentKey=? WHERE questionId=?", key,id)
    }
    // Audit before changing uniqueness. A collision aborts and Room rolls back; user rows remain intact.
    check(db.rows("SELECT knowledgePointId, assessmentKey FROM review_schedule GROUP BY knowledgePointId,assessmentKey HAVING COUNT(*)>1").isEmpty()) { "Duplicate review lineage keys in v9 migration" }
    db.execSQL("DROP INDEX index_review_schedule_kp_question")
    db.execSQL("CREATE UNIQUE INDEX index_review_schedule_kp_lineage ON review_schedule (knowledgePointId, assessmentKey)")
    val questions = db.rows("SELECT * FROM question").associate { row ->
        val id = row.text("id")
        val owners = db.rows("SELECT knowledgePointId FROM question_knowledge_point WHERE questionId = ? ORDER BY knowledgePointId", id).map { it.text("knowledgePointId") }
        db.write("INSERT INTO question_lineage VALUES (?, ?, ?)", id, row.text("assessmentKey"), StringListCodec.encode(owners))
        val options = db.rows("SELECT * FROM question_option WHERE questionId = ? ORDER BY orderIndex", id).map { QuestionOption(it.text("optionId"), it.long("orderIndex").toInt(), it.text("text"), it.long("isCorrect") == 1L) }
        val refs = db.rows("SELECT * FROM source_ref WHERE ownerId = ? AND ownerType = 'question' ORDER BY orderIndex", id).map {
            QuestionSourceRef(it.text("repository"), it.text("path"), StringListCodec.decode(it["headingPathJson"]), it["lineStart"]?.toInt(), it["lineEnd"]?.toInt(), it["url"], it["attribution"], it["license"])
        }
        id to PracticeQuestion(id, owners, QuestionType.fromStorage(row.text("type")), QuestionDifficulty.fromStorage(row["difficulty"]), row["scenarioContext"], row.text("stem"), options, row.text("explanation"), refs, row["shuffleOptions"] == "1", row["estimatedSeconds"]?.toInt(), row["version"]?.toInt(), row.text("assessmentKey"))
    }
    unknownIds.forEach { id ->
        val owners = (db.rows("SELECT knowledgePointId FROM user_answer WHERE questionId=?", id) + db.rows("SELECT knowledgePointId FROM review_schedule WHERE questionId=?", id)).map { it.text("knowledgePointId") }.distinct().sorted()
        db.write("INSERT INTO question_lineage VALUES (?, ?, ?)", id, requireNotNull(fallback[id]), StringListCodec.encode(owners))
    }
    fun version(kp: String): String? = db.rows("SELECT cp.contentVersion FROM knowledge_point kp JOIN section s ON s.id=kp.sectionId JOIN chapter ch ON ch.id=s.chapterId JOIN course c ON c.id=ch.courseId JOIN content_package cp ON cp.packageId=c.packageId WHERE kp.id=?", kp).firstOrNull()?.get("contentVersion")
    db.rows("SELECT * FROM user_answer").forEach { answer ->
        val question = questions[answer.text("questionId")]
        // Full reconstruction is defensible only with matching non-null question and content versions,
        // matching correct IDs, and selected IDs valid under that definition. Otherwise retain unavailable.
        val selected = StringListCodec.decode(answer["selectedOptionIdsJson"])
        val correct = StringListCodec.decode(answer["correctOptionIdsJson"])
        if (question != null && question.version != null && question.version == answer["questionVersion"]?.toInt() &&
            version(answer.text("knowledgePointId")) == answer["contentVersion"] && correct.toSet() == question.correctOptionIds && selected.all { it in question.optionIds } && PracticeJudger.selectionError(question.type, selected.toSet()) == null) {
            val frozen = QuestionSnapshotCodec.freeze(question, answer.text("sessionId"), answer.text("contentVersion"))
                .copy(selectedOptionIds = selected, correctOptionIds = correct, provenance = "RECONSTRUCTED_LEGACY")
            db.write("UPDATE user_answer SET questionSnapshotJson=?, snapshotProvenance='RECONSTRUCTED_LEGACY' WHERE id=?", QuestionSnapshotCodec.encode(frozen), answer.text("id"))
        }
    }
    db.rows("SELECT * FROM practice_session").forEach { session ->
        val ids = StringListCodec.decode(session["questionIdsJson"])
        val owners = StringListCodec.decode(session["questionKnowledgePointIdsJson"])
        val snapshots = ids.mapIndexedNotNull { index, id ->
            val question = questions[id]
            val kp = owners.getOrNull(index) ?: session["knowledgePointId"]
            if (question != null && kp != null && question.version != null && version(kp) == session["contentVersion"]) {
                QuestionSnapshotCodec.freeze(question, session.text("id"), session.text("contentVersion")).copy(provenance = "RECONSTRUCTED_LEGACY")
            } else null
        }
        db.write("UPDATE practice_session SET questionSnapshotsJson=? WHERE id=?", QuestionSnapshotCodec.encodeList(snapshots), session.text("id"))
    }
    // Replace only derived mastery snapshots, including retired KP snapshots with a zero active denominator.
    val kpIds = (db.rows("SELECT id FROM knowledge_point").map { it.text("id") } + db.rows("SELECT knowledgePointId FROM user_mastery").map { it.text("knowledgePointId") }).distinct()
    kpIds.forEach { kp ->
        val active = db.rows("SELECT DISTINCT q.id, q.assessmentKey FROM question q JOIN card_checkpoint_question cq ON cq.questionId=q.id JOIN learning_card lc ON lc.id=cq.cardId WHERE lc.knowledgePointId=? AND q.reviewStatus='reviewed'", kp)
        val answers = db.rows("SELECT ua.*, ps.mode FROM user_answer ua JOIN practice_session ps ON ps.id=ua.sessionId WHERE ua.knowledgePointId=?", kp)
        val schedules = db.rows("SELECT * FROM review_schedule WHERE knowledgePointId=?", kp).associateBy { it.text("assessmentKey") }
        val reading = db.rows("SELECT * FROM user_knowledge_progress WHERE knowledgePointId=?", kp).firstOrNull()
        val evidence = active.map { q ->
            val key = q.text("assessmentKey")
            QuestionEvidence(q.text("id"), answers.filter { it.text("assessmentKey") == key }.map { AnswerEvidence(it.text("questionId"), it.text("id"), it.text("mode"), it.long("isCorrect")==1L, it.long("answeredAt"), key) }, schedules[key]?.let { ScheduleEvidence(it.text("status"), it.long("stage").toInt(), it.long("updatedAt")) }, key)
        }
        val result = MasteryCalculator.calculate(MasteryEvidence(reading?.get("status"), evidence))
        val activeKeys = active.map { it.text("assessmentKey") }.toSet()
        val last = (answers.filter { it.text("assessmentKey") in activeKeys }.map { it.long("answeredAt") } + schedules.filterKeys { it in activeKeys }.values.map { it.long("updatedAt") } + listOfNotNull(reading?.get("completedAt")?.toLong(), reading?.get("firstStartedAt")?.toLong())).maxOrNull()
        val now = System.currentTimeMillis()
        db.prepare("INSERT OR REPLACE INTO user_mastery VALUES (?, ?, ?, ?, ?, ?, 2, ?, ?, ?)").use { st ->
            st.bindText(1,kp); st.bindLong(2,result.score.toLong()); st.bindLong(3,result.readingScore.toLong()); st.bindLong(4,result.assessmentScore.toLong()); st.bindLong(5,result.retentionScore.toLong()); st.bindLong(6,result.questionCount.toLong())
            version(kp)?.let { st.bindText(7,it) } ?: st.bindNull(7)
            last?.let { st.bindLong(8,it) } ?: st.bindNull(8); st.bindLong(9,now);st.step()
        }
    }
}

private fun SQLiteConnection.rows(sql: String, vararg args: String): List<Map<String,String?>> = prepare(sql).use { st ->
    args.forEachIndexed { i, arg -> st.bindText(i+1,arg) }
    buildList { while(st.step()) add((0 until st.getColumnCount()).associate { index -> st.getColumnName(index) to if(st.isNull(index)) null else st.getText(index) }) }
}
private fun SQLiteConnection.write(sql: String, vararg args: String) { prepare(sql).use { st -> args.forEachIndexed { i,arg -> st.bindText(i+1,arg) }; st.step() } }
private fun Map<String,String?>.text(key: String): String = requireNotNull(get(key))
private fun Map<String,String?>.long(key: String): Long = text(key).toLong()
