package com.jason.agentgym.core.database

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * User-owned learning data tables (P1-03).
 *
 * ARCHITECTURE CONTRACT — user data vs course content:
 *  - These three tables are the USER's own data. They must never be coupled to
 *    the course-content lifecycle (content_package / course / chapter / section /
 *    knowledge_point / learning_card / content_block).
 *  - Therefore they hold NO ForeignKey to content tables: they only reference
 *    stable logical ids (`knowledgePointId`, `cardId`). Deleting or replacing a
 *    Course (new contentVersion) can never cascade-delete user progress.
 *  - All time fields are Long epochMillis (never String ISO / LocalDateTime).
 *
 * V1 is single-user: no `userId` column is added (a future account/owner
 * dimension will arrive via a dedicated Migration, not by polluting these rows).
 */
@Entity(tableName = "user_knowledge_progress")
data class UserKnowledgeProgressEntity(
    @PrimaryKey val knowledgePointId: String,
    /** NOT_STARTED | IN_PROGRESS | COMPLETED — see docs/learning-progress.md. */
    val status: String,
    val firstStartedAt: Long?,
    val lastStudiedAt: Long?,
    val completedAt: Long?,
    /** Content version the user completed under; never auto-resets on update. */
    val completedContentVersion: String?,
    /** Restore position: stable card id + block index inside that card. */
    val currentCardId: String?,
    val currentBlockIndex: Int?,
    val updatedAt: Long,
)

@Entity(
    tableName = "user_card_progress",
    indices = [Index(value = ["knowledgePointId"], name = "idx_user_card_progress_kp")],
)
data class UserCardProgressEntity(
    @PrimaryKey val cardId: String,
    /** Logical reference only — no FK, protected from content replacement. */
    val knowledgePointId: String,
    val lastBlockIndex: Int,
    val completedAt: Long?,
    val updatedAt: Long,
)

@Entity(
    tableName = "study_session",
    indices = [Index(value = ["knowledgePointId"], name = "idx_study_session_kp")],
)
data class StudySessionEntity(
    /**
     * Random UUID is ALLOWED here: a session is user-event data, not a stable
     * course-content id (the stable-id/no-UUID rule applies to content only).
     */
    @PrimaryKey val id: String,
    val knowledgePointId: String,
    val cardId: String?,
    val startedAt: Long,
    /** Null while the session is paused / not foreground. */
    val lastResumedAt: Long?,
    val endedAt: Long?,
    /** Accumulated foreground time only — background time is never counted. */
    val durationMillis: Long,
    val createdAt: Long,
    val updatedAt: Long,
)
