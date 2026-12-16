package com.jason.agentgym.feature.reader

import androidx.lifecycle.viewModelScope
import com.jason.agentgym.core.database.StudySessionEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.progress.session.StudySessionStore
import com.jason.agentgym.data.progress.session.StudySessionTracker
import com.jason.agentgym.domain.model.*
import com.jason.agentgym.domain.repository.*
import java.lang.reflect.Proxy
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** B3-02B: real VM + real session tracker, only repositories/store are fakes.
 * No Android device, Room, content import, or production hooks are used.
 * Safety assertions intentionally remain red when current behavior violates them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReaderOperationFailureTest {
    private var fixture: Fixture? = null
    @After fun cleanup() {
        fixture?.vm?.viewModelScope?.cancel()
        Dispatchers.resetMain()
    }

    private inline fun <reified T> fake(crossinline call: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, a ->
            if (m.name == "toString") "B3ControlledFake" else call(m.name, a ?: emptyArray())
        } as T

    private class Gate {
        var calls = 0
        var failure = false
        var hold: CompletableDeferred<Unit>? = null
        suspend fun enter() {
            calls++
            hold?.await()
            check(!failure) { "B3 controlled precommit failure" }
        }
    }

    private inner class Fixture {
        val completion = Gate()
        val favorite = Gate()
        val highlight = Gate()
        val deletion = Gate()
        val committed = mutableListOf<String>()
        val progress = mutableMapOf<String, MutableStateFlow<KnowledgeProgress>>()
        val favorites = mutableMapOf<String, MutableStateFlow<FavoriteItem?>>()
        val notes = MutableStateFlow<List<NoteItem>>(listOf(note("A")))
        val highlights = MutableStateFlow<List<HighlightItem>>(emptyList())
        var failEnd = false
        var endAttempts = 0
        /** U-01b: fails only the close persistence of one specific session. */
        var failCloseId: String? = null
        var failCloseRemaining = 0
        /** Controllable foreground clock (U-01 timing assertions). */
        var now = 100L
        val sessions = linkedMapOf<String, StudySessionEntity>()
        val session: StudySessionEntity? get() = sessions.values.lastOrNull()
        /** B3-04 review: holds the first persistence of a session start. */
        var insertGate: CompletableDeferred<Unit>? = null
        var emitCompletion = true
        var emitTools = true
        var toolResult = true
        var cancelTools = false
        val saving = Gate()
        val counts = mutableMapOf<String, MutableStateFlow<Int>>()
        fun count(id: String) = counts.getOrPut(id) { MutableStateFlow(0) }
        fun progress(id: String) = progress.getOrPut(id) { MutableStateFlow(KnowledgeProgress.notStarted(id)) }
        fun favorite(id: String) = favorites.getOrPut(id) { MutableStateFlow(null) }
        val store = object : StudySessionStore {
            override suspend fun findOpenSessions() = sessions.values.filter { it.endedAt == null }
            override suspend fun findOpenSessionForKnowledgePoint(knowledgePointId: String): StudySessionEntity? = sessions.values.firstOrNull { it.knowledgePointId == knowledgePointId && it.endedAt == null }
            override suspend fun insertSession(entity: StudySessionEntity) {
                insertGate?.await()
                sessions[entity.id] = entity
            }
        override suspend fun updateSession(entity: StudySessionEntity) {
            if (entity.endedAt != null) {
                endAttempts++
                if (failCloseId == entity.id && failCloseRemaining > 0) {
                    failCloseRemaining--
                    error("B3 controlled close failure for ${entity.id}")
                }
                check(!failEnd) { "B3 controlled session end failure after completion" }
            }
            sessions[entity.id] = entity
        }
        }
        val tracker = StudySessionTracker(store, object : TimeProvider { override fun nowMillis() = now })
        val content = fake<ContentRepository> { name, args ->
            when (name) {
                "observeKnowledgePointDetail" -> flowOf(detail(args[0] as String))
                "currentContentVersion" -> "b3-test"
                else -> error("Unexpected content call $name")
            }
        }
        val learning = fake<LearningProgressRepository> { name, args ->
            when (name) {
                "observeKnowledgeProgress" -> progress(args[0] as String)
                "completeKnowledgePoint" -> suspendCall(args) {
                    completion.enter()
                    val id = args[0] as String
                    committed += id
                    if (emitCompletion) progress(id).value = progress(id).value.copy(status = KnowledgeProgressStatus.COMPLETED,
                        completedAt = 100, completedContentVersion = args[1] as String)
                    Unit
                }
                else -> error("Unexpected progress call $name")
            }
        }
        val tools = fake<LearningToolsRepository> { name, args ->
            when (name) {
                "observeFavorite" -> favorite(args[0] as String)
                "observeNotes" -> notes
                "observeHighlights" -> highlights
                "setFavorite" -> suspendCall(args) {
                    favorite.enter()
                    val id = args[0] as String
                    if (cancelTools) throw CancellationException("controlled cancellation")
                    if (!toolResult) return@suspendCall false
                    if (emitTools) favorite(id).value = if (args[1] as Boolean) FavoriteItem(id, id, null, null, "b3", 1, 1, true) else null
                    true
                }
                "setHighlight" -> suspendCall(args) {
                    highlight.enter()
                    val id = args[0] as String
                    if (cancelTools) throw CancellationException("controlled cancellation")
                    if (!toolResult) return@suspendCall false
                    if (emitTools) highlights.value = if (args[1] as Boolean) listOf(HighlightItem(id, id.substringBefore('.'), "card", "kp", "card", "paragraph", "text", "b3", 1, 1, true)) else emptyList()
                    true
                }
                "saveNote" -> suspendCall(args) {
                    saving.enter()
                    val id = (args[0] as String).substringBefore('.')
                    notes.value = notes.value.filterNot { it.blockId == args[0] } + note(id).copy(noteText = args[1] as String)
                    true
                }
                "deleteNote" -> suspendCall(args) {
                    deletion.enter()
                    notes.value = notes.value.filterNot { it.blockId == args[0] }
                    Unit
                }
                else -> error("Unexpected tools call $name")
            }
        }
        val vm = KnowledgePointReaderViewModel(content, learning, tracker,
            fake<QuestionRepository> { name, args -> check(name == "observeCheckpointQuestionCount"); count(args[0] as String) },
            fake<PracticeRepository> { name, _ -> error("Unexpected practice call $name") }, tools)
        fun ready() = vm.uiState.value as ReaderUiState.Ready
    }

    // Bridge suspend interface methods in a strict dynamic fake, reusing the
    // existing instrumentation fixture's proxy seam without mocking production.
    private fun suspendCall(args: Array<out Any?>, body: suspend () -> Any?): Any? {
        @Suppress("UNCHECKED_CAST")
        val continuation = args.last() as kotlin.coroutines.Continuation<Any?>
        return body.startCoroutineUninterceptedOrReturn(continuation)
    }

    private fun TestScope.open(): Fixture {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return Fixture().also { fixture = it; it.vm.initialize("A"); runCurrent(); assertEquals("A", it.ready().detail.knowledgePointId) }
    }

    @Test fun completionPrecommitFailurePreservesFactAndAllowsRetry() = runTest {
        val f = open(); f.completion.failure = true
        f.vm.completeKnowledgePoint(); assertTrue(f.ready().isCompleting); runCurrent()
        assertFalse(f.ready().isCompleting); assertFalse(f.ready().isCompleted); assertTrue(f.committed.isEmpty())
        f.completion.failure = false; f.vm.completeKnowledgePoint(); runCurrent()
        assertTrue(f.ready().isCompleted); assertEquals(listOf("A"), f.committed); assertEquals(2, f.completion.calls)
    }

    @Test fun sessionEndFailureDoesNotUndoCommittedCompletionOrRewriteFact() = runTest {
        val f = open(); f.failEnd = true
        f.vm.completeKnowledgePoint(); runCurrent()
        assertEquals(1, f.endAttempts); assertNull(f.session!!.endedAt)
        assertTrue(f.ready().isCompleted); assertFalse(f.ready().isCompleting)
        f.vm.completeKnowledgePoint(); runCurrent()
        assertEquals(listOf("A"), f.committed); assertEquals(1, f.completion.calls)
    }

    @Test fun favoriteFailurePreservesStateAndRetrySucceeds() = runTest {
        val f = open(); f.favorite.failure = true
        f.vm.toggleFavorite(); runCurrent(); assertFalse(f.ready().isFavorite)
        f.favorite.failure = false; f.vm.toggleFavorite(); runCurrent()
        assertTrue(f.ready().isFavorite); assertEquals(2, f.favorite.calls)
    }

    @Test fun highlightFailurePreservesStateAndRetrySucceeds() = runTest {
        val f = open(); f.highlight.failure = true
        f.vm.toggleHighlight("A.block"); runCurrent(); assertTrue(f.ready().highlightedBlockIds.isEmpty())
        f.highlight.failure = false; f.vm.toggleHighlight("A.block"); runCurrent()
        assertEquals(setOf("A.block"), f.ready().highlightedBlockIds); assertEquals(2, f.highlight.calls)
    }

    @Test fun deleteFailurePreservesStoredNoteAndRetrySucceeds() = runTest {
        val f = open(); f.deletion.failure = true
        f.vm.deleteNote("A.block"); runCurrent(); assertEquals("original", f.ready().notesByBlockId["A.block"]?.noteText)
        f.deletion.failure = false; f.vm.deleteNote("A.block"); runCurrent()
        assertTrue(f.ready().notesByBlockId.isEmpty()); assertEquals(2, f.deletion.calls)
    }

    @Test fun slowCompletionWithoutFlowEmissionRejectsRepeatedCalls() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>(); f.completion.hold = gate
        repeat(3) { f.vm.completeKnowledgePoint(); runCurrent() }
        assertEquals(1, f.completion.calls); assertTrue(f.ready().isCompleting)
        gate.complete(Unit); runCurrent(); assertEquals(listOf("A"), f.committed)
    }

    @Test fun unrelatedFlowMustNotUnlockSlowCompletion() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>(); f.completion.hold = gate
        f.vm.completeKnowledgePoint(); runCurrent()
        f.notes.value = emptyList(); runCurrent()
        val stillPending = f.ready().isCompleting
        f.vm.completeKnowledgePoint(); runCurrent(); val calls = f.completion.calls
        gate.complete(Unit); runCurrent()
        assertTrue("unrelated notes emission must retain completion pending; observed calls=$calls", stillPending)
        assertEquals(1, calls)
    }

    @Test fun slowFavoriteMustRejectRepeatedCalls() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>(); f.favorite.hold = gate
        repeat(3) { f.vm.toggleFavorite(); runCurrent() }
        val calls = f.favorite.calls; gate.complete(Unit); runCurrent()
        assertEquals("one in-flight favorite request", 1, calls)
    }

    @Test fun slowHighlightMustRejectRepeatedCalls() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>(); f.highlight.hold = gate
        repeat(3) { f.vm.toggleHighlight("A.block"); runCurrent() }
        val calls = f.highlight.calls; gate.complete(Unit); runCurrent()
        assertEquals("one in-flight highlight request", 1, calls)
    }

    @Test fun slowDeleteMustRejectRepeatedCalls() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>(); f.deletion.hold = gate
        repeat(3) { f.vm.deleteNote("A.block"); runCurrent() }
        val calls = f.deletion.calls; gate.complete(Unit); runCurrent()
        assertEquals("one in-flight delete request", 1, calls)
    }

    @Test fun lateCompletionFailureMustNotUnlockNewPageRequest() = runTest {
        val f = open(); val old = CompletableDeferred<Unit>(); f.completion.hold = old
        f.vm.completeKnowledgePoint(); runCurrent()
        f.vm.initialize("B"); runCurrent()
        val newer = CompletableDeferred<Unit>(); f.completion.hold = newer
        f.vm.completeKnowledgePoint(); runCurrent(); assertTrue(f.ready().isCompleting)
        f.completion.failure = true; old.complete(Unit); runCurrent()
        val state = f.ready()
        f.completion.failure = false; newer.complete(Unit); runCurrent()
        assertEquals("B", state.detail.knowledgePointId)
        assertTrue("A's late failure must not clear B's pending state", state.isCompleting)
    }

    @Test fun lateFavoriteAndHighlightSuccessStayBoundToOldPage() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>()
        f.favorite.hold = gate; f.highlight.hold = gate
        f.vm.toggleFavorite(); f.vm.toggleHighlight("A.block"); runCurrent()
        f.vm.initialize("B"); runCurrent(); gate.complete(Unit); runCurrent()
        assertEquals("B", f.ready().detail.knowledgePointId)
        assertFalse(f.ready().isFavorite); assertTrue(f.ready().highlightedBlockIds.isEmpty())
        assertNotNull(f.favorite("A").value); assertEquals("A.block", f.highlights.value.single().blockId)
    }

    @Test fun lateCompletionSuccessMustNotEndNewPageSession() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>(); f.completion.hold = gate
        f.vm.completeKnowledgePoint(); runCurrent()
        f.vm.initialize("B"); runCurrent()
        assertEquals("B", f.session!!.knowledgePointId); assertNull(f.session!!.endedAt)
        gate.complete(Unit); runCurrent()
        assertEquals(listOf("A"), f.committed)
        assertEquals("B", f.ready().detail.knowledgePointId); assertFalse(f.ready().isCompleted)
        assertNull("A's late success must not end B's session", f.session!!.endedAt)
    }

    @Test fun sameTickRepeatedCallsAndDifferentBlocks() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>(); f.highlight.hold = gate
        repeat(3) { f.vm.toggleHighlight("A.block") }
        f.vm.toggleHighlight("A.second"); runCurrent()
        assertEquals(2, f.highlight.calls)
        assertEquals(setOf("A.block", "A.second"), f.ready().pendingHighlightBlockIds)
        gate.complete(Unit); runCurrent()
    }

    @Test fun allUnrelatedSnapshotsRetainCompletionOwnership() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>(); f.completion.hold = gate
        f.vm.completeKnowledgePoint(); runCurrent()
        f.vm.toggleFavorite(); f.vm.toggleHighlight("A.block"); f.count("A").value = 7
        f.progress("A").value = f.progress("A").value.copy(currentCardId = "A.card")
        f.notes.value = emptyList(); runCurrent()
        assertTrue(f.ready().isFavorite); assertEquals(7, f.ready().checkpointQuestionCount)
        assertTrue(f.ready().isCompleting)
        f.vm.completeKnowledgePoint(); runCurrent(); assertEquals(1, f.completion.calls)
        gate.complete(Unit); runCurrent()
    }

    @Test fun completedMethodBeforeFlowDoesNotRewriteFact() = runTest {
        val f = open(); f.emitCompletion = false
        f.vm.completeKnowledgePoint(); runCurrent()
        assertFalse(f.ready().isCompleted)
        repeat(3) { f.vm.completeKnowledgePoint() }; runCurrent()
        assertEquals(listOf("A"), f.committed)
        f.progress("A").value = f.progress("A").value.copy(status = KnowledgeProgressStatus.COMPLETED)
        runCurrent(); assertTrue(f.ready().isCompleted); assertFalse(f.ready().isCompleting)
    }

    @Test fun favoriteMethodBeforeFlowRetainsGateThenAcknowledges() = runTest {
        val f = open(); f.emitTools = false
        f.vm.toggleFavorite(); runCurrent(); assertTrue(f.ready().isFavoritePending)
        f.vm.toggleFavorite(); runCurrent(); assertEquals(1, f.favorite.calls)
        f.favorite("A").value = FavoriteItem("A", "A", null, null, "b3", 1, 1, true)
        runCurrent(); assertFalse(f.ready().isFavoritePending)
        f.vm.toggleFavorite(); runCurrent(); assertEquals(2, f.favorite.calls)
    }

    @Test fun booleanFalseReportsFailureAndRetriesOriginalTarget() = runTest {
        val f = open(); f.toolResult = false
        f.vm.toggleFavorite(); runCurrent()
        assertEquals("收藏保存失败，可重试", f.ready().operationError)
        assertFalse(f.ready().isFavoritePending)
        f.toolResult = true; f.vm.retryLastOperation(); runCurrent()
        assertTrue(f.ready().isFavorite); assertNull(f.ready().operationError)
        f.toolResult = false; f.vm.toggleHighlight("A.block"); runCurrent()
        assertEquals("高亮保存失败，可重试", f.ready().operationError)
    }

    @Test fun cancellationReleasesGateWithoutBusinessFailure() = runTest {
        val f = open(); f.cancelTools = true
        f.vm.toggleFavorite(); runCurrent()
        assertFalse(f.ready().isFavoritePending); assertNull(f.ready().operationError)
        f.cancelTools = false; f.vm.toggleFavorite(); runCurrent()
        assertTrue(f.ready().isFavorite)
    }

    @Test fun returnToSamePointRejectsOldRequestAndSuppressesOldError() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>(); f.completion.hold = gate
        f.vm.completeKnowledgePoint(); runCurrent()
        f.vm.initialize("B"); runCurrent(); f.vm.initialize("A"); runCurrent()
        f.vm.completeKnowledgePoint(); runCurrent(); assertEquals(1, f.completion.calls)
        f.completion.failure = true; gate.complete(Unit); runCurrent()
        assertNull(f.ready().operationError); assertFalse(f.ready().isCompleting)
        assertEquals(3, f.sessions.size)
        assertNull(f.session!!.endedAt)
    }

    @Test fun sessionRetryOnlyClosesOriginalSessionWithoutRewritingCompletion() = runTest {
        val f = open(); f.failEnd = true
        f.vm.completeKnowledgePoint(); runCurrent()
        assertEquals("阅读完成已保存，学习时段结束失败，可重试", f.ready().operationError)
        f.failEnd = false; f.vm.retryLastOperation(); runCurrent()
        assertEquals(2, f.endAttempts); assertNotNull(f.session!!.endedAt)
        assertEquals(1, f.completion.calls); assertTrue(f.ready().isCompleted)
    }

    @Test fun sessionRetryIsDiscardedAfterNavigation() = runTest {
        val f = open(); f.failEnd = true
        f.vm.completeKnowledgePoint(); runCurrent(); f.failEnd = false
        val a = f.sessions.values.single { it.knowledgePointId == "A" }
        assertNull("the failed end leaves A open", f.sessions[a.id]?.endedAt)
        f.vm.initialize("B"); runCurrent(); f.vm.retryLastOperation(); runCurrent()
        assertEquals(1, f.completion.calls); assertNull(f.ready().operationError)
        assertEquals("B", f.session!!.knowledgePointId); assertNull(f.session!!.endedAt)
        // U-01: the discarded retry must not leave A's persistence unfinished.
        assertNotNull("navigation still closes A's record", f.sessions[a.id]?.endedAt)
        assertNull(f.sessions[a.id]?.lastResumedAt)
        assertEquals("no waiting time is banked for A", 0L, f.sessions[a.id]?.durationMillis)
    }

    /**
     * U-01b clause 1: the same point is re-entered while the departed visit's very
     * first session write is still suspended. The tracker would happily hand that
     * still-open row to the returning visit, and the departed visit's queued end
     * would then close it — the new visit would share, and lose, its session.
     * The returning visit must settle the predecessor first and own its own row.
     */
    @Test fun samePointReentryDuringSuspendedStartKeepsIndependentSession() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val f = Fixture().also { fixture = it }
        val startGate = CompletableDeferred<Unit>()
        f.insertGate = startGate
        f.vm.initialize("A"); runCurrent()
        assertEquals("A", f.ready().detail.knowledgePointId)
        assertTrue("A's start is still suspended before any row exists", f.sessions.isEmpty())

        val departed = f.vm.lifecycleCallbacks()
        departed.onLeave(); runCurrent()
        assertTrue("a suspended start cannot have written a row yet", f.sessions.isEmpty())

        f.vm.initialize("A"); runCurrent() // same point, old start still in flight
        assertEquals("A", f.ready().detail.knowledgePointId)

        f.insertGate = null
        startGate.complete(Unit); runCurrent()

        val rows = f.sessions.values.toList()
        assertEquals("both visits must own their own row", 2, rows.size)
        val old = rows.first()
        val fresh = rows.last()
        assertNotEquals("the returning visit must not share the old id", old.id, fresh.id)

        assertNotNull("the departed visit's row must be closed", f.sessions[old.id]?.endedAt)
        assertNull(f.sessions[old.id]?.lastResumedAt)
        assertEquals("no unobserved time is banked for the departed visit", 0L, f.sessions[old.id]?.durationMillis)

        assertNull("the returning visit's session must stay open", f.sessions[fresh.id]?.endedAt)
        assertNotNull("the returning visit keeps its own foreground anchor", f.sessions[fresh.id]?.lastResumedAt)
        assertEquals(0L, f.sessions[fresh.id]?.durationMillis)

        // Late callbacks of the departed visit cannot end, pause or resume the new one.
        f.now = 5_000L
        departed.onBackground(); departed.onForeground(); departed.onLeave(); runCurrent()
        assertNull("the new session is not ended by the departed visit", f.sessions[fresh.id]?.endedAt)
        assertNotNull("the new session is not paused by the departed visit", f.sessions[fresh.id]?.lastResumedAt)
        assertEquals(0L, f.sessions[fresh.id]?.durationMillis)
    }

    /**
     * U-01b clause 2: the superseded close fails while navigating. The start must
     * not write a new row it cannot account for, and the unresolved obligation must
     * survive the navigation so the retry can still finish it.
     */
    @Test fun failingSupersededCloseOnNavigationKeepsObligationAndWritesNoNewRow() = runTest {
        val f = open(); f.failEnd = true
        f.vm.completeKnowledgePoint(); runCurrent()
        val a = f.sessions.values.single { it.knowledgePointId == "A" }
        assertNull("the failed end leaves A open", f.sessions[a.id]?.endedAt)
        assertEquals("阅读完成已保存，学习时段结束失败，可重试", f.ready().operationError)
        assertEquals(listOf("A"), f.committed)

        // A's replacement close now fails, once.
        f.failEnd = false
        f.failCloseId = a.id
        f.failCloseRemaining = 1
        f.vm.initialize("B"); runCurrent()

        assertEquals("a failed start must not leave an unexplained open row", 1, f.sessions.size)
        assertNull("A is still open", f.sessions[a.id]?.endedAt)
        assertNotNull("the unresolved obligation survives navigation", f.ready().operationError)
        assertFalse("B's own completion fact is untouched", f.ready().isCompleted)

        f.vm.retryLastOperation(); advanceUntilIdle()
        assertNotNull("the retried close finishes A", f.sessions[a.id]?.endedAt)
        assertEquals("the completion fact is never re-submitted", 1, f.completion.calls)
        assertEquals("B now owns its own live session", 2, f.sessions.size)
        val b = f.sessions.values.single { it.knowledgePointId == "B" }
        assertNull("B's session is open", b.endedAt)
        assertNotNull("B's session has its own anchor", b.lastResumedAt)
        assertEquals(0L, b.durationMillis)
        assertNull(f.ready().operationError)
    }

    /**
     * U-01 clause 1: leaving and re-entering the SAME knowledge point is a new
     * visit. It must own a new session and its own lifecycle; the departed
     * visit's late callbacks must not end, pause or resume the new session.
     */
    @Test fun reenteringSamePointAfterLeaveOwnsANewSession() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val f = Fixture().also { fixture = it }
        f.vm.initialize("A"); runCurrent()
        val first = f.sessions.values.single { it.knowledgePointId == "A" }
        val departed = f.vm.lifecycleCallbacks()
        f.now = 1_100L
        departed.onLeave(); runCurrent()
        assertNotNull("the departing visit closes its own session", f.sessions[first.id]?.endedAt)
        assertEquals(1_000L, f.sessions[first.id]?.durationMillis)

        f.vm.initialize("A"); runCurrent() // same point, new visit
        assertEquals("A", f.ready().detail.knowledgePointId)
        assertEquals("a returning visit starts its own session", 2, f.sessions.size)
        val second = f.sessions.values.single { it.id != first.id }
        assertNull(second.endedAt)
        assertEquals("the new session is anchored at re-entry", 1_100L, second.startedAt)

        val returned = f.vm.lifecycleCallbacks()
        f.now = 2_100L
        returned.onBackground(); runCurrent()
        assertNull("backgrounding releases the anchor", f.sessions[second.id]?.lastResumedAt)
        assertEquals(1_000L, f.sessions[second.id]?.durationMillis)
        f.now = 8_100L // 6s in the background must never be counted
        returned.onForeground(); runCurrent()
        assertEquals("onForeground resumes the new session", 8_100L, f.sessions[second.id]?.lastResumedAt)
        assertEquals(1_000L, f.sessions[second.id]?.durationMillis)

        // Late callbacks from the departed visit are inert for the new session.
        f.now = 9_000L
        departed.onBackground(); departed.onForeground(); departed.onLeave(); runCurrent()
        val live = f.sessions[second.id]!!
        assertNull("old onLeave cannot end the new session", live.endedAt)
        assertEquals("old onBackground cannot release the new anchor", 8_100L, live.lastResumedAt)
        assertEquals("old callbacks cannot bank time", 1_000L, live.durationMillis)
        assertEquals("old onForeground cannot re-anchor the new session", 8_100L, live.lastResumedAt)
        assertNotNull(f.sessions[first.id]?.endedAt)
    }

    /**
     * U-01 clause 3: an unresolved session-end failure is a standing obligation.
     * Unrelated favourite / highlight / note work must not silently clear it, and
     * the recovery path must still close only the original session without
     * re-submitting the completion fact.
     */
    @Test fun unrelatedToolActionsCannotDiscardSessionEndRetry() = runTest {
        val f = open(); f.failEnd = true
        f.vm.completeKnowledgePoint(); runCurrent()
        assertEquals("completion is committed exactly once", 1, f.completion.calls)
        assertEquals(listOf("A"), f.committed)
        val a = f.sessions.values.single { it.knowledgePointId == "A" }
        assertNull("the failed end leaves A open", f.sessions[a.id]?.endedAt)
        assertEquals("阅读完成已保存，学习时段结束失败，可重试", f.ready().operationError)

        f.vm.toggleFavorite(); runCurrent()
        f.vm.toggleHighlight("A.block"); runCurrent()
        f.vm.saveNote("A.block", "draft") { }; runCurrent()
        assertEquals(
            "unrelated tool work must not clear the unresolved session end",
            "阅读完成已保存，学习时段结束失败，可重试", f.ready().operationError,
        )
        assertTrue(f.ready().isCompleted)

        f.failEnd = false
        f.vm.retryLastOperation(); runCurrent()
        assertEquals("the retried close runs again", 2, f.endAttempts)
        assertNotNull(f.sessions[a.id]?.endedAt)
        assertEquals("completion must not be submitted twice", 1, f.completion.calls)
        assertNull("the obligation is cleared only after it succeeds", f.ready().operationError)

        f.vm.initialize("B"); runCurrent()
        val b = f.sessions.values.single { it.knowledgePointId == "B" }
        assertNull("another point's session is untouched", b.endedAt)
        assertEquals(0L, b.durationMillis)
        assertNotNull("the retried close stays applied", f.sessions[a.id]?.endedAt)
    }

    @Test fun saveAndDeleteShareBlockGateAndLateCallbackCannotCloseNewEditor() = runTest {
        val f = open(); val gate = CompletableDeferred<Unit>(); f.deletion.hold = gate
        var oldCallback = false; var rejectedSave: Boolean? = null
        f.vm.deleteNote("A.block") { oldCallback = true }
        f.vm.saveNote("A.block", "draft") { rejectedSave = it }; runCurrent()
        assertEquals(false, rejectedSave); assertEquals(0, f.saving.calls)
        f.vm.initialize("B"); runCurrent(); gate.complete(Unit); runCurrent()
        assertFalse(oldCallback); assertEquals("B", f.ready().detail.knowledgePointId)
    }

    @Test fun foreignBlockCannotEnterRepository() = runTest {
        val f = open(); f.vm.toggleHighlight("B.block"); f.vm.deleteNote("B.block"); runCurrent()
        assertEquals(0, f.highlight.calls); assertEquals(0, f.deletion.calls)
    }

    /**
     * B3-04 review: the worst start-path interleaving the VM can produce. Visit A's
     * very first session write is still suspended when A leaves and B is entered, so
     * B's own start queues behind A's. The mutex serialises the two transitions and
     * the identity-checked end/pause/resume calls make A's late bookkeeping a no-op:
     * B must end as the live owner, untouched by A's leftovers.
     */
    @Test fun sessionStartSuspendedAcrossNavigationKeepsNewSessionOwnership() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val f = Fixture().also { fixture = it }
        val startGate = CompletableDeferred<Unit>()
        f.insertGate = startGate
        f.vm.initialize("A"); runCurrent()
        assertEquals("A", f.ready().detail.knowledgePointId)
        assertTrue("A's start must still be suspended before any session row exists", f.sessions.isEmpty())
        val callbacks = f.vm.lifecycleCallbacks()
        callbacks.onLeave(); runCurrent()
        f.vm.initialize("B"); runCurrent()
        assertEquals("B", f.ready().detail.knowledgePointId)
        assertTrue("B's start cannot pass A's held transition", f.sessions.isEmpty())
        startGate.complete(Unit); runCurrent()
        val a = f.sessions.values.single { it.knowledgePointId == "A" }
        val b = f.sessions.values.single { it.knowledgePointId == "B" }
        assertNull("B must not be ended by A's late start bookkeeping", f.sessions[b.id]?.endedAt)
        assertEquals(0L, f.sessions[b.id]?.durationMillis)
        // Only B owns the live session: A's identity calls cannot move it.
        f.tracker.pause(a.id); f.tracker.resume(a.id); runCurrent()
        assertEquals(0L, f.sessions[b.id]?.durationMillis)
        assertEquals(StudySessionTracker.EndResult.NoLongerCurrent, f.tracker.endSession(a.id))
        assertNull("old identity must never close the new session", f.sessions[b.id]?.endedAt)
        assertEquals("B stays the current session", StudySessionTracker.EndResult.Ended, f.tracker.endSession(b.id))
        assertNotNull(f.sessions[b.id]?.endedAt)
        // A's record is finished by the switch it lost: no open row survives, and
        // no unobserved waiting time is banked for it.
        assertNotNull(f.sessions[a.id])
        assertNotNull("A's superseded record must still be finished", f.sessions[a.id]?.endedAt)
        assertNull(f.sessions[a.id]?.lastResumedAt)
        assertEquals("the unobserved gap is never banked", 0L, f.sessions[a.id]?.durationMillis)
        assertEquals(StudySessionTracker.EndResult.NoLongerCurrent, f.tracker.endSession(a.id))
    }

    /**
     * B3-04 review: the benign interleaving. A's start also completes while A is
     * leaving, but no newer visit exists yet, so A's record closes on its own and B
     * later starts a brand-new session instead of inheriting A's identity.
     */
    @Test fun sessionStartCompletingBeforeNewVisitEndsOwnRecordOnly() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val f = Fixture().also { fixture = it }
        val startGate = CompletableDeferred<Unit>()
        f.insertGate = startGate
        f.vm.initialize("A"); runCurrent()
        val callbacks = f.vm.lifecycleCallbacks()
        callbacks.onLeave(); runCurrent()
        startGate.complete(Unit); runCurrent()
        val a = f.sessions.values.single { it.knowledgePointId == "A" }
        assertNotNull("the leaving visit must close its own session", f.sessions[a.id]?.endedAt)
        f.insertGate = null
        f.vm.initialize("B"); runCurrent()
        val b = f.sessions.values.single { it.knowledgePointId == "B" }
        assertNull(f.sessions[b.id]?.endedAt)
        assertEquals(StudySessionTracker.EndResult.NoLongerCurrent, f.tracker.endSession(a.id))
        assertNull(f.sessions[b.id]?.endedAt)
        assertEquals(StudySessionTracker.EndResult.Ended, f.tracker.endSession(b.id))
        assertNotNull(f.sessions[b.id]?.endedAt)
    }

    private fun detail(id: String) = KnowledgePointDetail(id, id, "summary", 1, null,
        listOf(LearningCardDetail("$id.card", id, 0, "card", listOf(ContentBlock("$id.block", "$id.card", 0,
            ContentBlockType.PARAGRAPH, "text", emptyList(), null, null, null, emptyList(), emptyList(), null),
            ContentBlock("$id.second", "$id.card", 1, ContentBlockType.PARAGRAPH, "second", emptyList(), null, null, null, emptyList(), emptyList(), null)))), emptyList())
    private fun note(id: String) = NoteItem("$id.block", id, "$id.card", id, "card", "paragraph", "text", "original", "b3", 1, 1, true)
}
