package com.jason.agentgym.data.progress.session

import com.jason.agentgym.core.database.StudySessionEntity
import com.jason.agentgym.data.progress.dao.LearningProgressDao
import javax.inject.Inject
import javax.inject.Singleton

/** Room3-backed [StudySessionStore]. */
@Singleton
class RoomStudySessionStore @Inject constructor(
    private val dao: LearningProgressDao,
) : StudySessionStore {

    override suspend fun insertSession(entity: StudySessionEntity) {
        dao.insertSession(entity)
    }

    override suspend fun updateSession(entity: StudySessionEntity) {
        dao.updateSession(entity)
    }

    override suspend fun findOpenSessionForKnowledgePoint(knowledgePointId: String): StudySessionEntity? =
        dao.findOpenSessionForKnowledgePoint(knowledgePointId)

    override suspend fun findOpenSessions(): List<StudySessionEntity> =
        dao.findOpenSessions()
}
