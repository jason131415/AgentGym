package com.jason.agentgym.domain.repository

import com.jason.agentgym.domain.model.FavoriteItem
import com.jason.agentgym.domain.model.HighlightItem
import com.jason.agentgym.domain.model.NoteItem
import kotlinx.coroutines.flow.Flow

/**
 * Learning Tools repository (P5-02B) — favorites / notes / highlights.
 *
 * User-data contract (SSOT §6 / §8):
 *  - Records are USER-OWNED: a course content replace / contentVersion update
 *    NEVER deletes them and NEVER rewrites their snapshots.
 *  - Mutations are idempotent; disabling / deleting works even when the anchor
 *    no longer exists in the current content, so historical records can always
 *    be cleaned up.
 *
 * Boolean returns:
 *  - `true`  = the request was applied (create / update / delete / idempotent no-op).
 *  - `false` = the record could NOT be created because the current anchor does
 *    not exist, or the note text is illegal (blank). A false never creates or
 *    overwrites anything.
 */
interface LearningToolsRepository {

    // ------------------------------ favorite ------------------------------

    /** One favorite for a KP, or null; availability live against current content. */
    fun observeFavorite(knowledgePointId: String): Flow<FavoriteItem?>

    /** All favorites, most recently updated first (updatedAt DESC, id ASC). */
    fun observeFavorites(): Flow<List<FavoriteItem>>

    /** Number of favorites (reactive). */
    fun observeFavoriteCount(): Flow<Int>

    /**
     * Toggle a favorite.
     *  - `favorite = true` : idempotent when already favorited (createdAt kept).
     *    When absent, the CURRENT content snapshot is frozen; a missing KP
     *    returns false and creates nothing.
     *  - `favorite = false`: removes the row whether or not the KP still exists
     *    in the current content; idempotent (missing row counts as success).
     */
    suspend fun setFavorite(knowledgePointId: String, favorite: Boolean): Boolean

    // -------------------------------- note --------------------------------

    /** One note for a block, or null; availability live against current content. */
    fun observeNote(blockId: String): Flow<NoteItem?>

    /** All notes, most recently updated first (updatedAt DESC, id ASC). */
    fun observeNotes(): Flow<List<NoteItem>>

    /** Number of notes (reactive). */
    fun observeNoteCount(): Flow<Int>

    /**
     * Create or edit one note.
     *  - Blank `noteText` is rejected (false) and NEVER treated as a delete —
     *    an existing note is never overwritten by a blank.
     *  - New note: the CURRENT content block must exist (snapshot frozen);
     *    a missing block returns false.
     *  - Existing note: ONLY `noteText` + `updatedAt` change. createdAt, anchor
     *    ids, snapshot fields and contentVersion are preserved — the user can
     *    keep editing a historical note even after its block was deleted.
     */
    suspend fun saveNote(blockId: String, noteText: String): Boolean

    /** Delete a note; idempotent whether or not the block still exists. */
    suspend fun deleteNote(blockId: String)

    // ------------------------------ highlight ------------------------------

    /** One highlight for a block, or null; availability live against current content. */
    fun observeHighlight(blockId: String): Flow<HighlightItem?>

    /** All highlights, most recently updated first (updatedAt DESC, id ASC). */
    fun observeHighlights(): Flow<List<HighlightItem>>

    /** Number of highlights (reactive). */
    fun observeHighlightCount(): Flow<Int>

    /**
     * Toggle a block highlight.
     *  - `highlighted = true` : idempotent when already highlighted (createdAt
     *    kept). When absent, the CURRENT content snapshot is frozen; a missing
     *    block returns false and creates nothing.
     *  - `highlighted = false`: removes the row whether or not the block still
     *    exists in the current content; idempotent.
     */
    suspend fun setHighlight(blockId: String, highlighted: Boolean): Boolean
}
