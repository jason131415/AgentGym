package com.jason.agentgym.data.lineage

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.*
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dto.*
import com.jason.agentgym.data.content.importer.*
import com.jason.agentgym.data.content.parser.*
import com.jason.agentgym.data.repository.*
import com.jason.agentgym.domain.model.*
import com.jason.agentgym.domain.repository.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuestionLineageArchitectureTest {
    private val context: android.content.Context = ApplicationProvider.getApplicationContext()
    private val name = "f0a_lineage_matrix.db"
    private lateinit var db: AppDatabase
    private lateinit var importer: ContentImporter
    private lateinit var practice: PracticeRepositoryImpl
    private lateinit var review: ReviewRepositoryImpl
    private lateinit var history: WrongAnswerHistoryRepositoryImpl
    private val clock = object : TimeProvider { var now = 1700000000000L; override fun nowMillis() = now }
    private val kp = "ha.ch01.s01.kp02"
    private val oldId = "ha.q.ch01.003"
    private lateinit var original: ContentPackageDto
    @Before fun setup() = runBlocking {
        context.deleteDatabase(name); open()
        val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.1.json").bufferedReader().use { it.readText() }
        original = ContentPackageParser().parse(raw).dto
        assertTrue(importer.import(raw) is ContentImportResult.Imported)
    }
    private fun open() {
        db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        importer = ContentImporter(db, db.contentDao(), db.chapterTestDao())
        val questions = QuestionRepositoryImpl(db.contentDao())
        val content = ContentRepositoryImpl(context, db.contentDao(), importer)
        practice = PracticeRepositoryImpl(db, db.practiceDao(), questions, content, db.contentDao(), db.reviewDao(), clock)
        review = ReviewRepositoryImpl(db, db.reviewDao(), db.practiceDao(), questions, content, db.contentDao(), clock)
        history = WrongAnswerHistoryRepositoryImpl(db.practiceDao(), db.chapterTestDao(), db.contentDao())
    }
    @After fun cleanup() { db.close(); context.deleteDatabase(name) }
    private fun raw(dto: ContentPackageDto): String {
        val encoded = Json.encodeToString(ContentPackageDto.serializer(), dto)
        return Json.encodeToString(ContentPackageDto.serializer(), dto.copy(integrity = IntegrityDto("sha256", CanonicalSha256.of(Json.parseToJsonElement(encoded)))))
    }
    private fun changed(id: String = oldId, key: String = oldId, correct: String = "d", remove: Boolean = false): ContentPackageDto {
        val questions = original.questions.mapNotNull { q -> if(q.id != oldId) q else if(remove) null else q.copy(id=id, assessmentKey=key, stem="replacement $id", correctOptionIds=listOf(correct), explanation="replacement explanation", version=2) }
        return original.copy(contentVersion="f0a-${clock.now++}", questions=questions, chapters=original.chapters.map { c -> c.copy(
            chapterTestQuestionIds=c.chapterTestQuestionIds?.mapNotNull { if(it==oldId) if(remove) null else id else it },
            sections=c.sections.map { s -> s.copy(knowledgePoints=s.knowledgePoints.map { k -> k.copy(cards=k.cards.map { card -> card.copy(checkpointQuestionIds=card.checkpointQuestionIds?.mapNotNull { if(it==oldId) if(remove) null else id else it }) }) }) }
        ) })
    }
    private suspend fun answer(correct: Boolean): PracticeRepository.SubmitResult.Submitted {
        val start = practice.startOrResume(kp) as PracticeRepository.StartResult.Started
        val question = practice.getSessionQuestion(start.session.id,start.session.questionIds.single())!!
        val selected = if(correct) question.correctOptionIds else setOf(question.options.first { !it.isCorrect }.optionId)
        return practice.submitAnswer(start.session.id,question.questionId,selected) as PracticeRepository.SubmitResult.Submitted
    }
    @Test fun A_sameIdLimitedEditKeepsAnswerAndSessionSnapshot() = runBlocking {
        val answer = answer(false)
        val before = practice.getSessionQuestion(answer.session.id,oldId)!!
        assertTrue(importer.import(raw(changed())) is ContentImportResult.Imported)
        assertEquals(before,practice.getSessionQuestion(answer.session.id,oldId))
        val start = practice.startOrResume(kp) as PracticeRepository.StartResult.Started
        assertEquals("replacement $oldId",practice.getSessionQuestion(start.session.id,oldId)?.stem)
        assertEquals(oldId,practice.getSessionQuestion(start.session.id,oldId)?.assessmentKey)
    }
    @Test fun B_sameIdSemanticMutationNeverRejudgesHistoricalVerdict() = runBlocking {
        val submitted = answer(true)
        assertTrue(importer.import(raw(changed(correct="a"))) is ContentImportResult.Imported)
        val saved = practice.getAnswersForSession(submitted.session.id).single()
        assertTrue(saved.isCorrect); assertEquals(listOf("d"),saved.correctOptionIds)
        assertEquals(setOf("d"),practice.getSessionQuestion(submitted.session.id,oldId)?.correctOptionIds)
        assertEquals(setOf("a"),QuestionRepositoryImpl(db.contentDao()).getQuestion(oldId)?.correctOptionIds)
    }
    @Test fun C_newIdSameLineageInheritsOneSlotAndOneSchedule() = runBlocking {
        val submitted = answer(false)
        val schedule = db.reviewDao().findScheduleByLineage(kp,oldId)!!
        db.reviewDao().upsertSchedule(schedule.copy(stage=2, reviewCount=2, nextDueAt=clock.now-1))
        assertTrue(importer.import(raw(changed(id="fixture-B"))) is ContentImportResult.Imported)
        val inherited = db.reviewDao().findScheduleByLineage(kp,oldId)!!
        assertEquals(schedule.id,inherited.id); assertEquals(2,inherited.stage); assertEquals(2,inherited.reviewCount)
        assertEquals("fixture-B",inherited.questionId); assertEquals(1,db.reviewDao().countAll())
        assertEquals(1,db.masteryDao().find(kp)?.questionCountAtCalculation)
        val item = history.observeHistory().first().items.single()
        assertEquals(oldId,item.questionId); assertEquals(submitted.answer.questionSnapshot?.question?.stem,item.questionStem)
        assertEquals("fixture-B",item.currentQuestionId)
        val fresh = practice.startCurrentLineage(kp,oldId) as PracticeRepository.StartResult.Started
        assertEquals(listOf("fixture-B"),fresh.session.questionIds)
        val q = practice.getSessionQuestion(fresh.session.id,"fixture-B")!!
        assertTrue(practice.submitAnswer(fresh.session.id,q.questionId,q.correctOptionIds) is PracticeRepository.SubmitResult.Submitted)
        assertEquals(40,db.masteryDao().find(kp)?.assessmentScore)
        assertEquals(1,db.masteryDao().find(kp)?.questionCountAtCalculation)
        assertEquals(2,db.masteryDao().find(kp)?.algorithmVersion)
        assertEquals(1,db.reviewDao().countAll())
    }
    @Test fun D_newLineageSeparatesAndOldLineageRetires() = runBlocking {
        answer(true)
        assertTrue(importer.import(raw(changed(id="fixture-L2",key="L2"))) is ContentImportResult.Imported)
        val score = db.masteryDao().find(kp)!!
        assertEquals(1,score.questionCountAtCalculation);assertEquals(0,score.assessmentScore);assertEquals(0,score.retentionScore)
        assertEquals(PracticeRepository.StartResult.NoQuestions,practice.startCurrentLineage(kp,oldId))
    }
    @Test fun E_missingCurrentKeepsFullHistoryWithoutMasteryPollution() = runBlocking {
        val submitted = answer(false)
        assertTrue(importer.import(raw(changed(remove=true))) is ContentImportResult.Imported)
        val old = history.observeHistory().first().items.single()
        assertTrue(old.questionAvailable);assertNull(old.currentQuestionId)
        assertEquals(submitted.answer.questionSnapshot?.question,practice.getSessionQuestion(submitted.session.id,oldId))
        assertEquals(0,db.masteryDao().find(kp)?.questionCountAtCalculation)
        assertEquals(ReviewRepository.StartReviewResult.QuestionUnavailable, review.startOrResumeReview(db.reviewDao().findScheduleByLineage(kp,oldId)!!.id).let { if(it is ReviewRepository.StartReviewResult.NotDue) { clock.now+=86400000L; review.startOrResumeReview(db.reviewDao().findScheduleByLineage(kp,oldId)!!.id) } else it })
    }
    @Test fun F_reviewReplacementKeepsDueUpcomingCompletedCycle() = runBlocking {
        answer(false)
        val schedule = db.reviewDao().findScheduleByLineage(kp,oldId)!!
        assertEquals(1,review.observeReviewDashboard(clock.now).first().upcomingCount)
        clock.now += 86400000L
        assertTrue(importer.import(raw(changed(id="fixture-B"))) is ContentImportResult.Imported)
        assertEquals(1,review.observeReviewDashboard(clock.now).first().dueCount)
        repeat(4) {
            val start = review.startOrResumeReview(schedule.id) as ReviewRepository.StartReviewResult.Started
            assertEquals(listOf("fixture-B"),start.session.questionIds)
            val q=practice.getSessionQuestion(start.session.id,"fixture-B")!!
            assertTrue(practice.submitAnswer(start.session.id,q.questionId,q.correctOptionIds) is PracticeRepository.SubmitResult.Submitted)
            clock.now += 31*86400000L
        }
        assertEquals(1,db.reviewDao().countAll());assertEquals("COMPLETED",db.reviewDao().findSchedule(schedule.id)?.status)
        assertEquals(1,review.observeReviewDashboard(clock.now).first().completedCount)
    }
    @Test fun H_restartRetainsHistoricalContentIdentityAndStage() = runBlocking {
        val submitted = answer(false)
        assertTrue(importer.import(raw(changed(id="fixture-B"))) is ContentImportResult.Imported)
        val before=history.observeHistory().first();db.close();open()
        assertEquals(before,history.observeHistory().first())
        assertEquals(submitted.answer.questionSnapshot,practice.getAnswersForSession(submitted.session.id).single().questionSnapshot)
        assertEquals("fixture-B",db.reviewDao().findScheduleByLineage(kp,oldId)?.questionId)
        assertEquals(2,db.masteryDao().find(kp)?.algorithmVersion)
    }
    @Test fun H2_sameBundledRevisionCannotDowngradeImportedReplacementAfterReopen() = runBlocking {
        val content = ContentRepositoryImpl(context, db.contentDao(), importer)
        assertTrue(content.ensureBundledContent() is ContentImportResult.Imported)
        assertTrue(importer.import(raw(changed(id="fixture-B"))) is ContentImportResult.Imported)
        val version=db.contentDao().contentVersionForKnowledgePoint(kp)
        assertTrue(content.ensureBundledContent() is ContentImportResult.AlreadyCurrent)
        assertEquals(version,db.contentDao().contentVersionForKnowledgePoint(kp))
        db.close();open()
        val reopenedContent = ContentRepositoryImpl(context, db.contentDao(), importer)
        assertTrue(reopenedContent.ensureBundledContent() is ContentImportResult.AlreadyCurrent)
        assertEquals("fixture-B",db.contentDao().currentQuestionForLineage(kp,oldId)?.id)
        val versionNow=db.contentDao().contentVersionForKnowledgePoint(kp)!!
        db.practiceDao().insertSession(PracticeSessionEntity("legacy-no-snapshot","CHECKPOINT",kp,null,versionNow,"[\"missing-legacy\"]",0,"IN_PROGRESS",clock.now,null,clock.now,null))
        val checkpoint=practice.startOrResume(kp) as PracticeRepository.StartResult.Started
        assertEquals("ABANDONED",db.practiceDao().findSession("legacy-no-snapshot")?.status)
        assertEquals(listOf("fixture-B"),checkpoint.session.questionIds)
        db.practiceDao().insertSession(PracticeSessionEntity("legacy-random","CHECKPOINT",null,null,versionNow,"[\"missing-random\"]",0,"IN_PROGRESS",clock.now,null,clock.now,null,"RANDOM_COURSE","[\"$kp\"]"))
        assertTrue(practice.startOrResumeRandom(original.course.id,1) is PracticeRepository.RandomStartResult.Started)
        assertEquals("ABANDONED",db.practiceDao().findSession("legacy-random")?.status)
        val q=practice.getSessionQuestion(checkpoint.session.id,"fixture-B")!!
        assertTrue(practice.submitAnswer(checkpoint.session.id,q.questionId,setOf(q.options.first { !it.isCorrect }.optionId)) is PracticeRepository.SubmitResult.Submitted)
        val schedule=db.reviewDao().findScheduleByLineage(kp,oldId)!!
        clock.now+=86400000L
        db.practiceDao().insertSession(PracticeSessionEntity("legacy-review","REVIEW",kp,null,versionNow,"[\"missing-review\"]",0,"IN_PROGRESS",clock.now,null,clock.now,schedule.id))
        val currentReview=review.startOrResumeReview(schedule.id) as ReviewRepository.StartReviewResult.Started
        assertEquals(listOf("fixture-B"),currentReview.session.questionIds)
        assertEquals("ABANDONED",db.practiceDao().findSession("legacy-review")?.status)
        assertEquals(1,db.reviewDao().countAll());assertEquals(schedule.stage,db.reviewDao().findSchedule(schedule.id)?.stage)
    }
    @Test fun activeDuplicateAndCrossTargetAndIdentityMutationAreRejectedAtomically() = runBlocking {
        val altered=changed(id="fixture-B")
        val duplicated=altered.copy(questions=altered.questions+original.questions.first { it.id==oldId },chapters=altered.chapters.map { c -> c.copy(sections=c.sections.map { s -> s.copy(knowledgePoints=s.knowledgePoints.map { k -> if(k.id==kp) k.copy(cards=k.cards.map { it.copy(checkpointQuestionIds=it.checkpointQuestionIds.orEmpty()+oldId) }) else k }) }) })
        assertTrue(importer.import(raw(duplicated)) is ContentImportResult.InvalidPackage)
        assertTrue(importer.import(raw(changed(key="mutated-key"))) is ContentImportResult.StorageFailure)
        val crossed=altered.copy(questions=altered.questions.map { if(it.id=="fixture-B") it.copy(knowledgePointIds=listOf("ha.ch01.s01.kp01")) else it })
        assertTrue(importer.import(raw(crossed)) is ContentImportResult.StorageFailure)
        assertNotNull(db.contentDao().findQuestion(oldId));assertNull(db.contentDao().findQuestion("fixture-B"))
    }
}
