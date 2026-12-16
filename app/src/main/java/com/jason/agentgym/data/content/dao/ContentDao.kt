package com.jason.agentgym.data.content.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import com.jason.agentgym.core.database.AssetEntity
import com.jason.agentgym.core.database.CardCheckpointQuestionEntity
import com.jason.agentgym.core.database.ChapterEntity
import com.jason.agentgym.core.database.ContentBlockEntity
import com.jason.agentgym.core.database.ContentPackageEntity
import com.jason.agentgym.core.database.CourseEntity
import com.jason.agentgym.core.database.KnowledgePointEntity
import com.jason.agentgym.core.database.KnowledgePointPrerequisiteEntity
import com.jason.agentgym.core.database.KnowledgePointTagEntity
import com.jason.agentgym.core.database.LearningCardEntity
import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.core.database.QuestionKnowledgePointEntity
import com.jason.agentgym.core.database.QuestionOptionEntity
import com.jason.agentgym.core.database.SectionEntity
import com.jason.agentgym.core.database.SourceRefEntity
import kotlinx.coroutines.flow.Flow

/**
 * Ordered checkpoint-question projection (P1-04).
 *
 * Ordering contract: question order MUST come from
 * `learning_card.orderIndex` + `card_checkpoint_question.orderIndex` —
 * never ORDER BY questionId, never SQLite default order.
 */
data class CheckpointQuestionOrderRow(
    val questionId: String,
    val cardOrderIndex: Int,
    val refOrderIndex: Int,
)

/** Reviewed checkpoint refs (question + owning knowledge point) — P1-04. */
data class ReviewedCheckpointRow(
    val knowledgePointId: String,
    val questionId: String,
)

data class RandomPracticeCandidateRow(val questionId: String, val knowledgePointId: String)

/**
 * Room3 DAO for the formal content tables.
 *
 * All UI-facing queries ORDER BY `orderIndex` explicitly; SQLite's default row
 * order is never relied upon (P0-03 contract).
 */
@Dao
interface ContentDao {
    @Query("UPDATE content_package SET lastBundledPayloadSha256=:payloadSha256 WHERE packageId=:packageId")
    suspend fun recordBundledImport(packageId: String, payloadSha256: String)

    @Query("SELECT DISTINCT q.* FROM question q JOIN card_checkpoint_question cq ON cq.questionId=q.id WHERE q.reviewStatus = 'reviewed' ORDER BY q.id")
    fun observeAllReviewedQuestions(): Flow<List<QuestionEntity>>

    @Query("""
        SELECT q.* FROM question q
        INNER JOIN card_checkpoint_question cq ON cq.questionId = q.id
        INNER JOIN learning_card lc ON lc.id = cq.cardId
        WHERE lc.knowledgePointId = :knowledgePointId AND q.assessmentKey = :assessmentKey
          AND q.reviewStatus = 'reviewed' GROUP BY q.id
    """)
    suspend fun currentQuestionForLineage(knowledgePointId: String, assessmentKey: String): QuestionEntity?

    @Query("""
        SELECT c.id AS chapterId, c.title AS chapterTitle, c.orderIndex AS chapterOrder,
               s.id AS sectionId, s.title AS sectionTitle, s.orderIndex AS sectionOrder,
               kp.id AS knowledgePointId, kp.title AS knowledgePointTitle,
               kp.summary AS knowledgePointSummary, kp.orderIndex AS knowledgePointOrder,
               lc.id AS cardId, lc.title AS cardTitle, lc.orderIndex AS cardOrder,
               b.id AS blockId, b.orderIndex AS blockOrder, b.type AS blockType,
               b.text, b.itemsJson, b.code, b.caption, b.headersJson, b.rowsJson, b.style
        FROM chapter AS c
        INNER JOIN section AS s ON s.chapterId = c.id
        INNER JOIN knowledge_point AS kp ON kp.sectionId = s.id
        LEFT JOIN learning_card AS lc ON lc.knowledgePointId = kp.id
        LEFT JOIN content_block AS b ON b.cardId = lc.id
        WHERE c.courseId = :courseId
        ORDER BY c.orderIndex, s.orderIndex, kp.orderIndex, lc.orderIndex, b.orderIndex,
                 kp.id, lc.id, b.id
    """)
    suspend fun searchCorpus(courseId: String): List<ContentSearchRow>

    @Query("""
        SELECT q.id AS questionId, kp.id AS knowledgePointId
        FROM learning_card AS lc
        INNER JOIN card_checkpoint_question AS cq ON cq.cardId = lc.id
        INNER JOIN question AS q ON q.id = cq.questionId
        INNER JOIN knowledge_point AS kp ON kp.id = lc.knowledgePointId
        INNER JOIN section AS s ON s.id = kp.sectionId
        INNER JOIN chapter AS c ON c.id = s.chapterId
        WHERE c.courseId = :courseId AND q.reviewStatus = 'reviewed'
        ORDER BY c.orderIndex, s.orderIndex, kp.orderIndex,
                 lc.orderIndex, cq.orderIndex, q.id, kp.id
    """)
    suspend fun randomPracticeCandidateRows(courseId: String): List<RandomPracticeCandidateRow>

    @Query("""
        SELECT q.id AS questionId, kp.id AS knowledgePointId
        FROM learning_card AS lc
        INNER JOIN card_checkpoint_question AS cq ON cq.cardId = lc.id
        INNER JOIN question AS q ON q.id = cq.questionId
        INNER JOIN knowledge_point AS kp ON kp.id = lc.knowledgePointId
        INNER JOIN section AS s ON s.id = kp.sectionId
        INNER JOIN chapter AS c ON c.id = s.chapterId
        WHERE c.courseId = :courseId AND q.reviewStatus = 'reviewed'
        ORDER BY c.orderIndex, s.orderIndex, kp.orderIndex,
                 lc.orderIndex, cq.orderIndex, q.id, kp.id
    """)
    fun observeRandomPracticeCandidateRows(courseId: String): Flow<List<RandomPracticeCandidateRow>>

    @Query("""
        SELECT cp.contentVersion FROM course AS c
        INNER JOIN content_package AS cp ON cp.packageId = c.packageId
        WHERE c.id = :courseId LIMIT 1
    """)
    suspend fun currentCourseContentVersion(courseId: String): String?

    @Query("""
        SELECT cp.contentVersion FROM course AS c
        INNER JOIN content_package AS cp ON cp.packageId = c.packageId
        WHERE c.id = :courseId LIMIT 1
    """)
    fun observeCurrentCourseContentVersion(courseId: String): Flow<String?>
    /** Current reviewed checkpoint set, deduplicated across cards with stable order. */
    @Query(
        """
        SELECT q.id FROM learning_card AS lc
        INNER JOIN card_checkpoint_question AS cq ON cq.cardId = lc.id
        INNER JOIN question AS q ON q.id = cq.questionId
        WHERE lc.knowledgePointId = :knowledgePointId AND q.reviewStatus = 'reviewed'
        GROUP BY q.id
        ORDER BY MIN(lc.orderIndex), MIN(cq.orderIndex), q.id
        """,
    )
    suspend fun reviewedCheckpointQuestionIds(knowledgePointId: String): List<String>

    @Query(
        """
        SELECT kp.id FROM knowledge_point AS kp
        INNER JOIN section AS s ON s.id = kp.sectionId
        INNER JOIN chapter AS c ON c.id = s.chapterId
        WHERE c.courseId = :courseId
        ORDER BY c.orderIndex, s.orderIndex, kp.orderIndex, kp.id
        """,
    )
    suspend fun knowledgePointIdsForCourse(courseId: String): List<String>


    // ---- inserts (called inside a single write transaction by ContentImporter) ----

    @Insert
    suspend fun insertPackage(entity: ContentPackageEntity)

    @Insert
    suspend fun insertCourse(entity: CourseEntity)

    @Insert
    suspend fun insertChapters(entities: List<ChapterEntity>)

    @Insert
    suspend fun insertSections(entities: List<SectionEntity>)

    @Insert
    suspend fun insertKnowledgePoints(entities: List<KnowledgePointEntity>)

    @Insert
    suspend fun insertPrerequisites(entities: List<KnowledgePointPrerequisiteEntity>)

    @Insert
    suspend fun insertTags(entities: List<KnowledgePointTagEntity>)

    @Insert
    suspend fun insertCards(entities: List<LearningCardEntity>)

    @Insert
    suspend fun insertBlocks(entities: List<ContentBlockEntity>)

    @Insert
    suspend fun insertCheckpointRefs(entities: List<CardCheckpointQuestionEntity>)

    @Insert
    suspend fun insertQuestions(entities: List<QuestionEntity>)

    @Insert
    suspend fun insertOptions(entities: List<QuestionOptionEntity>)

    @Insert
    suspend fun insertQuestionKnowledgePoints(entities: List<QuestionKnowledgePointEntity>)

    @Insert
    suspend fun insertSourceRefs(entities: List<SourceRefEntity>)

    @Insert
    suspend fun insertAssets(entities: List<AssetEntity>)

    // ---- idempotency / replace ----

    @Query("SELECT * FROM content_package WHERE packageId = :packageId LIMIT 1")
    suspend fun findPackage(packageId: String): ContentPackageEntity?

    /** Observable package row (Intro current contentVersion updates reactively). */
    @Query("SELECT * FROM content_package WHERE packageId = :packageId LIMIT 1")
    fun observePackage(packageId: String): Flow<ContentPackageEntity?>

    @Query("SELECT * FROM course WHERE packageId = :packageId LIMIT 1")
    suspend fun findCourseByPackage(packageId: String): CourseEntity?

    @Query("DELETE FROM content_package WHERE packageId = :packageId")
    suspend fun deletePackage(packageId: String)

    /** Cascade removes chapter -> section -> knowledge_point -> card -> block / checkpoint / tags / prereqs. */
    @Query("DELETE FROM course WHERE id = :courseId")
    suspend fun deleteCourse(courseId: String)

    /**
     * Deletes every question that belongs to the course, found through
     * `question_knowledge_point -> knowledge_point -> section -> chapter ->
     * course` (P4-01 §13). This covers BOTH checkpoint questions AND
     * chapter-test-only questions — the old card_checkpoint_question-only path
     * would leave chapter test questions (and their source refs) behind as
     * orphans on a content replace.
     */
    @Query(
        """
        DELETE FROM question WHERE id IN (
            SELECT DISTINCT qk.questionId FROM question_knowledge_point AS qk
            INNER JOIN knowledge_point AS kp ON kp.id = qk.knowledgePointId
            INNER JOIN section AS s ON s.id = kp.sectionId
            INNER JOIN chapter AS c ON c.id = s.chapterId
            WHERE c.courseId = :courseId
        )
        """,
    )
    suspend fun deleteQuestionsForCourse(courseId: String)

    @Query(
        """
        DELETE FROM question_option WHERE questionId IN (
            SELECT DISTINCT qk.questionId FROM question_knowledge_point AS qk
            INNER JOIN knowledge_point AS kp ON kp.id = qk.knowledgePointId
            INNER JOIN section AS s ON s.id = kp.sectionId
            INNER JOIN chapter AS c ON c.id = s.chapterId
            WHERE c.courseId = :courseId
        )
        """,
    )
    suspend fun deleteQuestionOptionsForCourse(courseId: String)

    @Query(
        """
        DELETE FROM source_ref WHERE
            (ownerType = 'knowledgePoint' AND ownerId IN (
                SELECT id FROM knowledge_point
                WHERE sectionId IN (
                    SELECT id FROM section
                    WHERE chapterId IN (
                        SELECT id FROM chapter WHERE courseId = :courseId
                    )
                )
            ))
            OR (ownerType = 'question' AND ownerId IN (
                SELECT DISTINCT qk.questionId FROM question_knowledge_point AS qk
                INNER JOIN knowledge_point AS kp ON kp.id = qk.knowledgePointId
                INNER JOIN section AS s ON s.id = kp.sectionId
                INNER JOIN chapter AS c ON c.id = s.chapterId
                WHERE c.courseId = :courseId
            ))
        """,
    )
    suspend fun deleteSourceRefsForCourse(courseId: String)

    @Query("DELETE FROM asset")
    suspend fun deleteAllAssets()

    // ---- observe (UI) ----

    @Query("SELECT * FROM course WHERE id = :courseId LIMIT 1")
    fun observeCourse(courseId: String): Flow<CourseEntity?>

    @Query("SELECT * FROM chapter WHERE courseId = :courseId ORDER BY orderIndex, id")
    fun observeChapters(courseId: String): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM section WHERE chapterId IN (:chapterIds) ORDER BY chapterId, orderIndex, id")
    fun observeSections(chapterIds: List<String>): Flow<List<SectionEntity>>

    @Query("SELECT * FROM knowledge_point WHERE sectionId IN (:sectionIds) ORDER BY sectionId, orderIndex, id")
    fun observeKnowledgePoints(sectionIds: List<String>): Flow<List<KnowledgePointEntity>>

    @Query("SELECT * FROM knowledge_point_prerequisite WHERE knowledgePointId IN (:knowledgePointIds) ORDER BY knowledgePointId, orderIndex, prerequisiteId")
    fun observePrerequisitesForKnowledgePoints(knowledgePointIds: List<String>): Flow<List<KnowledgePointPrerequisiteEntity>>

    // ---- reader detail (P1-03) ----

    @Query("SELECT * FROM knowledge_point WHERE id = :knowledgePointId LIMIT 1")
    fun observeKnowledgePoint(knowledgePointId: String): Flow<KnowledgePointEntity?>

    @Query("SELECT * FROM learning_card WHERE knowledgePointId = :knowledgePointId ORDER BY orderIndex")
    fun observeCards(knowledgePointId: String): Flow<List<LearningCardEntity>>

    @Query("SELECT * FROM content_block WHERE cardId IN (:cardIds) ORDER BY cardId, orderIndex")
    fun observeBlocks(cardIds: List<String>): Flow<List<ContentBlockEntity>>

    @Query("SELECT * FROM source_ref WHERE ownerType = 'knowledgePoint' AND ownerId = :knowledgePointId ORDER BY orderIndex")
    fun observeSourceRefsForKnowledgePoint(knowledgePointId: String): Flow<List<SourceRefEntity>>

    /**
     * Current contentVersion of the package that owns the given knowledge point.
     * Used to stamp `completedContentVersion` at completion time.
     */
    @Query(
        """
        SELECT contentVersion FROM content_package
        WHERE packageId = (
            SELECT packageId FROM course
            WHERE id = (
                SELECT courseId FROM chapter
                WHERE id = (
                    SELECT chapterId FROM section
                    WHERE id = (SELECT sectionId FROM knowledge_point WHERE id = :knowledgePointId)
                )
            )
        ) LIMIT 1
        """,
    )
    suspend fun contentVersionForKnowledgePoint(knowledgePointId: String): String?

    // ---- content queries (persistence evidence / P2 groundwork) ----

    @Query("SELECT * FROM question WHERE id = :questionId LIMIT 1")
    suspend fun findQuestion(questionId: String): QuestionEntity?

    @Query("SELECT * FROM question_option WHERE questionId = :questionId ORDER BY orderIndex")
    suspend fun getOptionsForQuestion(questionId: String): List<QuestionOptionEntity>

    // ---- P1-04 checkpoint practice queries ----

    /**
     * Checkpoint question ids for one knowledge point, ordered by
     * `learning_card.orderIndex` then `card_checkpoint_question.orderIndex`
     * (P1-04 §15). Reviewed filtering happens in the repository.
     */
    @Query(
        """
        SELECT cq.questionId AS questionId,
               lc.orderIndex AS cardOrderIndex,
               cq.orderIndex AS refOrderIndex
        FROM card_checkpoint_question AS cq
        INNER JOIN learning_card AS lc ON lc.id = cq.cardId
        WHERE lc.knowledgePointId = :knowledgePointId
        ORDER BY lc.orderIndex ASC, cq.orderIndex ASC
        """,
    )
    suspend fun checkpointQuestionOrder(knowledgePointId: String): List<CheckpointQuestionOrderRow>

    /** All checkpoint refs (joined to question) for a set of knowledge points. */
    @Query(
        """
        SELECT lc.knowledgePointId AS knowledgePointId, q.id AS questionId
        FROM card_checkpoint_question AS cq
        INNER JOIN learning_card AS lc ON lc.id = cq.cardId
        INNER JOIN question AS q ON q.id = cq.questionId
        WHERE lc.knowledgePointId IN (:knowledgePointIds) AND q.reviewStatus = 'reviewed'
        """,
    )
    fun observeReviewedCheckpointQuestions(knowledgePointIds: List<String>): Flow<List<ReviewedCheckpointRow>>

    @Query("SELECT * FROM question WHERE id IN (:questionIds)")
    suspend fun findQuestions(questionIds: List<String>): List<QuestionEntity>

    @Query("SELECT * FROM question_option WHERE questionId IN (:questionIds) ORDER BY questionId, orderIndex")
    suspend fun getOptionsForQuestions(questionIds: List<String>): List<QuestionOptionEntity>

    @Query("SELECT * FROM question_knowledge_point WHERE questionId IN (:questionIds) ORDER BY questionId, orderIndex")
    suspend fun getQuestionKnowledgePointsForQuestions(questionIds: List<String>): List<QuestionKnowledgePointEntity>

    @Query("SELECT * FROM source_ref WHERE ownerType = 'question' AND ownerId IN (:questionIds) ORDER BY ownerId, orderIndex")
    suspend fun getSourceRefsForQuestions(questionIds: List<String>): List<SourceRefEntity>

    @Query("SELECT * FROM question_knowledge_point WHERE questionId = :questionId ORDER BY orderIndex")
    suspend fun getQuestionKnowledgePoints(questionId: String): List<QuestionKnowledgePointEntity>

    @Query("SELECT * FROM source_ref WHERE ownerType = 'question' AND ownerId = :questionId ORDER BY orderIndex")
    suspend fun getSourceRefsForQuestion(questionId: String): List<SourceRefEntity>

    // ---- counts (tests / diagnostics) ----

    @Query("SELECT COUNT(*) FROM content_package")
    suspend fun countPackages(): Int

    // ---- P2-01 review dashboard enrichment ----
    // Live content lookups for the Review tab: re-emit whenever question /
    // knowledge_point rows change (a content import with a deleted or updated
    // question re-emits, so the tab never shows stale availability).

    @Query("SELECT * FROM question WHERE id IN (:questionIds)")
    fun observeQuestions(questionIds: List<String>): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM knowledge_point WHERE id IN (:knowledgePointIds)")
    fun observeKnowledgePointsByIds(knowledgePointIds: List<String>): Flow<List<KnowledgePointEntity>>

    @Query("SELECT COUNT(*) FROM course")
    suspend fun countCourses(): Int

    @Query("SELECT COUNT(*) FROM chapter")
    suspend fun countChapters(): Int

    @Query("SELECT COUNT(*) FROM section")
    suspend fun countSections(): Int

    @Query("SELECT COUNT(*) FROM knowledge_point")
    suspend fun countKnowledgePoints(): Int

    @Query("SELECT COUNT(*) FROM knowledge_point_prerequisite")
    suspend fun countPrerequisites(): Int

    @Query("SELECT COUNT(*) FROM knowledge_point_tag")
    suspend fun countTags(): Int

    @Query("SELECT COUNT(*) FROM learning_card")
    suspend fun countLearningCards(): Int

    @Query("SELECT COUNT(*) FROM content_block")
    suspend fun countContentBlocks(): Int

    @Query("SELECT COUNT(*) FROM card_checkpoint_question")
    suspend fun countCheckpointRefs(): Int

    @Query("SELECT COUNT(*) FROM question")
    suspend fun countQuestions(): Int

    @Query("SELECT COUNT(*) FROM question_option")
    suspend fun countQuestionOptions(): Int

    @Query("SELECT COUNT(*) FROM question_knowledge_point")
    suspend fun countQuestionKnowledgePoints(): Int

    @Query("SELECT COUNT(*) FROM source_ref")
    suspend fun countSourceRefs(): Int

    @Query("SELECT COUNT(*) FROM asset")
    suspend fun countAssets(): Int
}
