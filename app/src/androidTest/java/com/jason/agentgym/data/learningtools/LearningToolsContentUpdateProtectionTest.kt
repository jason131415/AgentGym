package com.jason.agentgym.data.learningtools

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.content.parser.CanonicalSha256
import com.jason.agentgym.data.repository.LearningToolsRepositoryImpl
import com.jason.agentgym.domain.repository.LearningToolsRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * P5-02B §23 LearningToolsContentUpdateProtectionTest.
 *
 * The three USER-owned tables must survive course content replacement:
 *
 *  Scenario A (same anchors, changed text):
 *   import V1 -> create favorite / note / highlight -> import a NEW
 *   contentVersion that KEEPS all KP / card / block ids but changes titles and
 *   block text -> all three rows are KEPT, `isCurrentAnchorAvailable` stays
 *   true, and the stored snapshots stay the OLD creation-time values (a content
 *   replace must never rewrite user snapshots).
 *
 *  Scenario B (anchors deleted):
 *   import a version WITHOUT the KP (and its card / block) -> all three rows
 *   are KEPT, availability flips to false and is re-emitted automatically, the
 *   note text and every snapshot stay intact, nothing crashes. Historical
 *   records can still be mutated: setFavorite(false), saveNote(edit) +
 *   deleteNote, setHighlight(false) all work on the deleted anchor.
 */
@RunWith(AndroidJUnit4::class)
class LearningToolsContentUpdateProtectionTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : TimeProvider {
        override fun nowMillis(): Long = now
    }

    private lateinit var db: AppDatabase
    private lateinit var dao: ContentDao
    private lateinit var importer: ContentImporter
    private lateinit var clock: FakeClock
    private lateinit var repository: LearningToolsRepository

    private val targetKp = "ha.ch01.s01.kp01"
    private val targetCard = "ha.ch01.s01.kp01.card01"
    private val targetBlock = "ha.ch01.s01.kp01.card01.block.000"
    private val oldKpTitle = "智能体的四个基本要素"
    private val oldParagraphText = "智能体可理解为能感知环境、基于目标做出自主决策，并通过行动影响环境的实体。"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.contentDao()
        clock = FakeClock()
        importer = ContentImporter(database = db, dao = dao)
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

    // ===================== Scenario A: same anchors =====================

    @Test
    fun sameAnchorsKeepRowsSnapshotsUnchangedAndAvailable() = runBlocking {
        clock.now = 1_000L
        assertTrue(importer.import(bundledRaw()) is ContentImportResult.Imported)
        val v1Version = checkNotNull(dao.currentCourseContentVersion("hello-agents.zh-cn"))

        assertTrue(repository.setFavorite(targetKp, true))
        assertTrue(repository.saveNote(targetBlock, "我的笔记"))
        assertTrue(repository.setHighlight(targetBlock, true))

        val favoriteBefore = checkNotNull(repository.observeFavorite(targetKp).first())
        val noteBefore = checkNotNull(repository.observeNote(targetBlock).first())
        val highlightBefore = checkNotNull(repository.observeHighlight(targetBlock).first())

        // Import the SAME course with a NEW contentVersion, SAME ids, CHANGED
        // KP title + block text.
        assertTrue(importer.import(updatedContentSameAnchors()) is ContentImportResult.Imported)
        // Sanity: the current content really changed (all ids kept).
        assertEquals(8, dao.countKnowledgePoints())
        val currentBlock = db.learningToolsDao().blockSource(targetBlock)
        assertTrue(currentBlock != null && currentBlock.text != oldParagraphText)

        // Rows are KEPT (no CASCADE / auto-delete).
        assertEquals(1, repository.observeFavoriteCount().first())
        assertEquals(1, repository.observeNoteCount().first())
        assertEquals(1, repository.observeHighlightCount().first())

        // Availability stays true (ids still exist).
        val favoriteAfter = checkNotNull(repository.observeFavorite(targetKp).first())
        val noteAfter = checkNotNull(repository.observeNote(targetBlock).first())
        val highlightAfter = checkNotNull(repository.observeHighlight(targetBlock).first())
        assertTrue(favoriteAfter.isCurrentAnchorAvailable)
        assertTrue(noteAfter.isCurrentAnchorAvailable)
        assertTrue(highlightAfter.isCurrentAnchorAvailable)

        // Snapshots are the OLD creation-time values — never overwritten by the
        // content replace.
        assertEquals(favoriteBefore.knowledgePointTitleSnapshot, favoriteAfter.knowledgePointTitleSnapshot)
        assertEquals(oldKpTitle, favoriteAfter.knowledgePointTitleSnapshot)
        assertEquals(v1Version, favoriteAfter.contentVersion)
        assertEquals(noteBefore.blockTextSnapshot, noteAfter.blockTextSnapshot)
        assertEquals(oldParagraphText, noteAfter.blockTextSnapshot)
        assertEquals(v1Version, noteAfter.contentVersion)
        assertEquals(noteBefore.noteText, noteAfter.noteText)
        assertEquals(highlightBefore.blockTextSnapshot, highlightAfter.blockTextSnapshot)
        assertEquals(oldParagraphText, highlightAfter.blockTextSnapshot)
    }

    // ==================== Scenario B: anchors deleted ====================

    @Test
    fun deletedAnchorsKeepRowsRecomputeAvailabilityAndAllowHistoricalMutations() = runBlocking {
        clock.now = 1_000L
        assertTrue(importer.import(bundledRaw()) is ContentImportResult.Imported)
        val v1Version = checkNotNull(dao.currentCourseContentVersion("hello-agents.zh-cn"))

        assertTrue(repository.setFavorite(targetKp, true))
        assertTrue(repository.saveNote(targetBlock, "我的笔记"))
        assertTrue(repository.setHighlight(targetBlock, true))

        val favoriteBefore = checkNotNull(repository.observeFavorite(targetKp).first())
        val noteBefore = checkNotNull(repository.observeNote(targetBlock).first())
        val highlightBefore = checkNotNull(repository.observeHighlight(targetBlock).first())

        // Import a version where the KP (and its card / block) are gone.
        assertTrue(importer.import(removedAnchorsContent()) is ContentImportResult.Imported)
        assertEquals(7, dao.countKnowledgePoints())

        // Availability is recomputed / re-emitted automatically after content
        // replace (Room observes the joined content tables).
        val favoriteAfter = awaitFlow(repository.observeFavorite(targetKp)) {
            it != null && !it.isCurrentAnchorAvailable
        }
        val noteAfter = awaitFlow(repository.observeNote(targetBlock)) {
            it != null && !it.isCurrentAnchorAvailable
        }
        val highlightAfter = awaitFlow(repository.observeHighlight(targetBlock)) {
            it != null && !it.isCurrentAnchorAvailable
        }

        // Rows KEPT with snapshots / note text intact — nothing crashed.
        assertFalse(favoriteAfter!!.isCurrentAnchorAvailable)
        assertFalse(noteAfter!!.isCurrentAnchorAvailable)
        assertFalse(highlightAfter!!.isCurrentAnchorAvailable)
        assertEquals(oldKpTitle, favoriteAfter.knowledgePointTitleSnapshot)
        assertEquals(v1Version, favoriteAfter.contentVersion)
        assertEquals("我的笔记", noteAfter.noteText)
        assertEquals(oldParagraphText, noteAfter.blockTextSnapshot)
        assertEquals(v1Version, noteAfter.contentVersion)
        assertEquals(oldParagraphText, highlightAfter.blockTextSnapshot)

        // Historical favorite can be removed.
        assertTrue(repository.setFavorite(targetKp, false))
        assertEquals(0, repository.observeFavoriteCount().first())

        // Historical note can still be EDITED (snapshot preserved) and DELETED.
        clock.now = 2_000L
        assertTrue(repository.saveNote(targetBlock, "编辑后的历史笔记"))
        val edited = checkNotNull(repository.observeNote(targetBlock).first())
        assertEquals("编辑后的历史笔记", edited.noteText)
        assertEquals(noteBefore.createdAt, edited.createdAt)
        assertEquals(oldParagraphText, edited.blockTextSnapshot)
        assertFalse(edited.isCurrentAnchorAvailable)
        repository.deleteNote(targetBlock)
        assertEquals(0, repository.observeNoteCount().first())

        // Historical highlight can be removed.
        assertTrue(repository.setHighlight(targetBlock, false))
        assertEquals(0, repository.observeHighlightCount().first())
    }

    // ============================ fixtures ============================

    private fun bundledRaw(): String {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        return context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun repack(mutated: JsonObject): String {
        val sha = CanonicalSha256.of(mutated)
        return Json.encodeToString(
            JsonElement.serializer(),
            JsonObject(
                mutated.toMutableMap().apply {
                    put(
                        "integrity",
                        buildJsonObject {
                            put("algorithm", "sha256")
                            put("payloadSha256", sha)
                        },
                    )
                },
            ),
        )
    }

    /** Same course, NEW contentVersion, KP title + first block text CHANGED, ids kept. */
    private fun updatedContentSameAnchors(): String {
        val element = Json.parseToJsonElement(bundledRaw()) as JsonObject
        val chapters = element["chapters"]!! as JsonArray
        val newChapters = JsonArray(
            chapters.map { chapter ->
                val ch = chapter as JsonObject
                val sections = ch["sections"]!! as JsonArray
                val newSections = JsonArray(
                    sections.map { section ->
                        val se = section as JsonObject
                        val kps = se["knowledgePoints"]!! as JsonArray
                        val newKps = JsonArray(
                            kps.map { kpObj ->
                                val kp = kpObj as JsonObject
                                if (kp["id"] == JsonPrimitive(targetKp)) {
                                    val cards = kp["cards"]!! as JsonArray
                                    val newCards = JsonArray(
                                        cards.map { cardObj ->
                                            val card = cardObj as JsonObject
                                            val blocks = card["blocks"]!! as JsonArray
                                            val newBlocks = JsonArray(
                                                blocks.mapIndexed { index, blockObj ->
                                                    val block = blockObj as JsonObject
                                                    if (index == 0) {
                                                        JsonObject(
                                                            block.toMutableMap().apply {
                                                                put(
                                                                    "text",
                                                                    JsonPrimitive("（V2 更新）智能体可理解为能感知环境并自主行动的实体。"),
                                                                )
                                                            },
                                                        )
                                                    } else {
                                                        block
                                                    }
                                                },
                                            )
                                            JsonObject(
                                                card.toMutableMap().apply {
                                                    put("blocks", newBlocks)
                                                },
                                            )
                                        },
                                    )
                                    JsonObject(
                                        kp.toMutableMap().apply {
                                            put("title", JsonPrimitive("智能体的四个基本要素（V2 更新）"))
                                            put("cards", newCards)
                                        },
                                    )
                                } else {
                                    kp
                                }
                            },
                        )
                        JsonObject(se.toMutableMap().apply { put("knowledgePoints", newKps) })
                    },
                )
                JsonObject(ch.toMutableMap().apply { put("sections", newSections) })
            },
        )
        val mutated = JsonObject(
            element.toMutableMap().apply {
                put("contentVersion", JsonPrimitive("2.0-learning-tools-same-anchor"))
                put("chapters", newChapters)
            },
        )
        return repack(mutated)
    }

    /**
     * New contentVersion WITHOUT the target KP: removes the KP (its cards /
     * blocks), every question referencing it, their checkpoint refs, and the
     * KP from remaining prerequisite lists — a fully valid package.
     */
    private fun removedAnchorsContent(): String {
        val element = Json.parseToJsonElement(bundledRaw()) as JsonObject
        val questions = element["questions"]!! as JsonArray
        val removedQuestionIds = questions
            .filter { (it as JsonObject)["knowledgePointIds"] != null }
            .filter { q ->
                val qo = q as JsonObject
                (qo["knowledgePointIds"] as JsonArray).any { it == JsonPrimitive(targetKp) }
            }
            .map { (it as JsonObject)["id"] }
            .toSet()
        val newQuestions = JsonArray(
            questions.filterNot { (it as JsonObject)["id"] in removedQuestionIds },
        )

        val chapters = element["chapters"]!! as JsonArray
        val newChapters = JsonArray(
            chapters.map { chapter ->
                val ch = chapter as JsonObject
                val sections = ch["sections"]!! as JsonArray
                val newSections = JsonArray(
                    sections.map { section ->
                        val se = section as JsonObject
                        val kps = se["knowledgePoints"]!! as JsonArray
                        val newKps = JsonArray(
                            kps.filterNot { (it as JsonObject)["id"] == JsonPrimitive(targetKp) }
                                .map { kpObj ->
                                    val kp = kpObj as JsonObject
                                    JsonObject(
                                        kp.toMutableMap().apply {
                                            val pre = kp["prerequisiteIds"] as? JsonArray
                                            if (pre != null) {
                                                put(
                                                    "prerequisiteIds",
                                                    JsonArray(pre.filterNot { it == JsonPrimitive(targetKp) }),
                                                )
                                            }
                                            val cards = kp["cards"]!! as JsonArray
                                            put(
                                                "cards",
                                                JsonArray(
                                                    cards.map { cardObj ->
                                                        val card = cardObj as JsonObject
                                                        val cp = card["checkpointQuestionIds"] as? JsonArray
                                                        if (cp != null) {
                                                            JsonObject(
                                                                card.toMutableMap().apply {
                                                                    put(
                                                                        "checkpointQuestionIds",
                                                                        JsonArray(cp.filterNot { it in removedQuestionIds }),
                                                                    )
                                                                },
                                                            )
                                                        } else {
                                                            card
                                                        }
                                                    },
                                                ),
                                            )
                                        },
                                    )
                                },
                        )
                        JsonObject(se.toMutableMap().apply { put("knowledgePoints", newKps) })
                    },
                )
                JsonObject(ch.toMutableMap().apply { put("sections", newSections) })
            },
        )

        val mutated = JsonObject(
            element.toMutableMap().apply {
                put("contentVersion", JsonPrimitive("3.0-learning-tools-anchor-removed"))
                put("chapters", newChapters)
                put("questions", newQuestions)
            },
        )
        return repack(mutated)
    }

    /**
     * Collects [flow] in the background and returns the first emission for
     * which [predicate] holds — proves the flow RE-EMITS the recomputed state
     * after a content replace (not just a stale first value).
     */
    private suspend fun <T> awaitFlow(flow: Flow<T>, predicate: (T) -> Boolean): T =
        coroutineScope {
            val channel = Channel<T>(Channel.CONFLATED)
            val job = launch { flow.collect { channel.trySend(it) } }
            try {
                withTimeout(10_000) {
                    while (true) {
                        val value = channel.receive()
                        if (predicate(value)) return@withTimeout value
                    }
                    error("unreachable")
                }
            } finally {
                job.cancel()
            }
        }
}
