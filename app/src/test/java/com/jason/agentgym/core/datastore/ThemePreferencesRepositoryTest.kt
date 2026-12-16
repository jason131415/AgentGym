package com.jason.agentgym.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Theme / DataStore persistence tests (pure JVM, real DataStore on a temp file).
 *
 * Verifies the P1-01 contract:
 *  - default mode is SYSTEM
 *  - setting LIGHT / DARK / SYSTEM persists and is read back
 *  - a brand-new repository instance reading the same file still sees DARK
 *    (equivalent of "app restart keeps the theme").
 *
 * Windows/JVM platform note (DataStore b/203087070):
 *  In plain JVM tests `android.os.Build.VERSION.SDK_INT` is 0, so DataStore
 *  falls back to java.io.File.renameTo, which on Windows cannot replace an
 *  existing target. Consequence: one file can be written at most once per test
 *  JVM run. On a real device (API 26+) DataStore uses Files.move(ATOMIC_MOVE)
 *  and repeated writes work normally. To keep the tests green on Windows while
 *  still covering every write path, each write below targets a fresh file and
 *  each repository instance performs exactly one write; the restart test keeps
 *  the same file across instances (one write per instance).
 */
class ThemePreferencesRepositoryTest {

    @Test
    fun `defaults to system theme`() = runTest {
        withRepository(testScheduler) { repository ->
            assertEquals(ThemeMode.SYSTEM, repository.themeMode.first())
        }
    }

    @Test
    fun `theme persists across repository restart`() = runTest {
        val file = tempFile()
        val scope1 = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        try {
            // First "run": read default, then set DARK.
            val firstRepository = createRepository(file, scope1)
            assertEquals(ThemeMode.SYSTEM, firstRepository.themeMode.first())
            firstRepository.setThemeMode(ThemeMode.DARK)
            assertEquals(ThemeMode.DARK, firstRepository.themeMode.first())

            // Stop the first "run" before opening the file again.
            scope1.cancel()

            // Second "run": a fresh repository + fresh DataStore on the same file
            // simulates app restart — the value must still be DARK.
            val scope2 = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
            val restartedRepository = createRepository(file, scope2)
            assertEquals(ThemeMode.DARK, restartedRepository.themeMode.first())
            scope2.cancel()
        } finally {
            file.delete()
        }
    }

    @Test
    fun `theme follows setThemeMode updates`() = runTest {
        // Each mode is written to a fresh file and read back from a fresh
        // repository (see class KDoc for why writes are one-per-file on Windows).
        withRepository(testScheduler) { repository ->
            assertEquals(ThemeMode.SYSTEM, repository.themeMode.first())
            repository.setThemeMode(ThemeMode.LIGHT)
            assertEquals(ThemeMode.LIGHT, repository.themeMode.first())
        }
        withRepository(testScheduler) { repository ->
            assertEquals(ThemeMode.SYSTEM, repository.themeMode.first())
            repository.setThemeMode(ThemeMode.DARK)
            assertEquals(ThemeMode.DARK, repository.themeMode.first())
        }
        withRepository(testScheduler) { repository ->
            assertEquals(ThemeMode.SYSTEM, repository.themeMode.first())
            repository.setThemeMode(ThemeMode.SYSTEM)
            assertEquals(ThemeMode.SYSTEM, repository.themeMode.first())
        }
    }

    private suspend fun withRepository(
        scheduler: TestCoroutineScheduler,
        block: suspend (ThemePreferencesRepository) -> Unit,
    ) {
        val file = tempFile()
        val scope = CoroutineScope(UnconfinedTestDispatcher(scheduler))
        try {
            block(createRepository(file, scope))
        } finally {
            scope.cancel()
            file.delete()
        }
    }

    /** Unique temp path that does not exist yet (see class KDoc). */
    private fun tempFile(): File {
        val dir = File(System.getProperty("user.dir"), "build/test-tmp").apply { mkdirs() }
        return File(dir, "agentgym_theme_test_${UUID.randomUUID()}.preferences_pb")
    }

    private fun createRepository(
        file: File,
        scope: CoroutineScope,
    ): ThemePreferencesRepository {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file },
        )
        return ThemePreferencesRepository(dataStore)
    }
}
