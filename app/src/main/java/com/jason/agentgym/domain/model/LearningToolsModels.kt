package com.jason.agentgym.domain.model

/**
 * Learning Tools domain models (P5-02B). The UI consumes ONLY these — it never
 * sees Room entities and never parses itemsJson / headersJson / rowsJson itself
 * (the repository layer does that).
 *
 * `isCurrentAnchorAvailable` is computed LIVE against the CURRENT content:
 *  - Favorite: the same knowledgePointId exists in the current content.
 *  - Note / Highlight: content_block.id == blockId AND content_block.cardId ==
 *    cardId AND learning_card.knowledgePointId == knowledgePointId.
 * After a content replace the flag is recomputed / re-emitted automatically;
 * a false value means the item is historical content — the UI must mark it
 * "历史内容" and must NOT navigate to a nonexistent anchor (P5-02 §6 / §10).
 */

/** One favorited knowledge point (P5-02 §2). */
data class FavoriteItem(
    val knowledgePointId: String,
    val knowledgePointTitleSnapshot: String,
    val sectionTitleSnapshot: String?,
    val chapterTitleSnapshot: String?,
    val contentVersion: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isCurrentAnchorAvailable: Boolean,
)

/** One user note on a content block (P5-02 §3). */
data class NoteItem(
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

/** One block-level highlight (P5-02 §4). */
data class HighlightItem(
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
