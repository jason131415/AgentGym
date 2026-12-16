package com.jason.agentgym.data.mastery

import com.jason.agentgym.core.database.UserKnowledgeProgressEntity
import com.jason.agentgym.core.database.UserMasteryEntity
import com.jason.agentgym.domain.mastery.MasteryCalculator
import com.jason.agentgym.domain.mastery.MasteryEvidence

/** Detects derived reading drift without reinterpreting answers or recalculating a course. */
internal object ReadingMasteryConsistency {
    fun needsRepair(
        snapshot: UserMasteryEntity?,
        progress: UserKnowledgeProgressEntity?,
        contentVersion: String?,
    ): Boolean {
        if (snapshot == null || snapshot.algorithmVersion != MasteryCalculator.ALGORITHM_VERSION ||
            snapshot.contentVersionAtCalculation != contentVersion
        ) return true
        val expected = MasteryCalculator.calculate(MasteryEvidence(progress?.status, emptyList())).readingScore
        val readingEvidenceAt = listOfNotNull(progress?.firstStartedAt, progress?.completedAt).maxOrNull()
        return snapshot.readingScore != expected ||
            (readingEvidenceAt != null && (snapshot.lastEvidenceAt == null || snapshot.lastEvidenceAt < readingEvidenceAt))
    }
}
