package com.jason.agentgym.core.database

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Internal access for device tests that must mutate the same Room instance as the UI. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface DatabaseAccessEntryPoint {
    fun appDatabase(): AppDatabase
}
