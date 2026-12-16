package com.jason.agentgym.core.database

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/** Content identity registry survives course replacement. No content FK. */
@Entity(tableName = "question_lineage")
data class QuestionLineageEntity(
    @PrimaryKey val questionId: String,
    val assessmentKey: String,
    val knowledgePointIdsJson: String,
)
