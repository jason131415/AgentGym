package com.jason.agentgym.data.content

import com.jason.agentgym.data.content.parser.CanonicalSha256
import com.jason.agentgym.data.content.parser.ContentPackageParser
import com.jason.agentgym.data.content.validator.ContentPackageValidator
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * AG-BEG-03: the AG-BEG-02 pilot pack is no longer the bundled course (the
 * full 16-chapter pack is — see [BeginnerFullCourseAssetTest]), but it stays
 * in the APK as an upgrade-path fixture: it is the pack an upgrading pilot
 * installation imports first, so its integrity must keep being verified.
 * Verbatim reuse of its 5 KPs / 10 questions inside the full pack is gated by
 * [BeginnerFullCourseAssetTest].
 */
class BeginnerPilotAssetTest {
    private val packPath = "src/main/assets/content/hello-agents/beginner-pilot-v1.0.json"

    @Test fun pilotFixtureParsesValidatesAndMatchesCanonicalIntegrity() {
        val parsed = ContentPackageParser().parse(File(packPath).readText(Charsets.UTF_8))
        assertEquals("1.2", parsed.dto.schemaVersion)
        assertEquals("hello-agents.zh-cn.chapter01.sample", parsed.dto.packageId)
        assertEquals("hello-agents.zh-cn", parsed.dto.course.id)
        assertEquals(parsed.dto.integrity!!.payloadSha256, CanonicalSha256.of(parsed.jsonElement))
        assertEquals(emptyList<Any>(), ContentPackageValidator().validate(parsed.dto))
    }
}
