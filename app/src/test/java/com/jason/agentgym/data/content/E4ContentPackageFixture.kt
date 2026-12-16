package com.jason.agentgym.data.content

import com.jason.agentgym.data.content.parser.ContentPackageParser
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals

/** Original E4 assertions use immutable E4; current bodies/mapping targets remain exact. */
internal object E4ContentPackageFixture {
    fun parse()=ZipFile(File("../tools/content_f/e4-baseline.zip")).use { z ->
        val raw=z.getInputStream(z.getEntry("e4.json")).use { it.readBytes() }
        assertEquals("7e4e8da59b21314198c77b798ad0db93dffcb339354078deb898253c17c4aad9",MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) })
        val parser=ContentPackageParser();val frozen=parser.parse(raw.toString(Charsets.UTF_8))
        val current=FrozenFContentFixture.parse()
        assertEquals(frozen.jsonElement.jsonObject.getValue("chapters"),LineageMappingFixture.chapters(current))
        frozen
    }
}
