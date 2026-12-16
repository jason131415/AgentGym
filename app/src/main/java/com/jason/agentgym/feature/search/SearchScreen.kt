package com.jason.agentgym.feature.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.*
import com.jason.agentgym.core.ui.theme.*
import com.jason.agentgym.domain.model.LearningSearchResult
import com.jason.agentgym.domain.model.LearningSearchResultType
import com.jason.agentgym.feature.learningtools.LearningToolsPageHeader

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenResult: (LearningSearchResult) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    SearchContent(query, results, viewModel::updateQuery, onBack, onOpenResult, modifier)
}

/** State renderer; the existing ViewModel owns query, debounce, ranking and retention. */
@Composable
internal fun SearchContent(
    query: String, results: SearchResults, onQueryChange: (String) -> Unit,
    onBack: () -> Unit, onOpenResult: (LearningSearchResult) -> Unit, modifier: Modifier = Modifier,
) {
    val colors = AgentGymThemeTokens.colors
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth().fillMaxHeight()
            .testTag("search_screen").padding(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.MD)) {
            LearningToolsPageHeader("搜索", onBack, "search_back")
            OutlinedTextField(value = query, onValueChange = onQueryChange,
                label = { Text("搜索课程与笔记") }, singleLine = true,
                textStyle = AppTextStyles.body, shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = colors.borderControl,
                    focusedBorderColor = colors.focus, unfocusedLabelColor = colors.textSecondary,
                    focusedLabelColor = colors.actionText),
                modifier = Modifier.fillMaxWidth().testTag("search_input"))
            when {
                query.trim().isEmpty() -> EmptyState(AppIcons.Search, "输入关键词搜索课程与笔记",
                    "查找知识点、学习卡、正文或笔记", modifier = Modifier.testTag("search_empty_prompt"))
                results.query != query.trim() -> LoadingState("正在搜索…", Modifier.testTag("search_loading"))
                results.items.isEmpty() -> EmptyState(AppIcons.Search, "未找到相关内容",
                    "试试更短或不同的关键词", modifier = Modifier.testTag("search_no_results"))
                else -> LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("search_results"),
                    verticalArrangement = Arrangement.spacedBy(Spacing.S12), contentPadding = PaddingValues(bottom = Spacing.LG)) {
                    items(results.items, key = { it.stableResultId }) { result ->
                        val interactions = remember { MutableInteractionSource() }
                        val pressed by interactions.collectIsPressedAsState()
                        Card(Modifier.fillMaxWidth().testTag("search_result_${result.stableResultId}")
                            .then(if (result.isCurrentAnchorAvailable) Modifier.clickable(interactionSource = interactions, indication = null) { onOpenResult(result) } else Modifier),
                            colors = CardDefaults.cardColors(containerColor = colors.card), border = BorderStroke(if (pressed) 2.dp else 1.dp, if (pressed) colors.focus else colors.borderSubtle)) {
                            Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                                StatusChip(when (result.type) {
                                    LearningSearchResultType.KNOWLEDGE_POINT -> "知识点"
                                    LearningSearchResultType.CARD -> "学习卡"
                                    LearningSearchResultType.CONTENT_BLOCK -> "正文"
                                    LearningSearchResultType.NOTE -> "笔记"
                                }, color = colors.textSecondary, container = colors.surfaceSubtle)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                                    Text(result.knowledgePointTitle, style = AppTextStyles.cardTitle, modifier = Modifier.weight(1f))
                                    if (result.isCurrentAnchorAvailable) Icon(AppIcons.ChevronRight, null, tint = colors.textSecondary, modifier = Modifier.size(24.dp).testTag("search_chevron_${result.stableResultId}"))
                                }
                                Text(result.contextText, style = AppTextStyles.metadata, color = colors.textSecondary)
                                Text(result.snippet, style = AppTextStyles.bodyCompact)
                                if (!result.isCurrentAnchorAvailable) Text("历史内容 · 当前课程中不可用", style = AppTextStyles.supporting, color = colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
