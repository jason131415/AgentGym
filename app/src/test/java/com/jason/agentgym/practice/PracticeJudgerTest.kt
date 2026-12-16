package com.jason.agentgym.practice

import com.jason.agentgym.domain.model.PracticeJudger
import com.jason.agentgym.domain.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 判题单元测试 (P1-04 §52): correctness is ALWAYS set-equality on option ids —
 * never A/B/C/D UI position. multiple_choice has NO partial credit in P1-04.
 */
class PracticeJudgerTest {

    // ---- single_choice ----

    @Test
    fun singleChoiceCorrect() {
        assertTrue(PracticeJudger.isCorrect(selectedOptionIds = setOf("b"), correctOptionIds = setOf("b")))
    }

    @Test
    fun singleChoiceWrong() {
        assertFalse(PracticeJudger.isCorrect(selectedOptionIds = setOf("a"), correctOptionIds = setOf("b")))
    }

    // ---- true_false (single-select semantics) ----

    @Test
    fun trueFalseCorrect() {
        assertTrue(PracticeJudger.isCorrect(selectedOptionIds = setOf("false"), correctOptionIds = setOf("false")))
    }

    @Test
    fun trueFalseWrong() {
        assertFalse(PracticeJudger.isCorrect(selectedOptionIds = setOf("true"), correctOptionIds = setOf("false")))
    }

    // ---- scenario (single-select semantics, UI adds scenarioContext) ----

    @Test
    fun scenarioCorrect() {
        assertTrue(PracticeJudger.isCorrect(selectedOptionIds = setOf("c"), correctOptionIds = setOf("c")))
    }

    @Test
    fun scenarioWrong() {
        assertFalse(PracticeJudger.isCorrect(selectedOptionIds = setOf("b"), correctOptionIds = setOf("c")))
    }

    // ---- multiple_choice: exact set required ----

    @Test
    fun multipleChoiceExactSetCorrect() {
        assertTrue(PracticeJudger.isCorrect(selectedOptionIds = setOf("a", "b", "c"), correctOptionIds = setOf("a", "b", "c")))
    }

    @Test
    fun multipleChoiceMissingOptionWrong() {
        // a+b vs a+b+c -> wrong (missing c)
        assertFalse(PracticeJudger.isCorrect(selectedOptionIds = setOf("a", "b"), correctOptionIds = setOf("a", "b", "c")))
    }

    @Test
    fun multipleChoiceExtraOptionWrong() {
        // a+b+c+d vs a+b+c -> wrong (extra d)
        assertFalse(PracticeJudger.isCorrect(selectedOptionIds = setOf("a", "b", "c", "d"), correctOptionIds = setOf("a", "b", "c")))
    }

    @Test
    fun multipleChoiceOrderDoesNotMatter() {
        assertTrue(PracticeJudger.isCorrect(selectedOptionIds = setOf("c", "a", "b"), correctOptionIds = setOf("a", "b", "c")))
    }

    // ---- selection legality (P1-04 §19-22, §31) ----

    @Test
    fun singleRequiresExactlyOne() {
        assertNull(PracticeJudger.selectionError(QuestionType.SINGLE_CHOICE, setOf("a")))
        assertTrue(PracticeJudger.selectionError(QuestionType.SINGLE_CHOICE, setOf()) != null)
        assertTrue(PracticeJudger.selectionError(QuestionType.SINGLE_CHOICE, setOf("a", "b")) != null)
    }

    @Test
    fun trueFalseRequiresExactlyOne() {
        assertNull(PracticeJudger.selectionError(QuestionType.TRUE_FALSE, setOf("false")))
        assertTrue(PracticeJudger.selectionError(QuestionType.TRUE_FALSE, setOf()) != null)
        assertTrue(PracticeJudger.selectionError(QuestionType.TRUE_FALSE, setOf("true", "false")) != null)
    }

    @Test
    fun scenarioRequiresExactlyOne() {
        assertNull(PracticeJudger.selectionError(QuestionType.SCENARIO, setOf("a")))
        assertTrue(PracticeJudger.selectionError(QuestionType.SCENARIO, setOf()) != null)
    }

    @Test
    fun multipleRequiresAtLeastOne() {
        assertNull(PracticeJudger.selectionError(QuestionType.MULTIPLE_CHOICE, setOf("a")))
        assertNull(PracticeJudger.selectionError(QuestionType.MULTIPLE_CHOICE, setOf("a", "b")))
        assertTrue(PracticeJudger.selectionError(QuestionType.MULTIPLE_CHOICE, setOf()) != null)
    }
}
