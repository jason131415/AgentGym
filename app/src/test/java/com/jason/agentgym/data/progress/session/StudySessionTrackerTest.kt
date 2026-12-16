package com.jason.agentgym.data.progress.session

import com.jason.agentgym.core.database.StudySessionEntity
import com.jason.agentgym.core.time.TimeProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Foreground-only study session accounting (P1-03 §22).
 *
 * The critical scenario: foreground 30s -> background 5min -> foreground 20s
 * must yield ≈ 50s of study time, NEVER ~350s. All timing is driven by a
 * [FakeClock]; persistence is an in-memory fake store, so the tracker itself is
 * a pure Kotlin class with no Android dependency.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StudySessionTrackerTest {

    private class FakeClock(var nowMillis: Long = 0L) : TimeProvider {
        override fun nowMillis(): Long = nowMillis

        fun advance(millis: Long) {
            nowMillis += millis
        }
    }

    private class FakeStore : StudySessionStore {
        private val sessions = mutableMapOf<String, StudySessionEntity>()
        var endGate: CompletableDeferred<Unit>? = null
        var insertGate: CompletableDeferred<Unit>? = null
        var failEnd = false

        override suspend fun insertSession(entity: StudySessionEntity) {
            insertGate?.await()
            sessions[entity.id] = entity
        }

        override suspend fun updateSession(entity: StudySessionEntity) {
            if (entity.endedAt != null) {
                endGate?.await()
                check(!failEnd) { "controlled end failure" }
            }
            sessions[entity.id] = entity
        }

        override suspend fun findOpenSessionForKnowledgePoint(knowledgePointId: String): StudySessionEntity? =
            sessions.values.firstOrNull { it.knowledgePointId == knowledgePointId && it.endedAt == null }

        override suspend fun findOpenSessions(): List<StudySessionEntity> =
            sessions.values.filter { it.endedAt == null }

        fun all(): List<StudySessionEntity> = sessions.values.toList()
    }

    private fun tracker(
        clock: FakeClock,
        store: FakeStore,
        sessionId: () -> String,
    ): StudySessionTracker =
        StudySessionTracker(
            store = store,
            timeProvider = clock,
            sessionIdProvider = sessionId,
        )

    @Test
    fun foreground30sBackground5minForeground20sCountsOnly50s() = runBlocking {
        val clock = FakeClock(0L)
        val store = FakeStore()
        val tracker = tracker(clock, store) { "session-1" }

        // t=0: reader opened
        tracker.startSession("kp-a")
        // foreground 30s
        clock.advance(30_000)
        tracker.pause()
        // background 5 min — must NOT count
        clock.advance(5 * 60_000)
        tracker.resume()
        // foreground 20s
        clock.advance(20_000)
        tracker.endSession()

        val session = store.all().single()
        assertEquals("foreground only, never ~350s", 50_000L, session.durationMillis)
        assertNotNull("ended session must be closed", session.endedAt)
        assertEquals(30_000L + 20_000L, session.endedAt!! - session.startedAt - 5 * 60_000L)
    }

    @Test
    fun endWhilePausedAddsNoBackgroundTime() = runBlocking {
        val clock = FakeClock(0L)
        val store = FakeStore()
        val tracker = tracker(clock, store) { "session-1" }

        tracker.startSession("kp-a")
        clock.advance(10_000)
        tracker.pause()
        clock.advance(60 * 60_000) // 1h background
        tracker.endSession() // still paused -> nothing added

        val session = store.all().single()
        assertEquals(10_000L, session.durationMillis)
    }

    @Test
    fun recoverOpenSessionsClosesWithoutAddingDeadTime() = runBlocking {
        val clock = FakeClock(0L)
        val store = FakeStore()
        // Simulates a process death: session left open, lastResumedAt anchored.
        store.insertSession(
            StudySessionEntity(
                id = "dead-session",
                knowledgePointId = "kp-a",
                cardId = null,
                startedAt = 0L,
                lastResumedAt = 0L,
                endedAt = null,
                durationMillis = 12_000L,
                createdAt = 0L,
                updatedAt = 0L,
            ),
        )
        val tracker = tracker(clock, store) { "ignored" }

        clock.advance(3 * 60 * 60_000) // 3 hours later the app starts
        val closed = tracker.recoverOpenSessions()

        assertEquals(1, closed)
        val session = store.all().single()
        assertNotNull("recovered session must be closed", session.endedAt)
        assertEquals("dead time must never be counted", 12_000L, session.durationMillis)
        assertNull(session.lastResumedAt)
    }

    @Test
    fun startSessionResumesExistingOpenSessionAndKeepsStartedAt() = runBlocking {
        val clock = FakeClock(0L)
        val store = FakeStore()
        val tracker = tracker(clock, store) { "session-1" }

        val first = tracker.startSession("kp-a")
        clock.advance(5_000)
        val second = tracker.startSession("kp-a")

        assertEquals(first.sessionId, second.sessionId)
        val session = store.all().single()
        assertEquals("startedAt must not reset", 0L, session.startedAt)
        assertEquals(5_000L, session.lastResumedAt)
        assertEquals(0L, session.durationMillis)
    }

    @Test
    fun secondStartAfterEndCreatesBrandNewSession() = runBlocking {
        val clock = FakeClock(0L)
        val store = FakeStore()
        var counter = 0
        val tracker = tracker(clock, store) { "session-${++counter}" }

        val first = tracker.startSession("kp-a")
        tracker.endSession()
        clock.advance(1_000)
        val second = tracker.startSession("kp-a")

        assertTrue(first.sessionId != second.sessionId)
        assertEquals(2, store.all().size)
        assertEquals(1_000L, store.all().last().startedAt)
    }

    @Test
    fun startSessionClosesOrphanSessionsFromDeadProcess() = runBlocking {
        val clock = FakeClock(0L)
        val store = FakeStore()
        store.insertSession(
            StudySessionEntity(
                id = "orphan",
                knowledgePointId = "kp-other",
                cardId = null,
                startedAt = 0L,
                lastResumedAt = 0L,
                endedAt = null,
                durationMillis = 0L,
                createdAt = 0L,
                updatedAt = 0L,
            ),
        )
        val tracker = tracker(clock, store) { "session-new" }

        clock.advance(60_000)
        tracker.startSession("kp-a")

        val orphan = store.all().first { it.id == "orphan" }
        assertNotNull("orphan must be closed on new start", orphan.endedAt)
        assertEquals("orphan dead time must not be counted", 0L, orphan.durationMillis)
        assertEquals(2, store.all().size)
    }
    @Test fun suspendedEndSerializesNewStartAndOldLifecycleCannotTouchIt() = runTest {
        val clock = FakeClock(); val store = FakeStore(); var ids = 0
        val tracker = tracker(clock, store) { "session-${++ids}" }
        val a = tracker.startSession("A").sessionId
        val gate = CompletableDeferred<Unit>(); store.endGate = gate
        launch { tracker.endSession(a) }; runCurrent()
        var b: String? = null
        launch { b = tracker.startSession("B").sessionId }; runCurrent()
        assertNull(b)
        gate.complete(Unit); runCurrent()
        assertNotNull(b)
        clock.advance(100)
        tracker.pause(a); tracker.resume(a)
        assertEquals(StudySessionTracker.EndResult.NoLongerCurrent, tracker.endSession(a))
        val newer = store.all().single { it.id == b }
        assertNull(newer.endedAt); assertNotNull(newer.lastResumedAt)
        assertEquals(0L, newer.durationMillis)
        assertNotNull(store.all().single { it.id == a }.endedAt)
    }

    @Test fun failedIdentityEndCanRetryAndDoesNotLoseOwnership() = runTest {
        val clock = FakeClock(); val store = FakeStore()
        val tracker = tracker(clock, store) { "owned" }
        val id = tracker.startSession("A").sessionId
        store.failEnd = true
        var failed = false
        try { tracker.endSession(id) } catch (_: IllegalStateException) { failed = true }
        assertTrue(failed); assertNull(store.all().single().endedAt)
        store.failEnd = false; clock.advance(50)
        assertEquals(StudySessionTracker.EndResult.Ended, tracker.endSession(id))
        assertEquals(50L, store.all().single().durationMillis)
    }

    /**
     * U-01: a visit whose very first persistence is still suspended loses the
     * race to the next visit's start. That superseded record must still be closed
     * — otherwise it stays open forever — and the close must bank nothing for the
     * unobserved gap. The new session is the only live owner afterwards.
     */
    @Test fun supersededStartClosesItsOwnRecordAndLeavesNewSessionUntouched() = runTest {
        val clock = FakeClock(); val store = FakeStore(); var ids = 0
        val tracker = tracker(clock, store) { "session-${++ids}" }
        val gate = CompletableDeferred<Unit>()
        store.insertGate = gate
        var a: String? = null
        launch { a = tracker.startSession("A").sessionId }; runCurrent()
        assertNull("A's start is still suspended", a)
        assertEquals(0, store.all().size)
        var b: String? = null
        launch { b = tracker.startSession("B").sessionId }; runCurrent()
        assertNull("B cannot pass A's held transition", b)

        clock.advance(7_000) // user waited 7s after leaving A
        store.insertGate = null
        gate.complete(Unit); runCurrent()
        assertNotNull(a); assertNotNull(b)

        val oldId = requireNotNull(a)
        val liveId = requireNotNull(b)
        val old = store.all().single { it.id == oldId }
        val live = store.all().single { it.id == liveId }
        assertNotNull("the superseded record must be closed", old.endedAt)
        assertNull(old.lastResumedAt)
        assertEquals("the unobserved gap must never be banked", 0L, old.durationMillis)
        assertEquals(7_000L, old.endedAt)

        assertNull(live.endedAt)
        assertEquals(0L, live.durationMillis)
        assertEquals(7_000L, live.lastResumedAt)

        // A's late lifecycle work is inert: it can neither end, pause nor resume B.
        clock.advance(1_000)
        tracker.pause(oldId); tracker.resume(oldId)
        assertEquals(StudySessionTracker.EndResult.NoLongerCurrent, tracker.endSession(oldId))
        assertEquals(StudySessionTracker.EndResult.NoLongerCurrent, tracker.endSession(oldId))
        val stillLive = store.all().single { it.id == liveId }
        assertNull(stillLive.endedAt)
        assertEquals(0L, stillLive.durationMillis)
        assertEquals(7_000L, stillLive.lastResumedAt)
    }

    /**
     * U-01: ending a session that is no longer current must finish its own
     * persistence instead of only protecting the live one. Nothing is banked for
     * the wait after that owner left, and the call is idempotent.
     */
    @Test fun endOfNonCurrentSessionClosesItsOwnRowWithoutBankingTheGap() = runTest {
        val clock = FakeClock(); val store = FakeStore()
        val tracker = tracker(clock, store) { "live" }
        val live = tracker.startSession("B").sessionId
        // A record left open by an owner that is gone (earlier process / version).
        store.insertSession(
            StudySessionEntity(
                id = "stale", knowledgePointId = "A", cardId = null, startedAt = 0L,
                lastResumedAt = 0L, endedAt = null, durationMillis = 4_000L,
                createdAt = 0L, updatedAt = 0L,
            ),
        )
        clock.advance(600_000) // 10 min of waiting after that owner left

        assertEquals(StudySessionTracker.EndResult.ClosedSuperseded, tracker.endSession("stale"))
        val closed = store.all().single { it.id == "stale" }
        assertNotNull(closed.endedAt)
        assertNull(closed.lastResumedAt)
        assertEquals("waiting time after leaving must never be banked", 4_000L, closed.durationMillis)

        assertEquals("a repeated end is inert", StudySessionTracker.EndResult.NoLongerCurrent, tracker.endSession("stale"))
        assertEquals(4_000L, store.all().single { it.id == "stale" }.durationMillis)
        assertEquals("an unknown id is inert", StudySessionTracker.EndResult.NoLongerCurrent, tracker.endSession("missing"))

        val stillLive = store.all().single { it.id == live }
        assertNull("the live session must not be closed", stillLive.endedAt)
        assertEquals(0L, stillLive.durationMillis)
        assertNotNull(stillLive.lastResumedAt)
    }

}
