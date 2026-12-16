package com.jason.agentgym.data.learningtools.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.jason.agentgym.core.database.UserBlockHighlightEntity
import com.jason.agentgym.core.database.UserBlockNoteEntity
import com.jason.agentgym.core.database.UserKnowledgeFavoriteEntity
import kotlinx.coroutines.flow.Flow

/**
 * USER-owned learning tools DAO (P5-02B).
 *
 * Responsibility boundary (SSOT §8): favorite / note / highlight CRUD + the
 * current-content projection lookups the Repository needs to build snapshots.
 * The UI never composes snapshots itself and never sees these rows directly.
 *
 * Availability contract (SSOT §10): list / single queries LEFT JOIN the user
 * table to the CURRENT content tables and compute `isCurrentAnchorAvailable`:
 *  - Favorite: the same `knowledgePointId` exists in `knowledge_point`.
 *  - Note / Highlight: the stored `blockId` exists in `content_block` AND its
 *    `cardId` equals the stored cardId AND that `learning_card`'s
 *    `knowledgePointId` equals the stored knowledgePointId. A blockId that was
 *    reused under another card / KP must NOT be considered navigable.
 * Because the queries observe the joined content tables, Room re-emits
 * automatically after a content replace — availability is recomputed live.
 *
 * Ordering contract (SSOT §2/§3/§4): every listing orders by
 * `updatedAt DESC` with the PRIMARY KEY as a stable tie-breaker — SQLite
 * default row order is never relied upon.
 */
@Dao
interface LearningToolsDao {

    // ===================== user_knowledge_favorite =====================

    @Query(
        """
        SELECT f.knowledgePointId AS knowledgePointId,
               f.knowledgePointTitleSnapshot AS knowledgePointTitleSnapshot,
               f.sectionTitleSnapshot AS sectionTitleSnapshot,
               f.chapterTitleSnapshot AS chapterTitleSnapshot,
               f.contentVersion AS contentVersion,
               f.createdAt AS createdAt,
               f.updatedAt AS updatedAt,
               CASE WHEN kp.id IS NOT NULL THEN 1 ELSE 0 END AS isCurrentAnchorAvailable
        FROM user_knowledge_favorite AS f
        LEFT JOIN knowledge_point AS kp ON kp.id = f.knowledgePointId
        WHERE f.knowledgePointId = :knowledgePointId
        LIMIT 1
        """,
    )
    fun observeFavorite(knowledgePointId: String): Flow<FavoriteRow?>

    /** Raw entity lookup for mutations (inside a write transaction). */
    @Query("SELECT * FROM user_knowledge_favorite WHERE knowledgePointId = :knowledgePointId LIMIT 1")
    suspend fun findFavorite(knowledgePointId: String): UserKnowledgeFavoriteEntity?

    @Query(
        """
        SELECT f.knowledgePointId AS knowledgePointId,
               f.knowledgePointTitleSnapshot AS knowledgePointTitleSnapshot,
               f.sectionTitleSnapshot AS sectionTitleSnapshot,
               f.chapterTitleSnapshot AS chapterTitleSnapshot,
               f.contentVersion AS contentVersion,
               f.createdAt AS createdAt,
               f.updatedAt AS updatedAt,
               CASE WHEN kp.id IS NOT NULL THEN 1 ELSE 0 END AS isCurrentAnchorAvailable
        FROM user_knowledge_favorite AS f
        LEFT JOIN knowledge_point AS kp ON kp.id = f.knowledgePointId
        ORDER BY f.updatedAt DESC, f.knowledgePointId ASC
        """,
    )
    fun observeFavorites(): Flow<List<FavoriteRow>>

    @Query("SELECT COUNT(*) FROM user_knowledge_favorite")
    fun observeFavoriteCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(entity: UserKnowledgeFavoriteEntity)

    @Query("DELETE FROM user_knowledge_favorite WHERE knowledgePointId = :knowledgePointId")
    suspend fun deleteFavorite(knowledgePointId: String)

    // ========================= user_block_note =========================

    @Query(
        """
        SELECT n.blockId AS blockId,
               n.knowledgePointId AS knowledgePointId,
               n.cardId AS cardId,
               n.knowledgePointTitleSnapshot AS knowledgePointTitleSnapshot,
               n.cardTitleSnapshot AS cardTitleSnapshot,
               n.blockTypeSnapshot AS blockTypeSnapshot,
               n.blockTextSnapshot AS blockTextSnapshot,
               n.noteText AS noteText,
               n.contentVersion AS contentVersion,
               n.createdAt AS createdAt,
               n.updatedAt AS updatedAt,
               CASE WHEN cb.id IS NOT NULL AND cb.cardId = n.cardId
                         AND lc.knowledgePointId = n.knowledgePointId
                    THEN 1 ELSE 0 END AS isCurrentAnchorAvailable
        FROM user_block_note AS n
        LEFT JOIN content_block AS cb ON cb.id = n.blockId
        LEFT JOIN learning_card AS lc ON lc.id = n.cardId
        WHERE n.blockId = :blockId
        LIMIT 1
        """,
    )
    fun observeNote(blockId: String): Flow<NoteRow?>

    /** Raw entity lookup for mutations (inside a write transaction). */
    @Query("SELECT * FROM user_block_note WHERE blockId = :blockId LIMIT 1")
    suspend fun findNote(blockId: String): UserBlockNoteEntity?

    @Query(
        """
        SELECT n.blockId AS blockId,
               n.knowledgePointId AS knowledgePointId,
               n.cardId AS cardId,
               n.knowledgePointTitleSnapshot AS knowledgePointTitleSnapshot,
               n.cardTitleSnapshot AS cardTitleSnapshot,
               n.blockTypeSnapshot AS blockTypeSnapshot,
               n.blockTextSnapshot AS blockTextSnapshot,
               n.noteText AS noteText,
               n.contentVersion AS contentVersion,
               n.createdAt AS createdAt,
               n.updatedAt AS updatedAt,
               CASE WHEN cb.id IS NOT NULL AND cb.cardId = n.cardId
                         AND lc.knowledgePointId = n.knowledgePointId
                    THEN 1 ELSE 0 END AS isCurrentAnchorAvailable
        FROM user_block_note AS n
        LEFT JOIN content_block AS cb ON cb.id = n.blockId
        LEFT JOIN learning_card AS lc ON lc.id = n.cardId
        ORDER BY n.updatedAt DESC, n.blockId ASC
        """,
    )
    fun observeNotes(): Flow<List<NoteRow>>

    @Query("SELECT COUNT(*) FROM user_block_note")
    fun observeNoteCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(entity: UserBlockNoteEntity)

    /**
     * Note EDIT updates ONLY `noteText` + `updatedAt` (SSOT §15): createdAt,
     * anchor ids, snapshot fields and contentVersion are preserved — even when
     * the current content block has been deleted, the user can keep editing
     * their historical note.
     */
    @Query(
        "UPDATE user_block_note SET noteText = :noteText, updatedAt = :updatedAt WHERE blockId = :blockId",
    )
    suspend fun updateNoteText(blockId: String, noteText: String, updatedAt: Long)

    @Query("DELETE FROM user_block_note WHERE blockId = :blockId")
    suspend fun deleteNote(blockId: String)

    // ======================== user_block_highlight ========================

    @Query(
        """
        SELECT h.blockId AS blockId,
               h.knowledgePointId AS knowledgePointId,
               h.cardId AS cardId,
               h.knowledgePointTitleSnapshot AS knowledgePointTitleSnapshot,
               h.cardTitleSnapshot AS cardTitleSnapshot,
               h.blockTypeSnapshot AS blockTypeSnapshot,
               h.blockTextSnapshot AS blockTextSnapshot,
               h.contentVersion AS contentVersion,
               h.createdAt AS createdAt,
               h.updatedAt AS updatedAt,
               CASE WHEN cb.id IS NOT NULL AND cb.cardId = h.cardId
                         AND lc.knowledgePointId = h.knowledgePointId
                    THEN 1 ELSE 0 END AS isCurrentAnchorAvailable
        FROM user_block_highlight AS h
        LEFT JOIN content_block AS cb ON cb.id = h.blockId
        LEFT JOIN learning_card AS lc ON lc.id = h.cardId
        WHERE h.blockId = :blockId
        LIMIT 1
        """,
    )
    fun observeHighlight(blockId: String): Flow<HighlightRow?>

    /** Raw entity lookup for mutations (inside a write transaction). */
    @Query("SELECT * FROM user_block_highlight WHERE blockId = :blockId LIMIT 1")
    suspend fun findHighlight(blockId: String): UserBlockHighlightEntity?

    @Query(
        """
        SELECT h.blockId AS blockId,
               h.knowledgePointId AS knowledgePointId,
               h.cardId AS cardId,
               h.knowledgePointTitleSnapshot AS knowledgePointTitleSnapshot,
               h.cardTitleSnapshot AS cardTitleSnapshot,
               h.blockTypeSnapshot AS blockTypeSnapshot,
               h.blockTextSnapshot AS blockTextSnapshot,
               h.contentVersion AS contentVersion,
               h.createdAt AS createdAt,
               h.updatedAt AS updatedAt,
               CASE WHEN cb.id IS NOT NULL AND cb.cardId = h.cardId
                         AND lc.knowledgePointId = h.knowledgePointId
                    THEN 1 ELSE 0 END AS isCurrentAnchorAvailable
        FROM user_block_highlight AS h
        LEFT JOIN content_block AS cb ON cb.id = h.blockId
        LEFT JOIN learning_card AS lc ON lc.id = h.cardId
        ORDER BY h.updatedAt DESC, h.blockId ASC
        """,
    )
    fun observeHighlights(): Flow<List<HighlightRow>>

    @Query("SELECT COUNT(*) FROM user_block_highlight")
    fun observeHighlightCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHighlight(entity: UserBlockHighlightEntity)

    @Query("DELETE FROM user_block_highlight WHERE blockId = :blockId")
    suspend fun deleteHighlight(blockId: String)

    // =================== current-content snapshot lookups ===================
    // These projections read the CURRENT content SSOT so the Repository can
    // freeze a snapshot at creation time. They return null when the anchor no
    // longer exists — the caller must never create a row from stale data.

    /**
     * Favorite source projection: knowledge_point -> section -> chapter ->
     * course -> content_package. Returns null when the KP is missing from the
     * current content.
     */
    @Query(
        """
        SELECT kp.id AS knowledgePointId,
               kp.title AS knowledgePointTitle,
               s.title AS sectionTitle,
               ch.title AS chapterTitle,
               cp.contentVersion AS contentVersion
        FROM knowledge_point AS kp
        INNER JOIN section AS s ON s.id = kp.sectionId
        INNER JOIN chapter AS ch ON ch.id = s.chapterId
        INNER JOIN course AS c ON c.id = ch.courseId
        INNER JOIN content_package AS cp ON cp.packageId = c.packageId
        WHERE kp.id = :knowledgePointId
        LIMIT 1
        """,
    )
    suspend fun favoriteSource(knowledgePointId: String): FavoriteSourceRow?

    /**
     * Block source projection: content_block -> learning_card ->
     * knowledge_point -> section -> chapter -> course -> content_package.
     * Returns null when the block is missing from the current content.
     */
    @Query(
        """
        SELECT cb.id AS blockId,
               cb.type AS blockType,
               cb.text AS text,
               cb.itemsJson AS itemsJson,
               cb.language AS language,
               cb.code AS code,
               cb.caption AS caption,
               cb.headersJson AS headersJson,
               cb.rowsJson AS rowsJson,
               cb.style AS style,
               lc.id AS cardId,
               lc.title AS cardTitle,
               kp.id AS knowledgePointId,
               kp.title AS knowledgePointTitle,
               cp.contentVersion AS contentVersion
        FROM content_block AS cb
        INNER JOIN learning_card AS lc ON lc.id = cb.cardId
        INNER JOIN knowledge_point AS kp ON kp.id = lc.knowledgePointId
        INNER JOIN section AS s ON s.id = kp.sectionId
        INNER JOIN chapter AS ch ON ch.id = s.chapterId
        INNER JOIN course AS c ON c.id = ch.courseId
        INNER JOIN content_package AS cp ON cp.packageId = c.packageId
        WHERE cb.id = :blockId
        LIMIT 1
        """,
    )
    suspend fun blockSource(blockId: String): BlockSourceRow?
}

/** Favorite list / single row with LIVE current-anchor availability. */
data class FavoriteRow(
    val knowledgePointId: String,
    val knowledgePointTitleSnapshot: String,
    val sectionTitleSnapshot: String?,
    val chapterTitleSnapshot: String?,
    val contentVersion: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isCurrentAnchorAvailable: Boolean,
)

/** Note list / single row with LIVE current-anchor availability. */
data class NoteRow(
    val blockId: String,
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
    val isCurrentAnchorAvailable: Boolean,
)

/** Highlight list / single row with LIVE current-anchor availability. */
data class HighlightRow(
    val blockId: String,
    val knowledgePointId: String,
    val cardId: String,
    val knowledgePointTitleSnapshot: String,
    val cardTitleSnapshot: String,
    val blockTypeSnapshot: String,
    val blockTextSnapshot: String,
    val contentVersion: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isCurrentAnchorAvailable: Boolean,
)

/** Current-content projection for a favorite creation (P5-02 §9.1). */
data class FavoriteSourceRow(
    val knowledgePointId: String,
    val knowledgePointTitle: String,
    val sectionTitle: String?,
    val chapterTitle: String?,
    val contentVersion: String,
)

/** Current-content projection for a note / highlight creation (P5-02 §9.2). */
data class BlockSourceRow(
    val blockId: String,
    val blockType: String,
    val text: String?,
    val itemsJson: String?,
    val language: String?,
    val code: String?,
    val caption: String?,
    val headersJson: String?,
    val rowsJson: String?,
    val style: String?,
    val cardId: String,
    val cardTitle: String,
    val knowledgePointId: String,
    val knowledgePointTitle: String,
    val contentVersion: String,
)
