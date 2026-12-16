package com.jason.agentgym.domain.repository

import com.jason.agentgym.domain.model.LearningSearchResult

interface LearningSearchRepository {
    /** Empty trimmed queries return before any content read or note collection. */
    suspend fun search(courseId: String, query: String): List<LearningSearchResult>
}
