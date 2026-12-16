package com.jason.agentgym.practice

import com.jason.agentgym.domain.model.RandomPracticeCandidate
import com.jason.agentgym.domain.model.RandomPracticeSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RandomPracticeSelectorTest {
    private val pool = (1..30).map { RandomPracticeCandidate("q$it", "kp$it") }

    @Test fun sameSessionSeedProducesSameSelection() {
        assertEquals(RandomPracticeSelector.select("session-a", pool), RandomPracticeSelector.select("session-a", pool))
    }

    @Test fun differentSessionSeedsProduceDifferentKnownSelection() {
        assertNotEquals(RandomPracticeSelector.select("session-a", pool), RandomPracticeSelector.select("session-b", pool))
    }

    @Test fun selectionHasRequestedSizeAndNoDuplicates() {
        val selected = RandomPracticeSelector.select("session-a", pool, 10)
        assertEquals(10, selected.size)
        assertEquals(10, selected.map { it.questionId }.distinct().size)
    }

    @Test fun smallerPoolReturnsAllWithoutDuplicates() {
        val selected = RandomPracticeSelector.select("session-a", pool.take(4) + pool.take(1), 10)
        assertEquals(pool.take(4).toSet(), selected.toSet())
        assertEquals(4, selected.size)
    }
}
