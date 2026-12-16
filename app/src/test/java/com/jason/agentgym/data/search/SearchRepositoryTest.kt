package com.jason.agentgym.data.search

import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.dao.ContentSearchRow
import com.jason.agentgym.data.repository.LearningSearchRepositoryImpl
import com.jason.agentgym.data.repository.searchSnippet
import com.jason.agentgym.domain.model.LearningSearchResultType.*
import com.jason.agentgym.domain.model.NoteItem
import com.jason.agentgym.domain.repository.LearningToolsRepository
import java.lang.reflect.Proxy
import java.util.Locale
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SearchRepositoryTest {
    private var rows = listOf(row())
    private var notes = emptyList<NoteItem>()
    private var corpusReads = 0
    private var noteCollections = 0
    private val dao = Proxy.newProxyInstance(ContentDao::class.java.classLoader,
        arrayOf(ContentDao::class.java)) { _, method, args ->
        check(method.name == "searchCorpus") { "Unexpected DAO read: ${method.name}" }
        assertEquals("course", args!![0])
        corpusReads++
        rows
    } as ContentDao
    private val tools = Proxy.newProxyInstance(LearningToolsRepository::class.java.classLoader,
        arrayOf(LearningToolsRepository::class.java)) { _, method, _ ->
        check(method.name == "observeNotes") { "Search must not read ${method.name}" }
        flow { noteCollections++; emit(notes) }
    } as LearningToolsRepository
    private val repository = LearningSearchRepositoryImpl(dao, tools)
    private fun search(query: String) = runBlocking { repository.search("course", query) }
    private fun row(
        kp: String = "kp", title: String = "知识点", summary: String = "概要", card: String? = "card",
        cardTitle: String = "学习卡", block: String? = "block", order: Int = 0,
        type: String = "paragraph", text: String? = "正文", items: String? = null,
        code: String? = null, headers: String? = null, cells: String? = null,
        chapter: Int = 0, section: Int = 0, kpOrder: Int = 0, cardOrder: Int = 0,
    ) = ContentSearchRow("chapter", "章节", chapter, "section", "小节", section,
        kp, title, summary, kpOrder, card, cardTitle, cardOrder, block, order, type,
        text, items, code, null, headers, cells, null)
    private fun note(block: String = "block", text: String = "笔记目标", time: Long = 1) =
        NoteItem(block, "kp", "card", "历史知识点", "历史学习卡", "paragraph",
            "历史正文", text, "v1", 1, time, block == "block")

    @Test fun emptyReturnsWithoutAnyReads() { assertTrue(search("").isEmpty()); assertEquals(0, corpusReads); assertEquals(0, noteCollections) }
    @Test fun whitespaceReturnsWithoutAnyReads() { assertTrue(search(" \t\n ").isEmpty()); assertEquals(0, corpusReads); assertEquals(0, noteCollections) }
    @Test fun chineseSubstring() { rows = listOf(row(text = "理解智能体原理")); assertEquals(CONTENT_BLOCK, search("智能体").single().type) }
    @Test fun latinCaseInsensitiveUsingRootEvenOnTurkishDevice() {
        val old = Locale.getDefault()
        try { Locale.setDefault(Locale.forLanguageTag("tr-TR")); rows = listOf(row(text = "INTELLIGENCE")); assertEquals(search("intelligence"), search("INTELLIGENCE")) }
        finally { Locale.setDefault(old) }
    }
    @Test fun queryIsTrimmed() { assertEquals(search("正文"), search("  正文  ")) }
    @Test fun kpTitleWinsAndIsDeduplicated() { rows = listOf(row(title = "目标", summary = "目标"), row(title = "目标", summary = "目标", block = "b2")); val r = search("目标"); assertEquals(1, r.size); assertEquals(KNOWLEDGE_POINT, r.single().type); assertEquals("目标", r.single().snippet); assertNull(r.single().anchorBlockId) }
    @Test fun kpSummaryMatch() { rows = listOf(row(summary = "目标概要")); assertEquals("目标概要", search("目标").single().snippet) }
    @Test fun cardTitleMatchDeduplicated() { rows = listOf(row(cardTitle = "目标卡"), row(cardTitle = "目标卡", block = "b2")); assertEquals(CARD, search("目标").single().type) }
    @Test fun paragraphBody() { rows = listOf(row(text = "目标")); assertEquals(CONTENT_BLOCK, search("目标").single().type) }
    @Test fun bulletReadableBody() { rows = listOf(row(type = "bullet_list", text = null, items = "[\"目标\"]")); assertEquals("• 目标", search("目标").single().snippet) }
    @Test fun numberedReadableBody() { rows = listOf(row(type = "numbered_list", text = null, items = "[\"目标\"]")); assertEquals("1. 目标", search("目标").single().snippet) }
    @Test fun calloutBody() { rows = listOf(row(type = "callout", text = "目标提示")); assertEquals("目标提示", search("目标").single().snippet) }
    @Test fun codeBody() { rows = listOf(row(type = "code", text = null, code = "print('目标')")); assertEquals("print('目标')", search("目标").single().snippet) }
    @Test fun tableReadableBody() { rows = listOf(row(type = "table", text = null, headers = "[\"目标列\"]", cells = "[[\"目标值\"]]")); assertEquals("目标列\n目标值", search("目标").single().snippet) }
    @Test fun malformedJsonDoesNotCrashOrSearchRawJson() { rows = listOf(row(type = "table", text = null, headers = "broken目标", cells = "bad目标")); assertTrue(search("目标").isEmpty()) }
    @Test fun noteTextOnly() { notes = listOf(note()); assertEquals(NOTE, search("笔记目标").single().type); assertTrue(search("历史正文").isEmpty()) }
    @Test fun historicalNoteIsAvailableForSearchButCannotNavigate() { notes = listOf(note("missing")); val r = search("笔记目标").single(); assertFalse(r.isCurrentAnchorAvailable); assertEquals("历史知识点", r.knowledgePointTitle); assertTrue(r.contextText.contains("历史正文")) }
    @Test fun favoritesAreNotReadOrSearched() { assertTrue(search("收藏快照目标").isEmpty()); assertEquals(1, noteCollections) }
    @Test fun highlightsDoNotDuplicateBodyResults() { rows = listOf(row(text = "目标")); assertEquals(1, search("目标").size) }
    @Test fun questionsAreNeverRead() { assertTrue(search("question-exclusive-token").isEmpty()); assertEquals(1, corpusReads) }
    @Test fun deterministicTierOrdering() {
        rows = listOf(row(kp = "kp3", card = "card3", block = "b3", text = "目标", chapter = 0), row(kp = "kp2", card = "card2", block = "b2", summary = "目标", chapter = 1), row(kp = "kp1", card = "card1", block = "b1", title = "目标", chapter = 2), row(kp = "kp4", card = "card4", block = "b4", cardTitle = "目标", chapter = 3))
        notes = listOf(note())
        val result = search("目标")
        assertEquals(listOf(KNOWLEDGE_POINT, KNOWLEDGE_POINT, CARD, CONTENT_BLOCK, NOTE), result.map { it.type })
        rows = rows.reversed(); assertEquals(result, search("目标"))
    }
    @Test fun naturalOrderUsesAllFivePositionsThenStableId() {
        rows = listOf(row(block = "z", text = "目标", order = 1), row(block = "a", text = "目标", order = 1), row(block = "first", text = "目标", order = 0), row(block = "last", text = "目标", chapter = 1))
        assertEquals(listOf("first", "a", "z", "last"), search("目标").map { it.anchorBlockId })
    }
    @Test fun historicalNotesFollowCurrentThenNewestAndBlockId() {
        notes = listOf(note("z", time = 3), note("block", time = 1), note("a", time = 3), note("b", time = 2))
        assertEquals(listOf("block", "a", "z", "b"), search("笔记目标").map { it.anchorBlockId })
    }
    @Test fun currentAvailabilityPrecedesHistoricalRegardlessOfOrderValues() {
        rows = listOf(row(block = "zzz", chapter = Int.MAX_VALUE, section = Int.MAX_VALUE,
            kpOrder = Int.MAX_VALUE, cardOrder = Int.MAX_VALUE, order = Int.MAX_VALUE))
        notes = listOf(note("aaa", time = 99), note("zzz", time = 1))
        assertEquals(listOf("zzz", "aaa"), search("笔记目标").map { it.anchorBlockId })
    }
    @Test fun currentNotesUseCurrentNaturalPosition() {
        rows = listOf(row(block = "second", order = 2), row(order = 1))
        notes = listOf(note("second", time = 99), note("block", time = 1))
        assertEquals(listOf("block", "second"), search("笔记目标").map { it.anchorBlockId })
    }
    @Test fun naturalOrderPrioritizesChapterSectionKpCardThenBlock() {
        rows = listOf(row(block = "chapter", text = "目标", chapter = 1),
            row(block = "section", text = "目标", section = 1),
            row(block = "kpOrder", text = "目标", kpOrder = 1),
            row(block = "cardOrder", text = "目标", cardOrder = 1),
            row(block = "blockOrder", text = "目标", order = 1), row(block = "first", text = "目标"))
        assertEquals(listOf("first", "blockOrder", "cardOrder", "kpOrder", "section", "chapter"), search("目标").map { it.anchorBlockId })
    }
    @Test fun cardAnchorUsesFirstBlockOrder() { rows = listOf(row(block = "later", order = 3), row(block = "first", order = 0)); assertEquals("first", search("学习卡").single().anchorBlockId) }
    @Test fun cardWithoutBlockHasNullAnchor() { rows = listOf(row(block = null)); assertNull(search("学习卡").single().anchorBlockId) }
    @Test fun kpWithoutCardStillSearchable() { rows = listOf(row(card = null, block = null)); assertEquals(KNOWLEDGE_POINT, search("知识点").single().type) }
    @Test fun noResults() { assertTrue(search("never-found-token").isEmpty()) }
    @Test fun snippetsPreserveSurrogatePairsAndMatchContext() {
        val text = "😀".repeat(90) + "目标" + "😀".repeat(90)
        val result = searchSnippet(text, "目标")
        assertTrue(result.contains("目标"))
        result.forEachIndexed { i, c ->
            if (c.isHighSurrogate()) assertTrue(i + 1 < result.length && result[i + 1].isLowSurrogate())
            if (c.isLowSurrogate()) assertTrue(i > 0 && result[i - 1].isHighSurrogate())
        }
    }
}
