package com.jason.agentgym.domain.model

/**
 * AG-BEG-03 learning paths (初学者推荐路径 / 完整知识路径).
 *
 * The recommended path is a curated ordering over the SAME knowledge points,
 * exercises and learning records as the full chapter path — it never duplicates
 * content, it only re-orders and groups it into units and marks optional
 * (选读) stops. Both modes are pure presentation over shared data.
 */
data class LearningPath(
    val title: String,
    val description: String,
    val units: List<LearningPathUnit>,
) {
    /** Every knowledge point id in path order (required first within a unit, optional after). */
    val orderedKnowledgePointIds: List<String> by lazy {
        units.flatMap { it.requiredKnowledgePointIds + it.optionalKnowledgePointIds }
    }
}

data class LearningPathUnit(
    val id: String,
    val title: String,
    val summary: String,
    val requiredKnowledgePointIds: List<String>,
    val optionalKnowledgePointIds: List<String>,
)

/** A resolved path stop: knowledge point content + path-specific display fields. */
data class LearningPathStop(
    val knowledgePointId: String,
    val title: String,
    val summary: String,
    val estimatedMinutes: Int,
    val difficulty: String?,
    val optional: Boolean,
    val chapterTitle: String,
    val readingStatus: KnowledgeProgressStatus,
    val masteryScore: Int,
)

/** A recommended-path unit with its stops resolved against current content + progress. */
data class LearningPathUnitProgress(
    val unit: LearningPathUnit,
    val stops: List<LearningPathStop>,
) {
    val completedStops: Int get() = stops.count { it.readingStatus == KnowledgeProgressStatus.COMPLETED }
    val totalStops: Int get() = stops.size
}

/** Which ordering the home "继续学习" target and the Learn list follow. */
enum class LearningPathMode(val label: String) {
    RECOMMENDED("推荐路径"),
    FULL("完整课程");

    companion object {
        fun fromStorage(value: String?): LearningPathMode =
            entries.firstOrNull { it.name == value } ?: RECOMMENDED
    }
}
