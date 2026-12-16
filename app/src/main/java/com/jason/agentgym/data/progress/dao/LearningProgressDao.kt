package com.jason.agentgym.data.progress.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.jason.agentgym.core.database.StudySessionEntity
import com.jason.agentgym.core.database.UserCardProgressEntity
import com.jason.agentgym.core.database.UserKnowledgeProgressEntity
import kotlinx.coroutines.flow.Flow

/**
 * Room3 DAO for the user-owned learning tables (P1-03).
 *
 * No foreign keys to content tables anywhere in this DAO: user data is protected
 * from course content replacement by construction.
 */
@Dao
interface LearningProgressDao {

    // ---- user_knowledge_progress ----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKnowledgeProgress(entity: UserKnowledgeProgressEntity)

    @Query("SELECT * FROM user_knowledge_progress WHERE knowledgePointId = :knowledgePointId LIMIT 1")
    fun observeKnowledgeProgress(knowledgePointId: String): Flow<UserKnowledgeProgressEntity?>

    @Query("SELECT * FROM user_knowledge_progress WHERE knowledgePointId IN (:knowledgePointIds)")
    fun observeKnowledgeProgressFor(knowledgePointIds: List<String>): Flow<List<UserKnowledgeProgressEntity>>

    @Query("SELECT * FROM user_knowledge_progress WHERE knowledgePointId = :knowledgePointId LIMIT 1")
    suspend fun findKnowledgeProgress(knowledgePointId: String): UserKnowledgeProgressEntity?

    @Query("SELECT * FROM user_knowledge_progress")
    suspend fun findAllKnowledgeProgress(): List<UserKnowledgeProgressEntity>

    // ---- user_card_progress ----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCardProgress(entity: UserCardProgressEntity)

    @Query("SELECT * FROM user_card_progress WHERE cardId = :cardId LIMIT 1")
    fun observeCardProgress(cardId: String): Flow<UserCardProgressEntity?>

    @Query("SELECT * FROM user_card_progress WHERE cardId = :cardId LIMIT 1")
    suspend fun findCardProgress(cardId: String): UserCardProgressEntity?

    @Query("SELECT * FROM user_card_progress WHERE knowledgePointId = :knowledgePointId")
    suspend fun findCardProgressForKnowledgePoint(knowledgePointId: String): List<UserCardProgressEntity>

    @Query("SELECT * FROM user_card_progress")
    suspend fun findAllCardProgress(): List<UserCardProgressEntity>

    // ---- study_session ----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(entity: StudySessionEntity)

    @Update
    suspend fun updateSession(entity: StudySessionEntity)

    @Query("SELECT * FROM study_session WHERE id = :sessionId LIMIT 1")
    suspend fun findSession(sessionId: String): StudySessionEntity?

    @Query("SELECT * FROM study_session WHERE endedAt IS NULL LIMIT 1")
    suspend fun findAnyOpenSession(): StudySessionEntity?

    @Query("SELECT * FROM study_session WHERE endedAt IS NULL")
    suspend fun findOpenSessions(): List<StudySessionEntity>

    @Query("SELECT * FROM study_session WHERE endedAt IS NULL AND knowledgePointId = :knowledgePointId LIMIT 1")
    suspend fun findOpenSessionForKnowledgePoint(knowledgePointId: String): StudySessionEntity?

    @Query("SELECT * FROM study_session WHERE knowledgePointId = :knowledgePointId ORDER BY startedAt DESC")
    fun observeSessions(knowledgePointId: String): Flow<List<StudySessionEntity>>

    @Query("SELECT COALESCE(SUM(durationMillis), 0) FROM study_session WHERE knowledgePointId IN (:knowledgePointIds)")
    fun observeTotalStudyDuration(knowledgePointIds: List<String>): Flow<Long>

    @Query("SELECT * FROM study_session")
    suspend fun findAllSessions(): List<StudySessionEntity>

    @Query("SELECT COUNT(*) FROM study_session WHERE endedAt IS NULL")
    suspend fun countOpenSessions(): Int

    // ---- test/instrumentation cleanup ----
    // Deletes are confined to user-owned tables; content tables are never
    // touched here (user data and course content have independent lifecycles).

    @Query("DELETE FROM user_knowledge_progress")
    suspend fun deleteAllKnowledgeProgress()

    @Query("DELETE FROM user_card_progress")
    suspend fun deleteAllCardProgress()

    @Query("DELETE FROM study_session")
    suspend fun deleteAllSessions()
}
