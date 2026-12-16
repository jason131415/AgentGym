package com.jason.agentgym.data.review.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.jason.agentgym.core.database.ReviewScheduleEntity
import kotlinx.coroutines.flow.Flow

/**
 * Room3 DAO for the user-owned review table (P2-01).
 *
 * No foreign keys to content tables anywhere in this DAO: review schedules are
 * the user's own state and can never be cascade-deleted by a course content
 * update or question removal.
 *
 * Ordering contract: every listing query orders by `nextDueAt ASC` explicitly —
 * SQLite default row order is never relied upon (P0-03 contract). Due items
 * (overdue first) and upcoming items (soonest first) both use the same key.
 */
@Dao
interface ReviewDao {
    @Query("SELECT * FROM review_schedule WHERE knowledgePointId IN (:knowledgePointIds) ORDER BY knowledgePointId, id")
    fun observeSchedulesForKnowledgePoints(knowledgePointIds: List<String>): Flow<List<ReviewScheduleEntity>>

    @Query("SELECT * FROM review_schedule WHERE knowledgePointId = :knowledgePointId ORDER BY questionId")
    suspend fun findSchedulesForKnowledgePoint(knowledgePointId: String): List<ReviewScheduleEntity>


    @Query("SELECT * FROM review_schedule WHERE knowledgePointId = :knowledgePointId AND assessmentKey = :assessmentKey LIMIT 1")
    suspend fun findScheduleByLineage(knowledgePointId: String, assessmentKey: String): ReviewScheduleEntity?

    // ---- find / observe ----

    /** One schedule by its stable id (`review:{kp}:{questionId}`). */
    @Query("SELECT * FROM review_schedule WHERE id = :scheduleId LIMIT 1")
    suspend fun findSchedule(scheduleId: String): ReviewScheduleEntity?

    /** One schedule by logical key — used by the practice transaction. */
    @Query(
        "SELECT * FROM review_schedule WHERE knowledgePointId = :knowledgePointId AND questionId = :questionId LIMIT 1",
    )
    suspend fun findScheduleByKey(knowledgePointId: String, questionId: String): ReviewScheduleEntity?

    @Query("SELECT * FROM review_schedule WHERE id = :scheduleId LIMIT 1")
    fun observeSchedule(scheduleId: String): Flow<ReviewScheduleEntity?>

    /** All ACTIVE schedules, soonest due first. */
    @Query("SELECT * FROM review_schedule WHERE status = 'ACTIVE' ORDER BY nextDueAt ASC")
    fun observeActiveSchedules(): Flow<List<ReviewScheduleEntity>>

    /**
     * Due NOW: status ACTIVE and nextDueAt <= :now — 今天到期 + 已逾期,
     * oldest overdue first.
     */
    @Query(
        "SELECT * FROM review_schedule WHERE status = 'ACTIVE' AND nextDueAt <= :now ORDER BY nextDueAt ASC",
    )
    fun observeDueSchedules(now: Long): Flow<List<ReviewScheduleEntity>>

    /** Upcoming: status ACTIVE and nextDueAt > :now, soonest first. */
    @Query(
        "SELECT * FROM review_schedule WHERE status = 'ACTIVE' AND nextDueAt > :now ORDER BY nextDueAt ASC",
    )
    fun observeUpcomingSchedules(now: Long): Flow<List<ReviewScheduleEntity>>

    /** Number of fully completed 1/3/7/30 cycles (Review tab summary). */
    @Query("SELECT COUNT(*) FROM review_schedule WHERE status = 'COMPLETED'")
    fun observeCompletedCount(): Flow<Int>

    /** One-shot count (instrumentation assertions). */
    @Query("SELECT COUNT(*) FROM review_schedule")
    suspend fun countAll(): Int

    // ---- write ----

    /**
     * REPLACE upsert: one row per (knowledgePointId, questionId) is guaranteed
     * by the unique index; the repository always writes the STABLE id
     * `review:{kp}:{questionId}`, so create / reset / advance all hit the same
     * row.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedule(entity: ReviewScheduleEntity)

    // ---- test / instrumentation cleanup (user tables only) ----

    @Query("DELETE FROM review_schedule")
    suspend fun deleteAllReviewSchedules()
}
