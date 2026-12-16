package com.jason.agentgym.data.repository

import androidx.room3.RoomDatabase
import androidx.room3.withWriteTransaction
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.UserCardProgressEntity
import com.jason.agentgym.core.database.UserKnowledgeProgressEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.mastery.MasteryUpdater
import com.jason.agentgym.data.progress.dao.LearningProgressDao
import com.jason.agentgym.domain.model.ChapterReadingProgress
import com.jason.agentgym.domain.model.KnowledgeProgress
import com.jason.agentgym.domain.model.KnowledgeProgressStatus
import com.jason.agentgym.domain.repository.LearningProgressRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * [LearningProgressRepository] backed by Room3 user-learning tables.
 *
 * State machine (docs/learning-progress.md):
 *  - missing row == NOT_STARTED;
 *  - first [startKnowledgePoint]  -> IN_PROGRESS (firstStartedAt + lastStudiedAt);
 *  - re-entry IN_PROGRESS         -> lastStudiedAt only, firstStartedAt kept;
 *  - re-entry COMPLETED           -> NOT downgraded, lastStudiedAt only;
 *  - [completeKnowledgePoint]     -> COMPLETED (explicit user action only);
 *  - card + knowledge-point updates run in a single Room transaction.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LearningProgressRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val contentDao: ContentDao,
    private val learningProgressDao: LearningProgressDao,
    private val timeProvider: TimeProvider,
    private val masteryUpdater: MasteryUpdater = MasteryUpdater(contentDao, learningProgressDao, database.practiceDao(), database.reviewDao(), database.masteryDao()),
) : LearningProgressRepository {

    override fun observeKnowledgeProgress(knowledgePointId: String): Flow<KnowledgeProgress> =
        learningProgressDao.observeKnowledgeProgress(knowledgePointId)
            .map { it?.toDomain() ?: KnowledgeProgress.notStarted(knowledgePointId) }

    override fun observeChapterReadingProgress(chapterId: String): Flow<ChapterReadingProgress> =
        contentDao.observeSections(listOf(chapterId)).flatMapLatest { sections ->
            if (sections.isEmpty()) {
                flowOf(ChapterReadingProgress(chapterId = chapterId, completedKnowledgePoints = 0, totalKnowledgePoints = 0))
            } else {
                val sectionIds = sections.map { it.id }
                contentDao.observeKnowledgePoints(sectionIds).flatMapLatest { kps ->
                    if (kps.isEmpty()) {
                        flowOf(ChapterReadingProgress(chapterId = chapterId, completedKnowledgePoints = 0, totalKnowledgePoints = 0))
                    } else {
                        val kpIds = kps.map { it.id }
                        learningProgressDao.observeKnowledgeProgressFor(kpIds).map { rows ->
                            ChapterReadingProgress(
                                chapterId = chapterId,
                                completedKnowledgePoints = rows.count { it.status == COMPLETED },
                                totalKnowledgePoints = kpIds.size,
                            )
                        }
                    }
                }
            }
        }

    override fun observeAllKnowledgeProgress(chapterId: String): Flow<Map<String, KnowledgeProgress>> =
        contentDao.observeSections(listOf(chapterId)).flatMapLatest { sections ->
            if (sections.isEmpty()) {
                flowOf(emptyMap())
            } else {
                val sectionIds = sections.map { it.id }
                contentDao.observeKnowledgePoints(sectionIds).flatMapLatest { kps ->
                    if (kps.isEmpty()) {
                        flowOf(emptyMap())
                    } else {
                        val kpIds = kps.map { it.id }
                        learningProgressDao.observeKnowledgeProgressFor(kpIds).map { rows ->
                            val byId = rows.associateBy { it.knowledgePointId }
                            kpIds.associateWith { id ->
                                byId[id]?.toDomain() ?: KnowledgeProgress.notStarted(id)
                            }
                        }
                    }
                }
            }
        }

    override suspend fun startKnowledgePoint(knowledgePointId: String, contentVersion: String) {
        val now = timeProvider.nowMillis()
        database.withWriteTransaction {
            val existing = learningProgressDao.findKnowledgeProgress(knowledgePointId)
            val next = when (existing?.status) {
                null -> UserKnowledgeProgressEntity(
                    knowledgePointId = knowledgePointId,
                    status = IN_PROGRESS,
                    firstStartedAt = now,
                    lastStudiedAt = now,
                    completedAt = null,
                    completedContentVersion = null,
                    currentCardId = null,
                    currentBlockIndex = null,
                    updatedAt = now,
                )

                COMPLETED -> existing.copy(lastStudiedAt = now, updatedAt = now)

                else -> existing.copy(lastStudiedAt = now, updatedAt = now)
            }
            learningProgressDao.upsertKnowledgeProgress(next)
            masteryUpdater.ensureReadingConsistent(knowledgePointId, now)
        }
    }

    override suspend fun saveReadingPosition(
        knowledgePointId: String,
        cardId: String,
        blockIndex: Int,
    ) {
        val now = timeProvider.nowMillis()
        database.withWriteTransaction {
            val existing = learningProgressDao.findKnowledgeProgress(knowledgePointId)
            val next = if (existing == null) {
                UserKnowledgeProgressEntity(
                    knowledgePointId = knowledgePointId,
                    status = IN_PROGRESS,
                    firstStartedAt = now,
                    lastStudiedAt = now,
                    completedAt = null,
                    completedContentVersion = null,
                    currentCardId = cardId,
                    currentBlockIndex = blockIndex,
                    updatedAt = now,
                )
            } else {
                existing.copy(
                    status = existing.status.ifBlank { IN_PROGRESS },
                    currentCardId = cardId,
                    currentBlockIndex = blockIndex,
                    lastStudiedAt = now,
                    updatedAt = now,
                )
            }
            learningProgressDao.upsertKnowledgeProgress(next)
            masteryUpdater.ensureReadingConsistent(knowledgePointId, now)
        }
    }

    override suspend fun completeCard(knowledgePointId: String, cardId: String) {
        val now = timeProvider.nowMillis()
        database.withWriteTransaction {
            val existing = learningProgressDao.findCardProgress(cardId)
            if (existing == null) {
                learningProgressDao.upsertCardProgress(
                    UserCardProgressEntity(
                        cardId = cardId,
                        knowledgePointId = knowledgePointId,
                        lastBlockIndex = 0,
                        completedAt = now,
                        updatedAt = now,
                    ),
                )
            } else if (existing.completedAt == null) {
                // Idempotent: keep the first completedAt, never duplicate rows.
                learningProgressDao.upsertCardProgress(
                    existing.copy(
                        knowledgePointId = knowledgePointId,
                        completedAt = now,
                        updatedAt = now,
                    ),
                )
            }
        }
    }

    override suspend fun completeKnowledgePoint(knowledgePointId: String, contentVersion: String) {
        val now = timeProvider.nowMillis()
        database.withWriteTransaction {
            val existing = learningProgressDao.findKnowledgeProgress(knowledgePointId)
            val next = if (existing == null) {
                UserKnowledgeProgressEntity(
                    knowledgePointId = knowledgePointId,
                    status = COMPLETED,
                    firstStartedAt = now,
                    lastStudiedAt = now,
                    completedAt = now,
                    completedContentVersion = contentVersion,
                    currentCardId = null,
                    currentBlockIndex = null,
                    updatedAt = now,
                )
            } else if (existing.status == COMPLETED) {
                // Already completed: keep original completedAt / version, never downgrade.
                existing.copy(lastStudiedAt = now, updatedAt = now)
            } else {
                existing.copy(
                    status = COMPLETED,
                    completedAt = now,
                    completedContentVersion = contentVersion,
                    lastStudiedAt = now,
                    updatedAt = now,
                )
            }
            learningProgressDao.upsertKnowledgeProgress(next)
            masteryUpdater.ensureReadingConsistent(knowledgePointId, now)
        }
    }

    private fun UserKnowledgeProgressEntity.toDomain(): KnowledgeProgress =
        KnowledgeProgress(
            knowledgePointId = knowledgePointId,
            status = when (status) {
                COMPLETED -> KnowledgeProgressStatus.COMPLETED
                IN_PROGRESS -> KnowledgeProgressStatus.IN_PROGRESS
                else -> KnowledgeProgressStatus.NOT_STARTED
            },
            firstStartedAt = firstStartedAt,
            lastStudiedAt = lastStudiedAt,
            completedAt = completedAt,
            completedContentVersion = completedContentVersion,
            currentCardId = currentCardId,
            currentBlockIndex = currentBlockIndex,
        )

    private companion object {
        const val IN_PROGRESS = "IN_PROGRESS"
        const val COMPLETED = "COMPLETED"
    }
}
