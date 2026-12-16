package com.jason.agentgym

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.room3.RoomDatabase
import androidx.work.Configuration
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.data.progress.session.StudySessionTracker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * AgentGym application entry point.
 *
 * Responsibilities:
 *  - [HiltAndroidApp]: root of the Hilt dependency graph.
 *  - [Configuration.Provider]: bridges WorkManager with Hilt so future @HiltWorker
 *    workers can be constructed by [HiltWorkerFactory]. No business workers exist yet.
 *  - Injects [AppDatabase] so the Room3 content pipeline (KSP codegen + builder +
 *    v1->v2->v3 migrations) is exercised at startup.
 *  - P1-03: on startup, safely recovers any study session left open by a process
 *    death ([StudySessionTracker.recoverOpenSessions]) — the session is closed
 *    WITHOUT adding dead/background time (宁可少算).
 */
@HiltAndroidApp
class AgentGymApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var database: AppDatabase

    @Inject
    lateinit var sessionTracker: StudySessionTracker

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            sessionTracker.recoverOpenSessions()
        }
    }
}
