package com.jason.agentgym.icon

import java.io.File
import java.nio.ByteBuffer
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the real resource chain and API24 density fallback, without Android mocks. */
class LauncherIconResourceContractTest {
    private val main = File("src/main")
    private val android = "http://schemas.android.com/apk/res/android"
    private fun xml(file: File) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
    }.newDocumentBuilder().parse(file)

    @Test fun manifestReferencesLauncherAndRoundResources() {
        val app = xml(File(main, "AndroidManifest.xml")).getElementsByTagName("application").item(0)
        assertEquals("@mipmap/ic_launcher", app.attributes.getNamedItemNS(android, "icon").nodeValue)
        assertEquals("@mipmap/ic_launcher_round", app.attributes.getNamedItemNS(android, "roundIcon").nodeValue)
        assertEquals("@string/app_name", app.attributes.getNamedItemNS(android, "label").nodeValue)
    }

    @Test fun adaptiveLayersResolveForBothLauncherVariants() {
        for (name in listOf("ic_launcher", "ic_launcher_round")) {
            val doc = xml(File(main, "res/mipmap-anydpi-v26/$name.xml"))
            assertEquals("adaptive-icon", doc.documentElement.tagName)
            for ((layer, resource) in mapOf(
                "background" to "ic_launcher_background",
                "foreground" to "ic_launcher_foreground",
                "monochrome" to "ic_launcher_monochrome",
            )) {
                val reference = doc.getElementsByTagName(layer).item(0).attributes.getNamedItemNS(android, "drawable").nodeValue
                assertEquals("@drawable/$resource", reference)
                assertTrue(File(main, "res/drawable/$resource.xml").isFile)
            }
        }
    }

    @Test fun monochromeIsSingleColorWithTransparentLearningPath() {
        val doc = xml(File(main, "res/drawable/ic_launcher_monochrome.xml"))
        val paths = doc.getElementsByTagName("path")
        var hasCutout = false
        for (i in 0 until paths.length) {
            val attrs = paths.item(i).attributes
            assertEquals("#FFFFFF", attrs.getNamedItemNS(android, "fillColor").nodeValue)
            hasCutout = hasCutout || attrs.getNamedItemNS(android, "fillType")?.nodeValue == "evenOdd"
        }
        assertTrue("The learning path must be a transparent cutout", hasCutout)
    }

    @Test fun legacyBitmapsCoverAllDensitiesWithAlphaAndCorrectSize() {
        for ((density, size) in mapOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)) {
            for (name in listOf("ic_launcher", "ic_launcher_round")) {
                val bytes = File(main, "res/mipmap-$density/$name.png").readBytes()
                assertEquals("PNG", String(bytes, 1, 3, Charsets.US_ASCII))
                assertEquals("IHDR", String(bytes, 12, 4, Charsets.US_ASCII))
                val header = ByteBuffer.wrap(bytes)
                assertEquals(size, header.getInt(16))
                assertEquals(size, header.getInt(20))
                assertEquals("8-bit RGBA is required for clean transparent corners", 8, bytes[24].toInt())
                assertEquals(6, bytes[25].toInt())
            }
        }
    }
}
