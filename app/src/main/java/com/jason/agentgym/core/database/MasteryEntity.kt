package com.jason.agentgym.core.database

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/** User-owned snapshot. Stable content ID only; deliberately no content foreign key. */
@Entity(tableName = "user_mastery")
data class UserMasteryEntity(
    @PrimaryKey val knowledgePointId: String,
    val score: Int,
    val readingScore: Int,
    val assessmentScore: Int,
    val retentionScore: Int,
    val questionCountAtCalculation: Int,
    val algorithmVersion: Int,
    val contentVersionAtCalculation: String?,
    val lastEvidenceAt: Long?,
    val calculatedAt: Long,
)
