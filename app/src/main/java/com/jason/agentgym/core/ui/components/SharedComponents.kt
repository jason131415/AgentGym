package com.jason.agentgym.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.MasteryBand
import com.jason.agentgym.domain.model.MasteryBandClassifier

@Composable
fun AgentGymTopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(AppIcons.Back, contentDescription = "返回", modifier = Modifier.size(24.dp))
        }
        Text(title, style = AppTextStyles.pageTitle)
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        Text(title, style = AppTextStyles.screenTitle)
        subtitle?.let { Text(it, style = AppTextStyles.bodyCompact, color = AgentGymThemeTokens.colors.textSecondary) }
    }
}

@Composable
fun SectionHeader(title: String, detail: String? = null, modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        Text(title, style = AppTextStyles.sectionTitle)
        detail?.let { Text(it, style = AppTextStyles.metadata, color = AgentGymThemeTokens.colors.textSecondary) }
    }
}

@Composable
fun StatusChip(label: String, color: Color = MaterialTheme.colorScheme.onSecondaryContainer, container: Color = MaterialTheme.colorScheme.secondaryContainer, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.small, color = container, contentColor = color) {
        Text(label, modifier = Modifier.padding(horizontal = Spacing.SM, vertical = Spacing.XS), style = AppTextStyles.badge)
    }
}

@Composable
fun MasteryBadge(score: Int, modifier: Modifier = Modifier) {
    val palette = AgentGymThemeTokens.colors
    val band = MasteryBandClassifier.classify(score)
    val color = when (band) {
        MasteryBand.NOT_STARTED -> palette.mastery0
        MasteryBand.FOUNDATION -> palette.masteryFoundation
        MasteryBand.DEVELOPING -> palette.masteryDeveloping
        MasteryBand.CONSOLIDATING -> palette.masteryConsolidating
        MasteryBand.HIGH -> palette.masteryHigh
    }
    StatusChip("掌握 $score / 100 · ${band.label}", color = color, container = palette.surfaceSubtle, modifier = modifier)
}

@Composable
fun MetricTile(value: String, label: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card)) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Text(value, style = AppTextStyles.metric)
            Text(label, style = AppTextStyles.bodyCompact, color = AgentGymThemeTokens.colors.textSecondary)
        }
    }
}

@Composable
fun PrimaryActionCard(title: String, description: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier, supporting: @Composable (() -> Unit)? = null) {
    Card(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card)) {
        Column(Modifier.padding(Spacing.Page), verticalArrangement = Arrangement.spacedBy(Spacing.S12)) {
            Text(title, style = AppTextStyles.taskTitle)
            Text(description, style = AppTextStyles.bodyCompact, color = AgentGymThemeTokens.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            supporting?.invoke()
            PrimaryActionButton(action, onAction)
        }
    }
}

/** True determinate progress, with no end stop masquerading as nonzero progress. */
@Composable
fun FrozenProgress(progress: Float, modifier: Modifier = Modifier) {
    val colors = AgentGymThemeTokens.colors
    if (!progress.isFinite() || progress !in 0f..1f) {
        Text("进度数据暂不可用", color = colors.error, style = AppTextStyles.supporting, modifier = modifier)
    } else {
        LinearProgressIndicator(
            progress = { progress }, modifier = modifier.fillMaxWidth().height(4.dp),
            color = colors.progressFill, trackColor = colors.progressTrack,
            strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
        )
    }
}

@Composable
fun LearningProgressCard(completed: Int, total: Int, averageMastery: Int, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card)) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            if (total > 0) {
                Text("阅读完成 $completed / $total", style = AppTextStyles.cardTitle)
                FrozenProgress(completed.toFloat() / total)
            } else Text("暂无可统计内容", style = AppTextStyles.supporting)
            Text("平均掌握度 $averageMastery / 100", style = AppTextStyles.bodyCompact)
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, description: String, action: String? = null, onAction: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(Spacing.LG), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        Text(title, style = AppTextStyles.cardTitle)
        Text(description, style = AppTextStyles.supporting, color = AgentGymThemeTokens.colors.textSecondary)
        if (action != null && onAction != null) InlineActionButton(action, onAction)
    }
}

@Composable
fun InlineErrorState(title: String, message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        Text(title, style = AppTextStyles.cardTitle, color = AgentGymThemeTokens.colors.error)
        Text(message, style = AppTextStyles.supporting)
        onRetry?.let { InlineActionButton("重试", it) }
    }
}

@Composable
fun LoadingState(message: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(Spacing.MD), horizontalArrangement = Arrangement.spacedBy(Spacing.MD), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator()
        Text(message, style = AppTextStyles.bodyCompact)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnswerOptionCard(text: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, leading: @Composable (() -> Unit)? = null) {
    val colors = AgentGymThemeTokens.colors
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        Card(
            modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(enabled = enabled, interactionSource = interactions, indication = null, onClick = onClick)
                .semantics { this.selected = selected },
            border = BorderStroke(if (selected || pressed) 2.dp else 1.dp, if (selected || pressed) colors.focus else colors.borderControl),
            colors = CardDefaults.cardColors(
                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else colors.card,
                contentColor = colors.textPrimary,
            ),
        ) {
            Row(Modifier.padding(Spacing.MD), horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalAlignment = Alignment.CenterVertically) {
                leading?.invoke()
                Text(text, style = AppTextStyles.body)
            }
        }
    }
}

@Composable
fun FeedbackBanner(correct: Boolean, modifier: Modifier = Modifier) {
    val palette = AgentGymThemeTokens.colors
    Surface(modifier.fillMaxWidth(), color = if (correct) palette.successContainer else palette.errorContainer, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.padding(Spacing.MD), horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (correct) AppIcons.Check else AppIcons.Error, contentDescription = null, tint = if (correct) palette.success else palette.error, modifier = Modifier.size(24.dp))
            Text(if (correct) "回答正确" else "回答错误", color = if (correct) palette.success else palette.error, style = AppTextStyles.cardTitle)
        }
    }
}

/** Shared by the three key screens: fixed roles and no contrast-reducing ripple. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrimaryActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val palette = AgentGymThemeTokens.colors
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        Button(
            onClick = onClick, modifier = modifier.heightIn(min = 48.dp).widthIn(min = 48.dp), enabled = enabled,
            shape = MaterialTheme.shapes.medium, interactionSource = interactions,
            contentPadding = PaddingValues(horizontal = Spacing.MD, vertical = Spacing.S12),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (pressed) palette.primaryPressed else MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = palette.disabledContainer, disabledContentColor = palette.disabledContent,
            ),
        ) { Text(text, style = AppTextStyles.button) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecondaryActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val palette = AgentGymThemeTokens.colors
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        OutlinedButton(
            onClick = onClick, modifier = modifier.heightIn(min = 48.dp).widthIn(min = 48.dp), enabled = enabled,
            shape = MaterialTheme.shapes.medium, interactionSource = interactions,
            contentPadding = PaddingValues(horizontal = Spacing.MD, vertical = Spacing.S12),
            border = BorderStroke(if (pressed) 2.dp else 1.dp, if (pressed) palette.focus else palette.borderControl),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = palette.actionText, disabledContentColor = palette.disabledContent,
                disabledContainerColor = palette.disabledContainer,
            ),
        ) { Text(text, style = AppTextStyles.button) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InlineActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, leading: @Composable (RowScope.() -> Unit)? = null, contentColor: Color? = null) {
    val palette = AgentGymThemeTokens.colors
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        TextButton(
            onClick = onClick, modifier = modifier.heightIn(min = 48.dp).widthIn(min = 48.dp), enabled = enabled,
            shape = MaterialTheme.shapes.medium, interactionSource = interactions,
            contentPadding = PaddingValues(horizontal = Spacing.MD, vertical = Spacing.S12),
            border = if (pressed) BorderStroke(2.dp, palette.focus) else null,
            colors = ButtonDefaults.textButtonColors(contentColor = contentColor ?: palette.actionText, disabledContentColor = palette.disabledContent),
        ) {
            leading?.invoke(this)
            Text(text, style = AppTextStyles.button)
        }
    }
}
