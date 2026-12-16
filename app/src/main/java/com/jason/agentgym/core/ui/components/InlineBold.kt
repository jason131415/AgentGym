package com.jason.agentgym.core.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

/**
 * Renders `**bold**` spans inside teaching text (AG-BEG-02 beginner content
 * uses them for emphasis). Unpaired markers render literally, never crash.
 *
 * Shared by the reader content blocks and the glossary term definitions.
 */
fun boldAnnotated(text: String): AnnotatedString = buildAnnotatedString {
    var index = 0
    while (index < text.length) {
        val start = text.indexOf("**", index)
        if (start < 0) {
            append(text.substring(index))
            break
        }
        append(text.substring(index, start))
        val end = text.indexOf("**", start + 2)
        if (end < 0) {
            append(text.substring(start))
            break
        }
        append(text.substring(start + 2, end))
        val boldStart = length - (end - start - 2)
        addStyle(SpanStyle(fontWeight = FontWeight.Bold), boldStart, length)
        index = end + 2
    }
}
