package com.jason.agentgym.feature.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.components.InlineActionButton
import com.jason.agentgym.domain.model.ContentBlock
import com.jason.agentgym.domain.model.ContentBlockType
import com.jason.agentgym.domain.model.NoteItem
import kotlin.math.roundToInt

/**
 * AG-BEG-02 annotation UX (trial-user feedback): no per-block 标注 button.
 * The reader text is selectable — long-press/selection opens a small action
 * bar (复制 / 高亮 / 笔记) provided through a custom [TextToolbar]; blocks that
 * already carry a note or highlight keep a compact status chip for managing
 * them. Data model is unchanged (whole-block highlight / block note), so the
 * learning-tools pages and reader business mapping are unaffected.
 */

/** Per-block state driving the long-press action bar. */
private class ReaderSelectionMenuState {
    var visible by mutableStateOf(false)
    var anchor by mutableStateOf(Rect.Zero)
}

/**
 * Text types a beginner can annotate; code/table blocks stay untouched.
 * The action is a LONG-PRESS on the block (trial-user feedback): no per-block
 * 标注 button and no platform selection toolbar — the bar anchors at the
 * pressed position and acts on the whole block (the current data model).
 */
private val AnnotatableBlockTypes = setOf(
    ContentBlockType.PARAGRAPH,
    ContentBlockType.HEADING,
    ContentBlockType.CALLOUT,
    ContentBlockType.BULLET_LIST,
    ContentBlockType.NUMBERED_LIST,
)

/**
 * A single content block wrapped with the annotation affordances:
 *  - selectable text (long-press) opening the 复制/高亮/笔记 action bar;
 *  - whole-block highlight background (wraps the REAL block content);
 *  - compact "有笔记"/"已高亮" chips only on blocks that carry annotations.
 */
@Composable
fun AnnotatedBlock(
    block: ContentBlock,
    note: NoteItem?,
    isHighlighted: Boolean,
    onToggleHighlight: () -> Unit,
    onEditNote: () -> Unit,
    isHighlightPending: Boolean = false,
) {
    val palette = AgentGymThemeTokens.colors
    val menuState = remember { ReaderSelectionMenuState() }
    val clipboard = LocalClipboardManager.current
    // Plain text of the block for 复制 (whole block — the data model is
    // block-level, so the bar never needs a selection range).
    val blockPlainText = when (block.type) {
        ContentBlockType.BULLET_LIST, ContentBlockType.NUMBERED_LIST -> block.items.joinToString(separator = "\n")
        else -> block.text.orEmpty()
    }
    // Block origin in root coordinates, to anchor the bar at the press point.
    var blockOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    val highlightModifier = if (isHighlighted) {
        Modifier
            .clip(MaterialTheme.shapes.small)
            .background(palette.annotationBackground)
            .drawBehind {
                val width = 2.dp.toPx()
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width / 2 else width / 2
                drawLine(palette.annotationAccent, Offset(x, 0f), Offset(x, size.height), strokeWidth = width)
            }
            .padding(horizontal = Spacing.SM, vertical = Spacing.XS)
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reader_block_${block.id}")
            .then(highlightModifier)
            .onGloballyPositioned { blockOriginInRoot = it.positionInRoot() }
            .then(
                if (block.type in AnnotatableBlockTypes) {
                    Modifier.pointerInput(block.id) {
                        detectTapGestures(onLongPress = { press ->
                            menuState.anchor = Rect(
                                blockOriginInRoot.x + press.x,
                                blockOriginInRoot.y + press.y,
                                blockOriginInRoot.x + press.x,
                                blockOriginInRoot.y + press.y,
                            )
                            menuState.visible = true
                        })
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        // Status chips render ONLY on annotated blocks, so a fresh page stays clean.
        if (note != null || isHighlighted) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (note != null) {
                    InlineActionButton(
                        text = "有笔记",
                        onClick = onEditNote,
                        modifier = Modifier.testTag("reader_note_indicator_${block.id}"),
                    )
                    Spacer(Modifier.width(Spacing.SM))
                }
                if (isHighlighted) {
                    InlineActionButton(
                        text = if (isHighlightPending) "取消中…" else "已高亮",
                        enabled = !isHighlightPending,
                        onClick = onToggleHighlight,
                        modifier = Modifier.testTag("reader_block_highlighted_${block.id}"),
                    )
                }
            }
        }
        ContentBlockView(block = block)
    }

    if (menuState.visible) {
        ReaderSelectionActionBar(
            anchor = menuState.anchor,
            blockId = block.id,
            isHighlighted = isHighlighted,
            hasNote = note != null,
            isHighlightPending = isHighlightPending,
            onCopy = {
                if (blockPlainText.isNotBlank()) {
                    clipboard.setText(AnnotatedString(blockPlainText))
                }
                menuState.visible = false
            },
            onHighlight = {
                menuState.visible = false
                onToggleHighlight()
            },
            onNote = {
                menuState.visible = false
                onEditNote()
            },
            onDismiss = { menuState.visible = false },
        )
    }
}

/** Floating 复制 / 高亮 / 笔记 bar anchored near the selected text. */
@Composable
private fun ReaderSelectionActionBar(
    anchor: Rect,
    blockId: String,
    isHighlighted: Boolean,
    hasNote: Boolean,
    isHighlightPending: Boolean,
    onCopy: () -> Unit,
    onHighlight: () -> Unit,
    onNote: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = AgentGymThemeTokens.colors
    val density = LocalDensity.current
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val menuWidth = 220.dp
    val x = with(density) {
        anchor.left.coerceIn(0f, (screenWidth - menuWidth).toPx()).roundToInt()
    }
    val y = with(density) {
        (anchor.bottom + 8.dp.toPx()).coerceAtMost((screenHeight - 64.dp).toPx()).roundToInt()
    }

    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(x, y),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = palette.elevated,
            contentColor = palette.textPrimary,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier.testTag("reader_selection_menu_$blockId"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Spacing.SM, vertical = Spacing.XS),
                horizontalArrangement = Arrangement.spacedBy(Spacing.XS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InlineActionButton(
                    text = "复制",
                    onClick = onCopy,
                    modifier = Modifier.testTag("reader_menu_copy_$blockId"),
                )
                InlineActionButton(
                    text = if (isHighlighted) "取消高亮" else "高亮",
                    enabled = !isHighlightPending,
                    onClick = onHighlight,
                    modifier = Modifier.testTag("reader_menu_highlight_$blockId"),
                )
                InlineActionButton(
                    text = if (hasNote) "编辑笔记" else "笔记",
                    onClick = onNote,
                    modifier = Modifier.testTag("reader_menu_note_$blockId"),
                )
            }
        }
    }
}

/**
 * Note editor modal (P5-02C, reused by the Notes page in P5-02D). A single
 * AlertDialog with a multiline editor.
 *  - Existing note is prefilled; new note starts empty.
 *  - Save is disabled while blank; the repository also rejects blank (never
 *    treated as a delete). On save failure the draft is kept and a light error
 *    is shown.
 *  - Deleting an existing note requires an explicit second confirmation.
 *
 * [tagPrefix] controls the dialog test tags so the Reader ("reader_note_*",
 * P5-02C frozen) and the Notes page ("learning_tools_note_*", P5-02D) can
 * reuse the same component with their own stable tags.
 */
@Composable
fun NoteEditorDialog(
    blockId: String,
    existingNote: NoteItem?,
    onSave: (blockId: String, noteText: String, onResult: (Boolean) -> Unit) -> Unit,
    onDelete: (blockId: String, onResult: (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    tagPrefix: String = "reader_note",
) {
    var draft by rememberSaveable(blockId) {
        mutableStateOf(existingNote?.noteText ?: "")
    }
    var isSaving by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf(false) }
    val editor = remember(blockId) { EditorLifetime() }
    DisposableEffect(editor) { onDispose { editor.active = false } }
    val busy = isSaving || isDeleting
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSaving && !isDeleting) onDismiss() },
        modifier = Modifier.testTag("${tagPrefix}_dialog")
            .shadow(4.dp, MaterialTheme.shapes.large)
            .border(1.dp, AgentGymThemeTokens.colors.borderSubtle, MaterialTheme.shapes.large),
        containerColor = AgentGymThemeTokens.colors.elevated,
        shape = MaterialTheme.shapes.large,
        title = { FrozenDialogDim(); Text("笔记") },
        text = {
            Column {
                if (showError || deleteError) {
                    Text(
                        text = if (deleteError) "笔记删除失败，可重试" else "笔记保存失败",
                        style = AppTextStyles.supporting,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("${tagPrefix}_error"),
                    )
                    Spacer(Modifier.height(Spacing.XS))
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        showError = false
                    },
                    enabled = !busy,
                    minLines = 4,
                    maxLines = 7,
                    shape = MaterialTheme.shapes.medium,
                    textStyle = AppTextStyles.body,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp)
                        .testTag("${tagPrefix}_input"),
                    placeholder = { Text("记录你的笔记…") },
                )
            }
        },
        confirmButton = {
            InlineActionButton(
                text = if (isSaving) "保存中…" else "保存",
                enabled = draft.isNotBlank() && !busy,
                onClick = {
                    if (isSaving || isDeleting) return@InlineActionButton
                    isSaving = true
                    showError = false
                    deleteError = false
                    onSave(blockId, draft) result@ { success ->
                        if (!editor.active) return@result
                        isSaving = false
                        if (success) {
                            onDismiss()
                        } else {
                            showError = true
                        }
                    }
                },
                modifier = Modifier.testTag("${tagPrefix}_save"),
            )
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                if (existingNote != null) {
                    InlineActionButton(
                        text = "删除笔记",
                        contentColor = AgentGymThemeTokens.colors.error,
                        enabled = !busy,
                        onClick = { confirmDelete = true },
                        modifier = Modifier.testTag("${tagPrefix}_delete"),
                    )
                }
                InlineActionButton(
                    text = "取消",
                    enabled = !busy,
                    onClick = onDismiss,
                )
            }
        },
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!isSaving && !isDeleting) confirmDelete = false },
            modifier = Modifier.testTag("${tagPrefix}_delete_confirm")
                .shadow(4.dp, MaterialTheme.shapes.large)
                .border(1.dp, AgentGymThemeTokens.colors.borderSubtle, MaterialTheme.shapes.large),
            containerColor = AgentGymThemeTokens.colors.elevated,
            shape = MaterialTheme.shapes.large,
            title = { FrozenDialogDim(); Text("确定删除这条笔记吗？") },
            confirmButton = {
                InlineActionButton(
                    text = if (isDeleting) "删除中…" else "删除",
                    enabled = !busy,
                    contentColor = AgentGymThemeTokens.colors.error,
                    onClick = {
                        if (isSaving || isDeleting) return@InlineActionButton
                        isDeleting = true
                        deleteError = false
                        showError = false
                        onDelete(blockId) { success ->
                            if (editor.active) {
                                isDeleting = false
                                confirmDelete = false
                                if (success) onDismiss() else deleteError = true
                            }
                        }
                    },
                    modifier = Modifier.testTag("${tagPrefix}_delete_confirm_button"),
                )
            },
            dismissButton = {
                InlineActionButton(
                    text = "取消",
                    enabled = !busy,
                    onClick = { confirmDelete = false },
                )
            },
        )
    }
}

/** Match the frozen scrim on the actual Android window (platform default is 60%). */
@Composable
private fun FrozenDialogDim() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        val previous = window?.attributes?.dimAmount
        window?.setDimAmount(AgentGymThemeTokens.DialogScrimAlpha)
        onDispose { if (previous != null) window?.setDimAmount(previous) }
    }
}

private class EditorLifetime { var active = true }
