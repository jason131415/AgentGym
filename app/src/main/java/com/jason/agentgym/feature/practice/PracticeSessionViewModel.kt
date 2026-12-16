package com.jason.agentgym.feature.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.OptionShuffler
import com.jason.agentgym.domain.model.PracticeJudger
import com.jason.agentgym.domain.model.PracticeQuestion
import com.jason.agentgym.domain.model.PracticeSession
import com.jason.agentgym.domain.model.PracticeSessionStatus
import com.jason.agentgym.domain.model.PracticeSummary
import com.jason.agentgym.domain.model.QuestionType
import com.jason.agentgym.domain.model.UserAnswerRecord
import com.jason.agentgym.domain.repository.ContentRepository
import com.jason.agentgym.domain.repository.PracticeRepository
import com.jason.agentgym.domain.repository.QuestionRepository
import com.jason.agentgym.domain.repository.ReviewRepository
import com.jason.agentgym.domain.review.ReviewScheduleState
import com.jason.agentgym.domain.review.ReviewScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Practice session UI state (P1-04 §44, P2-01 §36-40).
 *
 *  - [Question]: one question, one screen, selectable options, submit gate;
 *  - [Explanation]: after submit, the SAME screen shows 正确/错误 + 你的答案 +
 *    正确答案 + explanation + SourceRef + (wrong) 重新学习;
 *  - [Completed]: summary after the last question / re-entering a completed
 *    session. For REVIEW sessions it carries [ReviewCompletionInfo] so the page
 *    can say 下一次复习：3 天后 / 本轮复习周期已完成 / 建议继续巩固.
 */
sealed interface PracticeSessionUiState {
    data object Loading : PracticeSessionUiState

    data class Question(
        val session: PracticeSession,
        val index: Int,
        val total: Int,
        val question: PracticeQuestion,
        val selectedOptionIds: Set<String>,
        val isSubmitting: Boolean,
    ) : PracticeSessionUiState

    data class Explanation(
        val session: PracticeSession,
        val index: Int,
        val total: Int,
        val question: PracticeQuestion,
        val answer: UserAnswerRecord,
        val isLast: Boolean,
        val knowledgePointId: String?,
        val knowledgePointTitle: String?,
        val isSubmitting: Boolean,
    ) : PracticeSessionUiState

    data class Completed(
        val summary: PracticeSummary,
        /** Non-null ONLY for mode = REVIEW sessions (P2-01 §39-40). */
        val reviewInfo: ReviewCompletionInfo?,
        val isRandom: Boolean = false,
    ) : PracticeSessionUiState

    data class Error(val message: String) : PracticeSessionUiState
}

/**
 * REVIEW completion-page facts (P2-01 §39-40). Derived from the schedule AFTER
 * the review answer was persisted — the VM only reads, it never computes
 * intervals itself.
 */
data class ReviewCompletionInfo(
    /** true when the +30 天 stage was passed: 本轮复习周期已完成. */
    val cycleCompleted: Boolean,
    /** whether the just-finished review answer was correct. */
    val answeredCorrectly: Boolean,
    /** Days until the next review (null when cycleCompleted). */
    val nextReviewDays: Int?,
)

/** Everything the session screen needs, rebuilt on every DB emission. */
private data class SessionData(
    val session: PracticeSession,
    /** Questions in SESSION order, with per-session deterministic option order. */
    val questions: List<PracticeQuestion?>,
    val answersById: Map<String, UserAnswerRecord>,
)

/**
 * One-question-per-screen practice ViewModel (P1-04 §28-37, P2-01 §36-40).
 *
 * - Session + answers come from Room (offline); Explanation state is DERIVED:
 *   the viewed question has an answer -> Explanation, else Question input.
 * - Option order is deterministic per (sessionId, questionId)
 *   ([OptionShuffler]) — recomposition / recreate / restart never reshuffle.
 * - Correctness is computed ONLY by the repository (set equality on optionIds);
 *   this ViewModel never judges answers itself.
 * - For mode = REVIEW, the linked ReviewSchedule is OBSERVED (never modified by
 *   the UI): after the answer is committed the completion page derives
 *   下一次复习：N 天后 from the schedule's post-answer state.
 */
@HiltViewModel
class PracticeSessionViewModel @Inject constructor(
    private val practiceRepository: PracticeRepository,
    private val questionRepository: QuestionRepository,
    private val contentRepository: ContentRepository,
    private val reviewRepository: ReviewRepository,
) : ViewModel() {

    private val _data = MutableStateFlow<SessionData?>(null)
    private val _viewedIndex = MutableStateFlow(0)
    private val _selection = MutableStateFlow<Set<String>>(emptySet())
    private val _isSubmitting = MutableStateFlow(false)
    private val _finished = MutableStateFlow(false)
    private val _kpTitles = MutableStateFlow<Map<String, String>>(emptyMap())
    private val _schedule = MutableStateFlow<ReviewScheduleState?>(null)

    /** Base-order question cache: never re-queried per recomposition. */
    private val questionCache = mutableMapOf<String, PracticeQuestion>()

    /**
     * The ViewModel may outlive a single session visit (Activity-scoped in
     * Navigation3), so re-initialization is keyed by SESSION ID: a second
     * practice on the same knowledge point (or a different one) must load the
     * NEW session instead of being swallowed by a one-shot guard.
     */
    private var initializedSessionId: String? = null

    /** Collector for the current session's flow; cancelled on re-initialize. */
    private var loadJob: kotlinx.coroutines.Job? = null
    private var titleJob: kotlinx.coroutines.Job? = null
    private var scheduleJob: kotlinx.coroutines.Job? = null

    val uiState: StateFlow<PracticeSessionUiState> = combine(
        combine(_data, _viewedIndex, _selection) { d, v, s -> Triple(d, v, s) },
        combine(_isSubmitting, _finished, _kpTitles, _schedule) { s, f, t, sch -> Tuple4(s, f, t, sch) },
    ) { first, second ->
        val (data, viewedIndex, selection) = first
        val (isSubmitting, finished, kpTitles, schedule) = second
        val d = data
        if (d == null) {
            PracticeSessionUiState.Loading
        } else if (finished || (d.session.status == PracticeSessionStatus.COMPLETED && viewedIndex >= d.session.questionIds.size)) {
            PracticeSessionUiState.Completed(
                summary = PracticeSummary(
                    sessionId = d.session.id,
                    knowledgePointTitle = d.session.knowledgePointId?.let(kpTitles::get).orEmpty(),
                    totalQuestions = d.session.questionIds.size,
                    correctCount = d.answersById.values.count { it.isCorrect },
                    incorrectCount = d.answersById.values.count { !it.isCorrect },
                ),
                reviewInfo = d.session.reviewCompletionInfo(schedule, d.answersById),
                isRandom = d.session.isRandom,
            )
        } else if (d.questions.size != d.session.questionIds.size) {
            // An in-progress session may outlive a content update that removed
            // its question. Keep the user history and show a recoverable page.
            PracticeSessionUiState.Error("题目内容暂不可用")
        } else {
            val safeIndex = viewedIndex.coerceIn(0, d.questions.lastIndex.coerceAtLeast(0))
            val question = d.questions[safeIndex]
            val answer = question?.let { d.answersById[it.questionId] }
            if (question == null) {
                PracticeSessionUiState.Error("历史题目快照不可恢复")
            } else if (answer != null) {
                PracticeSessionUiState.Explanation(
                    session = d.session,
                    index = safeIndex,
                    total = d.questions.size,
                    question = question,
                    answer = answer,
                    isLast = safeIndex == d.questions.lastIndex,
                    knowledgePointId = d.session.knowledgePointIdForQuestion(safeIndex),
                    knowledgePointTitle = d.session.knowledgePointIdForQuestion(safeIndex)?.let(kpTitles::get),
                    isSubmitting = isSubmitting,
                )
            } else {
                PracticeSessionUiState.Question(
                    session = d.session,
                    index = safeIndex,
                    total = d.questions.size,
                    question = question,
                    selectedOptionIds = selection,
                    isSubmitting = isSubmitting,
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = kotlinx.coroutines.flow.SharingStarted.Eagerly,
        initialValue = PracticeSessionUiState.Loading,
    )

    /** Called once per session visit (guarded by session id). */
    fun initialize(sessionId: String) {
        if (initializedSessionId == sessionId) return
        initializedSessionId = sessionId
        // Reset all transient state so a previous session's screen never leaks
        // into the new one (visible when the VM instance is reused).
        _data.value = null
        questionCache.clear()
        _viewedIndex.value = 0
        _selection.value = emptySet()
        _isSubmitting.value = false
        _finished.value = false
        _kpTitles.value = emptyMap()
        _schedule.value = null
        // Cancel collectors from a previous session so a stale emission can
        // never overwrite the new session's data.
        loadJob?.cancel()
        titleJob?.cancel()
        scheduleJob?.cancel()
        loadJob = viewModelScope.launch {
            practiceRepository.observeSession(sessionId).collect { session ->
                if (session == null) {
                    _data.value = null
                    return@collect
                }
                val displayQuestions = session.questionIds.map { id ->
                    val base = questionCache.getOrPut(id) {
                        practiceRepository.getSessionQuestion(session.id, id) ?: return@map null
                    }
                    base.copy(
                        options = OptionShuffler.displayOptions(
                            options = base.options,
                            shuffleOptions = base.shuffleOptions,
                            sessionId = session.id,
                            questionId = id,
                        ),
                    )
                }
                val answersById = practiceRepository.getAnswersForSession(session.id)
                    .associateBy { it.questionId }
                _data.value = SessionData(
                    session = session,
                    questions = displayQuestions,
                    answersById = answersById,
                )
            }
        }
        // One-shot: knowledge point title for the explanation / summary pages.
        titleJob = viewModelScope.launch {
            practiceRepository.getSession(sessionId)?.let { first ->
                first.questionIds.indices.mapNotNull(first::knowledgePointIdForQuestion).distinct()
                    .forEach { kpId ->
                        launch {
                            contentRepository.observeKnowledgePointTitle(kpId).collect { title ->
                                if (title != null) _kpTitles.value = _kpTitles.value + (kpId to title)
                            }
                        }
                    }
            }
        }
        // P2-01: REVIEW sessions observe their schedule (read-only) so the
        // completion page can show the post-answer next-review time.
        scheduleJob = viewModelScope.launch {
            practiceRepository.getSession(sessionId)?.let { first ->
                val scheduleId = first.reviewScheduleId
                if (first.isReview && scheduleId != null) {
                    reviewRepository.observeSchedule(scheduleId).collect { _schedule.value = it }
                } else {
                    _schedule.value = null
                }
            }
        }
    }

    /** The screen reports which question is being viewed (restore + 下一题). */
    fun showQuestion(index: Int) {
        val safe = if (index < 0) 0 else index
        if (_viewedIndex.value != safe) {
            _viewedIndex.value = safe
            _selection.value = emptySet()
        }
    }

    /** Radio-style (single / true_false / scenario) or toggle (multiple). */
    fun selectOption(optionId: String, type: QuestionType) {
        val current = _selection.value
        val next = when (type) {
            QuestionType.MULTIPLE_CHOICE ->
                if (optionId in current) current - optionId else current + optionId

            else ->
                if (current == setOf(optionId)) emptySet() else setOf(optionId)
        }
        _selection.value = next
    }

    /** Submit the CURRENT question; answer + index advance are transactional. */
    fun submit() {
        val d = _data.value ?: return
        val question = d.questions.getOrNull(d.session.currentQuestionIndex) ?: return
        val selection = _selection.value
        if (PracticeJudger.selectionError(question.type, selection) != null) return
        if (_isSubmitting.value) return
        _isSubmitting.value = true
        viewModelScope.launch {
            try {
                when (val result = practiceRepository.submitAnswer(
                    sessionId = d.session.id,
                    questionId = question.questionId,
                    selectedOptionIds = selection,
                )) {
                    is PracticeRepository.SubmitResult.Submitted -> Unit // session flow refreshes state
                    is PracticeRepository.SubmitResult.AlreadyAnswered -> Unit
                    is PracticeRepository.SubmitResult.InvalidSelection -> Unit
                    PracticeRepository.SubmitResult.SessionNotFound -> Unit
                    PracticeRepository.SubmitResult.SessionAlreadyCompleted -> Unit
                }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    /**
     * 下一题 advancement lives in the SCREEN: the saveable `viewedIndex` is
     * the single source of truth and is mutated first, then mirrored here via
     * [showQuestion]. The ViewModel intentionally exposes no advance method —
     * a VM-side advance desynced from the screen's saved value and let Activity recreation restore an older question.
     */

    /** User tapped 完成练习/完成复习 on the last explanation -> Completed summary. */
    fun finish() {
        _finished.value = true
    }

    private fun PracticeSession.reviewCompletionInfo(
        schedule: ReviewScheduleState?,
        answersById: Map<String, UserAnswerRecord>,
    ): ReviewCompletionInfo? {
        if (!isReview) return null
        val cycleCompleted = schedule?.status == ReviewScheduler.STATUS_COMPLETED
        val lastAnswer = answersById.values.firstOrNull()
        return ReviewCompletionInfo(
            cycleCompleted = cycleCompleted,
            answeredCorrectly = lastAnswer?.isCorrect ?: false,
            nextReviewDays = if (cycleCompleted) null else schedule?.stage?.let { ReviewScheduler.intervalDaysForStage(it) },
        )
    }

    /** Small tuple holder for the combine block. */
    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
