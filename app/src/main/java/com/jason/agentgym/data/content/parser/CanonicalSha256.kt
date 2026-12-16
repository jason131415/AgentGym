package com.jason.agentgym.data.content.parser

import java.security.MessageDigest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Canonical payload hashing (P0-03 `integrity.payloadSha256`).
 *
 * The algorithm is defined by the content contract and MUST be reproduced
 * byte-for-byte by producers and consumers:
 *
 *  1. Remove the top-level `integrity` object from the JSON document.
 *  2. Recursively sort the keys of every JSON object in lexicographic order.
 *  3. Keep every JSON array's element order unchanged.
 *  4. Serialize as compact JSON — no whitespace, no newlines.
 *  5. Encode as UTF-8. Non-ASCII characters (e.g. Chinese) are written as raw
 *     UTF-8, never escaped as `\uXXXX`.
 *  6. SHA-256 over those bytes, hex-encoded lowercase.
 *
 * The sample pack's canonical payload MUST hash to
 * `1b09aeaeb136cbd20259b89d7f358a904e72784336293bac51335302e3df0fb7`
 * (verified by CanonicalSha256Test).
 */
object CanonicalSha256 {

    const val SAMPLE_PACK_EXPECTED_SHA256 =
        "1b09aeaeb136cbd20259b89d7f358a904e72784336293bac51335302e3df0fb7"

    private const val TOP_LEVEL_INTEGRITY_KEY = "integrity"

    /** Computes the canonical SHA-256 of a parsed JSON document (without `integrity`). */
    fun of(root: JsonElement): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest
            .digest(canonicalBytes(root))
            .joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    /** Serializes a JSON document to its canonical UTF-8 bytes (top-level `integrity` removed). */
    fun canonicalBytes(root: JsonElement): ByteArray {
        val objectRoot = root as? JsonObject
            ?: error("Content package root must be a JSON object")
        val withoutIntegrity = JsonObject(
            LinkedHashMap<String, JsonElement>().apply {
                objectRoot.entries
                    .filterNot { it.key == TOP_LEVEL_INTEGRITY_KEY }
                    .forEach { put(it.key, it.value) }
            },
        )
        return canonicalString(withoutIntegrity).toByteArray(Charsets.UTF_8)
    }

    /** Canonical compact JSON text (object keys sorted recursively, arrays kept in order). */
    fun canonicalString(root: JsonElement): String {
        val sb = StringBuilder()
        write(sb, root)
        return sb.toString()
    }

    private fun write(sb: StringBuilder, element: JsonElement) {
        when (element) {
            is JsonObject -> {
                sb.append('{')
                val entries = element.entries.sortedBy { it.key }
                entries.forEachIndexed { index, (key, value) ->
                    if (index > 0) sb.append(',')
                    writeString(sb, key)
                    sb.append(':')
                    write(sb, value)
                }
                sb.append('}')
            }

            is JsonArray -> {
                sb.append('[')
                element.forEachIndexed { index, value ->
                    if (index > 0) sb.append(',')
                    write(sb, value)
                }
                sb.append(']')
            }

            is JsonPrimitive -> {
                if (element.isString) {
                    writeString(sb, element.content)
                } else {
                    // numbers / booleans / null keep their source literal
                    sb.append(element.content)
                }
            }

            is JsonNull -> sb.append("null")
        }
    }

    /**
     * JSON string escaping matching the content contract: quote, backslash and
     * control characters are escaped with the standard short JSON escapes
     * (`\n`, `\r`, `\t`, `\b`, `\f`) and `\uXXXX` for the remaining control
     * characters; all other code points (including CJK) are written as-is so
     * the output is raw UTF-8 (no `\uXXXX` for non-ASCII).
     */
    private fun writeString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch < ' ') {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }
}
