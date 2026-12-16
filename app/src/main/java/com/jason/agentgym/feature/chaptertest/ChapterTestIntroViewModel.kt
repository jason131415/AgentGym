package com.jason.agentgym.feature.chaptertest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.ChapterTestOverview
import com.jason.agentgym.domain.repository.ChapterTestRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Chapter Test Intro screen state (P4-01 §23). */
sealed interface ChapterTestIntroUiState {
    data object Loading : ChapterTestIntroUiState
    data class Ready(val overview: ChapterTestOverview) : ChapterTestIntroUiState
    data class Error(val message: String) : ChapterTestIntroUiState
}

/**
 * Intro ViewModel: observes the chapter test overview (availability, unlock,
 * latest / best score, attempt count, passedEver, full history with old-version
 * flags) and starts or resumes an attempt.
 */
@HiltViewModel
class ChapterTestIntroViewModel @Inject constructor(
    private val chapterTestRepository: ChapterTestRepository,
) : ViewModel() {

    private var initializedChapterId: String? = null

    private val _state = MutableStateFlow<ChapterTestIntroUiState>(ChapterTestIntroUiState.Loading)

    val state: StateFlow<ChapterTestIntroUiState> = _state

    fun initialize(chapterId: String) {
        if (initializedChapterId == chapterId) return
        initializedChapterId = chapterId
        viewModelScope.launch {
            chapterTestRepository.observeChapterOverview(chapterId).collect { overview ->
                _state.value = if (overview == null) {
                    ChapterTestIntroUiState.Error("章节不存在")
                } else {
                    ChapterTestIntroUiState.Ready(overview)
                }
            }
        }
    }

    /**
     * Start a new attempt or resume the current version's in-progress one, then
     * hand the attempt id to the navigation callback. Locked / NoTest / NotFound
     * surface as an error state (the UI disables the button before that; this is
     * a defensive second gate).
     */
    fun start(onStarted: (String) -> Unit) {
        val chapterId = initializedChapterId ?: return
        viewModelScope.launch {
            when (val result = chapterTestRepository.startOrResume(chapterId)) {
                is ChapterTestRepository.StartResult.Started -> onStarted(result.attempt.id)
                is ChapterTestRepository.StartResult.Resumed -> onStarted(result.attempt.id)
                is ChapterTestRepository.StartResult.Locked ->
                    _state.value = ChapterTestIntroUiState.Error(
                        "完成本章全部知识点后解锁（${result.readingCompleted} / ${result.readingTotal}）",
                    )

                ChapterTestRepository.StartResult.NoTest -> _state.value = ChapterTestIntroUiState.Error("暂无章节测试")
                ChapterTestRepository.StartResult.NotFound -> _state.value = ChapterTestIntroUiState.Error("章节不存在")
            }
        }
    }
}
