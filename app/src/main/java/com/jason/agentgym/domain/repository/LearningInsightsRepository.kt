package com.jason.agentgym.domain.repository

import com.jason.agentgym.domain.model.KnowledgeMapSnapshot
import com.jason.agentgym.domain.model.LearningStats
import com.jason.agentgym.domain.model.HomeDashboard
import kotlinx.coroutines.flow.Flow

interface LearningInsightsRepository {
    fun observeKnowledgeMap(courseId: String): Flow<KnowledgeMapSnapshot>
    fun observeLearningStats(courseId: String): Flow<LearningStats>
    fun observeHomeDashboard(courseId: String, now: Long): Flow<HomeDashboard> =
        observeHomeDashboard(courseId, now, kpOrder = null)

    /**
     * AG-BEG-03: with a non-null [kpOrder] the "继续学习" target follows that
     * ordering (the recommended learning path) instead of content order;
     * knowledge points missing from the order keep their content position
     * after the ordered ones. Null order preserves the original behavior.
     */
    fun observeHomeDashboard(courseId: String, now: Long, kpOrder: List<String>?): Flow<HomeDashboard>
}
