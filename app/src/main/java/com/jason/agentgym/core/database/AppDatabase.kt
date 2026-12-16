package com.jason.agentgym.core.database

import androidx.room3.Database
import androidx.room3.RoomDatabase
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.mastery.dao.MasteryDao
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.progress.dao.LearningProgressDao
import com.jason.agentgym.data.review.dao.ReviewDao

/**
 * AgentGym Room3 database — formal content schema (P1-02) + user learning data
 * (P1-03) + practice sessions & answer history (P1-04) + review scheduling
 * (P2-01) + mastery snapshots (P2-02).
 *
 * Version history:
 *  - v1 (P1-01): TEMP INFRA placeholder table `temp_infra_meta` only.
 *  - v2 (P1-02): TEMP INFRA dropped; 15 formal content tables created
 *    (see [ContentEntities] and [MIGRATION_1_2]).
 *  - v3 (P1-03): 3 user-owned learning tables added — user_knowledge_progress,
 *    user_card_progress, study_session (see [UserLearningEntities] and
 *    [MIGRATION_2_3]). These tables hold NO ForeignKey to content tables, so
 *    course content updates can never cascade-delete user data.
 *  - v4 (P1-04): 2 practice tables added — practice_session, user_answer
 *    (see [PracticeEntities] and [MIGRATION_3_4]). Same user-data contract:
 *    NO ForeignKey to content tables, so course updates / question deletion
 *    can never cascade-delete answer history.
 *  - v5 (P2-01): 1 review table added — review_schedule (see
 *    [ReviewScheduleEntity] and [MIGRATION_4_5]) + nullable
 *    practice_session.reviewScheduleId. Same user-data contract: review
 *    schedules are the user's own state with NO content FK.
 *  - v6 (P2-02): user_mastery snapshot, with NO content FK.
 *  - v7 (P4-01): 3 tables added — chapter_test_question (content-owned, FK
 *    chapter + question CASCADE) plus chapter_test_attempt / chapter_test_answer
 *    (user-owned, NO content FK, full attempt snapshot semantics, P4-01 §9).
 *  - v8 (P4-04B): practice_session generalized for RANDOM_COURSE — nullable
 *    session-level knowledgePointId, sessionKind, questionKnowledgePointIdsJson
 *    (see [MIGRATION_7_8]).
 *  - v9 (P5-02B): 3 USER-owned learning-tools tables added —
 *    user_knowledge_favorite / user_block_note / user_block_highlight (see
 *    [LearningToolsEntities] and [MIGRATION_8_9]). Same user-data contract:
 *    NO ForeignKey to content tables, so a course content replace can never
 *    cascade-delete favorites / notes / highlights.
 *
 * The migration is explicit (never fallbackToDestructiveMigration); migration
 * tests prove v1 -> v2 -> v3 -> v4 -> v5 -> v6 -> v7 -> v8 -> v9 keeps content
 * and user data intact.
 */
@Database(
    entities = [
        ContentPackageEntity::class,
        CourseEntity::class,
        ChapterEntity::class,
        SectionEntity::class,
        KnowledgePointEntity::class,
        KnowledgePointPrerequisiteEntity::class,
        KnowledgePointTagEntity::class,
        LearningCardEntity::class,
        ContentBlockEntity::class,
        CardCheckpointQuestionEntity::class,
        QuestionEntity::class,
        QuestionLineageEntity::class,
        QuestionOptionEntity::class,
        QuestionKnowledgePointEntity::class,
        SourceRefEntity::class,
        AssetEntity::class,
        ChapterTestQuestionEntity::class,
        UserKnowledgeProgressEntity::class,
        UserCardProgressEntity::class,
        StudySessionEntity::class,
        PracticeSessionEntity::class,
        UserAnswerEntity::class,
        ReviewScheduleEntity::class,
        UserMasteryEntity::class,
        ChapterTestAttemptEntity::class,
        ChapterTestAnswerEntity::class,
        UserKnowledgeFavoriteEntity::class,
        UserBlockNoteEntity::class,
        UserBlockHighlightEntity::class,
    ],
    version = 11,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun lineageDao(): com.jason.agentgym.data.content.dao.QuestionLineageDao
    abstract fun contentDao(): ContentDao

    abstract fun learningProgressDao(): LearningProgressDao

    abstract fun practiceDao(): PracticeDao

    abstract fun reviewDao(): ReviewDao

    abstract fun masteryDao(): MasteryDao

    abstract fun chapterTestDao(): com.jason.agentgym.data.chaptertest.dao.ChapterTestDao

    abstract fun learningToolsDao(): com.jason.agentgym.data.learningtools.dao.LearningToolsDao
}
