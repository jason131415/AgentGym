package com.jason.agentgym.data.repository

import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.dao.ContentSearchRow
import com.jason.agentgym.data.learningtools.ContentBlockSnapshotFormatter
import com.jason.agentgym.domain.model.LearningSearchResult
import com.jason.agentgym.domain.model.LearningSearchResultType
import com.jason.agentgym.domain.repository.LearningSearchRepository
import com.jason.agentgym.domain.repository.LearningToolsRepository
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class LearningSearchRepositoryImpl(
    private val contentDao: ContentDao,
    private val learningToolsRepository: LearningToolsRepository,
) : LearningSearchRepository {
    override suspend fun search(courseId: String, query: String): List<LearningSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return withContext(Dispatchers.Default) {
            val needle = trimmed.lowercase(Locale.ROOT)
            fun matches(text: String) = text.lowercase(Locale.ROOT).contains(needle)
            val rows = contentDao.searchCorpus(courseId)
            val ranked = mutableListOf<Pair<Int, LearningSearchResult>>()
            rows.groupBy { it.knowledgePointId }.values.forEach { group ->
                val row = group.first()
                when {
                    matches(row.knowledgePointTitle) -> ranked += 1 to row.result(
                        LearningSearchResultType.KNOWLEDGE_POINT, "kp:${row.knowledgePointId}",
                        row.knowledgePointTitle, trimmed, null, includeCard = false,
                    )
                    matches(row.knowledgePointSummary) -> ranked += 2 to row.result(
                        LearningSearchResultType.KNOWLEDGE_POINT, "kp:${row.knowledgePointId}",
                        row.knowledgePointSummary, trimmed, null, includeCard = false,
                    )
                }
            }
            rows.filter { it.cardId != null }.groupBy { it.cardId }.values.forEach { group ->
                val row = group.first()
                if (matches(row.cardTitle.orEmpty())) {
                    val firstBlock = group.filter { it.blockId != null }
                        .minWithOrNull(compareBy<ContentSearchRow> { it.blockOrder }.thenBy { it.blockId })
                    ranked += 2 to row.result(
                        LearningSearchResultType.CARD, "card:${row.cardId}", row.cardTitle.orEmpty(),
                        trimmed, firstBlock?.blockId,
                    ).copy(blockOrder = firstBlock?.blockOrder ?: 0)
                }
            }
            rows.filter { it.blockId != null }.distinctBy { it.blockId }.forEach { row ->
                val readable = ContentBlockSnapshotFormatter.format(
                    row.blockType.orEmpty(), row.text, row.itemsJson, row.code,
                    row.caption, row.headersJson, row.rowsJson,
                )
                if (matches(readable)) ranked += 3 to row.result(
                    LearningSearchResultType.CONTENT_BLOCK, "block:${row.blockId}",
                    readable, trimmed, row.blockId,
                )
            }
            val blocks = rows.filter { it.blockId != null }.associateBy { it.blockId }
            learningToolsRepository.observeNotes().first().filter { matches(it.noteText) }.forEach { note ->
                val current = blocks[note.blockId]?.takeIf {
                    it.cardId == note.cardId && it.knowledgePointId == note.knowledgePointId
                }
                val result = current?.result(
                    LearningSearchResultType.NOTE, "note:${note.blockId}", note.noteText, trimmed, note.blockId,
                ) ?: LearningSearchResult(
                    LearningSearchResultType.NOTE, "note:${note.blockId}", note.knowledgePointId,
                    note.knowledgePointTitleSnapshot, note.blockId,
                    "${note.cardTitleSnapshot} · ${searchSnippet(note.blockTextSnapshot, trimmed)}",
                    searchSnippet(note.noteText, trimmed), false,
                    Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE,
                )
                ranked += 4 to result.copy(updatedAt = note.updatedAt)
            }
            ranked.sortedWith { a, b ->
                val tier = a.first.compareTo(b.first)
                if (tier != 0) tier else {
                    val x = a.second
                    val y = b.second
                    if (x.type == LearningSearchResultType.NOTE &&
                        x.isCurrentAnchorAvailable != y.isCurrentAnchorAvailable) {
                        compareValues(y.isCurrentAnchorAvailable, x.isCurrentAnchorAvailable)
                    } else if (x.type == LearningSearchResultType.NOTE &&
                        !x.isCurrentAnchorAvailable && !y.isCurrentAnchorAvailable) {
                        compareValues(y.updatedAt, x.updatedAt).takeIf { it != 0 }
                            ?: compareValues(x.anchorBlockId, y.anchorBlockId)
                    } else naturalOrder.compare(x, y)
                }
            }.map { it.second }
        }
    }

    private fun ContentSearchRow.result(
        type: LearningSearchResultType, id: String, text: String, query: String,
        anchor: String?, includeCard: Boolean = true,
    ) = LearningSearchResult(
        type, id, knowledgePointId, knowledgePointTitle, anchor,
        listOfNotNull(chapterTitle, sectionTitle, cardTitle.takeIf { includeCard }).joinToString(" · "),
        searchSnippet(text, query), true, chapterOrder, sectionOrder, knowledgePointOrder,
        if (includeCard) cardOrder ?: 0 else 0, if (includeCard) blockOrder ?: 0 else 0,
    )

    private val naturalOrder = compareBy<LearningSearchResult> { it.chapterOrder }
        .thenBy { it.sectionOrder }.thenBy { it.knowledgePointOrder }.thenBy { it.cardOrder }
        .thenBy { it.blockOrder }.thenBy { it.stableResultId }
}

/** Context around the first match, cutting only at UTF-16 code point boundaries. */
internal fun searchSnippet(text: String, query: String, limit: Int = 160): String {
    if (text.length <= limit) return text
    val match = text.indexOf(query, ignoreCase = true).coerceAtLeast(0)
    var start = (match - limit / 3).coerceIn(0, (text.length - limit).coerceAtLeast(0))
    if (start > 0 && text[start].isLowSurrogate() && text[start - 1].isHighSurrogate()) start--
    var end = (start + limit).coerceAtMost(text.length)
    if (end < text.length && text[end - 1].isHighSurrogate() && text[end].isLowSurrogate()) end--
    return (if (start > 0) "…" else "") + text.substring(start, end) + (if (end < text.length) "…" else "")
}
