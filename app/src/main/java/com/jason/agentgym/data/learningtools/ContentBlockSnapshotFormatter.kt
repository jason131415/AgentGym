package com.jason.agentgym.data.learningtools

import com.jason.agentgym.domain.model.ContentBlockType
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Deterministic formatter that converts the CURRENT [ContentBlock] storage
 * fields into the user-readable `blockTextSnapshot` (P5-02 §7 / §12).
 *
 * Hard rules:
 *  - RAW JSON is NEVER stored as the snapshot — lists / tables are normalized
 *    into readable text.
 *  - Deterministic: the same storage fields always produce the same text.
 *  - NEVER throws: malformed optional JSON degrades to empty lists / empty
 *    matrix instead of crashing (same lenient philosophy as StringListCodec).
 *
 * Frozen formatting rules:
 *  - paragraph : `text`
 *  - callout   : `text`
 *  - bullet_list   : "• item" per entry, joined with "\n"
 *  - numbered_list : "1. item", "2. item", … joined with "\n"
 *  - code      : the `code` verbatim — internal indentation / line breaks are
 *    preserved; only trailing whitespace is trimmed; never flattened to one line
 *  - table     : headers joined with " | " per line, each row joined with
 *    " | ", lines joined with "\n" (e.g. "A | B\n1 | 2\n3 | 4")
 *  - UNKNOWN   : `text` first, then `caption`, then ""
 */
object ContentBlockSnapshotFormatter {

    private val json = Json
    private val listSerializer = ListSerializer(String.serializer())
    private val matrixSerializer = ListSerializer(ListSerializer(String.serializer()))

    /**
     * @param type        storage `type` string (e.g. "paragraph", "bullet_list").
     * @param text        paragraph / callout text.
     * @param itemsJson   bullet / numbered list items (JSON array of strings).
     * @param code        code block source.
     * @param caption     optional caption (UNKNOWN fallback).
     * @param headersJson table headers (JSON array of strings).
     * @param rowsJson    table rows (JSON array of arrays of strings).
     */
    fun format(
        type: String,
        text: String?,
        itemsJson: String?,
        code: String?,
        caption: String?,
        headersJson: String?,
        rowsJson: String?,
    ): String =
        when (ContentBlockType.fromStorage(type)) {
            ContentBlockType.PARAGRAPH -> text?.trimEnd() ?: ""
            ContentBlockType.HEADING -> text?.trimEnd() ?: ""
            ContentBlockType.CALLOUT -> text?.trimEnd() ?: ""
            ContentBlockType.BULLET_LIST -> {
                val items = decodeList(itemsJson)
                if (items.isNotEmpty()) {
                    items.joinToString("\n") { "• $it" }
                } else {
                    text?.trimEnd() ?: ""
                }
            }
            ContentBlockType.NUMBERED_LIST -> {
                val items = decodeList(itemsJson)
                if (items.isNotEmpty()) {
                    items.mapIndexed { index, item -> "${index + 1}. $item" }
                        .joinToString("\n")
                } else {
                    text?.trimEnd() ?: ""
                }
            }
            ContentBlockType.CODE -> code?.trimEnd() ?: ""
            ContentBlockType.TABLE -> formatTable(headersJson, rowsJson)
            ContentBlockType.UNKNOWN -> text?.trimEnd() ?: caption?.trimEnd() ?: ""
        }

    private fun formatTable(headersJson: String?, rowsJson: String?): String {
        val headers = decodeList(headersJson)
        val rows = decodeMatrix(rowsJson)
        val lines = mutableListOf<String>()
        if (headers.isNotEmpty()) {
            lines += headers.joinToString(" | ")
        }
        rows.forEach { row ->
            lines += row.joinToString(" | ")
        }
        return lines.joinToString("\n")
    }

    private fun decodeList(jsonText: String?): List<String> =
        jsonText?.let {
            runCatching { json.decodeFromString(listSerializer, it) }.getOrNull()
        } ?: emptyList()

    private fun decodeMatrix(jsonText: String?): List<List<String>> =
        jsonText?.let {
            runCatching { json.decodeFromString(matrixSerializer, it) }.getOrNull()
        } ?: emptyList()
}
