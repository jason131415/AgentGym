package com.jason.agentgym.feature.learningtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.components.InlineActionButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.border
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.EmptyState
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.NoteItem
import com.jason.agentgym.feature.reader.NoteEditorDialog

/**
 * Notes page (P5-02D §10/§11):
 *  - each item shows knowledge point title, card title, the original block-text
 *    snapshot (maxLines, never inflating the page) and the noteText (more
 *    prominent than the snapshot) plus updatedAt;
 *  - current notes open the Knowledge Point Reader at the exact block; historical notes show
 *    历史内容 / 当前课程中不可用 and NEVER navigate (§14 hard gate);
 *  - every note (current or historical) can be edited and explicitly-confirmed
 *    deleted; the editor reuses [NoteEditorDialog] with the
 *    learning_tools_note_* test tags.
 */
@Composable
fun NotesScreen(
    onBack: () -> Unit,
    onOpenKnowledgePoint: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editingBlockId by remember { mutableStateOf<String?>(null) }
    var deletingBlockId by remember { mutableStateOf<String?>(null) }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth().fillMaxHeight()
                .testTag("notes_screen")
                ,
            contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.MD),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                    LearningToolsPageHeader(
                        title = "笔记",
                        onBack = onBack,
                        backTestTag = "notes_back",
                    )
                    LearningToolsPageSubtitle("你在阅读时记录的想法")
                }
            }
            if (state.items.isEmpty()) {
                item {
                    EmptyState(
                        icon = com.jason.agentgym.core.ui.components.AppIcons.Book,
                        title = "暂无笔记",
                        description = "在知识点阅读页点击标注 > 添加笔记，就会出现在这里",
                        modifier = Modifier.testTag("notes_empty"),
                    )
                }
            } else {
                items(state.items, key = { it.blockId }) { item ->
                    NoteCard(
                        item = item,
                        onOpen = { onOpenKnowledgePoint(item.knowledgePointId, item.blockId) },
                        onEdit = { editingBlockId = item.blockId },
                        onDelete = { deletingBlockId = item.blockId },
                    )
                }
            }
        }
    }

    // Note editor modal (reuses the P5-02C dialog; test tags are the
    // learning_tools_note_* set required by P5-02D §11).
    val editingItem = editingBlockId?.let { id -> state.items.firstOrNull { it.blockId == id } }
    if (editingItem != null) {
        NoteEditorDialog(
            blockId = editingItem.blockId,
            existingNote = editingItem,
            onSave = viewModel::saveNote,
            onDelete = viewModel::deleteNote,
            onDismiss = { editingBlockId = null },
            tagPrefix = "learning_tools_note",
        )
    }

    // Note deletion is ALWAYS explicitly confirmed (SSOT §8 / P5-02D §11) —
    // both from the card's 删除 button and from inside the editor. The confirm
    // dialog shares the learning_tools_note_delete_confirm test tags.
    val deletingItem = deletingBlockId?.let { id -> state.items.firstOrNull { it.blockId == id } }
    if (deletingItem != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deletingBlockId = null },
            modifier = Modifier.testTag("learning_tools_note_delete_confirm")
                .border(1.dp, AgentGymThemeTokens.colors.borderSubtle, MaterialTheme.shapes.large),
            shape = MaterialTheme.shapes.large,
            containerColor = AgentGymThemeTokens.colors.elevated,
            titleContentColor = AgentGymThemeTokens.colors.textPrimary,
            title = { LearningToolsDialogDim(); Text("确定删除这条笔记吗？", style = AppTextStyles.pageTitle) },
            confirmButton = {
                InlineActionButton(
                    text = "删除",
                    contentColor = AgentGymThemeTokens.colors.error,
                    onClick = {
                        viewModel.deleteNote(deletingItem.blockId)
                        deletingBlockId = null
                    },
                    modifier = Modifier.testTag("learning_tools_note_delete_confirm_button"),
                )
            },
            dismissButton = {
                InlineActionButton(
                    text = "取消",
                    onClick = { deletingBlockId = null },
                    modifier = Modifier.testTag("learning_tools_note_delete_cancel_button"),
                )
            },
        )
    }
}

@Composable
private fun NoteCard(
    item: NoteItem,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val isCurrent = item.isCurrentAnchorAvailable
    SavedItemSurface(Modifier.fillMaxWidth().testTag("note_item_${item.blockId}"),
        current = isCurrent, onOpen = onOpen) {
        Text(item.noteText, style = AppTextStyles.body, color = AgentGymThemeTokens.colors.textPrimary,
            modifier = Modifier.testTag("note_text_${item.blockId}"))
        SavedItemContext(item.knowledgePointTitleSnapshot, isCurrent)
        Text(item.cardTitleSnapshot, style = AppTextStyles.metadata, color = AgentGymThemeTokens.colors.textSecondary)
        Text(item.blockTextSnapshot, style = AppTextStyles.bodyCompact, color = AgentGymThemeTokens.colors.textSecondary,
            maxLines = if (isCurrent) 2 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
        if (!isCurrent) HistoricalContentLabels(Modifier.testTag("note_historical_${item.blockId}"))
        Text("更新于 ${formatLearningToolsTime(item.updatedAt)}", style = AppTextStyles.caption, color = AgentGymThemeTokens.colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            InlineActionButton("编辑", onEdit, Modifier.testTag("note_edit_${item.blockId}"))
            InlineActionButton("删除", onDelete, Modifier.testTag("note_delete_${item.blockId}"), contentColor = AgentGymThemeTokens.colors.error)
        }
    }
}
