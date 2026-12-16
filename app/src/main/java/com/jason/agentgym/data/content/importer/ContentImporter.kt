package com.jason.agentgym.data.content.importer

import androidx.room3.RoomDatabase
import androidx.room3.withWriteTransaction
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.parser.CanonicalSha256
import com.jason.agentgym.data.content.parser.ContentPackageParser
import com.jason.agentgym.data.content.validator.ContentPackageValidator

/**
 * Imports a content package with the P1-02 pipeline (task §14):
 *
 *  Read raw JSON
 *   -> strict deserialize (parser)
 *   -> integrity validation (canonical SHA-256 vs declared payloadSha256)
 *   -> business validation (validator)
 *   -> DTO -> Entity mapping (deterministic ids / orderIndex)
 *   -> Room write transaction (atomic: any failure leaves the DB unchanged)
 *   -> ContentPackage metadata row
 *   -> ready
 *
 * Idempotency (task §16): re-importing the exact same
 * `packageId + contentVersion + payloadSha256` returns [ContentImportResult.AlreadyCurrent]
 * and writes nothing, so row counts never grow.
 *
 * New content version (task §17): a different contentVersion for an existing
 * package replaces the whole course inside the SAME transaction (delete all old
 * rows, insert the new set). Stable ids are preserved because they are derived
 * from the JSON, not from the database.
 */
class ContentImporter(
    private val database: RoomDatabase,
    private val dao: ContentDao,
    /**
     * P4-01 (Content Package V1.1): writes the chapter_test_question refs.
     * Nullable so the P1-P3 legacy-schema migration tests keep constructing
     * ContentImporter with only the content DAO — those packages carry no
     * chapterTestQuestionIds anyway. Production and V1.1 tests pass it.
     */
    private val chapterTestDao: com.jason.agentgym.data.chaptertest.dao.ChapterTestDao? = null,
    private val parser: ContentPackageParser = ContentPackageParser(),
    private val validator: ContentPackageValidator = ContentPackageValidator(),
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {

    suspend fun import(rawJson: String): ContentImportResult {
        val parsed = try {
            parser.parse(rawJson)
        } catch (t: Throwable) {
            return ContentImportResult.MalformedPackage(cause = t)
        }
        val dto = parsed.dto

        if (dto.schemaVersion !in SUPPORTED_SCHEMA_VERSIONS) {
            return ContentImportResult.UnsupportedSchema(schemaVersion = dto.schemaVersion)
        }

        // Integrity: canonical payload SHA-256 must equal the declared hash.
        val actualSha256 = try {
            CanonicalSha256.of(parsed.jsonElement)
        } catch (t: Throwable) {
            return ContentImportResult.MalformedPackage(cause = t)
        }
        val expectedSha256 = dto.integrity?.payloadSha256
            ?: return ContentImportResult.InvalidPackage(
                errors = listOf(com.jason.agentgym.data.content.validator.ContentValidationError.MissingIntegrity),
            )
        if (actualSha256 != expectedSha256) {
            return ContentImportResult.IntegrityMismatch(expected = expectedSha256, actual = actualSha256)
        }

        val validationErrors = validator.validate(dto)
        if (validationErrors.isNotEmpty()) {
            return ContentImportResult.InvalidPackage(errors = validationErrors)
        }

        val data = ContentPackageMapper.map(
            dto = dto,
            payloadSha256 = expectedSha256,
            importedAt = nowMillis(),
        )

        return try {
            database.withWriteTransaction {
                if (database is AppDatabase) for (question in data.questions) {
                    val owners = data.questionKnowledgePoints.filter { it.questionId == question.id }.sortedBy { it.knowledgePointId }.map { it.knowledgePointId }
                    val ownerJson = com.jason.agentgym.data.content.util.StringListCodec.encode(owners)
                    val old = database.lineageDao().find(question.id)
                    require(old == null || (old.assessmentKey == question.assessmentKey && old.knowledgePointIdsJson == ownerJson)) { "Question identity or learning target changed: ${question.id}" }
                    require(database.lineageDao().members(question.assessmentKey).all { it.knowledgePointIdsJson == ownerJson }) { "Lineage crossed learning targets: ${question.assessmentKey}" }
                    database.lineageDao().insert(com.jason.agentgym.core.database.QuestionLineageEntity(question.id, question.assessmentKey, ownerJson))
                }
                val existing = dao.findPackage(dto.packageId)
                val previousKnowledgePointIds = existing?.let { dao.knowledgePointIdsForCourse(it.courseId) }.orEmpty()
                if (existing != null) {
                    if (existing.contentVersion == dto.contentVersion &&
                        existing.payloadSha256 == expectedSha256
                    ) {
                        return@withWriteTransaction ContentImportResult.AlreadyCurrent(
                            packageId = dto.packageId,
                            contentVersion = dto.contentVersion,
                        )
                    }
                    // New content version: replace the whole course in this same transaction.
                    replaceCourse(packageId = dto.packageId, courseId = existing.courseId)
                }
                writeAll(data.copy(packageEntity = data.packageEntity.copy(lastBundledPayloadSha256 = existing?.lastBundledPayloadSha256)))
                if (database is AppDatabase) {
                    val review = database.reviewDao()
                    val updater = com.jason.agentgym.data.mastery.MasteryUpdater(dao, database.learningProgressDao(), database.practiceDao(), review, database.masteryDao())
                    for (kpId in (previousKnowledgePointIds + data.knowledgePoints.map { it.id }).distinct()) {
                        review.findSchedulesForKnowledgePoint(kpId).forEach { schedule ->
                            dao.currentQuestionForLineage(kpId, schedule.assessmentKey)?.let { current ->
                                if (current.id != schedule.questionId) review.upsertSchedule(schedule.copy(questionId = current.id))
                            }
                        }
                        if (existing != null) updater.recalculate(kpId, nowMillis())
                    }
                }
                ContentImportResult.Imported(
                    packageId = dto.packageId,
                    contentVersion = dto.contentVersion,
                )
            }
        } catch (t: Throwable) {
            // withWriteTransaction rolls back automatically; nothing partial survives.
            ContentImportResult.StorageFailure(cause = t)
        }
    }

    private suspend fun replaceCourse(packageId: String, courseId: String) {
        // Source refs first: the question-owner branch is resolved through
        // question_knowledge_point (P4-01 §13) so BOTH checkpoint questions and
        // chapter-test-only questions are removed — the old
        // card_checkpoint_question-only path would orphan chapter test questions.
        dao.deleteSourceRefsForCourse(courseId)
        // Question deletion cascades to question_option /
        // question_knowledge_point / card_checkpoint_question /
        // chapter_test_question rows (their questionId FK is CASCADE).
        dao.deleteQuestionsForCourse(courseId)
        dao.deleteQuestionOptionsForCourse(courseId)
        // course delete cascades: chapter -> section -> knowledge point ->
        // learning card -> content block / checkpoint / tags / prerequisites /
        // chapter_test_question refs.
        dao.deleteCourse(courseId)
        dao.deletePackage(packageId)
        dao.deleteAllAssets()
    }

    private suspend fun writeAll(data: ImportData) {
        dao.insertPackage(data.packageEntity)
        dao.insertCourse(data.courseEntity)
        dao.insertChapters(data.chapters)
        dao.insertSections(data.sections)
        dao.insertKnowledgePoints(data.knowledgePoints)
        dao.insertPrerequisites(data.prerequisites)
        dao.insertTags(data.tags)
        dao.insertCards(data.learningCards)
        dao.insertBlocks(data.contentBlocks)
        // Questions (and their options / KP refs) must exist before checkpoint
        // refs reference them (card_checkpoint_question.questionId is an FK).
        dao.insertQuestions(data.questions)
        dao.insertOptions(data.questionOptions)
        dao.insertQuestionKnowledgePoints(data.questionKnowledgePoints)
        dao.insertCheckpointRefs(data.checkpointRefs)
        // P4-01 (V1.1): chapter test refs reference questions, so they are
        // written after the question rows. Null chapterTestDao (legacy-schema
        // tests) implies no V1.1 refs to write.
        chapterTestDao?.insertChapterTestRefs(data.chapterTestRefs)
        dao.insertSourceRefs(data.sourceRefs)
        dao.insertAssets(data.assets)
    }

    private companion object {
        /**
         * P4-01: both Content Package V1.0 and V1.1 are importable. V1.0
         * chapters carry no chapterTestQuestionIds (null -> no chapter test);
         * V1.1 adds the optional chapter test refs. AG-BEG-02 (V1.2) adds the
         * optional question-option `misconception`; V1.0/V1.1 packs still
         * import unchanged (the field is simply absent).
         */
        val SUPPORTED_SCHEMA_VERSIONS = setOf("1.0", "1.1", "1.2")
    }
}
