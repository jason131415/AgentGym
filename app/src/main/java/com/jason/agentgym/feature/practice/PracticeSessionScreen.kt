package com.jason.agentgym.feature.practice

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.core.ui.components.AnswerOptionCard
import com.jason.agentgym.core.ui.components.FeedbackBanner
import com.jason.agentgym.core.ui.components.FrozenProgress
import com.jason.agentgym.core.ui.components.InlineActionButton
import com.jason.agentgym.core.ui.components.PrimaryActionButton
import com.jason.agentgym.core.ui.components.SecondaryActionButton
import com.jason.agentgym.domain.model.PracticeJudger
import com.jason.agentgym.domain.model.PracticeSessionStatus
import com.jason.agentgym.domain.model.QuestionOption
import com.jason.agentgym.domain.model.QuestionSourceRef
import com.jason.agentgym.domain.model.QuestionType

/**
 * Practice session screen (P1-04): one question per screen, immersive
 * second-level page (bottom 5-tab bar hidden while on top).
 *
 * Flow: Question -> submit -> Explanation (same screen) -> 下一题 / 完成练习.
 * Wrong answers offer 重新学习该知识点 which PUSHES the Reader on top; Back
 * returns to THIS screen with the same explanation restored.
 *
 * SSOT for the viewed question index: the screen's `rememberSaveable`
 * `viewedIndex` below. It survives Reader push/pop AND Activity recreation
 * (and process death, via saved instance state). The ViewModel only MIRRORS
 * it through [PracticeSessionViewModel.showQuestion]; advancement (下一题)
 * always mutates the saveable value FIRST and then syncs the ViewModel, so a
 * restore can never fall back to an older question.
 */
@Composable
fun PracticeSessionScreen(
    sessionId: String,
    onBack: () -> Unit,
    onRelearn: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PracticeSessionViewModel = hiltViewModel(),
) {
    LaunchedEffect(sessionId) {
        viewModel.initialize(sessionId)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // SSOT for the viewed question index (see the composable KDoc): survives
    // Reader push/pop AND Activity recreation; the ViewModel derives Question
    // vs Explanation from whether an answer exists at that index and is kept
    // in sync via showQuestion (restore + every advancement).
    var viewedIndex by rememberSaveable(sessionId) { mutableIntStateOf(-1) }
    LaunchedEffect(uiState) {
        if (viewedIndex == -1) {
            val session = (uiState as? PracticeSessionUiState.Question)?.session
                ?: (uiState as? PracticeSessionUiState.Explanation)?.session
            if (session != null) {
                viewedIndex = if (session.status == PracticeSessionStatus.COMPLETED) {
                    session.questionIds.size
                } else {
                    session.currentQuestionIndex
                }
                viewModel.showQuestion(viewedIndex)
            }
        }
    }
    LaunchedEffect(viewedIndex) {
        if (viewedIndex >= 0) viewModel.showQuestion(viewedIndex)
    }

    when (val state = uiState) {
        PracticeSessionUiState.Loading -> PracticeLoading(modifier)
        is PracticeSessionUiState.Error -> PracticeError(message = state.message, onBack = onBack, modifier = modifier)
        is PracticeSessionUiState.Question -> PracticeQuestionBody(
            state = state,
            onBack = onBack,
            onSelect = { optionId -> viewModel.selectOption(optionId, state.question.type) },
            onSubmit = viewModel::submit,
            modifier = modifier,
        )

        is PracticeSessionUiState.Explanation -> PracticeExplanationBody(
            state = state,
            onBack = onBack,
            onRelearn = { state.knowledgePointId?.let(onRelearn) },
            // Advance the SAVEABLE index first (single source of truth), then
            // mirror it into the ViewModel. Advancing only the ViewModel (the
            // old viewModel.next()) let Activity recreation restore the stale
            // saveable value and fall back to the previous question.
            onNext = {
                val next = (viewedIndex + 1).coerceAtMost(state.total - 1)
                viewedIndex = next
                viewModel.showQuestion(next)
            },
            onFinish = viewModel::finish,
            modifier = modifier,
        )

        is PracticeSessionUiState.Completed -> PracticeCompletedBody(
            state = state,
            onBack = onBack,
            modifier = modifier,
        )
    }
}

@Composable
private fun PracticeLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("practice_loading"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(Spacing.MD))
            Text(
                text = "正在加载练习…",
                style = AppTextStyles.supporting,
                color = AgentGymThemeTokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun PracticeError(message: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.Page, vertical = Spacing.LG)
            .testTag("practice_error"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            Text(
                text = "练习不可用",
                style = AppTextStyles.cardTitle,
                color = AgentGymThemeTokens.colors.error,
            )
            Text(
                text = message,
                style = AppTextStyles.supporting,
                color = AgentGymThemeTokens.colors.textSecondary,
            )
            InlineActionButton(text = "返回", onClick = onBack)
        }
    }
}

/** Mode and position remain distinct from question type and difficulty. */
@Composable
private fun PracticeHeader(
    index: Int,
    total: Int,
    typeLabel: String,
    difficultyLabel: String,
    isReview: Boolean,
    isRandom: Boolean,
    onBack: () -> Unit,
) {
    val palette = AgentGymThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp).testTag("practice_back"),
            ) {
                Icon(AppIcons.Back, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                Text(
                    text = when {
                        isRandom -> "随机练习"
                        isReview -> "复习"
                        else -> "随堂练习"
                    },
                    style = AppTextStyles.cardTitle,
                    color = palette.textPrimary,
                    modifier = Modifier.testTag("practice_mode"),
                )
                Text(
                    text = "第 ${index + 1} / $total 题",
                    style = AppTextStyles.metadata,
                    color = palette.textSecondary,
                    modifier = Modifier.testTag("practice_question_position"),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
            Text(
                text = if (typeLabel == QuestionType.MULTIPLE_CHOICE.displayLabel) "$typeLabel · 可多选" else typeLabel,
                style = AppTextStyles.badge,
                color = palette.textPrimary,
                modifier = Modifier.testTag(
                    if (typeLabel == QuestionType.MULTIPLE_CHOICE.displayLabel) "practice_multi_badge" else "practice_question_type",
                ),
            )
            Text(
                text = "难度 $difficultyLabel",
                style = AppTextStyles.metadata,
                color = palette.textSecondary,
                modifier = Modifier.testTag("practice_difficulty"),
            )
        }
        if (total > 0) FrozenProgress(progress = (index + 1).toFloat() / total, modifier = Modifier.fillMaxWidth())
    }
}

// ---- Question (one question, one screen) ----

@Composable
private fun PracticeQuestionBody(
    state: PracticeSessionUiState.Question,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = Spacing.ContentMaxWidth)
                .fillMaxSize()
                .padding(horizontal = Spacing.Page, vertical = Spacing.MD),
        ) {
            PracticeHeader(
                index = state.index,
                total = state.total,
                typeLabel = state.question.type.displayLabel,
                difficultyLabel = state.question.difficulty.displayLabel,
                isReview = state.session.isReview,
                isRandom = state.session.isRandom,
                onBack = onBack,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .testTag("practice_session_screen")
                    .padding(top = Spacing.MD),
                verticalArrangement = Arrangement.spacedBy(Spacing.MD),
            ) {
                state.question.scenarioContext?.takeIf { it.isNotBlank() }?.let { scenario ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = AgentGymThemeTokens.colors.surfaceSubtle,
                        contentColor = AgentGymThemeTokens.colors.textPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("practice_scenario"),
                    ) {
                        Column(
                            modifier = Modifier.padding(Spacing.MD),
                            verticalArrangement = Arrangement.spacedBy(Spacing.XS),
                        ) {
                            Text(
                                text = "场景",
                                style = AppTextStyles.badge,
                            )
                            Text(
                                text = scenario,
                                style = AppTextStyles.bodyCompact,
                            )
                        }
                    }
                }
                Text(
                    text = state.question.stem,
                    style = AppTextStyles.question,
                    color = AgentGymThemeTokens.colors.textPrimary,
                    modifier = Modifier.testTag("practice_stem"),
                )
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.S12)) {
                    state.question.options.forEach { option ->
                        PracticeOptionRow(
                            option = option,
                            selected = option.optionId in state.selectedOptionIds,
                            multiSelect = state.question.type == QuestionType.MULTIPLE_CHOICE,
                            onClick = { onSelect(option.optionId) },
                        )
                    }
                }
            }
            PrimaryActionButton(
                text = if (state.isSubmitting) "正在提交…" else "提交答案",
                onClick = onSubmit,
                enabled = !state.isSubmitting &&
                    PracticeJudger.selectionError(state.question.type, state.selectedOptionIds) == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.MD)
                    .testTag("practice_submit"),
            )
        }
    }
}

/** One full-row clickable option; touch target >= 48dp (P1-04 §29). */
@Composable
private fun PracticeOptionRow(
    option: QuestionOption,
    selected: Boolean,
    multiSelect: Boolean,
    onClick: () -> Unit,
) {
    AnswerOptionCard(
        text = option.text,
        selected = selected,
        enabled = true,
        onClick = onClick,
        modifier = Modifier.testTag("practice_option_${option.optionId}"),
        leading = {
            if (multiSelect) {
                Checkbox(checked = selected, onCheckedChange = null)
            } else {
                RadioButton(selected = selected, onClick = null)
            }
        },
    )
}

// ---- Explanation (after submit; answer locked) ----

@Composable
private fun PracticeExplanationBody(
    state: PracticeSessionUiState.Explanation,
    onBack: () -> Unit,
    onRelearn: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val textById = state.question.options.associate { it.optionId to it.text }
    val palette = AgentGymThemeTokens.colors

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = Spacing.ContentMaxWidth)
                .fillMaxSize()
                .padding(horizontal = Spacing.Page, vertical = Spacing.MD),
        ) {
            PracticeHeader(
                index = state.index,
                total = state.total,
                typeLabel = state.question.type.displayLabel,
                difficultyLabel = state.question.difficulty.displayLabel,
                isReview = state.session.isReview,
                isRandom = state.session.isRandom,
                onBack = onBack,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .testTag("practice_session_screen")
                    .padding(top = Spacing.MD),
                verticalArrangement = Arrangement.spacedBy(Spacing.MD),
            ) {
                FeedbackBanner(
                    correct = state.answer.isCorrect,
                    modifier = Modifier.testTag(if (state.answer.isCorrect) "practice_result_correct" else "practice_result_wrong"),
                )
                state.question.scenarioContext?.takeIf { it.isNotBlank() }?.let { scenario ->
                    Text(
                        text = scenario,
                        style = AppTextStyles.bodyCompact,
                        color = palette.textSecondary,
                        modifier = Modifier.testTag("practice_scenario"),
                    )
                }
                Text(
                    text = state.question.stem,
                    style = AppTextStyles.question,
                    color = palette.textPrimary,
                    modifier = Modifier.testTag("practice_stem"),
                )
                AnswerLine(
                    label = "你的答案",
                    texts = state.answer.selectedOptionIds.mapNotNull { textById[it] },
                    isCorrect = state.answer.isCorrect,
                    tag = "practice_answer_yours",
                )
                AnswerLine(
                    label = "正确答案",
                    texts = state.answer.correctOptionIds.mapNotNull { textById[it] },
                    isCorrect = true,
                    tag = "practice_answer_correct",
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = palette.card,
                    contentColor = palette.textPrimary,
                ) {
                    Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                        Text("答案解析", style = AppTextStyles.sectionTitle)
                        Text(state.question.explanation, style = AppTextStyles.body,
                            modifier = Modifier.testTag("practice_explanation"))
                    }
                }
                MisconceptionSection(
                    selectedOptionIds = state.answer.selectedOptionIds,
                    options = state.question.options,
                )
                state.knowledgePointTitle?.let { title ->
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                        Text(
                            text = "相关知识点：",
                            style = AppTextStyles.metadata,
                            color = palette.textSecondary,
                        )
                        Text(
                            text = title,
                            style = AppTextStyles.cardTitle,
                            color = palette.textPrimary,
                            modifier = Modifier.testTag("practice_kp_title"),
                        )
                    }
                }
                if (!state.answer.isCorrect) {
                    SecondaryActionButton(
                        text = "重新学习该知识点",
                        onClick = onRelearn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("practice_relearn"),
                    )
                }
                if (state.question.sourceRefs.isNotEmpty()) {
                    ExplanationSourceRefs(refs = state.question.sourceRefs, context = context)
                }
            }
            PrimaryActionButton(
                // REVIEW sessions end with 完成复习, CHECKPOINT with 完成练习.
                text = when {
                    !state.isLast -> "下一题"
                    state.session.isReview -> "完成复习"
                    state.session.isRandom -> "完成随机练习"
                    else -> "完成练习"
                },
                onClick = if (state.isLast) onFinish else onNext,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.MD)
                    .testTag(if (state.isLast) "practice_finish" else "practice_next"),
            )
        }
    }
}

/**
 * AG-BEG-02: misconception explanation behind each WRONGLY selected option
 * (Content Package V1.2 option.misconception). Only rendered when the user
 * picked at least one wrong option that carries a misconception note.
 */
@Composable
private fun MisconceptionSection(
    selectedOptionIds: List<String>,
    options: List<QuestionOption>,
) {
    val wrongSelections = options.filter {
        it.optionId in selectedOptionIds && !it.isCorrect && !it.misconception.isNullOrBlank()
    }
    if (wrongSelections.isEmpty()) return
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("practice_misconception_section"),
        shape = MaterialTheme.shapes.medium,
        color = AgentGymThemeTokens.colors.surfaceSubtle,
        contentColor = AgentGymThemeTokens.colors.textPrimary,
    ) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            Text("常见误解", style = AppTextStyles.sectionTitle)
            wrongSelections.forEach { option ->
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                    Text(
                        text = "你选了：${option.text}",
                        style = AppTextStyles.bodyCompact,
                        color = AgentGymThemeTokens.colors.error,
                    )
                    Text(
                        text = option.misconception.orEmpty(),
                        style = AppTextStyles.body,
                        modifier = Modifier.testTag("practice_misconception_${option.optionId}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun AnswerLine(
    label: String,
    texts: List<String>,
    isCorrect: Boolean,
    tag: String,
) {    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        Text(
            text = label,
            style = AppTextStyles.metadata,
            color = AgentGymThemeTokens.colors.textSecondary,
        )
        if (texts.isEmpty()) {
            Text(
                text = "（未作答）",
                style = AppTextStyles.body,
                color = AgentGymThemeTokens.colors.textSecondary,
            )
        } else {
            texts.forEach { text ->
                Text(
                    text = "•  $text",
                    style = AppTextStyles.body,
                    color = if (isCorrect) {
                        AgentGymThemeTokens.colors.textPrimary
                    } else {
                        AgentGymThemeTokens.colors.error
                    },
                    modifier = Modifier.testTag(tag),
                )
            }
        }
    }
}

/** 教材出处 for the question (P1-04 §34) — offline-safe, GitHub link optional. */
@Composable
private fun ExplanationSourceRefs(
    refs: List<QuestionSourceRef>,
    context: android.content.Context,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("practice_source_ref"),
        verticalArrangement = Arrangement.spacedBy(Spacing.SM),
    ) {
        HorizontalDivider(color = AgentGymThemeTokens.colors.borderSubtle)
        Text(
            text = "教材出处",
            style = AppTextStyles.cardTitle,
            color = AgentGymThemeTokens.colors.textPrimary,
        )
        refs.forEach { ref ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                Text(
                    text = ref.headingPath.joinToString(" > "),
                    style = AppTextStyles.bodyCompact,
                    color = AgentGymThemeTokens.colors.textPrimary,
                )
                Text(
                    text = lineRangeLabel(ref),
                    style = AppTextStyles.caption,
                    color = AgentGymThemeTokens.colors.textSecondary,
                )
                Text(
                    text = ref.attribution ?: "Based on ${ref.repository}",
                    style = AppTextStyles.caption,
                    color = AgentGymThemeTokens.colors.textSecondary,
                )
                Text(
                    text = ref.license ?: "",
                    style = AppTextStyles.caption,
                    color = AgentGymThemeTokens.colors.textSecondary,
                )
                ref.url?.let { url ->
                    InlineActionButton(
                        text = "查看 GitHub 原文",
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        modifier = Modifier.testTag("practice_source_link"),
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

// ---- Completed summary ----

@Composable
private fun PracticeCompletedBody(
    state: PracticeSessionUiState.Completed,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.Page, vertical = Spacing.LG)
            .testTag("practice_completed"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = Spacing.ContentMaxWidth).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.MD),
        ) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = AgentGymThemeTokens.colors.success,
                modifier = Modifier.size(24.dp),
            )
            Text(
                // P2-01 §39: REVIEW completion says 本次复习完成, never 掌握度.
                text = if (state.reviewInfo != null) "本次复习完成" else if (state.isRandom) "随机练习完成" else "练习完成",
                style = AppTextStyles.screenTitle,
                color = AgentGymThemeTokens.colors.textPrimary,
            )
            state.summary.knowledgePointTitle.takeIf { it.isNotBlank() }?.let { title ->
                Text(
                    text = title,
                    style = AppTextStyles.bodyCompact,
                    color = AgentGymThemeTokens.colors.textSecondary,
                )
            }
            when {
                // ---- REVIEW completion copy (P2-01 §39-40) ----
                state.reviewInfo != null && state.reviewInfo.cycleCompleted -> Text(
                    text = "本轮复习周期已完成",
                    style = AppTextStyles.cardTitle,
                    color = AgentGymThemeTokens.colors.success,
                    modifier = Modifier.testTag("review_cycle_completed"),
                )

                state.reviewInfo != null && !state.reviewInfo.answeredCorrectly -> {
                    Text(
                        text = "建议继续巩固",
                        style = AppTextStyles.cardTitle,
                        color = AgentGymThemeTokens.colors.error,
                        modifier = Modifier.testTag("review_suggest_reinforce"),
                    )
                    state.reviewInfo.nextReviewDays?.let { days ->
                        Text(
                            text = "下一次复习：$days 天后",
                            style = AppTextStyles.bodyCompact,
                            color = AgentGymThemeTokens.colors.textPrimary,
                            modifier = Modifier.testTag("review_next_due_label"),
                        )
                    }
                }

                state.reviewInfo != null -> state.reviewInfo.nextReviewDays?.let { days ->
                    Text(
                        text = "下一次复习：$days 天后",
                        style = AppTextStyles.cardTitle,
                        color = AgentGymThemeTokens.colors.textPrimary,
                        modifier = Modifier.testTag("review_next_due_label"),
                    )
                }

                // ---- CHECKPOINT completion copy (unchanged P1-04) ----
                else -> {
                    Text(
                        text = "共 ${state.summary.totalQuestions} 题 · 答对 ${state.summary.correctCount} 题",
                        style = AppTextStyles.body,
                        color = AgentGymThemeTokens.colors.textPrimary,
                        modifier = Modifier.testTag("practice_summary_text"),
                    )
                    state.summary.accuracyPercent?.let { percent ->
                        Text(
                            text = "正确率 $percent%",
                            style = AppTextStyles.cardTitle,
                            color = AgentGymThemeTokens.colors.textPrimary,
                        )
                    }
                }
            }
            PrimaryActionButton(
                text = if (state.reviewInfo != null) "返回" else "返回练习列表",
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("practice_completed_back"),
            )
        }
    }
}
