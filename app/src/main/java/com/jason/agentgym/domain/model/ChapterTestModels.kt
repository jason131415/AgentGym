package com.jason.agentgym.domain.model

import kotlinx.serialization.Serializable

/**
 * Chapter Test (P4-01) domain models.
 *
 * RENDERING AUTHORITY — the frozen snapshot (P4-01 §10): an attempt freezes the
 * FULL question set at creation time. `questionIdsJson` is kept only for ordering
 * / diagnostics; every history view renders from [ChapterTestQuestionSnapshot]s
 * stored in `questionSnapshotsJson`. Question updates, question deletion or a
 * content version change can never break a historical result.
 *
 * ISOLATION (P4-01 §20): chapter test history is written ONLY to
 * chapter_test_attempt / chapter_test_answer. Nothing here touches Mastery,
 * ReviewSchedule, user_answer, Reading Progress, StudySession or CHECKPOINT
 * accuracy.
 */

/** One option as frozen inside an attempt snapshot. */
@Serializable
data class ChapterTestOptionSnapshot(
    val optionId: String,
    val text: String,
    val isCorrect: Boolean,
)

/**
 * Full question frozen into `questionSnapshotsJson` at attempt creation
 * (P4-01 §10: questionId / knowledgePointIds / type / difficulty /
 * scenarioContext / stem / options / explanation / sourceRefs / shuffleOptions /
 * estimatedSeconds / version — at least these fields).
 */
@Serializable
data class ChapterTestQuestionSnapshot(
    val questionId: String,
    val knowledgePointIds: List<String>,
    val type: QuestionType,
    val difficulty: QuestionDifficulty,
    val scenarioContext: String?,
    val stem: String,
    val options: List<ChapterTestOptionSnapshot>,
    val explanation: String,
    val sourceRefs: List<QuestionSourceRef>,
    val shuffleOptions: Boolean,
    val estimatedSeconds: Int?,
    val version: Int?,
) {
    /** Correct option ids derived from the snapshot (never from UI position). */
    val correctOptionIds: Set<String>
        get() = options.filter { it.isCorrect }.map { it.optionId }.toSet()

    val optionIds: Set<String>
        get() = options.map { it.optionId }.toSet()

    /**
     * Displayed options for one attempt, deterministically shuffled with
     * seed = attemptId:questionId (P4-01 §11 — same attempt, same order across
     * recomposition / Activity recreate / App restart).
     */
    fun displayOptions(attemptId: String): List<ChapterTestOptionSnapshot> {
        val base = options.mapIndexed { index, option ->
            QuestionOption(optionId = option.optionId, orderIndex = index, text = option.text, isCorrect = option.isCorrect)
        }
        return OptionShuffler.displayOptions(base, shuffleOptions, attemptId, questionId)
            .map { ChapterTestOptionSnapshot(optionId = it.optionId, text = it.text, isCorrect = it.isCorrect) }
    }
}

enum class ChapterTestStatus {
    IN_PROGRESS,
    COMPLETED,
    ABANDONED;

    companion object {
        fun fromStorage(value: String?): ChapterTestStatus =
            when (value) {
                "IN_PROGRESS" -> IN_PROGRESS
                "COMPLETED" -> COMPLETED
                "ABANDONED" -> ABANDONED
                else -> ABANDONED
            }
    }
}

/** An attempt as the Session / Result UI sees it. */
data class ChapterTestAttempt(
    val id: String,
    val chapterId: String,
    val chapterTitle: String,
    val contentVersion: String,
    /** Frozen question ids (ordering / diagnostics only). */
    val questionIds: List<String>,
    /** Frozen full question snapshots — THE rendering authority. */
    val questions: List<ChapterTestQuestionSnapshot>,
    val currentQuestionIndex: Int,
    val status: ChapterTestStatus,
    val totalQuestions: Int,
    val correctCount: Int,
    val scorePercent: Int?,
    val passed: Boolean?,
    val startedAt: Long,
    val completedAt: Long?,
    val updatedAt: Long,
) {
    val currentQuestionId: String?
        get() = questions.getOrNull(currentQuestionIndex)?.questionId

    /** Displayed options of the CURRENT question (deterministic per attempt). */
    val currentQuestionOptions: List<ChapterTestOptionSnapshot>?
        get() = questions.getOrNull(currentQuestionIndex)?.displayOptions(id)
}

/** One answered chapter test question (historical record). */
data class ChapterTestAnswerRecord(
    val id: String,
    val attemptId: String,
    val questionId: String,
    val relatedKnowledgePointIds: List<String>,
    val selectedOptionIds: List<String>,
    val correctOptionIds: List<String>,
    val isCorrect: Boolean,
    val answeredAt: Long,
)

/**
 * Scoring (P4-01 §18): `scorePercent = (correctCount * 100 + totalQuestions / 2)
 * / totalQuestions`; `passed = scorePercent >= 80`. Equal weight per question,
 * no negative marks, no partial credit.
 */
object ChapterTestScoring {

    fun scorePercent(correctCount: Int, totalQuestions: Int): Int =
        (correctCount * 100 + totalQuestions / 2) / totalQuestions

    fun passed(scorePercent: Int): Boolean = scorePercent >= 80
}

/** Unlock / availability state of a chapter test (P4-01 §15). */
sealed interface ChapterTestState {
    /** No chapterTestQuestionIds in the current content — "暂无章节测试". */
    data object NoTest : ChapterTestState

    /** Reading not fully completed — "完成本章全部知识点后解锁". */
    data class Locked(val readingCompleted: Int, val readingTotal: Int) : ChapterTestState

    /** All current KPs read to COMPLETED — Start / Resume available. */
    data object Ready : ChapterTestState
}

/** One row of the attempt history list shown on the Intro. */
data class ChapterTestHistoryEntry(
    val attemptId: String,
    val contentVersion: String,
    val isCurrentVersion: Boolean,
    val status: ChapterTestStatus,
    val scorePercent: Int?,
    val passed: Boolean?,
    val correctCount: Int,
    val totalQuestions: Int,
    val startedAt: Long,
    val completedAt: Long?,
)

/**
 * Intro screen model (P4-01 §23): question count, estimated duration, pass
 * line, reading completion, Locked / Start / Resume, latest / best score,
 * current-version attempt count + passedEver, and the full history list with
 * explicit old-version flags.
 */
data class ChapterTestOverview(
    val chapterId: String,
    val chapterTitle: String,
    val questionCount: Int,
    val estimatedSeconds: Int,
    val readingCompleted: Int,
    val readingTotal: Int,
    val state: ChapterTestState,
    val currentVersion: String,
    val inProgressAttemptId: String?,
    val inProgressQuestionIndex: Int?,
    /** Latest completed score of the CURRENT content version (nullable). */
    val latestScore: Int?,
    /** Best completed score of the CURRENT content version (nullable). */
    val bestScore: Int?,
    /** Completed attempt count of the CURRENT content version. */
    val attemptCount: Int,
    /** Whether any current-version attempt passed. */
    val passedEver: Boolean,
    /** ALL completed attempts across content versions (old versions flagged). */
    val history: List<ChapterTestHistoryEntry>,
)

/** One weak knowledge point in the Result (P4-01 §21 — explanation only). */
data class WeakKnowledgePoint(
    val knowledgePointId: String,
    val title: String?,
    val missCount: Int,
)

/** Per-question result row (rendered from the frozen snapshot). */
data class ChapterTestQuestionResult(
    val snapshot: ChapterTestQuestionSnapshot,
    val selectedOptionIds: List<String>,
    val correctOptionIds: List<String>,
    val isCorrect: Boolean,
    val answeredAt: Long,
)

/**
 * Result screen model (P4-01 §25): hero score / pass, per-question breakdown
 * from the attempt snapshot, and up to 3 weak knowledge points (miss-count
 * DESC, tie-broken by current chapter content order).
 */
data class ChapterTestResult(
    val attempt: ChapterTestAttempt,
    val questionResults: List<ChapterTestQuestionResult>,
    val weakKnowledgePoints: List<WeakKnowledgePoint>,
)
