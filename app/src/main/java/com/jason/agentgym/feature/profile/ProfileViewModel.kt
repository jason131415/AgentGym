package com.jason.agentgym.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.LearningStats
import com.jason.agentgym.domain.repository.LearningInsightsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class ProfileViewModel @Inject constructor(repository: LearningInsightsRepository) : ViewModel() {
    val stats: StateFlow<LearningStats?> = repository.observeLearningStats("hello-agents.zh-cn")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
