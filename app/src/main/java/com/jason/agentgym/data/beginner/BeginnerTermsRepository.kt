package com.jason.agentgym.data.beginner

import android.content.Context
import com.jason.agentgym.domain.model.BeginnerTerm
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Loads the bundled beginner glossary (AG-BEG-02) from assets.
 *
 * The bundled terms are static teaching content: read once from
 * `content/beginner/beginner-terms.json`, cached in memory, fully offline.
 * A read failure surfaces as an empty list — the glossary page must never
 * crash the app.
 */
@Singleton
class BeginnerTermsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** Terms in pack order (knowledge point order) — the glossary keeps it. */
    suspend fun terms(): List<BeginnerTerm> = mutex.withLock {
        cached ?: runCatching { load() }.getOrDefault(emptyList()).also { cached = it }
    }

    private fun load(): List<BeginnerTerm> {
        val raw = context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
        val dto = json.decodeFromString(TermsFileDto.serializer(), raw)
        return dto.terms.map {
            BeginnerTerm(
                id = it.id,
                term = it.term,
                en = it.en,
                definition = it.definition,
                knowledgePointId = it.knowledgePointId,
                knowledgePointTitle = it.knowledgePointTitle,
            )
        }
    }

    @Serializable
    private data class TermsFileDto(val version: Int, val terms: List<TermDto>)

    @Serializable
    private data class TermDto(
        val id: String,
        val term: String,
        val en: String,
        val definition: String,
        val knowledgePointId: String,
        val knowledgePointTitle: String,
    )

    private var cached: List<BeginnerTerm>? = null
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = false }

    private companion object {
        const val ASSET_PATH = "content/beginner/beginner-terms.json"
    }
}
