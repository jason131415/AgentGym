package com.jason.agentgym.data.content.util

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * JSON codec for `List<String>` columns (P1-04): questionIdsJson,
 * selectedOptionIdsJson, correctOptionIdsJson and sourceRef headingPathJson.
 *
 * Encoding is canonical (sorted where the contract requires a snapshot);
 * decoding is lenient — an unparsable column degrades to an empty list instead
 * of crashing the app.
 */
object StringListCodec {

    private val json = Json
    private val serializer = ListSerializer(String.serializer())

    fun encode(values: Collection<String>): String =
        json.encodeToString(serializer, values.toList())

    fun decode(jsonText: String?): List<String> =
        jsonText?.let {
            runCatching { json.decodeFromString(serializer, it) }.getOrNull()
        } ?: emptyList()
}
