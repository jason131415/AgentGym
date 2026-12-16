package com.jason.agentgym.data.learningtools

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.repository.LearningToolsRepositoryImpl
import com.jason.agentgym.domain.repository.LearningToolsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * P5-02B §21 LearningToolsRepositoryTest (instrumented, real Room).
 *
 * Covers the full repository contract:
 *  - favorite create (snapshot frozen from CURRENT content) / idempotent
 *    re-set (createdAt kept) / remove (idempotent) / ordering (updatedAt DESC);
 *  - note create (snapshot) / edit (createdAt + snapshot kept, updatedAt
 *    updated) / blank rejection (never overwrites) / idempotent delete;
 *  - highlight create / toggle remove, idempotent;
 *  - reactive counts;
 *  - missing anchor cannot create (favorite KP / note block / highlight block).
 *
 * Time is a controllable FakeClock so createdAt / updatedAt semantics are
 * asserted deterministically; `System.currentTimeMillis()` never appears.
 */
@RunWith(AndroidJUnit4::class)
class LearningToolsRepositoryTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : TimeProvider {
        override fun nowMillis(): Long = now
    }

    private lateinit var db: AppDatabase
    private lateinit var dao: ContentDao
    private lateinit var clock: FakeClock
    private lateinit var repository: LearningToolsRepository

    private val kp1 = "ha.ch01.s01.kp01"
    private val kp2 = "ha.ch01.s01.kp02"
    private val kp3 = "ha.ch01.s01.kp03"
    private val card1 = "ha.ch01.s01.kp01.card01"
    private val blockParagraph = "ha.ch01.s01.kp01.card01.block.000"
    private val paragraphText = "智能体可理解为能感知环境、基于目标做出自主决策，并通过行动影响环境的实体。"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.contentDao()
        clock = FakeClock()
        val importer = ContentImporter(database = db, dao = dao)
        runBlocking {
            val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
                .bufferedReader().use { it.readText() }
            assertTrue(importer.import(raw) is ContentImportResult.Imported)
        }
        repository = LearningToolsRepositoryImpl(
            database = db,
            learningToolsDao = db.learningToolsDao(),
            timeProvider = clock,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ---- §21.1 favorite create freezes the current snapshot ----

    @Test
    fun setFavoriteTrueCreatesCorrectSnapshot() = runBlocking {
        clock.now = 1_700_000_000_000L
        assertTrue(repository.setFavorite(kp1, true))

        val item = checkNotNull(repository.observeFavorite(kp1).first())
        assertEquals("智能体的四个基本要素", item.knowledgePointTitleSnapshot)
        assertEquals("什么是智能体", item.sectionTitleSnapshot)
        assertEquals("第一章 初识智能体", item.chapterTitleSnapshot)
        assertEquals(dao.currentCourseContentVersion("hello-agents.zh-cn"), item.contentVersion)
        assertEquals(1_700_000_000_000L, item.createdAt)
        assertEquals(1_700_000_000_000L, item.updatedAt)
        assertTrue(item.isCurrentAnchorAvailable)
    }

    // ---- §21.2 repeated setFavorite(true) is idempotent, createdAt kept ----

    @Test
    fun setFavoriteTrueRepeatedIsIdempotentAndKeepsCreatedAt() = runBlocking {
        clock.now = 1_000L
        assertTrue(repository.setFavorite(kp1, true))
        val created = checkNotNull(repository.observeFavorite(kp1).first())

        clock.now = 2_000L
        assertTrue(repository.setFavorite(kp1, true))

        val after = checkNotNull(repository.observeFavorite(kp1).first())
        assertEquals(created.createdAt, after.createdAt)
        assertEquals(created.updatedAt, after.updatedAt)
        assertEquals(created.knowledgePointTitleSnapshot, after.knowledgePointTitleSnapshot)
    }

    // ---- §21.3 setFavorite(false) removes; second remove is idempotent ----

    @Test
    fun setFavoriteFalseDeletesAndIsIdempotent() = runBlocking {
        assertTrue(repository.setFavorite(kp1, true))
        assertEquals(1, repository.observeFavoriteCount().first())

        assertTrue(repository.setFavorite(kp1, false))
        assertNull(repository.observeFavorite(kp1).first())
        assertEquals(0, repository.observeFavoriteCount().first())

        // Deleting a missing favorite counts as success.
        assertTrue(repository.setFavorite(kp1, false))
        assertEquals(0, repository.observeFavoriteCount().first())
    }

    // ---- §21.4 favorites ordered updatedAt DESC ----

    @Test
    fun favoritesOrderByUpdatedAtDesc() = runBlocking {
        clock.now = 1_000L
        assertTrue(repository.setFavorite(kp1, true))
        clock.now = 2_000L
        assertTrue(repository.setFavorite(kp2, true))
        clock.now = 3_000L
        assertTrue(repository.setFavorite(kp3, true))

        val items = repository.observeFavorites().first()
        assertEquals(listOf(kp3, kp2, kp1), items.map { it.knowledgePointId })
    }

    // ---- §21.5 note create freezes the block snapshot ----

    @Test
    fun saveNoteCreateFreezesCorrectSnapshot() = runBlocking {
        clock.now = 1_700_000_000_000L
        assertTrue(repository.saveNote(blockParagraph, "这是用户笔记"))

        val item = checkNotNull(repository.observeNote(blockParagraph).first())
        assertEquals("智能体的四个基本要素", item.knowledgePointTitleSnapshot)
        assertEquals("从感知到行动", item.cardTitleSnapshot)
        assertEquals("paragraph", item.blockTypeSnapshot)
        assertEquals(paragraphText, item.blockTextSnapshot)
        assertEquals("这是用户笔记", item.noteText)
        assertEquals(dao.currentCourseContentVersion("hello-agents.zh-cn"), item.contentVersion)
        assertEquals(1_700_000_000_000L, item.createdAt)
        assertEquals(1_700_000_000_000L, item.updatedAt)
        assertTrue(item.isCurrentAnchorAvailable)
    }

    // ---- §21.6 note edit keeps createdAt + snapshot, updates updatedAt ----

    @Test
    fun saveNoteEditPreservesCreatedAtAndSnapshotAndUpdatesUpdatedAt() = runBlocking {
        clock.now = 1_000L
        assertTrue(repository.saveNote(blockParagraph, "原始笔记"))
        val created = checkNotNull(repository.observeNote(blockParagraph).first())

        clock.now = 2_000L
        assertTrue(repository.saveNote(blockParagraph, "编辑后的笔记"))

        val edited = checkNotNull(repository.observeNote(blockParagraph).first())
        assertEquals("编辑后的笔记", edited.noteText)
        assertEquals(created.createdAt, edited.createdAt)
        assertEquals(2_000L, edited.updatedAt)
        assertEquals(created.knowledgePointId, edited.knowledgePointId)
        assertEquals(created.cardId, edited.cardId)
        assertEquals(created.knowledgePointTitleSnapshot, edited.knowledgePointTitleSnapshot)
        assertEquals(created.cardTitleSnapshot, edited.cardTitleSnapshot)
        assertEquals(created.blockTypeSnapshot, edited.blockTypeSnapshot)
        assertEquals(created.blockTextSnapshot, edited.blockTextSnapshot)
        assertEquals(created.contentVersion, edited.contentVersion)
    }

    // ---- §21.7 blank note rejected; existing note never overwritten ----

    @Test
    fun blankNoteRejectedAndDoesNotOverwriteExisting() = runBlocking {
        assertTrue(repository.saveNote(blockParagraph, "有效笔记"))
        val before = checkNotNull(repository.observeNote(blockParagraph).first())

        assertFalse(repository.saveNote(blockParagraph, "   "))
        assertFalse(repository.saveNote(blockParagraph, ""))

        val after = checkNotNull(repository.observeNote(blockParagraph).first())
        assertEquals("有效笔记", after.noteText)
        assertEquals(before.updatedAt, after.updatedAt)

        // A blank note must not create a row when none exists.
        assertFalse(repository.saveNote("ha.ch01.s01.kp03.card01.block.000", "  "))
        assertNull(repository.observeNote("ha.ch01.s01.kp03.card01.block.000").first())
    }

    // ---- §21.8 deleteNote idempotent ----

    @Test
    fun deleteNoteIsIdempotent() = runBlocking {
        assertTrue(repository.saveNote(blockParagraph, "笔记"))
        assertEquals(1, repository.observeNoteCount().first())

        repository.deleteNote(blockParagraph)
        assertNull(repository.observeNote(blockParagraph).first())
        assertEquals(0, repository.observeNoteCount().first())

        repository.deleteNote(blockParagraph)
        assertEquals(0, repository.observeNoteCount().first())
    }

    // ---- §21.9 highlight create / remove, idempotent ----

    @Test
    fun setHighlightTrueFalseIdempotent() = runBlocking {
        clock.now = 1_000L
        assertTrue(repository.setHighlight(blockParagraph, true))
        val created = checkNotNull(repository.observeHighlight(blockParagraph).first())
        assertEquals(paragraphText, created.blockTextSnapshot)
        assertEquals("paragraph", created.blockTypeSnapshot)
        assertEquals(1_000L, created.createdAt)
        assertTrue(created.isCurrentAnchorAvailable)

        // Re-highlight is idempotent and keeps createdAt.
        clock.now = 2_000L
        assertTrue(repository.setHighlight(blockParagraph, true))
        val repeated = checkNotNull(repository.observeHighlight(blockParagraph).first())
        assertEquals(created.createdAt, repeated.createdAt)

        // Remove works and is idempotent.
        assertTrue(repository.setHighlight(blockParagraph, false))
        assertNull(repository.observeHighlight(blockParagraph).first())
        assertTrue(repository.setHighlight(blockParagraph, false))
        assertEquals(0, repository.observeHighlightCount().first())
    }

    // ---- §21.10 counts reactive / correct ----

    @Test
    fun countsAreReactiveAndCorrect() = runBlocking {
        assertEquals(0, repository.observeFavoriteCount().first())
        assertEquals(0, repository.observeNoteCount().first())
        assertEquals(0, repository.observeHighlightCount().first())

        assertTrue(repository.setFavorite(kp1, true))
        assertTrue(repository.saveNote(blockParagraph, "笔记"))
        assertTrue(repository.setHighlight(blockParagraph, true))

        assertEquals(1, repository.observeFavoriteCount().first())
        assertEquals(1, repository.observeNoteCount().first())
        assertEquals(1, repository.observeHighlightCount().first())

        repository.deleteNote(blockParagraph)
        assertEquals(0, repository.observeNoteCount().first())
    }

    // ---- §21.11 missing KP cannot create a favorite ----

    @Test
    fun missingKpCannotCreateFavorite() = runBlocking {
        assertFalse(repository.setFavorite("no.such.kp", true))
        assertEquals(0, repository.observeFavoriteCount().first())
        assertNull(repository.observeFavorite("no.such.kp").first())
    }

    // ---- §21.12 missing block cannot create note / highlight ----

    @Test
    fun missingBlockCannotCreateNoteOrHighlight() = runBlocking {
        assertFalse(repository.saveNote("no.such.block", "笔记"))
        assertFalse(repository.setHighlight("no.such.block", true))
        assertEquals(0, repository.observeNoteCount().first())
        assertEquals(0, repository.observeHighlightCount().first())
    }

    // ---- extra: note / highlight listing ordering follows updatedAt DESC ----

    @Test
    fun notesAndHighlightsOrderByUpdatedAtDesc() = runBlocking {
        val block2 = "ha.ch01.s01.kp02.card01.block.000"
        clock.now = 1_000L
        assertTrue(repository.saveNote(blockParagraph, "note-a"))
        assertTrue(repository.setHighlight(blockParagraph, true))
        clock.now = 2_000L
        assertTrue(repository.saveNote(block2, "note-b"))
        assertTrue(repository.setHighlight(block2, true))

        assertEquals(listOf(block2, blockParagraph), repository.observeNotes().first().map { it.blockId })
        assertEquals(listOf(block2, blockParagraph), repository.observeHighlights().first().map { it.blockId })
    }
}
