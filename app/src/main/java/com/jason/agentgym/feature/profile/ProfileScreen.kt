package com.jason.agentgym.feature.profile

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
import com.jason.agentgym.core.datastore.ThemeMode
import com.jason.agentgym.core.ui.components.*
import com.jason.agentgym.core.ui.theme.*

@Composable
fun ProfileScreen(
    modifier: Modifier = Modifier,
    onOpenAbout: () -> Unit = {},
    onOpenLearningTools: () -> Unit = {},
    themeViewModel: ThemeViewModel = hiltViewModel(),
    profileViewModel: ProfileViewModel = hiltViewModel(),
) {
    val themeMode by themeViewModel.themeMode.collectAsStateWithLifecycle()
    val stats by profileViewModel.stats.collectAsStateWithLifecycle()
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth().fillMaxHeight()
                .testTag("profile_screen"),
            contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.MD),
        ) {
            item { ScreenHeader("我的", "学习积累与资料") }
            item { SectionHeader("学习概览", modifier = Modifier.testTag("profile_overview_header")) }
            val value = stats
            if (value == null) {
                item { LoadingState("正在加载学习统计…") }
            } else {
                item {
                    ProfileSurface(Modifier.testTag("profile_overview")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.MD)) {
                            CompactMetric("${value.completedKnowledgePoints} / ${value.totalKnowledgePoints}", "阅读完成", Modifier.weight(1f).testTag("profile_stats"))
                            CompactMetric("${value.averageMastery} / 100", "平均掌握度", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.MD)) {
                            CompactMetric("${value.highMasteryKnowledgePoints} / ${value.totalKnowledgePoints}", "高掌握度知识点", Modifier.weight(1f))
                            CompactMetric(formatStudyDuration(value.totalStudyDurationMillis), "累计学习时长", Modifier.weight(1f))
                        }
                    }
                }
            }
            item { ProfileEntry("学习工具", "收藏、笔记、高亮与搜索", "profile_learning_tools", onOpenLearningTools) }
            item { SectionHeader("训练表现", modifier = Modifier.testTag("profile_training_header")) }
            if (value != null) {
                item {
                    ProfileSurface(Modifier.testTag("profile_stats")) {
                        StatsSection("随堂练习", listOf("已答 ${value.checkpointAnsweredCount} 题",
                            value.checkpointAccuracyPercent?.let { "正确率 ${it}%" } ?: "暂无作答"))
                        HorizontalDivider(color = AgentGymThemeTokens.colors.borderSubtle)
                        StatsSection("错题复习", listOf("当前复习任务 ${value.activeReviewSchedules}",
                            "已完成复习周期 ${value.completedReviewCycles}"))
                    }
                }
            }
            item {
                ProfileSurface(Modifier.testTag("profile_theme")) {
                    Text("主题", style = AppTextStyles.sectionTitle)
                    ThemeMode.entries.forEach { mode ->
                        val interactions = remember { MutableInteractionSource() }
                        val pressed by interactions.collectIsPressedAsState()
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .then(if (pressed) Modifier.border(2.dp, AgentGymThemeTokens.colors.focus, MaterialTheme.shapes.medium) else Modifier)
                            .clickable(interactionSource = interactions, indication = null) { themeViewModel.setThemeMode(mode) },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = themeMode == mode, onClick = null)
                            Text(mode.label(), style = AppTextStyles.bodyCompact, modifier = Modifier.padding(start = Spacing.SM))
                        }
                    }
                }
            }
            item { ProfileEntry("关于", null, "profile_about", onOpenAbout) }
        }
    }
}

@Composable
private fun ProfileSurface(modifier: Modifier = Modifier, pressed: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card),
        border = BorderStroke(if (pressed) 2.dp else 1.dp, if (pressed) AgentGymThemeTokens.colors.focus else AgentGymThemeTokens.colors.borderSubtle)) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.MD), content = content)
    }
}

@Composable
private fun CompactMetric(value: String, label: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        Text(value, style = AppTextStyles.metric)
        Text(label, style = AppTextStyles.bodyCompact, color = AgentGymThemeTokens.colors.textSecondary)
    }
}

@Composable
private fun ProfileEntry(title: String, subtitle: String?, tag: String, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    ProfileSurface(Modifier.clickable(interactionSource = interactions, indication = null, onClick = onClick).testTag(tag), pressed) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                Text(title, style = AppTextStyles.cardTitle)
                subtitle?.let { Text(it, style = AppTextStyles.supporting, color = AgentGymThemeTokens.colors.textSecondary) }
            }
            Icon(AppIcons.ChevronRight, contentDescription = null, tint = AgentGymThemeTokens.colors.textSecondary, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun StatsSection(title: String, lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        Text(title, style = AppTextStyles.cardTitle)
        lines.forEach { Text(it, style = AppTextStyles.bodyCompact) }
    }
}
private fun formatStudyDuration(millis: Long): String {
    val minutes = millis.coerceAtLeast(0) / 60_000
    val hours = minutes / 60
    return if (hours == 0L) "${minutes} 分钟" else "${hours} 小时 ${minutes % 60} 分钟"
}
private fun ThemeMode.label(): String = when (this) {
    ThemeMode.SYSTEM -> "跟随系统"
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.DARK -> "深色"
}
