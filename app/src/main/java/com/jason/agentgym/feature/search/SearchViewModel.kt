package com.jason.agentgym.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.LearningSearchResult
import com.jason.agentgym.domain.repository.LearningSearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

data class SearchResults(val query: String = "", val items: List<LearningSearchResult> = emptyList())

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: LearningSearchRepository,
) : ViewModel() {
    val query = savedStateHandle.getStateFlow("searchQuery", "")
    val results = query.map { it.trim() }.distinctUntilChanged().mapLatest { trimmed ->
        if (trimmed.isEmpty()) SearchResults() else {
            delay(200)
            SearchResults(trimmed, repository.search("hello-agents.zh-cn", trimmed))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResults())

    fun updateQuery(value: String) { savedStateHandle["searchQuery"] = value }
}
