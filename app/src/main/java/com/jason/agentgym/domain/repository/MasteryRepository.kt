package com.jason.agentgym.domain.repository

import com.jason.agentgym.domain.model.KnowledgeMastery
import kotlinx.coroutines.flow.Flow

/** Sole mastery read/write boundary for future UI and statistics consumers. */
interface MasteryRepository {
    fun observeKnowledgePointMasteryFor(knowledgePointIds: List<String>): Flow<Map<String, KnowledgeMastery>>
    fun observeKnowledgePointMastery(knowledgePointId: String): Flow<KnowledgeMastery?>
    suspend fun getKnowledgePointMastery(knowledgePointId: String): KnowledgeMastery?
    suspend fun ensureMissingForCourse(courseId: String)
    suspend fun recalculateKnowledgePoint(knowledgePointId: String): KnowledgeMastery
}
