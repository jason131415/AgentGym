package com.jason.agentgym.data.content.dao

/** Read-only bounded projection; LEFT JOIN preserves KPs/cards with no blocks. */
data class ContentSearchRow(
    val chapterId: String,
    val chapterTitle: String,
    val chapterOrder: Int,
    val sectionId: String,
    val sectionTitle: String,
    val sectionOrder: Int,
    val knowledgePointId: String,
    val knowledgePointTitle: String,
    val knowledgePointSummary: String,
    val knowledgePointOrder: Int,
    val cardId: String?,
    val cardTitle: String?,
    val cardOrder: Int?,
    val blockId: String?,
    val blockOrder: Int?,
    val blockType: String?,
    val text: String?,
    val itemsJson: String?,
    val code: String?,
    val caption: String?,
    val headersJson: String?,
    val rowsJson: String?,
    val style: String?,
)
