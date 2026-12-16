package com.jason.agentgym.domain.model

/**
 * Minimal domain models for the Learn outline (P1-02). These are the only
 * course-facing models this phase needs; Room entities are never handed to the
 * UI directly.
 */
data class CourseSummary(
    val courseId: String,
    val title: String,
    val language: String,
    val sourceRepository: String,
    val sourceBranch: String?,
    val license: String,
    val attribution: String?,
)

/** One chapter with its sections and knowledge points, ordered. */
data class ChapterOutline(
    val chapterId: String,
    val title: String,
    val summary: String?,
    val orderIndex: Int,
    val sections: List<SectionOutline>,
)

data class SectionOutline(
    val sectionId: String,
    val title: String,
    val orderIndex: Int,
    val knowledgePoints: List<KnowledgePointSummary>,
)

data class KnowledgePointSummary(
    val knowledgePointId: String,
    val title: String,
    val summary: String,
    val estimatedMinutes: Int,
    val difficulty: String?,
    val orderIndex: Int,
)
