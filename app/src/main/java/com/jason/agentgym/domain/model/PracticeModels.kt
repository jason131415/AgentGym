package com.jason.agentgym.domain.model

import kotlinx.serialization.Serializable

/**
 * Practice domain models (P1-04).
 *
 * The Compose UI consumes ONLY these models — it never sees Room entities, never
 * parses questionIdsJson / selectedOptionIdsJson / correctOptionIdsJson /
 * headingPathJson, and never decides correctness by itself (see [PracticeJudger]).
 */

/** Question types supported in P1-04 (four kinds, one screen per question). */
@Serializable
enum class QuestionType {
    SINGLE_CHOICE,
    TRUE_FALSE,
    MULTIPLE_CHOICE,
    SCENARIO,
    UNKNOWN;

    companion object {
        fun fromStorage(value: String): QuestionType =
            when (value) {
                "single_choice" -> SINGLE_CHOICE
                "true_false" -> TRUE_FALSE
                "multiple_choice" -> MULTIPLE_CHOICE
                "scenario" -> SCENARIO
                else -> UNKNOWN
            }
    }

    /** 单选题 / 判断题 / 多选题 / 情景题 */
    val displayLabel: String
        get() = when (this) {
            SINGLE_CHOICE -> "单选题"
            TRUE_FALSE -> "判断题"
            MULTIPLE_CHOICE -> "多选题"
            SCENARIO -> "情景题"
            UNKNOWN -> "未知题型"
        }
}

/** Question difficulty (P1-04 uses easy / medium / hard from the content). */
@Serializable
enum class QuestionDifficulty {
    EASY,
    MEDIUM,
    HARD,
    UNKNOWN;

    companion object {
        fun fromStorage(value: String?): QuestionDifficulty =
            when (value) {
                "easy" -> EASY
                "medium" -> MEDIUM
                "hard" -> HARD
                else -> UNKNOWN
            }
    }

    /** Easy / Medium / Hard (displayed next to the question counter). */
    val displayLabel: String
        get() = when (this) {
            EASY -> "Easy"
            MEDIUM -> "Medium"
            HARD -> "Hard"
            UNKNOWN -> "Unknown"
        }
}

/** One option of a practice question (base order = question_option.orderIndex). */
@Serializable
data class QuestionOption(
    val optionId: String,
    val orderIndex: Int,
    val text: String,
    val isCorrect: Boolean,
    /**
     * AG-BEG-02: misconception explanation behind this option when it is a
     * WRONG choice (shown in practice feedback); null for correct options and
     * legacy questions.
     */
    val misconception: String? = null,
)

/** One parsed source reference for a question (headingPath already decoded). */
@Serializable
data class QuestionSourceRef(
    val repository: String,
    val path: String,
    val headingPath: List<String>,
    val lineStart: Int?,
    val lineEnd: Int?,
    val url: String?,
    val attribution: String?,
    val license: String?,
)

/**
 * A question as the practice UI sees it.
 *
 * `options` always carry the BASE order (question_option.orderIndex). The
 * displayed order is derived deterministically per session by [OptionShuffler]
 * when `shuffleOptions = true` — the same (sessionId, questionId) always yields
 * the same order, so Compose recomposition / Activity recreate / App restart can
 * never reshuffle.
 */
@Serializable
data class PracticeQuestion(
    val questionId: String,
    val knowledgePointIds: List<String>,
    val type: QuestionType,
    val difficulty: QuestionDifficulty,
    val scenarioContext: String?,
    val stem: String,
    val options: List<QuestionOption>,
    val explanation: String,
    val sourceRefs: List<QuestionSourceRef>,
    val shuffleOptions: Boolean,
    val estimatedSeconds: Int?,
    val version: Int?,
    val assessmentKey: String = questionId,
) {
    /** Correct option ids (derived from option.isCorrect, NOT from UI position). */
    val correctOptionIds: Set<String>
        get() = options.filter { it.isCorrect }.map { it.optionId }.toSet()

    val optionIds: Set<String>
        get() = options.map { it.optionId }.toSet()
}

/** Practice session domain model (questionIds already decoded). */
data class PracticeSession(
    val id: String,
    val mode: String,
    val knowledgePointId: String?,
    val cardId: String?,
    val contentVersion: String,
    val questionIds: List<String>,
    val currentQuestionIndex: Int,
    val status: PracticeSessionStatus,
    val startedAt: Long,
    val completedAt: Long?,
    val updatedAt: Long,
    /**
     * P2-01: ReviewSchedule.id when mode = REVIEW, always null when
     * mode = CHECKPOINT.
     */
    val reviewScheduleId: String?,
    val sessionKind: String = if (mode == "REVIEW") "REVIEW" else "KNOWLEDGE_POINT",
    val questionKnowledgePointIds: List<String> = emptyList(),
    val questionSnapshots: List<HistoricalQuestionSnapshot> = emptyList(),
) {
    val totalQuestions: Int get() = questionIds.size

    /** Current question id (null when the session is complete / empty). */
    val currentQuestionId: String?
        get() = questionIds.getOrNull(currentQuestionIndex)

    val isReview: Boolean get() = mode == "REVIEW"
    val isRandom: Boolean get() = sessionKind == "RANDOM_COURSE"
    fun knowledgePointIdForQuestion(index: Int): String? = when {
        questionKnowledgePointIds.size == questionIds.size -> questionKnowledgePointIds.getOrNull(index)
        !isRandom && questionKnowledgePointIds.isEmpty() -> knowledgePointId
        else -> null
    }
}

enum class PracticeSessionStatus {
    IN_PROGRESS,
    COMPLETED,
    ABANDONED,
}

data class RandomPracticeOverview(
    val eligibleQuestionCount: Int,
    val targetQuestionCount: Int,
    val inProgressSessionId: String?,
    val currentQuestionIndex: Int?,
    val totalQuestions: Int?,
)

/** One answered question, fully snapshotted (historical record). */
data class UserAnswerRecord(
    val id: String,
    val sessionId: String,
    val questionId: String,
    val knowledgePointId: String,
    val questionVersion: Int?,
    val contentVersion: String,
    val selectedOptionIds: List<String>,
    val correctOptionIds: List<String>,
    val isCorrect: Boolean,
    val answeredAt: Long,
    val assessmentKey: String = questionId,
    val questionSnapshot: HistoricalQuestionSnapshot? = null,
)

/**
 * Per-knowledge-point practice history shown on the Practice tab.
 *
 * AG-BEG-02 first-answer record (AG-BEG-01-R1 mechanism): every submitted
 * answer is an append-only row, so [firstAnswerCorrect] is locked at the very
 * first submission while [latestAnswerCorrect] follows the most recent retake.
 * Both are null when the KP has never been answered.
 */
data class KnowledgePointPracticeSummary(
    val knowledgePointId: String,
    val title: String,
    val questionCount: Int,
    val answeredCount: Int,
    val correctCount: Int,
    val hasInProgressSession: Boolean,
    val firstAnswerCorrect: Boolean? = null,
    val latestAnswerCorrect: Boolean? = null,
) {
    /** Accuracy over submitted answers only — this is 练习表现, NEVER mastery. */
    val accuracyPercent: Int?
        get() = if (answeredCount == 0) null else (correctCount * 100 / answeredCount)

    val accuracyLabel: String?
        get() = accuracyPercent?.let { "$it%" }

    private fun resultLabel(correct: Boolean): String = if (correct) "答对" else "答错"

    val historyLabel: String
        get() = when {
            answeredCount == 0 -> "暂无练习记录"
            firstAnswerCorrect == null || latestAnswerCorrect == null -> "已答 $answeredCount 题"
            else ->
                "首次${resultLabel(firstAnswerCorrect)} · 最新${resultLabel(latestAnswerCorrect)} · 共 $answeredCount 次作答"
        }
}

/** Completed-session summary shown on the last screen. */
data class PracticeSummary(
    val sessionId: String,
    val knowledgePointTitle: String,
    val totalQuestions: Int,
    val correctCount: Int,
    val incorrectCount: Int,
) {
    val accuracyPercent: Int? = if (totalQuestions == 0) null else (correctCount * 100 / totalQuestions)
}

/**
 * Correctness judgement (P1-04 §18): ALWAYS based on optionId SETS — never on
 * A/B/C/D UI position.
 *
 *  - single_choice / true_false / scenario: exactly one selected id;
 *  - multiple_choice: selectedSet == correctSet (no partial credit in P1-04).
 */
object PracticeJudger {

    /** selected == correct (set equality; order-insensitive). */
    fun isCorrect(selectedOptionIds: Set<String>, correctOptionIds: Set<String>): Boolean =
        selectedOptionIds == correctOptionIds

    /**
     * Selection legality per question type (P1-04 §19-22, §31):
     *  - single / true_false / scenario: exactly 1 option;
     *  - multiple_choice: at least 1 option.
     * Returns an error message when illegal, null when the selection may be
     * submitted. (The repository separately rejects option ids that do not
     * belong to the question.)
     */
    fun selectionError(type: QuestionType, selectedOptionIds: Set<String>): String? =
        when (type) {
            QuestionType.SINGLE_CHOICE,
            QuestionType.TRUE_FALSE,
            QuestionType.SCENARIO,
            -> if (selectedOptionIds.size == 1) null else "请选择 1 个选项"

            QuestionType.MULTIPLE_CHOICE ->
                if (selectedOptionIds.size >= 1) null else "请至少选择 1 个选项"

            QuestionType.UNKNOWN -> "未知题型"
        }
}

/**
 * Deterministic option shuffling (P1-04 §17).
 *
 * seed = stableHash("$sessionId:$questionId") — a stable FNV-1a hash, NOT
 * kotlin's String.hashCode (not guaranteed stable across JVM versions). The
 * Fisher-Yates walk uses a fixed LCG stream seeded from that hash, so:
 *  - the same (sessionId, questionId) always yields the same option order;
 *  - first open = Activity recreate = App restart: identical order;
 *  - Compose recomposition NEVER re-randomizes (no Random involved).
 */
object OptionShuffler {

    /** FNV-1a 32-bit — stable across processes and JVM versions. */
    fun stableHash(input: String): Int {
        // 0x811c9dc5 exceeds Int.MAX_VALUE; .toInt() keeps the 32-bit
        // wrapping arithmetic that FNV-1a specifies.
        var hash = 0x811c9dc5.toInt()
        for (char in input) {
            hash = hash xor char.code
            hash = hash * 0x01000193
        }
        return hash
    }

    /**
     * Deterministic permutation of indices 0 until size, seeded by [seed].
     * Returns a list of the same size containing each index exactly once.
     */
    fun shuffledIndexes(size: Int, seed: Int): List<Int> {
        require(size >= 0) { "size must be >= 0" }
        val indices = (0 until size).toMutableList()
        if (size < 2) return indices
        var state = seed
        for (i in size - 1 downTo 1) {
            // LCG pseudo-random stream — deterministic for a given seed.
            state = state * 1103515245 + 12345
            val j = ((state ushr 16) % (i + 1)).toInt()
            val tmp = indices[i]
            indices[i] = indices[j]
            indices[j] = tmp
        }
        return indices
    }

    /**
     * Displayed options for one question inside one session. Returns the base
     * (orderIndex) order when `shuffleOptions = false`; otherwise a stable
     * per-session permutation.
     */
    fun displayOptions(
        options: List<QuestionOption>,
        shuffleOptions: Boolean,
        sessionId: String,
        questionId: String,
    ): List<QuestionOption> {
        if (!shuffleOptions || options.size < 2) return options
        val seed = stableHash("$sessionId:$questionId")
        val order = shuffledIndexes(options.size, seed)
        return order.map { options[it] }
    }
}
