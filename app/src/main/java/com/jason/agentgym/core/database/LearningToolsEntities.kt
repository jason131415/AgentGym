package com.jason.agentgym.core.database

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * USER-OWNED learning tools tables (P5-02B, DB v9).
 *
 * Architecture contract (P5-02 SSOT §5 / §6):
 *  - These three tables hold the user's own favorites / notes / highlights.
 *  - They carry NO ForeignKey to any content table (`content_package`, `course`,
 *    `chapter`, `section`, `knowledge_point`, `learning_card`, `content_block`)
 *    and NO `ON DELETE CASCADE` — a course content replace / contentVersion
 *    update can NEVER cascade-delete user data.
 *  - Each row stores stable logical ids (`knowledgePointId` / `blockId` /
 *    `cardId`) plus read-only snapshots of the title / readable block text and
 *    the `contentVersion` that was current when the user created the record.
 *    Snapshots are NOT the current-content SSOT; they protect the user's
 *    historical context after a content update or anchor deletion.
 *  - Timestamps (`createdAt` / `updatedAt`) are Long epochMillis produced by the
 *    injectable TimeProvider — never `System.currentTimeMillis()` in business code.
 */

/**
 * One favorite per knowledge point (toggle, P5-02 §2).
 *
 * `knowledgePointId` is the PRIMARY KEY — re-favoriting the same KP updates the
 * same row; `createdAt` is preserved on idempotent re-sets.
 */
@Entity(
    tableName = "user_knowledge_favorite",
    indices = [
        Index(value = ["updatedAt"], name = "idx_user_knowledge_favorite_updated_at"),
    ],
)
data class UserKnowledgeFavoriteEntity(
    @PrimaryKey val knowledgePointId: String,
    val knowledgePointTitleSnapshot: String,
    val sectionTitleSnapshot: String?,
    val chapterTitleSnapshot: String?,
    val contentVersion: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * One note per content block (P5-02 §3).
 *
 * `blockId` is the PRIMARY KEY — one note per block. `knowledgePointId` /
 * `cardId` are stored as stable anchor ids so the UI can re-locate the block in
 * the CURRENT content when it still exists; snapshots protect the historical
 * context when it does not.
 */
@Entity(
    tableName = "user_block_note",
    indices = [
        Index(value = ["knowledgePointId"], name = "idx_user_block_note_kp"),
        Index(value = ["cardId"], name = "idx_user_block_note_card"),
        Index(value = ["updatedAt"], name = "idx_user_block_note_updated_at"),
    ],
)
data class UserBlockNoteEntity(
    @PrimaryKey val blockId: String,
    val knowledgePointId: String,
    val cardId: String,
    val knowledgePointTitleSnapshot: String,
    val cardTitleSnapshot: String,
    val blockTypeSnapshot: String,
    val blockTextSnapshot: String,
    val noteText: String,
    val contentVersion: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * One block-level highlight per content block (P5-02 §4).
 *
 * Same lifecycle contract as [UserBlockNoteEntity]: user-owned, no content FK,
 * stable anchor ids + read-only snapshots.
 */
@Entity(
    tableName = "user_block_highlight",
    indices = [
        Index(value = ["knowledgePointId"], name = "idx_user_block_highlight_kp"),
        Index(value = ["cardId"], name = "idx_user_block_highlight_card"),
        Index(value = ["updatedAt"], name = "idx_user_block_highlight_updated_at"),
    ],
)
data class UserBlockHighlightEntity(
    @PrimaryKey val blockId: String,
    val knowledgePointId: String,
    val cardId: String,
    val knowledgePointTitleSnapshot: String,
    val cardTitleSnapshot: String,
    val blockTypeSnapshot: String,
    val blockTextSnapshot: String,
    val contentVersion: String,
    val createdAt: Long,
    val updatedAt: Long,
)
