package com.jason.agentgym.feature.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.ChapterTestOverview
import com.jason.agentgym.domain.model.KnowledgePointPracticeSummary
import com.jason.agentgym.domain.repository.ChapterTestRepository
import com.jason.agentgym.domain.repository.ContentRepository
import com.jason.agentgym.domain.repository.PracticeRepository
import com.jason.agentgym.domain.repository.WrongAnswerHistoryRepository
import com.jason.agentgym.domain.model.WrongAnswerHistory
import com.jason.agentgym.domain.model.RandomPracticeOverview
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Practice tab UI state (P1-04 §40-42). */
sealed interface PracticeTabUiState {
    data object Loading : PracticeTabUiState

    /** chapterId -> ordered per-KP practice summaries. */
    data class Ready(val chapters: List<ChapterPractice>) : PracticeTabUiState

    data class Error(val message: String) : PracticeTabUiState
}

/** One chapter's practice list: 第一章练习 -> knowledge point rows. */
data class ChapterPractice(
    val chapterId: String,
    val title: String,
    val knowledgePoints: List<KnowledgePointPracticeSummary>,
)

/**
 * Practice tab ViewModel: chapter outline + per-KP question counts + answer
 * history + in-progress sessions, all observed from Room (offline-first).
 * The UI never touches DAOs directly.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PracticeViewModel @Inject constructor(
    private val contentRepository: ContentRepository,
    private val practiceRepository: PracticeRepository,
    private val chapterTestRepository: ChapterTestRepository,
    wrongAnswerHistoryRepository: WrongAnswerHistoryRepository,
) : ViewModel() {

    val randomOverview: StateFlow<RandomPracticeOverview?> =
        practiceRepository.observeRandomPracticeOverview(BUNDLED_COURSE_ID)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun startRandomPractice(onStarted: (String) -> Unit) {
        viewModelScope.launch {
            when (val result = practiceRepository.startOrResumeRandom(BUNDLED_COURSE_ID)) {
                is PracticeRepository.RandomStartResult.Started -> onStarted(result.session.id)
                is PracticeRepository.RandomStartResult.Resumed -> onStarted(result.session.id)
                PracticeRepository.RandomStartResult.NoQuestions -> Unit
            }
        }
    }

    val wrongHistory: StateFlow<WrongAnswerHistory?> =
        wrongAnswerHistoryRepository.observeHistory().stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000), null,
        )

    private val _bootstrap = MutableStateFlow<Boolean>(false)
    val bootstrap: StateFlow<Boolean> = _bootstrap.asStateFlow()

    /** Ordered chapter test overviews for the Practice tab section (P4-01 §26). */
    val chapterTestOverviews: StateFlow<List<ChapterTestOverview>> =
        chapterTestRepository.observeCourseOverviews(BUNDLED_COURSE_ID)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    private val chapters = contentRepository.observeChapters(BUNDLED_COURSE_ID)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val uiState: StateFlow<PracticeTabUiState> = chapters.flatMapLatest { outline ->
        if (outline.isEmpty()) {
            flowOf(PracticeTabUiState.Loading as PracticeTabUiState)
        } else {
            val chapterFlows = outline.map { chapter ->
                practiceRepository.observeKnowledgePointPracticeSummaries(chapter.chapterId)
                    .map { summaries ->
                        ChapterPractice(
                            chapterId = chapter.chapterId,
                            title = chapter.title,
                            knowledgePoints = summaries,
                        )
                    }
            }
            combine(chapterFlows) { list ->
                PracticeTabUiState.Ready(list.toList()) as PracticeTabUiState
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PracticeTabUiState.Loading,
    )

    init {
        viewModelScope.launch {
            contentRepository.ensureBundledContent()
            _bootstrap.value = true
        }
    }

    /**
     * Start or resume practice for a knowledge point, then hand the session id
     * to the navigation callback. No-op on NoQuestions (the UI disables the
     * button in that case; this is a defensive second gate).
     */
    fun startPractice(knowledgePointId: String, onStarted: (String) -> Unit) {
        viewModelScope.launch {
            when (val result = practiceRepository.startOrResume(knowledgePointId)) {
                is PracticeRepository.StartResult.Started -> onStarted(result.session.id)
                is PracticeRepository.StartResult.Resumed -> onStarted(result.session.id)
                PracticeRepository.StartResult.NoQuestions -> Unit
            }
        }
    }

    private companion object {
        const val BUNDLED_COURSE_ID = "hello-agents.zh-cn"
    }
}
