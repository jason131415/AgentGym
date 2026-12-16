package com.jason.agentgym.domain.repository

import com.jason.agentgym.domain.model.PracticeSession
import com.jason.agentgym.domain.review.ReviewDashboard
import com.jason.agentgym.domain.review.ReviewScheduleState
import kotlinx.coroutines.flow.Flow

/**
 * Review repository (P2-01 §22): owns the Review tab dashboard and the REVIEW
 * practice-session lifecycle.
 *
 * The UI never touches ReviewDao directly; schedule transitions are computed
 * ONLY by [com.jason.agentgym.domain.review.ReviewScheduler] inside the
 * practice-submit transaction (never by a ViewModel / Compose).
 */
interface ReviewRepository {

    sealed interface StartReviewResult {
        /** A brand-new REVIEW session was created for the schedule. */
        data class Started(val session: PracticeSession) : StartReviewResult

        /**
         * An IN_PROGRESS REVIEW session for this schedule already existed —
         * resume it, never create a second one (§25).
         */
        data class Resumed(val session: PracticeSession) : StartReviewResult

        /** No such ACTIVE schedule. */
        data object ScheduleNotFound : StartReviewResult

        /** The ACTIVE schedule cannot be started or resumed before its due time. */
        data class NotDue(val nextDueAt: Long) : StartReviewResult

        /**
         * The schedule's question is missing / not reviewed in the CURRENT
         * content version — do not create a session (§34).
         */
        data object QuestionUnavailable : StartReviewResult
    }

    /**
     * Review tab dashboard: due + upcoming items (nextDueAt ASC each) + number
     * of completed 1/3/7/30 cycles. `now` is the split boundary; pass a
     * refreshed value on ON_RESUME / return from a review session so the
     * due/upcoming split tracks the current time without a background timer
     * (§43). Item content (title / stem / availability) is resolved against
     * CURRENT content and re-emits when content is replaced (§34-35, §56-58).
     */
    fun observeReviewDashboard(now: Long): Flow<ReviewDashboard>

    /** One schedule by stable id (one-shot). */
    suspend fun getSchedule(scheduleId: String): ReviewScheduleState?

    /** Observable schedule (drives the review completion page). */
    fun observeSchedule(scheduleId: String): Flow<ReviewScheduleState?>

    /**
     * Start (or resume) the REVIEW session for a schedule (§24-25):
     *  - no ACTIVE schedule -> [StartReviewResult.ScheduleNotFound];
     *  - nextDueAt is null -> [StartReviewResult.ScheduleNotFound];
     *  - nextDueAt is in the future -> [StartReviewResult.NotDue], even if an
     *    unfinished REVIEW session already exists;
     *  - question missing in current content -> [StartReviewResult.QuestionUnavailable];
     *  - an IN_PROGRESS REVIEW session for the schedule -> resume it;
     *  - otherwise create mode = REVIEW, reviewScheduleId = schedule.id,
     *    questionIdsJson = [questionId], one question per session.
     */
    suspend fun startOrResumeReview(scheduleId: String): StartReviewResult
}
