package com.jason.agentgym.data.chaptertest.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.jason.agentgym.core.database.ChapterEntity
import com.jason.agentgym.core.database.ChapterTestAnswerEntity
import com.jason.agentgym.core.database.ChapterTestAttemptEntity
import com.jason.agentgym.core.database.ChapterTestQuestionEntity
import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.core.database.QuestionKnowledgePointEntity
import com.jason.agentgym.core.database.QuestionOptionEntity
import com.jason.agentgym.core.database.SourceRefEntity
import kotlinx.coroutines.flow.Flow

/** Per-chapter attempt summary projection (Intro overview / history list). */
data class ChapterTestAttemptSummaryRow(
    val id: String,
    val chapterId: String,
    val contentVersion: String,
    val status: String,
    val currentQuestionIndex: Int,
    val totalQuestions: Int,
    val correctCount: Int,
    val scorePercent: Int?,
    val passed: Boolean?,
    val startedAt: Long,
    val completedAt: Long?,
)

/** Knowledge point id -> title projection (weak-KP relearn labels). */
data class KnowledgePointTitleRow(
    val id: String,
    val title: String,
)

data class WrongChapterTestAnswerRow(
    val answerId: String,
    val attemptId: String,
    val questionId: String,
    val relatedKnowledgePointIdsJson: String,
    val answeredAt: Long,
    val chapterId: String,
    val chapterTitleSnapshot: String,
    val contentVersion: String,
    val questionSnapshotsJson: String,
)

/**
 * Room3 DAO for the user-owned chapter test tables (P4-01 §9).
 *
 * No foreign keys to content tables anywhere in this DAO: attempt / answer
 * history is protected from course content replacement by construction.
 *
 * Concurrency / duplicate guarantees:
 *  - [insertAnswer] uses ABORT conflict strategy — the unique
 *    (attemptId, questionId) index makes a second insert of the same question
 *    throw, and the repository maps that to AlreadyAnswered.
 */
@Dao
interface ChapterTestDao {
    @Query(
        """
        SELECT cta.id AS answerId, cta.attemptId AS attemptId,
               cta.questionId AS questionId,
               cta.relatedKnowledgePointIdsJson AS relatedKnowledgePointIdsJson,
               cta.answeredAt AS answeredAt, a.chapterId AS chapterId,
               a.chapterTitleSnapshot AS chapterTitleSnapshot,
               a.contentVersion AS contentVersion,
               a.questionSnapshotsJson AS questionSnapshotsJson
        FROM chapter_test_answer AS cta
        INNER JOIN chapter_test_attempt AS a ON a.id = cta.attemptId
        WHERE cta.isCorrect = 0
        ORDER BY cta.answeredAt DESC, cta.id DESC
        """,
    )
    fun observeWrongAnswers(): Flow<List<WrongChapterTestAnswerRow>>


    // ---- content-owned chapter test refs (Content Package V1.1) ----
    // These query / write the `chapter_test_question` relation table. They live
    // HERE (not in ContentDao) so the P1-P3 legacy-schema test databases keep
    // their exact 15-entity shape.

    @Insert
    suspend fun insertChapterTestRefs(entities: List<ChapterTestQuestionEntity>)

    /**
     * Chapter test question ids for one chapter, in STRICT
     * `chapter_test_question.orderIndex` order (P4-01 §11: never random).
     */
    @Query(
        """
        SELECT questionId FROM chapter_test_question
        WHERE chapterId = :chapterId
        ORDER BY orderIndex, questionId
        """,
    )
    suspend fun chapterTestQuestionIds(chapterId: String): List<String>

    /** Observable chapter test refs for a set of chapters (Intro overview). */
    @Query(
        """
        SELECT * FROM chapter_test_question
        WHERE chapterId IN (:chapterIds)
        ORDER BY chapterId, orderIndex, questionId
        """,
    )
    fun observeChapterTestRefs(chapterIds: List<String>): Flow<List<ChapterTestQuestionEntity>>

    @Query("SELECT COUNT(*) FROM chapter_test_question")
    suspend fun countChapterTestRefs(): Int

    @Query("SELECT title FROM chapter WHERE id = :chapterId LIMIT 1")
    suspend fun chapterTitle(chapterId: String): String?

    /** Observable chapter row (Intro overview root; null when not imported). */
    @Query("SELECT * FROM chapter WHERE id = :chapterId LIMIT 1")
    fun observeChapter(chapterId: String): Flow<ChapterEntity?>

    /** Full question rows for the chapter test (assembled in order). */
    @Query(
        """
        SELECT * FROM question WHERE id IN (:questionIds)
        """,
    )
    suspend fun questionsByIds(questionIds: List<String>): List<QuestionEntity>

    @Query(
        """
        SELECT * FROM question_option WHERE questionId IN (:questionIds) ORDER BY questionId, orderIndex, optionId
        """,
    )
    suspend fun optionsForQuestions(questionIds: List<String>): List<QuestionOptionEntity>

    @Query(
        """
        SELECT * FROM question_knowledge_point WHERE questionId IN (:questionIds) ORDER BY questionId, orderIndex
        """,
    )
    suspend fun questionKnowledgePointsForQuestions(questionIds: List<String>): List<QuestionKnowledgePointEntity>

    @Query(
        """
        SELECT * FROM source_ref WHERE ownerType = 'question' AND ownerId IN (:questionIds) ORDER BY ownerId, orderIndex
        """,
    )
    suspend fun sourceRefsForQuestions(questionIds: List<String>): List<SourceRefEntity>

    /**
     * Knowledge point ids of a chapter (unlock rule P4-01 §15: ALL current KPs
     * must be COMPLETED to unlock the chapter test).
     */
    @Query(
        """
        SELECT kp.id FROM knowledge_point AS kp
        INNER JOIN section AS s ON s.id = kp.sectionId
        INNER JOIN chapter AS c ON c.id = s.chapterId
        WHERE c.id = :chapterId
        ORDER BY s.orderIndex, kp.orderIndex
        """,
    )
    suspend fun knowledgePointIdsOfChapter(chapterId: String): List<String>

    /** Knowledge point id -> title projection (weak-KP relearn labels). */
    @Query("SELECT id, title FROM knowledge_point WHERE id IN (:kpIds)")
    suspend fun knowledgePointTitles(kpIds: List<String>): List<KnowledgePointTitleRow>

    /** Observable total estimated seconds of the chapter test (Intro 预计时长). */
    @Query(
        """
        SELECT COALESCE(SUM(q.estimatedSeconds), 0) FROM chapter_test_question AS ctq
        INNER JOIN question AS q ON q.id = ctq.questionId
        WHERE ctq.chapterId = :chapterId
        """,
    )
    fun observeTotalEstimatedSeconds(chapterId: String): Flow<Int>

    // ---- chapter_test_attempt ----

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAttempt(entity: ChapterTestAttemptEntity)

    @Update
    suspend fun updateAttempt(entity: ChapterTestAttemptEntity)

    @Query("SELECT * FROM chapter_test_attempt WHERE id = :attemptId LIMIT 1")
    fun observeAttempt(attemptId: String): Flow<ChapterTestAttemptEntity?>

    @Query("SELECT * FROM chapter_test_attempt WHERE id = :attemptId LIMIT 1")
    suspend fun findAttempt(attemptId: String): ChapterTestAttemptEntity?

    /**
     * The IN_PROGRESS attempt for a chapter (P4-01 §16): only the CURRENT
     * content version's in-progress attempt is resumable; in-progress attempts
     * from older content versions are abandoned on a new start instead of being
     * resumed.
     */
    @Query(
        """
        SELECT * FROM chapter_test_attempt
        WHERE chapterId = :chapterId AND status = 'IN_PROGRESS'
        ORDER BY startedAt DESC LIMIT 1
        """,
    )
    suspend fun findInProgressAttempt(chapterId: String): ChapterTestAttemptEntity?

    /** Marks in-progress attempts of OTHER content versions as ABANDONED. */
    @Query(
        """
        UPDATE chapter_test_attempt
        SET status = 'ABANDONED', updatedAt = :updatedAt
        WHERE chapterId = :chapterId AND status = 'IN_PROGRESS' AND contentVersion != :contentVersion
        """,
    )
    suspend fun abandonInProgressAttemptsExceptVersion(
        chapterId: String,
        contentVersion: String,
        updatedAt: Long,
    )

    @Query(
        """
        SELECT id, chapterId, contentVersion, status, currentQuestionIndex, totalQuestions, correctCount,
               scorePercent, passed, startedAt, completedAt
        FROM chapter_test_attempt
        WHERE chapterId = :chapterId
        ORDER BY startedAt DESC
        """,
    )
    fun observeAttemptSummaries(chapterId: String): Flow<List<ChapterTestAttemptSummaryRow>>

    /**
     * Completed attempts of the CURRENT content version only (P4-01 §19: old
     * content version results are history but never count toward bestScore /
     * passedEver of the current version).
     */
    @Query(
        """
        SELECT * FROM chapter_test_attempt
        WHERE chapterId = :chapterId AND status = 'COMPLETED' AND contentVersion = :contentVersion
        ORDER BY startedAt DESC
        """,
    )
    suspend fun completedAttemptsForVersion(chapterId: String, contentVersion: String): List<ChapterTestAttemptEntity>

    /** All completed attempts across versions (history list, any content version). */
    @Query(
        """
        SELECT * FROM chapter_test_attempt
        WHERE chapterId = :chapterId AND status = 'COMPLETED'
        ORDER BY startedAt DESC
        """,
    )
    suspend fun allCompletedAttempts(chapterId: String): List<ChapterTestAttemptEntity>

    // ---- chapter_test_answer ----

    /** ABORT: the unique (attemptId, questionId) index rejects double answers. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAnswer(entity: ChapterTestAnswerEntity)

    @Query("SELECT * FROM chapter_test_answer WHERE attemptId = :attemptId AND questionId = :questionId LIMIT 1")
    suspend fun findAnswer(attemptId: String, questionId: String): ChapterTestAnswerEntity?

    @Query("SELECT * FROM chapter_test_answer WHERE attemptId = :attemptId ORDER BY answeredAt, id")
    suspend fun findAnswersForAttempt(attemptId: String): List<ChapterTestAnswerEntity>

    // ---- test / instrumentation cleanup (user tables only) ----

    @Query("DELETE FROM chapter_test_attempt")
    suspend fun deleteAllAttempts()

    @Query("DELETE FROM chapter_test_answer")
    suspend fun deleteAllAnswers()
}
