package com.jason.agentgym.data.progress.session

import com.jason.agentgym.core.database.StudySessionEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.domain.model.StudySessionSummary
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Foreground-only study-session tracker (P1-03 §19/§20).
 *
 * The cardinal rule: opening the reader and putting the app in the background
 * for 3 hours must NOT count as 3 hours of study. Only foreground time is
 * accumulated, using pause/resume deltas off [TimeProvider]:
 *
 *  - [startSession]: create a new session or resume the open one; closes any
 *    orphan open sessions left by a dead process (without adding their dead time).
 *  - [pause]: onPause/onStop — add `now - lastResumedAt` to durationMillis and
 *    null the resume anchor.
 *  - [resume]: onResume — re-anchor lastResumedAt = now.
 *  - [endSession]: close and persist; used when leaving the reader and when the
 *    knowledge point is completed.
 *  - [recoverOpenSessions]: app-start safety net — close any session still open
 *    after a process death WITHOUT adding `now - startedAt` (under-count rather
 *    than over-count).
 *
 * Session ids are random UUIDs (user-event data; the stable-id rule applies to
 * course content only).
 */
@Singleton
class StudySessionTracker @Inject constructor(
    private val store: StudySessionStore,
    private val timeProvider: TimeProvider,
    private val sessionIdProvider: () -> String = { java.util.UUID.randomUUID().toString() },
) {

    private val sessionMutex = Mutex()

    /**
     * Outcome of [endSession]. [Ended] closed the live session; [ClosedSuperseded]
     * closed a leftover open record that was no longer the live session;
     * [NoLongerCurrent] found nothing left to close (already ended / unknown id)
     * and is therefore idempotent.
     */
    enum class EndResult { Ended, ClosedSuperseded, NoLongerCurrent }

    suspend fun startSession(knowledgePointId: String): StudySessionSummary =
        sessionMutex.withLock { startSessionLocked(knowledgePointId) }

    suspend fun pause() = sessionMutex.withLock { pauseLocked() }
    suspend fun resume() = sessionMutex.withLock { resumeLocked() }
    suspend fun endSession() = sessionMutex.withLock { endSessionLocked() }
    suspend fun recoverOpenSessions(): Int = sessionMutex.withLock { recoverOpenSessionsLocked() }

    suspend fun pause(expectedSessionId: String) = sessionMutex.withLock {
        if (currentSession?.id == expectedSessionId) pauseLocked()
    }

    suspend fun resume(expectedSessionId: String) = sessionMutex.withLock {
        if (currentSession?.id == expectedSessionId) resumeLocked()
    }

    /**
     * Closes the session this caller owns. Holding the same lock across
     * persistence keeps a suspended old end from clearing a newer start.
     *
     * When the id is no longer the live session its own open row still has to be
     * closed: a visit whose session was superseded mid-start would otherwise
     * leave an open record behind and never finish its bookkeeping. Closing it
     * banks nothing for the unobserved gap (see [closeSupersededLocked]), so no
     * waiting time after leaving the knowledge point can reach the total.
     */
    suspend fun endSession(expectedSessionId: String): EndResult = sessionMutex.withLock {
        if (currentSession?.id == expectedSessionId) {
            endSessionLocked()
            EndResult.Ended
        } else {
            closeSupersededLocked(expectedSessionId)
        }
    }

    private var currentSession: StudySessionEntity? = null

    /**
     * Ensures an active session for the given knowledge point. Safe to call
     * repeatedly (e.g. on every reader entry) — returns the same open session.
     */
    private suspend fun startSessionLocked(knowledgePointId: String): StudySessionSummary {
        val now = timeProvider.nowMillis()
        closeOrphanSessions(now)

        val existing = currentSession?.takeIf { it.endedAt == null && it.knowledgePointId == knowledgePointId }
            ?: store.findOpenSessionForKnowledgePoint(knowledgePointId)

        // A different row is about to become current: close the superseded one
        // FIRST. Writing the new row before this close would, on a persistence
        // failure, leave an open record that no visit owns.
        if (existing?.id != currentSession?.id) closeCurrentLocked(now)

        if (existing == null) {
            val session = StudySessionEntity(
                id = sessionIdProvider(),
                knowledgePointId = knowledgePointId,
                cardId = null,
                startedAt = now,
                lastResumedAt = now,
                endedAt = null,
                durationMillis = 0L,
                createdAt = now,
                updatedAt = now,
            )
            store.insertSession(session)
            currentSession = session
            return session.toSummary()
        }
        val updated = existing.copy(
            lastResumedAt = now,
            updatedAt = now,
        )
        store.updateSession(updated)
        currentSession = updated
        return updated.toSummary()
    }

    /**
     * Closes the live row before another row replaces it. Keeps whatever duration
     * it had already banked; the unobserved gap is never added.
     *
     * If the persistence fails the exception propagates and `currentSession` is
     * left untouched, so the owner can still retry and no new row exists yet.
     */
    private suspend fun closeCurrentLocked(now: Long) {
        val previous = currentSession ?: return
        if (previous.endedAt != null) {
            currentSession = null
            return
        }
        store.updateSession(
            previous.copy(
                lastResumedAt = null,
                endedAt = now,
                updatedAt = now,
            ),
        )
        currentSession = null
    }

    /** onPause / onStop: bank the foreground time since the last resume. */
    private suspend fun pauseLocked() {
        val session = currentSession ?: return
        if (session.endedAt != null || session.lastResumedAt == null) return
        val now = timeProvider.nowMillis()
        val added = (now - session.lastResumedAt).coerceAtLeast(0L)
        val updated = session.copy(
            durationMillis = session.durationMillis + added,
            lastResumedAt = null,
            updatedAt = now,
        )
        store.updateSession(updated)
        currentSession = updated
    }

    /** onResume: re-anchor the foreground clock. */
    private suspend fun resumeLocked() {
        val session = currentSession ?: return
        if (session.endedAt != null) return
        if (session.lastResumedAt != null) return
        val now = timeProvider.nowMillis()
        val updated = session.copy(
            lastResumedAt = now,
            updatedAt = now,
        )
        store.updateSession(updated)
        currentSession = updated
    }

    /** Closes the active session (reader exit / knowledge point completion). */
    private suspend fun endSessionLocked() {
        val session = currentSession ?: return
        if (session.endedAt != null) {
            currentSession = null
            return
        }
        val now = timeProvider.nowMillis()
        val added = session.lastResumedAt?.let { (now - it).coerceAtLeast(0L) } ?: 0L
        val updated = session.copy(
            durationMillis = session.durationMillis + added,
            lastResumedAt = null,
            endedAt = now,
            updatedAt = now,
        )
        store.updateSession(updated)
        currentSession = null
    }

    /**
     * Closes an open record that is no longer the live session, keeping whatever
     * duration it had already banked. The gap between its last resume anchor and
     * now is deliberately NOT added: the owner was gone and the tracker never
     * observed when it left, so counting that span would over-count. Same
     * conservative rule as [recoverOpenSessions].
     *
     * Idempotent: a closed or unknown id yields [EndResult.NoLongerCurrent] and
     * touches nothing, so a retried end can never end, pause or resume the live
     * session of another visit.
     */
    private suspend fun closeSupersededLocked(sessionId: String): EndResult {
        val leftover = store.findOpenSessions().firstOrNull { it.id == sessionId }
            ?: return EndResult.NoLongerCurrent
        val now = timeProvider.nowMillis()
        store.updateSession(
            leftover.copy(
                lastResumedAt = null,
                endedAt = now,
                updatedAt = now,
            ),
        )
        return EndResult.ClosedSuperseded
    }

    /**
     * App-start recovery: any session left open by a killed process is closed.
     * Dead/background time is NEVER added — the session keeps only the time it
     * had already banked. Returns the number of sessions closed.
     */
    private suspend fun recoverOpenSessionsLocked(): Int {
        val now = timeProvider.nowMillis()
        var closed = 0
        store.findOpenSessions().forEach { open ->
            store.updateSession(
                open.copy(
                    lastResumedAt = null,
                    endedAt = now,
                    updatedAt = now,
                ),
            )
            closed++
        }
        if (currentSession?.endedAt == null) {
            currentSession = null
        }
        return closed
    }

    private suspend fun closeOrphanSessions(now: Long) {
        store.findOpenSessions().forEach { open ->
            val isOurs = currentSession?.id == open.id
            if (!isOurs) {
                store.updateSession(
                    open.copy(
                        lastResumedAt = null,
                        endedAt = now,
                        updatedAt = now,
                    ),
                )
            }
        }
    }

    private fun StudySessionEntity.toSummary(): StudySessionSummary =
        StudySessionSummary(
            sessionId = id,
            knowledgePointId = knowledgePointId,
            cardId = cardId,
            startedAt = startedAt,
            lastResumedAt = lastResumedAt,
            endedAt = endedAt,
            durationMillis = durationMillis,
        )
}
