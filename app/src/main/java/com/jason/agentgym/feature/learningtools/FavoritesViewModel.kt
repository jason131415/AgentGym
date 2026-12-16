package com.jason.agentgym.feature.learningtools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.FavoriteItem
import com.jason.agentgym.domain.repository.LearningToolsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Favorites list state (P5-02D §8); ordering is the repository's (updatedAt DESC, id ASC). */
data class FavoritesUiState(
    val items: List<FavoriteItem> = emptyList(),
)

/**
 * Favorites page ViewModel (P5-02D). The list is reactive; removing a favorite
 * (current or historical) goes through [LearningToolsRepository.setFavorite]
 * and the flow re-emits automatically.
 */
@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val learningToolsRepository: LearningToolsRepository,
) : ViewModel() {
    val uiState: StateFlow<FavoritesUiState> =
        learningToolsRepository.observeFavorites()
            .map { FavoritesUiState(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FavoritesUiState())

    fun removeFavorite(knowledgePointId: String) {
        viewModelScope.launch {
            runCatching { learningToolsRepository.setFavorite(knowledgePointId, false) }
        }
    }
}
