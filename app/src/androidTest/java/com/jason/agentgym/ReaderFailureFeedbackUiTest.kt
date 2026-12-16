package com.jason.agentgym

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.core.ui.theme.AgentGymTheme
import com.jason.agentgym.core.datastore.ThemeMode
import com.jason.agentgym.data.progress.session.*
import com.jason.agentgym.domain.model.*
import com.jason.agentgym.domain.repository.*
import com.jason.agentgym.feature.reader.*
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** B3-02B preparation only. Run ONLY on an explicitly disposable device.
 * Standalone Compose host, real Reader VM/dialog; no MainActivity, DB or table reset.
 * These safety expectations intentionally fail against current production behavior.
 */
@RunWith(AndroidJUnit4::class)
class ReaderFailureFeedbackUiTest {
    @get:Rule val rule = createComposeRule()
    private val owner = ViewModelStore()
    private var failure = true
    private var attempts = 0
    private var committedDeletes = 0
    private lateinit var vm: KnowledgePointReaderViewModel
    private val kp = "B3-only"
    private val block = "$kp.block"
    private val favoriteState = MutableStateFlow<FavoriteItem?>(null)
    private val highlightsState = MutableStateFlow<List<HighlightItem>>(emptyList())

    private inline fun <reified T> fake(crossinline action: (String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ ->
            if (m.name == "toString") "B3UiFake" else action(m.name)
        } as T

    @Before fun setup() {
        val sessions = fake<StudySessionStore> { name ->
            when (name) {
                "findOpenSessions" -> emptyList<Any>()
                "findOpenSessionForKnowledgePoint" -> null
                "insertSession", "updateSession" -> Unit
                else -> error("Unexpected session call $name")
            }
        }
        val tracker = StudySessionTracker(sessions, object : TimeProvider { override fun nowMillis() = 1L })
        val tools = fake<LearningToolsRepository> { name ->
            when (name) {
                "observeFavorite" -> favoriteState
                "observeNotes" -> flowOf(emptyList<NoteItem>())
                "observeHighlights" -> highlightsState
                "setFavorite", "setHighlight", "deleteNote" -> {
                    attempts++
                    check(!failure) { "B3 controlled mutation failure" }
                    if (name == "deleteNote") committedDeletes++
                    if (name == "deleteNote") Unit else true
                }
                else -> error("Unexpected tools call $name")
            }
        }
        val content = fake<ContentRepository> { name ->
            when (name) {
                "observeKnowledgePointDetail" -> flowOf(KnowledgePointDetail(kp, "test", "summary", 1, null,
                    listOf(LearningCardDetail("card", kp, 0, "card", listOf(ContentBlock(block, "card", 0,
                        ContentBlockType.PARAGRAPH, "body", emptyList(), null, null, null, emptyList(), emptyList(), null)))), emptyList()))
                "currentContentVersion" -> "test"
                else -> error("Unexpected content call $name")
            }
        }
        val progress = fake<LearningProgressRepository> { name ->
            when (name) {
                "observeKnowledgeProgress" -> flowOf(KnowledgeProgress.notStarted(kp))
                "completeKnowledgePoint" -> { attempts++; error("B3 precommit failure") }
                else -> error("Unexpected progress call $name")
            }
        }
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            vm = KnowledgePointReaderViewModel(content, progress, tracker,
                fake<QuestionRepository> { flowOf(0) }, fake<PracticeRepository> { error("unused") }, tools)
            owner.put("b3", vm)
        }
    }

    @After fun cleanup() = InstrumentationRegistry.getInstrumentation().runOnMainSync { owner.clear() }

    private fun reader() {
        rule.setContent { AgentGymTheme(ThemeMode.SYSTEM) { KnowledgePointReaderScreen(kp, {}, viewModel = vm) } }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("reader_screen").fetchSemanticsNodes().isNotEmpty() }
    }
    private fun feedback() {
        rule.waitForIdle()
        assertEquals(1, attempts)
        // Wording is not frozen: require any visible failure/retry cue.
        assertTrue("failed operation must expose a visible failure/retry cue",
            rule.onAllNodes(hasText("失败", substring = true) or hasText("重试", substring = true))
                .fetchSemanticsNodes().isNotEmpty())
        rule.onAllNodes(hasText("失败", substring = true) or hasText("重试", substring = true))
            .onFirst().assertIsDisplayed()
    }

    @Test fun completionFailureShowsFeedbackAndRestoresButton() {
        reader()
        rule.onNodeWithTag("reader_complete_button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("reader_complete_button").assertIsEnabled()
        feedback()
        rule.onNodeWithText("完成阅读保存失败，可重试").assertIsDisplayed()
    }
    @Test fun favoriteFailureShowsFeedback() {
        reader(); rule.onNodeWithTag("reader_favorite_toggle").performClick(); feedback()
        rule.onNodeWithText("收藏保存失败，可重试").assertIsDisplayed()
    }
    @Test fun highlightFailureShowsFeedback() {
        reader()
        // AG-BEG-02 UX: no per-block 标注 button — long-press the selectable
        // block text to open the 复制/高亮/笔记 action bar.
        rule.onNodeWithTag("reader_block_$block").performScrollTo().performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithTag("reader_menu_highlight_$block").performClick()
        feedback()
        rule.onNodeWithText("高亮保存失败，可重试").assertIsDisplayed()
    }

    private fun editor() {
        rule.runOnIdle { vm.initialize(kp) }
        rule.waitUntil(10_000) { vm.uiState.value is ReaderUiState.Ready }
        val original = NoteItem(block, kp, "card", "kp", "card", "paragraph", "body", "original", "test", 1, 1, true)
        rule.setContent {
            var visible by remember { mutableStateOf(true) }
            AgentGymTheme(ThemeMode.SYSTEM) {
                if (visible) NoteEditorDialog(block, original, vm::saveNote, vm::deleteNote, { visible = false })
            }
        }
        rule.onNodeWithTag("reader_note_input").performTextReplacement("unsaved draft B3")
    }
    private fun delete() {
        rule.onNodeWithTag("reader_note_delete").performClick()
        rule.onNodeWithTag("reader_note_delete_confirm_button").performClick()
        rule.waitForIdle(); assertEquals(0, committedDeletes)
    }
    @Test fun deleteFailureKeepsDialogAndUnsavedDraftThenAllowsRetry() {
        editor(); delete(); assertEquals(1, attempts)
        rule.onNodeWithTag("reader_note_dialog").assertExists()
        rule.onNodeWithTag("reader_note_input").assertTextEquals("unsaved draft B3")
        failure = false
        // A repaired dialog may close the confirmation or retain it for retry.
        if (rule.onAllNodesWithTag("reader_note_delete_confirm_button").fetchSemanticsNodes().isEmpty()) {
            rule.onNodeWithTag("reader_note_delete").performClick()
        }
        rule.onNodeWithTag("reader_note_delete_confirm_button").performClick()
        rule.waitForIdle(); assertEquals(2, attempts); assertEquals(1, committedDeletes)
        rule.onNodeWithTag("reader_note_dialog").assertDoesNotExist()
    }
    @Test fun deleteFailureShowsFeedback() { editor(); delete(); feedback()
        rule.onNodeWithText("笔记删除失败，可重试").assertIsDisplayed() }
}
