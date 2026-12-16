package com.jason.agentgym.data.content.parser

import com.jason.agentgym.data.content.PackFixtures
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Canonical payload integrity (P0-03 §integrity):
 *  - Kotlin-computed canonical SHA-256 of the sample pack MUST equal the fixed
 *    acceptance hash;
 *  - a forged hash is detected (canonical hash differs from declared one).
 */
class CanonicalSha256Test {

    private val json = Json { ignoreUnknownKeys = false }

    @Test
    fun canonicalSha256MatchesFixedBaseline() {
        val element = json.parseToJsonElement(PackFixtures.sampleRaw)

        assertEquals(
            "Canonical SHA-256 must match the fixed acceptance baseline",
            CanonicalSha256.SAMPLE_PACK_EXPECTED_SHA256,
            CanonicalSha256.of(element),
        )
    }

    @Test
    fun canonicalJsonRemovesIntegrityAndSortsKeys() {
        // canonicalString canonicalizes the tree as-is; the integrity block is
        // removed exactly like canonicalBytes does before hashing.
        val root = json.parseToJsonElement(PackFixtures.sampleRaw) as kotlinx.serialization.json.JsonObject
        val withoutIntegrity = kotlinx.serialization.json.JsonObject(
            LinkedHashMap<String, kotlinx.serialization.json.JsonElement>().apply {
                root.entries.filterNot { it.key == "integrity" }.forEach { put(it.key, it.value) }
            },
        )
        val canonical = CanonicalSha256.canonicalString(withoutIntegrity)

        // Top-level `integrity` must be gone.
        assertEquals(false, canonical.contains("\"integrity\""))

        // Keys sorted lexicographically -> "assets" is the first top-level key.
        assertEquals(true, canonical.startsWith("{\"assets\""))

        // Compact: no separator whitespace (in-string spaces are content and stay).
        assertEquals(false, canonical.contains("\", \""))
        assertEquals(false, canonical.contains("\": \""))

        // Chinese text stays raw UTF-8 (not \uXXXX escapes).
        assertEquals(true, canonical.contains("第一章 初识智能体"))
        assertEquals(false, canonical.contains("\\u7b2c"))
    }

    @Test
    fun forgedHashIsDetected() {
        val mutatedRaw = PackFixtures.mutatedRaw(
            PackFixtures.setIntegrity("0000000000000000000000000000000000000000000000000000000000000000"),
        )
        val element = json.parseToJsonElement(mutatedRaw)

        // The canonical hash of the SAME payload is unchanged by the integrity block,
        // so it still differs from the forged declared value.
        assertEquals(
            CanonicalSha256.SAMPLE_PACK_EXPECTED_SHA256,
            CanonicalSha256.of(element),
        )
    }
}
