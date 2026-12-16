package com.jason.agentgym.core.database

import android.content.Context
import androidx.room3.Room
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.mastery.MasteryUpdater
import com.jason.agentgym.data.mastery.dao.MasteryDao
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.learningtools.dao.LearningToolsDao
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.progress.dao.LearningProgressDao
import com.jason.agentgym.data.progress.session.RoomStudySessionStore
import com.jason.agentgym.data.progress.session.StudySessionStore
import com.jason.agentgym.data.progress.session.StudySessionTracker
import com.jason.agentgym.data.repository.ChapterTestRepositoryImpl
import com.jason.agentgym.data.repository.ContentRepositoryImpl
import com.jason.agentgym.data.repository.LearningInsightsRepositoryImpl
import com.jason.agentgym.data.repository.LearningProgressRepositoryImpl
import com.jason.agentgym.data.repository.LearningToolsRepositoryImpl
import com.jason.agentgym.data.repository.MasteryRepositoryImpl
import com.jason.agentgym.data.repository.PracticeRepositoryImpl
import com.jason.agentgym.data.repository.QuestionRepositoryImpl
import com.jason.agentgym.data.repository.ReviewRepositoryImpl
import com.jason.agentgym.data.repository.WrongAnswerHistoryRepositoryImpl
import com.jason.agentgym.data.review.dao.ReviewDao
import com.jason.agentgym.domain.repository.ChapterTestRepository
import com.jason.agentgym.domain.repository.ContentRepository
import com.jason.agentgym.domain.repository.LearningProgressRepository
import com.jason.agentgym.domain.repository.LearningInsightsRepository
import com.jason.agentgym.domain.repository.LearningToolsRepository
import com.jason.agentgym.domain.repository.MasteryRepository
import com.jason.agentgym.domain.repository.PracticeRepository
import com.jason.agentgym.domain.repository.QuestionRepository
import com.jason.agentgym.domain.repository.ReviewRepository
import com.jason.agentgym.domain.repository.WrongAnswerHistoryRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt wiring for the Room3 database and the data layer.
 *
 * The database is opened with the explicit migrations (v1 TEMP INFRA -> v2
 * formal content schema -> v3 user learning data); destructive migration
 * fallback is never used.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideLearningSearchRepository(
        contentDao: ContentDao,
        learningToolsRepository: LearningToolsRepository,
    ): com.jason.agentgym.domain.repository.LearningSearchRepository =
        com.jason.agentgym.data.repository.LearningSearchRepositoryImpl(contentDao, learningToolsRepository)

    @Provides
    @Singleton
    fun provideAppDatabase(
        @ApplicationContext context: Context,
    ): AppDatabase =
        Room.databaseBuilder(
            context = context,
            klass = AppDatabase::class.java,
            name = DATABASE_NAME,
        )
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
            )
            .build()

    @Provides
    @Singleton
    fun provideLearningToolsDao(database: AppDatabase): LearningToolsDao =
        database.learningToolsDao()

    @Provides
    @Singleton
    fun provideLearningToolsRepository(
        database: AppDatabase,
        learningToolsDao: LearningToolsDao,
        timeProvider: com.jason.agentgym.core.time.TimeProvider,
    ): LearningToolsRepository = LearningToolsRepositoryImpl(
        database = database,
        learningToolsDao = learningToolsDao,
        timeProvider = timeProvider,
    )

    @Provides
    @Singleton
    fun provideContentDao(database: AppDatabase): ContentDao =
        database.contentDao()

    @Provides
    @Singleton
    fun provideChapterTestDao(database: AppDatabase): com.jason.agentgym.data.chaptertest.dao.ChapterTestDao =
        database.chapterTestDao()

    @Provides
    @Singleton
    fun provideWrongAnswerHistoryRepository(
        practiceDao: PracticeDao,
        chapterTestDao: com.jason.agentgym.data.chaptertest.dao.ChapterTestDao,
        contentDao: ContentDao,
    ): WrongAnswerHistoryRepository =
        WrongAnswerHistoryRepositoryImpl(practiceDao, chapterTestDao, contentDao)

    @Provides
    @Singleton
    fun provideChapterTestRepository(
        database: AppDatabase,
        chapterTestDao: com.jason.agentgym.data.chaptertest.dao.ChapterTestDao,
        contentDao: ContentDao,
        learningProgressDao: LearningProgressDao,
        timeProvider: com.jason.agentgym.core.time.TimeProvider,
    ): ChapterTestRepository = ChapterTestRepositoryImpl(
        database = database,
        chapterTestDao = chapterTestDao,
        contentDao = contentDao,
        learningProgressDao = learningProgressDao,
        timeProvider = timeProvider,
    )

    @Provides
    @Singleton
    fun provideLearningProgressDao(database: AppDatabase): LearningProgressDao =
        database.learningProgressDao()

    @Provides
    @Singleton
    fun providePracticeDao(database: AppDatabase): PracticeDao =
        database.practiceDao()

    @Provides
    @Singleton
    fun provideReviewDao(database: AppDatabase): ReviewDao =
        database.reviewDao()

    @Provides
    @Singleton
    fun provideMasteryDao(database: AppDatabase): MasteryDao = database.masteryDao()

    @Provides
    @Singleton
    fun provideMasteryUpdater(
        contentDao: ContentDao,
        progressDao: LearningProgressDao,
        practiceDao: PracticeDao,
        reviewDao: ReviewDao,
        masteryDao: MasteryDao,
    ): MasteryUpdater = MasteryUpdater(contentDao, progressDao, practiceDao, reviewDao, masteryDao)

    @Provides
    @Singleton
    fun provideMasteryRepository(
        database: AppDatabase,
        contentDao: ContentDao,
        masteryDao: MasteryDao,
        updater: MasteryUpdater,
        timeProvider: com.jason.agentgym.core.time.TimeProvider,
    ): MasteryRepository = MasteryRepositoryImpl(database, contentDao, masteryDao, updater, timeProvider)

    @Provides
    @Singleton
    fun provideLearningInsightsRepository(
        contentRepository: ContentRepository,
        contentDao: ContentDao,
        masteryRepository: MasteryRepository,
        progressDao: LearningProgressDao,
        practiceDao: PracticeDao,
        reviewDao: ReviewDao,
    ): LearningInsightsRepository = LearningInsightsRepositoryImpl(
        contentRepository, contentDao, masteryRepository, progressDao, practiceDao, reviewDao,
    )

    @Provides
    @Singleton
    fun provideContentImporter(
        database: AppDatabase,
        dao: ContentDao,
        chapterTestDao: com.jason.agentgym.data.chaptertest.dao.ChapterTestDao,
    ): ContentImporter = ContentImporter(
        database = database,
        dao = dao,
        chapterTestDao = chapterTestDao,
    )

    @Provides
    @Singleton
    fun provideContentRepository(
        importer: ContentImporter,
        dao: ContentDao,
        masteryRepository: MasteryRepository,
        @ApplicationContext context: Context,
    ): ContentRepository = ContentRepositoryImpl(
        context = context,
        contentDao = dao,
        contentImporter = importer,
        masteryRepository = masteryRepository,
    )

    @Provides
    @Singleton
    fun provideLearningProgressRepository(
        database: AppDatabase,
        contentDao: ContentDao,
        learningProgressDao: LearningProgressDao,
        masteryUpdater: MasteryUpdater,
        timeProvider: com.jason.agentgym.core.time.TimeProvider,
    ): LearningProgressRepository = LearningProgressRepositoryImpl(
        database = database,
        contentDao = contentDao,
        learningProgressDao = learningProgressDao,
        masteryUpdater = masteryUpdater,
        timeProvider = timeProvider,
    )

    @Provides
    @Singleton
    fun provideStudySessionStore(dao: LearningProgressDao): StudySessionStore =
        RoomStudySessionStore(dao)

    @Provides
    @Singleton
    fun provideStudySessionTracker(
        store: StudySessionStore,
        timeProvider: com.jason.agentgym.core.time.TimeProvider,
    ): StudySessionTracker = StudySessionTracker(
        store = store,
        timeProvider = timeProvider,
    )

    @Provides
    @Singleton
    fun provideQuestionRepository(contentDao: ContentDao): QuestionRepository =
        QuestionRepositoryImpl(contentDao = contentDao)

    @Provides
    @Singleton
    fun providePracticeRepository(
        database: AppDatabase,
        practiceDao: PracticeDao,
        questionRepository: QuestionRepository,
        contentRepository: ContentRepository,
        contentDao: ContentDao,
        reviewDao: ReviewDao,
        masteryUpdater: MasteryUpdater,
        timeProvider: com.jason.agentgym.core.time.TimeProvider,
    ): PracticeRepository = PracticeRepositoryImpl(
        database = database,
        practiceDao = practiceDao,
        questionRepository = questionRepository,
        contentRepository = contentRepository,
        contentDao = contentDao,
        reviewDao = reviewDao,
        masteryUpdater = masteryUpdater,
        timeProvider = timeProvider,
    )

    @Provides
    @Singleton
    fun provideReviewRepository(
        database: AppDatabase,
        reviewDao: ReviewDao,
        practiceDao: PracticeDao,
        questionRepository: QuestionRepository,
        contentRepository: ContentRepository,
        contentDao: ContentDao,
        timeProvider: com.jason.agentgym.core.time.TimeProvider,
    ): ReviewRepository = ReviewRepositoryImpl(
        database = database,
        reviewDao = reviewDao,
        practiceDao = practiceDao,
        questionRepository = questionRepository,
        contentRepository = contentRepository,
        contentDao = contentDao,
        timeProvider = timeProvider,
    )

    private const val DATABASE_NAME = "agentgym.db"
}
