package com.jason.agentgym.data.repository

import androidx.room3.RoomDatabase
import androidx.room3.withWriteTransaction
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.ChapterEntity
import com.jason.agentgym.core.database.ChapterTestAnswerEntity
import com.jason.agentgym.core.database.ChapterTestAttemptEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.chaptertest.ChapterTestQuestionAssembler
import com.jason.agentgym.data.chaptertest.ChapterTestSnapshotCodec
import com.jason.agentgym.data.chaptertest.dao.ChapterTestAttemptSummaryRow
import com.jason.agentgym.data.chaptertest.dao.ChapterTestDao
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.domain.model.ChapterTestAnswerRecord
import com.jason.agentgym.domain.model.ChapterTestAttempt
import com.jason.agentgym.domain.model.ChapterTestHistoryEntry
import com.jason.agentgym.domain.model.ChapterTestOverview
import com.jason.agentgym.domain.model.ChapterTestQuestionResult
import com.jason.agentgym.domain.model.ChapterTestResult
import com.jason.agentgym.domain.model.ChapterTestScoring
import com.jason.agentgym.domain.model.ChapterTestState
import com.jason.agentgym.domain.model.ChapterTestStatus
import com.jason.agentgym.domain.model.PracticeJudger
import com.jason.agentgym.domain.model.WeakKnowledgePoint
import com.jason.agentgym.domain.repository.ChapterTestRepository
import com.jason.agentgym.domain.repository.ChapterTestRepository.StartResult
import com.jason.agentgym.domain.repository.ChapterTestRepository.SubmitResult
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * [ChapterTestRepository] backed by the P4-01 tables (§14 / §16 / §17).
 *
 * STRONG ISOLATION (§20): submitAnswer writes ONLY chapter_test_answer +
 * chapter_test_attempt inside a single Room transaction. It never calls
 * MasteryUpdater, never touches ReviewScheduler / ReviewDao, never writes
 * user_answer, never changes Reading Progress, StudySession or CHECKPOINT
 * accuracy — by construction (no such DAO is even injected here).
 *
 * Snapshot freezing (§10): a new attempt stores the FULL question set
 * (ChapterTestQuestionSnapshot) in questionSnapshotsJson. All history views
 * render from the snapshot, so later question updates / deletions / content
 * version changes can never break a result.
 *
 * Option order (§11): seed = attemptId:questionId via [OptionShuffler]; the
 * same attempt shows the same order across recomposition, Activity recreate and
 * App restart. Question order is strict chapter_test_question.orderIndex —
 * never random.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ChapterTestRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val chapterTestDao: ChapterTestDao,
    private val contentDao: ContentDao,
    private val learningProgressDao: com.jason.agentgym.data.progress.dao.LearningProgressDao,
    private val timeProvider: TimeProvider,
) : ChapterTestRepository {

    override fun observeChapterOverview(chapterId: String): Flow<ChapterTestOverview?> =
        chapterTestDao.observeChapter(chapterId).flatMapLatest { chapter ->
            if (chapter == null) {
                flowOf(null)
            } else {
                combine(
                    chapterTestDao.observeChapterTestRefs(listOf(chapterId)),
                    observeReadingProgress(chapterId),
                    chapterTestDao.observeAttemptSummaries(chapterId),
                    observePackageVersion(chapter),
                    chapterTestDao.observeTotalEstimatedSeconds(chapterId),
                ) { refs, reading, summaries, version, estimatedSeconds ->
                    buildOverview(
                        chapter = chapter,
                        questionCount = refs.size,
                        estimatedSeconds = estimatedSeconds,
                        readingCompleted = reading.completed,
                        readingTotal = reading.total,
                        currentVersion = version.orEmpty(),
                        summaries = summaries,
                    )
                }
            }
        }

    override fun observeCourseOverviews(courseId: String): Flow<List<ChapterTestOverview>> =
        contentDao.observeChapters(courseId).flatMapLatest { chapters ->
            if (chapters.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    chapters.map { chapter ->
                        observeChapterOverview(chapter.id).map { overview ->
                            chapter.id to overview
                        }
                    },
                ) { pairs ->
                    pairs.sortedBy { (chapterId, _) -> chapters.indexOfFirst { it.id == chapterId } }
                        .mapNotNull { (_, overview) -> overview }
                }
            }
        }

    override suspend fun startOrResume(chapterId: String): StartResult {
        val chapterTitle = chapterTestDao.chapterTitle(chapterId) ?: return StartResult.NotFound
        val refIds = chapterTestDao.chapterTestQuestionIds(chapterId)
        if (refIds.isEmpty()) return StartResult.NoTest

        val kpIds = chapterTestDao.knowledgePointIdsOfChapter(chapterId)
        val completed = kpIds.count { kpId ->
            learningProgressDao.findKnowledgeProgress(kpId)?.status == STATUS_COMPLETED
        }
        if (completed != kpIds.size) {
            return StartResult.Locked(readingCompleted = completed, readingTotal = kpIds.size)
        }

        val contentVersion = kpIds.firstOrNull()
            ?.let { contentDao.contentVersionForKnowledgePoint(it) }
            .orEmpty()
        if (contentVersion.isEmpty()) return StartResult.NotFound

        val existing = chapterTestDao.findInProgressAttempt(chapterId)
        if (existing != null && existing.contentVersion == contentVersion) {
            return StartResult.Resumed(existing.toDomain())
        }

        // Freeze the FULL question set before creating the attempt (§10).
        val snapshots = ChapterTestQuestionAssembler.assembleSnapshots(
            refIds = refIds,
            entitiesById = chapterTestDao.questionsByIds(refIds).associateBy { it.id },
            optionsByQuestion = chapterTestDao.optionsForQuestions(refIds).groupBy { it.questionId },
            knowledgePointsByQuestion = chapterTestDao.questionKnowledgePointsForQuestions(refIds)
                .groupBy { it.questionId },
            sourceRefsByQuestion = chapterTestDao.sourceRefsForQuestions(refIds).groupBy { it.ownerId },
        )
        // A referenced question missing from the current content means the test
        // cannot be assembled faithfully — never start a partial test.
        if (snapshots.size != refIds.size) return StartResult.NoTest

        val now = timeProvider.nowMillis()
        return try {
            database.withWriteTransaction {
                // Old content version IN_PROGRESS attempts are never resumed as
                // the current one; they are abandoned (§16).
                chapterTestDao.abandonInProgressAttemptsExceptVersion(chapterId, contentVersion, now)
                val attempt = ChapterTestAttemptEntity(
                    id = UUID.randomUUID().toString(),
                    chapterId = chapterId,
                    chapterTitleSnapshot = chapterTitle,
                    contentVersion = contentVersion,
                    questionIdsJson = StringListCodec.encode(refIds),
                    questionSnapshotsJson = ChapterTestSnapshotCodec.encode(snapshots),
                    currentQuestionIndex = 0,
                    status = STATUS_IN_PROGRESS,
                    totalQuestions = snapshots.size,
                    correctCount = 0,
                    scorePercent = null,
                    passed = null,
                    startedAt = now,
                    completedAt = null,
                    updatedAt = now,
                )
                chapterTestDao.insertAttempt(attempt)
                StartResult.Started(attempt.toDomain())
            }
        } catch (t: Throwable) {
            // Transaction rolled back automatically; nothing partial survives.
            StartResult.NotFound
        }
    }

    override fun observeAttempt(attemptId: String): Flow<ChapterTestAttempt?> =
        chapterTestDao.observeAttempt(attemptId).map { it?.toDomain() }

    override suspend fun submitAnswer(
        attemptId: String,
        questionId: String,
        selectedOptionIds: Set<String>,
    ): SubmitResult {
        val attempt = chapterTestDao.findAttempt(attemptId) ?: return SubmitResult.AttemptNotFound
        if (attempt.status != STATUS_IN_PROGRESS) return SubmitResult.AttemptAlreadyCompleted

        // Repository-level duplicate guard (§17): a concurrent submit may have
        // already committed an answer row for this question. The DB unique
        // index (attemptId, questionId) is the second line of defence.
        if (chapterTestDao.findAnswer(attemptId, questionId) != null) {
            return SubmitResult.AlreadyAnswered
        }

        // Only the attempt's CURRENT question may be submitted (§17). The
        // authority is the frozen snapshot, NOT the live question table.
        val snapshots = ChapterTestSnapshotCodec.decode(attempt.questionSnapshotsJson)
        val index = attempt.currentQuestionIndex
        val snapshot = snapshots.getOrNull(index)
        if (snapshot == null || snapshot.questionId != questionId) {
            return SubmitResult.InvalidSelection("不是当前题目")
        }

        // Selected ids must belong to the snapshot's option ids (§17).
        if (!selectedOptionIds.all { it in snapshot.optionIds }) {
            return SubmitResult.InvalidSelection("包含不属于本题的选项")
        }
        PracticeJudger.selectionError(snapshot.type, selectedOptionIds)
            ?.let { return SubmitResult.InvalidSelection(it) }

        // Judgement is optionId SET equality — never A/B/C/D position (§17),
        // never partial credit.
        val correctIds = snapshot.correctOptionIds
        val isCorrect = selectedOptionIds == correctIds
        val now = timeProvider.nowMillis()
        val nextIndex = index + 1
        val completed = nextIndex >= snapshots.size
        val newCorrectCount = attempt.correctCount + if (isCorrect) 1 else 0
        val scorePercent = if (completed) {
            ChapterTestScoring.scorePercent(newCorrectCount, snapshots.size)
        } else {
            null
        }
        val passed = if (completed) ChapterTestScoring.passed(scorePercent!!) else null

        val answer = ChapterTestAnswerEntity(
            id = UUID.randomUUID().toString(),
            attemptId = attemptId,
            questionId = questionId,
            relatedKnowledgePointIdsJson = StringListCodec.encode(snapshot.knowledgePointIds),
            selectedOptionIdsJson = StringListCodec.encode(selectedOptionIds.sorted()),
            correctOptionIdsJson = StringListCodec.encode(correctIds.sorted()),
            isCorrect = isCorrect,
            answeredAt = now,
        )

        return try {
            database.withWriteTransaction {
                // INSERT answer + advance the attempt in ONE transaction (§17).
                chapterTestDao.insertAnswer(answer)
                val updated = attempt.copy(
                    currentQuestionIndex = nextIndex,
                    status = if (completed) STATUS_COMPLETED else STATUS_IN_PROGRESS,
                    correctCount = newCorrectCount,
                    scorePercent = scorePercent,
                    passed = passed,
                    completedAt = if (completed) now else null,
                    updatedAt = now,
                )
                chapterTestDao.updateAttempt(updated)
                SubmitResult.Submitted(
                    attempt = updated.toDomain(snapshots),
                    answer = answer.toRecord(),
                )
            }
        } catch (e: android.database.sqlite.SQLiteConstraintException) {
            // Unique (attemptId, questionId) violation — race double submit.
            SubmitResult.AlreadyAnswered
        } catch (t: Throwable) {
            SubmitResult.InvalidSelection("答案保存失败")
        }
    }

    override suspend fun getResult(attemptId: String): ChapterTestResult? {        val attempt = chapterTestDao.findAttempt(attemptId) ?: return null
        if (attempt.status != STATUS_COMPLETED) return null
        val snapshots = ChapterTestSnapshotCodec.decode(attempt.questionSnapshotsJson)
        val answersById = chapterTestDao.findAnswersForAttempt(attemptId).associateBy { it.questionId }

        val questionResults = snapshots.map { snapshot ->
            val answer = answersById[snapshot.questionId]
            ChapterTestQuestionResult(
                snapshot = snapshot,
                selectedOptionIds = answer?.let { StringListCodec.decode(it.selectedOptionIdsJson) }.orEmpty(),
                correctOptionIds = answer?.let { StringListCodec.decode(it.correctOptionIdsJson) }.orEmpty(),
                isCorrect = answer?.isCorrect ?: false,
                answeredAt = answer?.answeredAt ?: 0L,
            )
        }

        // Weak knowledge points (§21): miss count per related KP of incorrect
        // answers, DESC; ties broken by the chapter's current content order;
        // at most 3. Used ONLY for explanation / relearn — never written to
        // Mastery.
        val missCounts = mutableMapOf<String, Int>()
        questionResults.filter { !it.isCorrect }.forEach { result ->
            result.snapshot.knowledgePointIds.forEach { kpId ->
                missCounts[kpId] = (missCounts[kpId] ?: 0) + 1
            }
        }
        val chapterOrder = chapterTestDao.knowledgePointIdsOfChapter(attempt.chapterId)
        val orderIndexById = chapterOrder.withIndex().associate { (i, id) -> id to i }
        val titlesById = chapterTestDao.knowledgePointTitles(missCounts.keys.toList())
            .associate { it.id to it.title }
        val weak = missCounts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { orderIndexById[it.key] ?: Int.MAX_VALUE }
                    .thenBy { it.key },
            )
            .take(MAX_WEAK_KNOWLEDGE_POINTS)
            .map { (kpId, count) ->
                WeakKnowledgePoint(
                    knowledgePointId = kpId,
                    title = titlesById[kpId],
                    missCount = count,
                )
            }

        return ChapterTestResult(
            attempt = attempt.toDomain(snapshots),
            questionResults = questionResults,
            weakKnowledgePoints = weak,
        )
    }

    override suspend fun knowledgePointTitles(ids: List<String>): Map<String, String> =
        chapterTestDao.knowledgePointTitles(ids).associate { it.id to it.title }

    // ---- overview building ----

    private fun buildOverview(
        chapter: ChapterEntity,
        questionCount: Int,
        estimatedSeconds: Int,
        readingCompleted: Int,
        readingTotal: Int,
        currentVersion: String,
        summaries: List<ChapterTestAttemptSummaryRow>,
    ): ChapterTestOverview {
        val state = when {
            questionCount == 0 -> ChapterTestState.NoTest
            readingCompleted < readingTotal ->
                ChapterTestState.Locked(readingCompleted = readingCompleted, readingTotal = readingTotal)
            else -> ChapterTestState.Ready
        }

        val completedCurrent = summaries.filter { it.status == STATUS_COMPLETED && it.contentVersion == currentVersion }
        val latestScore = completedCurrent.firstOrNull()?.scorePercent
        val bestScore = completedCurrent.maxOfOrNull { it.scorePercent ?: 0 }
        val inProgress = summaries.firstOrNull {
            it.status == STATUS_IN_PROGRESS && it.contentVersion == currentVersion
        }

        val history = summaries
            .filter { it.status == STATUS_COMPLETED }
            .map { row ->
                ChapterTestHistoryEntry(
                    attemptId = row.id,
                    contentVersion = row.contentVersion,
                    isCurrentVersion = row.contentVersion == currentVersion,
                    status = ChapterTestStatus.COMPLETED,
                    scorePercent = row.scorePercent,
                    passed = row.passed,
                    correctCount = row.correctCount,
                    totalQuestions = row.totalQuestions,
                    startedAt = row.startedAt,
                    completedAt = row.completedAt,
                )
            }

        return ChapterTestOverview(
            chapterId = chapter.id,
            chapterTitle = chapter.title,
            questionCount = questionCount,
            estimatedSeconds = estimatedSeconds,
            readingCompleted = readingCompleted,
            readingTotal = readingTotal,
            state = state,
            currentVersion = currentVersion,
            inProgressAttemptId = inProgress?.id,
            inProgressQuestionIndex = inProgress?.currentQuestionIndex,
            latestScore = latestScore,
            bestScore = bestScore,
            attemptCount = completedCurrent.size,
            passedEver = completedCurrent.any { it.passed == true },
            history = history,
        )
    }

    /** (completed, total) reading progress for one chapter, reactive. */
    private fun observeReadingProgress(chapterId: String): Flow<ReadingProgressCounts> =
        contentDao.observeSections(listOf(chapterId)).flatMapLatest { sections ->
            if (sections.isEmpty()) {
                flowOf(ReadingProgressCounts(0, 0))
            } else {
                contentDao.observeKnowledgePoints(sections.map { it.id }).flatMapLatest { knowledgePoints ->
                    if (knowledgePoints.isEmpty()) {
                        flowOf(ReadingProgressCounts(0, 0))
                    } else {
                        learningProgressDao.observeKnowledgeProgressFor(knowledgePoints.map { it.id }).map { rows ->
                            val completed = rows.count { it.status == STATUS_COMPLETED }
                            ReadingProgressCounts(completed = completed, total = knowledgePoints.size)
                        }
                    }
                }
            }
        }

    /** Content version of the chapter's package, reactive. */
    private fun observePackageVersion(chapter: ChapterEntity): Flow<String?> =
        contentDao.observeCourse(chapter.courseId).flatMapLatest { course ->
            if (course == null) {
                flowOf(null)
            } else {
                contentDao.observePackage(course.packageId).map { it?.contentVersion }.distinctUntilChanged()
            }
        }

    // ---- entity <-> domain mapping ----

    private fun ChapterTestAttemptEntity.toDomain(
        snapshots: List<com.jason.agentgym.domain.model.ChapterTestQuestionSnapshot> =
            ChapterTestSnapshotCodec.decode(questionSnapshotsJson),
    ): ChapterTestAttempt = ChapterTestAttempt(
        id = id,
        chapterId = chapterId,
        chapterTitle = chapterTitleSnapshot,
        contentVersion = contentVersion,
        questionIds = StringListCodec.decode(questionIdsJson),
        questions = snapshots,
        currentQuestionIndex = currentQuestionIndex,
        status = ChapterTestStatus.fromStorage(status),
        totalQuestions = totalQuestions,
        correctCount = correctCount,
        scorePercent = scorePercent,
        passed = passed,
        startedAt = startedAt,
        completedAt = completedAt,
        updatedAt = updatedAt,
    )

    private fun ChapterTestAnswerEntity.toRecord(): ChapterTestAnswerRecord =
        ChapterTestAnswerRecord(
            id = id,
            attemptId = attemptId,
            questionId = questionId,
            relatedKnowledgePointIds = StringListCodec.decode(relatedKnowledgePointIdsJson),
            selectedOptionIds = StringListCodec.decode(selectedOptionIdsJson),
            correctOptionIds = StringListCodec.decode(correctOptionIdsJson),
            isCorrect = isCorrect,
            answeredAt = answeredAt,
        )

    private data class ReadingProgressCounts(val completed: Int, val total: Int)

    private companion object {
        const val STATUS_IN_PROGRESS = "IN_PROGRESS"
        const val STATUS_COMPLETED = "COMPLETED"
        const val MAX_WEAK_KNOWLEDGE_POINTS = 3
    }
}
