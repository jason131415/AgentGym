package com.jason.agentgym.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Immutable rendered question plus answer facts. Absence means unavailable, never live fallback. */
@Serializable
data class HistoricalQuestionSnapshot(
    val question: PracticeQuestion,
    val contentVersion: String,
    val selectedOptionIds: List<String> = emptyList(),
    val correctOptionIds: List<String> = question.correctOptionIds.sorted(),
    val provenance: String = "LIVE",
    val schemaVersion: Int = 1,
)

object QuestionSnapshotCodec {
    private val json = Json { encodeDefaults = true }
    fun encode(snapshot: HistoricalQuestionSnapshot): String = json.encodeToString(HistoricalQuestionSnapshot.serializer(), snapshot)
    fun decode(value: String?): HistoricalQuestionSnapshot? = value?.let {
        runCatching { json.decodeFromString(HistoricalQuestionSnapshot.serializer(), it) }.getOrNull()
    }
    fun encodeList(snapshots: List<HistoricalQuestionSnapshot>): String = json.encodeToString(ListSerializer(HistoricalQuestionSnapshot.serializer()), snapshots)
    fun decodeList(value: String?): List<HistoricalQuestionSnapshot> = value?.let {
        runCatching { json.decodeFromString(ListSerializer(HistoricalQuestionSnapshot.serializer()), it) }.getOrNull()
    }.orEmpty()
    fun freeze(question: PracticeQuestion, sessionId: String, contentVersion: String): HistoricalQuestionSnapshot =
        HistoricalQuestionSnapshot(question.copy(options = OptionShuffler.displayOptions(question.options, question.shuffleOptions, sessionId, question.questionId), shuffleOptions = false), contentVersion)
}
