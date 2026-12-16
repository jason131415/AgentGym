package com.jason.agentgym.data.content.parser

import com.jason.agentgym.data.content.dto.ContentPackageDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** A strictly parsed content package: raw text, generic JSON tree and typed DTO. */
data class ParsedContentPackage(
    val rawJson: String,
    val jsonElement: JsonElement,
    val dto: ContentPackageDto,
)

/**
 * Strict content-package parser.
 *
 * - `ignoreUnknownKeys = false`: unknown keys fail (schema sets
 *   `additionalProperties: false` on every object).
 * - required DTO fields have no defaults, so a missing key throws
 *   [kotlinx.serialization.MissingFieldException] instead of being filled in.
 * - a valid JSON document that is not a JSON object fails here as well.
 */
class ContentPackageParser {

    private val json: Json = Json {
        ignoreUnknownKeys = false
        isLenient = false
    }

    fun parse(rawJson: String): ParsedContentPackage {
        val element = json.parseToJsonElement(rawJson)
        val dto = json.decodeFromString<ContentPackageDto>(rawJson)
        return ParsedContentPackage(
            rawJson = rawJson,
            jsonElement = element,
            dto = dto,
        )
    }
}
