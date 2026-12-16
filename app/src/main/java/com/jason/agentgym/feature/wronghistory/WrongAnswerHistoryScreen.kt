package com.jason.agentgym.feature.wronghistory

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.AgentGymTopBar
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.core.ui.components.EmptyState
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.WrongAnswerHistory
import com.jason.agentgym.domain.model.WrongAnswerHistoryItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WrongAnswerHistoryScreen(
    onBack: () -> Unit,
    onStartPractice: (String) -> Unit = {},
    viewModel: WrongAnswerHistoryViewModel = hiltViewModel(),
) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    WrongAnswerHistoryContent(history, onBack) { item -> viewModel.practiceCurrent(item, onStartPractice) }
}

@Composable
fun WrongAnswerHistoryContent(history: WrongAnswerHistory?, onBack: () -> Unit, onPracticeCurrent: (WrongAnswerHistoryItem) -> Unit = {}) {
    Box(Modifier.fillMaxSize().testTag("wrong_history_screen"), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth()
                .testTag("wrong_history_list"),
            contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.MD),
        ) {
            item { AgentGymTopBar("错题历史", onBack) }
            item {
                Text(
                    "记录真实答错历史，与复习计划独立",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                history == null -> item { CircularProgressIndicator() }
                history.items.isEmpty() -> item {
                    EmptyState(AppIcons.Practice, "暂无错题记录",
                        "随堂练习、复习与章节测试中的答错记录会保留在这里",
                        modifier = Modifier.testTag("wrong_history_empty"))
                }
                else -> {
                    item {
                        Text(
                            "错题记录 ${history.wrongEventCount} 次 · 涉及 ${history.uniqueQuestionCount} 道题",
                            style = AppTextStyles.bodyCompact,
                            modifier = Modifier.testTag("wrong_history_summary"),
                        )
                    }
                    items(history.items, key = { it.historyId }) { item -> HistoryCard(item, onPracticeCurrent) }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(item: WrongAnswerHistoryItem, onPracticeCurrent: (WrongAnswerHistoryItem) -> Unit) {
    Card(Modifier.fillMaxWidth().testTag("wrong_history_event_${item.historyId}"),
        colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card)) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            Text(item.contextLabel, style = AppTextStyles.metadata, color = AgentGymThemeTokens.colors.textSecondary,
                modifier = Modifier.testTag("wrong_history_source_${item.historyId}"))
            if (item.questionAvailable && item.questionStem != null) {
                Text(item.questionStem, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.testTag("wrong_history_stem_${item.historyId}"))
            } else {
                Text("题目内容暂不可用", style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.testTag("wrong_history_unavailable_${item.historyId}"))
                Text("历史答错记录仍已保留", style = AppTextStyles.supporting, color = AgentGymThemeTokens.colors.textSecondary)
            }
            item.snapshot?.let { snapshot ->
                var expanded by androidx.compose.runtime.saveable.rememberSaveable(item.historyId) { androidx.compose.runtime.mutableStateOf(false) }
                androidx.compose.material3.TextButton(onClick = { expanded = !expanded }, modifier = Modifier.testTag("history_detail_${item.historyId}")) { Text(if (expanded) "收起详情" else "查看历史详情") }
                if (expanded) {
                    Text("历史判定：答错", modifier = Modifier.testTag("history_verdict_${item.historyId}"))
                    snapshot.question.scenarioContext?.let { Text(it) }
                    snapshot.question.options.forEach { option ->
                        val label = when {
                            option.optionId in snapshot.selectedOptionIds && option.optionId in snapshot.correctOptionIds -> "已选 · 正确"
                            option.optionId in snapshot.selectedOptionIds -> "已选"
                            option.optionId in snapshot.correctOptionIds -> "正确"
                            else -> ""
                        }
                        Text("${option.text} $label")
                    }
                    Text(snapshot.question.explanation, modifier = Modifier.testTag("history_explanation_${item.historyId}"))
                    if (snapshot.provenance == "RECONSTRUCTED_LEGACY") Text("依据升级时同版本课程恢复")
                }
            }
            if (item.currentQuestionId != null) {
                androidx.compose.material3.TextButton(onClick = { onPracticeCurrent(item) }, modifier = Modifier.testTag("history_practice_${item.historyId}")) { Text("重新练习当前题目") }
            } else if (item.snapshot != null) Text("此题已退役，保留历史记录")
            Text(
                item.knowledgePointTitles.takeIf { it.isNotEmpty() }?.joinToString(" · ")
                    ?: "知识点内容已更新",
                style = AppTextStyles.supporting,
                color = AgentGymThemeTokens.colors.textSecondary,
            )
            Text(
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(item.answeredAt)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
