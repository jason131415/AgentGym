package com.jason.agentgym.feature.learningtools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.repository.LearningToolsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Overview counts for the three Learning Tools entries (P5-02D §7). */
data class LearningToolsUiState(
    val favoriteCount: Int = 0,
    val noteCount: Int = 0,
    val highlightCount: Int = 0,
)

/**
 * Learning Tools overview ViewModel (P5-02D). Counts are reactive: they come
 * from the repository Room flows, so any favorite / note / highlight mutation
 * (including from the Reader) updates the overview automatically.
 */
@HiltViewModel
class LearningToolsViewModel @Inject constructor(
    private val learningToolsRepository: LearningToolsRepository,
) : ViewModel() {
    val uiState: StateFlow<LearningToolsUiState> =
        combine(
            learningToolsRepository.observeFavoriteCount(),
            learningToolsRepository.observeNoteCount(),
            learningToolsRepository.observeHighlightCount(),
        ) { favoriteCount, noteCount, highlightCount ->
            LearningToolsUiState(favoriteCount, noteCount, highlightCount)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            LearningToolsUiState(),
        )
}
