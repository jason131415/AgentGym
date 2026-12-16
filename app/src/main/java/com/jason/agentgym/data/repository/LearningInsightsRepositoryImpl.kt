package com.jason.agentgym.data.repository

import com.jason.agentgym.core.database.KnowledgePointPrerequisiteEntity
import com.jason.agentgym.core.database.UserKnowledgeProgressEntity
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.practice.dao.AnswerStatsRow
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.progress.dao.LearningProgressDao
import com.jason.agentgym.data.review.dao.ReviewDao
import com.jason.agentgym.domain.model.ChapterOutline
import com.jason.agentgym.domain.model.KnowledgeMapChapter
import com.jason.agentgym.domain.model.KnowledgeMapNode
import com.jason.agentgym.domain.model.KnowledgeMapSection
import com.jason.agentgym.domain.model.KnowledgeMapSnapshot
import com.jason.agentgym.domain.model.KnowledgeMastery
import com.jason.agentgym.domain.model.KnowledgeProgressStatus
import com.jason.agentgym.domain.model.LearningStats
import com.jason.agentgym.domain.model.HomeDashboard
import com.jason.agentgym.domain.model.HomeLearningTarget
import com.jason.agentgym.domain.model.MasteryBand
import com.jason.agentgym.domain.model.MasteryBandClassifier
import com.jason.agentgym.domain.repository.ContentRepository
import com.jason.agentgym.domain.repository.LearningInsightsRepository
import com.jason.agentgym.domain.repository.MasteryRepository
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/** Read-only aggregation of current content and persisted user facts. */
@OptIn(ExperimentalCoroutinesApi::class)
class LearningInsightsRepositoryImpl @Inject constructor(
    private val contentRepository: ContentRepository,
    private val contentDao: ContentDao,
    private val masteryRepository: MasteryRepository,
    private val progressDao: LearningProgressDao,
    private val practiceDao: PracticeDao,
    private val reviewDao: ReviewDao,
) : LearningInsightsRepository {
    override fun observeHomeDashboard(courseId: String, now: Long): Flow<HomeDashboard> =
        observeHomeDashboard(courseId, now, kpOrder = null)

    override fun observeHomeDashboard(courseId: String, now: Long, kpOrder: List<String>?): Flow<HomeDashboard> =
        combine(
            contentRepository.observeChapters(courseId),
            observeKnowledgeMap(courseId),
            observeLearningStats(courseId),
            reviewDao.observeActiveSchedules(),
        ) { chapters, map, stats, schedules ->
            val content = chapters.flatMap { it.sections }.flatMap { it.knowledgePoints }
            val nodes = map.chapters.flatMap { it.sections }.flatMap { it.nodes }
                .associateBy { it.knowledgePointId }
            val allTargets = chapters.flatMap { chapter ->
                chapter.sections.flatMap { section ->
                    section.knowledgePoints.mapNotNull { kp ->
                        nodes[kp.knowledgePointId]?.let { node ->
                            HomeLearningTarget(
                                knowledgePointId = kp.knowledgePointId,
                                title = kp.title,
                                summary = kp.summary,
                                status = node.readingStatus,
                                estimatedMinutes = kp.estimatedMinutes,
                                difficulty = kp.difficulty,
                                masteryScore = node.masteryScore,
                                chapterTitle = chapter.title,
                                sectionTitle = section.title,
                            )
                        }
                    }
                }
            }
            // AG-BEG-03: optional path ordering re-ranks candidates for the
            // "继续学习" target; records and stats stay path-independent.
            val targets = if (kpOrder != null) {
                val orderIndex = kpOrder.withIndex().associate { (index, id) -> id to index }
                allTargets.sortedBy { orderIndex[it.knowledgePointId] ?: Int.MAX_VALUE }
            } else {
                allTargets
            }
            val target = selectHomeLearningTarget(targets)
            val currentIds = content.mapTo(mutableSetOf()) { it.knowledgePointId }
            val active = schedules.filter { it.knowledgePointId in currentIds }
            HomeDashboard(stats.totalKnowledgePoints, stats.completedKnowledgePoints,
                stats.averageMastery, stats.totalStudyDurationMillis,
                active.count { it.nextDueAt != null && it.nextDueAt <= now },
                active.count { it.nextDueAt != null && it.nextDueAt > now }, target,
                completedKnowledgePointIds = nodes.values
                    .filterTo(mutableSetOf()) { it.readingStatus == KnowledgeProgressStatus.COMPLETED }
                    .map { it.knowledgePointId }
                    .toSet())
        }

    override fun observeKnowledgeMap(courseId: String): Flow<KnowledgeMapSnapshot> =
        contentRepository.observeChapters(courseId).flatMapLatest { chapters ->
            val ids = chapters.knowledgePointIds()
            if (ids.isEmpty()) flowOf(KnowledgeMapSnapshot(courseId, 0, 0, chapters.map { it.toEmptyMapChapter() }))
            else combine(
                masteryRepository.observeKnowledgePointMasteryFor(ids),
                progressDao.observeKnowledgeProgressFor(ids),
                contentDao.observePrerequisitesForKnowledgePoints(ids),
            ) { mastery, progress, prerequisites ->
                buildMap(courseId, chapters, mastery, progress, prerequisites)
            }
        }

    override fun observeLearningStats(courseId: String): Flow<LearningStats> =
        contentRepository.observeChapters(courseId).flatMapLatest { chapters ->
            val ids = chapters.knowledgePointIds()
            if (ids.isEmpty()) flowOf(LearningStats())
            else combine(
                masteryRepository.observeKnowledgePointMasteryFor(ids),
                progressDao.observeKnowledgeProgressFor(ids),
                practiceDao.observeAnswerStats(ids),
                reviewDao.observeSchedulesForKnowledgePoints(ids),
                progressDao.observeTotalStudyDuration(ids),
            ) { mastery, progress, answers, schedules, duration ->
                val answered = answers.sumOf(AnswerStatsRow::answeredCount)
                val correct = answers.sumOf(AnswerStatsRow::correctCount)
                LearningStats(
                    totalKnowledgePoints = ids.size,
                    startedKnowledgePoints = progress.count { it.status == "IN_PROGRESS" || it.status == "COMPLETED" },
                    completedKnowledgePoints = progress.count { it.status == "COMPLETED" },
                    averageMastery = averageMastery(ids, mastery),
                    highMasteryKnowledgePoints = ids.count { MasteryBandClassifier.classify(mastery[it]?.score ?: 0) == MasteryBand.HIGH },
                    checkpointAnsweredCount = answered,
                    checkpointCorrectCount = correct,
                    checkpointAccuracyPercent = if (answered == 0) null else (correct * 100 + answered / 2) / answered,
                    activeReviewSchedules = schedules.count { it.status == "ACTIVE" },
                    completedReviewCycles = schedules.count { it.status == "COMPLETED" },
                    totalStudyDurationMillis = duration,
                )
            }
        }

    private fun buildMap(
        courseId: String,
        chapters: List<ChapterOutline>,
        mastery: Map<String, KnowledgeMastery>,
        progress: List<UserKnowledgeProgressEntity>,
        prerequisites: List<KnowledgePointPrerequisiteEntity>,
    ): KnowledgeMapSnapshot {
        val ids = chapters.knowledgePointIds()
        val titles = chapters.flatMap { it.sections }.flatMap { it.knowledgePoints }
            .associate { it.knowledgePointId to it.title }
        val progressById = progress.associateBy { it.knowledgePointId }
        val edgesById = prerequisites.groupBy { it.knowledgePointId }
        return KnowledgeMapSnapshot(
            courseId = courseId,
            totalKnowledgePoints = ids.size,
            averageMastery = averageMastery(ids, mastery),
            chapters = chapters.map { chapter ->
                KnowledgeMapChapter(chapter.chapterId, chapter.title, chapter.sections.map { section ->
                    KnowledgeMapSection(section.sectionId, section.title, section.knowledgePoints.map { kp ->
                        val score = mastery[kp.knowledgePointId]?.score ?: 0
                        val validEdges = edgesById[kp.knowledgePointId].orEmpty()
                            .filter { it.prerequisiteId in titles }
                            .sortedWith(compareBy({ it.orderIndex }, { it.prerequisiteId }))
                        KnowledgeMapNode(
                            knowledgePointId = kp.knowledgePointId,
                            title = kp.title,
                            summary = kp.summary,
                            readingStatus = when (progressById[kp.knowledgePointId]?.status) {
                                "IN_PROGRESS" -> KnowledgeProgressStatus.IN_PROGRESS
                                "COMPLETED" -> KnowledgeProgressStatus.COMPLETED
                                else -> KnowledgeProgressStatus.NOT_STARTED
                            },
                            masteryScore = score,
                            masteryBand = MasteryBandClassifier.classify(score),
                            prerequisiteIds = validEdges.map { it.prerequisiteId },
                            prerequisiteTitles = validEdges.mapNotNull { titles[it.prerequisiteId] },
                        )
                    })
                })
            },
        )
    }
}

/** Preserve content order within each priority. Completed reading has no target. */
internal fun selectHomeLearningTarget(targets: List<HomeLearningTarget>): HomeLearningTarget? =
    targets.firstOrNull { it.status == KnowledgeProgressStatus.IN_PROGRESS }
        ?: targets.firstOrNull { it.status == KnowledgeProgressStatus.NOT_STARTED }

private fun List<ChapterOutline>.knowledgePointIds(): List<String> =
    flatMap { chapter -> chapter.sections.flatMap { section -> section.knowledgePoints.map { it.knowledgePointId } } }

private fun ChapterOutline.toEmptyMapChapter(): KnowledgeMapChapter =
    KnowledgeMapChapter(chapterId, title, sections.map { KnowledgeMapSection(it.sectionId, it.title, emptyList()) })

/** Integer half-up rounding; absent mastery rows contribute zero. */
internal fun averageMastery(ids: List<String>, mastery: Map<String, KnowledgeMastery>): Int =
    if (ids.isEmpty()) 0 else (ids.sumOf { (mastery[it]?.score ?: 0).toLong() } + ids.size / 2) .div(ids.size).toInt()
