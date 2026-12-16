package com.jason.agentgym.feature.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jason.agentgym.core.ui.components.boldAnnotated
import com.jason.agentgym.core.ui.theme.Spacing
import com.jason.agentgym.core.ui.theme.AgentGymThemeTokens
import com.jason.agentgym.core.ui.theme.AppTextStyles
import androidx.compose.ui.draw.clip
import com.jason.agentgym.domain.model.ContentBlock
import com.jason.agentgym.domain.model.ContentBlockType

/**
 * Real renderers for the content block types:
 * paragraph / bullet_list / numbered_list / heading (AG-BEG-02) / callout /
 * code / table.
 *
 * Unknown types or unknown callout styles render with a safe default — they must
 * never crash the reader.
 */
@Composable
fun ContentBlockView(
    block: ContentBlock,
    modifier: Modifier = Modifier,
) {
    when (block.type) {
        ContentBlockType.PARAGRAPH -> ParagraphBlock(block, modifier)
        ContentBlockType.BULLET_LIST -> BulletListBlock(block, modifier)
        ContentBlockType.NUMBERED_LIST -> NumberedListBlock(block, modifier)
        ContentBlockType.HEADING -> HeadingBlock(block, modifier)
        ContentBlockType.CALLOUT -> CalloutBlock(block, modifier)
        ContentBlockType.CODE -> CodeBlock(block, modifier)
        ContentBlockType.TABLE -> TableBlock(block, modifier)
        ContentBlockType.UNKNOWN -> UnknownBlock(block, modifier)
    }
}

@Composable
private fun ParagraphBlock(
    block: ContentBlock,
    modifier: Modifier = Modifier,
) {
    block.text?.takeIf { it.isNotBlank() }?.let { text ->
        Text(
            text = boldAnnotated(text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = modifier
                .fillMaxWidth()
                .testTag("reader_paragraph"),
        )
    }
}

/** AG-BEG-02: in-card section heading (smaller than the card title). */
@Composable
private fun HeadingBlock(
    block: ContentBlock,
    modifier: Modifier = Modifier,
) {
    block.text?.takeIf { it.isNotBlank() }?.let { text ->
        Text(
            text = boldAnnotated(text),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = modifier
                .fillMaxWidth()
                .padding(top = Spacing.SM)
                .testTag("reader_heading"),
        )
    }
}

@Composable
private fun BulletListBlock(
    block: ContentBlock,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reader_bullet_list"),
        verticalArrangement = Arrangement.spacedBy(Spacing.SM),
    ) {
        block.items.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = boldAnnotated(item),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun NumberedListBlock(
    block: ContentBlock,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reader_numbered_list"),
        verticalArrangement = Arrangement.spacedBy(Spacing.SM),
    ) {
        block.items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = "${index + 1}.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = AgentGymThemeTokens.colors.textPrimary,
                )
                Text(
                    text = boldAnnotated(item),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * P5-03B: callouts use the frozen subtle surface and readable original text.
 * AG-BEG-02: the badge reflects the callout style — 术语 / 关键 / 注意 — and
 * unknown styles retain the same safe rendering, without changing content.
 */
@Composable
private fun CalloutBlock(
    block: ContentBlock,
    modifier: Modifier = Modifier,
) {
    val containerColor = AgentGymThemeTokens.colors.surfaceSubtle
    val contentColor = AgentGymThemeTokens.colors.textPrimary
    val badge = when (block.style) {
        "term" -> "术语"
        "key" -> "关键"
        "warning" -> "注意"
        else -> "提示"
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag("reader_callout"),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.MD),
            horizontalArrangement = Arrangement.spacedBy(Spacing.SM),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = badge,
                style = AppTextStyles.badge,
                color = contentColor,
                modifier = Modifier.padding(top = Spacing.XS),
            )
            block.text?.takeIf { it.isNotBlank() }?.let { text ->
                Text(
                    text = boldAnnotated(text),
                    style = AppTextStyles.body,
                    color = contentColor,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Code block: monospace, newlines + indentation preserved, horizontal scroll.
 * Text is never force-compressed into unreadable wrapping.
 */
@Composable
private fun CodeBlock(
    block: ContentBlock,
    modifier: Modifier = Modifier,
) {
    block.code?.takeIf { it.isNotBlank() }?.let { code ->
        Column(
            modifier = modifier
                .fillMaxWidth()
                .testTag("reader_code"),
            verticalArrangement = Arrangement.spacedBy(Spacing.XS),
        ) {
            block.language?.takeIf { it.isNotBlank() }?.let { language ->
                Text(
                    text = language,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AgentGymThemeTokens.colors.surfaceSubtle, MaterialTheme.shapes.small)
                    .horizontalScroll(rememberScrollState()),
            ) {
                Text(
                    text = code,
                    style = AppTextStyles.code,
                    color = MaterialTheme.colorScheme.onSurface,
                    softWrap = false,
                    modifier = Modifier.padding(Spacing.MD),
                )
            }
        }
    }
}

/**
 * Table: header row + data rows, fixed-width cells, horizontal scroll on narrow
 * phones — columns are never squeezed into unreadable widths.
 */
@Composable
private fun TableBlock(
    block: ContentBlock,
    modifier: Modifier = Modifier,
) {
    if (block.headers.isEmpty() && block.rows.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reader_table"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(AgentGymThemeTokens.colors.surfaceSubtle)
                .horizontalScroll(rememberScrollState()),
        ) {
            Column {
                if (block.headers.isNotEmpty()) {
                    Row(Modifier.background(AgentGymThemeTokens.colors.surfaceSubtle)) {
                        block.headers.forEach { header ->
                            TableCell(text = header, isHeader = true)
                        }
                    }
                }
                block.rows.forEach { row ->
                    Row(Modifier.background(MaterialTheme.colorScheme.surface)) {
                        row.forEach { cell ->
                            TableCell(text = cell, isHeader = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableCell(text: String, isHeader: Boolean) {
    Box(
        modifier = Modifier
            .width(TableColumnWidth)
            .background(
                if (isHeader) {
                    AgentGymThemeTokens.colors.surfaceSubtle
                } else {
                    MaterialTheme.colorScheme.surface
                },
            )
            .padding(horizontal = Spacing.SM, vertical = Spacing.SM),
    ) {
        Text(
            text = text,
            style = if (isHeader) AppTextStyles.cardTitle else AppTextStyles.body,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Safe fallback for unknown block types. */
@Composable
private fun UnknownBlock(
    block: ContentBlock,
    modifier: Modifier = Modifier,
) {
    Text(
        text = block.text?.takeIf { it.isNotBlank() } ?: "（无法识别的内容块）",
        style = AppTextStyles.body,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .testTag("reader_unknown_block")
            .padding(vertical = Spacing.SM),
    )
}

private val TableColumnWidth = 132.dp
