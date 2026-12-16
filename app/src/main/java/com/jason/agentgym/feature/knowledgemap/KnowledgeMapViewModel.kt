package com.jason.agentgym.feature.knowledgemap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.KnowledgeMapSnapshot
import com.jason.agentgym.domain.repository.LearningInsightsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class KnowledgeMapViewModel @Inject constructor(repository: LearningInsightsRepository) : ViewModel() {
    val snapshot: StateFlow<KnowledgeMapSnapshot?> = repository.observeKnowledgeMap("hello-agents.zh-cn")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
