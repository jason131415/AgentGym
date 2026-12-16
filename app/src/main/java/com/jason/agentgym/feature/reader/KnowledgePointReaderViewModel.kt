package com.jason.agentgym.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import com.jason.agentgym.data.progress.session.StudySessionTracker
import com.jason.agentgym.domain.model.FavoriteItem
import com.jason.agentgym.domain.model.HighlightItem
import com.jason.agentgym.domain.model.KnowledgePointDetail
import com.jason.agentgym.domain.model.KnowledgeProgress
import com.jason.agentgym.domain.model.KnowledgeProgressStatus
import com.jason.agentgym.domain.model.NoteItem
import com.jason.agentgym.domain.model.ReaderPosition
import com.jason.agentgym.domain.repository.ContentRepository
import com.jason.agentgym.domain.repository.LearningProgressRepository
import com.jason.agentgym.domain.repository.LearningToolsRepository
import com.jason.agentgym.domain.repository.PracticeRepository
import com.jason.agentgym.domain.repository.QuestionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Single UI state for the knowledge point reader (P1-03 §28, + P1-04 practice entry). */
sealed interface ReaderUiState {
    data object Loading : ReaderUiState

    data class Ready(
        val detail: KnowledgePointDetail,
        val progress: KnowledgeProgress,
        /** One-shot restore target; the screen scrolls there on first Ready. */
        val restoredPosition: ReaderPosition,
        val isCompleted: Boolean,
        /** Guards the complete action against double taps. */
        val isCompleting: Boolean,
        /** Reviewed checkpoint questions available for this KP (P1-04 §38). */
        val checkpointQuestionCount: Int,
        /** Reactive favorite state for the current knowledge point (P5-02C). */
        val isFavorite: Boolean,
        /** Reactive notes keyed by block id, scoped to this KP's blocks. */
        val notesByBlockId: Map<String, NoteItem>,
        /** Reactive highlighted block ids, scoped to this KP's blocks. */
        val highlightedBlockIds: Set<String>,
        val isFavoritePending: Boolean = false,
        val pendingHighlightBlockIds: Set<String> = emptySet(),
        val pendingNoteBlockIds: Set<String> = emptySet(),
        val operationError: String? = null,
        val isSessionEndPending: Boolean = false,

    ) : ReaderUiState

    data class Error(val message: String) : ReaderUiState
}

/**
 * Knowledge point reader ViewModel.
 *
 * - Data comes exclusively from Room via [ContentRepository] /
 *   [LearningProgressRepository] — never from assets JSON, never from DAO.
 * - The foreground study session is started once per reader visit and
 *   paused/resumed with the app lifecycle ([onForeground] / [onBackground]);
 *   leaving the reader ends it ([leaveReader]).
 * - Completing a knowledge point is an explicit user action
 *   ([completeKnowledgePoint]); double taps are ignored while in flight, and a
 *   database error must not crash the app (the button is simply re-enabled).
 */
@HiltViewModel
class KnowledgePointReaderViewModel @Inject constructor(
    private val contentRepository: ContentRepository,
    private val progressRepository: LearningProgressRepository,
    private val sessionTracker: StudySessionTracker,
    private val questionRepository: QuestionRepository,
    private val practiceRepository: PracticeRepository,
    private val learningToolsRepository: LearningToolsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ReaderUiState>(ReaderUiState.Loading)
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private var knowledgePointId: String? = null
    private var observeJob: Job? = null
    private class Visit(
        val generation: Long,
        val kpId: String,
        /** The visit this one replaces; its session must be settled first. */
        private val previous: Visit? = null,
    ) {
        var session: Deferred<String>? = null
        var foreground = true
        var left = false
        /** Set when [startSessionFor] could not obtain a session. */
        var startFailed = false

        /** Read lazily: the departed visit may still be assigning its session. */
        val predecessor: Deferred<String>?
            get() = previous?.session
    }
    private data class Request(
        val id: Long, val visit: Visit, val operation: String,
        val blockId: String? = null, val desired: Boolean? = null,
        var applied: Boolean = false,
    ) {
        val key get() = "${visit.kpId}/${if (operation == "save" || operation == "delete") "note" else operation}/${blockId.orEmpty()}"
    }
    private var generation = 0L
    private var requestSequence = 0L
    private var visit: Visit? = null
    private val requests = mutableMapOf<String, Request>()
    private val confirmedCompletions = mutableSetOf<String>()
    private var snapshot: ReaderUiState.Ready? = null
    private var operationError: String? = null
    private var retry: (() -> Unit)? = null
    // Session-closure failure is a separate obligation: it outlives unrelated
    // favourite/highlight/note actions AND navigation, because the row it refers
    // to is still open in the database.
    private var sessionEndError: String? = null
    private var sessionEndRetry: (() -> Unit)? = null
    /** Session id whose closure is not confirmed yet; cleared only on success. */
    private var unsettledSessionId: String? = null
    private var sessionEndPending = false

    private fun owns(request: Request) = visit === request.visit
    private fun belongsToPage(blockId: String): Boolean = snapshot?.detail?.cards
        ?.any { card -> card.blocks.any { it.id == blockId } } == true

    private fun publish() {
        val data = snapshot ?: return
        requests.values.toList().filter { it.visit.kpId == data.detail.knowledgePointId && it.applied }.forEach { r ->
            val observed = when (r.operation) {
                "complete" -> data.isCompleted
                "favorite" -> data.isFavorite == r.desired
                "highlight" -> (r.blockId in data.highlightedBlockIds) == r.desired
                else -> false
            }
            if (observed && requests[r.key]?.id == r.id) requests.remove(r.key)
        }
        val pending = requests.values.filter { it.visit.kpId == data.detail.knowledgePointId }
        _uiState.value = data.copy(
            isCompleting = pending.any { it.operation == "complete" && !it.applied },
            isFavoritePending = pending.any { it.operation == "favorite" },
            pendingHighlightBlockIds = pending.filter { it.operation == "highlight" }.mapNotNull { it.blockId }.toSet(),
            pendingNoteBlockIds = pending.filter { it.operation == "save" || it.operation == "delete" }.mapNotNull { it.blockId }.toSet(),
            operationError = sessionEndError ?: operationError,
            isSessionEndPending = sessionEndPending,
        )
    }

    private fun accept(operation: String, blockId: String? = null, desired: Boolean? = null): Request? {
        val owner = visit ?: return null
        if (_uiState.value !is ReaderUiState.Ready || (blockId != null && !belongsToPage(blockId))) return null
        val request = Request(++requestSequence, owner, operation, blockId, desired)
        if (requests.containsKey(request.key)) return null
        requests[request.key] = request // synchronous, before launch or any suspension
        operationError = null
        retry = null
        publish()
        return request
    }

    private fun release(request: Request) {
        if (requests[request.key]?.id == request.id) requests.remove(request.key)
        publish()
    }

    private fun failure(request: Request, message: String, action: () -> Unit) {
        if (owns(request)) {
            operationError = message
            retry = action
            publish()
        }
    }

    /** Session-closure failure survives every unrelated tool action. */
    private fun sessionEndFailure(request: Request, message: String, action: () -> Unit) {
        if (!owns(request)) return
        sessionEndError = message
        sessionEndRetry = action
        publish()
    }

    private fun clearSessionEndFailure() {
        sessionEndError = null
        sessionEndRetry = null
    }

    fun retryLastOperation() { sessionEndRetry?.invoke() ?: retry?.invoke() }
    fun dismissOperationError() { operationError = null; retry = null; publish() }

    private data class PositionWrite(
        val knowledgePointId: String,
        val cardId: String,
        val blockIndex: Int,
        val version: Long,
    )

    private val positionLock = Any()
    private var movementVersion = 0L
    // Latest unsaved movement per KP; replacing A with B never changes A's identity.
    private val pendingPositions = linkedMapOf<String, PositionWrite>()
    private val persistedVersions = mutableMapOf<String, Long>()
    private var inFlightPosition: PositionWrite? = null
    private var positionWriter: Job? = null

    /** Called once per reader visit (guarded by the live visit's identity). */
    fun initialize(knowledgePointId: String) {
        val previous = visit
        // A repeated initialize inside the same live visit stays idempotent.
        // Re-entering the same knowledge point AFTER that visit left is a new
        // visit: it needs its own observation chain and its own study session,
        // otherwise the returning user would keep the departed visit's session.
        if (this.knowledgePointId == knowledgePointId && previous != null && !previous.left) return
        observeJob?.cancel()
        synchronized(positionLock) {
            this.knowledgePointId = knowledgePointId
        }
        // Same-KP initialization returns above without dropping pending work.
        // Old-KP work remains bound to its original identity until it succeeds.
        flushReadingPosition()
        val owner = Visit(++generation, knowledgePointId, previous)
        visit = owner
        snapshot = null
        operationError = null
        retry = null
        // An unresolved close is a database fact, not a message: it survives
        // navigation so its retry can still finish that row.
        if (unsettledSessionId == null) {
            sessionEndError = null
            sessionEndRetry = null
        }
        sessionEndPending = false
        _uiState.value = ReaderUiState.Loading
        observeJob = viewModelScope.launch {
            val detailFlow = contentRepository.observeKnowledgePointDetail(knowledgePointId)
            val progressFlow = progressRepository.observeKnowledgeProgress(knowledgePointId)
            val questionCountFlow = questionRepository.observeCheckpointQuestionCount(knowledgePointId)
            // One long-lived collector chain for ALL learning-tools state (never a
            // per-block collector). The favorite is scoped to this KP; notes /
            // highlights are observed globally and filtered to this KP's blocks.
            val toolsFlow = combine(
                learningToolsRepository.observeFavorite(knowledgePointId),
                learningToolsRepository.observeNotes(),
                learningToolsRepository.observeHighlights(),
            ) { favorite, notes, highlights ->
                ReaderToolsSnapshot(favorite, notes, highlights)
            }
            combine(detailFlow, progressFlow, questionCountFlow, toolsFlow) { detail, progress, questionCount, tools ->
                when {
                    detail == null -> ReaderUiState.Error("知识点不存在或已被移除")

                    else -> {
                        if (owner.session == null) {
                            owner.session = startSessionFor(owner)
                        }
                        val blockIds = detail.cards
                            .flatMap { card -> card.blocks.map { it.id } }
                            .toSet()
                        ReaderUiState.Ready(
                            detail = detail,
                            progress = progress,
                            restoredPosition = resolveRestoredPosition(progress, detail),
                            isCompleted = progress.status == KnowledgeProgressStatus.COMPLETED,
                            isCompleting = false,
                            checkpointQuestionCount = questionCount,
                            isFavorite = tools.favorite != null,
                            notesByBlockId = tools.notes
                                .filter { it.blockId in blockIds }
                                .associateBy { it.blockId },
                            highlightedBlockIds = tools.highlights
                                .map { it.blockId }
                                .filter { it in blockIds }
                                .toSet(),
                        )
                    }
                }
            }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (visit === owner) {
                        snapshot = null
                        requests.entries.removeAll { it.value.visit.kpId == owner.kpId && it.value.applied }
                        _uiState.value = ReaderUiState.Error("阅读内容加载失败")
                    }
                }
                .collect { state ->
                    if (visit === owner) {
                        if (state is ReaderUiState.Ready) {
                            snapshot = state
                            val validBlocks = state.detail.cards.flatMap { it.blocks }.map { it.id }.toSet()
                            requests.entries.removeAll { it.value.applied && it.value.visit.kpId == owner.kpId &&
                                it.value.blockId != null && it.value.blockId !in validBlocks }
                            publish()
                        } else {
                            snapshot = null
                            requests.entries.removeAll { it.value.applied && it.value.visit.kpId == owner.kpId }
                            _uiState.value = state
                        }
                    }
                }
        }
    }

    private fun startSessionFor(owner: Visit): Deferred<String> = viewModelScope.async {
        owner.startFailed = false
        try {
            // A superseded visit must finish before this one starts. The tracker
            // keeps its row open while the old end is still queued, so starting
            // first would hand that row to this visit — and the old visit's late
            // end would then close THIS visit's session. A failing settle
            // propagates: no row may exist for a visit whose predecessor is open.
            owner.predecessor?.let { old ->
                val oldId = try {
                    old.await()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null // the departed visit never produced a session
                }
                if (oldId != null) sessionTracker.endSession(oldId)
            }
            val id = sessionTracker.startSession(owner.kpId).sessionId
            if (owner.left) sessionTracker.endSession(id)
            else if (!owner.foreground) sessionTracker.pause(id)
            id
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            owner.startFailed = true
            throw failure
        }
    }

    class LifecycleCallbacks(
        val onForeground: () -> Unit,
        val onBackground: () -> Unit,
        val onLeave: () -> Unit,
    )

    /** The screen retains these callbacks for its own visit, including onDispose. */
    fun lifecycleCallbacks(): LifecycleCallbacks {
        val owner = checkNotNull(visit)
        return LifecycleCallbacks(
            { sessionLifecycle(owner, "resume") },
            { flushReadingPosition(); sessionLifecycle(owner, "pause") },
            { flushReadingPosition(); sessionLifecycle(owner, "end") },
        )
    }

    fun onForeground() { visit?.let { sessionLifecycle(it, "resume") } }
    fun onBackground() { flushReadingPosition(); visit?.let { sessionLifecycle(it, "pause") } }
    fun leaveReader() { flushReadingPosition(); visit?.let { sessionLifecycle(it, "end") } }

    private fun sessionLifecycle(owner: Visit, action: String) {
        when (action) {
            "resume" -> owner.foreground = true
            "pause" -> owner.foreground = false
            "end" -> owner.left = true
        }
        viewModelScope.launch {
            try {
                owner.session?.await()?.let { id ->
                    when (action) {
                        "resume" -> if (!owner.left) sessionTracker.resume(id)
                        "pause" -> sessionTracker.pause(id)
                        "end" -> sessionTracker.endSession(id)
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Completion has its own recoverable end feedback. */ }
        }
    }

    /**
     * Accepts a new qualified movement from the Reader's existing input gate.
     * The screen deduplicates callbacks within a movement. A later real movement
     * may revisit the same business position and must still form a new version.
     */
    fun saveReadingPosition(cardId: String, blockIndex: Int) {
        synchronized(positionLock) {
            val kpId = knowledgePointId ?: return
            pendingPositions[kpId] = PositionWrite(kpId, cardId, blockIndex, ++movementVersion)
        }
        flushReadingPosition()
    }

    /** Completion persistence and session closure are separate stages. */
    fun completeKnowledgePoint() {
        val current = snapshot ?: return
        val kpId = current.detail.knowledgePointId
        if (current.isCompleted || kpId in confirmedCompletions) return
        val request = accept("complete") ?: return
        viewModelScope.launch {
            try {
                val version = contentRepository.currentContentVersion(kpId).orEmpty()
                progressRepository.completeKnowledgePoint(kpId, version)
                confirmedCompletions += kpId
                request.applied = true
                publish()
                finishSession(request)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failure(request, "完成阅读保存失败，可重试", ::completeKnowledgePoint)
            } finally {
                if (!request.applied) release(request)
            }
        }
    }

    private suspend fun finishSession(request: Request) {
        if (owns(request)) { sessionEndPending = true; publish() }
        try {
            val sessionId = checkNotNull(request.visit.session).await()
            // Recorded BEFORE the call: a failed close must never lose the id.
            unsettledSessionId = sessionId
            sessionTracker.endSession(sessionId)
            unsettledSessionId = null
            if (owns(request)) clearSessionEndFailure()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            sessionEndFailure(request, "阅读完成已保存，学习时段结束失败，可重试", ::retryUnsettledSession)
        } finally {
            if (owns(request)) { sessionEndPending = false; publish() }
        }
    }

    /**
     * Retries the pending close by session id, not by visit. That keeps the
     * obligation recoverable after navigation, and the identity-checked end can
     * never touch a session that is current for another visit.
     */
    private fun retryUnsettledSession() {
        if (sessionEndPending) return
        val sessionId = unsettledSessionId ?: return
        operationError = null
        retry = null
        sessionEndPending = true
        publish()
        viewModelScope.launch {
            try {
                sessionTracker.endSession(sessionId)
                unsettledSessionId = null
                clearSessionEndFailure()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Still unresolved: keep the obligation and the message.
            } finally {
                sessionEndPending = false
                publish()
                startFailedVisitSessionIfNeeded()
            }
        }
    }

    /**
     * A start blocked by an unsettled close leaves the visit without any session
     * (deliberately: no unexplained open row). Once that close succeeds the visit
     * gets its own session without requiring another re-entry.
     */
    private fun startFailedVisitSessionIfNeeded() {
        val current = visit ?: return
        if (unsettledSessionId != null) return
        if (!current.startFailed) return
        current.session = startSessionFor(current)
    }

    /**
     * Reader -> practice (P1-04 §38): start or resume the checkpoint practice
     * for this knowledge point and hand the session id to the navigation
     * callback. NoQuestions never happens when the entry button is shown
     * (count > 0); the guard is defensive.
     */
    fun startPractice(onStarted: (String) -> Unit) {
        val kpId = knowledgePointId ?: return
        viewModelScope.launch {
            when (val result = practiceRepository.startOrResume(kpId)) {
                is PracticeRepository.StartResult.Started -> onStarted(result.session.id)
                is PracticeRepository.StartResult.Resumed -> onStarted(result.session.id)
                PracticeRepository.StartResult.NoQuestions -> Unit
            }
        }
    }

    // --------------------------- P5-02C learning tools ---------------------------

    /** Repository snapshots remain the source of displayed facts. */
    fun toggleFavorite() {
        val current = snapshot ?: return
        setFavorite(!current.isFavorite)
    }

    private fun setFavorite(desired: Boolean) {
        val request = accept("favorite", desired = desired) ?: return
        mutate(request, "收藏保存失败，可重试", { setFavorite(desired) }) {
            learningToolsRepository.setFavorite(request.visit.kpId, desired)
        }
    }

    fun toggleHighlight(blockId: String) {
        val current = snapshot ?: return
        setHighlight(blockId, blockId !in current.highlightedBlockIds)
    }

    private fun setHighlight(blockId: String, desired: Boolean) {
        val request = accept("highlight", blockId, desired) ?: return
        mutate(request, "高亮保存失败，可重试", { setHighlight(blockId, desired) }) {
            learningToolsRepository.setHighlight(blockId, desired)
        }
    }

    private fun mutate(request: Request, message: String, again: () -> Unit, action: suspend () -> Boolean) {
        viewModelScope.launch {
            try {
                check(action())
                request.applied = true
                publish()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { failure(request, message, again) }
            finally { if (!request.applied) release(request) }
        }
    }

    fun saveNote(blockId: String, noteText: String, onResult: (Boolean) -> Unit) {
        noteMutation("save", blockId, onResult) { learningToolsRepository.saveNote(blockId, noteText) }
    }

    fun deleteNote(blockId: String, onResult: (Boolean) -> Unit = {}) {
        noteMutation("delete", blockId, onResult) {
            learningToolsRepository.deleteNote(blockId)
            true
        }
    }

    private fun noteMutation(operation: String, blockId: String, onResult: (Boolean) -> Unit, action: suspend () -> Boolean) {
        val request = accept(operation, blockId) ?: run { onResult(false); return }
        viewModelScope.launch {
            var success = false
            try { success = action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Dialog keeps the exact draft and offers retry. */ }
            finally { release(request) }
            if (owns(request)) onResult(success)
        }
    }

    private fun flushReadingPosition() {
        val writer = synchronized(positionLock) {
            if (positionWriter != null || pendingPositions.isEmpty()) return
            // A finite drain owns its Job, rather than the ViewModel lifecycle.
            // Clearing a navigation owner cannot cancel already accepted writes.
            // No long-lived application scope or idle worker is retained.
            CoroutineScope(Dispatchers.Main.immediate).launch(start = CoroutineStart.LAZY) {
                drainReadingPositions()
            }.also { positionWriter = it }
        }
        writer.start()
    }

    private suspend fun drainReadingPositions() {
        val owner = currentCoroutineContext()[Job]
        // One failed version is attempted once per drain. A subsequent flush can
        // retry it; a newer movement or another KP can proceed in this drain.
        val failedVersions = mutableSetOf<Long>()
        try {
            while (true) {
                val write = synchronized(positionLock) {
                    pendingPositions.values.firstOrNull { it.version !in failedVersions }
                        ?.also { inFlightPosition = it }
                        ?: run {
                            inFlightPosition = null
                            positionWriter = null
                            return
                        }
                }
                try {
                    progressRepository.saveReadingPosition(
                        write.knowledgePointId, write.cardId, write.blockIndex,
                    )
                    synchronized(positionLock) {
                        persistedVersions[write.knowledgePointId] = write.version
                        // A's completion must never clear a newer pending B.
                        if (pendingPositions[write.knowledgePointId]?.version == write.version) {
                            pendingPositions.remove(write.knowledgePointId)
                        }
                        inFlightPosition = null
                    }
                } catch (failure: Exception) {
                    // Includes repository cancellation: success was not confirmed.
                    // The independent drain itself is not lifecycle-cancelled.
                    failedVersions += write.version
                    synchronized(positionLock) { inFlightPosition = null }
                    android.util.Log.e("ReaderPosition", "Failed to save movement ${write.version}", failure)
                }
            }
        } finally {
            synchronized(positionLock) {
                if (positionWriter === owner) {
                    inFlightPosition = null
                    positionWriter = null
                }
            }
        }
    }

    /**
     * Maps persisted progress to a safe restore target (P1-03 §12):
     *  - no saved position -> (null, null): start at the top, no scrolling;
     *  - currentCardId unknown -> first card of the knowledge point, block 0;
     *  - currentBlockIndex out of the card's range -> that card's first block;
     *  - otherwise -> (currentCardId, currentBlockIndex).
     */
    private fun resolveRestoredPosition(
        progress: KnowledgeProgress,
        detail: KnowledgePointDetail,
    ): ReaderPosition {
        val savedCardId = progress.currentCardId ?: return ReaderPosition(cardId = null, blockIndex = null)
        val card = detail.cards.firstOrNull { it.cardId == savedCardId }
        if (card == null) {
            val firstCard = detail.cards.firstOrNull()
            return ReaderPosition(cardId = firstCard?.cardId, blockIndex = 0)
        }
        val blockIndex = progress.currentBlockIndex ?: 0
        if (blockIndex < 0 || blockIndex >= card.blocks.size) {
            return ReaderPosition(cardId = card.cardId, blockIndex = 0)
        }
        return ReaderPosition(cardId = card.cardId, blockIndex = blockIndex)
    }
}

/**
 * Single reactive snapshot of the three learning-tools streams (P5-02C). The
 * ViewModel filters notes / highlights down to the current detail's block ids.
 */
private data class ReaderToolsSnapshot(
    val favorite: FavoriteItem?,
    val notes: List<NoteItem>,
    val highlights: List<HighlightItem>,
)
