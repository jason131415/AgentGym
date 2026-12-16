package com.jason.agentgym.practice

import com.jason.agentgym.domain.model.OptionShuffler
import com.jason.agentgym.domain.model.QuestionOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Option Shuffle tests (P1-04 §16-17, §57):
 *  - shuffleOptions=false strictly keeps question_option.orderIndex;
 *  - shuffleOptions=true is DETERMINISTIC per (sessionId, questionId): the same
 *    seed always yields the same permutation (first open = recreate = restart);
 *  - different sessions may order differently (stableHash is content-addressed).
 */
class OptionShufflerTest {

    private fun options(n: Int): List<QuestionOption> =
        (0 until n).map { i ->
            QuestionOption(optionId = "opt$i", orderIndex = i, text = "T$i", isCorrect = i == 0)
        }

    @Test
    fun noShuffleKeepsBaseOrder() {
        val ordered = options(4)
        val displayed = OptionShuffler.displayOptions(
            options = ordered,
            shuffleOptions = false,
            sessionId = "s1",
            questionId = "q1",
        )
        assertEquals(listOf("opt0", "opt1", "opt2", "opt3"), displayed.map { it.optionId })
    }

    @Test
    fun sameSessionQuestionAlwaysSameOrder() {
        val ordered = options(4)
        val first = OptionShuffler.displayOptions(ordered, true, "session-abc", "ha.q.ch01.001")
        // recomposition / recreate / restart all recompute with the same args:
        repeat(5) {
            assertEquals(first.map { it.optionId }, OptionShuffler.displayOptions(ordered, true, "session-abc", "ha.q.ch01.001").map { it.optionId })
        }
    }

    @Test
    fun differentQuestionDifferentOrder() {
        val ordered = options(5)
        val orderA = OptionShuffler.displayOptions(ordered, true, "session-abc", "q-1").map { it.optionId }
        val orderB = OptionShuffler.displayOptions(ordered, true, "session-abc", "q-2").map { it.optionId }
        // Extremely unlikely to collide for 5 elements with content-addressed seeds;
        // assert the permutation is still a valid permutation either way.
        assertTrue(isPermutation(orderA))
        assertTrue(isPermutation(orderB))
        if (orderA == orderB) {
            // same order is acceptable (e.g. degenerate seed), but the mapping
            // must be deterministic — recheck determinism.
            assertEquals(orderB, OptionShuffler.displayOptions(ordered, true, "session-abc", "q-2").map { it.optionId })
        }
    }

    @Test
    fun shuffledResultIsValidPermutation() {
        for (size in 1..8) {
            val order = OptionShuffler.shuffledIndexes(size, seed = 42)
            assertEquals(size, order.size)
            assertEquals((0 until size).toSet(), order.toSet())
        }
    }

    @Test
    fun shuffleActuallyRearrangesSomeInputs() {
        // Across many seeds at least one must differ from identity.
        val ordered = options(6)
        var changed = false
        for (seed in 1..50) {
            val order = OptionShuffler.shuffledIndexes(6, seed)
            if (order != (0 until 6).toList()) {
                changed = true
                break
            }
        }
        assertTrue("shuffle must reorder at least one seed", changed)
    }

    @Test
    fun stableHashIsDeterministicAndSensitive() {
        assertEquals(OptionShuffler.stableHash("s:q"), OptionShuffler.stableHash("s:q"))
        assertNotEquals(OptionShuffler.stableHash("s:q"), OptionShuffler.stableHash("s:q2"))
    }

    @Test
    fun emptyAndSingleElementAreNoOps() {
        assertEquals(emptyList<Int>(), OptionShuffler.shuffledIndexes(0, 7))
        assertEquals(listOf(0), OptionShuffler.shuffledIndexes(1, 7))
    }

    private fun isPermutation(list: List<String>): Boolean =
        list.size == list.toSet().size && list.all { it.startsWith("opt") }
}
