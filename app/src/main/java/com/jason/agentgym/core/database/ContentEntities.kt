package com.jason.agentgym.core.database

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Formal Room3 content tables (P1-02).
 *
 * This replaces the P1-01 TEMP INFRA placeholder. Every table below maps 1:1 to
 * the P0-03 Content Package contract:
 *
 * | Table                    | P0-03 object                       |
 * |--------------------------|------------------------------------|
 * | content_package          | package + integrity metadata       |
 * | course / chapter / section / knowledge_point | course tree      |
 * | learning_card / content_block               | card blocks        |
 * | card_checkpoint_question | card -> question checkpoint refs   |
 * | question / question_option / question_knowledge_point | question     |
 * | knowledge_point_prerequisite / knowledge_point_tag | KP edges       |
 * | source_ref               | polymorphic source refs            |
 * | asset                    | package assets                     |
 *
 * Naming rules:
 *  - ContentBlock / SourceRef have no JSON id: ids are generated deterministically
 *    at import time (see ContentPackageMapper), never random UUIDs.
 *  - Array-ordered objects (KnowledgePoint / LearningCard / ContentBlock /
 *    QuestionOption / SourceRef / refs) get an `orderIndex` derived from the JSON
 *    array position. UI queries MUST order by `orderIndex` explicitly.
 */
@Entity(tableName = "content_package")
data class ContentPackageEntity(
    @PrimaryKey val packageId: String,
    val schemaVersion: String,
    val contentVersion: String,
    val generatedAt: String?,
    val courseId: String,
    val payloadSha256: String,
    val importedAt: Long,
    val lastBundledPayloadSha256: String? = null,
)

@Entity(
    tableName = "course",
    indices = [Index(value = ["packageId"], name = "idx_course_package")],
    foreignKeys = [
        ForeignKey(
            entity = ContentPackageEntity::class,
            parentColumns = ["packageId"],
            childColumns = ["packageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CourseEntity(
    @PrimaryKey val id: String,
    val packageId: String,
    val title: String,
    val language: String,
    val sourceRepository: String,
    val sourceBranch: String?,
    val license: String,
    val attribution: String?,
)

@Entity(
    tableName = "chapter",
    indices = [Index(value = ["courseId"], name = "idx_chapter_course")],
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ChapterEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val orderIndex: Int,
    val title: String,
    val summary: String?,
)

@Entity(
    tableName = "section",
    indices = [Index(value = ["chapterId"], name = "idx_section_chapter")],
    foreignKeys = [
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SectionEntity(
    @PrimaryKey val id: String,
    val chapterId: String,
    val orderIndex: Int,
    val title: String,
)

@Entity(
    tableName = "knowledge_point",
    indices = [Index(value = ["sectionId"], name = "idx_knowledge_point_section")],
    foreignKeys = [
        ForeignKey(
            entity = SectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sectionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class KnowledgePointEntity(
    @PrimaryKey val id: String,
    val sectionId: String,
    val orderIndex: Int,
    val title: String,
    val summary: String,
    val estimatedMinutes: Int,
    val difficulty: String?,
)

/** knowledge_point -> knowledge_point prerequisite edges. */
@Entity(
    tableName = "knowledge_point_prerequisite",
    primaryKeys = ["knowledgePointId", "prerequisiteId"],
    indices = [Index(value = ["prerequisiteId"], name = "idx_kp_prerequisite_prereq")],
    foreignKeys = [
        ForeignKey(
            entity = KnowledgePointEntity::class,
            parentColumns = ["id"],
            childColumns = ["knowledgePointId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = KnowledgePointEntity::class,
            parentColumns = ["id"],
            childColumns = ["prerequisiteId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class KnowledgePointPrerequisiteEntity(
    val knowledgePointId: String,
    val prerequisiteId: String,
    val orderIndex: Int,
)

/** knowledge_point -> tag edges. */
@Entity(
    tableName = "knowledge_point_tag",
    primaryKeys = ["knowledgePointId", "tag"],
    foreignKeys = [
        ForeignKey(
            entity = KnowledgePointEntity::class,
            parentColumns = ["id"],
            childColumns = ["knowledgePointId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class KnowledgePointTagEntity(
    val knowledgePointId: String,
    val tag: String,
    val orderIndex: Int,
)

@Entity(
    tableName = "learning_card",
    indices = [Index(value = ["knowledgePointId"], name = "idx_learning_card_kp")],
    foreignKeys = [
        ForeignKey(
            entity = KnowledgePointEntity::class,
            parentColumns = ["id"],
            childColumns = ["knowledgePointId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class LearningCardEntity(
    @PrimaryKey val id: String,
    val knowledgePointId: String,
    val orderIndex: Int,
    val title: String,
)

@Entity(
    tableName = "content_block",
    indices = [Index(value = ["cardId"], name = "idx_content_block_card")],
    foreignKeys = [
        ForeignKey(
            entity = LearningCardEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ContentBlockEntity(
    @PrimaryKey val id: String,
    val cardId: String,
    val orderIndex: Int,
    val type: String,
    val text: String?,
    val itemsJson: String?,
    val language: String?,
    val code: String?,
    val assetId: String?,
    val caption: String?,
    val headersJson: String?,
    val rowsJson: String?,
    val style: String?,
)

/** card -> question checkpoint refs (one row per referenced question). */
@Entity(
    tableName = "card_checkpoint_question",
    primaryKeys = ["cardId", "questionId"],
    indices = [Index(value = ["questionId"], name = "idx_card_checkpoint_question")],
    foreignKeys = [
        ForeignKey(
            entity = LearningCardEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["questionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CardCheckpointQuestionEntity(
    val cardId: String,
    val questionId: String,
    val orderIndex: Int,
)

/**
 * chapter -> chapter test question refs (P4-01, Content Package V1.1).
 *
 * Content-owned data (same contract as card_checkpoint_question): both ends are
 * content rows with CASCADE foreign keys, so a chapter or question removal on a
 * content replace removes the ref row with it. A chapter test question is a
 * multi-KP question (>= 2 knowledgePointIds, all within the chapter) validated at
 * import time; it is STRICTLY isolated from CHECKPOINT questions (never appears
 * in any learningCard.checkpointQuestionIds).
 */
@Entity(
    tableName = "chapter_test_question",
    primaryKeys = ["chapterId", "questionId"],
    indices = [Index(value = ["questionId"], name = "idx_chapter_test_question")],
    foreignKeys = [
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["questionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ChapterTestQuestionEntity(
    val chapterId: String,
    val questionId: String,
    /** Strict question order for the chapter test — never random, P4-01 §11. */
    val orderIndex: Int,
)

@Entity(tableName = "question")
data class QuestionEntity(
    @PrimaryKey val id: String,
    val type: String,
    val difficulty: String,
    val scenarioContext: String?,
    val stem: String,
    val explanation: String,
    val reviewStatus: String,
    val reviewedBy: String?,
    val version: Int?,
    val shuffleOptions: Boolean?,
    val estimatedSeconds: Int?,
    @androidx.room3.ColumnInfo(defaultValue = "''")
    val assessmentKey: String = id,
)

@Entity(
    tableName = "question_option",
    primaryKeys = ["questionId", "optionId"],
    foreignKeys = [
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["questionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class QuestionOptionEntity(
    val questionId: String,
    val optionId: String,
    val orderIndex: Int,
    val text: String,
    val isCorrect: Boolean,
    /**
     * AG-BEG-02 (Content Package V1.2): misconception explanation behind this
     * option when it is a WRONG choice; null for correct options and legacy packs.
     */
    val misconception: String? = null,
)

/** question -> knowledge_point refs. */
@Entity(
    tableName = "question_knowledge_point",
    primaryKeys = ["questionId", "knowledgePointId"],
    indices = [Index(value = ["knowledgePointId"], name = "idx_question_knowledge_point_kp")],
    foreignKeys = [
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["questionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = KnowledgePointEntity::class,
            parentColumns = ["id"],
            childColumns = ["knowledgePointId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class QuestionKnowledgePointEntity(
    val questionId: String,
    val knowledgePointId: String,
    val orderIndex: Int,
)

/**
 * Polymorphic source refs: ownerType is "knowledgePoint" or "question",
 * ownerId is the owning knowledge point / question id. No single FK is possible
 * because owners span two tables; referential integrity is enforced by the
 * business validator at import time.
 */
@Entity(tableName = "source_ref")
data class SourceRefEntity(
    @PrimaryKey val id: String,
    val ownerType: String,
    val ownerId: String,
    val orderIndex: Int,
    val repository: String,
    val path: String,
    val sourceSha: String,
    val headingPathJson: String,
    val lineStart: Int?,
    val lineEnd: Int?,
    val url: String?,
    val attribution: String?,
    val license: String?,
)

@Entity(tableName = "asset")
data class AssetEntity(
    @PrimaryKey val id: String,
    val type: String,
    val path: String,
    val sha256: String?,
)
