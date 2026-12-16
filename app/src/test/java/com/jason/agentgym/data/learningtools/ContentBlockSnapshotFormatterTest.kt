package com.jason.agentgym.data.learningtools

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * ContentBlockSnapshotFormatter unit tests (P5-02B §22).
 *
 * Covers all six block types plus malformed optional JSON and the UNKNOWN
 * fallback. Every case must be deterministic and must NEVER throw.
 */
class ContentBlockSnapshotFormatterTest {

    @Test
    fun paragraphUsesTextVerbatim() {
        val text = "智能体可理解为能感知环境、基于目标做出自主决策的实体。"
        assertEquals(
            text,
            ContentBlockSnapshotFormatter.format(
                type = "paragraph",
                text = text,
                itemsJson = null,
                code = null,
                caption = null,
                headersJson = null,
                rowsJson = null,
            ),
        )
    }

    @Test
    fun bulletListJoinsItemsWithBulletPrefix() {
        val items = """["环境：智能体所处的外部世界","传感器：获取环境信息的入口"]"""
        assertEquals(
            "• 环境：智能体所处的外部世界\n• 传感器：获取环境信息的入口",
            ContentBlockSnapshotFormatter.format(
                type = "bullet_list",
                text = null,
                itemsJson = items,
                code = null,
                caption = null,
                headersJson = null,
                rowsJson = null,
            ),
        )
    }

    @Test
    fun numberedListJoinsItemsWithNumberedPrefix() {
        val items = """["简单反射：当前感知直接映射到动作","基于模型：维护内部世界状态"]"""
        assertEquals(
            "1. 简单反射：当前感知直接映射到动作\n2. 基于模型：维护内部世界状态",
            ContentBlockSnapshotFormatter.format(
                type = "numbered_list",
                text = null,
                itemsJson = items,
                code = null,
                caption = null,
                headersJson = null,
                rowsJson = null,
            ),
        )
    }

    @Test
    fun calloutUsesTextVerbatim() {
        val text = "判断一个系统是不是智能体时，不应只看是否使用 AI。"
        assertEquals(
            text,
            ContentBlockSnapshotFormatter.format(
                type = "callout",
                text = text,
                itemsJson = null,
                code = null,
                caption = null,
                headersJson = null,
                rowsJson = null,
            ),
        )
    }

    @Test
    fun codePreservesInternalNewlinesAndTrimsTrailingWhitespace() {
        val code = "Thought: 需要获取实时天气\nAction: get_weather(\"北京\")\nObservation: 晴，25℃\n\n"
        assertEquals(
            "Thought: 需要获取实时天气\nAction: get_weather(\"北京\")\nObservation: 晴，25℃",
            ContentBlockSnapshotFormatter.format(
                type = "code",
                text = null,
                itemsJson = null,
                code = code,
                caption = null,
                headersJson = null,
                rowsJson = null,
            ),
        )
    }

    @Test
    fun tableJoinsHeadersAndRows() {
        val headers = """["维度","Workflow","Agent"]"""
        val rows = """[["控制方式","预定义步骤与条件","围绕目标动态选择行动"],["可预测性","高","相对低"]]"""
        assertEquals(
            "维度 | Workflow | Agent\n控制方式 | 预定义步骤与条件 | 围绕目标动态选择行动\n可预测性 | 高 | 相对低",
            ContentBlockSnapshotFormatter.format(
                type = "table",
                text = null,
                itemsJson = null,
                code = null,
                caption = null,
                headersJson = headers,
                rowsJson = rows,
            ),
        )
    }

    @Test
    fun tableWithoutHeadersStillRendersRows() {
        val rows = """[["A","B"],["1","2"]]"""
        assertEquals(
            "A | B\n1 | 2",
            ContentBlockSnapshotFormatter.format(
                type = "table",
                text = null,
                itemsJson = null,
                code = null,
                caption = null,
                headersJson = null,
                rowsJson = rows,
            ),
        )
    }

    @Test
    fun malformedItemsJsonDegradesToEmptyAndFallsBackToText() {
        val snapshot = ContentBlockSnapshotFormatter.format(
            type = "bullet_list",
            text = "fallback text",
            itemsJson = "{not-json",
            code = null,
            caption = null,
            headersJson = null,
            rowsJson = null,
        )
        assertEquals("fallback text", snapshot)
    }

    @Test
    fun malformedHeadersJsonDegradesToEmptyRowsOnly() {
        val rows = """[["1","2"]]"""
        assertEquals(
            "1 | 2",
            ContentBlockSnapshotFormatter.format(
                type = "table",
                text = null,
                itemsJson = null,
                code = null,
                caption = null,
                headersJson = "[[[broken",
                rowsJson = rows,
            ),
        )
    }

    @Test
    fun malformedRowsJsonDegradesToEmptyHeadersOnly() {
        val headers = """["A","B"]"""
        assertEquals(
            "A | B",
            ContentBlockSnapshotFormatter.format(
                type = "table",
                text = null,
                itemsJson = null,
                code = null,
                caption = null,
                headersJson = headers,
                rowsJson = "not a matrix",
            ),
        )
    }

    @Test
    fun unknownPrefersTextThenCaptionThenEmpty() {
        val formatter = { text: String?, caption: String? ->
            ContentBlockSnapshotFormatter.format(
                type = "image",
                text = text,
                itemsJson = null,
                code = null,
                caption = caption,
                headersJson = null,
                rowsJson = null,
            )
        }
        assertEquals("正文", formatter("正文", "标题"))
        assertEquals("标题", formatter(null, "标题"))
        assertEquals("", formatter(null, null))
    }

    @Test
    fun emptyListAndEmptyTableProduceEmptyString() {
        assertEquals(
            "",
            ContentBlockSnapshotFormatter.format(
                type = "bullet_list",
                text = null,
                itemsJson = "[]",
                code = null,
                caption = null,
                headersJson = null,
                rowsJson = null,
            ),
        )
        assertEquals(
            "",
            ContentBlockSnapshotFormatter.format(
                type = "table",
                text = null,
                itemsJson = null,
                code = null,
                caption = null,
                headersJson = "[]",
                rowsJson = "[]",
            ),
        )
    }

    @Test
    fun neverThrowsOnAnyInputCombination() {
        val types = listOf("paragraph", "bullet_list", "numbered_list", "callout", "code", "table", "weird", "")
        val payloads = listOf(
            null,
            "",
            "x",
            "{",
            "[",
            "\"unclosed",
            "[[1,2]",
            """{"a":1}""",
            "[]",
            "null",
        )
        types.forEach { type ->
            payloads.forEach { value ->
                // None of these may throw; output is always a (possibly empty) String.
                ContentBlockSnapshotFormatter.format(
                    type = type,
                    text = value,
                    itemsJson = value,
                    code = value,
                    caption = value,
                    headersJson = value,
                    rowsJson = value,
                )
            }
        }
    }
}
