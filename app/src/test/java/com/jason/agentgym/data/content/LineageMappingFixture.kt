package com.jason.agentgym.data.content

import com.jason.agentgym.data.content.parser.ParsedContentPackage
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals

/** Normalize only explicit F replacement references; body payloads are never normalized. */
internal object LineageMappingFixture {
    fun chapters(pack:ParsedContentPackage):JsonArray {
        val ids=pack.dto.questions.associate { q ->
            val key=q.assessmentKey?:q.id
            if(key!=q.id) assertEquals("Explicit F replacement identity",key+".f2",q.id)
            q.id to key
        }
        fun restore(e:JsonElement,name:String=""):JsonElement=when(e) {
            is JsonObject->JsonObject(e.mapValues { (k,v)->restore(v,k) })
            is JsonArray->if(name in setOf("checkpointQuestionIds","chapterTestQuestionIds"))
                JsonArray(e.map { JsonPrimitive(ids.getValue(it.jsonPrimitive.content)) })
                else JsonArray(e.map { restore(it) })
            else->e
        }
        return restore(pack.jsonElement.jsonObject.getValue("chapters")).jsonArray
    }
}
