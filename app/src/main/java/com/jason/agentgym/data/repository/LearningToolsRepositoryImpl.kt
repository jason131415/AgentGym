package com.jason.agentgym.data.repository

import androidx.room3.withWriteTransaction
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.UserBlockHighlightEntity
import com.jason.agentgym.core.database.UserBlockNoteEntity
import com.jason.agentgym.core.database.UserKnowledgeFavoriteEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.learningtools.ContentBlockSnapshotFormatter
import com.jason.agentgym.data.learningtools.dao.BlockSourceRow
import com.jason.agentgym.data.learningtools.dao.FavoriteRow
import com.jason.agentgym.data.learningtools.dao.HighlightRow
import com.jason.agentgym.data.learningtools.dao.LearningToolsDao
import com.jason.agentgym.data.learningtools.dao.NoteRow
import com.jason.agentgym.domain.model.FavoriteItem
import com.jason.agentgym.domain.model.HighlightItem
import com.jason.agentgym.domain.model.NoteItem
import com.jason.agentgym.domain.repository.LearningToolsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * [LearningToolsRepository] backed by the three USER-owned v9 tables
 * (P5-02B §13–§17).
 *
 * Mutation semantics:
 *  - Every mutation runs inside a single `withWriteTransaction`: find existing
 *    row -> current-content snapshot lookup -> insert / update / delete are
 *    atomic, so a concurrent content replace can never produce an inconsistent
 *    snapshot.
 *  - `setFavorite(id, true)` / `setHighlight(id, true)` are idempotent: an
 *    existing row returns true WITHOUT touching createdAt (and without
 *    re-freezing a newer snapshot).
 *  - `setFavorite(id, false)` / `setHighlight(id, false)` / `deleteNote` delete
 *    whether or not the anchor still exists — historical records can always be
 *    removed; missing rows count as success.
 *  - `saveNote` rejects blank text (false, no create / no overwrite); a NEW
 *    note freezes the current block snapshot; an EXISTING note is edited by
 *    updating ONLY noteText + updatedAt (createdAt / anchors / snapshots /
 *    contentVersion preserved) even after the block was deleted.
 *
 * Observables map DAO rows (which LEFT JOIN the current content tables and
 * compute `isCurrentAnchorAvailable`) to domain models; Room re-emits
 * automatically after a content replace.
 */
@Singleton
class LearningToolsRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val learningToolsDao: LearningToolsDao,
    private val timeProvider: TimeProvider,
) : LearningToolsRepository {

    // ------------------------------ favorite ------------------------------

    override fun observeFavorite(knowledgePointId: String): Flow<FavoriteItem?> =
        learningToolsDao.observeFavorite(knowledgePointId).map { it?.toDomain() }

    override fun observeFavorites(): Flow<List<FavoriteItem>> =
        learningToolsDao.observeFavorites().map { rows -> rows.map { it.toDomain() } }

    override fun observeFavoriteCount(): Flow<Int> = learningToolsDao.observeFavoriteCount()

    override suspend fun setFavorite(knowledgePointId: String, favorite: Boolean): Boolean =
        database.withWriteTransaction {
            if (favorite) {
                // Idempotent re-favorite: keep the original createdAt AND the
                // original snapshot; never mutate an existing row.
                if (learningToolsDao.findFavorite(knowledgePointId) != null) {
                    true
                } else {
                    val source = learningToolsDao.favoriteSource(knowledgePointId)
                    if (source == null) {
                        // Current KP does not exist — no row can be created.
                        false
                    } else {
                        val now = timeProvider.nowMillis()
                        learningToolsDao.upsertFavorite(
                            UserKnowledgeFavoriteEntity(
                                knowledgePointId = source.knowledgePointId,
                                knowledgePointTitleSnapshot = source.knowledgePointTitle,
                                sectionTitleSnapshot = source.sectionTitle,
                                chapterTitleSnapshot = source.chapterTitle,
                                contentVersion = source.contentVersion,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        )
                        true
                    }
                }
            } else {
                // Historical favorites can always be removed; idempotent.
                learningToolsDao.deleteFavorite(knowledgePointId)
                true
            }
        }

    // -------------------------------- note --------------------------------

    override fun observeNote(blockId: String): Flow<NoteItem?> =
        learningToolsDao.observeNote(blockId).map { it?.toDomain() }

    override fun observeNotes(): Flow<List<NoteItem>> =
        learningToolsDao.observeNotes().map { rows -> rows.map { it.toDomain() } }

    override fun observeNoteCount(): Flow<Int> = learningToolsDao.observeNoteCount()

    override suspend fun saveNote(blockId: String, noteText: String): Boolean =
        database.withWriteTransaction {
            if (noteText.isBlank()) {
                // Blank is NEVER a delete and never overwrites an existing note.
                false
            } else {
                val existing = learningToolsDao.findNote(blockId)
                if (existing != null) {
                    // Edit: only noteText + updatedAt change; createdAt, anchor
                    // ids, snapshots and contentVersion are preserved.
                    learningToolsDao.updateNoteText(
                        blockId = blockId,
                        noteText = noteText,
                        updatedAt = timeProvider.nowMillis(),
                    )
                    true
                } else {
                    val source = learningToolsDao.blockSource(blockId)
                    if (source == null) {
                        // Current block does not exist — no new note can be created.
                        false
                    } else {
                        val now = timeProvider.nowMillis()
                        learningToolsDao.upsertNote(
                            UserBlockNoteEntity(
                                blockId = source.blockId,
                                knowledgePointId = source.knowledgePointId,
                                cardId = source.cardId,
                                knowledgePointTitleSnapshot = source.knowledgePointTitle,
                                cardTitleSnapshot = source.cardTitle,
                                blockTypeSnapshot = source.blockType,
                                blockTextSnapshot = source.toSnapshotText(),
                                noteText = noteText,
                                contentVersion = source.contentVersion,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        )
                        true
                    }
                }
            }
        }

    override suspend fun deleteNote(blockId: String) {
        database.withWriteTransaction {
            learningToolsDao.deleteNote(blockId)
        }
    }

    // ------------------------------ highlight ------------------------------

    override fun observeHighlight(blockId: String): Flow<HighlightItem?> =
        learningToolsDao.observeHighlight(blockId).map { it?.toDomain() }

    override fun observeHighlights(): Flow<List<HighlightItem>> =
        learningToolsDao.observeHighlights().map { rows -> rows.map { it.toDomain() } }

    override fun observeHighlightCount(): Flow<Int> = learningToolsDao.observeHighlightCount()

    override suspend fun setHighlight(blockId: String, highlighted: Boolean): Boolean =
        database.withWriteTransaction {
            if (highlighted) {
                // Idempotent re-highlight: keep the original createdAt and snapshot.
                if (learningToolsDao.findHighlight(blockId) != null) {
                    true
                } else {
                    val source = learningToolsDao.blockSource(blockId)
                    if (source == null) {
                        // Current block does not exist — no row can be created.
                        false
                    } else {
                        val now = timeProvider.nowMillis()
                        learningToolsDao.upsertHighlight(
                            UserBlockHighlightEntity(
                                blockId = source.blockId,
                                knowledgePointId = source.knowledgePointId,
                                cardId = source.cardId,
                                knowledgePointTitleSnapshot = source.knowledgePointTitle,
                                cardTitleSnapshot = source.cardTitle,
                                blockTypeSnapshot = source.blockType,
                                blockTextSnapshot = source.toSnapshotText(),
                                contentVersion = source.contentVersion,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        )
                        true
                    }
                }
            } else {
                // Historical highlights can always be removed; idempotent.
                learningToolsDao.deleteHighlight(blockId)
                true
            }
        }

    // ---- row -> domain mapping (Room entities never reach the UI / domain) ----

    private fun FavoriteRow.toDomain(): FavoriteItem =
        FavoriteItem(
            knowledgePointId = knowledgePointId,
            knowledgePointTitleSnapshot = knowledgePointTitleSnapshot,
            sectionTitleSnapshot = sectionTitleSnapshot,
            chapterTitleSnapshot = chapterTitleSnapshot,
            contentVersion = contentVersion,
            createdAt = createdAt,
            updatedAt = updatedAt,
            isCurrentAnchorAvailable = isCurrentAnchorAvailable,
        )

    private fun NoteRow.toDomain(): NoteItem =
        NoteItem(
            blockId = blockId,
            knowledgePointId = knowledgePointId,
            cardId = cardId,
            knowledgePointTitleSnapshot = knowledgePointTitleSnapshot,
            cardTitleSnapshot = cardTitleSnapshot,
            blockTypeSnapshot = blockTypeSnapshot,
            blockTextSnapshot = blockTextSnapshot,
            noteText = noteText,
            contentVersion = contentVersion,
            createdAt = createdAt,
            updatedAt = updatedAt,
            isCurrentAnchorAvailable = isCurrentAnchorAvailable,
        )

    private fun HighlightRow.toDomain(): HighlightItem =
        HighlightItem(
            blockId = blockId,
            knowledgePointId = knowledgePointId,
            cardId = cardId,
            knowledgePointTitleSnapshot = knowledgePointTitleSnapshot,
            cardTitleSnapshot = cardTitleSnapshot,
            blockTypeSnapshot = blockTypeSnapshot,
            blockTextSnapshot = blockTextSnapshot,
            contentVersion = contentVersion,
            createdAt = createdAt,
            updatedAt = updatedAt,
            isCurrentAnchorAvailable = isCurrentAnchorAvailable,
        )

    private fun BlockSourceRow.toSnapshotText(): String =
        ContentBlockSnapshotFormatter.format(
            type = blockType,
            text = text,
            itemsJson = itemsJson,
            code = code,
            caption = caption,
            headersJson = headersJson,
            rowsJson = rowsJson,
        )
}
