package com.jason.agentgym.domain.mastery

/** Normalized, immutable evidence. Correctness is the answer-time snapshot. */
data class AnswerEvidence(
    val questionId: String,
    val answerId: String,
    val mode: String,
    val isCorrect: Boolean,
    val answeredAt: Long,
    val assessmentKey: String = questionId,
)

data class ScheduleEvidence(val status: String, val stage: Int, val updatedAt: Long)

data class QuestionEvidence(
    val questionId: String,
    val answers: List<AnswerEvidence>,
    val schedule: ScheduleEvidence?,
    val assessmentKey: String = questionId,
)

data class MasteryEvidence(val readingStatus: String?, val questions: List<QuestionEvidence>)

data class MasteryBreakdown(
    val score: Int,
    val readingScore: Int,
    val assessmentScore: Int,
    val retentionScore: Int,
    val questionCount: Int,
)

/** Version 2 counts active lineage slots and preserves the deterministic v1 score arithmetic. */
object MasteryCalculator {
    const val ALGORITHM_VERSION = 2
    private const val DAY_MILLIS = 86_400_000L

    fun calculate(evidence: MasteryEvidence): MasteryBreakdown {
        val reading = when (evidence.readingStatus) {
            "COMPLETED" -> 20
            "IN_PROGRESS" -> 10
            else -> 0
        }
        val questions = evidence.questions.groupBy { it.assessmentKey }.map { (key, members) ->
            members.first().copy(answers = members.flatMap { it.answers }.filter { it.assessmentKey == key })
        }
        val count = questions.size
        val correct = questions.count { question -> latest(question.answers)?.isCorrect == true }
        val assessment = if (count == 0) 0 else ((40L * correct + count / 2) / count).toInt()
        val retentionTotal = questions.sumOf { retentionPoints(it).toLong() }
        val retention = if (count == 0) 0 else ((retentionTotal + count / 2) / count).toInt()
        return MasteryBreakdown(reading + assessment + retention, reading, assessment, retention, count)
    }

    private fun latest(answers: List<AnswerEvidence>): AnswerEvidence? =
        answers.maxWithOrNull(compareBy<AnswerEvidence> { it.answeredAt }.thenBy { it.answerId })

    private fun retentionPoints(question: QuestionEvidence): Int {
        question.schedule?.let { schedule ->
            return when (schedule.status) {
                "COMPLETED" -> 40
                "ACTIVE" -> when (schedule.stage) {
                    0 -> 0
                    1 -> 10
                    2 -> 20
                    3 -> 30
                    else -> 0
                }
                else -> 0
            }
        }
        if (latest(question.answers)?.isCorrect != true) return 0
        val checkpointCorrect = question.answers.filter { it.mode == "CHECKPOINT" && it.isCorrect }
        val first = checkpointCorrect.minOfOrNull { it.answeredAt }
        val last = checkpointCorrect.maxOfOrNull { it.answeredAt }
        return if (checkpointCorrect.size >= 2 && first != null && last != null && last - first >= DAY_MILLIS) 40 else 20
    }
}
