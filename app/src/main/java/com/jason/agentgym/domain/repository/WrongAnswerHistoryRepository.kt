package com.jason.agentgym.domain.repository

import com.jason.agentgym.domain.model.WrongAnswerHistory
import kotlinx.coroutines.flow.Flow

interface WrongAnswerHistoryRepository {
    fun observeHistory(): Flow<WrongAnswerHistory>
}
