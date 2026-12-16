package com.jason.agentgym.domain.model

/**
 * Reader domain models (P1-03). The UI consumes only these — it never sees Room
 * entities and never parses itemsJson / headersJson / rowsJson / headingPathJson
 * itself (the repository layer does that).
 */

/** ContentBlock types the reader must render (P1-03 §26). */
enum class ContentBlockType {
    PARAGRAPH,
    BULLET_LIST,
    NUMBERED_LIST,
    /** AG-BEG-02 (Content Package V1.2): in-card section heading. */
    HEADING,
    CALLOUT,
    CODE,
    TABLE,
    /** Unknown types must render safely (fallback), never crash. */
    UNKNOWN;

    companion object {
        /** Maps the storage string to a type; anything unexpected -> UNKNOWN. */
        fun fromStorage(value: String): ContentBlockType =
            when (value) {
                "paragraph" -> PARAGRAPH
                "bullet_list" -> BULLET_LIST
                "numbered_list" -> NUMBERED_LIST
                "heading" -> HEADING
                "callout" -> CALLOUT
                "code" -> CODE
                "table" -> TABLE
                else -> UNKNOWN
            }
    }
}

/** One parsed content block (complex JSON fields already decoded). */
data class ContentBlock(
    val id: String,
    val cardId: String,
    val orderIndex: Int,
    val type: ContentBlockType,
    val text: String?,
    val items: List<String>,
    val language: String?,
    val code: String?,
    val caption: String?,
    val headers: List<String>,
    val rows: List<List<String>>,
    val style: String?,
)

/** One learning card with its blocks, ordered by orderIndex. */
data class LearningCardDetail(
    val cardId: String,
    val knowledgePointId: String,
    val orderIndex: Int,
    val title: String,
    val blocks: List<ContentBlock>,
)

/** Source reference (教材出处) for a knowledge point. */
data class SourceRef(
    val id: String,
    val orderIndex: Int,
    val repository: String,
    val path: String,
    val headingPath: List<String>,
    val lineStart: Int?,
    val lineEnd: Int?,
    val url: String?,
    val attribution: String?,
    val license: String?,
)

/** Everything the reader needs for one knowledge point, ordered. */
data class KnowledgePointDetail(
    val knowledgePointId: String,
    val title: String,
    val summary: String,
    val estimatedMinutes: Int,
    val difficulty: String?,
    val cards: List<LearningCardDetail>,
    val sourceRefs: List<SourceRef>,
)

/** Where to restore the reading position inside the reader. */
data class ReaderPosition(
    val cardId: String?,
    val blockIndex: Int?,
)
