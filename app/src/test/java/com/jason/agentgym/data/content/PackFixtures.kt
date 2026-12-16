package com.jason.agentgym.data.content

import com.jason.agentgym.data.content.dto.ContentPackageDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Shared test fixtures for content-package tests: the verbatim sample pack (a
 * byte-identical copy of the baseline, see app/src/test/resources/content/) plus
 * JSON mutation helpers used to build deliberately broken packages.
 */
object PackFixtures {

    const val SAMPLE_RESOURCE_PATH = "content/hello-agents-ch01-v1.0.json"

    /** P4-01 (V1.1): bundled Ch1 with the 10 multi-KP chapter test questions. */
    const val V11_RESOURCE_PATH = "content/hello-agents-ch01-v1.1.json"

    /** Raw sample pack, byte-identical to the tracked baseline. */
    val sampleRaw: String by lazy {
        checkNotNull(javaClass.classLoader?.getResource(SAMPLE_RESOURCE_PATH)) {
            "Missing test resource: $SAMPLE_RESOURCE_PATH"
        }.readText(Charsets.UTF_8)
    }

    /** Raw V1.1 pack (21 questions / 10 chapter test refs). */
    val v11Raw: String by lazy {
        checkNotNull(javaClass.classLoader?.getResource(V11_RESOURCE_PATH)) {
            "Missing test resource: $V11_RESOURCE_PATH"
        }.readText(Charsets.UTF_8)
    }

    /** The 10 chapter test question ids of the V1.1 pack, in JSON order. */
    val v11ChapterTestIds: List<String> by lazy {
        val dto = dtoOf(v11Raw)
        dto.chapters.first().chapterTestQuestionIds.orEmpty()
    }

    private val json = Json { ignoreUnknownKeys = false }

    val sampleDto: ContentPackageDto by lazy {
        json.decodeFromString<ContentPackageDto>(sampleRaw)
    }

    /** Parses a (possibly mutated) pack string into a strict DTO. */
    fun dtoOf(raw: String): ContentPackageDto =
        json.decodeFromString<ContentPackageDto>(raw)

    /**
     * Loads the sample pack as a generic JSON tree, applies [transform] and
     * returns the compact JSON text (arrays keep their order; integrity metadata
     * is preserved unless the transform changes it).
     */
    fun mutatedRaw(transform: (JsonObject) -> JsonObject): String {
        val root = json.parseToJsonElement(sampleRaw) as JsonObject
        return json.encodeToString(JsonElement.serializer(), transform(root))
    }

    /**
     * Same mutation helper on the V1.1 pack (P4-01): the 10 chapter test
     * questions are present, so chapter-test-focused mutations start from V1.1.
     */
    fun mutatedRawV11(transform: (JsonObject) -> JsonObject): String {
        val root = json.parseToJsonElement(v11Raw) as JsonObject
        return json.encodeToString(JsonElement.serializer(), transform(root))
    }

    /** Replaces a top-level string field, e.g. schemaVersion. */
    fun setTopLevelString(name: String, value: String): (JsonObject) -> JsonObject = { root ->
        JsonObject(root.toMutableMap().apply { put(name, JsonPrimitive(value)) })
    }

    /** Appends a second copy of the first question (duplicate question id). */
    fun duplicateFirstQuestion(): (JsonObject) -> JsonObject = { root ->
        val questions = root["questions"]!!.let { it as kotlinx.serialization.json.JsonArray }
        JsonObject(
            root.toMutableMap().apply {
                put(
                    "questions",
                    kotlinx.serialization.json.JsonArray(
                        listOf(questions.first()) + questions,
                    ),
                )
            },
        )
    }

    /** Removes one knowledge point by id (breaks prerequisites / refs pointing to it). */
    fun removeKnowledgePoint(kpId: String): (JsonObject) -> JsonObject = { root ->
        val chapters = root["chapters"]!! as kotlinx.serialization.json.JsonArray
        val newChapters = kotlinx.serialization.json.JsonArray(
            chapters.map { chapter ->
                val chapterObj = chapter as JsonObject
                val sections = chapterObj["sections"]!! as kotlinx.serialization.json.JsonArray
                val newSections = kotlinx.serialization.json.JsonArray(
                    sections.map { section ->
                        val sectionObj = section as JsonObject
                        val kps = sectionObj["knowledgePoints"]!! as kotlinx.serialization.json.JsonArray
                        kotlinx.serialization.json.JsonObject(
                            sectionObj.toMutableMap().apply {
                                put(
                                    "knowledgePoints",
                                    kotlinx.serialization.json.JsonArray(
                                        kps.filterNot { (it as JsonObject)["id"] == JsonPrimitive(kpId) },
                                    ),
                                )
                            },
                        )
                    },
                )
                kotlinx.serialization.json.JsonObject(
                    chapterObj.toMutableMap().apply { put("sections", newSections) },
                )
            },
        )
        JsonObject(root.toMutableMap().apply { put("chapters", newChapters) })
    }

    /** Overrides the checkpoint question ids of the first card. */
    fun setFirstCardCheckpoints(questionIds: List<String>): (JsonObject) -> JsonObject = { root ->
        val chapters = root["chapters"]!! as kotlinx.serialization.json.JsonArray
        var patched = false
        val newChapters = kotlinx.serialization.json.JsonArray(
            chapters.map { chapter ->
                val chapterObj = chapter as JsonObject
                val sections = chapterObj["sections"]!! as kotlinx.serialization.json.JsonArray
                val newSections = kotlinx.serialization.json.JsonArray(
                    sections.map { section ->
                        val sectionObj = section as JsonObject
                        val kps = sectionObj["knowledgePoints"]!! as kotlinx.serialization.json.JsonArray
                        val newKps = kotlinx.serialization.json.JsonArray(
                            kps.map { kp ->
                                val kpObj = kp as JsonObject
                                val cards = kpObj["cards"]!! as kotlinx.serialization.json.JsonArray
                                val newCards = kotlinx.serialization.json.JsonArray(
                                    cards.mapIndexed { index, card ->
                                        if (!patched && index == 0) {
                                            patched = true
                                            val cardObj = card as JsonObject
                                            kotlinx.serialization.json.JsonObject(
                                                cardObj.toMutableMap().apply {
                                                    put(
                                                        "checkpointQuestionIds",
                                                        kotlinx.serialization.json.JsonArray(
                                                            questionIds.map { JsonPrimitive(it) },
                                                        ),
                                                    )
                                                },
                                            )
                                        } else {
                                            card
                                        }
                                    },
                                )
                                kotlinx.serialization.json.JsonObject(
                                    kpObj.toMutableMap().apply { put("cards", newCards) },
                                )
                            },
                        )
                        kotlinx.serialization.json.JsonObject(
                            sectionObj.toMutableMap().apply { put("knowledgePoints", newKps) },
                        )
                    },
                )
                kotlinx.serialization.json.JsonObject(
                    chapterObj.toMutableMap().apply { put("sections", newSections) },
                )
            },
        )
        JsonObject(root.toMutableMap().apply { put("chapters", newChapters) })
    }

    /** Replaces the first chapter's chapterTestQuestionIds (P4-01 / V1.1). */
    fun setChapterTestQuestionIds(questionIds: List<String>): (JsonObject) -> JsonObject = { root ->
        val chapters = root["chapters"]!! as kotlinx.serialization.json.JsonArray
        val first = chapters.first() as JsonObject
        val newFirst = kotlinx.serialization.json.JsonObject(
            first.toMutableMap().apply {
                put(
                    "chapterTestQuestionIds",
                    kotlinx.serialization.json.JsonArray(questionIds.map { JsonPrimitive(it) }),
                )
            },
        )
        JsonObject(
            root.toMutableMap().apply {
                put("chapters", kotlinx.serialization.json.JsonArray(listOf(newFirst) + chapters.drop(1)))
            },
        )
    }

    /** Removes the first chapter's chapterTestQuestionIds entirely (V1.0 style). */
    fun removeChapterTestQuestionIds(): (JsonObject) -> JsonObject = { root ->
        val chapters = root["chapters"]!! as kotlinx.serialization.json.JsonArray
        val first = chapters.first() as JsonObject
        val newFirst = kotlinx.serialization.json.JsonObject(
            first.toMutableMap().apply { remove("chapterTestQuestionIds") },
        )
        JsonObject(
            root.toMutableMap().apply {
                put("chapters", kotlinx.serialization.json.JsonArray(listOf(newFirst) + chapters.drop(1)))
            },
        )
    }

    /** Overrides a question's correctOptionIds. */
    fun setQuestionCorrectOptions(questionId: String, optionIds: List<String>): (JsonObject) -> JsonObject =
        { root ->
            val questions = root["questions"]!! as kotlinx.serialization.json.JsonArray
            val newQuestions = kotlinx.serialization.json.JsonArray(
                questions.map { question ->
                    val q = question as JsonObject
                    if (q["id"] == JsonPrimitive(questionId)) {
                        kotlinx.serialization.json.JsonObject(
                            q.toMutableMap().apply {
                                put(
                                    "correctOptionIds",
                                    kotlinx.serialization.json.JsonArray(
                                        optionIds.map { JsonPrimitive(it) },
                                    ),
                                )
                            },
                        )
                    } else {
                        question
                    }
                },
            )
            JsonObject(root.toMutableMap().apply { put("questions", newQuestions) })
        }

    /** Overrides a question's reviewStatus. */
    fun setQuestionReviewStatus(questionId: String, status: String): (JsonObject) -> JsonObject =
        { root ->
            val questions = root["questions"]!! as kotlinx.serialization.json.JsonArray
            val newQuestions = kotlinx.serialization.json.JsonArray(
                questions.map { question ->
                    val q = question as JsonObject
                    if (q["id"] == JsonPrimitive(questionId)) {
                        kotlinx.serialization.json.JsonObject(
                            q.toMutableMap().apply { put("reviewStatus", JsonPrimitive(status)) },
                        )
                    } else {
                        question
                    }
                },
            )
            JsonObject(root.toMutableMap().apply { put("questions", newQuestions) })
        }

    /** Replaces the whole integrity block (used to forge a wrong hash). */
    fun setIntegrity(payloadSha256: String): (JsonObject) -> JsonObject = { root ->
        JsonObject(
            root.toMutableMap().apply {
                put(
                    "integrity",
                    buildJsonObject {
                        put("algorithm", "sha256")
                        put("payloadSha256", payloadSha256)
                    },
                )
            },
        )
    }
}
