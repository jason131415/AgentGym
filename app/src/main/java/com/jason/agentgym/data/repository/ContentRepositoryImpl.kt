package com.jason.agentgym.data.repository

import android.content.Context
import com.jason.agentgym.core.database.ContentBlockEntity
import com.jason.agentgym.core.database.CourseEntity
import com.jason.agentgym.core.database.KnowledgePointEntity
import com.jason.agentgym.core.database.LearningCardEntity
import com.jason.agentgym.core.database.SourceRefEntity
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.domain.model.ChapterOutline
import com.jason.agentgym.domain.model.ContentBlock
import com.jason.agentgym.domain.model.ContentBlockType
import com.jason.agentgym.domain.model.CourseSummary
import com.jason.agentgym.domain.model.KnowledgePointDetail
import com.jason.agentgym.domain.model.KnowledgePointSummary
import com.jason.agentgym.domain.model.LearningCardDetail
import com.jason.agentgym.domain.model.SectionOutline
import com.jason.agentgym.domain.model.SourceRef
import com.jason.agentgym.domain.repository.ContentRepository
import com.jason.agentgym.domain.repository.MasteryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * [ContentRepository] backed by the bundled assets + Room3 content tables.
 *
 * - The bundled pack is shipped as an app asset; importing is fully offline.
 * - Observables are assembled from per-table flows with explicit
 *   `ORDER BY orderIndex`; the UI consumes only domain models.
 * - Complex block fields (itemsJson / headersJson / rowsJson / headingPathJson)
 *   are decoded here, never in the UI.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ContentRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val contentDao: ContentDao,
    private val contentImporter: ContentImporter,
    private val masteryRepository: MasteryRepository? = null,
) : ContentRepository {

    private val stringListJson = Json
    private val stringListSerializer = ListSerializer(String.serializer())
    private val stringMatrixSerializer = ListSerializer(ListSerializer(String.serializer()))

    override suspend fun ensureBundledContent(): ContentImportResult {
        val json = readBundledAsset() ?: return ContentImportResult.BundledAssetMissing(BUNDLED_ASSET_PATH)
        val bundled = com.jason.agentgym.data.content.parser.ContentPackageParser().parse(json).dto
        val bundledHash = requireNotNull(bundled.integrity?.payloadSha256)
        val existing = contentDao.findPackage(bundled.packageId)
        // Apply each shipped bundle revision once. Restarting the same app must not downgrade
        // a later explicitly imported content revision (including lineage replacements).
        val result = if (existing != null && existing.lastBundledPayloadSha256 == bundledHash) {
            ContentImportResult.AlreadyCurrent(existing.packageId, existing.contentVersion)
        } else {
            contentImporter.import(json).also { imported ->
                if (imported is ContentImportResult.Imported || imported is ContentImportResult.AlreadyCurrent) {
                    contentDao.recordBundledImport(bundled.packageId, bundledHash)
                }
            }
        }
        if (result is ContentImportResult.Imported || result is ContentImportResult.AlreadyCurrent) {
            // Repair missing/version-stale/reading-stale derived snapshots after bootstrap.
            // Consistent snapshots and user-owned facts remain unchanged.
            try {
                masteryRepository?.ensureMissingForCourse(BUNDLED_COURSE_ID)
            } catch (t: Exception) {
                return ContentImportResult.StorageFailure(cause = t)
            }
        }
        return result
    }

    override fun observeCourse(courseId: String): Flow<CourseSummary?> =
        contentDao.observeCourse(courseId).map { it?.toSummary() }

    override fun observeChapters(courseId: String): Flow<List<ChapterOutline>> =
        contentDao.observeChapters(courseId).flatMapLatest { chapters ->
            if (chapters.isEmpty()) {
                flowOf(emptyList())
            } else {
                val chapterIds = chapters.map { it.id }
                contentDao.observeSections(chapterIds).flatMapLatest { sections ->
                    if (sections.isEmpty()) {
                        flowOf(chapters.map { it.toOutline(emptyList()) })
                    } else {
                        val sectionIds = sections.map { it.id }
                        contentDao.observeKnowledgePoints(sectionIds).map { knowledgePoints ->
                            val kpsBySection = knowledgePoints.groupBy { it.sectionId }
                            chapters.map { chapter ->
                                chapter.toOutline(
                                    sections
                                        .filter { it.chapterId == chapter.id }
                                        .map { section ->
                                            SectionOutline(
                                                sectionId = section.id,
                                                title = section.title,
                                                orderIndex = section.orderIndex,
                                                knowledgePoints =
                                                    kpsBySection[section.id].orEmpty()
                                                        .map { kp ->
                                                            KnowledgePointSummary(
                                                                knowledgePointId = kp.id,
                                                                title = kp.title,
                                                                summary = kp.summary,
                                                                estimatedMinutes = kp.estimatedMinutes,
                                                                difficulty = kp.difficulty,
                                                                orderIndex = kp.orderIndex,
                                                            )
                                                        },
                                            )
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }

    override fun observeKnowledgePointDetail(knowledgePointId: String): Flow<KnowledgePointDetail?> =
        contentDao.observeKnowledgePoint(knowledgePointId).flatMapLatest { kp ->
            if (kp == null) {
                flowOf(null)
            } else {
                val cardsFlow = contentDao.observeCards(knowledgePointId).flatMapLatest { cards ->
                    if (cards.isEmpty()) {
                        flowOf(emptyList<LearningCardDetail>())
                    } else {
                        val cardIds = cards.map { it.id }
                        contentDao.observeBlocks(cardIds).map { blocks ->
                            val blocksByCard = blocks.groupBy { it.cardId }
                            cards.map { card -> card.toDetail(blocksByCard[card.id].orEmpty()) }
                        }
                    }
                }
                val sourceRefsFlow = contentDao.observeSourceRefsForKnowledgePoint(knowledgePointId)
                combine(cardsFlow, sourceRefsFlow) { cards, sourceRefs ->
                    kp.toDetail(cards, sourceRefs.map { it.toDomain() })
                }
            }
        }

    override suspend fun currentContentVersion(knowledgePointId: String): String? =
        contentDao.contentVersionForKnowledgePoint(knowledgePointId)

    override fun observeKnowledgePointTitle(knowledgePointId: String): Flow<String?> =
        contentDao.observeKnowledgePoint(knowledgePointId).map { it?.title }

    private fun readBundledAsset(): String? = try {
        context.assets.open(BUNDLED_ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: Exception) {
        null
    }

    // ---- entity -> domain mappers ----

    private fun CourseEntity.toSummary(): CourseSummary =
        CourseSummary(
            courseId = id,
            title = title,
            language = language,
            sourceRepository = sourceRepository,
            sourceBranch = sourceBranch,
            license = license,
            attribution = attribution,
        )

    private fun com.jason.agentgym.core.database.ChapterEntity.toOutline(
        sections: List<SectionOutline>,
    ) = ChapterOutline(
        chapterId = id,
        title = title,
        summary = summary,
        orderIndex = orderIndex,
        sections = sections,
    )

    private fun KnowledgePointEntity.toDetail(
        cards: List<LearningCardDetail>,
        sourceRefs: List<SourceRef>,
    ) = KnowledgePointDetail(
        knowledgePointId = id,
        title = title,
        summary = summary,
        estimatedMinutes = estimatedMinutes,
        difficulty = difficulty,
        cards = cards,
        sourceRefs = sourceRefs,
    )

    private fun LearningCardEntity.toDetail(blocks: List<ContentBlockEntity>): LearningCardDetail =
        LearningCardDetail(
            cardId = id,
            knowledgePointId = knowledgePointId,
            orderIndex = orderIndex,
            title = title,
            blocks = blocks.map { it.toDomain() },
        )

    private fun ContentBlockEntity.toDomain(): ContentBlock =
        ContentBlock(
            id = id,
            cardId = cardId,
            orderIndex = orderIndex,
            type = ContentBlockType.fromStorage(type),
            text = text,
            items = parseStringList(itemsJson),
            language = language,
            code = code,
            caption = caption,
            headers = parseStringList(headersJson),
            rows = parseStringMatrix(rowsJson),
            style = style,
        )

    private fun SourceRefEntity.toDomain(): SourceRef =
        SourceRef(
            id = id,
            orderIndex = orderIndex,
            repository = repository,
            path = path,
            headingPath = parseStringList(headingPathJson),
            lineStart = lineStart,
            lineEnd = lineEnd,
            url = url,
            attribution = attribution,
            license = license,
        )

    private fun parseStringList(json: String?): List<String> =
        json?.let {
            runCatching { stringListJson.decodeFromString(stringListSerializer, it) }.getOrNull()
        } ?: emptyList()

    private fun parseStringMatrix(json: String?): List<List<String>> =
        json?.let {
            runCatching { stringListJson.decodeFromString(stringMatrixSerializer, it) }.getOrNull()
        } ?: emptyList()

    private companion object {
        const val BUNDLED_COURSE_ID = "hello-agents.zh-cn"
        /**
         * AG-BEG-03: the full 16-chapter beginner course is the shipped bundle
         * (same packageId/courseId as the AG-BEG-02 pilot and the v3.0 course,
         * so upgrading an existing installation replaces the course atomically
         * via the importer; the 5 AG-BEG-01-R1 pilot knowledge points and 10
         * questions are reused verbatim, keeping question lineage stable).
         * The pilot pack asset remains in the APK as an upgrade-path fixture.
         */
        const val BUNDLED_ASSET_PATH = "content/hello-agents/beginner-full-v1.0.json"
    }
}
