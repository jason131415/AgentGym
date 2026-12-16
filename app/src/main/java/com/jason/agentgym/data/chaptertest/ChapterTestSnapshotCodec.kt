package com.jason.agentgym.data.chaptertest

import com.jason.agentgym.domain.model.ChapterTestQuestionSnapshot
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * JSON codec for `chapter_test_attempt.questionSnapshotsJson` (P4-01 §10).
 *
 * Encoding is canonical (kotlinx-serialization); decoding is lenient — an
 * unparsable column degrades to an empty list instead of crashing the app. The
 * repository treats an empty snapshot list as an attempt with no questions
 * (defensive; snapshots are always frozen at creation).
 */
object ChapterTestSnapshotCodec {

    private val json = Json
    private val serializer = ListSerializer(ChapterTestQuestionSnapshot.serializer())

    fun encode(snapshots: List<ChapterTestQuestionSnapshot>): String =
        json.encodeToString(serializer, snapshots)

    fun decode(jsonText: String?): List<ChapterTestQuestionSnapshot> =
        jsonText?.let {
            runCatching { json.decodeFromString(serializer, it) }.getOrNull()
        } ?: emptyList()
}
