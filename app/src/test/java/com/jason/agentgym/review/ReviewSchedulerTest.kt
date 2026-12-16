package com.jason.agentgym.review

import com.jason.agentgym.domain.review.ReviewScheduleState
import com.jason.agentgym.domain.review.ReviewScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ReviewScheduler unit tests (P2-01 §45-49) — pure, deterministic, FakeClock.
 *
 * All time math is exact epoch millis; a "day" is 86_400_000 ms and a test
 * NEVER sleeps. now = 1_700_000_000_000 serves as the anchor in every case.
 */
class ReviewSchedulerTest {

    private val now = 1_700_000_000_000L
    private val day = ReviewScheduler.DAY_MILLIS
    private val kp = "ha.ch01.s01.kp01"
    private val q = "ha.q.ch01.001"

    private fun activeState(
        stage: Int = 0,
        nextDueAt: Long? = now + day,
        reviewCount: Int = 0,
        status: String = ReviewScheduler.STATUS_ACTIVE,
        completedAt: Long? = null,
    ) = ReviewScheduleState(
        id = ReviewScheduler.scheduleId(kp, q),
        knowledgePointId = kp,
        questionId = q,
        status = status,
        stage = stage,
        nextDueAt = nextDueAt,
        firstScheduledAt = now - day,
        lastReviewedAt = null,
        completedAt = completedAt,
        reviewCount = reviewCount,
        lastReviewAnswerId = null,
        updatedAt = now,
    )

    // ---- §45: checkpoint wrong -> stage 0, due +1 day ----

    @Test
    fun checkpointWrongCreatesStage0DueIn1Day() {
        val result = ReviewScheduler.scheduleAfterCheckpointWrong(kp, q, now, existing = null)

        assertEquals(ReviewScheduler.STATUS_ACTIVE, result.status)
        assertEquals(0, result.stage)
        assertEquals(now + day, result.nextDueAt)
        assertEquals(0, result.reviewCount)
        assertEquals(now, result.firstScheduledAt)
        assertNull(result.completedAt)
        assertEquals(ReviewScheduler.scheduleId(kp, q), result.id)
    }

    // ---- §45: checkpoint correct -> nothing created ----

    @Test
    fun checkpointCorrectDoesNotCreateSchedule() {
        val result = ReviewScheduler.scheduleAfterCheckpointCorrect(existing = null)
        assertNull("a correct CHECKPOINT answer must never create a schedule", result)
    }

    @Test
    fun checkpointCorrectLeavesExistingScheduleUnchanged() {
        val existing = activeState(stage = 2, nextDueAt = now + 7 * day, reviewCount = 2)
        val result = ReviewScheduler.scheduleAfterCheckpointCorrect(existing = existing)

        // Identical object semantics: stage / due / count must not move.
        assertEquals(existing, result)
        assertEquals(2, result!!.stage)
        assertEquals(now + 7 * day, result.nextDueAt)
        assertEquals(2, result.reviewCount)
    }

    // ---- §45: second checkpoint wrong -> reset stage 0 (no new id) ----

    @Test
    fun secondCheckpointWrongResetsToStage0() {
        val existing = activeState(stage = 2, nextDueAt = now + 7 * day, reviewCount = 2)
        val result = ReviewScheduler.scheduleAfterCheckpointWrong(kp, q, now, existing = existing)

        assertEquals(ReviewScheduler.STATUS_ACTIVE, result.status)
        assertEquals(0, result.stage)
        assertEquals(now + day, result.nextDueAt)
        // reviewCount counts REVIEW answers only — checkpoint never increments.
        assertEquals(2, result.reviewCount)
        // The STABLE id and firstScheduledAt survive — same row, never a duplicate.
        assertEquals(existing.id, result.id)
        assertEquals(existing.firstScheduledAt, result.firstScheduledAt)
    }

    // ---- §45: completed schedule reactivated by a new checkpoint wrong ----

    @Test
    fun completedScheduleWrongCheckpointReactivates() {
        val completed = activeState(
            status = ReviewScheduler.STATUS_COMPLETED,
            stage = 3,
            nextDueAt = null,
            reviewCount = 4,
            completedAt = now,
        )
        val result = ReviewScheduler.scheduleAfterCheckpointWrong(kp, q, now, existing = completed)

        assertEquals(ReviewScheduler.STATUS_ACTIVE, result.status)
        assertEquals(0, result.stage)
        assertEquals(now + day, result.nextDueAt)
        assertNull("reactivation must clear completedAt", result.completedAt)
        // History (reviewCount / firstScheduledAt) is preserved, not wiped.
        assertEquals(4, result.reviewCount)
        assertEquals(completed.firstScheduledAt, result.firstScheduledAt)
    }

    // ---- §46: review correct advances 0 -> 1 (+3d), 1 -> 2 (+7d), 2 -> 3 (+30d) ----

    @Test
    fun reviewCorrectStage0AdvancesToStage1DueIn3Days() {
        val result = ReviewScheduler.scheduleAfterReviewCorrect(
            state = activeState(stage = 0, nextDueAt = now),
            now = now,
            answerId = "answer-1",
        )

        assertEquals(1, result.stage)
        assertEquals(now + 3 * day, result.nextDueAt)
        assertEquals(ReviewScheduler.STATUS_ACTIVE, result.status)
        assertEquals(1, result.reviewCount)
        assertEquals(now, result.lastReviewedAt)
        assertEquals("answer-1", result.lastReviewAnswerId)
        assertNull(result.completedAt)
    }

    @Test
    fun reviewCorrectStage1AdvancesToStage2DueIn7Days() {
        val result = ReviewScheduler.scheduleAfterReviewCorrect(
            state = activeState(stage = 1, nextDueAt = now, reviewCount = 1),
            now = now,
            answerId = "answer-1",
        )

        assertEquals(2, result.stage)
        assertEquals(now + 7 * day, result.nextDueAt)
        assertEquals(2, result.reviewCount)
    }

    @Test
    fun reviewCorrectStage2AdvancesToStage3DueIn30Days() {
        val result = ReviewScheduler.scheduleAfterReviewCorrect(
            state = activeState(stage = 2, nextDueAt = now),
            now = now,
            answerId = "answer-1",
        )

        assertEquals(3, result.stage)
        assertEquals(now + 30 * day, result.nextDueAt)
        assertEquals(ReviewScheduler.STATUS_ACTIVE, result.status)
    }

    @Test
    fun reviewCorrectStage3CompletesSchedule() {
        val result = ReviewScheduler.scheduleAfterReviewCorrect(
            state = activeState(stage = 3, nextDueAt = now, reviewCount = 3),
            now = now,
            answerId = "answer-4",
        )

        assertEquals(ReviewScheduler.STATUS_COMPLETED, result.status)
        assertNull("completed schedule must have nextDueAt = null", result.nextDueAt)
        assertEquals(now, result.completedAt)
        assertEquals(4, result.reviewCount)
        assertEquals(3, result.stage)
    }

    // ---- §47: review wrong from EVERY stage resets to stage 0 +1 day ----

    @Test
    fun reviewWrongResetsFromAnyStage() {
        listOf(0, 1, 2, 3).forEach { stage ->
            val result = ReviewScheduler.scheduleAfterReviewWrong(
                state = activeState(stage = stage, nextDueAt = now),
                now = now,
                answerId = "answer-wrong",
            )
            assertEquals("wrong answer at stage $stage must reset", ReviewScheduler.STATUS_ACTIVE, result.status)
            assertEquals("wrong answer at stage $stage must reset stage", 0, result.stage)
            assertEquals("wrong answer at stage $stage must re-due in 1 day", now + day, result.nextDueAt)
            assertNull(result.completedAt)
            assertEquals("reviewCount increments on every REVIEW answer", 1, result.reviewCount)
            assertEquals(now, result.lastReviewedAt)
        }
    }

    @Test
    fun reviewWrongOnCompletedScheduleReactivates() {
        val completed = activeState(
            status = ReviewScheduler.STATUS_COMPLETED,
            stage = 3,
            nextDueAt = null,
            reviewCount = 4,
            completedAt = now,
        )
        val result = ReviewScheduler.scheduleAfterReviewWrong(completed, now, "answer-wrong")

        assertEquals(ReviewScheduler.STATUS_ACTIVE, result.status)
        assertEquals(0, result.stage)
        assertEquals(now + day, result.nextDueAt)
        assertNull(result.completedAt)
        assertEquals(5, result.reviewCount)
    }

    // ---- §48: exact time math (FakeClock style, no real sleeps) ----

    @Test
    fun exactEpochMillisAssertions() {
        // now = 1_700_000_000_000, due = now + 86_400_000 — must match exactly.
        val created = ReviewScheduler.scheduleAfterCheckpointWrong(kp, q, now, null)
        assertEquals(1_700_086_400_000L, created.nextDueAt)
        assertEquals(1_700_000_000_000L, created.firstScheduledAt)

        val advanced = ReviewScheduler.scheduleAfterReviewCorrect(created, now, "answer-1")
        assertEquals(1_700_259_200_000L, advanced.nextDueAt) // +3 days
    }

    // ---- §49: stable id — same (kp, question) always the same schedule id ----

    @Test
    fun stableScheduleIdIsDeterministic() {
        assertEquals(
            "review:ha.ch01.s01.kp01:ha.q.ch01.001",
            ReviewScheduler.scheduleId("ha.ch01.s01.kp01", "ha.q.ch01.001"),
        )
        assertEquals(
            ReviewScheduler.scheduleId("ha.ch01.s01.kp01", "ha.q.ch01.001"),
            ReviewScheduler.scheduleId("ha.ch01.s01.kp01", "ha.q.ch01.001"),
        )
        assertTrue(
            ReviewScheduler.scheduleId("ha.ch01.s01.kp01", "ha.q.ch01.001") !=
                ReviewScheduler.scheduleId("ha.ch01.s01.kp01", "ha.q.ch01.002"),
        )
    }

    // ---- interval labels (UI copy, §32) ----

    @Test
    fun stageLabelsExposeDaysNotInternalStage() {
        assertEquals("第 1 阶段", ReviewScheduler.stageOrdinalLabel(0))
        assertEquals("第 4 阶段", ReviewScheduler.stageOrdinalLabel(3))
        assertEquals("1 天复习", ReviewScheduler.stageIntervalLabel(0))
        assertEquals("3 天复习", ReviewScheduler.stageIntervalLabel(1))
        assertEquals("7 天复习", ReviewScheduler.stageIntervalLabel(2))
        assertEquals("30 天复习", ReviewScheduler.stageIntervalLabel(3))
    }

    // ---- §62: full 1 -> 3 -> 7 -> 30 chain, reviewCount = 4 ----

    @Test
    fun fullCycle1To3To7To30CompletesWithReviewCount4() {
        var schedule = ReviewScheduler.scheduleAfterCheckpointWrong(kp, q, now, existing = null)
        assertNotNull(schedule)

        // Stage 0 correct -> +3 days
        schedule = ReviewScheduler.scheduleAfterReviewCorrect(schedule, now, "a1")
        assertEquals(1, schedule.stage)
        assertEquals(now + 3 * day, schedule.nextDueAt)

        // Stage 1 correct -> +7 days
        schedule = ReviewScheduler.scheduleAfterReviewCorrect(schedule, now, "a2")
        assertEquals(2, schedule.stage)
        assertEquals(now + 7 * day, schedule.nextDueAt)

        // Stage 2 correct -> +30 days
        schedule = ReviewScheduler.scheduleAfterReviewCorrect(schedule, now, "a3")
        assertEquals(3, schedule.stage)
        assertEquals(now + 30 * day, schedule.nextDueAt)

        // Stage 3 correct -> COMPLETED
        schedule = ReviewScheduler.scheduleAfterReviewCorrect(schedule, now, "a4")
        assertEquals(ReviewScheduler.STATUS_COMPLETED, schedule.status)
        assertNull(schedule.nextDueAt)
        assertEquals(4, schedule.reviewCount)
        assertEquals("a4", schedule.lastReviewAnswerId)
        assertEquals(now, schedule.completedAt)
    }
}
