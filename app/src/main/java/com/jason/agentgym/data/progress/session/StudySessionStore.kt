package com.jason.agentgym.data.progress.session

import com.jason.agentgym.core.database.StudySessionEntity

/**
 * Persistence seam for study sessions.
 *
 * Kept as a narrow interface so [StudySessionTracker] stays a pure Kotlin class
 * with no Android / Room dependency — unit tests can drive it with an in-memory
 * fake plus a controllable clock.
 */
interface StudySessionStore {
    suspend fun insertSession(entity: StudySessionEntity)

    suspend fun updateSession(entity: StudySessionEntity)

    suspend fun findOpenSessionForKnowledgePoint(knowledgePointId: String): StudySessionEntity?

    suspend fun findOpenSessions(): List<StudySessionEntity>
}
