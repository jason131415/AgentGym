package com.jason.agentgym.feature.reader

import com.jason.agentgym.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class InitialReaderTargetTest {
    private val block = ContentBlock("target", "card", 4, ContentBlockType.PARAGRAPH,
        "text", emptyList(), null, null, null, emptyList(), emptyList(), null)
    private val detail = KnowledgePointDetail("kp", "title", "summary", 1, null,
        listOf(LearningCardDetail("card", "kp", 0, "card", listOf(block))), emptyList())
    @Test fun nullAnchorPreservesOriginalRestore() { val saved = ReaderPosition("saved", 2); assertEquals(saved, resolveInitialReaderTarget(detail, null, saved)) }
    @Test fun validAnchorOverridesRestore() { assertEquals(ReaderPosition("card", 4), resolveInitialReaderTarget(detail, "target", ReaderPosition("saved", 2))) }
    @Test fun invalidAnchorOverridesSavedPositionWithTop() { assertEquals(ReaderPosition(null, null), resolveInitialReaderTarget(detail, "missing", ReaderPosition("saved", 2))) }
    @Test fun emptyAnchorIsInvalidAndSafe() { assertEquals(ReaderPosition(null, null), resolveInitialReaderTarget(detail, "", ReaderPosition("card", 4))) }
}
