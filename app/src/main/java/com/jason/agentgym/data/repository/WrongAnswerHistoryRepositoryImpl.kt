package com.jason.agentgym.data.repository

import com.jason.agentgym.data.chaptertest.ChapterTestSnapshotCodec
import com.jason.agentgym.data.chaptertest.dao.ChapterTestDao
import com.jason.agentgym.data.chaptertest.dao.WrongChapterTestAnswerRow
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.practice.dao.WrongPracticeAnswerRow
import com.jason.agentgym.domain.model.WrongAnswerHistory
import com.jason.agentgym.domain.model.WrongAnswerHistoryItem
import com.jason.agentgym.domain.model.WrongAnswerSource
import com.jason.agentgym.domain.repository.WrongAnswerHistoryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest

/** Read-only event aggregation. Neither ReviewSchedule nor answer write paths participate. */
@OptIn(ExperimentalCoroutinesApi::class)
class WrongAnswerHistoryRepositoryImpl(
    private val practiceDao: PracticeDao,
    private val chapterTestDao: ChapterTestDao,
    private val contentDao: ContentDao,
) : WrongAnswerHistoryRepository {
    override fun observeHistory(): Flow<WrongAnswerHistory> =
        combine(practiceDao.observeWrongAnswers(), chapterTestDao.observeWrongAnswers()) { practice, chapter ->
            practice to chapter
        }.flatMapLatest { (practice, chapter) ->
            val allQuestionIds = (practice.map { it.questionId } + chapter.map { it.questionId }).distinct()
            val chapterSnapshots = chapter.associate { row ->
                row.answerId to ChapterTestSnapshotCodec.decode(row.questionSnapshotsJson)
                    .firstOrNull { it.questionId == row.questionId }
            }
            val knowledgePointIds = (
                practice.map { it.knowledgePointId } +
                    chapter.flatMap { row ->
                        chapterSnapshots[row.answerId]?.knowledgePointIds
                            ?: StringListCodec.decode(row.relatedKnowledgePointIdsJson)
                    }
                ).distinct()
            combine(
                contentDao.observeAllReviewedQuestions(),
                contentDao.observeKnowledgePointsByIds(knowledgePointIds),
            ) { questions, knowledgePoints ->
                val stems = questions.associate { it.id to it.stem }
                val titles = knowledgePoints.associate { it.id to it.title }
                val items = practice.map { row -> row.toHistoryItem(questions.firstOrNull { it.assessmentKey == row.assessmentKey }?.id, titles) } +
                    chapter.map { it.toHistoryItem(chapterSnapshots[it.answerId], titles, stems.containsKey(it.questionId)) }
                val sorted = items.sortedWith(
                    compareByDescending<WrongAnswerHistoryItem> { it.answeredAt }
                        .thenByDescending { it.historyId },
                )
                WrongAnswerHistory(
                    items = sorted,
                    wrongEventCount = sorted.size,
                    uniqueQuestionCount = sorted.map { it.questionId }.distinct().size,
                )
            }
        }

    private fun WrongPracticeAnswerRow.toHistoryItem(
        currentQuestionId: String?,
        titles: Map<String, String>,
    ) = WrongAnswerHistoryItem(
        historyId = "practice:$answerId",
        answerId = answerId,
        source = when {
            mode == "REVIEW" -> WrongAnswerSource.REVIEW
            sessionKind == "RANDOM_COURSE" -> WrongAnswerSource.RANDOM_PRACTICE
            else -> WrongAnswerSource.CHECKPOINT
        },
        questionId = questionId,
        questionStem = com.jason.agentgym.domain.model.QuestionSnapshotCodec.decode(questionSnapshotJson)?.question?.stem,
        knowledgePointIds = listOf(knowledgePointId),
        knowledgePointTitles = listOfNotNull(titles[knowledgePointId]),
        contentVersion = contentVersion,
        answeredAt = answeredAt,
        contextLabel = when {
            mode == "REVIEW" -> "复习"
            sessionKind == "RANDOM_COURSE" -> "随机练习"
            else -> "随堂练习"
        },
        questionAvailable = com.jason.agentgym.domain.model.QuestionSnapshotCodec.decode(questionSnapshotJson) != null,
        snapshot = com.jason.agentgym.domain.model.QuestionSnapshotCodec.decode(questionSnapshotJson),
        currentQuestionId = currentQuestionId,
        assessmentKey = assessmentKey,
    )

    private fun WrongChapterTestAnswerRow.toHistoryItem(
        snapshot: com.jason.agentgym.domain.model.ChapterTestQuestionSnapshot?,
        titles: Map<String, String>,
        currentQuestionAvailable: Boolean,
    ): WrongAnswerHistoryItem {
        val ids = snapshot?.knowledgePointIds ?: StringListCodec.decode(relatedKnowledgePointIdsJson)
        return WrongAnswerHistoryItem(
            historyId = "chapter-test:$answerId",
            answerId = answerId,
            source = WrongAnswerSource.CHAPTER_TEST,
            questionId = questionId,
            questionStem = snapshot?.stem,
            knowledgePointIds = ids,
            knowledgePointTitles = ids.mapNotNull(titles::get),
            contentVersion = contentVersion,
            answeredAt = answeredAt,
            contextLabel = "章节测试 · $chapterTitleSnapshot",
            questionAvailable = snapshot != null,
        )
    }
}
