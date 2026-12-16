package com.jason.agentgym.data.learningtools

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.repository.LearningSearchRepositoryImpl
import com.jason.agentgym.data.repository.LearningToolsRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchCorpusIntegrationTest {
    private lateinit var db: AppDatabase
    private lateinit var tools: LearningToolsRepositoryImpl
    private lateinit var search: LearningSearchRepositoryImpl
    private val course = "hello-agents.zh-cn"
    private val kp = "ha.ch01.s01.kp01"
    private val block = "$kp.card01.block.000"
    @Before fun setup() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json").bufferedReader().use { it.readText() }
        ContentImporter(db, db.contentDao()).import(raw)
        tools = LearningToolsRepositoryImpl(db, db.learningToolsDao(), object : TimeProvider { override fun nowMillis() = 42L })
        search = LearningSearchRepositoryImpl(db.contentDao(), tools)
    }
    @After fun close() { db.close() }
    @Test fun realProjectionSearchesAllSixReadableTypes() = runBlocking {
        val rows = db.contentDao().searchCorpus(course)
        listOf("paragraph", "bullet_list", "numbered_list", "callout", "code", "table").forEach { type ->
            val row = rows.first { it.blockType == type }
            val readable = ContentBlockSnapshotFormatter.format(type, row.text, row.itemsJson, row.code, row.caption, row.headersJson, row.rowsJson)
            assertTrue("$type has readable text", readable.isNotBlank())
            val token = readable.trim().take(12)
            assertTrue("$type block must be searchable", search.search(course, token).any { it.stableResultId == "block:${row.blockId}" })
        }
    }
    @Test fun favoritesAndHighlightsDoNotChangeSearchResultSet() = runBlocking {
        val before = search.search(course, "智能体")
        assertTrue(tools.setFavorite(kp, true)); assertTrue(tools.setHighlight(block, true))
        assertEquals(before, search.search(course, "智能体"))
    }
    @Test fun projectionIsBoundedByCourseAndNoteRemainsUserOwned() = runBlocking {
        assertTrue(db.contentDao().searchCorpus("missing-course").isEmpty())
        assertTrue(tools.saveNote(block, "note-only-unique-token"))
        assertTrue(search.search(course, "note-only-unique-token").single().isCurrentAnchorAvailable)
        val historicalForOtherCourse = search.search("missing-course", "note-only-unique-token").single()
        assertFalse(historicalForOtherCourse.isCurrentAnchorAvailable)
        assertTrue(historicalForOtherCourse.contextText.isNotBlank())
    }
    @Test fun questionStemAndExplanationNeverEnterCorpus() = runBlocking {
        db.contentDao().insertQuestions(listOf(com.jason.agentgym.core.database.QuestionEntity(
            "search-excluded-question", "single_choice", "foundation", null,
            "exclusive-question-stem", "exclusive-question-explanation", "reviewed",
            null, null, null, null,
        )))
        assertTrue(search.search(course, "exclusive-question-stem").isEmpty())
        assertTrue(search.search(course, "exclusive-question-explanation").isEmpty())
    }
}
