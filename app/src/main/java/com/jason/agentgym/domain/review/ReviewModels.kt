package com.jason.agentgym.domain.review

import com.jason.agentgym.core.database.ReviewScheduleEntity

/**
 * Review scheduling domain models (P2-01).
 *
 * The Compose UI consumes ONLY these models — it never sees Room entities and
 * never decides +1/+3/+7/+30 by itself (the rule lives in [ReviewScheduler],
 * invoked by the repository inside the same transaction as the answer write).
 */

/**
 * Immutable snapshot of one review schedule as the scheduler / repository see it.
 * Maps 1:1 to [ReviewScheduleEntity]; the repository converts both ways.
 */
data class ReviewScheduleState(
    /** Stable id: `review:{knowledgePointId}:{questionId}`. */
    val id: String,
    val knowledgePointId: String,
    val questionId: String,
    /** ACTIVE | COMPLETED. */
    val status: String,
    /** 0 -> next +1d, 1 -> +3d, 2 -> +7d, 3 -> +30d. */
    val stage: Int,
    val nextDueAt: Long?,
    val firstScheduledAt: Long,
    val lastReviewedAt: Long?,
    val completedAt: Long?,
    /** REVIEW-mode submissions only; CHECKPOINT answers never count. */
    val reviewCount: Int,
    val lastReviewAnswerId: String?,
    val updatedAt: Long,
    val assessmentKey: String = questionId,
)

/** One review task on the Review tab (schedule + live question content). */
data class ReviewItem(
    val scheduleId: String,
    val knowledgePointId: String,
    val questionId: String,
    val stage: Int,
    val status: String,
    val nextDueAt: Long?,
    val reviewCount: Int,
    /** Knowledge point title from CURRENT content (null when KP is gone). */
    val knowledgePointTitle: String?,
    /** Question stem from CURRENT content (null when the question was deleted). */
    val questionStem: String?,
    /** Question is present & reviewed in the CURRENT content version. */
    val questionAvailable: Boolean,
    /** An IN_PROGRESS REVIEW session exists for this schedule -> 继续复习. */
    val hasInProgressSession: Boolean,
) {
    val isDue: Boolean
        get() = status == ReviewScheduler.STATUS_ACTIVE && nextDueAt != null
}

/**
 * Review tab dashboard snapshot, split by the time the tab is (re)shown.
 * The due/upcoming split is recomputed whenever `now` is refreshed
 * (ON_RESUME / return from a review session) — no background timer (docs/review.md).
 */
data class ReviewDashboard(
    val due: List<ReviewItem>,
    val upcoming: List<ReviewItem>,
    val completedCount: Int,
    val now: Long,
) {
    val dueCount: Int get() = due.size
    val upcomingCount: Int get() = upcoming.size
}
