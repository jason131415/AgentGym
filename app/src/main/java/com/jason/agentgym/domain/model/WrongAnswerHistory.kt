package com.jason.agentgym.domain.model

enum class WrongAnswerSource { CHECKPOINT, REVIEW, RANDOM_PRACTICE, CHAPTER_TEST }

data class WrongAnswerHistoryItem(
    val historyId: String,
    val answerId: String,
    val source: WrongAnswerSource,
    val questionId: String,
    /** Frozen answer/session content; current content is used only to resolve the practice action. */
    val questionStem: String?,
    val knowledgePointIds: List<String>,
    val knowledgePointTitles: List<String>,
    val contentVersion: String,
    val answeredAt: Long,
    val contextLabel: String,
    val questionAvailable: Boolean,
    val snapshot: HistoricalQuestionSnapshot? = null,
    val currentQuestionId: String? = null,
    val assessmentKey: String = questionId,
)

data class WrongAnswerHistory(
    val items: List<WrongAnswerHistoryItem>,
    val wrongEventCount: Int,
    val uniqueQuestionCount: Int,
)
