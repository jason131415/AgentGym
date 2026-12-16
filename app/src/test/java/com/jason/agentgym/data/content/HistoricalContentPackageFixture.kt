package com.jason.agentgym.data.content

import com.jason.agentgym.data.content.parser.ContentPackageParser
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals

/** Freeze stage package assertions while checking current historical chapters exactly. */
internal object HistoricalContentPackageFixture {
    fun parse(stage: String, frozenChapters: IntRange) = run {
        val fixture = File("../tools/content_e3/historical-assets.zip")
        val sha = MessageDigest.getInstance("SHA-256").digest(fixture.readBytes())
            .joinToString("") { "%02x".format(it) }
        assertEquals("b338e7016676c24ca0abce6c08d3eb51a2a11c7ef5495f05a4df328683f829ec", sha)
        val parser = ContentPackageParser()
        ZipFile(fixture).use { zip ->
            fun raw(name: String) = zip.getInputStream(zip.getEntry("$name.json"))
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            val e2 = parser.parse(raw("e2"))
            assertEquals("3.0+5caceca4e4c9.p6-02e2-ch5-ch8", e2.dto.contentVersion)
            val current = FrozenFContentFixture.parse()
            val actual = LineageMappingFixture.chapters(current)
            val frozen = e2.jsonElement.jsonObject.getValue("chapters").jsonArray
            frozenChapters.forEach { n ->
                assertEquals("Historical Ch$n exact vs accepted E2", frozen[n-1], actual[n-1])
            }
            parser.parse(raw(stage))
        }
    }
}
