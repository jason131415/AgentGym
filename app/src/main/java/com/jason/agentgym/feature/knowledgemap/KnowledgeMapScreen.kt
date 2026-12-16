package com.jason.agentgym.feature.knowledgemap

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.R
import com.jason.agentgym.core.ui.components.SectionHeader
import com.jason.agentgym.core.ui.components.EmptyState
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.core.ui.components.MasteryBadge
import com.jason.agentgym.core.ui.components.StatusChip
import com.jason.agentgym.domain.model.KnowledgeMapNode
import com.jason.agentgym.domain.model.KnowledgeProgressStatus

@Composable
fun KnowledgeMapScreen(
    onBack: () -> Unit,
    onOpenKnowledgePoint: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: KnowledgeMapViewModel = hiltViewModel(),
) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
        modifier = Modifier.widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth().fillMaxHeight()
            .testTag("knowledge_map_screen"),
        contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
        verticalArrangement = Arrangement.spacedBy(Spacing.MD),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    val backLabel = stringResource(R.string.back)
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("knowledge_map_back").semantics { contentDescription = backLabel }) {
                        Icon(AppIcons.Back, contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                    Text("知识地图", style = AppTextStyles.pageTitle)
                }
                when (val value = snapshot) {
                    null -> Text("正在加载知识地图…")
                    else -> {
                        Text("${value.totalKnowledgePoints} 个知识点", style = AppTextStyles.cardTitle)
                        Text("平均掌握度 ${value.averageMastery} / 100", style = AppTextStyles.bodyCompact,
                            color = AgentGymThemeTokens.colors.textSecondary)
                        Text("以下连线表示课程顺序；前置关系以节点文字为准", style = MaterialTheme.typography.bodyMedium,
                            color = AgentGymThemeTokens.colors.textSecondary)
                        if (value.totalKnowledgePoints == 0) EmptyState(AppIcons.Learn, "暂无知识点", "当前课程暂无可展示的知识点")
                    }
                }
            }
        }
        snapshot?.chapters?.forEach { chapter ->
            item(key = "chapter:${chapter.chapterId}") {
                SectionHeader(chapter.title, modifier = Modifier.padding(top = Spacing.SM))
            }
            chapter.sections.forEach { section ->
                item(key = "section:${section.sectionId}") {
                    Text(section.title, style = MaterialTheme.typography.titleMedium)
                }
                section.nodes.forEach { node ->
                    item(key = node.knowledgePointId) {
                        KnowledgeMapNodeCard(node, onOpenKnowledgePoint)
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun KnowledgeMapNodeCard(node: KnowledgeMapNode, onOpen: (String) -> Unit) {
    val colors = AgentGymThemeTokens.colors
    Card(Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("map_node_${node.knowledgePointId}")
        .clickable { onOpen(node.knowledgePointId) },
        colors = CardDefaults.cardColors(containerColor = colors.card)) {
        Row(Modifier.padding(horizontal = Spacing.MD, vertical = Spacing.S12),
            horizontalArrangement = Arrangement.spacedBy(Spacing.S12)) {
        Box(Modifier.width(2.dp).height(80.dp).background(colors.borderSubtle))
        Column(Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalAlignment = Alignment.CenterVertically) {
                Text(node.title, style = AppTextStyles.cardTitle, modifier = Modifier.weight(1f))
                Icon(AppIcons.ChevronRight, contentDescription = null, tint = colors.actionText, modifier = Modifier.size(24.dp))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                StatusChip("阅读：${when (node.readingStatus) {
                    KnowledgeProgressStatus.NOT_STARTED -> "未开始"
                    KnowledgeProgressStatus.IN_PROGRESS -> "学习中"
                    KnowledgeProgressStatus.COMPLETED -> "已完成"
                }}", color = when (node.readingStatus) {
                    KnowledgeProgressStatus.NOT_STARTED -> colors.textSecondary
                    KnowledgeProgressStatus.IN_PROGRESS -> colors.info
                    KnowledgeProgressStatus.COMPLETED -> colors.success
                }, container = when (node.readingStatus) {
                    KnowledgeProgressStatus.NOT_STARTED -> colors.surfaceSubtle
                    KnowledgeProgressStatus.IN_PROGRESS -> colors.infoContainer
                    KnowledgeProgressStatus.COMPLETED -> colors.successContainer
                })
                MasteryBadge(node.masteryScore)
            }
            Text(if (node.prerequisiteTitles.isEmpty()) "起点" else "前置：${node.prerequisiteTitles.joinToString("、")}",
                style = AppTextStyles.supporting, color = colors.textSecondary)
        }
        }
    }
}
