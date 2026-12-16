package com.jason.agentgym.domain.repository

import com.jason.agentgym.domain.model.ChapterReadingProgress
import com.jason.agentgym.domain.model.KnowledgeProgress
import kotlinx.coroutines.flow.Flow

/**
 * User learning-progress repository (P1-03).
 *
 * Owns the reading-progress state machine (NOT_STARTED / IN_PROGRESS /
 * COMPLETED), the per-card reading position and the dynamic chapter progress.
 * All updates are idempotent; card+knowledge-point updates that must stay
 * consistent run inside a single Room transaction.
 */
interface LearningProgressRepository {

    /** Observable per-KP progress; a missing row materializes as NOT_STARTED. */
    fun observeKnowledgeProgress(knowledgePointId: String): Flow<KnowledgeProgress>

    /** Observable dynamic chapter progress: completed / total knowledge points. */
    fun observeChapterReadingProgress(chapterId: String): Flow<ChapterReadingProgress>

    /** Observable map kpId -> progress for every KP under a chapter. */
    fun observeAllKnowledgeProgress(chapterId: String): Flow<Map<String, KnowledgeProgress>>

    /**
     * Marks a knowledge point as started.
     *  - no row yet      -> IN_PROGRESS, firstStartedAt = now, lastStudiedAt = now
     *  - IN_PROGRESS     -> only lastStudiedAt refreshed (firstStartedAt kept)
     *  - COMPLETED       -> NOT downgraded; only lastStudiedAt refreshed
     */
    suspend fun startKnowledgePoint(knowledgePointId: String, contentVersion: String)

    /**
     * Persists the business reading position (currentCardId + currentBlockIndex).
     * Never stores serialized scroll state. Falls back to IN_PROGRESS if the row
     * is missing (defensive; the reader always starts first).
     */
    suspend fun saveReadingPosition(knowledgePointId: String, cardId: String, blockIndex: Int)

    /**
     * Marks one learning card as completed. Idempotent: repeated calls keep the
     * original completedAt and never create duplicate/abnormal rows.
     */
    suspend fun completeCard(knowledgePointId: String, cardId: String)

    /**
     * Explicitly completes the knowledge point (only ever called from the
     * user-facing "完成本知识点" action):
     *  - status = COMPLETED, completedAt = now, completedContentVersion = contentVersion
     *  - idempotent: already-completed rows keep their original completedAt /
     *    completedContentVersion
     */
    suspend fun completeKnowledgePoint(knowledgePointId: String, contentVersion: String)
}
