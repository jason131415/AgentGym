package com.jason.agentgym.data.content.parser

import com.jason.agentgym.data.content.PackFixtures
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/** Shared fixed digest with the Python producer's Ch1 golden test. */
class Ch1ProducerCanonicalTest {
    @Test
    fun v11AssetMatchesProducerGoldenSha() {
        val element = Json {}.parseToJsonElement(PackFixtures.v11Raw)
        assertEquals(
            "b3157360de1bb480ec60d3ebcc551730bb14f4bd038f146c843fdc1810f3e765",
            CanonicalSha256.of(element),
        )
    }
}
