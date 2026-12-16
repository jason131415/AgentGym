package com.jason.agentgym.feature.chaptertest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.StatusChip
import com.jason.agentgym.core.ui.components.AgentGymTopBar
import com.jason.agentgym.core.ui.components.PrimaryActionButton
import com.jason.agentgym.core.ui.components.SecondaryActionButton
import com.jason.agentgym.core.ui.components.InlineActionButton
import com.jason.agentgym.core.ui.components.FrozenProgress
import com.jason.agentgym.core.ui.components.SectionHeader
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.ChapterTestHistoryEntry
import com.jason.agentgym.domain.model.ChapterTestOverview
import com.jason.agentgym.domain.model.ChapterTestState

/**
 * Chapter Test Intro (P4-01 §23): chapter title, 章节测试, question count,
 * estimated duration, 80 分通过, current reading completion, Locked / Start /
 * Resume, latest / best score, current-version attempt count, passedEver, and
 * the full attempt history (old content versions explicitly flagged).
 */
@Composable
fun ChapterTestIntroScreen(
    chapterId: String,
    autoStart: Boolean = false,
    onBack: () -> Unit,
    onStart: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChapterTestIntroViewModel = hiltViewModel(),
) {
    LaunchedEffect(chapterId, autoStart) {
        viewModel.initialize(chapterId)
        if (autoStart) {
            viewModel.start(onStart)
        }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("chapter_test_intro_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = Spacing.ContentMaxWidth)
                .fillMaxWidth()
                .fillMaxHeight()
                .testTag("chapter_test_intro_list"),
            contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.MD),
        ) {
            item {
                AgentGymTopBar("章节测试", onBack)
            }
            when (val s = state) {
                ChapterTestIntroUiState.Loading -> item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.MD),
                    ) {
                        CircularProgressIndicator()
                        Text("正在加载…", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                is ChapterTestIntroUiState.Error -> item {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card)) {
                        Column(Modifier.padding(Spacing.LG), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                            Text("章节测试不可用", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                            Text(s.message, style = MaterialTheme.typography.bodyMedium)
                            InlineActionButton("返回", onBack)
                        }
                    }
                }

                is ChapterTestIntroUiState.Ready -> {
                    item {
                        IntroHeader(s.overview)
                    }
                    item {
                        IntroStatsCard(s.overview)
                    }
                    item {
                        IntroAction(s.overview, onStart = { viewModel.start(onStart) })
                    }
                    item {
                        IntroHistory(s.overview)
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroHeader(overview: ChapterTestOverview) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        Text(
            text = overview.chapterTitle,
            style = AppTextStyles.pageTitle,
            color = AgentGymThemeTokens.colors.textPrimary,
            modifier = Modifier.testTag("chapter_test_chapter_title"),
        )
        Text("${overview.questionCount} 道题 · 预计 ${formatEstimated(overview.estimatedSeconds)} · 80 分通过",
            style = AppTextStyles.bodyCompact, color = AgentGymThemeTokens.colors.textSecondary)

    }
}

@Composable
private fun IntroStatsCard(overview: ChapterTestOverview) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card)) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            Text(
                text = "阅读完成度 ${overview.readingCompleted} / ${overview.readingTotal}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag("chapter_test_reading_progress"),
            )
            FrozenProgress(
                progress =
                    if (overview.readingTotal == 0) 0f
                    else overview.readingCompleted.toFloat() / overview.readingTotal,
                modifier = Modifier.fillMaxWidth(),
            )
            overview.latestScore?.let { Text("最近成绩 $it 分", style = MaterialTheme.typography.bodyMedium) }
            overview.bestScore?.let { Text("最佳成绩 $it 分", style = MaterialTheme.typography.bodyMedium) }
            StatusChip(
                label = "当前版本尝试 ${overview.attemptCount} 次 · " +
                    when {
                        overview.attemptCount == 0 -> "尚未测试"
                        overview.passedEver -> "已通过"
                        else -> "未通过"
                    },
                color = when { overview.attemptCount == 0 -> AgentGymThemeTokens.colors.textSecondary
                    overview.passedEver -> AgentGymThemeTokens.colors.success
                    else -> AgentGymThemeTokens.colors.error },
                container = when { overview.attemptCount == 0 -> AgentGymThemeTokens.colors.surfaceSubtle
                    overview.passedEver -> AgentGymThemeTokens.colors.successContainer
                    else -> AgentGymThemeTokens.colors.errorContainer },
                modifier = Modifier.testTag("chapter_test_best"),
            )
        }
    }
}

@Composable
private fun IntroAction(overview: ChapterTestOverview, onStart: () -> Unit) {
    when (val state = overview.state) {
        ChapterTestState.NoTest -> {
            Text("本章暂无章节测试", style = AppTextStyles.supporting)
            SecondaryActionButton("暂无章节测试", {}, enabled = false,
                modifier = Modifier.fillMaxWidth().testTag("chapter_test_no_test"))
        }
        is ChapterTestState.Locked -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            Text("完成本章全部知识点后解锁（${state.readingCompleted} / ${state.readingTotal}）",
                style = AppTextStyles.supporting, color = AgentGymThemeTokens.colors.textSecondary,
                modifier = Modifier.testTag("chapter_test_lock_reason"))
            SecondaryActionButton("尚未解锁", {}, enabled = false,
                modifier = Modifier.fillMaxWidth().testTag("chapter_test_locked"))
        }
        ChapterTestState.Ready -> {
            val hasInProgress = overview.inProgressAttemptId != null
            PrimaryActionButton(if (hasInProgress) {
                "继续测验（${overview.inProgressQuestionIndex?.plus(1) ?: 1} / ${overview.questionCount}）"
            } else "开始章节测试", onStart,
                modifier = Modifier.fillMaxWidth().testTag(if (hasInProgress) "chapter_test_resume" else "chapter_test_start"))
        }
    }
}

@Composable
private fun IntroHistory(overview: ChapterTestOverview) {
    if (overview.history.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        SectionHeader("历史成绩")
        overview.history.forEach { entry ->
            HistoryRow(entry)
        }
    }
}

@Composable
private fun HistoryRow(entry: ChapterTestHistoryEntry) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card)) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            Text(entry.scorePercent?.let { "$it 分" } ?: "未完成", style = AppTextStyles.cardTitle)
            Text("答对 ${entry.correctCount} / ${entry.totalQuestions}", style = AppTextStyles.metadata,
                color = AgentGymThemeTokens.colors.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                val colors = AgentGymThemeTokens.colors
                StatusChip(when (entry.passed) { true -> "通过"; false -> "未通过"; null -> "进行中" },
                    color = when (entry.passed) { true -> colors.success; false -> colors.error; null -> colors.textSecondary },
                    container = when (entry.passed) { true -> colors.successContainer; false -> colors.errorContainer; null -> colors.surfaceSubtle },
                    modifier = if (entry.isCurrentVersion) Modifier.testTag("chapter_test_history_${entry.attemptId}") else Modifier)
                if (!entry.isCurrentVersion) StatusChip("历史版本", color = colors.textSecondary, container = colors.surfaceSubtle,
                    modifier = Modifier.testTag("chapter_test_history_${entry.attemptId}"))
            }
        }
    }
}

private fun formatEstimated(seconds: Int): String =
    if (seconds <= 0) "—" else "约 ${((seconds + 59) / 60)} 分钟"
