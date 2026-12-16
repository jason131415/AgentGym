package com.jason.agentgym.feature.chaptertest

import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.ChapterTestAttempt
import com.jason.agentgym.domain.model.ChapterTestOptionSnapshot
import com.jason.agentgym.domain.model.ChapterTestStatus
import com.jason.agentgym.domain.model.PracticeJudger
import com.jason.agentgym.domain.repository.ChapterTestRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Chapter Test Session UI state (P4-01 §24). */
sealed interface ChapterTestSessionUiState {
    data object Loading : ChapterTestSessionUiState
    data class Question(
        val attempt: ChapterTestAttempt,
        val index: Int,
        val total: Int,
        /** The CURRENT question, rendered from the frozen snapshot. */
        val question: com.jason.agentgym.domain.model.ChapterTestQuestionSnapshot,
        /** Deterministic per-attempt option order (seed attemptId:questionId). */
        val options: List<ChapterTestOptionSnapshot>,
        val selectedOptionIds: Set<String>,
        val isSubmitting: Boolean,
        val isLast: Boolean,
    ) : ChapterTestSessionUiState
    data class Error(val message: String) : ChapterTestSessionUiState
}

/**
 * Session ViewModel (P4-01 §24): one question per screen, NO feedback after
 * submit — the repository advances the index inside the SAME transaction, the
 * flow re-emits the attempt and the next question appears. Submitted questions
 * can never be revisited (the UI renders only the current index). When the last
 * answer commits, the attempt becomes COMPLETED and the screen navigates to the
 * Result via replace semantics.
 */
@HiltViewModel
class ChapterTestSessionViewModel @Inject constructor(
    private val chapterTestRepository: ChapterTestRepository,
) : ViewModel() {

    private val _attempt = MutableStateFlow<ChapterTestAttempt?>(null)
    private val _selection = MutableStateFlow<Set<String>>(emptySet())
    private val _isSubmitting = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)

    private var initializedAttemptId: String? = null
    private var observeJob: Job? = null
    private var lastQuestionIndex = -1

    val uiState: StateFlow<ChapterTestSessionUiState> =
        combine(_attempt, _selection, _isSubmitting, _error) { attempt, selection, submitting, error ->
            when {
                error != null -> ChapterTestSessionUiState.Error(error)
                attempt == null -> ChapterTestSessionUiState.Loading
                else -> {
                    val index = attempt.currentQuestionIndex.coerceIn(0, attempt.questions.lastIndex.coerceAtLeast(0))
                    val question = attempt.questions.getOrNull(index)
                    if (question == null) {
                        ChapterTestSessionUiState.Error("题目内容不可用")
                    } else {
                        ChapterTestSessionUiState.Question(
                            attempt = attempt,
                            index = index,
                            total = attempt.questions.size,
                            question = question,
                            options = question.displayOptions(attempt.id),
                            selectedOptionIds = selection,
                            isSubmitting = submitting,
                            isLast = index == attempt.questions.lastIndex,
                        )
                    }
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ChapterTestSessionUiState.Loading,
        )

    fun initialize(attemptId: String) {
        if (initializedAttemptId == attemptId) return
        observeJob?.cancel()
        initializedAttemptId = attemptId
        _attempt.value = null
        _selection.value = emptySet()
        _isSubmitting.value = false
        _error.value = null
        lastQuestionIndex = -1
        observeJob = viewModelScope.launch {
            chapterTestRepository.observeAttempt(attemptId).collect { attempt ->
                if (attempt == null) {
                    _error.value = "测验不存在"
                    return@collect
                }
                // When the attempt index advanced, the selection belongs to the
                // PREVIOUS question — clear it so the next question starts clean.
                if (attempt.currentQuestionIndex != lastQuestionIndex) {
                    _selection.value = emptySet()
                    lastQuestionIndex = attempt.currentQuestionIndex
                }
                _attempt.value = attempt
            }
        }
    }

    fun selectOption(optionId: String) {
        val state = uiState.value as? ChapterTestSessionUiState.Question ?: return
        val type = state.question.type
        val current = _selection.value
        _selection.value = when (type) {
            com.jason.agentgym.domain.model.QuestionType.MULTIPLE_CHOICE ->
                if (optionId in current) current - optionId else current + optionId
            else ->
                if (current == setOf(optionId)) emptySet() else setOf(optionId)
        }
    }

    /**
     * Submit the CURRENT question. The repository INSERT answer + advance index
     * in ONE transaction; on the last question it finalizes score / passed. No
     * feedback UI is shown — the next question (or the completed attempt) simply
     * appears. Isolation (§20): only chapter_test tables are written.
     */
    fun submit() {
        val attempt = _attempt.value ?: return
        if (uiState.value !is ChapterTestSessionUiState.Question) return
        // Read the selection from the SYNCHRONOUS source (_selection.value), not
        // from uiState: the combine/stateIn pipeline may lag by a frame, and a
        // late read would see an empty selection and reject the submit.
        val selection = _selection.value
        val question = attempt.questions.getOrNull(attempt.currentQuestionIndex) ?: return
        val err = PracticeJudger.selectionError(question.type, selection)
        if (err != null) {
            return
        }
        if (_isSubmitting.value) return
        _isSubmitting.value = true
        viewModelScope.launch {
            try {
                val result = chapterTestRepository.submitAnswer(
                    attemptId = attempt.id,
                    questionId = question.questionId,
                    selectedOptionIds = selection,
                )
                when (result) {
                    is ChapterTestRepository.SubmitResult.Submitted -> Unit // flow re-emits the attempt
                    ChapterTestRepository.SubmitResult.AlreadyAnswered -> Unit
                    is ChapterTestRepository.SubmitResult.InvalidSelection -> _error.value = result.message
                    ChapterTestRepository.SubmitResult.AttemptNotFound -> _error.value = "测验不存在"
                    ChapterTestRepository.SubmitResult.AttemptAlreadyCompleted -> Unit
                }
            } finally {
                _isSubmitting.value = false
            }
        }
    }
}
