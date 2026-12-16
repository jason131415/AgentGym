package com.jason.agentgym.domain.repository

import com.jason.agentgym.domain.model.ChapterTestAnswerRecord
import com.jason.agentgym.domain.model.ChapterTestAttempt
import com.jason.agentgym.domain.model.ChapterTestOverview
import com.jason.agentgym.domain.model.ChapterTestResult
import kotlinx.coroutines.flow.Flow

/**
 * Chapter Test repository (P4-01 §14).
 *
 * Lifecycle contract:
 *  - [startOrResume] validates chapter existence -> NoTest -> unlock rule
 *    (P4-01 §15: ALL current KPs must be read COMPLETED) -> resume the CURRENT
 *    content version's IN_PROGRESS attempt, or abandon old-version in-progress
 *    attempts and freeze a brand-new attempt (full question snapshots).
 *  - [submitAnswer] accepts ONLY the attempt's current question, validates
 *    selectedOptionIds against the SNAPSHOT option ids, judges by optionId SET
 *    equality (never position, no partial credit), and INSERT answer + advance
 *    the index in ONE Room transaction; the last answer finalizes scorePercent /
 *    passed / completedAt.
 *  - Completed attempts are NEVER overwritten; every retake creates a new
 *    attempt (P4-01 §19).
 *
 * STRONG ISOLATION (P4-01 §20): submitting a chapter test NEVER writes
 * user_answer, NEVER creates / resets ReviewSchedule, NEVER changes Mastery,
 * Reading Progress, StudySession or CHECKPOINT accuracy. The only tables
 * touched are chapter_test_attempt and chapter_test_answer.
 */
interface ChapterTestRepository {

    sealed interface StartResult {
        /** Chapter does not exist in the current content. */
        data object NotFound : StartResult

        /** No chapterTestQuestionIds in the current content — "暂无章节测试". */
        data object NoTest : StartResult

        /** Reading not fully completed — "完成本章全部知识点后解锁". */
        data class Locked(val readingCompleted: Int, val readingTotal: Int) : StartResult

        /** An IN_PROGRESS attempt of the CURRENT content version exists. */
        data class Resumed(val attempt: ChapterTestAttempt) : StartResult

        /** A brand-new attempt was created (old-version in-progress abandoned). */
        data class Started(val attempt: ChapterTestAttempt) : StartResult
    }

    sealed interface SubmitResult {
        data class Submitted(
            val attempt: ChapterTestAttempt,
            val answer: ChapterTestAnswerRecord,
        ) : SubmitResult

        /** Same (attemptId, questionId) already answered — no second row. */
        data object AlreadyAnswered : SubmitResult

        /** Not the current question / ids not in the snapshot / illegal selection. */
        data class InvalidSelection(val message: String) : SubmitResult

        data object AttemptNotFound : SubmitResult

        /** Attempt already COMPLETED (or ABANDONED); no further answers. */
        data object AttemptAlreadyCompleted : SubmitResult
    }

    /** Intro screen overview (chapter test availability + history). */
    fun observeChapterOverview(chapterId: String): Flow<ChapterTestOverview?>

    /** Overviews for every chapter of a course (Practice tab chapter test card). */
    fun observeCourseOverviews(courseId: String): Flow<List<ChapterTestOverview>>

    /** Start a new attempt or resume the current version's in-progress one. */
    suspend fun startOrResume(chapterId: String): StartResult

    /** Observable attempt state (index / status updates after every submit). */
    fun observeAttempt(attemptId: String): Flow<ChapterTestAttempt?>

    /** Submit the CURRENT question of an attempt (single Room transaction). */
    suspend fun submitAnswer(
        attemptId: String,
        questionId: String,
        selectedOptionIds: Set<String>,
    ): SubmitResult

    /** Full result for a COMPLETED attempt (rendered from snapshots). */
    suspend fun getResult(attemptId: String): ChapterTestResult?

    /**
     * Knowledge point titles for display (Result per-question 关联知识点,
     * weak-point relearn chips). Read-only; never writes anything.
     */
    suspend fun knowledgePointTitles(ids: List<String>): Map<String, String>
}
