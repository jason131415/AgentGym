package com.jason.agentgym.feature.reader

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.components.PrimaryActionButton
import com.jason.agentgym.core.ui.components.InlineActionButton
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.domain.model.ContentBlock
import com.jason.agentgym.domain.model.KnowledgePointDetail
import com.jason.agentgym.domain.model.LearningCardDetail
import com.jason.agentgym.domain.model.SourceRef

/**
 * Knowledge point reader (P1-03): renders the REAL course content from Room
 * (via [KnowledgePointReaderViewModel] -> ContentRepository), restores the
 * reading position, tracks a foreground study session and lets the user
 * explicitly complete the knowledge point.
 */
@Composable
fun KnowledgePointReaderScreen(
    knowledgePointId: String,
    onBack: () -> Unit,
    onStartPractice: (String) -> Unit = {},
    anchorBlockId: String? = null,
    onOpenGlossary: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: KnowledgePointReaderViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Foreground study session: pause on background, resume on foreground.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel, knowledgePointId) {
        viewModel.initialize(knowledgePointId)
        val callbacks = viewModel.lifecycleCallbacks()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> callbacks.onForeground()
                Lifecycle.Event.ON_PAUSE -> callbacks.onBackground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            // Leaving the reader: persist position + end the session.
            callbacks.onLeave()
        }
    }

    when (val state = uiState) {
        ReaderUiState.Loading -> ReaderLoading(modifier)
        is ReaderUiState.Error -> ReaderError(message = state.message, onBack = onBack, modifier = modifier)
        is ReaderUiState.Ready -> androidx.compose.runtime.key(state.detail.knowledgePointId) { ReaderContent(
            state = state,
            anchorBlockId = anchorBlockId,
            onBack = onBack,
            onComplete = viewModel::completeKnowledgePoint,
            onRetryOperation = viewModel::retryLastOperation,
            onDismissError = viewModel::dismissOperationError,
            onStartPractice = { viewModel.startPractice(onStarted = onStartPractice) },
            onSavePosition = viewModel::saveReadingPosition,
            onToggleFavorite = viewModel::toggleFavorite,
            onToggleHighlight = viewModel::toggleHighlight,
            onSaveNote = viewModel::saveNote,
            onDeleteNote = viewModel::deleteNote,
            onOpenGlossary = onOpenGlossary,
            modifier = modifier,
        ) }
    }
}

@Composable
private fun ReaderLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("reader_loading"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(Spacing.MD))
            Text(
                text = "正在加载知识点…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReaderError(
    message: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(Spacing.LG)
            .testTag("reader_error"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            Text(
                text = "阅读内容不可用",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            InlineActionButton("返回", onClick = onBack)
        }
    }
}

/** Flat row model of the reader list (stable unique keys for LazyColumn). */
private sealed interface ReaderRow {
    val key: String

    data class KpMeta(val detail: KnowledgePointDetail) : ReaderRow {
        override val key: String = "kp_meta"
    }

    data class CardHeader(val card: LearningCardDetail) : ReaderRow {
        override val key: String = "card_header_${card.cardId}"
    }

    /**
     * AG-BEG-02: the 进阶补充 card renders as a collapsible section — collapsed
     * by default so beginners can skip it, expandable on tap.
     */
    data class CollapsibleCardHeader(
        val card: LearningCardDetail,
        val expanded: Boolean,
    ) : ReaderRow {
        override val key: String = "card_header_${card.cardId}"
    }

    data class BlockRow(
        val cardId: String,
        val blockIndex: Int,
        val block: ContentBlock,
    ) : ReaderRow {
        override val key: String = "block_${block.id}"
    }

    data class SourceSection(val refs: List<SourceRef>) : ReaderRow {
        override val key: String = "source_refs"
    }

    data object CompleteAction : ReaderRow {
        override val key: String = "complete_action"
    }
}

/** Cards with this title collapse by default (beginner pilot's 进阶补充). */
private const val COLLAPSIBLE_CARD_TITLE = "进阶补充"

private fun buildReaderRows(
    detail: KnowledgePointDetail,
    expandedCollapsibleCards: Set<String>,
): List<ReaderRow> {
    val rows = mutableListOf<ReaderRow>()
    rows += ReaderRow.KpMeta(detail)
    detail.cards.forEach { card ->
        val isCollapsible = card.title == COLLAPSIBLE_CARD_TITLE
        val expanded = !isCollapsible || card.cardId in expandedCollapsibleCards
        // Blank card titles (the beginner pack's untitled main card) render no
        // header row — the reading itself is the card.
        if (card.title.isNotBlank()) {
            rows += if (isCollapsible) {
                ReaderRow.CollapsibleCardHeader(card, expanded = expanded)
            } else {
                ReaderRow.CardHeader(card)
            }
        }
        if (expanded) {
            card.blocks.forEach { block ->
                rows += ReaderRow.BlockRow(card.cardId, block.orderIndex, block)
            }
        }
    }
    if (detail.sourceRefs.isNotEmpty()) {
        rows += ReaderRow.SourceSection(detail.sourceRefs)
    }
    rows += ReaderRow.CompleteAction
    return rows
}

@Composable
private fun ReaderContent(
    state: ReaderUiState.Ready,
    anchorBlockId: String?,
    onBack: () -> Unit,
    onComplete: () -> Unit,
    onRetryOperation: () -> Unit,
    onDismissError: () -> Unit,
    onStartPractice: () -> Unit,
    onSavePosition: (cardId: String, blockIndex: Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleHighlight: (String) -> Unit,
    onSaveNote: (String, String, (Boolean) -> Unit) -> Unit,
    onDeleteNote: (String, (Boolean) -> Unit) -> Unit,
    onOpenGlossary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Visit-local expand state for 进阶补充 cards (saveable across recreation).
    var expandedCollapsibleCards by rememberSaveable(state.detail.knowledgePointId) {
        mutableStateOf(listOf<String>())
    }
    val rows = remember(state.detail, expandedCollapsibleCards) {
        buildReaderRows(state.detail, expandedCollapsibleCards.toSet())
    }
    val listState = rememberLazyListState()
    val savePosition by rememberUpdatedState(onSavePosition)

    // The block currently being annotated (note editor open). Persisted state is
    // the repository's SSOT; this only tracks which modal is visible.
    var noteEditorBlock by remember { mutableStateOf<ContentBlock?>(null) }

    // Restore the reading position exactly once on the first Ready.
    // LazyColumn index = header(0) + rows index (+1).
    var didRestore by remember(state.detail.knowledgePointId, anchorBlockId) { mutableStateOf(false) }
    val movement = remember(state.detail.knowledgePointId, anchorBlockId, rows) { ReaderMovement() }
    val userScroll = remember(listState, movement, rows) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                movement.beforeEvent = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                if (source == NestedScrollSource.UserInput) {
                    // Every new input must earn its own eligibility, including
                    // horizontal child scrolls and unconsumed boundary requests.
                    movement.canFling = false
                    movement.userFling = false
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val before = movement.beforeEvent
                movement.beforeEvent = null
                val after = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                val readerMoved = before != null && before != after && consumed.y != 0f
                val userInput = source == NestedScrollSource.UserInput
                if (userInput) movement.canFling = didRestore && readerMoved
                if (didRestore && readerMoved && (userInput ||
                        (source == NestedScrollSource.SideEffect && movement.userFling))) {
                    // Foundation 1.12.1 updates LazyList layout synchronously
                    // inside scrollBy, before dispatchPostScroll. Sample THIS
                    // event now; a later layout must never replace this position.
                    val position = listState.layoutInfo.visibleItemsInfo.asReversed()
                        .firstNotNullOfOrNull { item ->
                            (rows.getOrNull(item.index - 1) as? ReaderRow.BlockRow)
                                ?.let { it.cardId to it.blockIndex }
                        }
                    if (position != null && position != movement.lastSaved) {
                        movement.lastSaved = position
                        // Eager delivery also primes the existing lifecycle
                        // flush, so leaving within 400ms loses no valid sample.
                        savePosition(position.first, position.second)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                // SideEffect cannot grant eligibility. Only the latest actual
                // Reader UserInput movement can start this bounded fling.
                movement.userFling = movement.canFling && available.y != 0f
                movement.canFling = false
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                movement.userFling = false
                return Velocity.Zero
            }
        }
    }
    LaunchedEffect(state.detail, anchorBlockId, listState) {
        if (!didRestore) {
            val target = resolveInitialReaderTarget(state.detail, anchorBlockId, state.restoredPosition)
            val index = findRowIndex(rows, target)
            if (index > 0) {
                listState.scrollToItem(index + 1)
            } else if (anchorBlockId != null) {
                listState.scrollToItem(0)
            }
            didRestore = true
        }
    }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .widthIn(max = Spacing.ReaderBodyMaxWidth).fillMaxWidth().fillMaxHeight()
            .testTag("reader_screen")
            .nestedScroll(userScroll)
            .padding(horizontal = Spacing.Page),
        verticalArrangement = Arrangement.spacedBy(Spacing.S12),
        contentPadding = PaddingValues(top = Spacing.MD),
    ) {
        item(key = "reader_header") {
            ReaderHeader(
                detail = state.detail,
                isFavorite = state.isFavorite,
                isFavoritePending = state.isFavoritePending,
                onBack = onBack,
                onToggleFavorite = onToggleFavorite,
                onOpenGlossary = onOpenGlossary,
            )
        }
        items(rows, key = { it.key }) { row ->
            when (row) {
                is ReaderRow.KpMeta -> KpMetaSection(row.detail)
                is ReaderRow.CardHeader -> CardHeaderSection(row.card)
                is ReaderRow.CollapsibleCardHeader -> CollapsibleCardHeaderSection(
                    card = row.card,
                    expanded = row.expanded,
                    onToggle = {
                        expandedCollapsibleCards = if (row.expanded) {
                            expandedCollapsibleCards - row.card.cardId
                        } else {
                            expandedCollapsibleCards + row.card.cardId
                        }
                    },
                )
                is ReaderRow.BlockRow -> AnnotatedBlock(
                    block = row.block,
                    note = state.notesByBlockId[row.block.id],
                    isHighlighted = row.block.id in state.highlightedBlockIds,
                    isHighlightPending = row.block.id in state.pendingHighlightBlockIds,
                    onToggleHighlight = { onToggleHighlight(row.block.id) },
                    onEditNote = { noteEditorBlock = row.block },
                )
                is ReaderRow.SourceSection -> SourceRefSection(refs = row.refs)
                ReaderRow.CompleteAction -> CompleteActionSection(
                    isCompleted = state.isCompleted,
                    isCompleting = state.isCompleting,
                    checkpointQuestionCount = state.checkpointQuestionCount,
                    onComplete = onComplete,
                    onStartPractice = onStartPractice,
                )
            }
        }
    }
        state.operationError?.let { message ->
            Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().testTag("reader_operation_error"),
                color = MaterialTheme.colorScheme.errorContainer, tonalElevation = 4.dp) {
                Column(Modifier.padding(Spacing.SM)) {
                    Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
                    Row {
                        InlineActionButton("重试", enabled = !state.isSessionEndPending, onClick = onRetryOperation,
                            modifier = Modifier.testTag("reader_operation_retry"))
                        InlineActionButton("关闭", onClick = onDismissError)
                    }
                }
            }
        }
    }

    // Note editor modal (AlertDialog). Opened from a block's annotation menu.
    noteEditorBlock?.let { block ->
        NoteEditorDialog(
            blockId = block.id,
            existingNote = state.notesByBlockId[block.id],
            onSave = onSaveNote,
            onDelete = onDeleteNote,
            onDismiss = { noteEditorBlock = null },
        )
    }
}

/** Visit-local event state; deliberately never restored across recreation. */
private class ReaderMovement {
    var beforeEvent: Pair<Int, Int>? = null
    var canFling = false
    var userFling = false
    var lastSaved: Pair<String, Int>? = null
}

private fun findRowIndex(rows: List<ReaderRow>, target: com.jason.agentgym.domain.model.ReaderPosition): Int {
    val cardId = target.cardId ?: return -1 // no saved position: stay at the top
    val exact = rows.indexOfFirst {
        it is ReaderRow.BlockRow && it.cardId == cardId && it.blockIndex == target.blockIndex
    }
    if (exact >= 0) return exact
    val sameCard = rows.indexOfFirst {
        it is ReaderRow.BlockRow && it.cardId == target.cardId
    }
    if (sameCard >= 0) return sameCard
    return rows.indexOfFirst { it is ReaderRow.BlockRow }
        .coerceAtLeast(0)
}

@Composable
private fun ReaderHeader(
    detail: KnowledgePointDetail,
    isFavorite: Boolean,
    isFavoritePending: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenGlossary: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp).testTag("reader_back"),
            ) {
                Icon(AppIcons.Back, contentDescription = "返回", modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.weight(1f))
            InlineActionButton(
                text = "术语",
                onClick = onOpenGlossary,
                modifier = Modifier.testTag("reader_glossary_open"),
            )
            Spacer(Modifier.width(Spacing.SM))
            InlineActionButton(
                text = if (isFavoritePending) "保存中…" else if (isFavorite) "已收藏" else "收藏",
                enabled = !isFavoritePending,
                onClick = onToggleFavorite,
                modifier = Modifier.testTag("reader_favorite_toggle"),
                leading = {
                    Icon(AppIcons.Favorite, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(Spacing.SM))
                },
            )
        }
        Text(detail.title, style = AppTextStyles.screenTitle, color = AgentGymThemeTokens.colors.textPrimary,
            modifier = Modifier.testTag("reader_knowledge_title"))
    }
}

@Composable
private fun KpMetaSection(detail: KnowledgePointDetail) {
    Column(
        modifier = Modifier.padding(bottom = Spacing.XS),
        verticalArrangement = Arrangement.spacedBy(Spacing.SM),
    ) {
        Text(
            text = detail.summary,
            style = AppTextStyles.bodyCompact,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            ReaderDifficultyChip(difficulty = detail.difficulty)
            Text(
                text = "预计学习时间约 ${detail.estimatedMinutes} 分钟",
                style = AppTextStyles.metadata,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "共 ${detail.cards.size} 张学习卡",
            style = AppTextStyles.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReaderDifficultyChip(difficulty: String?) {
    val label = when (difficulty) {
        "foundation" -> "基础"
        "intermediate" -> "进阶"
        "advanced" -> "高级"
        else -> "未标注"
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = Spacing.SM, vertical = Spacing.XS),
        )
    }
}

@Composable
private fun CardHeaderSection(card: LearningCardDetail) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        Spacer(modifier = Modifier.height(Spacing.SM))
        Text(
            text = card.title,
            style = AppTextStyles.sectionTitle,
            color = AgentGymThemeTokens.colors.textPrimary,
            modifier = Modifier.testTag("reader_card_header_${card.cardId}"),
        )
    }
}

/** AG-BEG-02: collapsible 进阶补充 section header (tap to expand / collapse). */
@Composable
private fun CollapsibleCardHeaderSection(
    card: LearningCardDetail,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.SM)
            .clickable(onClick = onToggle)
            .testTag("reader_collapsible_header_${card.cardId}"),
        verticalArrangement = Arrangement.spacedBy(Spacing.XS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = card.title,
                style = AppTextStyles.sectionTitle,
                color = AgentGymThemeTokens.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (expanded) "收起" else "展开",
                style = AppTextStyles.metadata,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (!expanded) {
            Text(
                text = "选读内容，不影响主线学习",
                style = AppTextStyles.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 教材出处（底部）。断网不影响本地阅读。 */
@Composable
private fun SourceRefSection(refs: List<SourceRef>) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reader_source_ref")
            .padding(top = Spacing.MD),
        verticalArrangement = Arrangement.spacedBy(Spacing.SM),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = "教材出处",
            style = AppTextStyles.sectionTitle,
            color = MaterialTheme.colorScheme.onSurface,
        )
        refs.forEach { ref ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                Text(
                    text = ref.headingPath.joinToString(" > "),
                    style = AppTextStyles.bodyCompact,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = lineRangeLabel(ref),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = ref.attribution ?: "Based on ${ref.repository}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = ref.license ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ref.url?.let { url ->
                    InlineActionButton(
                        text = "查看 GitHub 原文",
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        modifier = Modifier.testTag("reader_source_link"),
                    )
                }
            }
        }
    }
}

private fun lineRangeLabel(ref: SourceRef): String {
    val start = ref.lineStart
    val end = ref.lineEnd
    return when {
        start != null && end != null -> "Lines $start–$end"
        start != null -> "Line $start"
        else -> ""
    }
}

@Composable
private fun CompleteActionSection(
    isCompleted: Boolean,
    isCompleting: Boolean,
    checkpointQuestionCount: Int,
    onComplete: () -> Unit,
    onStartPractice: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.LG, bottom = Spacing.LG),
        verticalArrangement = Arrangement.spacedBy(Spacing.MD),
    ) {
        if (isCompleted) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = AgentGymThemeTokens.colors.successContainer,
                contentColor = AgentGymThemeTokens.colors.success,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reader_completed_label"),
            ) {
                Row(Modifier.padding(Spacing.MD), horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(24.dp))
                    Text("阅读已完成", style = AppTextStyles.cardTitle)
                }
            }
            // P1-04 §38: a completed KP with reviewed checkpoint questions offers
            // 开始随堂练习（N题）. Reading completion and practice performance are
            // deliberately independent states.
            if (checkpointQuestionCount > 0) {
                PrimaryActionButton(
                    text = "开始随堂练习（${checkpointQuestionCount}题）",
                    onClick = onStartPractice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_start_practice"),
                )
            }
        } else {
            PrimaryActionButton(
                text = if (isCompleting) "正在保存…" else "完成阅读",
                onClick = onComplete,
                enabled = !isCompleting,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reader_complete_button"),
            )
        }
    }
}
