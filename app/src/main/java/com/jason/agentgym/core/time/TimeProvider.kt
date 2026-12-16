package com.jason.agentgym.core.time

/**
 * Injectable clock for all business time decisions (P1-03).
 *
 * Business logic must NEVER call `System.currentTimeMillis()` directly — that
 * makes automated tests unable to control time. Production uses
 * [SystemTimeProvider]; tests inject a [FakeClock]-style provider to simulate
 * foreground / background / process-death timing deterministically.
 *
 * All timestamps in the app are Long epochMillis.
 */
interface TimeProvider {
    fun nowMillis(): Long
}

/** Production clock: wall-clock epoch millis. */
class SystemTimeProvider : TimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
