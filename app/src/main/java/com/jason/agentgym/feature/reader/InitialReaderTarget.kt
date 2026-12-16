package com.jason.agentgym.feature.reader

import com.jason.agentgym.domain.model.KnowledgePointDetail
import com.jason.agentgym.domain.model.ReaderPosition

/** A non-null invalid anchor explicitly overrides persisted reading position. */
internal fun resolveInitialReaderTarget(
    detail: KnowledgePointDetail,
    anchorBlockId: String?,
    restoredPosition: ReaderPosition,
): ReaderPosition {
    if (anchorBlockId == null) return restoredPosition
    detail.cards.forEach { card ->
        card.blocks.firstOrNull { it.id == anchorBlockId }?.let {
            return ReaderPosition(card.cardId, it.orderIndex)
        }
    }
    return ReaderPosition(null, null)
}
