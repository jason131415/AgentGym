package com.jason.agentgym.domain.model

enum class MasteryBand(val label: String) {
    NOT_STARTED("未开始"),
    FOUNDATION("入门"),
    DEVELOPING("建立中"),
    CONSOLIDATING("巩固中"),
    HIGH("高掌握度"),
}

object MasteryBandClassifier {
    fun classify(score: Int): MasteryBand = when (score) {
        0 -> MasteryBand.NOT_STARTED
        in 1..39 -> MasteryBand.FOUNDATION
        in 40..69 -> MasteryBand.DEVELOPING
        in 70..89 -> MasteryBand.CONSOLIDATING
        in 90..100 -> MasteryBand.HIGH
        else -> throw IllegalArgumentException("Mastery score must be 0..100: $score")
    }
}

data class KnowledgeMapSnapshot(
    val courseId: String,
    val totalKnowledgePoints: Int,
    val averageMastery: Int,
    val chapters: List<KnowledgeMapChapter>,
)

data class KnowledgeMapChapter(
    val chapterId: String,
    val title: String,
    val sections: List<KnowledgeMapSection>,
)

data class KnowledgeMapSection(
    val sectionId: String,
    val title: String,
    val nodes: List<KnowledgeMapNode>,
)

data class KnowledgeMapNode(
    val knowledgePointId: String,
    val title: String,
    val summary: String,
    val readingStatus: KnowledgeProgressStatus,
    val masteryScore: Int,
    val masteryBand: MasteryBand,
    val prerequisiteIds: List<String>,
    val prerequisiteTitles: List<String>,
)

data class LearningStats(
    val totalKnowledgePoints: Int = 0,
    val startedKnowledgePoints: Int = 0,
    val completedKnowledgePoints: Int = 0,
    val averageMastery: Int = 0,
    val highMasteryKnowledgePoints: Int = 0,
    val checkpointAnsweredCount: Int = 0,
    val checkpointCorrectCount: Int = 0,
    val checkpointAccuracyPercent: Int? = null,
    val activeReviewSchedules: Int = 0,
    val completedReviewCycles: Int = 0,
    val totalStudyDurationMillis: Long = 0,
)

data class HomeLearningTarget(
    val knowledgePointId: String,
    val title: String,
    val summary: String,
    val status: KnowledgeProgressStatus,
    val estimatedMinutes: Int,
    val difficulty: String?,
    val masteryScore: Int,
    val chapterTitle: String = "",
    val sectionTitle: String = "",
)

data class HomeDashboard(
    val totalKnowledgePoints: Int,
    val completedKnowledgePoints: Int,
    val averageMastery: Int,
    val totalStudyDurationMillis: Long,
    val dueReviewCount: Int,
    val upcomingReviewCount: Int,
    val learningTarget: HomeLearningTarget?,
    /** AG-UI-01: ids whose reading is COMPLETED (drives station/step progress on home). */
    val completedKnowledgePointIds: Set<String> = emptySet(),
)
