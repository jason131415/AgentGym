package com.jason.agentgym.feature.learningtools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.HighlightItem
import com.jason.agentgym.domain.repository.LearningToolsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Highlights list state (P5-02D §12); ordering is the repository's (updatedAt DESC, id ASC). */
data class HighlightsUiState(
    val items: List<HighlightItem> = emptyList(),
)

/**
 * Highlights page ViewModel (P5-02D §12/§13). Removing a highlight (current or
 * historical) goes through [LearningToolsRepository.setHighlight] and the flow
 * re-emits automatically (list + overview count).
 */
@HiltViewModel
class HighlightsViewModel @Inject constructor(
    private val learningToolsRepository: LearningToolsRepository,
) : ViewModel() {
    val uiState: StateFlow<HighlightsUiState> =
        learningToolsRepository.observeHighlights()
            .map { HighlightsUiState(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HighlightsUiState())

    fun removeHighlight(blockId: String) {
        viewModelScope.launch {
            runCatching { learningToolsRepository.setHighlight(blockId, false) }
        }
    }
}
