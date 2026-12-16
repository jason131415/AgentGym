package com.jason.agentgym.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.domain.repository.ReviewRepository
import com.jason.agentgym.domain.review.ReviewDashboard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Review tab UI state (P2-01 §28-33). */
sealed interface ReviewTabUiState {
    data object Loading : ReviewTabUiState

    data class Ready(val dashboard: ReviewDashboard) : ReviewTabUiState

    data class Error(val message: String) : ReviewTabUiState
}

/**
 * Review tab ViewModel (P2-01 §22 / §43).
 *
 * - The dashboard is observed from Room (offline-first); the UI never touches
 *   ReviewDao.
 * - The due/upcoming split boundary `now` is a refreshable state: the screen
 *   calls [refreshNow] on ON_RESUME and after returning from a review session,
 *   so crossing midnight never requires an app restart (no background timer).
 * - Schedule transitions are NEVER decided here — only the repository (inside
 *   the submit transaction) computes +1/+3/+7/+30.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val reviewRepository: ReviewRepository,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    /** Split boundary; refresh on resume so due/upcoming tracks wall time. */
    private val now = MutableStateFlow(timeProvider.nowMillis())

    val uiState: StateFlow<ReviewTabUiState> = now
        .flatMapLatest { t -> reviewRepository.observeReviewDashboard(t) }
        .map<ReviewDashboard, ReviewTabUiState> { ReviewTabUiState.Ready(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ReviewTabUiState.Loading,
        )

    /** Re-read the clock: ON_RESUME / return from a review session. */
    fun refreshNow() {
        now.value = timeProvider.nowMillis()
    }

    /**
     * Start (or resume) the REVIEW session for a schedule, then hand the
     * session id to the navigation callback. QuestionUnavailable (deleted
     * question) never creates a session — the card stays disabled.
     */
    fun startReview(scheduleId: String, onStarted: (String) -> Unit) {
        viewModelScope.launch {
            when (val result = reviewRepository.startOrResumeReview(scheduleId)) {
                is ReviewRepository.StartReviewResult.Started -> onStarted(result.session.id)
                is ReviewRepository.StartReviewResult.Resumed -> onStarted(result.session.id)
                is ReviewRepository.StartReviewResult.NotDue -> refreshNow()
                ReviewRepository.StartReviewResult.ScheduleNotFound -> Unit
                ReviewRepository.StartReviewResult.QuestionUnavailable -> Unit
            }
        }
    }
}
