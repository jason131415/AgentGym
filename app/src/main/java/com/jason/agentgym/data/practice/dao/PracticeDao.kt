package com.jason.agentgym.data.practice.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.jason.agentgym.core.database.PracticeSessionEntity
import com.jason.agentgym.core.database.UserAnswerEntity
import kotlinx.coroutines.flow.Flow

/** Per-knowledge-point answer statistics projection (for the Practice tab). */
data class AnswerStatsRow(
    val knowledgePointId: String,
    val answeredCount: Int,
    val correctCount: Int,
)

/** One ordered answer-history row (first-answer record, AG-BEG-02). */
data class AnswerHistoryRow(
    val knowledgePointId: String,
    val isCorrect: Boolean,
    val createdAt: Long,
)

data class MasteryAnswerRow(
    val questionId: String,
    val sessionId: String,
    val mode: String,
    val isCorrect: Boolean,
    val answeredAt: Long,
    val answerId: String,
    val assessmentKey: String,
)

data class WrongPracticeAnswerRow(
    val answerId: String,
    val sessionId: String,
    val questionId: String,
    val knowledgePointId: String,
    val contentVersion: String,
    val answeredAt: Long,
    val mode: String,
    val sessionKind: String,
    val assessmentKey: String,
    val questionSnapshotJson: String?,
)

/**
 * Room3 DAO for the user-owned practice tables (P1-04).
 *
 * No foreign keys to content tables anywhere in this DAO: answer history is
 * protected from course content replacement by construction.
 *
 * Concurrency/duplicate guarantees:
 *  - [insertAnswer] uses ABORT conflict strategy — the unique
 *    (sessionId, questionId) index makes a second insert of the same question
 *    throw, and the repository maps that to [AlreadyAnswered].
 */
@Dao
interface PracticeDao {
    @Query(
        """
        SELECT ua.id AS answerId, ua.sessionId AS sessionId,
               ua.questionId AS questionId, ua.knowledgePointId AS knowledgePointId,
               ua.contentVersion AS contentVersion, ua.answeredAt AS answeredAt,
               ps.mode AS mode, ps.sessionKind AS sessionKind,
               ua.assessmentKey AS assessmentKey, ua.questionSnapshotJson AS questionSnapshotJson
        FROM user_answer AS ua
        INNER JOIN practice_session AS ps ON ps.id = ua.sessionId
        WHERE ua.isCorrect = 0 AND ps.mode IN ('CHECKPOINT', 'REVIEW')
        ORDER BY ua.answeredAt DESC, ua.id DESC
        """,
    )
    fun observeWrongAnswers(): Flow<List<WrongPracticeAnswerRow>>

    /** Historical verdicts; never join current question options to reinterpret them. */
    @Query(
        """
        SELECT ua.questionId AS questionId, ua.sessionId AS sessionId,
               ps.mode AS mode, ua.isCorrect AS isCorrect,
               ua.answeredAt AS answeredAt, ua.id AS answerId, ua.assessmentKey AS assessmentKey
        FROM user_answer AS ua
        INNER JOIN practice_session AS ps ON ps.id = ua.sessionId
        WHERE ua.knowledgePointId = :knowledgePointId
        ORDER BY ua.questionId, ua.answeredAt, ua.id
        """,
    )
    suspend fun masteryAnswersForKnowledgePoint(knowledgePointId: String): List<MasteryAnswerRow>


    // ---- practice_session ----

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(entity: PracticeSessionEntity)

    @Update
    suspend fun updateSession(entity: PracticeSessionEntity)

    @Query("SELECT * FROM practice_session WHERE id = :sessionId LIMIT 1")
    fun observeSession(sessionId: String): Flow<PracticeSessionEntity?>

    @Query("SELECT * FROM practice_session WHERE id = :sessionId LIMIT 1")
    suspend fun findSession(sessionId: String): PracticeSessionEntity?

    /** Only an IN_PROGRESS CHECKPOINT session may be resumed from Practice. */
    @Query(
        """
        SELECT * FROM practice_session
        WHERE knowledgePointId = :knowledgePointId AND mode = 'CHECKPOINT' AND status = 'IN_PROGRESS'
        ORDER BY startedAt DESC LIMIT 1
        """,
    )
    suspend fun findInProgressSession(knowledgePointId: String): PracticeSessionEntity?

    @Query("""
        SELECT * FROM practice_session
        WHERE sessionKind = 'RANDOM_COURSE' AND status = 'IN_PROGRESS'
        ORDER BY startedAt DESC, id DESC LIMIT 1
    """)
    suspend fun findInProgressRandomSession(): PracticeSessionEntity?

    @Query("SELECT * FROM practice_session WHERE sessionKind = 'RANDOM_COURSE' AND status = 'IN_PROGRESS'")
    suspend fun findAllInProgressRandomSessions(): List<PracticeSessionEntity>

    @Query("""
        SELECT * FROM practice_session
        WHERE sessionKind = 'RANDOM_COURSE' AND status = 'IN_PROGRESS'
        ORDER BY startedAt DESC, id DESC
    """)
    fun observeInProgressRandomSessions(): Flow<List<PracticeSessionEntity>>

    /**
     * P2-01: the IN_PROGRESS REVIEW session for one ReviewSchedule, if any.
     * Clicking the same review task again RESUMES the same session — a second
     * REVIEW session is never created for the same schedule (docs/review.md
     * §Review Session Resume).
     */
    @Query(
        """
        SELECT * FROM practice_session
        WHERE mode = 'REVIEW' AND reviewScheduleId = :reviewScheduleId AND status = 'IN_PROGRESS'
        ORDER BY startedAt DESC LIMIT 1
        """,
    )
    suspend fun findInProgressReviewSession(reviewScheduleId: String): PracticeSessionEntity?

    /**
     * All IN_PROGRESS REVIEW sessions for a set of schedules (Review tab:
     * the card shows 继续复习 instead of 开始复习 while one exists).
     */
    @Query(
        """
        SELECT * FROM practice_session
        WHERE mode = 'REVIEW' AND reviewScheduleId IN (:reviewScheduleIds) AND status = 'IN_PROGRESS'
        """,
    )
    fun observeInProgressReviewSessions(reviewScheduleIds: List<String>): Flow<List<PracticeSessionEntity>>

    @Query(
        """
        SELECT * FROM practice_session
        WHERE knowledgePointId IN (:knowledgePointIds) AND mode = 'CHECKPOINT' AND status = 'IN_PROGRESS'
        """,
    )
    fun observeInProgressSessions(knowledgePointIds: List<String>): Flow<List<PracticeSessionEntity>>

    @Query("SELECT * FROM practice_session WHERE knowledgePointId = :knowledgePointId ORDER BY startedAt DESC")
    fun observeSessionsForKnowledgePoint(knowledgePointId: String): Flow<List<PracticeSessionEntity>>

    // ---- user_answer ----

    /** ABORT: the unique (sessionId, questionId) index rejects double answers. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAnswer(entity: UserAnswerEntity)

    @Query("SELECT * FROM user_answer WHERE sessionId = :sessionId AND questionId = :questionId LIMIT 1")
    suspend fun findAnswer(sessionId: String, questionId: String): UserAnswerEntity?

    @Query("SELECT * FROM user_answer WHERE sessionId = :sessionId")
    suspend fun findAnswersForSession(sessionId: String): List<UserAnswerEntity>

    /**
     * Answered / correct counts per knowledge point (history for the Practice tab).
     *
     * P2-01 stats isolation: only `practice_session.mode = 'CHECKPOINT'` answers
     * count. REVIEW-mode answers are review history and must NEVER pollute the
     * 随堂练习正确率 (docs/review.md §Practice 统计隔离).
     */
    @Query(
        """
        SELECT ua.knowledgePointId AS knowledgePointId,
               COUNT(*) AS answeredCount,
               SUM(CASE WHEN ua.isCorrect = 1 THEN 1 ELSE 0 END) AS correctCount
        FROM user_answer AS ua
        INNER JOIN practice_session AS ps ON ps.id = ua.sessionId
        WHERE ua.knowledgePointId IN (:knowledgePointIds) AND ps.mode = 'CHECKPOINT'
        GROUP BY ua.knowledgePointId
        """,
    )
    fun observeAnswerStats(knowledgePointIds: List<String>): Flow<List<AnswerStatsRow>>

    /**
     * Ordered CHECKPOINT answer history for the first-answer record
     * (AG-BEG-02): ASC by createdAt so the FIRST row of each knowledge point
     * is the locked first answer and the LAST row is the latest result.
     */
    @Query(
        """
        SELECT ua.knowledgePointId AS knowledgePointId,
               ua.isCorrect AS isCorrect,
               ua.answeredAt AS createdAt
        FROM user_answer AS ua
        INNER JOIN practice_session AS ps ON ps.id = ua.sessionId
        WHERE ua.knowledgePointId IN (:knowledgePointIds) AND ps.mode = 'CHECKPOINT'
        ORDER BY ua.answeredAt ASC
        """,
    )
    fun observeCheckpointAnswerHistory(knowledgePointIds: List<String>): Flow<List<AnswerHistoryRow>>

    // ---- test / instrumentation cleanup (user tables only) ----

    @Query("DELETE FROM practice_session")
    suspend fun deleteAllPracticeSessions()

    @Query("DELETE FROM user_answer")
    suspend fun deleteAllUserAnswers()
}
