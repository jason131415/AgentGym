package com.jason.agentgym

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * P5-01B2A production configuration gate.
 *
 * Runs on the installed (debug) APK and verifies the production contract:
 *  - applicationId stays com.jason.agentgym;
 *  - versionName = 1.2.0, versionCode = 7;
 *  - android:allowBackup is NOT enabled (FLAG_ALLOW_BACKUP unset);
 *  - requested permissions do NOT include android.permission.INTERNET
 *    (the app is offline-only; the only permissions present are WorkManager /
 *    AndroidX-library system permissions such as WAKE_LOCK /
 *    ACCESS_NETWORK_STATE / RECEIVE_BOOT_COMPLETED / FOREGROUND_SERVICE);
 *  - the app itself exports only the launcher MainActivity; the debug APK may
 *    additionally carry exported library tooling activities (Compose Preview /
 *    androidx.activity) that are absent from the release APK
 *    (InitializationProvider is removed at merge time).
 */
@RunWith(AndroidJUnit4::class)
class ReleaseConfigInstrumentedTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val packageName = "com.jason.agentgym"

    @Test
    fun productionApplicationIdVersionCodeAndVersionNameAreExact() {
        assertEquals(packageName, context.packageName)
        val info = context.packageManager.getPackageInfo(
            packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES or PackageManager.GET_PROVIDERS,
        )
        assertEquals("1.2.0", info.versionName)
        assertEquals(7, info.versionCode)
    }

    @Test
    fun allowBackupIsDisabled() {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        val flagAllowBackup = ApplicationInfo.FLAG_ALLOW_BACKUP
        assertFalse(
            "FLAG_ALLOW_BACKUP must NOT be set (no account / no cloud sync)",
            (info.flags and flagAllowBackup) != 0,
        )
    }

    @Test
    fun internetPermissionIsNotRequested() {
        val info = context.packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions?.toList().orEmpty()
        assertTrue(
            "merged manifest must list some permissions (WorkManager system perms)",
            requested.isNotEmpty(),
        )
        assertFalse(
            "android.permission.INTERNET must never be requested",
            requested.contains("android.permission.INTERNET"),
        )
    }

    @Test
    fun onlyLauncherActivityIsExported() {
        val info = context.packageManager.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES or PackageManager.GET_PROVIDERS)
        val exported = info.activities
            ?.filter { it.exported }
            ?.map { it.name }
            .orEmpty()
        // The app itself exports exactly one component: the launcher MainActivity.
        // Debug-only tooling (Compose Preview + androidx.activity) may add exported
        // library activities; the release APK ships only MainActivity — verified
        // against the release artifact with aapt during P5-01B2A artifact validation.
        val appOwned = exported.filter { it.startsWith("com.jason.agentgym") }
        assertEquals(
            "the app must export only the launcher MainActivity",
            listOf("com.jason.agentgym.MainActivity"),
            appOwned,
        )
        val allowedDebugTooling = setOf(
            "androidx.compose.ui.tooling.PreviewActivity",
            "androidx.activity.ComponentActivity",
        )
        val unexpected = exported - allowedDebugTooling - appOwned.toSet()
        assertTrue("unexpected exported components: $unexpected", unexpected.isEmpty())
        // androidx.startup.InitializationProvider must be removed at merge time.
        val providers = info.providers?.map { it.name }.orEmpty()
        assertFalse(
            "InitializationProvider must be removed from the merged manifest",
            providers.any { it.contains("InitializationProvider") },
        )
        // Sanity: instrumentation itself is attached to this package.
        assertEquals(packageName, InstrumentationRegistry.getInstrumentation().targetContext.packageName)
    }
}
