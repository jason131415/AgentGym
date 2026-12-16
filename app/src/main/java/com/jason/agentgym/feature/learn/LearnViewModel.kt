package com.jason.agentgym.feature.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.core.datastore.LearningPathPreferencesRepository
import com.jason.agentgym.data.beginner.LearningPathRepository
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.domain.model.ChapterOutline
import com.jason.agentgym.domain.model.ChapterReadingProgress
import com.jason.agentgym.domain.model.ChapterTestOverview
import com.jason.agentgym.domain.model.CourseSummary
import com.jason.agentgym.domain.model.KnowledgeProgress
import com.jason.agentgym.domain.model.KnowledgeProgressStatus
import com.jason.agentgym.domain.model.LearningPath
import com.jason.agentgym.domain.model.LearningPathMode
import com.jason.agentgym.domain.model.LearningPathStop
import com.jason.agentgym.domain.model.LearningPathUnitProgress
import com.jason.agentgym.domain.model.KnowledgeMapSnapshot
import com.jason.agentgym.domain.repository.ChapterTestRepository
import com.jason.agentgym.domain.repository.ContentRepository
import com.jason.agentgym.domain.repository.LearningProgressRepository
import com.jason.agentgym.domain.repository.LearningInsightsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Bootstrap / import state for the Learn tab (P1-02). */
sealed interface ContentBootstrapState {
    data object Loading : ContentBootstrapState
    data object Ready : ContentBootstrapState
    data class Error(val message: String) : ContentBootstrapState
}

/**
 * Learn tab ViewModel: triggers the bundled-content import once and exposes the
 * Room-backed course outline plus P1-03 reading progress (chapter x/y and
 * per-KP status). Import runs off the main thread via [viewModelScope]; a
 * failure surfaces as [ContentBootstrapState.Error] instead of crashing the app
 * shell.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LearnViewModel @Inject constructor(
    private val contentRepository: ContentRepository,
    private val learningProgressRepository: LearningProgressRepository,
    insightsRepository: LearningInsightsRepository,
    chapterTestRepository: ChapterTestRepository,
    private val pathPreferences: LearningPathPreferencesRepository,
    private val pathRepository: LearningPathRepository,
) : ViewModel() {

    /** AG-BEG-03: selected path ordering, persisted; both modes share the same records. */
    val pathMode: StateFlow<LearningPathMode> = pathPreferences.pathMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LearningPathMode.RECOMMENDED)

    fun setPathMode(mode: LearningPathMode) {
        viewModelScope.launch { pathPreferences.setPathMode(mode) }
    }

    /** The bundled recommended path; null when the asset is absent (fallback: full list). */
    val recommendedPath: StateFlow<LearningPath?> = flow { emit(pathRepository.recommendedPath()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)


    val knowledgeMap: StateFlow<KnowledgeMapSnapshot?> = insightsRepository.observeKnowledgeMap(BUNDLED_COURSE_ID)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** chapterId -> chapter test overview (P4-01 §26 Learn entry). */
    val chapterTestOverviews: StateFlow<Map<String, ChapterTestOverview>> =
        chapterTestRepository.observeCourseOverviews(BUNDLED_COURSE_ID)
            .map { list -> list.associateBy { it.chapterId } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyMap(),
            )

    private val _bootstrapState =
        MutableStateFlow<ContentBootstrapState>(ContentBootstrapState.Loading)
    val bootstrapState: StateFlow<ContentBootstrapState> = _bootstrapState.asStateFlow()

    val course: StateFlow<CourseSummary?> = contentRepository.observeCourse(BUNDLED_COURSE_ID)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val chapters: StateFlow<List<ChapterOutline>> =
        contentRepository.observeChapters(BUNDLED_COURSE_ID)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    /** chapterId -> dynamic reading progress (completed / total). */
    val chapterProgress: StateFlow<Map<String, ChapterReadingProgress>> =
        chapters.flatMapLatest { outline ->
            if (outline.isEmpty()) {
                flowOf(emptyMap())
            } else {
                val progressFlows = outline.map { chapter ->
                    learningProgressRepository.observeChapterReadingProgress(chapter.chapterId)
                        .map { it.chapterId to it }
                }
                combine(progressFlows) { pairs -> pairs.toMap() }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap(),
        )

    /** knowledgePointId -> reading status (NOT_STARTED / IN_PROGRESS / COMPLETED). */
    val knowledgeProgress: StateFlow<Map<String, KnowledgeProgress>> =
        chapters.flatMapLatest { outline ->
            if (outline.isEmpty()) {
                flowOf(emptyMap())
            } else {
                val progressFlows = outline.map { chapter ->
                    learningProgressRepository.observeAllKnowledgeProgress(chapter.chapterId)
                }
                combine(progressFlows) { maps ->
                    maps.fold(emptyMap<String, KnowledgeProgress>()) { acc, map -> acc + map }
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap(),
        )

    /** AG-BEG-03: recommended-path units with stops resolved against content + progress. */
    val recommendedUnits: StateFlow<List<LearningPathUnitProgress>?> =
        combine(recommendedPath, chapters, knowledgeProgress, knowledgeMap) { path, outline, progress, map ->
            resolveUnits(path, outline, progress, map)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        ensureBundledContent()
    }

    /** Manual retry from the error state. */
    fun retryImport() {
        ensureBundledContent()
    }

    private fun ensureBundledContent() {
        viewModelScope.launch {
            _bootstrapState.value = ContentBootstrapState.Loading
            _bootstrapState.value = when (val result = contentRepository.ensureBundledContent()) {
                is ContentImportResult.Imported,
                is ContentImportResult.AlreadyCurrent,
                -> ContentBootstrapState.Ready

                is ContentImportResult.MalformedPackage -> ContentBootstrapState.Error("课程内容解析失败")
                is ContentImportResult.UnsupportedSchema ->
                    ContentBootstrapState.Error("不支持的课程包 Schema 版本：${result.schemaVersion}")

                is ContentImportResult.InvalidPackage -> ContentBootstrapState.Error("课程内容校验失败")
                is ContentImportResult.IntegrityMismatch -> ContentBootstrapState.Error("课程内容完整性校验失败")
                is ContentImportResult.BundledAssetMissing -> ContentBootstrapState.Error("内置课程文件缺失")
                is ContentImportResult.StorageFailure -> ContentBootstrapState.Error("课程数据存储失败")
            }
        }
    }

    /**
     * Resolve recommended-path units against current content and progress.
     * Stops whose knowledge point is missing from the content are skipped
     * (the path asset ships with the pack; this only guards stale assets).
     */
    private fun resolveUnits(
        path: LearningPath?,
        outline: List<ChapterOutline>,
        progress: Map<String, KnowledgeProgress>,
        map: KnowledgeMapSnapshot?,
    ): List<LearningPathUnitProgress>? {
        if (path == null) return null
        val kpById = outline.flatMap { chapter ->
            chapter.sections.flatMap { section ->
                section.knowledgePoints.map { chapter.title to it }
            }
        }.associate { (chapterTitle, kp) -> kp.knowledgePointId to (chapterTitle to kp) }
        val masteryById = map?.chapters.orEmpty().flatMap { it.sections }.flatMap { it.nodes }
            .associate { it.knowledgePointId to it.masteryScore }
        return path.units.map { unit ->
            val stops = (unit.requiredKnowledgePointIds.map { it to false } +
                unit.optionalKnowledgePointIds.map { it to true })
                .mapNotNull { (kpId, optional) ->
                    val (chapterTitle, kp) = kpById[kpId] ?: return@mapNotNull null
                    LearningPathStop(
                        knowledgePointId = kpId,
                        title = kp.title,
                        summary = kp.summary,
                        estimatedMinutes = kp.estimatedMinutes,
                        difficulty = kp.difficulty,
                        optional = optional,
                        chapterTitle = chapterTitle,
                        readingStatus = when (progress[kpId]?.status) {
                            KnowledgeProgressStatus.IN_PROGRESS -> KnowledgeProgressStatus.IN_PROGRESS
                            KnowledgeProgressStatus.COMPLETED -> KnowledgeProgressStatus.COMPLETED
                            else -> KnowledgeProgressStatus.NOT_STARTED
                        },
                        masteryScore = masteryById[kpId] ?: 0,
                    )
                }
            LearningPathUnitProgress(unit, stops)
        }
    }

    private companion object {
        /** Course id of the bundled Hello-Agents sample pack. */
        const val BUNDLED_COURSE_ID = "hello-agents.zh-cn"
    }
}
