package com.jason.agentgym.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.core.datastore.LearningPathPreferencesRepository
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.beginner.LearningPathRepository
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.domain.model.HomeDashboard
import com.jason.agentgym.domain.model.LearningPath
import com.jason.agentgym.domain.model.LearningPathMode
import com.jason.agentgym.domain.repository.ContentRepository
import com.jason.agentgym.domain.repository.LearningInsightsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val contentRepository: ContentRepository,
    insightsRepository: LearningInsightsRepository,
    private val timeProvider: TimeProvider,
    pathPreferences: LearningPathPreferencesRepository,
    pathRepository: LearningPathRepository,
) : ViewModel() {
    private val now = MutableStateFlow(timeProvider.nowMillis())

    /** AG-BEG-03: the "继续学习" target follows the selected learning path. */
    val pathMode: StateFlow<LearningPathMode> = pathPreferences.pathMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LearningPathMode.RECOMMENDED)

    private val recommendedPathOrder = flow { emit(pathRepository.recommendedPath()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val dashboard: StateFlow<HomeDashboard?> = combine(now, pathMode, recommendedPathOrder) { n, mode, path ->
        Triple(n, mode, path)
    }.flatMapLatest { (n, mode, path) ->
        val order = if (mode == LearningPathMode.RECOMMENDED) path?.orderedKnowledgePointIds else null
        insightsRepository.observeHomeDashboard(COURSE_ID, n, order)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * AG-UI-01: header data for the immersive-growth home. Station semantics
     * come from the recommended path asset; the full-course mode keeps chapter
     * semantics and never shows station numbering.
     */
    val pathHeader: StateFlow<HomePathHeader?> =
        combine(pathMode, recommendedPathOrder, dashboard) { mode, path, dash ->
            dash?.let { buildPathHeader(mode, path, it) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val importError = MutableStateFlow<String?>(null)

    init { ensureContent() }

    fun refreshNow() { now.value = timeProvider.nowMillis() }
    fun retryImport() = ensureContent()

    private fun ensureContent() {
        viewModelScope.launch {
            importError.value = when (contentRepository.ensureBundledContent()) {
                is ContentImportResult.Imported, is ContentImportResult.AlreadyCurrent -> null
                else -> "课程加载失败，请重试"
            }
        }
    }

    private fun buildPathHeader(
        mode: LearningPathMode,
        path: LearningPath?,
        dash: HomeDashboard,
    ): HomePathHeader {
        val courseFraction = if (dash.totalKnowledgePoints > 0) {
            dash.completedKnowledgePoints.toFloat() / dash.totalKnowledgePoints
        } else null
        val header = HomePathHeader(
            mode = mode,
            courseLabel = "全课程 ${dash.completedKnowledgePoints} / ${dash.totalKnowledgePoints}",
            courseFraction = courseFraction,
        )
        val units = path?.units
        if (mode != LearningPathMode.RECOMMENDED || units.isNullOrEmpty()) {
            // Full-course mode (or missing path asset) keeps chapter semantics.
            val chapter = dash.learningTarget?.chapterTitle
            return header.copy(stationLabel = if (chapter.isNullOrBlank()) "完整课程" else "完整课程 · $chapter")
        }

        // Design C: the station strip always reflects the real path asset, so
        // the learner sees all 14 stations and which steps are already read.
        val stations = units.mapIndexed { index, unit ->
            val stops = unit.requiredKnowledgePointIds + unit.optionalKnowledgePointIds
            HomeStation(
                number = index + 1,
                name = unit.title.replace(STATION_PREFIX, ""),
                stepCompleted = stops.map { it in dash.completedKnowledgePointIds },
            )
        }
        val target = dash.learningTarget
        val stationIndex = target?.let { t ->
            units.indexOfFirst { unit ->
                t.knowledgePointId in unit.requiredKnowledgePointIds ||
                    t.knowledgePointId in unit.optionalKnowledgePointIds
            }
        } ?: -1
        val currentStation = stations.getOrNull(stationIndex)
        val stationLabel = if (currentStation == null) {
            "全部 ${units.size} 站已完成"
        } else {
            "第 ${currentStation.number} / ${units.size} 站 · ${currentStation.name}"
        }
        val currentStepIndex = if (currentStation == null || target == null) {
            null
        } else {
            val unit = units[stationIndex]
            val stops = unit.requiredKnowledgePointIds + unit.optionalKnowledgePointIds
            stops.indexOf(target.knowledgePointId).takeIf { it >= 0 }
        }
        val stepLabel = currentStepIndex?.let { "第 ${it + 1} / ${currentStation?.totalSteps} 步" }
        val goalHint = currentStation?.let { station ->
            if (station.isComplete) {
                "「${station.name}」已全部读完，下一站见"
            } else {
                "完成本站 ${station.totalSteps} 步，点亮「${station.name}」"
            }
        } ?: "全部 ${units.size} 站已完成，可以去做练习巩固"
        return header.copy(
            stationLabel = stationLabel,
            stepLabel = stepLabel,
            stationProgressLabel = currentStation?.let { "本站 ${it.completedSteps} / ${it.totalSteps}" },
            stations = stations,
            currentStationIndex = stationIndex.takeIf { it >= 0 },
            currentStepIndex = currentStepIndex,
            stationGoalHint = goalHint,
        )
    }

    private companion object {
        const val COURSE_ID = "hello-agents.zh-cn"

        /** Unit titles already carry the "第一站 · " numbering; the header adds its own. */
        val STATION_PREFIX = Regex("^第.{1,4}站\\s*·\\s*")
    }
}

/** AG-UI-01: home header describing where the learner is on their path. */
data class HomePathHeader(
    val mode: LearningPathMode,
    val stationLabel: String? = null,
    val stationProgressLabel: String? = null,
    val stepLabel: String? = null,
    val courseLabel: String,
    val courseFraction: Float?,
    /** Recommended-path station strip; empty in full-course mode. */
    val stations: List<HomeStation> = emptyList(),
    val currentStationIndex: Int? = null,
    val currentStepIndex: Int? = null,
    val stationGoalHint: String? = null,
)

/**
 * One station of the recommended path. [stepCompleted] keeps the real per-step
 * reading state, so the strip and the segment bar never guess contiguity.
 */
data class HomeStation(
    val number: Int,
    val name: String,
    val stepCompleted: List<Boolean>,
) {
    val totalSteps: Int get() = stepCompleted.size
    val completedSteps: Int get() = stepCompleted.count { it }
    val isComplete: Boolean get() = totalSteps > 0 && completedSteps == totalSteps
}
