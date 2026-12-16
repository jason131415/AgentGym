package com.jason.agentgym.core.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp

/**
 * Minimal self-contained vector icons for the five bottom tabs.
 *
 * Built directly on [ImageVector.Builder] (no material-icons dependency). Path data
 * is the standard Material Design icon set (Apache-2.0), rendered with a single
 * fill and tinted by the [Icon] composable at usage site.
 */
object AppIcons {

    val Home: ImageVector by lazy { tabIcon("Home", "M10,20v-6h4v6h5v-8h3L12,3 2,12h3v8z") }

    val Learn: ImageVector by lazy {
        tabIcon(
            "Learn",
            "M21,5c-1.11,-0.35 -2.33,-0.5 -3.5,-0.5 -1.95,0 -4.05,0.4 -5.5,1.5 " +
                "-1.45,-1.1 -3.55,-1.5 -5.5,-1.5S2.45,4.9 1,6v14.65c0,0.25 0.25,0.5 0.5,0.5 " +
                "0.1,0 0.15,-0.05 0.25,-0.05C3.1,20.45 5.05,20 6.5,20c1.95,0 4.05,0.4 5.5,1.5 " +
                "1.35,-0.85 3.8,-1.5 5.5,-1.5 1.65,0 3.35,0.3 4.75,1.05 0.1,0.05 0.15,0.05 " +
                "0.25,0.05 0.25,0 0.5,-0.25 0.5,-0.5V6C22.4,5.55 21.75,5.25 21,5zM21,18.5 " +
                "c-1.1,-0.35 -2.3,-0.5 -3.5,-0.5 -1.7,0 -4.15,0.65 -5.5,1.5V8c1.35,-0.85 " +
                "3.8,-1.5 5.5,-1.5 1.2,0 2.4,0.15 3.5,0.5V18.5z",
        )
    }

    val Practice: ImageVector by lazy {
        tabIcon(
            "Practice",
            "M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25zM20.71,7.04c0.39,-0.39 " +
                "0.39,-1.02 0,-1.41l-2.34,-2.34c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83 " +
                "3.75,3.75 1.83,-1.83z",
        )
    }

    val Review: ImageVector by lazy {
        tabIcon(
            "Review",
            "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8 " +
                "c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 " +
                "-6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z",
        )
    }

    val Profile: ImageVector by lazy {
        tabIcon(
            "Profile",
            "M12,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4 -4,1.79 -4,4 1.79,4 4,4z" +
                "M12,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z",
        )
    }

    val Back: ImageVector by lazy {
        tabIcon(
            "Back",
            "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z",
        )
    }

    val Map: ImageVector by lazy { tabIcon("Map", "M20.5,3 15,5.1 9,3 3.5,4.9C3.2,5 3,5.3 3,5.6V20l6,-2.1 6,2.1 5.5,-1.9c0.3,-0.1 0.5,-0.4 0.5,-0.7V3.6c0,-0.4 -0.2,-0.6 -0.5,-0.6zM14,17.6l-4,-1.4V5.4l4,1.4v10.8z") }
    val Play: ImageVector by lazy { tabIcon("Play", "M8,5v14l11,-7z") }
    val Check: ImageVector by lazy { tabIcon("Check", "M9,16.2 4.8,12l-1.4,1.4L9,19 21,7l-1.4,-1.4z") }
    val Clock: ImageVector by lazy { tabIcon("Clock", "M12,2a10,10 0,1 0,0 20a10,10 0,0 0,0 -20zM13,7v5.4l3.5,2.1 -1,1.6L11,13V7z") }
    val ChevronRight: ImageVector by lazy { tabIcon("ChevronRight", "m9,6 6,6 -6,6 -1.4,-1.4L12.2,12 7.6,7.4z") }
    val Warning: ImageVector by lazy { tabIcon("Warning", "M1,21h22L12,2zM13,18h-2v-2h2zM13,14h-2v-4h2z") }
    val Book: ImageVector get() = Learn
    val Target: ImageVector by lazy { tabIcon("Target", "M12,2a10,10 0,1 0,0 20a10,10 0,0 0,0 -20zM12,5a7,7 0,1 1,0 14a7,7 0,0 1,0 -14zM12,8a4,4 0,1 0,0 8a4,4 0,0 0,0 -8z") }
    val Stats: ImageVector by lazy { tabIcon("Stats", "M3,17h4v4H3zM10,10h4v11h-4zM17,3h4v18h-4z") }
    val Error: ImageVector by lazy { tabIcon("Error", "M12,2a10,10 0,1 0,0 20a10,10 0,0 0,0 -20zM13,17h-2v-2h2zM13,13h-2V7h2z") }

    val Favorite: ImageVector by lazy { tabIcon("Favorite", "M17,3H7c-1.1,0 -2,0.9 -2,2v16l7,-3 7,3V5c0,-1.1 -0.9,-2 -2,-2z") }
    val Note: ImageVector by lazy { tabIcon("Note", "M14,2H6c-1.1,0 -2,0.9 -2,2v16c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V8zM14,3.5L18.5,8H14zM8,12h8v2H8zM8,16h8v2H8z") }
    val Highlight: ImageVector by lazy { tabIcon("Highlight", "M17,3 21,7 10,18H6v-4zM3,20h18v2H3z") }
    val Search: ImageVector by lazy { tabIcon("Search", "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5c0,-3.59 -2.91,-6.5 -6.5,-6.5S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79L20,21.49 21.49,20zM9.5,14a4.5,4.5 0,1 1,0 -9a4.5,4.5 0,0 1,0 9z") }
    val Info: ImageVector by lazy { tabIcon("Info", "M12,2a10,10 0,1 0,0 20a10,10 0,0 0,0 -20zM11,7h2v2h-2zM11,11h2v6h-2z") }

    private fun tabIcon(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
            autoMirror = name == "Back" || name == "ChevronRight",
        ).apply {
            // These legacy contours span 22 units. Normalize them optically to
            // the frozen centered 20-unit body without changing their path data.
            val normalize = name == "Learn" || name == "Warning"
            if (normalize) addGroup(pivotX = 12f, pivotY = 12f, scaleX = 10f / 11f, scaleY = 10f / 11f)
            // addPathNodes parses only; Builder.addPath attaches renderable nodes.
            // AndroidX ImageVector.Builder API, verified against ui-android 1.12.1.
            addPath(
                pathData = addPathNodes(pathData),
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            )
            if (normalize) clearGroup()
        }.build()
}


