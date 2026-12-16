package com.jason.agentgym.data.content.dto

import kotlinx.serialization.Serializable

/**
 * Strict content-package DTOs (P1-02).
 *
 * Field presence mirrors AgentGym_ContentPackage_Schema_V1.0.json exactly:
 *  - keys required by the schema are non-nullable here WITHOUT defaults, so a
 *    missing key fails deserialization (no silent default-filling);
 *  - keys optional in the schema are nullable / defaulted to null (or empty for
 *    optional arrays) and stay schema-faithful.
 *
 * Parsing is always done with `ignoreUnknownKeys = false` (schema declares
 * `additionalProperties: false` on every object).
 */
@Serializable
data class ContentPackageDto(
    val schemaVersion: String,
    val packageId: String,
    val contentVersion: String,
    val generatedAt: String? = null,
    val course: CourseDto,
    val chapters: List<ChapterDto>,
    val questions: List<QuestionDto>,
    val assets: List<AssetDto>? = null,
    val integrity: IntegrityDto? = null,
)

@Serializable
data class CourseDto(
    val id: String,
    val title: String,
    val language: String,
    val sourceRepository: String,
    val sourceBranch: String? = null,
    val license: String,
    val attribution: String? = null,
)

@Serializable
data class ChapterDto(
    val id: String,
    val title: String,
    val order: Int,
    val summary: String? = null,
    val sections: List<SectionDto>,
    /**
     * P4-01 (Content Package V1.1): multi-KP chapter test question ids, ordered.
     * V1.0 packages leave this absent (null) — a chapter without a chapter test.
     */
    val chapterTestQuestionIds: List<String>? = null,
)

@Serializable
data class SectionDto(
    val id: String,
    val title: String,
    val order: Int,
    val knowledgePoints: List<KnowledgePointDto>,
)

@Serializable
data class KnowledgePointDto(
    val id: String,
    val title: String,
    val summary: String,
    val estimatedMinutes: Int,
    val difficulty: String? = null,
    val prerequisiteIds: List<String>? = null,
    val tags: List<String>? = null,
    val cards: List<LearningCardDto>,
    val sourceRefs: List<SourceRefDto>,
)

@Serializable
data class LearningCardDto(
    val id: String,
    val title: String,
    val blocks: List<ContentBlockDto>,
    val checkpointQuestionIds: List<String>? = null,
)

@Serializable
data class ContentBlockDto(
    val type: String,
    val text: String? = null,
    val items: List<String>? = null,
    val language: String? = null,
    val code: String? = null,
    val assetId: String? = null,
    val caption: String? = null,
    val headers: List<String>? = null,
    val rows: List<List<String>>? = null,
    val style: String? = null,
)

@Serializable
data class QuestionDto(
    val id: String,
    val knowledgePointIds: List<String>,
    val type: String,
    val difficulty: String,
    val scenarioContext: String? = null,
    val stem: String,
    val options: List<QuestionOptionDto>,
    val correctOptionIds: List<String>,
    val explanation: String,
    val sourceRefs: List<SourceRefDto>,
    val reviewStatus: String,
    val reviewedBy: String? = null,
    val version: Int? = null,
    val shuffleOptions: Boolean? = null,
    val estimatedSeconds: Int? = null,
    val assessmentKey: String? = null,
)

@Serializable
data class QuestionOptionDto(
    val id: String,
    val text: String,
    /**
     * Content Package V1.2: explanation of the misconception behind this option
     * when it is a WRONG choice, shown in practice feedback. Null (or absent)
     * for the correct option and for V1.0/V1.1 packages.
     */
    val misconception: String? = null,
)

@Serializable
data class SourceRefDto(
    val repository: String,
    val path: String,
    val sourceSha: String,
    val headingPath: List<String>,
    val lineStart: Int? = null,
    val lineEnd: Int? = null,
    val url: String? = null,
    val attribution: String? = null,
    val license: String? = null,
)

@Serializable
data class AssetDto(
    val id: String,
    val type: String,
    val path: String,
    val sha256: String? = null,
)

@Serializable
data class IntegrityDto(
    val algorithm: String? = null,
    val payloadSha256: String? = null,
)
