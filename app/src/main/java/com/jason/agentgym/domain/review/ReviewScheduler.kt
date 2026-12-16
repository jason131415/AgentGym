package com.jason.agentgym.domain.review

/**
 * Deterministic spaced-review scheduler (P2-01).
 *
 * PURE BUSINESS LOGIC — no database, no Compose, no DAO, no time provider. All
 * functions take `now: Long` and an optional existing state and return the new
 * state. This is the SINGLE place the 1 -> 3 -> 7 -> 30 algorithm lives; the
 * UI / ViewModel / DAO never compute intervals themselves.
 *
 * Algorithm (fixed, deterministic — NO SM-2 / FSRS / custom algorithm):
 *  - stage 0 -> next due in 1 day, stage 1 -> 3 days, stage 2 -> 7 days,
 *    stage 3 -> 30 days;
 *  - CHECKPOINT wrong answer: create (or reset) an ACTIVE stage-0 schedule
 *    due in 1 day; CHECKPOINT correct answers never touch a schedule;
 *  - REVIEW correct answer: advance one stage (+3d / +7d / +30d); a correct
 *    answer at stage 3 COMPLETES the schedule (nextDueAt = null);
 *  - REVIEW wrong answer: reset to stage 0 due in 1 day (from ANY stage);
 *  - reviewCount counts REVIEW submissions only; CHECKPOINT answers never
 *    increment it.
 */
object ReviewScheduler {

    /** Fixed intervals: next due after stage N. */
    val REVIEW_INTERVAL_DAYS: List<Int> = listOf(1, 3, 7, 30)

    /** One day in milliseconds. */
    const val DAY_MILLIS: Long = 86_400_000L

    const val STATUS_ACTIVE: String = "ACTIVE"
    const val STATUS_COMPLETED: String = "COMPLETED"

    /**
     * STABLE schedule id for one knowledge point + question.
     * `review:{knowledgePointId}:{questionId}` — the same (KP, question) always
     * maps to the same row, so repeated wrong answers never duplicate schedules.
     */
    fun scheduleId(knowledgePointId: String, questionId: String): String =
        "review:$knowledgePointId:$questionId"

    /** Interval days for the NEXT review after [stage]. */
    fun intervalDaysForStage(stage: Int): Int =
        REVIEW_INTERVAL_DAYS[stage.coerceIn(0, REVIEW_INTERVAL_DAYS.lastIndex)]

    /** UI copy for a schedule's current stage: 第 1 阶段 / 第 2 阶段 / … */
    fun stageOrdinalLabel(stage: Int): String =
        "第 ${stage.coerceIn(0, REVIEW_INTERVAL_DAYS.lastIndex) + 1} 阶段"

    /** UI copy: 1 天复习 / 3 天复习 / 7 天复习 / 30 天复习. */
    fun stageIntervalLabel(stage: Int): String =
        "${intervalDaysForStage(stage)} 天复习"

    /**
     * CHECKPOINT wrong answer (normal practice, 答错):
     *  - no existing schedule -> CREATE ACTIVE stage 0, due now + 1 day,
     *    reviewCount 0, firstScheduledAt now;
     *  - existing ACTIVE     -> RESET to stage 0 due now + 1 day (no new row,
     *    no reviewCount change, completedAt cleared);
     *  - existing COMPLETED  -> REACTIVATE: ACTIVE stage 0 due now + 1 day,
     *    completedAt cleared.
     * lastReviewedAt / lastReviewAnswerId are untouched — only REVIEW answers
     * update them.
     */
    fun scheduleAfterCheckpointWrong(
        knowledgePointId: String,
        questionId: String,
        now: Long,
        existing: ReviewScheduleState?,
        assessmentKey: String = questionId,
    ): ReviewScheduleState {
        val base = existing
        return ReviewScheduleState(
            id = base?.id ?: scheduleId(knowledgePointId, assessmentKey),
            assessmentKey = assessmentKey,
            knowledgePointId = knowledgePointId,
            questionId = questionId,
            status = STATUS_ACTIVE,
            stage = 0,
            nextDueAt = now + DAY_MILLIS,
            firstScheduledAt = base?.firstScheduledAt ?: now,
            lastReviewedAt = base?.lastReviewedAt,
            completedAt = null,
            reviewCount = base?.reviewCount ?: 0,
            lastReviewAnswerId = base?.lastReviewAnswerId,
            updatedAt = now,
        )
    }

    /**
     * CHECKPOINT correct answer: schedules are NEVER created or advanced by a
     * normal-practice correct answer. Returns the existing state unchanged
     * (null when no schedule exists). Review stages only move via mode = REVIEW.
     */
    fun scheduleAfterCheckpointCorrect(existing: ReviewScheduleState?): ReviewScheduleState? = existing

    /**
     * REVIEW correct answer — advance one stage:
     *  - stage 0 -> stage 1, nextDueAt = now + 3 days;
     *  - stage 1 -> stage 2, nextDueAt = now + 7 days;
     *  - stage 2 -> stage 3, nextDueAt = now + 30 days;
     *  - stage 3 -> COMPLETED, nextDueAt = null, completedAt = now.
     * reviewCount += 1; lastReviewedAt / lastReviewAnswerId = now / answerId.
     */
    fun scheduleAfterReviewCorrect(
        state: ReviewScheduleState,
        now: Long,
        answerId: String,
    ): ReviewScheduleState {
        val nextStage = state.stage + 1
        val completed = nextStage >= REVIEW_INTERVAL_DAYS.size
        return state.copy(
            status = if (completed) STATUS_COMPLETED else STATUS_ACTIVE,
            stage = nextStage.coerceAtMost(REVIEW_INTERVAL_DAYS.lastIndex),
            nextDueAt = if (completed) null else now + DAY_MILLIS * intervalDaysForStage(nextStage),
            lastReviewedAt = now,
            completedAt = if (completed) now else null,
            reviewCount = state.reviewCount + 1,
            lastReviewAnswerId = answerId,
            updatedAt = now,
        )
    }

    /**
     * REVIEW wrong answer — reset from ANY stage:
     *  status ACTIVE, stage 0, nextDueAt = now + 1 day, completedAt = null.
     * reviewCount += 1; lastReviewedAt / lastReviewAnswerId = now / answerId.
     */
    fun scheduleAfterReviewWrong(
        state: ReviewScheduleState,
        now: Long,
        answerId: String,
    ): ReviewScheduleState =
        state.copy(
            status = STATUS_ACTIVE,
            stage = 0,
            nextDueAt = now + DAY_MILLIS,
            lastReviewedAt = now,
            completedAt = null,
            reviewCount = state.reviewCount + 1,
            lastReviewAnswerId = answerId,
            updatedAt = now,
        )
}
