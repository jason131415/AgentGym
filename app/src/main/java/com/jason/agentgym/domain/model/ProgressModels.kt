package com.jason.agentgym.domain.model

/**
 * User learning progress domain models (P1-03).
 *
 * "阅读完成率 ≠ 掌握度": the only progress concept in this phase is READING
 * progress (未开始 / 学习中 / 已完成). The word mastery is deliberately absent —
 * masteryScore belongs to a later phase.
 */
enum class KnowledgeProgressStatus {
    NOT_STARTED,
    IN_PROGRESS,
    COMPLETED,
}

/**
 * Per-knowledge-point reading progress.
 *
 * A missing database row equals NOT_STARTED (the repository materializes a
 * default NOT_STARTED row for unknown knowledge points).
 */
data class KnowledgeProgress(
    val knowledgePointId: String,
    val status: KnowledgeProgressStatus,
    val firstStartedAt: Long?,
    val lastStudiedAt: Long?,
    val completedAt: Long?,
    val completedContentVersion: String?,
    val currentCardId: String?,
    val currentBlockIndex: Int?,
) {
    companion object {
        fun notStarted(knowledgePointId: String): KnowledgeProgress =
            KnowledgeProgress(
                knowledgePointId = knowledgePointId,
                status = KnowledgeProgressStatus.NOT_STARTED,
                firstStartedAt = null,
                lastStudiedAt = null,
                completedAt = null,
                completedContentVersion = null,
                currentCardId = null,
                currentBlockIndex = null,
            )
    }
}

/**
 * Dynamic chapter reading progress: completedKnowledgePoints /
 * totalKnowledgePoints. There is deliberately NO ChapterProgressEntity — this is
 * always computed from user_knowledge_progress + the content tree.
 */
data class ChapterReadingProgress(
    val chapterId: String,
    val completedKnowledgePoints: Int,
    val totalKnowledgePoints: Int,
) {
    /** 0.0f..1.0f; 0 when the chapter has no knowledge points. */
    val fraction: Float
        get() = if (totalKnowledgePoints == 0) 0f else completedKnowledgePoints.toFloat() / totalKnowledgePoints

    /** "0%" / "12.5%" / "50%" / "100%" — one decimal only when needed. */
    val percentLabel: String
        get() {
            val percent = fraction * 100
            return if (percent % 1.0 == 0.0) {
                "${percent.toInt()}%"
            } else {
                String.format(java.util.Locale.US, "%.1f%%", percent)
            }
        }
}

/** Aggregated view of one study session (user-event data). */
data class StudySessionSummary(
    val sessionId: String,
    val knowledgePointId: String,
    val cardId: String?,
    val startedAt: Long,
    val lastResumedAt: Long?,
    val endedAt: Long?,
    val durationMillis: Long,
)
