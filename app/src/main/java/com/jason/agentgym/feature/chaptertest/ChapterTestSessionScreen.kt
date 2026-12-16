package com.jason.agentgym.feature.chaptertest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.AnswerOptionCard
import com.jason.agentgym.core.ui.components.AgentGymTopBar
import com.jason.agentgym.core.ui.components.PrimaryActionButton
import com.jason.agentgym.core.ui.components.FrozenProgress
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.ChapterTestOptionSnapshot
import com.jason.agentgym.domain.model.ChapterTestStatus
import com.jason.agentgym.domain.model.PracticeJudger
import com.jason.agentgym.domain.model.QuestionType

/**
 * Chapter Test Session (P4-01 §24): immersive, one question per screen, NO
 * feedback after submit — the next question simply appears (the repository
 * advances the index in the same transaction that stores the answer). Submitted
 * questions can never be revisited or modified. Leaving via Back keeps the
 * attempt IN_PROGRESS and the Intro shows Resume.
 */
@Composable
fun ChapterTestSessionScreen(
    attemptId: String,
    onBack: () -> Unit,
    onCompleted: (String) -> Unit,
    onRelearn: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChapterTestSessionViewModel = hiltViewModel(),
) {
    LaunchedEffect(attemptId) {
        viewModel.initialize(attemptId)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val visibleState = when (val current = uiState) {
        is ChapterTestSessionUiState.Question ->
            if (current.attempt.id == attemptId) current else ChapterTestSessionUiState.Loading
        else -> current
    }

    // Fire ONCE per completed attempt: navigate to the Result with replace
    // semantics (the completed Session is removed from the stack).
    val navigated = remember(attemptId) { mutableStateOf(false) }
    LaunchedEffect(uiState) {
        val q = uiState as? ChapterTestSessionUiState.Question
        if (!navigated.value && q != null && q.attempt.id == attemptId && q.attempt.status == ChapterTestStatus.COMPLETED) {
            navigated.value = true
            onCompleted(q.attempt.id)
        }
    }

    when (val state = visibleState) {
        ChapterTestSessionUiState.Loading -> Box(
            modifier = modifier.fillMaxSize().testTag("chapter_test_session_loading"),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }

        is ChapterTestSessionUiState.Error -> Box(
            modifier = modifier.fillMaxSize().padding(Spacing.LG).testTag("chapter_test_session_error"),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                Text("章节测试不可用", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                Text(state.message, style = MaterialTheme.typography.bodyMedium)
            }
        }

        is ChapterTestSessionUiState.Question -> ChapterTestQuestionBody(
            state = state,
            onBack = onBack,
            onSelect = viewModel::selectOption,
            onSubmit = viewModel::submit,
            modifier = modifier,
        )
    }
}

@Composable
private fun ChapterTestQuestionBody(
    state: ChapterTestSessionUiState.Question,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("chapter_test_session_screen")
            .padding(horizontal = Spacing.Page),
    ) {
        // Header: 章节测试 + N / 10 + progress + type / difficulty.
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
            AgentGymTopBar("章节测试 ${state.index + 1} / ${state.total}", onBack)
            FrozenProgress((state.index + 1).toFloat() / state.total,
                modifier = Modifier.testTag("chapter_test_progress"))
            Text(if (state.question.type == QuestionType.MULTIPLE_CHOICE) "多选题 · 可多选 · ${state.question.difficulty.displayLabel}"
                else "${state.question.type.displayLabel} · ${state.question.difficulty.displayLabel}",
                style = AppTextStyles.metadata, color = AgentGymThemeTokens.colors.textSecondary,
                modifier = if (state.question.type == QuestionType.MULTIPLE_CHOICE) Modifier.testTag("chapter_test_multi_badge") else Modifier)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()).testTag("chapter_test_question_scroll")
                .padding(top = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.MD),
        ) {
            state.question.scenarioContext?.takeIf { it.isNotBlank() }?.let { scenario ->
                Surface(color = AgentGymThemeTokens.colors.surfaceSubtle, shape = MaterialTheme.shapes.medium) {
                    Text(scenario, style = AppTextStyles.bodyCompact, modifier = Modifier.padding(Spacing.MD),
                        color = AgentGymThemeTokens.colors.textSecondary)
                }
            }
            Text(state.question.stem, style = AppTextStyles.question, modifier = Modifier.testTag("chapter_test_stem"))
            state.options.forEach { option ->
                ChapterTestOptionRow(
                    option = option,
                    selected = option.optionId in state.selectedOptionIds,
                    multiSelect = state.question.type == QuestionType.MULTIPLE_CHOICE,
                    onClick = { onSelect(option.optionId) },
                )
            }
        }
        PrimaryActionButton(
            text = when { state.isSubmitting -> "正在提交…"; state.isLast -> "提交章节测试"; else -> "确认并下一题" },
            onClick = onSubmit,
            enabled = !state.isSubmitting && PracticeJudger.selectionError(state.question.type, state.selectedOptionIds) == null,
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.MD).testTag("chapter_test_submit"),
        )
    }
}

/** One full-row clickable option; touch target >= 48dp (AnswerOptionCard). */
@Composable
private fun ChapterTestOptionRow(
    option: ChapterTestOptionSnapshot,
    selected: Boolean,
    multiSelect: Boolean,
    onClick: () -> Unit,
) {
    AnswerOptionCard(
        text = option.text,
        selected = selected,
        enabled = true,
        onClick = onClick,
        modifier = Modifier.testTag("chapter_test_option_${option.optionId}"),
        leading = {
            if (multiSelect) {
                Checkbox(checked = selected, onCheckedChange = null)
            } else {
                RadioButton(selected = selected, onClick = null)
            }
        },
    )
}
