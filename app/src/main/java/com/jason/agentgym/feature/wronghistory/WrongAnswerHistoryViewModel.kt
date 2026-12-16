package com.jason.agentgym.feature.wronghistory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.WrongAnswerHistory
import com.jason.agentgym.domain.repository.WrongAnswerHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class WrongAnswerHistoryViewModel @Inject constructor(
    repository: WrongAnswerHistoryRepository,
    private val practiceRepository: com.jason.agentgym.domain.repository.PracticeRepository,
) : ViewModel() {
    fun practiceCurrent(item: com.jason.agentgym.domain.model.WrongAnswerHistoryItem, open: (String) -> Unit) {
        val kp = item.knowledgePointIds.firstOrNull() ?: return
        viewModelScope.launch {
            val result = practiceRepository.startCurrentLineage(kp, item.assessmentKey)
            if (result is com.jason.agentgym.domain.repository.PracticeRepository.StartResult.Started) open(result.session.id)
        }
    }
    val history: StateFlow<WrongAnswerHistory?> = repository.observeHistory().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), null,
    )
}
