package com.jason.agentgym.data.content

import com.jason.agentgym.data.content.parser.CanonicalSha256
import com.jason.agentgym.data.content.parser.ContentPackageParser
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals

/** Original Git bytes; no normalization or database reconstruction. */
internal object FrozenFContentFixture {
    fun parse() = run {
        val raw = File("src/androidTest/assets/p6-02f/f-question2-parent.json").readBytes()
        assertEquals("5b0ab11dda2cbceadfe89b34aabf92e94e91fc0a6b3371e7860754bd6262dbc6",
            MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) })
        ContentPackageParser().parse(raw.toString(Charsets.UTF_8)).also {
            assertEquals("3.0+5caceca4e4c9.p6-02f-question2", it.dto.contentVersion)
            assertEquals("00faa4c8295069922d2074a881ff9378481a33ce5027ce8c97f25aed90514068", CanonicalSha256.of(it.jsonElement))
            assertEquals(CanonicalSha256.of(it.jsonElement), it.dto.integrity!!.payloadSha256)
        }
    }
}
