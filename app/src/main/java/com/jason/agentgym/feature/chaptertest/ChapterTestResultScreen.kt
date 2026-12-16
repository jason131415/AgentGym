package com.jason.agentgym.feature.chaptertest

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.AgentGymTopBar
import com.jason.agentgym.core.ui.components.PrimaryActionButton
import com.jason.agentgym.core.ui.components.SecondaryActionButton
import com.jason.agentgym.core.ui.components.InlineActionButton
import com.jason.agentgym.core.ui.components.FeedbackBanner
import com.jason.agentgym.core.ui.components.SectionHeader
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.ChapterTestQuestionResult
import com.jason.agentgym.domain.model.QuestionSourceRef

/**
 * Chapter Test Result (P4-01 §25): hero score + pass, 正确 x / y, up to 3 weak
 * knowledge points (each relearnable), and the full per-question breakdown —
 * ALL rendered from the frozen attempt snapshot, never from the live question
 * table. 重新测试 creates a brand-new attempt.
 */
@Composable
fun ChapterTestResultScreen(
    attemptId: String,
    onBack: () -> Unit,
    onRetake: () -> Unit,
    onRelearn: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChapterTestResultViewModel = hiltViewModel(),
) {
    LaunchedEffect(attemptId) {
        viewModel.initialize(attemptId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val visibleState = when (val current = state) {
        is ChapterTestResultUiState.Ready ->
            if (current.result.attempt.id == attemptId) current else ChapterTestResultUiState.Loading
        else -> current
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("chapter_test_result_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = Spacing.ContentMaxWidth)
                .fillMaxWidth()
                .fillMaxHeight()
                .testTag("chapter_test_result_list"),
            contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.MD),
        ) {
            item {
                AgentGymTopBar("章节测试结果", onBack)
            }
            when (val s = visibleState) {
                ChapterTestResultUiState.Loading -> item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.MD),
                    ) {
                        CircularProgressIndicator()
                        Text("正在生成结果…", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                is ChapterTestResultUiState.Error -> item {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card)) {
                        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                            Text("结果不可用", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                            Text(s.message, style = MaterialTheme.typography.bodyMedium)
                            InlineActionButton("返回", onBack)
                        }
                    }
                }

                is ChapterTestResultUiState.Ready -> {
                    item {
                        ResultHero(s.result)
                    }
                    item {
                        PrimaryActionButton("重新测试", onRetake,
                            modifier = Modifier.fillMaxWidth().testTag("chapter_test_retake"))
                    }
                    item {
                        ResultWeakPoints(s.result, onRelearn = onRelearn)
                    }
                    item {
                        ResultQuestionList(s, onRelearn = onRelearn)
                    }
                }
            }
        }
    }
}

/** Hero: score + pass + 正确 x / y. */
@Composable
private fun ResultHero(result: com.jason.agentgym.domain.model.ChapterTestResult) {
    val attempt = result.attempt
    val score = attempt.scorePercent
    val passed = attempt.passed
    Card(
        Modifier.fillMaxWidth(),
        // Hero tint follows the pass line (P4-01 §18: >= 80 = 通过).
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(Spacing.MD),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            Text(
                text = "$score 分",
                style = AppTextStyles.display,
                color = if (passed == true) {
                    AgentGymThemeTokens.colors.success
                } else {
                    AgentGymThemeTokens.colors.error
                },
                modifier = Modifier.testTag("chapter_test_score"),
            )
            Text(
                text = when (passed) {
                    true -> "通过"
                    false -> "未通过"
                    null -> "未完成"
                },
                style = AppTextStyles.sectionTitle,
                color = if (passed == true) {
                    AgentGymThemeTokens.colors.success
                } else {
                    AgentGymThemeTokens.colors.error
                },
                modifier = Modifier.testTag(if (passed == true) "chapter_test_passed" else "chapter_test_failed"),
            )
            Text(
                text = "答对 ${attempt.correctCount} / ${attempt.totalQuestions}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "80 分通过 · 每题等权",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Up to 3 weak knowledge points, each relearnable (P4-01 §21 / §25). */
@Composable
private fun ResultWeakPoints(
    result: com.jason.agentgym.domain.model.ChapterTestResult,
    onRelearn: (String) -> Unit,
) {
    if (result.weakKnowledgePoints.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        SectionHeader("薄弱知识点")
        result.weakKnowledgePoints.forEach { weak ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card)) {
                Column(
                    Modifier.padding(Spacing.MD),
                    verticalArrangement = Arrangement.spacedBy(Spacing.SM),
                ) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                        Text(
                            text = weak.title ?: "历史知识点（${weak.knowledgePointId}）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "答错 ${weak.missCount} 次",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SecondaryActionButton("重新学习", { onRelearn(weak.knowledgePointId) },
                        modifier = Modifier.testTag("chapter_test_relearn_${weak.knowledgePointId}"))
                }
            }
        }
    }
}

/** Full per-question breakdown, rendered from the attempt snapshot. */
@Composable
private fun ResultQuestionList(
    state: ChapterTestResultUiState.Ready,
    onRelearn: (String) -> Unit,
) {
    val context = LocalContext.current
    val titles = state.knowledgePointTitles
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.MD)) {
        SectionHeader("逐题结果")
        state.result.questionResults.forEachIndexed { index, q ->
            QuestionResultCard(
                index = index,
                q = q,
                titles = titles,
                context = context,
                onRelearn = onRelearn,
            )
        }
    }
}

@Composable
private fun QuestionResultCard(
    index: Int,
    q: ChapterTestQuestionResult,
    titles: Map<String, String>,
    context: android.content.Context,
    onRelearn: (String) -> Unit,
) {
    val textById = q.snapshot.options.associate { it.optionId to it.text }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card)) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.MD)) {
            FeedbackBanner(q.isCorrect)
            Text("第 ${index + 1} 题 · ${q.snapshot.type.displayLabel} · ${q.snapshot.difficulty.displayLabel}",
                style = AppTextStyles.metadata, color = AgentGymThemeTokens.colors.textSecondary)
            q.snapshot.scenarioContext?.takeIf { it.isNotBlank() }?.let { scenario ->
                Text(
                    text = scenario,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(q.snapshot.stem, style = AppTextStyles.question, modifier = Modifier.testTag("chapter_test_result_stem_${q.snapshot.questionId}"))
            ResultAnswerLine(
                label = "你的答案",
                texts = q.selectedOptionIds.mapNotNull { textById[it] },
                correct = q.isCorrect,
            )
            ResultAnswerLine(
                label = "正确答案",
                texts = q.correctOptionIds.mapNotNull { textById[it] },
                correct = true,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("答案解析", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(q.snapshot.explanation, style = AppTextStyles.body, modifier = Modifier.testTag("chapter_test_explanation_${q.snapshot.questionId}"))
            if (q.snapshot.knowledgePointIds.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                    Text(
                        text = "关联知识点",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    q.snapshot.knowledgePointIds.forEach { kpId ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(Spacing.SM),
                        ) {
                            Text(
                                text = titles[kpId] ?: "历史知识点（$kpId）",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AgentGymThemeTokens.colors.textPrimary,
                            )
                            SecondaryActionButton("重新学习", { onRelearn(kpId) },
                                modifier = Modifier.testTag("chapter_test_relearn_$kpId"))
                        }
                    }
                }
            }
            if (q.snapshot.sourceRefs.isNotEmpty()) {
                ResultSourceRefs(q.snapshot.sourceRefs, context)
            }
        }
    }
}

@Composable
private fun ResultAnswerLine(label: String, texts: List<String>, correct: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (texts.isEmpty()) {
            Text("（未作答）", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            texts.forEach { text ->
                Text(
                    text = "•  $text",
                    style = AppTextStyles.body,
                    color = if (correct) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun ResultSourceRefs(refs: List<QuestionSourceRef>, context: android.content.Context) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("教材出处", style = AppTextStyles.cardTitle)
        refs.forEach { ref ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                Text(
                    text = ref.headingPath.joinToString(" > "),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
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
                ref.url?.let { url ->
                    InlineActionButton("查看 GitHub 原文",
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun lineRangeLabel(ref: QuestionSourceRef): String {
    val start = ref.lineStart
    val end = ref.lineEnd
    return when {
        start != null && end != null -> "Lines $start–$end"
        start != null -> "Line $start"
        else -> ""
    }
}
