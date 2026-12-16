package com.jason.agentgym.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.PrimaryActionButton
import com.jason.agentgym.core.ui.components.SecondaryActionButton
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.core.ui.components.EmptyState
import com.jason.agentgym.core.ui.components.ScreenHeader
import com.jason.agentgym.core.ui.components.SectionHeader
import com.jason.agentgym.core.ui.components.StatusChip
import com.jason.agentgym.domain.review.ReviewDashboard
import com.jason.agentgym.domain.review.ReviewItem
import com.jason.agentgym.domain.review.ReviewScheduler
import java.util.TimeZone

/**
 * Review tab (P2-01 §28-33): real data-driven page replacing the placeholder.
 *
 * Layout:
 *  - header 复习 + one compact dashboard summary;
 *  - 待复习 section  (ACTIVE + nextDueAt <= now — 今天到期 + 已逾期, oldest first);
 *  - 即将复习 section (ACTIVE + nextDueAt > now, soonest first);
 *  - one compact header summary includes completed review-cycle count;
 *  - empty state when there are no schedules.
 *
 * Card: 知识点标题 / 题目摘要 / 第 N 阶段 · X 天复习 / 到期状态 / 开始复习 or
 * 继续复习 (disabled with 题目内容暂不可用 when the question was deleted).
 *
 * Time: `now` is refreshed on every ON_RESUME (and on return from a review
 * session, which recomposes this entry) so crossing midnight never needs an
 * app restart — no background timers, no notifications (P2-01 §43-44).
 */
@Composable
fun ReviewScreen(
    onStartReview: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReviewViewModel = hiltViewModel(),
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        // A NavEntry may be recreated while the Activity is already RESUMED;
        // refresh on entry as well as on the next lifecycle resume event.
        viewModel.refreshNow()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshNow()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
        modifier = Modifier
            .widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth().fillMaxHeight()
            .testTag("review_screen"),
        contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
        verticalArrangement = Arrangement.spacedBy(Spacing.MD),
    ) {
        item {
            ReviewHeader(dashboard = (uiState as? ReviewTabUiState.Ready)?.dashboard)
        }
        when (val state = uiState) {
            ReviewTabUiState.Loading -> item {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            is ReviewTabUiState.Error -> item {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            is ReviewTabUiState.Ready -> {
                val dashboard = state.dashboard
                if (dashboard.due.isEmpty()) {
                    item { ReviewEmptyState(dashboard) }
                }
                run {
                    if (dashboard.due.isNotEmpty()) {
                        item(key = "review_section_due") {
                            ReviewSectionHeader(title = "待复习")
                        }
                        items(
                            items = dashboard.due,
                            key = { it.scheduleId },
                        ) { item ->
                            ReviewCard(
                                item = item,
                                isDue = true,
                                now = dashboard.now,
                                onStart = { viewModel.startReview(item.scheduleId, onStarted = onStartReview) },
                            )
                        }
                    }
                    if (dashboard.upcoming.isNotEmpty()) {
                        item(key = "review_section_upcoming") {
                            ReviewSectionHeader(title = "即将复习")
                        }
                        items(
                            items = dashboard.upcoming,
                            key = { it.scheduleId },
                        ) { item ->
                            ReviewCard(
                                item = item,
                                isDue = false,
                                now = dashboard.now,
                                onStart = { viewModel.startReview(item.scheduleId, onStarted = onStartReview) },
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ReviewHeader(dashboard: ReviewDashboard?) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
        ScreenHeader("复习", "到期任务优先，按节奏巩固")
        dashboard?.let {
            Text("${it.dueCount} 到期 · ${it.upcomingCount} 即将复习 · 已完成周期 ${it.completedCount}",
                style = AppTextStyles.bodyCompact, color = AgentGymThemeTokens.colors.textSecondary,
                modifier = Modifier.testTag("review_header_due_count"))
        }
    }
}

@Composable
private fun ReviewSectionHeader(title: String) {
    // Counts have one compact summary; section titles do not repeat them.
    SectionHeader(title, modifier = Modifier.padding(top = Spacing.SM).testTag(
        if (title == "待复习") "review_due_section" else "review_upcoming_section"))
}

@Composable
private fun ReviewEmptyState(dashboard: ReviewDashboard) {
    when {
        dashboard.upcoming.isNotEmpty() -> EmptyState(AppIcons.Review, "今天暂无到期任务",
            "未来任务按计划显示，未到时间不可开始", modifier = Modifier.testTag("review_empty"))
        dashboard.completedCount > 0 -> EmptyState(AppIcons.Review, "当前暂无复习任务",
            "复习周期完成后，历史答错记录仍会保留", modifier = Modifier.testTag("review_empty"))
        else -> EmptyState(AppIcons.Review, "暂无复习任务",
            "随堂练习中的答错会按既有计划进入复习", modifier = Modifier.testTag("review_empty"))
    }
}

@Composable
private fun ReviewCard(
    item: ReviewItem,
    isDue: Boolean,
    now: Long,
    onStart: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = AgentGymThemeTokens.colors.card,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.MD)
                .testTag("review_item_${item.scheduleId}"),
            verticalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            Text(
                text = item.knowledgePointTitle ?: "知识点",
                style = AppTextStyles.cardTitle,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = item.questionStem ?: "题目内容暂不可用",
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.questionAvailable) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.error
                },
                modifier = Modifier.testTag("review_stem_${item.scheduleId}"),
            )
            FlowRow(
                verticalArrangement = Arrangement.spacedBy(Spacing.SM),
                horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("review_stage_${item.scheduleId}"),
                ) {
                    Text(
                        text = "${ReviewScheduler.stageOrdinalLabel(item.stage)} · ${ReviewScheduler.stageIntervalLabel(item.stage)}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = Spacing.SM, vertical = Spacing.XS),
                    )
                }
                StatusChip(
                    label = dueStatusLabel(nextDueAt = item.nextDueAt, now = now),
                    color = if (isDue) AgentGymThemeTokens.colors.warning else AgentGymThemeTokens.colors.textSecondary,
                    container = if (isDue) AgentGymThemeTokens.colors.warningContainer else AgentGymThemeTokens.colors.surfaceSubtle,
                    modifier = Modifier.testTag("review_due_status_${item.scheduleId}"),
                )
            }
            when {
                !item.questionAvailable -> {
                    Text("题目内容暂不可用", style = AppTextStyles.supporting,
                        color = AgentGymThemeTokens.colors.textSecondary)
                    SecondaryActionButton("不可开始复习", {}, enabled = false,
                        modifier = Modifier.fillMaxWidth().testTag("review_unavailable_${item.scheduleId}"))
                }
                !isDue -> {
                    Text("未到复习时间", style = AppTextStyles.supporting,
                        color = AgentGymThemeTokens.colors.textSecondary)
                    SecondaryActionButton("未到复习时间", {}, enabled = false,
                        modifier = Modifier.fillMaxWidth().testTag("review_start_${item.scheduleId}"))
                }
                else -> PrimaryActionButton(if (item.hasInProgressSession) "继续复习" else "开始复习",
                    onStart, modifier = Modifier.fillMaxWidth().testTag("review_start_${item.scheduleId}"))
            }
        }
    }
}

/**
 * Display-layer due label (P2-01 §31 / §42): 已到期 / 今天到期 / 明天到期 / N 天后.
 * Derived from epochMillis only — no date-string columns in the database.
 */
private fun dueStatusLabel(nextDueAt: Long?, now: Long): String = when {
    nextDueAt == null -> "已完成"
    else -> {
        // Display calendar days in the device's timezone. A task scheduled
        // +24h remains "明天到期" even when a few seconds pass before this tab
        // renders; integer division of the remaining duration made it "今天".
        val zone = TimeZone.getDefault()
        val dueDay = Math.floorDiv(nextDueAt + zone.getOffset(nextDueAt), ReviewScheduler.DAY_MILLIS)
        val today = Math.floorDiv(now + zone.getOffset(now), ReviewScheduler.DAY_MILLIS)
        val diffDays = dueDay - today
        when (diffDays) {
            in Long.MIN_VALUE..-1L -> "已到期"
            0L -> "今天到期"
            1L -> "明天到期"
            else -> "$diffDays 天后"
        }
    }
}
