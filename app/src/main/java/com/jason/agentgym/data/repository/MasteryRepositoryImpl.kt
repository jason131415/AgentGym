package com.jason.agentgym.data.repository

import androidx.room3.withWriteTransaction
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.UserMasteryEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.mastery.MasteryUpdater
import com.jason.agentgym.data.mastery.dao.MasteryDao
import com.jason.agentgym.domain.model.KnowledgeMastery
import com.jason.agentgym.domain.repository.MasteryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf

class MasteryRepositoryImpl(
    private val database: AppDatabase,
    private val contentDao: ContentDao,
    private val masteryDao: MasteryDao,
    private val updater: MasteryUpdater,
    private val timeProvider: TimeProvider,
) : MasteryRepository {
    override fun observeKnowledgePointMasteryFor(knowledgePointIds: List<String>): Flow<Map<String, KnowledgeMastery>> =
        if (knowledgePointIds.isEmpty()) flowOf(emptyMap()) else
            masteryDao.observeForKnowledgePoints(knowledgePointIds)
                .map { rows -> rows.associate { it.knowledgePointId to it.toDomain() } }

    override fun observeKnowledgePointMastery(knowledgePointId: String): Flow<KnowledgeMastery?> =
        masteryDao.observe(knowledgePointId).map { it?.toDomain() }

    override suspend fun getKnowledgePointMastery(knowledgePointId: String): KnowledgeMastery? =
        masteryDao.find(knowledgePointId)?.toDomain()

    override suspend fun ensureMissingForCourse(courseId: String) {
        database.withWriteTransaction {
            val ids = contentDao.knowledgePointIdsForCourse(courseId)
            val now = timeProvider.nowMillis()
            // Bounded by current course IDs, including same-version stale reading snapshots.
            // Consistent rows retain calculatedAt; no user-owned history is rewritten.
            ids.forEach { updater.ensureReadingConsistent(it, now) }
        }
    }

    override suspend fun recalculateKnowledgePoint(knowledgePointId: String): KnowledgeMastery =
        database.withWriteTransaction {
            updater.recalculate(knowledgePointId, timeProvider.nowMillis()).toDomain()
        }
}

fun UserMasteryEntity.toDomain(): KnowledgeMastery = KnowledgeMastery(
    knowledgePointId, score, readingScore, assessmentScore, retentionScore,
    questionCountAtCalculation, algorithmVersion, contentVersionAtCalculation,
    lastEvidenceAt, calculatedAt,
)
