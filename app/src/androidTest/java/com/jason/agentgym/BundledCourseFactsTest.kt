package com.jason.agentgym

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jason.agentgym.domain.model.BundledCourseFacts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * AG-UI-02 anti-drift guard: the About page quotes [BundledCourseFacts], which
 * must equal the course assets this APK actually ships. Parsing the packaged
 * assets (not source-tree files) means a content update that forgets the About
 * model fails here instead of shipping stale numbers.
 */
@RunWith(AndroidJUnit4::class)
class BundledCourseFactsTest {

    private val assets get() = InstrumentationRegistry.getInstrumentation().targetContext.assets

    @Test
    fun bundledCourseFactsMatchPackagedCourseAssets() {
        val course = readJson("content/hello-agents/beginner-full-v1.0.json")
        val chapters = course.getValue("chapters").jsonArray
        val sections = chapters.sumOf { it.jsonObject.getValue("sections").jsonArray.size }
        val knowledgePoints = chapters.sumOf { chapter ->
            chapter.jsonObject.getValue("sections").jsonArray.sumOf { section ->
                section.jsonObject.getValue("knowledgePoints").jsonArray.size
            }
        }
        val questions = course.getValue("questions").jsonArray.size

        val path = readJson("content/beginner/learning-path.json")
        val stations = path.getValue("recommended").jsonObject.getValue("units").jsonArray.size

        val terms = readJson("content/beginner/beginner-terms.json").getValue("terms").jsonArray.size

        val facts = BundledCourseFacts.Bundled
        assertEquals("chapters", facts.chapters, chapters.size)
        assertEquals("sections", facts.sections, sections)
        assertEquals("knowledge points", facts.knowledgePoints, knowledgePoints)
        assertEquals("questions", facts.questions, questions)
        assertEquals("recommended path stations", facts.learningPathStations, stations)
        assertEquals("terms", facts.terms, terms)
    }

    private fun readJson(assetPath: String): JsonObject =
        assets.open(assetPath).bufferedReader().use { reader ->
            Json.parseToJsonElement(reader.readText()).jsonObject
        }
}
