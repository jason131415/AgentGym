package com.jason.agentgym.icon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jason.agentgym.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises Android resource selection and themed path cutouts on actual devices. */
@RunWith(AndroidJUnit4::class)
class LauncherIconInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun render(drawable: Drawable, size: Int = 1080): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(it))
        }

    @Test fun bothManifestIconsResolveAndRenderAtLauncherSizes() {
        val info = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertEquals(R.mipmap.ic_launcher, info.icon)
        assertEquals("AgentGym", context.packageManager.getApplicationLabel(info).toString())
        for (id in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            val icon = requireNotNull(context.getDrawable(id))
            for (size in listOf(48, 64)) {
                val bitmap = render(icon, size)
                assertEquals(255, bitmap.getPixel(size / 2, size / 2) ushr 24)
                assertEquals("No opaque rectangle outside the rounded mask", 0, bitmap.getPixel(0, 0) ushr 24)
                assertTrue("A blue background must be present", bitmap.getPixel(size / 2, size / 4) and 255 > 150)
            }
        }
    }

    @Test fun platformSelectsLegacyOrAdaptiveResourceForItsApi() {
        for (id in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            val icon = requireNotNull(context.getDrawable(id))
            if (Build.VERSION.SDK_INT >= 26) assertTrue(icon is AdaptiveIconDrawable)
            else assertFalse(icon.javaClass.name.contains("AdaptiveIconDrawable"))
        }
    }

    @Test fun nativeMonochromePreservesTransparentPathAndOpaqueFlag() {
        val mono = requireNotNull(context.getDrawable(R.drawable.ic_launcher_monochrome))
        val bitmap = render(mono)
        assertEquals("The winding path must remain a hole", 0, bitmap.getPixel(570, 620) ushr 24)
        assertEquals("The mountain must remain solid", 255, bitmap.getPixel(400, 690) ushr 24)
        assertEquals("The summit flag must remain solid", 255, bitmap.getPixel(600, 310) ushr 24)
        if (Build.VERSION.SDK_INT >= 33) {
            val adaptive = context.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
            assertNotNull(adaptive.monochrome)
        }
    }
}
