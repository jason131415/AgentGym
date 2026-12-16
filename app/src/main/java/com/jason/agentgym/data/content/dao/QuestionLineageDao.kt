package com.jason.agentgym.data.content.dao
import androidx.room3.*
import com.jason.agentgym.core.database.QuestionLineageEntity
@Dao
interface QuestionLineageDao {
    @Query("SELECT * FROM question_lineage WHERE questionId = :questionId")
    suspend fun find(questionId: String): QuestionLineageEntity?
    @Query("SELECT * FROM question_lineage WHERE assessmentKey = :assessmentKey")
    suspend fun members(assessmentKey: String): List<QuestionLineageEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: QuestionLineageEntity)
}
