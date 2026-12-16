package com.jason.agentgym.domain.repository

import com.jason.agentgym.domain.model.KnowledgePointPracticeSummary
import com.jason.agentgym.domain.model.PracticeSession
import com.jason.agentgym.domain.model.RandomPracticeOverview
import com.jason.agentgym.domain.model.UserAnswerRecord
import kotlinx.coroutines.flow.Flow

/**
 * Practice repository (P1-04): owns the practice-session lifecycle and the
 * persistent answer history.
 *
 * Responsibilities (P1-04 §23-27):
 *  - create / resume a CHECKPOINT session for a knowledge point;
 *  - freeze the question order in `questionIdsJson` at creation;
 *  - submit an answer: UserAnswer INSERT + session index advance in ONE Room
 *    transaction;
 *  - reject double submission (DB unique index + repository guard);
 *  - reject option ids that do not belong to the question;
 *  - complete the session and expose per-knowledge-point history summaries.
 *
 * All rows are user data with NO content FK — course updates / question
 * deletion can never cascade-delete answer history.
 */
interface PracticeRepository {

    sealed interface RandomStartResult {
        data object NoQuestions : RandomStartResult
        data class Started(val session: PracticeSession) : RandomStartResult
        data class Resumed(val session: PracticeSession) : RandomStartResult
    }

    suspend fun startOrResumeRandom(
        courseId: String,
        questionCount: Int = 10,
    ): RandomStartResult

    fun observeRandomPracticeOverview(courseId: String): Flow<RandomPracticeOverview>

    sealed interface StartResult {
        /** No reviewed checkpoint questions: never create an empty session. */
        data object NoQuestions : StartResult

        /** An IN_PROGRESS session already existed; the caller should resume it. */
        data class Resumed(val session: PracticeSession) : StartResult

        /** A brand-new session was created. */
        data class Started(val session: PracticeSession) : StartResult
    }

    sealed interface SubmitResult {
        data class Submitted(
            val session: PracticeSession,
            val answer: UserAnswerRecord,
        ) : SubmitResult

        /** Same (sessionId, questionId) already answered — no second row. */
        data object AlreadyAnswered : SubmitResult

        /** Selected ids are not a legal subset of the question's options. */
        data class InvalidSelection(val message: String) : SubmitResult

        data object SessionNotFound : SubmitResult

        /** Session already completed; no further answers are accepted. */
        data object SessionAlreadyCompleted : SubmitResult
    }

    /**
     * Start practice for a knowledge point (P1-04 §24):
     *  1. load reviewed checkpoint questions;
     *  2. empty -> [StartResult.NoQuestions] (no empty session is created);
     *  3. an existing IN_PROGRESS session -> resume it (no new session);
     *  4. otherwise create a new session with the frozen question order.
     */
    suspend fun startOrResume(knowledgePointId: String): StartResult

    /** Observable session state (index / status updates after every submit). */
    fun observeSession(sessionId: String): Flow<PracticeSession?>

    /** One-shot session read. */
    suspend fun getSession(sessionId: String): PracticeSession?

    /**
     * Submit an answer for the session's CURRENT question.
     * Answer INSERT + index advance run inside a single Room transaction.
     */
    suspend fun submitAnswer(
        sessionId: String,
        questionId: String,
        selectedOptionIds: Set<String>,
    ): SubmitResult

    suspend fun getSessionQuestion(sessionId: String, questionId: String): com.jason.agentgym.domain.model.PracticeQuestion?
    suspend fun startCurrentLineage(knowledgePointId: String, assessmentKey: String): StartResult

    /** All answers of a session (restores Explanation state after recreate). */
    suspend fun getAnswersForSession(sessionId: String): List<UserAnswerRecord>

    /**
     * Per-knowledge-point practice history for a chapter (Practice tab):
     * question count (reviewed), answered / correct counts, in-progress flag.
     */
    fun observeKnowledgePointPracticeSummaries(chapterId: String): Flow<List<KnowledgePointPracticeSummary>>
}
