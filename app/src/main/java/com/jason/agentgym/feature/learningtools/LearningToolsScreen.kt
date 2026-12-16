package com.jason.agentgym.feature.learningtools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.core.ui.theme.*

@Composable
fun LearningToolsScreen(
    onBack: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenHighlights: () -> Unit,
    onOpenSearch: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: LearningToolsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth().fillMaxHeight().testTag("learning_tools_screen"),
            contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.MD)) {
            item { LearningToolsPageHeader("学习工具", onBack, "learning_tools_back") }
            item {
                Surface(shape = MaterialTheme.shapes.medium, color = AgentGymThemeTokens.colors.card,
                    border = BorderStroke(1.dp, AgentGymThemeTokens.colors.borderSubtle)) {
                    Column {
                        ToolRow("收藏", "保存想再读的知识点", state.favoriteCount, onOpenFavorites, "learning_tools_favorites")
                        ToolDivider()
                        ToolRow("笔记", "记录阅读中的想法", state.noteCount, onOpenNotes, "learning_tools_notes")
                        ToolDivider()
                        ToolRow("高亮", "标记需要回看的正文", state.highlightCount, onOpenHighlights, "learning_tools_highlights")
                        ToolDivider()
                        ToolRow("搜索", "查找课程与笔记", null, onOpenSearch, "learning_tools_search")
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolDivider() { HorizontalDivider(Modifier.padding(horizontal = Spacing.MD), color = AgentGymThemeTokens.colors.borderSubtle) }

@Composable
private fun ToolRow(title: String, purpose: String, count: Int?, onClick: () -> Unit, tag: String) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)
        .then(if (pressed) Modifier.border(2.dp, AgentGymThemeTokens.colors.focus, MaterialTheme.shapes.medium) else Modifier)
        .clickable(interactionSource = interactions, indication = null, onClick = onClick).testTag(tag)
        .padding(horizontal = Spacing.MD, vertical = Spacing.S12),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
            Text(title, style = AppTextStyles.cardTitle)
            Text(purpose, style = AppTextStyles.supporting, color = AgentGymThemeTokens.colors.textSecondary)
        }
        count?.let { Text(it.toString(), style = AppTextStyles.metadata, color = AgentGymThemeTokens.colors.textSecondary,
            modifier = Modifier.testTag("${tag}_count")) }
        Icon(AppIcons.ChevronRight, contentDescription = null, tint = AgentGymThemeTokens.colors.textSecondary, modifier = Modifier.size(24.dp))
    }
}
