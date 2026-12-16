package com.jason.agentgym.feature.learningtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Surface
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.components.InlineActionButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.EmptyState
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.HighlightItem

/**
 * Highlights page (P5-02D §12/§13):
 *  - current highlights open the Knowledge Point Reader (top);
 *  - historical highlights show 历史内容 / 当前课程中不可用 and NEVER navigate
 *    (§14 hard gate);
 *  - every highlight (current or historical) can be un-highlighted, which
 *    updates the list and the overview count through the repository flow.
 */
@Composable
fun HighlightsScreen(
    onBack: () -> Unit,
    onOpenKnowledgePoint: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HighlightsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth().fillMaxHeight()
                .testTag("highlights_screen")
                ,
            contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.MD),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                    LearningToolsPageHeader(
                        title = "高亮",
                        onBack = onBack,
                        backTestTag = "highlights_back",
                    )
                    LearningToolsPageSubtitle("你标注过的段落")
                }
            }
            if (state.items.isEmpty()) {
                item {
                    EmptyState(
                        icon = com.jason.agentgym.core.ui.components.AppIcons.Book,
                        title = "暂无高亮",
                        description = "在知识点阅读页点击标注 > 高亮此段，就会出现在这里",
                        modifier = Modifier.testTag("highlights_empty"),
                    )
                }
            } else {
                items(state.items, key = { it.blockId }) { item ->
                    HighlightCard(
                        item = item,
                        onOpen = { onOpenKnowledgePoint(item.knowledgePointId, item.blockId) },
                        onRemove = { viewModel.removeHighlight(item.blockId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HighlightCard(
    item: HighlightItem,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val isCurrent = item.isCurrentAnchorAvailable
    SavedItemSurface(Modifier.fillMaxWidth().testTag("highlight_item_${item.blockId}")
        , current = isCurrent, onOpen = onOpen) {
        Surface(color = AgentGymThemeTokens.colors.annotationBackground, shape = MaterialTheme.shapes.small) {
            Text(item.blockTextSnapshot, style = AppTextStyles.body, color = AgentGymThemeTokens.colors.textPrimary,
                modifier = Modifier.padding(Spacing.S12).testTag("highlight_text_${item.blockId}"))
        }
        SavedItemContext(item.knowledgePointTitleSnapshot, isCurrent)
        Text(item.cardTitleSnapshot, style = AppTextStyles.metadata, color = AgentGymThemeTokens.colors.textSecondary)
        if (!isCurrent) HistoricalContentLabels(Modifier.testTag("highlight_historical_${item.blockId}"))
        Text("高亮于 ${formatLearningToolsTime(item.updatedAt)}", style = AppTextStyles.caption, color = AgentGymThemeTokens.colors.textSecondary)
        InlineActionButton("取消高亮", onRemove, Modifier.testTag("highlight_remove_${item.blockId}"))
    }
}
