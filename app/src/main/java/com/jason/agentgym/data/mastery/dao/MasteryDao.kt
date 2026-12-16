package com.jason.agentgym.data.mastery.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.jason.agentgym.core.database.UserMasteryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MasteryDao {
    @Query("SELECT * FROM user_mastery WHERE knowledgePointId IN (:knowledgePointIds)")
    fun observeForKnowledgePoints(knowledgePointIds: List<String>): Flow<List<UserMasteryEntity>>

    @Query("SELECT * FROM user_mastery WHERE knowledgePointId = :knowledgePointId LIMIT 1")
    fun observe(knowledgePointId: String): Flow<UserMasteryEntity?>

    @Query("SELECT * FROM user_mastery WHERE knowledgePointId = :knowledgePointId LIMIT 1")
    suspend fun find(knowledgePointId: String): UserMasteryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UserMasteryEntity)

    @Query("SELECT knowledgePointId FROM user_mastery WHERE knowledgePointId IN (:knowledgePointIds)")
    suspend fun existingIds(knowledgePointIds: List<String>): List<String>
}
