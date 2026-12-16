package com.jason.agentgym.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.InlineErrorState
import com.jason.agentgym.core.ui.components.InlineActionButton
import com.jason.agentgym.core.ui.components.LoadingState
import com.jason.agentgym.core.ui.components.MasteryBadge
import com.jason.agentgym.core.ui.components.StatusChip
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.HomeDashboard
import com.jason.agentgym.domain.model.HomeLearningTarget
import com.jason.agentgym.domain.model.KnowledgeProgressStatus
import com.jason.agentgym.domain.model.LearningPathMode

/**
 * AG-UI-01: immersive-growth home (design C). The continue-learning task stays
 * the visual center; the path header places it on the learning route (station
 * semantics for the recommended path, chapter semantics for the full course),
 * growth stats stay compact, and the review reminder de-escalates to one slim
 * line when nothing is due today. All business data comes from [HomeViewModel];
 * navigation callbacks, selection logic and testTags are unchanged.
 */
@Composable
fun HomeScreen(
    onOpenKnowledgePoint: (String) -> Unit,
    onOpenReview: () -> Unit,
    onOpenPractice: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val dashboard by viewModel.dashboard.collectAsStateWithLifecycle()
    val pathHeader by viewModel.pathHeader.collectAsStateWithLifecycle()
    val importError by viewModel.importError.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshNow() }

    val colors = AgentGymThemeTokens.colors
    Box(
        modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.homeBgTop, colors.homeBgBottom)))
            .testTag("home_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = Spacing.ContentMaxWidth).fillMaxWidth()
                .verticalScroll(rememberScrollState()).testTag("home_scroll")
                .padding(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.LG),
        ) {
            HomeBrandRow(pathHeader)
            val data = dashboard
            val error = importError
            if (error != null) {
                InlineErrorState("课程加载失败", error, onRetry = viewModel::retryImport)
            } else if (data == null || data.totalKnowledgePoints == 0) {
                LoadingState("正在准备学习内容…")
            } else {
                PathHeader(pathHeader)
                HomeLearningTask(data.learningTarget, pathHeader, onOpenKnowledgePoint, onOpenPractice)
                GrowthFootprint(data)
                CompactReviewRow(
                    dueCount = data.dueReviewCount,
                    upcomingCount = data.upcomingReviewCount,
                    onOpenReview = onOpenReview,
                )
            }
        }
    }
}

@Composable
private fun HomeBrandRow(header: HomePathHeader?) {
    val colors = AgentGymThemeTokens.colors
    Row(
        Modifier.fillMaxWidth().padding(top = Spacing.SM),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("AgentGym", style = AppTextStyles.screenTitle, color = colors.textPrimary, maxLines = 1)
        Text(
            brandSubtitle(header),
            modifier = Modifier.padding(start = Spacing.SM).weight(1f),
            style = AppTextStyles.metadata,
            color = colors.textSecondary,
            textAlign = TextAlign.End,
            maxLines = 2,
        )
    }
}

/** The subtitle names the mode actually in use, never a hard-coded "全课程". */
private fun brandSubtitle(header: HomePathHeader?): String = when {
    header == null || header.mode == LearningPathMode.FULL -> "智能体入门 · 全课程"
    header.stations.isEmpty() -> "初学者推荐路径"
    else -> "初学者推荐路径 · 全程 ${header.stations.size} 站"
}

/** Route context above the task card; the station strip exists only on the recommended path. */
@Composable
private fun PathHeader(header: HomePathHeader?) {
    val colors = AgentGymThemeTokens.colors
    if (header == null) return
    Column(
        Modifier.fillMaxWidth().testTag("home_path_header"),
        verticalArrangement = Arrangement.spacedBy(Spacing.SM),
    ) {
        // Design C: all 14 stations at a glance, current station filled.
        if (header.stations.isNotEmpty()) {
            StationStrip(header.stations, header.currentStationIndex)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                header.stationLabel ?: header.modeLabel(),
                style = AppTextStyles.metadata,
                color = colors.homeAccent,
            )
            Text(
                header.stationProgressLabel ?: header.courseLabel,
                style = AppTextStyles.metadata,
                color = colors.textSecondary,
            )
        }
        // Full-course mode has no station strip, so the course bar carries progress there.
        if (header.stations.isEmpty()) {
            val fraction = header.courseFraction
            if (fraction != null && fraction.isFinite()) {
                Box(
                    Modifier.fillMaxWidth().height(5.dp)
                        .background(colors.progressTrack, RoundedCornerShape(3.dp)),
                ) {
                    Box(
                        Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(5.dp)
                            .background(colors.homeAccent, RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
    }
}

/**
 * Numbered station dots. Dots shrink to fit one row on a normal screen, but keep
 * a font-scaled minimum size and wrap instead of clipping the last station when
 * the system font is enlarged or the screen is narrow.
 */
@Composable
private fun StationStrip(stations: List<HomeStation>, currentIndex: Int?) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("home_station_strip")) {
        val gap = Spacing.XS
        val fit = (maxWidth - gap * (stations.size - 1)) / stations.size
        val dot = maxOf(minOf(24.dp, fit), 19.dp * fontScale)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            stations.forEachIndexed { index, station ->
                StationDot(station, isCurrent = index == currentIndex, size = dot)
            }
        }
    }
}

@Composable
private fun StationDot(station: HomeStation, isCurrent: Boolean, size: Dp) {
    val colors = AgentGymThemeTokens.colors
    val container = when {
        isCurrent -> colors.homeAccent
        station.isComplete -> colors.homeAccentSoft
        else -> colors.surfaceSubtle
    }
    val content = when {
        isCurrent -> MaterialTheme.colorScheme.onPrimary
        station.isComplete -> colors.homeAccent
        else -> colors.textSecondary
    }
    Box(
        Modifier.size(size)
            .background(container, CircleShape)
            .semantics {
                contentDescription = "第 ${station.number} 站 · ${station.completedSteps} / ${station.totalSteps} 步" +
                    if (isCurrent) "（当前）" else ""
            }
            .testTag("home_station"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "${station.number}",
            style = AppTextStyles.caption,
            color = content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Per-step segments: read steps stay green, the current step marks the accent. */
@Composable
private fun StepSegments(station: HomeStation, currentStepIndex: Int?) {
    val colors = AgentGymThemeTokens.colors
    Row(
        Modifier.fillMaxWidth().testTag("home_step_segments"),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        station.stepCompleted.forEachIndexed { index, done ->
            val color = when {
                done -> colors.success
                index == currentStepIndex -> colors.homeAccent
                else -> colors.progressTrack
            }
            Box(
                Modifier.weight(1f).height(4.dp)
                    .background(color, RoundedCornerShape(2.dp)),
            )
        }
    }
}

private fun HomePathHeader.modeLabel(): String = when (mode) {
    LearningPathMode.RECOMMENDED -> "初学者推荐路径"
    LearningPathMode.FULL -> "完整课程"
}

/** The visual center: continue-learning task card (design C hero). */
@Composable
private fun HomeLearningTask(
    target: HomeLearningTarget?,
    header: HomePathHeader?,
    onOpenKnowledgePoint: (String) -> Unit,
    onOpenPractice: () -> Unit,
) {
    val palette = AgentGymThemeTokens.colors
    val inProgress = target?.status == KnowledgeProgressStatus.IN_PROGRESS
    Card(
        Modifier.fillMaxWidth().testTag("home_learning_task"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card, contentColor = palette.textPrimary),
        border = BorderStroke(1.dp, palette.borderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Column(Modifier.padding(Spacing.Page), verticalArrangement = Arrangement.spacedBy(Spacing.SM)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    target == null -> StatusChip("阅读已完成", color = palette.success, container = palette.successContainer)
                    inProgress -> StatusChip("阅读：学习中", color = palette.info, container = palette.infoContainer)
                    else -> StatusChip("阅读：未开始", color = palette.textSecondary, container = palette.surfaceSubtle)
                }
                if (target != null) {
                    header?.stepLabel?.let { step ->
                        Text(step, style = AppTextStyles.metadata, color = palette.homeAccent)
                    }
                }
            }
            Text(
                target?.title ?: "阅读阶段已完成",
                style = AppTextStyles.taskTitle,
                color = palette.textPrimary,
            )
            if (target != null) {
                Text(
                    "${target.chapterTitle} / ${target.sectionTitle}",
                    modifier = Modifier.testTag("home_task_context"),
                    style = AppTextStyles.metadata,
                    color = palette.textSecondary,
                )
                Text(
                    "${difficultyLabel(target.difficulty)} · 约 ${target.estimatedMinutes} 分钟",
                    style = AppTextStyles.metadata,
                    color = palette.textSecondary,
                )
                if (target.masteryScore > 0) {
                    MasteryBadge(target.masteryScore, Modifier.testTag("home_task_mastery"))
                }
            } else {
                Text(
                    "所有知识点均已完成阅读，可以通过随堂练习检验当前理解。",
                    style = AppTextStyles.bodyCompact,
                    color = palette.textSecondary,
                )
            }
            Spacer(Modifier.height(Spacing.XS))
            val label = when {
                target == null -> "去练习"
                inProgress -> "继续学习"
                else -> "开始学习"
            }
            Box(
                Modifier.fillMaxWidth()
                    .height(50.dp)
                    .background(palette.homeAccent, RoundedCornerShape(16.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = label,
                    ) { if (target == null) onOpenPractice() else onOpenKnowledgePoint(target.knowledgePointId) }
                    .testTag("home_task_action"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = AppTextStyles.button,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            val station = header?.currentStationIndex?.let { header.stations.getOrNull(it) }
            if (station != null) {
                StepSegments(station, header.currentStepIndex)
                header.stationGoalHint?.let { hint ->
                    Text(
                        hint,
                        modifier = Modifier.testTag("home_station_goal"),
                        style = AppTextStyles.metadata,
                        color = palette.textSecondary,
                    )
                }
            }
        }
    }
}

/** Compact growth stats; reading progress leads, mastery stays secondary. */
@Composable
private fun GrowthFootprint(data: HomeDashboard) {
    val colors = AgentGymThemeTokens.colors
    Card(
        Modifier.fillMaxWidth().testTag("home_growth"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.card),
        border = BorderStroke(1.dp, colors.borderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(horizontal = Spacing.Page, vertical = Spacing.S12)) {
            Text("成长足迹", style = AppTextStyles.metadata, color = colors.textSecondary)
            Spacer(Modifier.height(Spacing.SM))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                GrowthStat(
                    value = "${data.completedKnowledgePoints} / ${data.totalKnowledgePoints}",
                    label = "知识点已读",
                    emphasized = true,
                    tag = "home_growth_progress",
                    modifier = Modifier.weight(1.2f),
                )
                GrowthStat(
                    value = "${data.averageMastery} / 100",
                    label = "平均掌握度",
                    emphasized = false,
                    tag = "home_growth_mastery",
                    modifier = Modifier.weight(1f),
                )
                GrowthStat(
                    value = formatDuration(data.totalStudyDurationMillis),
                    label = "累计学习",
                    emphasized = false,
                    tag = "home_growth_duration",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun GrowthStat(
    value: String,
    label: String,
    emphasized: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val colors = AgentGymThemeTokens.colors
    Column(modifier) {
        Text(
            value,
            style = if (emphasized) AppTextStyles.cardTitle else AppTextStyles.bodyCompact,
            color = if (emphasized) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(tag),
        )
        Text(label, style = AppTextStyles.caption, color = colors.textSecondary)
    }
}

/** Review reminder: one slim line at zero due, elevated when work is due today. */
@Composable
private fun CompactReviewRow(
    dueCount: Int,
    upcomingCount: Int,
    onOpenReview: () -> Unit,
) {
    val colors = AgentGymThemeTokens.colors
    val hasDue = dueCount > 0
    Row(
        Modifier.fillMaxWidth()
            .background(
                if (hasDue) colors.warningContainer else colors.card,
                RoundedCornerShape(16.dp),
            )
            .border(
                if (hasDue) BorderStroke(1.dp, colors.warning) else BorderStroke(1.dp, colors.borderSubtle),
                RoundedCornerShape(16.dp),
            )
            .padding(horizontal = Spacing.S12, vertical = if (hasDue) Spacing.MD else Spacing.S12)
            .testTag("home_review_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
            Text(
                "今日待复习 $dueCount",
                style = if (hasDue) AppTextStyles.cardTitle else AppTextStyles.bodyCompact,
                color = if (hasDue) colors.warning else colors.textSecondary,
            )
            Text(
                "即将复习 $upcomingCount",
                style = AppTextStyles.metadata,
                color = colors.textSecondary,
            )
        }
        InlineActionButton("去复习", onClick = onOpenReview)
    }
}

private fun difficultyLabel(value: String?): String = when (value) {
    "foundation" -> "基础"
    "intermediate" -> "进阶"
    "advanced" -> "高级"
    else -> "未标注难度"
}

private fun formatDuration(millis: Long): String {
    val minutes = millis / 60_000
    return if (minutes < 60) "${minutes} 分钟" else "${minutes / 60} 小时 ${minutes % 60} 分钟"
}
