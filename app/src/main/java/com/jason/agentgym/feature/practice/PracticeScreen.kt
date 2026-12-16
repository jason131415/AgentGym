package com.jason.agentgym.feature.practice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.core.ui.components.PrimaryActionButton
import com.jason.agentgym.core.ui.components.SecondaryActionButton
import com.jason.agentgym.core.ui.components.ScreenHeader
import com.jason.agentgym.core.ui.components.StatusChip
import androidx.compose.ui.unit.dp
import com.jason.agentgym.domain.model.ChapterTestOverview
import com.jason.agentgym.domain.model.ChapterTestState
import com.jason.agentgym.domain.model.KnowledgePointPracticeSummary

/**
 * Practice tab (P1-04 §40): real practice entry list replacing the P1-01/02/03
 * placeholder. One row per knowledge point:
 *
 *   智能体的四个基本要素  2 题  正确率 50% · 已答 5 题  [开始练习]
 *   传统智能体的演进      1 题  练习进行中               [继续练习]
 *   （无题时）           0 题  暂无练习题               [暂无练习题]
 *
 * The accuracy label is 练习表现 (based ONLY on submitted UserAnswer), never
 * mastery. All data comes from Room via [PracticeViewModel]; the UI never
 * touches DAOs and never parses JSON.
 */
@Composable
fun PracticeScreen(
    onStartPractice: (String) -> Unit,
    onOpenChapterTest: (String) -> Unit,
    onOpenWrongHistory: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PracticeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val chapterTestOverviews by viewModel.chapterTestOverviews.collectAsStateWithLifecycle()
    val wrongHistory by viewModel.wrongHistory.collectAsStateWithLifecycle()
    val randomOverview by viewModel.randomOverview.collectAsStateWithLifecycle()
    val palette = AgentGymThemeTokens.colors

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth().fillMaxHeight()
                .testTag("practice_screen")
                .padding(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.S12),
        ) {
            item {
                ScreenHeader("练习", "主动检验理解，练习表现不等于掌握度")
            }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("random_practice_entry"),
                    color = palette.card,
                    contentColor = palette.textPrimary,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, palette.borderSubtle),
                ) {
                    Column(Modifier.fillMaxWidth().padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                        Text("随机练习", style = AppTextStyles.taskTitle)
                        Text("从全课程随堂题中随机抽取 10 题", style = AppTextStyles.bodyCompact, color = palette.textSecondary)
                        val overview = randomOverview
                        Text(
                            overview?.inProgressSessionId?.let { "进行中 ${(overview.currentQuestionIndex ?: 0) + 1} / ${overview.totalQuestions ?: 10}" }
                                ?: "题库 ${overview?.eligibleQuestionCount ?: 0} 题 · 每组 ${overview?.targetQuestionCount ?: 10} 题",
                            modifier = Modifier.testTag("random_practice_pool"),
                            style = AppTextStyles.metadata,
                            color = palette.textSecondary,
                        )
                        PrimaryActionButton(
                            text = if (overview?.inProgressSessionId != null) "继续随机练习" else "开始随机练习",
                            onClick = { viewModel.startRandomPractice(onStartPractice) },
                            enabled = (overview?.eligibleQuestionCount ?: 0) > 0,
                            modifier = Modifier.fillMaxWidth().testTag(
                                if (overview?.inProgressSessionId != null) "random_practice_resume" else "random_practice_start",
                            ),
                        )
                    }
                }
            }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = palette.card,
                    contentColor = palette.textPrimary,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onOpenWrongHistory)
                            .testTag("wrong_history_entry").padding(horizontal = Spacing.MD, vertical = Spacing.S12),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
                    ) {
                        Icon(AppIcons.Error, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(24.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                            Text("错题历史", style = AppTextStyles.cardTitle)
                            Text(
                                wrongHistory?.takeIf { it.wrongEventCount > 0 }?.let {
                                    "错题记录 ${it.wrongEventCount} 次 · 涉及 ${it.uniqueQuestionCount} 道题"
                                } ?: "暂无错题记录",
                                modifier = Modifier.testTag("wrong_history_summary"),
                                style = AppTextStyles.bodyCompact,
                                color = palette.textSecondary,
                            )
                            Text(
                                if ((wrongHistory?.wrongEventCount ?: 0) > 0) "记录每一次答错，不随复习完成消失" else "练习与测试中的错题会保留在这里",
                                style = AppTextStyles.caption,
                                color = palette.textSecondary,
                            )
                        }
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(24.dp))
                    }
                }
            }
            when (val state = uiState) {
                PracticeTabUiState.Loading -> item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.MD),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "正在加载练习…",
                            style = AppTextStyles.supporting,
                            color = palette.textSecondary,
                        )
                    }
                }

                is PracticeTabUiState.Error -> item {
                    Text(
                        text = state.message,
                        style = AppTextStyles.supporting,
                        color = palette.error,
                    )
                }

                is PracticeTabUiState.Ready -> {
                    // P4-01 §26: 章节测试 section (one Chapter Test Card per chapter)
                    // sits ABOVE the per-KP CHECKPOINT list. AG-BEG-02: chapters
                    // without a chapter test (NoTest) are hidden entirely so the
                    // beginner pilot pack shows no dead 章节测试 entries.
                    if (chapterTestOverviews.any { it.state != ChapterTestState.NoTest }) {
                        item {
                            Column(Modifier.padding(top = Spacing.S12), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                                Text(
                                    text = "章节测试",
                                    style = AppTextStyles.sectionTitle,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "跨知识点综合测试，80 分通过",
                                    style = AppTextStyles.bodyCompact,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        items(chapterTestOverviews, key = { it.chapterId }) { overview ->
                            ChapterTestCard(overview, onClick = { onOpenChapterTest(overview.chapterId) })
                        }
                    }
                    item {
                        Text(
                            "各章节随堂练习",
                            style = AppTextStyles.sectionTitle,
                            color = palette.textPrimary,
                            modifier = Modifier.padding(top = Spacing.S12),
                        )
                    }
                    state.chapters.forEach { chapter ->
                        item(key = "chapter_${chapter.chapterId}") {
                            ChapterPracticeHeader(chapter.title)
                        }
                        items(
                            items = chapter.knowledgePoints,
                            key = { it.knowledgePointId },
                        ) { summary ->
                            KnowledgePointPracticeRow(
                                summary = summary,
                                onStart = {
                                    viewModel.startPractice(summary.knowledgePointId, onStarted = onStartPractice)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterPracticeHeader(title: String) {
    Column(Modifier.padding(top = Spacing.S12), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        Text(
            text = title,
            style = AppTextStyles.sectionTitle,
            color = AgentGymThemeTokens.colors.textPrimary,
        )
        Text(
            text = "按知识点检验当前理解",
            style = AppTextStyles.caption,
            color = AgentGymThemeTokens.colors.textSecondary,
        )
    }
}

@Composable
private fun KnowledgePointPracticeRow(
    summary: KnowledgePointPracticeSummary,
    onStart: () -> Unit,
) {
    val palette = AgentGymThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = when {
            summary.hasInProgressSession -> MaterialTheme.colorScheme.primaryContainer
            summary.questionCount == 0 -> palette.surfaceSubtle
            else -> palette.card
        },
        contentColor = palette.textPrimary,
        border = if (summary.hasInProgressSession) BorderStroke(2.dp, palette.focus) else BorderStroke(1.dp, palette.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.MD, vertical = Spacing.S12)
                .testTag("practice_kp_${summary.knowledgePointId}"),
            verticalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            Text(text = summary.title, style = AppTextStyles.cardTitle, color = palette.textPrimary)
            Text(
                text = "${summary.questionCount} 题",
                style = AppTextStyles.metadata,
                color = if (summary.hasInProgressSession) MaterialTheme.colorScheme.onPrimaryContainer else palette.textSecondary,
            )
            Text(
                text = if (summary.hasInProgressSession) {
                    "练习进行中"
                } else {
                    summary.historyLabel
                },
                style = AppTextStyles.bodyCompact,
                color = if (summary.hasInProgressSession) MaterialTheme.colorScheme.onPrimaryContainer else palette.textSecondary,
                modifier = Modifier.testTag("practice_history_${summary.knowledgePointId}"),
            )
            when {
                summary.questionCount == 0 -> SecondaryActionButton(
                    text = "暂无练习题",
                    onClick = {},
                    enabled = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("practice_no_questions_${summary.knowledgePointId}"),
                )

                summary.hasInProgressSession -> PrimaryActionButton(
                    text = "继续练习",
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("practice_resume_${summary.knowledgePointId}"),
                )

                else -> SecondaryActionButton(
                    text = "开始练习",
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("practice_start_${summary.knowledgePointId}"),
                )
            }
        }
    }
}

@Composable
private fun ChapterTestCard(overview: ChapterTestOverview, onClick: () -> Unit) {
    val palette = AgentGymThemeTokens.colors
    val (label, container, contentColor) = when (val state = overview.state) {
        ChapterTestState.NoTest -> Triple("暂无章节测试", palette.surfaceSubtle, palette.textSecondary)
        is ChapterTestState.Locked -> Triple(
            "未解锁 · ${state.readingCompleted} / ${state.readingTotal}",
            palette.surfaceSubtle,
            palette.textSecondary,
        )
        ChapterTestState.Ready -> when {
            overview.inProgressAttemptId != null -> Triple(
                "进行中 ${overview.inProgressQuestionIndex?.plus(1) ?: 1} / ${overview.questionCount}",
                palette.infoContainer,
                palette.info,
            )
            overview.passedEver -> Triple(
                "已通过 ${overview.bestScore ?: 0} 分",
                palette.successContainer,
                palette.success,
            )
            overview.attemptCount > 0 -> Triple(
                "未通过 ${overview.bestScore ?: 0} 分",
                palette.errorContainer,
                palette.error,
            )
            else -> Triple("可开始", palette.surfaceSubtle, palette.textSecondary)
        }
    }
    Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = palette.card, contentColor = palette.textPrimary) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .heightIn(min = 64.dp)
                .padding(horizontal = Spacing.MD, vertical = Spacing.S12)
                .testTag("chapter_test_entry_${overview.chapterId}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                Text(
                    text = overview.chapterTitle,
                    style = AppTextStyles.cardTitle,
                    color = palette.textPrimary,
                )
                Text(
                    text = "${overview.questionCount} 道题 · 80 分通过",
                    style = AppTextStyles.metadata,
                    color = palette.textSecondary,
                )
                StatusChip(label, color = contentColor, container = container)
            }
            Icon(AppIcons.ChevronRight, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(24.dp))
        }
    }
}
