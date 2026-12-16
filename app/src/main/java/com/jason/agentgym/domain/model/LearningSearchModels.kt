package com.jason.agentgym.domain.model

enum class LearningSearchResultType { KNOWLEDGE_POINT, CARD, CONTENT_BLOCK, NOTE }

/** UI-safe result from current course content or a user-owned note. */
data class LearningSearchResult(
    val type: LearningSearchResultType,
    val stableResultId: String,
    val knowledgePointId: String,
    val knowledgePointTitle: String,
    val anchorBlockId: String?,
    val contextText: String,
    val snippet: String,
    val isCurrentAnchorAvailable: Boolean,
    val chapterOrder: Int,
    val sectionOrder: Int,
    val knowledgePointOrder: Int,
    val cardOrder: Int,
    val blockOrder: Int,
    val updatedAt: Long? = null,
)
