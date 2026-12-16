package com.jason.agentgym.data.repository

import androidx.room3.RoomDatabase
import androidx.room3.withWriteTransaction
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.PracticeSessionEntity
import com.jason.agentgym.core.database.ReviewScheduleEntity
import com.jason.agentgym.core.database.UserAnswerEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.data.mastery.MasteryUpdater
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.review.dao.ReviewDao
import com.jason.agentgym.domain.model.KnowledgePointPracticeSummary
import com.jason.agentgym.domain.model.PracticeSession
import com.jason.agentgym.domain.model.PracticeSessionStatus
import com.jason.agentgym.domain.model.RandomPracticeCandidate
import com.jason.agentgym.domain.model.RandomPracticeOverview
import com.jason.agentgym.domain.model.RandomPracticeSelector
import com.jason.agentgym.domain.model.UserAnswerRecord
import com.jason.agentgym.domain.model.QuestionSnapshotCodec
import com.jason.agentgym.domain.model.HistoricalQuestionSnapshot
import com.jason.agentgym.domain.model.PracticeQuestion
import com.jason.agentgym.domain.repository.ContentRepository
import com.jason.agentgym.domain.repository.PracticeRepository
import com.jason.agentgym.domain.repository.PracticeRepository.StartResult
import com.jason.agentgym.domain.repository.PracticeRepository.SubmitResult
import com.jason.agentgym.domain.repository.QuestionRepository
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
 * [PracticeRepository] backed by Room3 practice tables (P1-04 §23, P2-01 §26).
 *
 * Session lifecycle:
 *  - [startOrResume]: reviewed questions -> NoQuestions | resume IN_PROGRESS |
 *    create new CHECKPOINT session (questionIdsJson frozen at creation);
 *  - [submitAnswer]: validate -> snapshot answer -> INSERT answer + advance
 *    index + update the ReviewSchedule (when applicable) in ONE Room
 *    transaction (P2-01 §26 / §50 / §51);
 *  - duplicate (sessionId, questionId) is rejected by BOTH the repository
 *    pre-check and the database unique index;
 *  - the last answer completes the session (completedAt set).
 *
 * P2-01 review integration (docs/review.md):
 *  - mode = CHECKPOINT + wrong  -> create / reset / reactivate an ACTIVE
 *    stage-0 ReviewSchedule due in 1 day (same transaction as UserAnswer);
 *  - mode = CHECKPOINT + correct-> schedule untouched (never created by a
 *    correct answer, never advanced by normal practice);
 *  - mode = REVIEW              -> advance (+3/+7/+30) or reset (+1) the
 *    schedule through [ReviewScheduler], reviewCount += 1, all in the SAME
 *    transaction as UserAnswer INSERT + session completion.
 *
 * User data protection: practice_session / user_answer / review_schedule carry
 * NO content FK, so course updates or question deletion can never
 * cascade-delete history or review state.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PracticeRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val practiceDao: PracticeDao,
    private val questionRepository: QuestionRepository,
    private val contentRepository: ContentRepository,
    private val contentDao: ContentDao,
    private val reviewDao: ReviewDao,
    private val timeProvider: TimeProvider,
    private val masteryUpdater: MasteryUpdater = MasteryUpdater(contentDao, database.learningProgressDao(), practiceDao, reviewDao, database.masteryDao()),
) : PracticeRepository {

    override fun observeRandomPracticeOverview(courseId: String): Flow<RandomPracticeOverview> =
        combine(
            contentDao.observeRandomPracticeCandidateRows(courseId),
            contentDao.observeCurrentCourseContentVersion(courseId),
            practiceDao.observeInProgressRandomSessions(),
        ) { rows, version, sessions ->
            val eligible = randomCandidates(rows)
            val current = sessions.firstOrNull { it.contentVersion == version }
            RandomPracticeOverview(
                eligibleQuestionCount = eligible.size,
                targetQuestionCount = minOf(RandomPracticeSelector.DEFAULT_RANDOM_QUESTION_COUNT, eligible.size),
                inProgressSessionId = current?.id,
                currentQuestionIndex = current?.currentQuestionIndex,
                totalQuestions = current?.let { StringListCodec.decode(it.questionIdsJson).size },
            )
        }

    override suspend fun startOrResumeRandom(
        courseId: String,
        questionCount: Int,
    ): PracticeRepository.RandomStartResult = database.withWriteTransaction {
        require(questionCount > 0)
        val version = contentDao.currentCourseContentVersion(courseId)
            ?: return@withWriteTransaction PracticeRepository.RandomStartResult.NoQuestions
        val now = timeProvider.nowMillis()
        val pool = randomCandidates(contentDao.randomPracticeCandidateRows(courseId))
        val activeKeys = contentDao.findQuestions(pool.map { it.questionId }).map { it.assessmentKey }.toSet()
        val active = practiceDao.findAllInProgressRandomSessions()
        active.filter { it.contentVersion != version || !com.jason.agentgym.data.practice.SessionSnapshotPolicy.canResume(it, activeKeys) }.forEach {
            practiceDao.updateSession(it.copy(status = "ABANDONED", updatedAt = now))
        }
        active.filter { it.contentVersion == version && com.jason.agentgym.data.practice.SessionSnapshotPolicy.canResume(it, activeKeys) }.maxWithOrNull(compareBy<PracticeSessionEntity> { it.startedAt }.thenBy { it.id })
            ?.let { return@withWriteTransaction PracticeRepository.RandomStartResult.Resumed(it.toDomain()) }
        if (pool.isEmpty()) return@withWriteTransaction PracticeRepository.RandomStartResult.NoQuestions
        val sessionId = UUID.randomUUID().toString()
        val chosen = RandomPracticeSelector.select(sessionId, pool, questionCount)
        val session = PracticeSessionEntity(
            id = sessionId,
            mode = MODE_CHECKPOINT,
            knowledgePointId = null,
            cardId = null,
            contentVersion = version,
            questionIdsJson = StringListCodec.encode(chosen.map { it.questionId }),
            currentQuestionIndex = 0,
            status = STATUS_IN_PROGRESS,
            startedAt = now,
            completedAt = null,
            updatedAt = now,
            reviewScheduleId = null,
            sessionKind = "RANDOM_COURSE",
            questionKnowledgePointIdsJson = StringListCodec.encode(chosen.map { it.knowledgePointId }),
            questionSnapshotsJson = QuestionSnapshotCodec.encodeList(chosen.map { chosenQuestion ->
                QuestionSnapshotCodec.freeze(requireNotNull(questionRepository.getQuestion(chosenQuestion.questionId)), sessionId, version)
            }),
        )
        practiceDao.insertSession(session)
        PracticeRepository.RandomStartResult.Started(session.toDomain())
    }

    private fun randomCandidates(rows: List<com.jason.agentgym.data.content.dao.RandomPracticeCandidateRow>): List<RandomPracticeCandidate> =
        rows.groupBy { it.questionId }.values.mapNotNull { refs ->
            refs.firstOrNull()?.takeIf { refs.map { it.knowledgePointId }.distinct().size == 1 }
                ?.let { RandomPracticeCandidate(it.questionId, it.knowledgePointId) }
        }

    override suspend fun startOrResume(knowledgePointId: String): StartResult = database.withWriteTransaction {
        val questions = questionRepository.getCheckpointQuestions(knowledgePointId)
        if (questions.isEmpty()) return@withWriteTransaction StartResult.NoQuestions

        val existing = practiceDao.findInProgressSession(knowledgePointId)
        if (existing != null) {
            if (com.jason.agentgym.data.practice.SessionSnapshotPolicy.canResume(existing, questions.map { it.assessmentKey }.toSet())) {
                return@withWriteTransaction StartResult.Resumed(existing.toDomain())
            }
            practiceDao.updateSession(existing.copy(status = "ABANDONED", updatedAt = timeProvider.nowMillis()))
        }

        val now = timeProvider.nowMillis()
        val sessionId = UUID.randomUUID().toString()
        val version = contentRepository.currentContentVersion(knowledgePointId).orEmpty()
        val session = PracticeSessionEntity(
            id = sessionId,
            mode = MODE_CHECKPOINT,
            knowledgePointId = knowledgePointId,
            cardId = null,
            contentVersion = contentRepository.currentContentVersion(knowledgePointId).orEmpty(),
            questionIdsJson = StringListCodec.encode(questions.map { it.questionId }),
            currentQuestionIndex = 0,
            status = STATUS_IN_PROGRESS,
            startedAt = now,
            completedAt = null,
            updatedAt = now,
            reviewScheduleId = null,
            sessionKind = "KNOWLEDGE_POINT",
            questionKnowledgePointIdsJson = StringListCodec.encode(List(questions.size) { knowledgePointId }),
            questionSnapshotsJson = QuestionSnapshotCodec.encodeList(questions.map { QuestionSnapshotCodec.freeze(it, sessionId, version) }),
        )
        practiceDao.insertSession(session)
        StartResult.Started(session.toDomain())
    }

    override fun observeSession(sessionId: String): Flow<PracticeSession?> =
        practiceDao.observeSession(sessionId).map { it?.toDomain() }

    override suspend fun getSession(sessionId: String): PracticeSession? =
        practiceDao.findSession(sessionId)?.toDomain()

    override suspend fun submitAnswer(
        sessionId: String,
        questionId: String,
        selectedOptionIds: Set<String>,
    ): SubmitResult {
        val session = practiceDao.findSession(sessionId) ?: return SubmitResult.SessionNotFound
        if (session.status != STATUS_IN_PROGRESS) return SubmitResult.SessionAlreadyCompleted

        val snapshot = QuestionSnapshotCodec.decodeList(session.questionSnapshotsJson).firstOrNull { it.question.questionId == questionId }
            ?: return SubmitResult.InvalidSelection("历史题目快照不可恢复，请开始当前练习")
        val question = snapshot.question

        // P1-04 §53: selected ids must belong to the current question.
        if (!selectedOptionIds.all { it in question.optionIds }) {
            return SubmitResult.InvalidSelection("包含不属于本题的选项")
        }

        // P1-04 §27: repository-level duplicate guard (DB unique index is the
        // second line of defence).
        if (practiceDao.findAnswer(sessionId, questionId) != null) {
            return SubmitResult.AlreadyAnswered
        }

        // Only the session's CURRENT question may be answered.
        val sessionQuestionIds = StringListCodec.decode(session.questionIdsJson)
        val currentQuestionId = sessionQuestionIds.getOrNull(session.currentQuestionIndex)
        if (questionId != currentQuestionId) {
            return SubmitResult.InvalidSelection("不是当前题目")
        }
        val answerKnowledgePointId = resolveAnswerKnowledgePointId(session, sessionQuestionIds)
            ?: return SubmitResult.InvalidSelection("题目归属快照缺失或无效")

        com.jason.agentgym.domain.model.PracticeJudger.selectionError(question.type, selectedOptionIds)?.let { return SubmitResult.InvalidSelection(it) }
        val correctIds = question.correctOptionIds
        val now = timeProvider.nowMillis()
        val nextIndex = session.currentQuestionIndex + 1
        val completed = nextIndex >= sessionQuestionIds.size

        val answer = UserAnswerEntity(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            questionId = questionId,
            knowledgePointId = answerKnowledgePointId,
            questionVersion = question.version,
            contentVersion = session.contentVersion,
            selectedOptionIdsJson = StringListCodec.encode(selectedOptionIds.sorted()),
            correctOptionIdsJson = StringListCodec.encode(correctIds.sorted()),
            isCorrect = selectedOptionIds == correctIds,
            answeredAt = now,
            assessmentKey = question.assessmentKey,
            questionSnapshotJson = QuestionSnapshotCodec.encode(snapshot.copy(selectedOptionIds = selectedOptionIds.sorted(), correctOptionIds = correctIds.sorted())),
            snapshotProvenance = snapshot.provenance,
        )

        return try {
            database.withWriteTransaction {
                // Read and decide the schedule transition under the same write
                // transaction as the answer. Two sessions for one question can
                // otherwise overwrite each other's reviewCount or stage.
                val scheduleUpdate = computeScheduleUpdate(
                    session = session,
                    knowledgePointId = answerKnowledgePointId,
                    questionId = questionId,
                    assessmentKey = question.assessmentKey,
                    isCorrect = answer.isCorrect,
                    answerId = answer.id,
                    now = now,
                )
                if (scheduleUpdate is ScheduleUpdateResult.Invalid) {
                    return@withWriteTransaction SubmitResult.InvalidSelection(scheduleUpdate.message)
                }
                practiceDao.insertAnswer(answer)
                practiceDao.updateSession(
                    session.copy(
                        currentQuestionIndex = nextIndex,
                        status = if (completed) STATUS_COMPLETED else STATUS_IN_PROGRESS,
                        completedAt = if (completed) now else null,
                        updatedAt = now,
                    ),
                )
                // P2-01 §50/§51: ReviewSchedule upsert runs in the SAME
                // transaction as UserAnswer + PracticeSession. A failure in any
                // step rolls back the whole batch — no half state.
                (scheduleUpdate as? ScheduleUpdateResult.Apply)?.entity?.let { reviewDao.upsertSchedule(it) }
                masteryUpdater.recalculate(answerKnowledgePointId, now)
                PracticeRepository.SubmitResult.Submitted(
                    session = session.toDomain(
                        currentQuestionIndex = nextIndex,
                        status = if (completed) PracticeSessionStatus.COMPLETED else PracticeSessionStatus.IN_PROGRESS,
                        completedAt = if (completed) now else null,
                        updatedAt = now,
                    ),
                    answer = answer.toRecord(),
                )
            }
        } catch (t: android.database.sqlite.SQLiteConstraintException) {
            // Unique (sessionId, questionId) violation — race-condition double submit.
            PracticeRepository.SubmitResult.AlreadyAnswered
        } catch (t: Throwable) {
            // withWriteTransaction rolls back automatically; surface as invalid.
            PracticeRepository.SubmitResult.InvalidSelection("答案保存失败")
        }
    }

    /**
     * P2-01 §13-19 / §26: the ONLY place schedule transitions are decided.
     * CHECKPOINT wrong -> create/reset/reactivate stage 0 due +1d;
     * CHECKPOINT correct -> no change; REVIEW -> advance or reset through
     * [ReviewScheduler].
     */
    private suspend fun computeScheduleUpdate(
        session: PracticeSessionEntity,
        knowledgePointId: String,
        questionId: String,
        assessmentKey: String,
        isCorrect: Boolean,
        answerId: String,
        now: Long,
    ): ScheduleUpdateResult {
        val kpId = knowledgePointId
        val currentQuestionId = contentDao.currentQuestionForLineage(kpId, assessmentKey)?.id
        if (session.mode == MODE_REVIEW) {
            // REVIEW sessions must reference an existing ACTIVE schedule.
            val existing = reviewDao.findScheduleByLineage(kpId, assessmentKey)
                ?: return ScheduleUpdateResult.Invalid("复习任务不存在")
            val state = existing.toState().copy(questionId = currentQuestionId ?: existing.questionId)
            val next = if (isCorrect) {
                ReviewScheduler.scheduleAfterReviewCorrect(state, now, answerId)
            } else {
                ReviewScheduler.scheduleAfterReviewWrong(state, now, answerId)
            }
            return ScheduleUpdateResult.Apply(next.toEntity())
        }
        // mode == CHECKPOINT
        val existing = reviewDao.findScheduleByLineage(kpId, assessmentKey)
        if (isCorrect) {
            // §14: a correct CHECKPOINT answer never creates nor advances.
            return ScheduleUpdateResult.NoChange
        }
        return ScheduleUpdateResult.Apply(
            ReviewScheduler.scheduleAfterCheckpointWrong(kpId, currentQuestionId ?: existing?.questionId ?: questionId, now, existing?.toState(), assessmentKey).toEntity(),
        )
    }

    private fun resolveAnswerKnowledgePointId(
        session: PracticeSessionEntity,
        questionIds: List<String>,
    ): String? {
        val owners = StringListCodec.decode(session.questionKnowledgePointIdsJson)
        return when {
            owners.size == questionIds.size -> owners.getOrNull(session.currentQuestionIndex)?.takeIf { it.isNotBlank() }
            owners.isEmpty() && session.sessionKind != "RANDOM_COURSE" -> session.knowledgePointId
            else -> null
        }
    }

    override suspend fun getSessionQuestion(sessionId: String, questionId: String): PracticeQuestion? {
        val answer = practiceDao.findAnswer(sessionId, questionId)
        if (answer != null) return QuestionSnapshotCodec.decode(answer.questionSnapshotJson)?.question
        return practiceDao.findSession(sessionId)?.let { QuestionSnapshotCodec.decodeList(it.questionSnapshotsJson).firstOrNull { snapshot -> snapshot.question.questionId == questionId }?.question }
    }

    override suspend fun startCurrentLineage(knowledgePointId: String, assessmentKey: String): StartResult = database.withWriteTransaction {
        val current = contentDao.currentQuestionForLineage(knowledgePointId, assessmentKey) ?: return@withWriteTransaction StartResult.NoQuestions
        val question = questionRepository.getQuestion(current.id) ?: return@withWriteTransaction StartResult.NoQuestions
        val id = UUID.randomUUID().toString()
        val version = contentRepository.currentContentVersion(knowledgePointId).orEmpty()
        val now = timeProvider.nowMillis()
        val session = PracticeSessionEntity(id, MODE_CHECKPOINT, knowledgePointId, null, version, StringListCodec.encode(listOf(current.id)), 0, STATUS_IN_PROGRESS, now, null, now, null,
            questionKnowledgePointIdsJson = StringListCodec.encode(listOf(knowledgePointId)),
            questionSnapshotsJson = QuestionSnapshotCodec.encodeList(listOf(QuestionSnapshotCodec.freeze(question, id, version))))
        practiceDao.insertSession(session)
        StartResult.Started(session.toDomain())
    }

    override suspend fun getAnswersForSession(sessionId: String): List<UserAnswerRecord> =
        practiceDao.findAnswersForSession(sessionId).map { it.toRecord() }

    override fun observeKnowledgePointPracticeSummaries(chapterId: String): Flow<List<KnowledgePointPracticeSummary>> =
        contentDao.observeSections(listOf(chapterId)).flatMapLatest { sections ->
            if (sections.isEmpty()) {
                flowOf(emptyList())
            } else {
                val sectionIds = sections.map { it.id }
                contentDao.observeKnowledgePoints(sectionIds).flatMapLatest { knowledgePoints ->
                    if (knowledgePoints.isEmpty()) {
                        flowOf(emptyList())
                    } else {
                        val kpIds = knowledgePoints.map { it.id }
                        combine(
                            questionRepository.observeQuestionCountByKnowledgePoint(chapterId),
                            practiceDao.observeAnswerStats(kpIds),
                            practiceDao.observeInProgressSessions(kpIds),
                            practiceDao.observeCheckpointAnswerHistory(kpIds),
                        ) { counts, stats, inProgress, history ->
                            val statsByKp = stats.associateBy { it.knowledgePointId }
                            val inProgressIds = inProgress.map { it.knowledgePointId }.toSet()
                            val firstByKp = history.groupBy { it.knowledgePointId }
                                .mapValues { (_, rows) -> rows.firstOrNull()?.isCorrect }
                            val latestByKp = history.groupBy { it.knowledgePointId }
                                .mapValues { (_, rows) -> rows.lastOrNull()?.isCorrect }
                            knowledgePoints.map { kp ->
                                KnowledgePointPracticeSummary(
                                    knowledgePointId = kp.id,
                                    title = kp.title,
                                    questionCount = counts[kp.id] ?: 0,
                                    answeredCount = statsByKp[kp.id]?.answeredCount ?: 0,
                                    correctCount = statsByKp[kp.id]?.correctCount ?: 0,
                                    hasInProgressSession = kp.id in inProgressIds,
                                    firstAnswerCorrect = firstByKp[kp.id],
                                    latestAnswerCorrect = latestByKp[kp.id],
                                )
                            }
                        }
                    }
                }
            }
        }

    // ---- entity <-> domain mapping ----

    private fun PracticeSessionEntity.toDomain(
        currentQuestionIndex: Int = this.currentQuestionIndex,
        status: PracticeSessionStatus = this.status.toDomainStatus(),
        completedAt: Long? = this.completedAt,
        updatedAt: Long = this.updatedAt,
    ): PracticeSession = PracticeSession(
        id = id,
        mode = mode,
        knowledgePointId = knowledgePointId,
        cardId = cardId,
        contentVersion = contentVersion,
        questionIds = StringListCodec.decode(questionIdsJson),
        currentQuestionIndex = currentQuestionIndex,
        status = status,
        startedAt = startedAt,
        completedAt = completedAt,
        updatedAt = updatedAt,
        reviewScheduleId = reviewScheduleId,
        sessionKind = sessionKind,
        questionKnowledgePointIds = StringListCodec.decode(questionKnowledgePointIdsJson),
        questionSnapshots = QuestionSnapshotCodec.decodeList(questionSnapshotsJson),
    )

    private fun String.toDomainStatus(): PracticeSessionStatus =
        when (this) {
            STATUS_COMPLETED -> PracticeSessionStatus.COMPLETED
            "ABANDONED" -> PracticeSessionStatus.ABANDONED
            else -> PracticeSessionStatus.IN_PROGRESS
        }

    private fun UserAnswerEntity.toRecord(): UserAnswerRecord =
        UserAnswerRecord(
            id = id,
            sessionId = sessionId,
            questionId = questionId,
            knowledgePointId = knowledgePointId,
            questionVersion = questionVersion,
            contentVersion = contentVersion,
            selectedOptionIds = StringListCodec.decode(selectedOptionIdsJson),
            correctOptionIds = StringListCodec.decode(correctOptionIdsJson),
            isCorrect = isCorrect,
            answeredAt = answeredAt,
            assessmentKey = assessmentKey,
            questionSnapshot = QuestionSnapshotCodec.decode(questionSnapshotJson),
        )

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

    private fun ReviewScheduleState.toEntity(): ReviewScheduleEntity =
        ReviewScheduleEntity(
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

    private sealed interface ScheduleUpdateResult {
        /** Nothing to write (CHECKPOINT correct). */
        data object NoChange : ScheduleUpdateResult

        /** Upsert this entity inside the same transaction. */
        data class Apply(val entity: ReviewScheduleEntity) : ScheduleUpdateResult

        /** REVIEW without a schedule — refuse before writing anything. */
        data class Invalid(val message: String) : ScheduleUpdateResult
    }

    private companion object {
        const val MODE_CHECKPOINT = "CHECKPOINT"
        const val MODE_REVIEW = "REVIEW"
        const val STATUS_IN_PROGRESS = "IN_PROGRESS"
        const val STATUS_COMPLETED = "COMPLETED"
    }
}
