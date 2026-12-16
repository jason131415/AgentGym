package com.jason.agentgym.domain.model

data class RandomPracticeCandidate(val questionId: String, val knowledgePointId: String)

/** The input pool is ordered by the DAO. The persisted session remains authoritative. */
object RandomPracticeSelector {
    const val DEFAULT_RANDOM_QUESTION_COUNT = 10

    fun select(
        sessionId: String,
        pool: List<RandomPracticeCandidate>,
        questionCount: Int = DEFAULT_RANDOM_QUESTION_COUNT,
    ): List<RandomPracticeCandidate> {
        require(questionCount > 0)
        val eligible = pool.groupBy { it.questionId }.values.mapNotNull { refs ->
            refs.singleOrNull()?.takeIf { it.knowledgePointId.isNotBlank() }
                ?: refs.firstOrNull()?.takeIf { refs.map { row -> row.knowledgePointId }.distinct().size == 1 }
        }
        val seed = OptionShuffler.stableHash("random-practice:$sessionId")
        return OptionShuffler.shuffledIndexes(eligible.size, seed)
            .take(questionCount).map(eligible::get)
    }
}
