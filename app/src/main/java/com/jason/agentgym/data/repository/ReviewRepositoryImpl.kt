package com.jason.agentgym.data.repository

import androidx.room3.withWriteTransaction
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.PracticeSessionEntity
import com.jason.agentgym.core.database.ReviewScheduleEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.review.dao.ReviewDao
import com.jason.agentgym.domain.model.PracticeSession
import com.jason.agentgym.domain.model.PracticeSessionStatus
import com.jason.agentgym.domain.repository.ContentRepository
import com.jason.agentgym.domain.repository.QuestionRepository
import com.jason.agentgym.domain.repository.ReviewRepository
import com.jason.agentgym.domain.review.ReviewDashboard
import com.jason.agentgym.domain.review.ReviewItem
import com.jason.agentgym.domain.review.ReviewScheduleState
import com.jason.agentgym.domain.review.ReviewScheduler
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * [ReviewRepository] backed by Room3 review_schedule + practice_session
 * (P2-01 §22-25).
 *
 * - The dashboard is assembled from the review DAO (due/upcoming/completed
 *   counts) enriched with LIVE content lookups: question stem + availability
 *   and knowledge-point title come from the CURRENT content version, and the
 *   flow re-emits whenever content rows change, so a content import with an
 *   updated or deleted question is reflected without reopening the tab.
 * - [startOrResumeReview] creates ONE REVIEW session per schedule
 *   (mode = REVIEW, reviewScheduleId = schedule.id, one question) and resumes
 *   an existing IN_PROGRESS session instead of duplicating it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ReviewRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val reviewDao: ReviewDao,
    private val practiceDao: PracticeDao,
    private val questionRepository: QuestionRepository,
    private val contentRepository: ContentRepository,
    private val contentDao: ContentDao,
    private val timeProvider: TimeProvider,
) : ReviewRepository {

    override fun observeReviewDashboard(now: Long): Flow<ReviewDashboard> =
        combine(
            reviewDao.observeDueSchedules(now),
            reviewDao.observeUpcomingSchedules(now),
        ) { due, upcoming -> due to upcoming }.flatMapLatest { (due, upcoming) ->
            val items = due + upcoming
            if (items.isEmpty()) {
                reviewDao.observeCompletedCount().map { completed ->
                    ReviewDashboard(due = emptyList(), upcoming = emptyList(), completedCount = completed, now = now)
                }
            } else {
                val questionIds = items.map { it.questionId }
                val kpIds = items.map { it.knowledgePointId }
                val scheduleIds = items.map { it.id }
                combine(
                    contentDao.observeAllReviewedQuestions(),
                    contentDao.observeKnowledgePointsByIds(kpIds),
                    reviewDao.observeCompletedCount(),
                    practiceDao.observeInProgressReviewSessions(scheduleIds),
                ) { questions, kps, completedCount, inProgress ->
                    val questionById = questions.associateBy { it.id }
                    val kpById = kps.associateBy { it.id }
                    val inProgressIds = inProgress.map { it.reviewScheduleId }.toSet()
                    ReviewDashboard(
                        due = due.map { it.toReviewItem(questionById, kpById, it.id in inProgressIds) },
                        upcoming = upcoming.map { it.toReviewItem(questionById, kpById, it.id in inProgressIds) },
                        completedCount = completedCount,
                        now = now,
                    )
                }
            }
        }

    override suspend fun getSchedule(scheduleId: String): ReviewScheduleState? =
        reviewDao.findSchedule(scheduleId)?.toState()

    override fun observeSchedule(scheduleId: String): Flow<ReviewScheduleState?> =
        reviewDao.observeSchedule(scheduleId).map { it?.toState() }

    override suspend fun startOrResumeReview(scheduleId: String): ReviewRepository.StartReviewResult =
        database.withWriteTransaction {
            val schedule = reviewDao.findSchedule(scheduleId)
                ?: return@withWriteTransaction ReviewRepository.StartReviewResult.ScheduleNotFound
            if (schedule.status != ReviewScheduler.STATUS_ACTIVE) {
                return@withWriteTransaction ReviewRepository.StartReviewResult.ScheduleNotFound
            }

            val now = timeProvider.nowMillis()
            val nextDueAt = schedule.nextDueAt
                ?: return@withWriteTransaction ReviewRepository.StartReviewResult.ScheduleNotFound
            if (nextDueAt > now) {
                return@withWriteTransaction ReviewRepository.StartReviewResult.NotDue(nextDueAt)
            }

            // The due gate precedes the resume lookup: an old unfinished
            // session cannot bypass a later CHECKPOINT reset to +1 day.
            // Content may also have changed since the dashboard rendered.
            val current = contentDao.currentQuestionForLineage(schedule.knowledgePointId, schedule.assessmentKey)
                ?: return@withWriteTransaction ReviewRepository.StartReviewResult.QuestionUnavailable
            val question = questionRepository.getQuestion(current.id)
                ?: return@withWriteTransaction ReviewRepository.StartReviewResult.QuestionUnavailable

            val existing = practiceDao.findInProgressReviewSession(schedule.id)
            if (existing != null) {
                if (com.jason.agentgym.data.practice.SessionSnapshotPolicy.canResume(existing, setOf(schedule.assessmentKey))) {
                    return@withWriteTransaction ReviewRepository.StartReviewResult.Resumed(existing.toDomain())
                }
                practiceDao.updateSession(existing.copy(status = "ABANDONED", updatedAt = now))
            }

            if (schedule.questionId != current.id) reviewDao.upsertSchedule(schedule.copy(questionId = current.id))
            val sessionId = UUID.randomUUID().toString()
            val version = contentRepository.currentContentVersion(schedule.knowledgePointId).orEmpty()
            val session = PracticeSessionEntity(
                id = sessionId,
                mode = MODE_REVIEW,
                knowledgePointId = schedule.knowledgePointId,
                cardId = null,
                contentVersion = contentRepository.currentContentVersion(schedule.knowledgePointId).orEmpty(),
                questionIdsJson = StringListCodec.encode(listOf(current.id)),
                currentQuestionIndex = 0,
                status = STATUS_IN_PROGRESS,
                startedAt = now,
                completedAt = null,
                updatedAt = now,
                reviewScheduleId = schedule.id,
                sessionKind = "REVIEW",
                questionKnowledgePointIdsJson = StringListCodec.encode(listOf(schedule.knowledgePointId)),
                questionSnapshotsJson = com.jason.agentgym.domain.model.QuestionSnapshotCodec.encodeList(listOf(com.jason.agentgym.domain.model.QuestionSnapshotCodec.freeze(question, sessionId, version))),
            )
            practiceDao.insertSession(session)
            ReviewRepository.StartReviewResult.Started(session.toDomain())
        }

    // ---- entity <-> domain mapping ----

    private fun ReviewScheduleEntity.toState(): ReviewScheduleState =
        ReviewScheduleState(
            id = id,
            knowledgePointId = knowledgePointId,
            questionId = questionId,
            status = status,
            stage = stage,
            nextDueAt = nextDueAt,
            firstScheduledAt = firstScheduledAt,
            lastReviewedAt = lastReviewedAt,
            completedAt = completedAt,
            reviewCount = reviewCount,
            lastReviewAnswerId = lastReviewAnswerId,
            updatedAt = updatedAt,
            assessmentKey = assessmentKey,
        )

    private fun ReviewScheduleEntity.toReviewItem(
        questionById: Map<String, com.jason.agentgym.core.database.QuestionEntity>,
        kpById: Map<String, com.jason.agentgym.core.database.KnowledgePointEntity>,
        hasInProgressSession: Boolean,
    ): ReviewItem {
        val question = questionById[questionId]?.takeIf { it.assessmentKey == assessmentKey }
        val available = question != null && question.reviewStatus == REVIEWED
        return ReviewItem(
            scheduleId = id,
            knowledgePointId = knowledgePointId,
            questionId = questionId,
            stage = stage,
            status = status,
            nextDueAt = nextDueAt,
            reviewCount = reviewCount,
            knowledgePointTitle = kpById[knowledgePointId]?.title,
            questionStem = question?.stem,
            questionAvailable = available,
            hasInProgressSession = hasInProgressSession,
        )
    }

    private fun PracticeSessionEntity.toDomain(): PracticeSession =
        PracticeSession(
            id = id,
            mode = mode,
            knowledgePointId = knowledgePointId,
            cardId = cardId,
            contentVersion = contentVersion,
            questionIds = StringListCodec.decode(questionIdsJson),
            currentQuestionIndex = currentQuestionIndex,
            status = if (status == STATUS_COMPLETED) PracticeSessionStatus.COMPLETED else PracticeSessionStatus.IN_PROGRESS,
            startedAt = startedAt,
            completedAt = completedAt,
            updatedAt = updatedAt,
            reviewScheduleId = reviewScheduleId,
            sessionKind = sessionKind,
            questionKnowledgePointIds = StringListCodec.decode(questionKnowledgePointIdsJson),
            questionSnapshots = com.jason.agentgym.domain.model.QuestionSnapshotCodec.decodeList(questionSnapshotsJson),
        )

    private companion object {
        const val MODE_REVIEW = "REVIEW"
        const val STATUS_IN_PROGRESS = "IN_PROGRESS"
        const val STATUS_COMPLETED = "COMPLETED"
        const val REVIEWED = "reviewed"
    }
}
