package com.jason.agentgym.mastery

import com.jason.agentgym.domain.mastery.AnswerEvidence
import com.jason.agentgym.domain.mastery.MasteryCalculator
import com.jason.agentgym.domain.mastery.MasteryEvidence
import com.jason.agentgym.domain.mastery.QuestionEvidence
import com.jason.agentgym.domain.mastery.ScheduleEvidence
import org.junit.Assert.assertEquals
import org.junit.Test

class MasteryCalculatorTest {
    private fun answer(id: String, correct: Boolean, at: Long, mode: String = "CHECKPOINT") =
        AnswerEvidence("q1", id, mode, correct, at)

    private fun calculate(status: String?, vararg questions: QuestionEvidence) =
        MasteryCalculator.calculate(MasteryEvidence(status, questions.toList()))

    @Test fun readingStatesAreIndependentOfPractice() {
        assertEquals(0, calculate(null).score)
        assertEquals(0, calculate("NOT_STARTED").score)
        assertEquals(10, calculate("IN_PROGRESS").score)
        assertEquals(20, calculate("COMPLETED").score)
    }

    @Test fun firstCorrectIs80AndCrossDayCheckpointIs100() {
        val once = QuestionEvidence("q1", listOf(answer("a", true, 1_000)), null)
        assertEquals(80, calculate("COMPLETED", once).score)
        val sameDay = once.copy(answers = once.answers + answer("b", true, 1_000 + 86_399_999))
        assertEquals(80, calculate("COMPLETED", sameDay).score)
        val nextDay = once.copy(answers = once.answers + answer("c", true, 1_000 + 86_400_000))
        assertEquals(100, calculate("COMPLETED", nextDay).score)
        assertEquals(0, calculate("COMPLETED", QuestionEvidence("q1", emptyList(), null)).assessmentScore)
    }

    @Test fun reviewStagesOverrideOrdinaryCheckpointHistory() {
        val answers = listOf(answer("a", true, 1), answer("b", true, 86_400_001))
        listOf(0, 10, 20, 30).forEachIndexed { stage, points ->
            val breakdown = calculate("COMPLETED", QuestionEvidence("q1", answers, ScheduleEvidence("ACTIVE", stage, 5)))
            assertEquals(points, breakdown.retentionScore)
            assertEquals(60 + points, breakdown.score)
        }
        assertEquals(100, calculate("COMPLETED", QuestionEvidence("q1", answers, ScheduleEvidence("COMPLETED", 3, 6))).score)
        val wrong = QuestionEvidence("q1", answers + answer("wrong", false, 86_400_002, "REVIEW"), ScheduleEvidence("ACTIVE", 0, 7))
        assertEquals(20, calculate("COMPLETED", wrong).score)
    }

    @Test fun reviewCorrectCannotCountAsSecondCheckpoint() {
        val q = QuestionEvidence("q1", listOf(answer("a", true, 1), answer("b", true, 86_400_001, "REVIEW")), null)
        assertEquals(20, calculate("COMPLETED", q).retentionScore)
    }

    @Test fun latestVerdictAndPerQuestionAverageUseIntegerRounding() {
        val q1 = QuestionEvidence("q1", listOf(answer("old", false, 1), answer("new", true, 2)), null)
        val q2 = QuestionEvidence("q2", listOf(AnswerEvidence("q2", "x", "CHECKPOINT", false, 3)), null)
        val result = calculate("COMPLETED", q1, q2)
        assertEquals(2, result.questionCount)
        assertEquals(20, result.assessmentScore)
        assertEquals(10, result.retentionScore)
        assertEquals(50, result.score)
        val three = calculate("COMPLETED", q1, q2, QuestionEvidence("q3", emptyList(), null))
        assertEquals(13, three.assessmentScore)
        assertEquals(7, three.retentionScore)
    }

    @Test fun wrongLatestVerdictCannotUseOldCorrectRetention() {
        val q = QuestionEvidence("q1", listOf(answer("old", true, 1), answer("new", false, 2)), null)
        assertEquals(20, calculate("COMPLETED", q).score)
    }
}
