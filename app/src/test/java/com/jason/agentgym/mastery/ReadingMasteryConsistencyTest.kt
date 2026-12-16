package com.jason.agentgym.mastery

import com.jason.agentgym.core.database.UserKnowledgeProgressEntity
import com.jason.agentgym.core.database.UserMasteryEntity
import com.jason.agentgym.data.mastery.ReadingMasteryConsistency
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingMasteryConsistencyTest {
    private val progress = UserKnowledgeProgressEntity("kp", "IN_PROGRESS", 100L, 200L, null, null, "card", 1, 200L)
    private val snapshot = UserMasteryEntity("kp", 10, 10, 0, 0, 1, 2, "current", 100L, 200L)

    @Test fun sameVersionStaleReadingIsDetected() {
        assertTrue(ReadingMasteryConsistency.needsRepair(snapshot.copy(score = 0, readingScore = 0), progress, "current"))
    }
    @Test fun missingAndOldAlgorithmOrContentAreDetected() {
        assertTrue(ReadingMasteryConsistency.needsRepair(null, progress, "current"))
        assertTrue(ReadingMasteryConsistency.needsRepair(snapshot.copy(algorithmVersion = 1), progress, "current"))
        assertTrue(ReadingMasteryConsistency.needsRepair(snapshot, progress, "new"))
    }
    @Test fun absentReadingNeverAddsReadingPoints() {
        assertFalse(ReadingMasteryConsistency.needsRepair(snapshot.copy(score = 0, readingScore = 0, lastEvidenceAt = null), null, "current"))
        assertTrue(ReadingMasteryConsistency.needsRepair(snapshot, null, "current"))
        assertFalse(ReadingMasteryConsistency.needsRepair(snapshot.copy(score = 0, readingScore = 0), progress.copy(status = "NOT_STARTED"), "current"))
    }
    @Test fun laterPositionsDoNotRecalculate() {
        assertFalse(ReadingMasteryConsistency.needsRepair(snapshot, progress.copy(currentBlockIndex = 9, updatedAt = 999L, lastStudiedAt = 999L), "current"))
    }
    @Test fun completedRequiresTwentyAndCompletionEvidence() {
        val completed = progress.copy(status = "COMPLETED", completedAt = 300L)
        assertTrue(ReadingMasteryConsistency.needsRepair(snapshot, completed, "current"))
        assertFalse(ReadingMasteryConsistency.needsRepair(snapshot.copy(score = 20, readingScore = 20, lastEvidenceAt = 300L), completed, "current"))
    }
    @Test fun missingOrOlderEvidenceIsRepairedWithoutReplacingNewerAnswerEvidence() {
        assertTrue(ReadingMasteryConsistency.needsRepair(snapshot.copy(lastEvidenceAt = null), progress, "current"))
        assertTrue(ReadingMasteryConsistency.needsRepair(snapshot.copy(lastEvidenceAt = 99L), progress, "current"))
        assertFalse(ReadingMasteryConsistency.needsRepair(snapshot.copy(lastEvidenceAt = 999L), progress, "current"))
    }
}
