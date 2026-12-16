package com.jason.agentgym.insights

import com.jason.agentgym.data.repository.selectHomeLearningTarget
import com.jason.agentgym.domain.model.HomeLearningTarget
import com.jason.agentgym.domain.model.KnowledgeProgressStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeLearningTargetTest {
    @Test fun inProgressKeepsCourseOrderAndTakesPriorityOverNotStarted() {
        val targets = listOf(
            target("first", KnowledgeProgressStatus.NOT_STARTED),
            target("second", KnowledgeProgressStatus.IN_PROGRESS),
            target("third", KnowledgeProgressStatus.IN_PROGRESS),
        )
        assertEquals(targets[1], selectHomeLearningTarget(targets))
    }

    @Test fun firstNotStartedIsFallbackAfterCompletedReading() {
        val targets = listOf(
            target("first", KnowledgeProgressStatus.COMPLETED),
            target("second", KnowledgeProgressStatus.NOT_STARTED),
            target("third", KnowledgeProgressStatus.NOT_STARTED),
        )
        assertEquals(targets[1], selectHomeLearningTarget(targets))
    }

    @Test fun noTargetWhenReadingIsCompleteOrContentIsEmpty() {
        assertNull(selectHomeLearningTarget(listOf(target("first", KnowledgeProgressStatus.COMPLETED))))
        assertNull(selectHomeLearningTarget(emptyList()))
    }

    private fun target(id: String, status: KnowledgeProgressStatus) = HomeLearningTarget(
        knowledgePointId = id,
        title = "Knowledge $id",
        summary = "Summary $id",
        status = status,
        estimatedMinutes = 5,
        difficulty = "foundation",
        masteryScore = 0,
        chapterTitle = "Existing chapter",
        sectionTitle = "Existing section",
    )
}
