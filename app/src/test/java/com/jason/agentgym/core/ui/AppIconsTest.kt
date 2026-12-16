package com.jason.agentgym.core.ui

import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import com.jason.agentgym.core.ui.components.AppIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Detects the P0 failure: parsing SVG nodes without adding any VectorPath. */
class AppIconsTest {
    @Test fun everyIconContainsFilledRenderableNodesAtTheFrozenSize() {
        val icons = listOf(
            AppIcons.Home, AppIcons.Learn, AppIcons.Practice, AppIcons.Review, AppIcons.Profile,
            AppIcons.Back, AppIcons.Map, AppIcons.Play, AppIcons.Check, AppIcons.Clock,
            AppIcons.ChevronRight, AppIcons.Warning, AppIcons.Book, AppIcons.Target, AppIcons.Stats,
            AppIcons.Error, AppIcons.Favorite, AppIcons.Note, AppIcons.Highlight, AppIcons.Search, AppIcons.Info,
        )
        icons.forEach { icon ->
            val paths = paths(icon.root)
            assertTrue("${icon.name}: no renderable path", paths.isNotEmpty())
            assertTrue("${icon.name}: empty/invisible fill", paths.all { it.pathData.isNotEmpty() && it.fill != null && it.fillAlpha > 0f })
            assertTrue("${icon.name}: unexpected stroke", paths.all { it.stroke == null && it.strokeLineWidth == 0f })
            assertEquals(24.dp, icon.defaultWidth)
            assertEquals(24.dp, icon.defaultHeight)
            assertEquals(24f, icon.viewportWidth, 0f)
            assertEquals(24f, icon.viewportHeight, 0f)
        }
    }

    private fun paths(group: VectorGroup): List<VectorPath> = group.flatMap { node ->
        when (node) {
            is VectorPath -> listOf(node)
            is VectorGroup -> paths(node)
            else -> emptyList()
        }
    }
}
