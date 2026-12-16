package com.jason.agentgym.feature.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.ui.components.AppIcons
import com.jason.agentgym.core.ui.components.FrozenProgress
import com.jason.agentgym.core.ui.components.InlineActionButton
import com.jason.agentgym.core.ui.components.LoadingState
import com.jason.agentgym.core.ui.components.MasteryBadge
import com.jason.agentgym.core.ui.components.ScreenHeader
import com.jason.agentgym.core.ui.components.StatusChip
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.domain.model.ChapterOutline
import com.jason.agentgym.domain.model.ChapterReadingProgress
import com.jason.agentgym.domain.model.ChapterTestOverview
import com.jason.agentgym.domain.model.ChapterTestState
import com.jason.agentgym.domain.model.CourseSummary
import com.jason.agentgym.domain.model.KnowledgePointSummary
import com.jason.agentgym.domain.model.KnowledgeProgress
import com.jason.agentgym.domain.model.KnowledgeProgressStatus
import com.jason.agentgym.domain.model.LearningPathMode
import com.jason.agentgym.domain.model.LearningPathStop
import com.jason.agentgym.domain.model.LearningPathUnitProgress

/** Room-backed outline; reading, mastery and Chapter Test facts retain their own sources. */
@Composable
fun LearnScreen(
    onOpenKnowledgeMap: () -> Unit,
    onOpenKnowledgePoint: (String) -> Unit,
    onOpenChapterTest: (String) -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenGlossary: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: LearnViewModel = hiltViewModel(),
) {
    val bootstrapState by viewModel.bootstrapState.collectAsStateWithLifecycle()
    val course by viewModel.course.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val chapterProgress by viewModel.chapterProgress.collectAsStateWithLifecycle()
    val knowledgeProgress by viewModel.knowledgeProgress.collectAsStateWithLifecycle()
    val knowledgeMap by viewModel.knowledgeMap.collectAsStateWithLifecycle()
    val chapterTestOverviews by viewModel.chapterTestOverviews.collectAsStateWithLifecycle()
    val pathMode by viewModel.pathMode.collectAsStateWithLifecycle()
    val recommendedUnits by viewModel.recommendedUnits.collectAsStateWithLifecycle()
    val masteryById = knowledgeMap?.chapters.orEmpty().flatMap { it.sections }.flatMap { it.nodes }
        .associate { it.knowledgePointId to it.masteryScore }
    LearnContent(
        bootstrapState, course, chapters, chapterProgress, knowledgeProgress, masteryById,
        chapterTestOverviews, viewModel::retryImport, onOpenKnowledgeMap, onOpenKnowledgePoint,
        onOpenChapterTest, onOpenSearch, onOpenGlossary, pathMode, viewModel::setPathMode,
        recommendedUnits, modifier,
    )
}

/** Stateless rendering also allows deterministic native-UI validation of bootstrap branches. */
@Composable
internal fun LearnContent(
    bootstrapState: ContentBootstrapState,
    course: CourseSummary?,
    chapters: List<ChapterOutline>,
    chapterProgress: Map<String, ChapterReadingProgress>,
    knowledgeProgress: Map<String, KnowledgeProgress>,
    masteryById: Map<String, Int>,
    chapterTestOverviews: Map<String, ChapterTestOverview>,
    onRetry: () -> Unit,
    onOpenKnowledgeMap: () -> Unit,
    onOpenKnowledgePoint: (String) -> Unit,
    onOpenChapterTest: (String) -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenGlossary: () -> Unit = {},
    pathMode: LearningPathMode = LearningPathMode.FULL,
    onSetPathMode: (LearningPathMode) -> Unit = {},
    recommendedUnits: List<LearningPathUnitProgress>? = null,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = Spacing.ContentMaxWidth).fillMaxSize().testTag("learn_screen"),
            contentPadding = PaddingValues(horizontal = Spacing.Page, vertical = Spacing.MD),
            verticalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            item(key = "header") {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalAlignment = Alignment.Top,
                ) {
                    ScreenHeader("学习", "按课程顺序阅读", Modifier.weight(1f))
                    InlineActionButton("术语", onOpenGlossary, Modifier.testTag("learn_glossary_open"))
                    InlineActionButton("搜索课程", onOpenSearch, Modifier.testTag("learn_search_open"))
                }
            }
            when (val state = bootstrapState) {
                ContentBootstrapState.Loading -> item(key = "loading") {
                    LoadingState("正在导入课程…", Modifier.testTag("learn_loading"))
                }
                is ContentBootstrapState.Error -> item(key = "error") {
                    Column(
                        Modifier.fillMaxWidth().padding(Spacing.MD).testTag("learn_error_card"),
                        verticalArrangement = Arrangement.spacedBy(Spacing.SM),
                    ) {
                        Text("课程导入失败", style = AppTextStyles.cardTitle, color = AgentGymThemeTokens.colors.error)
                        Text(state.message, style = AppTextStyles.supporting, color = AgentGymThemeTokens.colors.textPrimary)
                        InlineActionButton("重新导入", onRetry, Modifier.testTag("learn_retry"))
                    }
                }
                ContentBootstrapState.Ready -> {
                    item(key = "path_mode") {
                        PathModeSelector(pathMode, onSetPathMode, recommendedUnits != null)
                    }
                    course?.let { summary ->
                        item(key = "course") { CourseOverview(summary, chapterProgress.values.toList(), onOpenKnowledgeMap) }
                    }
                    if (pathMode == LearningPathMode.RECOMMENDED && recommendedUnits != null) {
                        // AG-BEG-03 recommended path: same knowledge points and records,
                        // grouped into curated units with optional (选读) stops.
                        recommendedUnits.forEach { unit ->
                            item(key = "path_unit_${unit.unit.id}") {
                                PathUnitHeader(unit)
                            }
                            items(unit.stops, key = { "path_stop_${it.knowledgePointId}" }) { stop ->
                                PathStopRow(stop) { onOpenKnowledgePoint(stop.knowledgePointId) }
                            }
                        }
                    } else {
                        // Full path: Chapter -> Section -> KP order from the repository.
                        chapters.forEach { chapter ->
                            item(key = "chapter_${chapter.chapterId}") {
                                ChapterHeader(chapter, chapterProgress[chapter.chapterId], chapterTestOverviews[chapter.chapterId]) {
                                    onOpenChapterTest(chapter.chapterId)
                                }
                            }
                            chapter.sections.forEach { section ->
                                item(key = "section_${section.sectionId}") {
                                    Text(
                                        section.title, style = AppTextStyles.cardTitle, color = AgentGymThemeTokens.colors.textPrimary,
                                        modifier = Modifier.testTag("learn_section_${section.sectionId}").semantics { heading() },
                                    )
                                }
                                items(section.knowledgePoints, key = { "knowledge_point_${it.knowledgePointId}" }) { point ->
                                    KnowledgePointRow(point, knowledgeProgress[point.knowledgePointId], masteryById[point.knowledgePointId] ?: 0) {
                                        onOpenKnowledgePoint(point.knowledgePointId)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** AG-BEG-03: two-segment path switch; hidden when the recommended path asset is unavailable. */
@Composable
private fun PathModeSelector(
    mode: LearningPathMode,
    onSetMode: (LearningPathMode) -> Unit,
    recommendedAvailable: Boolean,
) {
    if (!recommendedAvailable) return
    val colors = AgentGymThemeTokens.colors
    Row(
        Modifier.fillMaxWidth().testTag("learn_path_selector"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
    ) {
        LearningPathMode.entries.forEach { candidate ->
            val selected = mode == candidate
            Surface(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { onSetMode(candidate) }
                    .testTag("learn_path_mode_${candidate.name.lowercase()}"),
                shape = MaterialTheme.shapes.medium,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else colors.card,
                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.focus else colors.borderSubtle),
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        if (candidate == LearningPathMode.RECOMMENDED) "初学者推荐路径" else "完整课程",
                        style = AppTextStyles.button,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun PathUnitHeader(unit: LearningPathUnitProgress) {
    val colors = AgentGymThemeTokens.colors
    Column(Modifier.padding(top = Spacing.SM), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        Text(
            unit.unit.title,
            style = AppTextStyles.sectionTitle, color = colors.textPrimary,
            modifier = Modifier.testTag("path_unit_title_${unit.unit.id}").semantics { heading() },
        )
        if (unit.unit.summary.isNotBlank()) {
            Text(unit.unit.summary, style = AppTextStyles.bodyCompact, color = colors.textSecondary)
        }
        Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                Text(
                    "已完成 ${unit.completedStops} / ${unit.totalStops}",
                    style = AppTextStyles.metadata, color = colors.textSecondary,
                    modifier = Modifier.testTag("path_unit_progress_${unit.unit.id}"),
                )
                FrozenProgress(
                    if (unit.totalStops == 0) 0f else unit.completedStops.toFloat() / unit.totalStops,
                    Modifier.testTag("path_unit_progress_bar_${unit.unit.id}"),
                )
            }
        }
    }
}

@Composable
private fun PathStopRow(stop: LearningPathStop, onClick: () -> Unit) {
    val colors = AgentGymThemeTokens.colors
    val current = stop.readingStatus == KnowledgeProgressStatus.IN_PROGRESS
    val supportingColor = if (current) MaterialTheme.colorScheme.onPrimaryContainer else colors.textSecondary
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    Surface(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { selected = current }.testTag("path_stop_${stop.knowledgePointId}"),
        shape = MaterialTheme.shapes.medium,
        color = if (current) MaterialTheme.colorScheme.primaryContainer else colors.card,
        border = BorderStroke(2.dp, if (current || pressed) colors.focus else Color.Transparent),
    ) {
        Column(
            Modifier.padding(horizontal = Spacing.MD, vertical = Spacing.S12),
            verticalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stop.title, style = AppTextStyles.cardTitle, color = colors.textPrimary,
                    modifier = Modifier.weight(1f).testTag("path_stop_title_${stop.knowledgePointId}"),
                )
                Icon(AppIcons.ChevronRight, contentDescription = null, tint = supportingColor, modifier = Modifier.size(24.dp))
            }
            Text(stop.summary, style = AppTextStyles.bodyCompact, color = supportingColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                Text(stop.chapterTitle, style = AppTextStyles.metadata, color = supportingColor)
                Text(difficultyLabel(stop.difficulty), style = AppTextStyles.metadata, color = supportingColor)
                Text("约 ${stop.estimatedMinutes} 分钟", style = AppTextStyles.metadata, color = supportingColor)
                if (stop.optional) {
                    StatusChip(
                        "选读", color = supportingColor, container = colors.surfaceSubtle,
                        modifier = Modifier.testTag("path_stop_optional_${stop.knowledgePointId}"),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                ReadingStatus(
                    stop.readingStatus,
                    Modifier.weight(1f).testTag("path_stop_status_${stop.knowledgePointId}"),
                )
                MasteryBadge(stop.masteryScore, Modifier.weight(1f).testTag("path_stop_mastery_${stop.knowledgePointId}"))
            }
        }
    }
}

/** Reading status chip shared by full-path rows and path stops. */
@Composable
private fun ReadingStatus(status: KnowledgeProgressStatus, modifier: Modifier = Modifier) {
    val colors = AgentGymThemeTokens.colors
    val (label, container, content) = when (status) {
        KnowledgeProgressStatus.COMPLETED -> Triple("阅读已完成", colors.successContainer, colors.success)
        KnowledgeProgressStatus.IN_PROGRESS -> Triple("学习中 · 继续", colors.infoContainer, colors.info)
        else -> Triple("阅读：未开始", colors.surfaceSubtle, colors.textSecondary)
    }
    StatusChip(label, color = content, container = container, modifier = modifier)
}

@Composable
private fun CourseOverview(course: CourseSummary, progress: List<ChapterReadingProgress>, onOpenMap: () -> Unit) {
    val total = progress.sumOf { it.totalKnowledgePoints }
    val completed = progress.sumOf { it.completedKnowledgePoints }
    val colors = AgentGymThemeTokens.colors
    Card(
        Modifier.fillMaxWidth().testTag("learn_course_overview"), shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.card),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(Spacing.MD), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
            FlowRow(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
                verticalArrangement = Arrangement.spacedBy(Spacing.XS),
            ) {
                Text(course.title, style = AppTextStyles.cardTitle, color = colors.textPrimary)
                Text(course.language.takeIf { it.isNotBlank() } ?: "未标注语言", style = AppTextStyles.metadata, color = colors.textSecondary)
            }
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                    Text("阅读进度 $completed / $total", style = AppTextStyles.bodyCompact, color = colors.textSecondary, modifier = Modifier.testTag("learn_course_progress"))
                    FrozenProgress(if (total == 0) 0f else completed.toFloat() / total, Modifier.testTag("learn_course_progress_bar"))
                }
                InlineActionButton("查看知识地图", onOpenMap, Modifier.testTag("knowledge_map_open"))
            }
        }
    }
}

@Composable
private fun ChapterHeader(chapter: ChapterOutline, progress: ChapterReadingProgress?, overview: ChapterTestOverview?, onOpenTest: () -> Unit) {
    val colors = AgentGymThemeTokens.colors
    Column(Modifier.padding(top = Spacing.SM), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        Text(
            chapter.title, style = AppTextStyles.sectionTitle, color = colors.textPrimary,
            modifier = Modifier.testTag("learn_chapter_${chapter.chapterId}").semantics { heading() },
        )
        chapter.summary?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = AppTextStyles.bodyCompact, color = colors.textSecondary)
        }
        FlowRow(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
            verticalArrangement = Arrangement.spacedBy(Spacing.XS),
        ) {
            progress?.let {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                    Text(
                        "阅读完成 ${it.completedKnowledgePoints} / ${it.totalKnowledgePoints}  ${it.percentLabel}",
                        style = AppTextStyles.metadata, color = colors.textSecondary,
                        modifier = Modifier.testTag("chapter_progress_${it.chapterId}"),
                    )
                    FrozenProgress(it.fraction, Modifier.testTag("chapter_progress_bar_${it.chapterId}"))
                }
            }
            // AG-BEG-02: chapters without a chapter test show no dead entry.
            overview?.takeIf { it.state != ChapterTestState.NoTest }?.let { ChapterTestEntry(it, onOpenTest) }
        }
    }
}

/** Existing attempt/lock/score branches; only their Learn entry is restyled. */
@Composable
private fun ChapterTestEntry(overview: ChapterTestOverview, onClick: () -> Unit) {
    val colors = AgentGymThemeTokens.colors
    val (label, container, content) = when (val state = overview.state) {
        ChapterTestState.NoTest -> Triple("暂无章节测试", colors.surfaceSubtle, colors.textSecondary)
        is ChapterTestState.Locked -> Triple("未解锁 · ${state.readingCompleted} / ${state.readingTotal}", colors.surfaceSubtle, colors.textSecondary)
        ChapterTestState.Ready -> when {
            overview.inProgressAttemptId != null -> Triple("进行中 ${overview.inProgressQuestionIndex?.plus(1) ?: 1} / ${overview.questionCount}", colors.infoContainer, colors.info)
            overview.passedEver -> Triple("已通过 ${overview.bestScore ?: 0} 分", colors.successContainer, colors.success)
            overview.attemptCount > 0 -> Triple("未通过 ${overview.bestScore ?: 0} 分", colors.errorContainer, colors.error)
            else -> Triple("尚未测试 · 可开始", colors.surfaceSubtle, colors.textSecondary)
        }
    }
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    Surface(
        Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .testTag("chapter_test_entry_${overview.chapterId}"),
        shape = MaterialTheme.shapes.medium, color = colors.card,
        border = BorderStroke(2.dp, if (pressed) colors.focus else Color.Transparent),
    ) {
        Column(Modifier.padding(horizontal = Spacing.SM, vertical = Spacing.XS), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
            Text("章节测试", style = AppTextStyles.button, color = colors.actionText)
            StatusChip(label, color = content, container = container)
        }
    }
}

@Composable
private fun KnowledgePointRow(point: KnowledgePointSummary, progress: KnowledgeProgress?, masteryScore: Int, onClick: () -> Unit) {
    val colors = AgentGymThemeTokens.colors
    val current = progress?.status == KnowledgeProgressStatus.IN_PROGRESS
    val supportingColor = if (current) MaterialTheme.colorScheme.onPrimaryContainer else colors.textSecondary
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    // The border and two status slots occupy the same space in all reading states.
    Surface(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { selected = current }.testTag("knowledge_point_${point.knowledgePointId}"),
        shape = MaterialTheme.shapes.medium,
        color = if (current) MaterialTheme.colorScheme.primaryContainer else colors.card,
        border = BorderStroke(2.dp, if (current || pressed) colors.focus else Color.Transparent),
    ) {
        Column(
            Modifier.padding(horizontal = Spacing.MD, vertical = Spacing.S12),
            verticalArrangement = Arrangement.spacedBy(Spacing.SM),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalAlignment = Alignment.CenterVertically) {
                Text(point.title, style = AppTextStyles.cardTitle, color = colors.textPrimary, modifier = Modifier.weight(1f).testTag("learn_kp_title_${point.knowledgePointId}"))
                Icon(AppIcons.ChevronRight, contentDescription = null, tint = supportingColor, modifier = Modifier.size(24.dp))
            }
            Text(point.summary, style = AppTextStyles.bodyCompact, color = supportingColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.SM), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                Text(difficultyLabel(point.difficulty), style = AppTextStyles.metadata, color = supportingColor)
                Text("约 ${point.estimatedMinutes} 分钟", style = AppTextStyles.metadata, color = supportingColor)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.SM)) {
                ReadingStatus(progress?.status ?: KnowledgeProgressStatus.NOT_STARTED, Modifier.weight(1f).testTag("knowledge_point_status_${point.knowledgePointId}"))
                MasteryBadge(masteryScore, Modifier.weight(1f).testTag("learn_mastery_${point.knowledgePointId}"))
            }
        }
    }
}

private fun difficultyLabel(difficulty: String?) = when (difficulty) {
    "foundation" -> "基础"
    "intermediate" -> "进阶"
    "advanced" -> "高级"
    else -> "未标注"
}
