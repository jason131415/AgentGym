package com.jason.agentgym.data.content

import com.jason.agentgym.data.content.parser.ContentPackageParser
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals

/** Original E3 assertions remain fixed; MC's separate guard restores the complete D2 parent. */
internal object E3ContentPackageFixture {
    fun parseCurrentCh9To12Exact() = run {
        val file = File("../tools/content_e4/e3-asset.zip")
        val sha = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }
        assertEquals("daab7f983ca5f48eb3c616fb134d8e19f364a3a4a75688f9d12dad526380c06b", sha)
        val parser = ContentPackageParser()
        ZipFile(file).use { zip ->
            val bytes = zip.getInputStream(zip.getEntry("e3.json")).use { it.readBytes() }
            val assetSha = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            assertEquals("69b2713385d5323366e395fc9125a1e9ef5f040b71c001443218720f86f0438d", assetSha)
            val frozen = parser.parse(bytes.toString(Charsets.UTF_8))
            assertEquals("3.0+5caceca4e4c9.p6-02e3-ch9-ch12", frozen.dto.contentVersion)
            val current = FrozenFContentFixture.parse()
            val a = LineageMappingFixture.chapters(current)
            val b = frozen.jsonElement.jsonObject.getValue("chapters").jsonArray
            (9..12).forEach { n -> assertEquals("Frozen F Ch$n exact vs accepted E3", b[n-1], a[n-1]) }
            frozen
        }
    }
}
