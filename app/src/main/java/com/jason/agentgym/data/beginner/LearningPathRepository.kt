package com.jason.agentgym.data.beginner

import android.content.Context
import com.jason.agentgym.domain.model.LearningPath
import com.jason.agentgym.domain.model.LearningPathUnit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Loads the bundled AG-BEG-03 recommended learning path
 * (`content/beginner/learning-path.json`).
 *
 * The path is static teaching content over the same knowledge points the
 * content pack ships: read once from assets, cached in memory, fully offline.
 * A read failure surfaces as null — the Learn screen falls back to the full
 * chapter list and must never crash.
 */
@Singleton
class LearningPathRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** The recommended path, or null when the asset is missing/unreadable. */
    suspend fun recommendedPath(): LearningPath? = mutex.withLock {
        cached ?: runCatching { load() }.getOrNull().also { cached = it }
    }

    private fun load(): LearningPath? {
        val raw = runCatching {
            context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
        }.getOrNull() ?: return null
        val dto = json.decodeFromString(PathFileDto.serializer(), raw)
        val recommended = dto.recommended ?: return null
        return LearningPath(
            title = recommended.title,
            description = recommended.description,
            units = recommended.units.map { unit ->
                LearningPathUnit(
                    id = unit.id,
                    title = unit.title,
                    summary = unit.summary,
                    requiredKnowledgePointIds = unit.kpIds,
                    optionalKnowledgePointIds = unit.optionalKpIds,
                )
            },
        )
    }

    @Serializable
    private data class PathFileDto(val version: Int, val courseId: String, val recommended: RecommendedDto?)

    @Serializable
    private data class RecommendedDto(val title: String, val description: String, val units: List<UnitDto>)

    @Serializable
    private data class UnitDto(
        val id: String,
        val title: String,
        val summary: String,
        val kpIds: List<String> = emptyList(),
        val optionalKpIds: List<String> = emptyList(),
    )

    private var cached: LearningPath? = null
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = false }

    private companion object {
        const val ASSET_PATH = "content/beginner/learning-path.json"
    }
}
