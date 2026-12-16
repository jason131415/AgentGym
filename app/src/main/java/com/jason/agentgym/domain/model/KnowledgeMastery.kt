package com.jason.agentgym.domain.model

data class KnowledgeMastery(
    val knowledgePointId: String,
    val score: Int,
    val readingScore: Int,
    val assessmentScore: Int,
    val retentionScore: Int,
    val questionCountAtCalculation: Int,
    val algorithmVersion: Int,
    val contentVersionAtCalculation: String?,
    val lastEvidenceAt: Long?,
    val calculatedAt: Long,
) {
    init {
        require(readingScore in 0..20 && assessmentScore in 0..40 && retentionScore in 0..40)
        require(score == readingScore + assessmentScore + retentionScore && score in 0..100)
        require(questionCountAtCalculation >= 0 && algorithmVersion > 0)
    }
}
