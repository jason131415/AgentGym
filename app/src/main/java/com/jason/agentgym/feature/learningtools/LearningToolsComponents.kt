package com.jason.agentgym.feature.learningtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.components.StatusChip
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared presentational helpers for the Learning Tools pages (P5-02D).
 *
 * Page headers follow the existing second-level-page style (About / Wrong
 * Answer History): a back IconButton + title, always with an explicit
 * testTag so tests can navigate deterministically on slow devices.
 */

/** Second-level page header: back button + title. */
@Composable
internal fun LearningToolsPageHeader(
    title: String,
    onBack: () -> Unit,
    backTestTag: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag(backTestTag)) {
            Icon(AppIcons.Back, contentDescription = "返回", modifier = Modifier.size(24.dp))
        }
        Text(title, style = AppTextStyles.pageTitle)
    }
}

/** Subtitle line under the page header (secondary text). */
@Composable
internal fun LearningToolsPageSubtitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = AppTextStyles.supporting,
        color = AgentGymThemeTokens.colors.textSecondary,
        modifier = modifier,
    )
}

/** Deterministic list timestamp: `yyyy-MM-dd HH:mm` (local timezone). */
internal fun formatLearningToolsTime(epochMillis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(epochMillis))

/** Lightweight "历史内容" marker shown on historical items. */
@Composable
internal fun HistoricalContentLabels(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        StatusChip(
            label = "历史内容",
            color = AgentGymThemeTokens.colors.textSecondary,
            container = AgentGymThemeTokens.colors.surfaceSubtle,
        )
        Text(
            text = "当前课程中不可用",
            style = AppTextStyles.supporting,
            color = AgentGymThemeTokens.colors.textSecondary,
        )
    }
}

/** D2 Standard surface; navigation and management stay owned by the page. */
@Composable
internal fun SavedItemSurface(modifier: Modifier, current: Boolean, onOpen: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val colors = AgentGymThemeTokens.colors
    Card(modifier.then(if (current) Modifier.clickable(interactionSource = interactions, indication = null, onClick = onOpen) else Modifier), colors = CardDefaults.cardColors(containerColor = AgentGymThemeTokens.colors.card),
        border = BorderStroke(if (pressed) 2.dp else 1.dp, if (pressed) colors.focus else colors.borderSubtle)) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.SM), content = content)
    }
}

@Composable
internal fun SavedItemContext(title: String, current: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        Text(title, style = AppTextStyles.cardTitle, modifier = Modifier.weight(1f))
        if (current) Icon(AppIcons.ChevronRight, contentDescription = null,
            tint = AgentGymThemeTokens.colors.textSecondary, modifier = Modifier.size(24.dp).testTag("saved_item_chevron"))
    }
}

/** Platform window bridge for the accepted DialogScrimAlpha token. */
@Composable
internal fun LearningToolsDialogDim() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        val previous = window?.attributes?.dimAmount
        window?.setDimAmount(AgentGymThemeTokens.DialogScrimAlpha)
        onDispose { if (previous != null) window?.setDimAmount(previous) }
    }
}
