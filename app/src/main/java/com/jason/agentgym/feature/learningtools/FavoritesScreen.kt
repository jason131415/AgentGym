package com.jason.agentgym.feature.learningtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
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
import com.jason.agentgym.domain.model.FavoriteItem

/**
 * Favorites page (P5-02D §8/§9):
 *  - current favorites open the Knowledge Point Reader (top);
 *  - historical favorites show 历史内容 / 当前课程中不可用 and NEVER navigate
 *    (hard gate: isCurrentAnchorAvailable, §14);
 *  - every item (current or historical) can be un-favorited, which updates the
 *    list and the overview count through the repository flow.
 */
@Composable
fun FavoritesScreen(
    onBack: () -> Unit,
    onOpenKnowledgePoint: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth().fillMaxHeight()
                .testTag("favorites_screen")
                ,
            contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.MD),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                    LearningToolsPageHeader(
                        title = "收藏",
                        onBack = onBack,
                        backTestTag = "favorites_back",
                    )
                    LearningToolsPageSubtitle("收藏的知识点")
                }
            }
            if (state.items.isEmpty()) {
                item {
                    EmptyState(
                        icon = com.jason.agentgym.core.ui.components.AppIcons.Book,
                        title = "暂无收藏",
                        description = "在知识点阅读页点击收藏，就会出现在这里",
                        modifier = Modifier.testTag("favorites_empty"),
                    )
                }
            } else {
                items(state.items, key = { it.knowledgePointId }) { item ->
                    FavoriteCard(
                        item = item,
                        onOpen = { onOpenKnowledgePoint(item.knowledgePointId) },
                        onRemove = { viewModel.removeFavorite(item.knowledgePointId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteCard(
    item: FavoriteItem,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val isCurrent = item.isCurrentAnchorAvailable
    SavedItemSurface(Modifier.fillMaxWidth().testTag("favorite_item_${item.knowledgePointId}")
        , current = isCurrent, onOpen = onOpen) {
        SavedItemContext(item.knowledgePointTitleSnapshot, isCurrent)
        val context = listOfNotNull(item.chapterTitleSnapshot, item.sectionTitleSnapshot).joinToString(" / ")
        if (context.isNotBlank()) Text(context, style = AppTextStyles.metadata, color = AgentGymThemeTokens.colors.textSecondary)
        if (!isCurrent) HistoricalContentLabels(Modifier.testTag("favorite_historical_${item.knowledgePointId}"))
        Text("收藏于 ${formatLearningToolsTime(item.updatedAt)}", style = AppTextStyles.caption, color = AgentGymThemeTokens.colors.textSecondary)
        InlineActionButton("取消收藏", onRemove, Modifier.testTag("favorite_remove_${item.knowledgePointId}"))
    }
}
