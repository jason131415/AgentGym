package com.jason.agentgym.lineage
import com.jason.agentgym.domain.model.*
import com.jason.agentgym.domain.mastery.*
import org.junit.Test
import org.junit.Assert.*
class QuestionSnapshotTest {
    private val question=PracticeQuestion("A",listOf("KP"),QuestionType.SINGLE_CHOICE,QuestionDifficulty.EASY,"context","old stem",listOf(QuestionOption("a",0,"old A",true),QuestionOption("b",1,"old B",false)),"old explanation",emptyList(),true,30,1,"L1")
    @Test fun completeSnapshotRoundTripPreservesDisplayOrderIdentityAndFacts() {
        val frozen=QuestionSnapshotCodec.freeze(question,"session","v1").copy(selectedOptionIds=listOf("b"))
        assertEquals(frozen,QuestionSnapshotCodec.decode(QuestionSnapshotCodec.encode(frozen)))
        assertEquals(listOf(frozen),QuestionSnapshotCodec.decodeList(QuestionSnapshotCodec.encodeList(listOf(frozen))))
        assertEquals("L1",frozen.question.assessmentKey);assertEquals(listOf("a"),frozen.correctOptionIds);assertEquals("LIVE",frozen.provenance)
    }
    @Test fun corruptionAndMissingSnapshotsStayUnavailable() { assertNull(QuestionSnapshotCodec.decode("broken"));assertNull(QuestionSnapshotCodec.decode(null));assertTrue(QuestionSnapshotCodec.decodeList("broken").isEmpty()) }
    @Test fun replacementHasOneDenominatorAndLatestEvidenceWins() {
        val old=AnswerEvidence("A","1","CHECKPOINT",true,1,"L1")
        val new=AnswerEvidence("B","2","CHECKPOINT",false,2,"L1")
        val result=MasteryCalculator.calculate(MasteryEvidence(null,listOf(QuestionEvidence("B",listOf(old,new),null,"L1"))))
        assertEquals(1,result.questionCount);assertEquals(0,result.assessmentScore);assertEquals(0,result.retentionScore)
    }
    @Test fun differentLineageCannotContributeToCurrentSlot() {
        val old=AnswerEvidence("A","1","CHECKPOINT",true,1,"L1")
        val result=MasteryCalculator.calculate(MasteryEvidence(null,listOf(QuestionEvidence("B",listOf(old),null,"L2"))))
        assertEquals(1,result.questionCount);assertEquals(0,result.score)
    }
    @Test fun repeatedCurrentLineageDoesNotDoubleWeightAndLatestTieUsesAnswerId() {
        val first=AnswerEvidence("A","1","CHECKPOINT",false,10,"L1")
        val last=AnswerEvidence("B","2","CHECKPOINT",true,10,"L1")
        val result=MasteryCalculator.calculate(MasteryEvidence(null,listOf(QuestionEvidence("A",listOf(first),null,"L1"),QuestionEvidence("B",listOf(last),null,"L1"))))
        assertEquals(1,result.questionCount);assertEquals(40,result.assessmentScore)
    }
}
