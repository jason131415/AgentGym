package com.jason.agentgym.feature.chaptertest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.ChapterTestResult
import com.jason.agentgym.domain.repository.ChapterTestRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Chapter Test Result screen state (P4-01 §25). */
sealed interface ChapterTestResultUiState {
    data object Loading : ChapterTestResultUiState

    data class Ready(
        val result: ChapterTestResult,
        /** knowledgePointId -> title for the per-question 关联知识点 display. */
        val knowledgePointTitles: Map<String, String>,
    ) : ChapterTestResultUiState

    data class Error(val message: String) : ChapterTestResultUiState
}

/**
 * Result ViewModel: loads the COMPLETED attempt's full result. Everything is
 * rendered from the frozen attempt snapshot (P4-01 §10 / §25) — question
 * updates / deletion / content version changes can never alter a historical
 * result. Retake always creates a NEW attempt (P4-01 §19); completed attempts
 * are never overwritten.
 */
@HiltViewModel
class ChapterTestResultViewModel @Inject constructor(
    private val chapterTestRepository: ChapterTestRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<ChapterTestResultUiState>(ChapterTestResultUiState.Loading)
    val state: StateFlow<ChapterTestResultUiState> = _state

    private var initializedAttemptId: String? = null

    fun initialize(attemptId: String) {
        if (initializedAttemptId == attemptId) return
        initializedAttemptId = attemptId
        _state.value = ChapterTestResultUiState.Loading
        viewModelScope.launch {
            val result = chapterTestRepository.getResult(attemptId)
            if (result == null) {
                _state.value = ChapterTestResultUiState.Error("结果不可用")
                return@launch
            }
            val kpIds = result.questionResults.flatMap { it.snapshot.knowledgePointIds }.distinct()
            val titles = chapterTestRepository.knowledgePointTitles(kpIds)
            _state.value = ChapterTestResultUiState.Ready(result, titles)
        }
    }

}
