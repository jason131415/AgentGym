package com.jason.agentgym.core.database

/**
 * REAL v8 schema fixture, extracted verbatim from the production v1.0.0
 * Room-generated `AppDatabase_Impl.createAllTables` (commit
 * e0895935c4291b826506d88c5e58a2972730371d, Room 3.0.3, identityHash
 * ddeb5ab61f9f39a4fc82f466fce54c52). 25 v8-era tables + all indices; the three
 * P5-02B learning-tools tables are intentionally ABSENT.
 *
 * Used by [Migration89Test] to build a REAL v8 database (user_version = 8) and
 * prove that `MIGRATION_8_9` preserves every row and creates exactly the three
 * new USER-owned tables with 0 Content FK.
 */
object V8SchemaFixture {

    /** v8 `AppDatabase_Impl` createAllTables SQL, verbatim (order preserved). */
    val CREATE_SQL: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `content_package` (`packageId` TEXT NOT NULL, `schemaVersion` TEXT NOT NULL, `contentVersion` TEXT NOT NULL, `generatedAt` TEXT, `courseId` TEXT NOT NULL, `payloadSha256` TEXT NOT NULL, `importedAt` INTEGER NOT NULL, PRIMARY KEY(`packageId`))",
        "CREATE TABLE IF NOT EXISTS `course` (`id` TEXT NOT NULL, `packageId` TEXT NOT NULL, `title` TEXT NOT NULL, `language` TEXT NOT NULL, `sourceRepository` TEXT NOT NULL, `sourceBranch` TEXT, `license` TEXT NOT NULL, `attribution` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`packageId`) REFERENCES `content_package`(`packageId`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `idx_course_package` ON `course` (`packageId`)",
        "CREATE TABLE IF NOT EXISTS `chapter` (`id` TEXT NOT NULL, `courseId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `title` TEXT NOT NULL, `summary` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`courseId`) REFERENCES `course`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `idx_chapter_course` ON `chapter` (`courseId`)",
        "CREATE TABLE IF NOT EXISTS `section` (`id` TEXT NOT NULL, `chapterId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `title` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`chapterId`) REFERENCES `chapter`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `idx_section_chapter` ON `section` (`chapterId`)",
        "CREATE TABLE IF NOT EXISTS `knowledge_point` (`id` TEXT NOT NULL, `sectionId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `title` TEXT NOT NULL, `summary` TEXT NOT NULL, `estimatedMinutes` INTEGER NOT NULL, `difficulty` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`sectionId`) REFERENCES `section`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `idx_knowledge_point_section` ON `knowledge_point` (`sectionId`)",
        "CREATE TABLE IF NOT EXISTS `knowledge_point_prerequisite` (`knowledgePointId` TEXT NOT NULL, `prerequisiteId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, PRIMARY KEY(`knowledgePointId`, `prerequisiteId`), FOREIGN KEY(`knowledgePointId`) REFERENCES `knowledge_point`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`prerequisiteId`) REFERENCES `knowledge_point`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `idx_kp_prerequisite_prereq` ON `knowledge_point_prerequisite` (`prerequisiteId`)",
        "CREATE TABLE IF NOT EXISTS `knowledge_point_tag` (`knowledgePointId` TEXT NOT NULL, `tag` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, PRIMARY KEY(`knowledgePointId`, `tag`), FOREIGN KEY(`knowledgePointId`) REFERENCES `knowledge_point`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE TABLE IF NOT EXISTS `learning_card` (`id` TEXT NOT NULL, `knowledgePointId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `title` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`knowledgePointId`) REFERENCES `knowledge_point`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `idx_learning_card_kp` ON `learning_card` (`knowledgePointId`)",
        "CREATE TABLE IF NOT EXISTS `content_block` (`id` TEXT NOT NULL, `cardId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `type` TEXT NOT NULL, `text` TEXT, `itemsJson` TEXT, `language` TEXT, `code` TEXT, `assetId` TEXT, `caption` TEXT, `headersJson` TEXT, `rowsJson` TEXT, `style` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`cardId`) REFERENCES `learning_card`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `idx_content_block_card` ON `content_block` (`cardId`)",
        "CREATE TABLE IF NOT EXISTS `card_checkpoint_question` (`cardId` TEXT NOT NULL, `questionId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, PRIMARY KEY(`cardId`, `questionId`), FOREIGN KEY(`cardId`) REFERENCES `learning_card`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`questionId`) REFERENCES `question`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `idx_card_checkpoint_question` ON `card_checkpoint_question` (`questionId`)",
        "CREATE TABLE IF NOT EXISTS `question` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `difficulty` TEXT NOT NULL, `scenarioContext` TEXT, `stem` TEXT NOT NULL, `explanation` TEXT NOT NULL, `reviewStatus` TEXT NOT NULL, `reviewedBy` TEXT, `version` INTEGER, `shuffleOptions` INTEGER, `estimatedSeconds` INTEGER, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `question_option` (`questionId` TEXT NOT NULL, `optionId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `text` TEXT NOT NULL, `isCorrect` INTEGER NOT NULL, PRIMARY KEY(`questionId`, `optionId`), FOREIGN KEY(`questionId`) REFERENCES `question`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE TABLE IF NOT EXISTS `question_knowledge_point` (`questionId` TEXT NOT NULL, `knowledgePointId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, PRIMARY KEY(`questionId`, `knowledgePointId`), FOREIGN KEY(`questionId`) REFERENCES `question`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`knowledgePointId`) REFERENCES `knowledge_point`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `idx_question_knowledge_point_kp` ON `question_knowledge_point` (`knowledgePointId`)",
        "CREATE TABLE IF NOT EXISTS `source_ref` (`id` TEXT NOT NULL, `ownerType` TEXT NOT NULL, `ownerId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `repository` TEXT NOT NULL, `path` TEXT NOT NULL, `sourceSha` TEXT NOT NULL, `headingPathJson` TEXT NOT NULL, `lineStart` INTEGER, `lineEnd` INTEGER, `url` TEXT, `attribution` TEXT, `license` TEXT, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `asset` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `path` TEXT NOT NULL, `sha256` TEXT, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `chapter_test_question` (`chapterId` TEXT NOT NULL, `questionId` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, PRIMARY KEY(`chapterId`, `questionId`), FOREIGN KEY(`chapterId`) REFERENCES `chapter`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`questionId`) REFERENCES `question`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `idx_chapter_test_question` ON `chapter_test_question` (`questionId`)",
        "CREATE TABLE IF NOT EXISTS `user_knowledge_progress` (`knowledgePointId` TEXT NOT NULL, `status` TEXT NOT NULL, `firstStartedAt` INTEGER, `lastStudiedAt` INTEGER, `completedAt` INTEGER, `completedContentVersion` TEXT, `currentCardId` TEXT, `currentBlockIndex` INTEGER, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`knowledgePointId`))",
        "CREATE TABLE IF NOT EXISTS `user_card_progress` (`cardId` TEXT NOT NULL, `knowledgePointId` TEXT NOT NULL, `lastBlockIndex` INTEGER NOT NULL, `completedAt` INTEGER, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`cardId`))",
        "CREATE INDEX IF NOT EXISTS `idx_user_card_progress_kp` ON `user_card_progress` (`knowledgePointId`)",
        "CREATE TABLE IF NOT EXISTS `study_session` (`id` TEXT NOT NULL, `knowledgePointId` TEXT NOT NULL, `cardId` TEXT, `startedAt` INTEGER NOT NULL, `lastResumedAt` INTEGER, `endedAt` INTEGER, `durationMillis` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE INDEX IF NOT EXISTS `idx_study_session_kp` ON `study_session` (`knowledgePointId`)",
        "CREATE TABLE IF NOT EXISTS `practice_session` (`id` TEXT NOT NULL, `mode` TEXT NOT NULL, `knowledgePointId` TEXT, `cardId` TEXT, `contentVersion` TEXT NOT NULL, `questionIdsJson` TEXT NOT NULL, `currentQuestionIndex` INTEGER NOT NULL, `status` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `completedAt` INTEGER, `updatedAt` INTEGER NOT NULL, `reviewScheduleId` TEXT, `sessionKind` TEXT NOT NULL, `questionKnowledgePointIdsJson` TEXT NOT NULL, PRIMARY KEY(`id`))",
        "CREATE INDEX IF NOT EXISTS `idx_practice_session_kp` ON `practice_session` (`knowledgePointId`)",
        "CREATE TABLE IF NOT EXISTS `user_answer` (`id` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `questionId` TEXT NOT NULL, `knowledgePointId` TEXT NOT NULL, `questionVersion` INTEGER, `contentVersion` TEXT NOT NULL, `selectedOptionIdsJson` TEXT NOT NULL, `correctOptionIdsJson` TEXT NOT NULL, `isCorrect` INTEGER NOT NULL, `answeredAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_user_answer_sessionId_questionId` ON `user_answer` (`sessionId`, `questionId`)",
        "CREATE INDEX IF NOT EXISTS `idx_user_answer_kp` ON `user_answer` (`knowledgePointId`)",
        "CREATE TABLE IF NOT EXISTS `review_schedule` (`id` TEXT NOT NULL, `knowledgePointId` TEXT NOT NULL, `questionId` TEXT NOT NULL, `status` TEXT NOT NULL, `stage` INTEGER NOT NULL, `nextDueAt` INTEGER, `firstScheduledAt` INTEGER NOT NULL, `lastReviewedAt` INTEGER, `completedAt` INTEGER, `reviewCount` INTEGER NOT NULL, `lastReviewAnswerId` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_review_schedule_kp_question` ON `review_schedule` (`knowledgePointId`, `questionId`)",
        "CREATE INDEX IF NOT EXISTS `idx_review_schedule_status_due` ON `review_schedule` (`status`, `nextDueAt`)",
        "CREATE TABLE IF NOT EXISTS `user_mastery` (`knowledgePointId` TEXT NOT NULL, `score` INTEGER NOT NULL, `readingScore` INTEGER NOT NULL, `assessmentScore` INTEGER NOT NULL, `retentionScore` INTEGER NOT NULL, `questionCountAtCalculation` INTEGER NOT NULL, `algorithmVersion` INTEGER NOT NULL, `contentVersionAtCalculation` TEXT, `lastEvidenceAt` INTEGER, `calculatedAt` INTEGER NOT NULL, PRIMARY KEY(`knowledgePointId`))",
        "CREATE TABLE IF NOT EXISTS `chapter_test_attempt` (`id` TEXT NOT NULL, `chapterId` TEXT NOT NULL, `chapterTitleSnapshot` TEXT NOT NULL, `contentVersion` TEXT NOT NULL, `questionIdsJson` TEXT NOT NULL, `questionSnapshotsJson` TEXT NOT NULL, `currentQuestionIndex` INTEGER NOT NULL, `status` TEXT NOT NULL, `totalQuestions` INTEGER NOT NULL, `correctCount` INTEGER NOT NULL, `scorePercent` INTEGER, `passed` INTEGER, `startedAt` INTEGER NOT NULL, `completedAt` INTEGER, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE INDEX IF NOT EXISTS `idx_chapter_test_attempt_chapter_status` ON `chapter_test_attempt` (`chapterId`, `status`)",
        "CREATE TABLE IF NOT EXISTS `chapter_test_answer` (`id` TEXT NOT NULL, `attemptId` TEXT NOT NULL, `questionId` TEXT NOT NULL, `relatedKnowledgePointIdsJson` TEXT NOT NULL, `selectedOptionIdsJson` TEXT NOT NULL, `correctOptionIdsJson` TEXT NOT NULL, `isCorrect` INTEGER NOT NULL, `answeredAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_chapter_test_answer_attemptId_questionId` ON `chapter_test_answer` (`attemptId`, `questionId`)",
        "CREATE INDEX IF NOT EXISTS `idx_chapter_test_answer_attempt` ON `chapter_test_answer` (`attemptId`)",
        "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
        "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'ddeb5ab61f9f39a4fc82f466fce54c52')",
    )

    /**
     * Representative v8-era rows (Content chain + every USER-owned table),
     * inserted in FK-safe order. Column lists mirror the v8 DDL above.
     */
    val INSERT_SQL: List<String> = listOf(
        "INSERT INTO `content_package` (`packageId`,`schemaVersion`,`contentVersion`,`generatedAt`,`courseId`,`payloadSha256`,`importedAt`) VALUES ('fixture-pkg','1.1','1.1',NULL,'fixture-course','fixture-sha',1000)",
        "INSERT INTO `course` (`id`,`packageId`,`title`,`language`,`sourceRepository`,`sourceBranch`,`license`,`attribution`) VALUES ('fixture-course','fixture-pkg','Fixture Course','zh-CN','fixture-repo','main','fixture-license',NULL)",
        "INSERT INTO `chapter` (`id`,`courseId`,`orderIndex`,`title`,`summary`) VALUES ('fixture-chapter','fixture-course',1,'Fixture Chapter',NULL)",
        "INSERT INTO `section` (`id`,`chapterId`,`orderIndex`,`title`) VALUES ('fixture-section','fixture-chapter',1,'Fixture Section')",
        "INSERT INTO `knowledge_point` (`id`,`sectionId`,`orderIndex`,`title`,`summary`,`estimatedMinutes`,`difficulty`) VALUES ('fixture-kp','fixture-section',1,'Fixture KP','Fixture summary',10,'BEGINNER')",
        "INSERT INTO `learning_card` (`id`,`knowledgePointId`,`orderIndex`,`title`) VALUES ('fixture-card','fixture-kp',1,'Fixture Card')",
        "INSERT INTO `content_block` (`id`,`cardId`,`orderIndex`,`type`,`text`,`itemsJson`,`language`,`code`,`assetId`,`caption`,`headersJson`,`rowsJson`,`style`) VALUES ('fixture-block','fixture-card',1,'paragraph','Fixture paragraph text',NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL)",
        "INSERT INTO `question` (`id`,`type`,`difficulty`,`scenarioContext`,`stem`,`explanation`,`reviewStatus`,`reviewedBy`,`version`,`shuffleOptions`,`estimatedSeconds`) VALUES ('fixture-question','SINGLE_CHOICE','EASY',NULL,'Fixture stem','Fixture explanation','UNREVIEWED',NULL,1,0,30)",
        "INSERT INTO `question_option` (`questionId`,`optionId`,`orderIndex`,`text`,`isCorrect`) VALUES ('fixture-question','fixture-option-a',1,'Option A',1)",
        "INSERT INTO `card_checkpoint_question` (`cardId`,`questionId`,`orderIndex`) VALUES ('fixture-card','fixture-question',1)",
        "INSERT INTO `question_knowledge_point` (`questionId`,`knowledgePointId`,`orderIndex`) VALUES ('fixture-question','fixture-kp',1)",
        "INSERT INTO `chapter_test_question` (`chapterId`,`questionId`,`orderIndex`) VALUES ('fixture-chapter','fixture-question',1)",
        "INSERT INTO `user_knowledge_progress` (`knowledgePointId`,`status`,`firstStartedAt`,`lastStudiedAt`,`completedAt`,`completedContentVersion`,`currentCardId`,`currentBlockIndex`,`updatedAt`) VALUES ('fixture-kp','COMPLETED',1000,2000,2000,'1.1','fixture-card',0,2000)",
        "INSERT INTO `user_card_progress` (`cardId`,`knowledgePointId`,`lastBlockIndex`,`completedAt`,`updatedAt`) VALUES ('fixture-card','fixture-kp',1,2000,2000)",
        "INSERT INTO `study_session` (`id`,`knowledgePointId`,`cardId`,`startedAt`,`lastResumedAt`,`endedAt`,`durationMillis`,`createdAt`,`updatedAt`) VALUES ('fixture-study','fixture-kp',NULL,1000,NULL,2000,1000,1000,2000)",
        "INSERT INTO `practice_session` (`id`,`mode`,`knowledgePointId`,`cardId`,`contentVersion`,`questionIdsJson`,`currentQuestionIndex`,`status`,`startedAt`,`completedAt`,`updatedAt`,`reviewScheduleId`,`sessionKind`,`questionKnowledgePointIdsJson`) VALUES ('fixture-practice','CHECKPOINT','fixture-kp',NULL,'1.1','[\"fixture-question\"]',1,'COMPLETED',1000,2000,2000,NULL,'KNOWLEDGE_POINT','[\"fixture-kp\"]')",
        "INSERT INTO `user_answer` (`id`,`sessionId`,`questionId`,`knowledgePointId`,`questionVersion`,`contentVersion`,`selectedOptionIdsJson`,`correctOptionIdsJson`,`isCorrect`,`answeredAt`) VALUES ('fixture-answer','fixture-practice','fixture-question','fixture-kp',1,'1.1','[\"fixture-option-a\"]','[\"fixture-option-a\"]',1,2000)",
        "INSERT INTO `review_schedule` (`id`,`knowledgePointId`,`questionId`,`status`,`stage`,`nextDueAt`,`firstScheduledAt`,`lastReviewedAt`,`completedAt`,`reviewCount`,`lastReviewAnswerId`,`updatedAt`) VALUES ('fixture-review','fixture-kp','fixture-question','ACTIVE',2,9000,2000,3000,NULL,2,'fixture-answer',3000)",
        "INSERT INTO `user_mastery` (`knowledgePointId`,`score`,`readingScore`,`assessmentScore`,`retentionScore`,`questionCountAtCalculation`,`algorithmVersion`,`contentVersionAtCalculation`,`lastEvidenceAt`,`calculatedAt`) VALUES ('fixture-kp',80,80,80,80,2,1,'1.1',3000,3000)",
        "INSERT INTO `chapter_test_attempt` (`id`,`chapterId`,`chapterTitleSnapshot`,`contentVersion`,`questionIdsJson`,`questionSnapshotsJson`,`currentQuestionIndex`,`status`,`totalQuestions`,`correctCount`,`scorePercent`,`passed`,`startedAt`,`completedAt`,`updatedAt`) VALUES ('fixture-attempt','fixture-chapter','Fixture Chapter','1.1','[\"fixture-question\"]','[]',1,'COMPLETED',1,1,100,1,1000,2000,2000)",
        "INSERT INTO `chapter_test_answer` (`id`,`attemptId`,`questionId`,`relatedKnowledgePointIdsJson`,`selectedOptionIdsJson`,`correctOptionIdsJson`,`isCorrect`,`answeredAt`) VALUES ('fixture-chapter-answer','fixture-attempt','fixture-question','[\"fixture-kp\"]','[\"fixture-option-a\"]','[\"fixture-option-a\"]',1,2000)",
    )

    /** All v8-era table names (21), for existence assertions. */
    val TABLE_NAMES: List<String> = listOf(
        "content_package", "course", "chapter", "section", "knowledge_point",
        "knowledge_point_prerequisite", "knowledge_point_tag", "learning_card",
        "content_block", "card_checkpoint_question", "question", "question_option",
        "question_knowledge_point", "source_ref", "asset", "chapter_test_question",
        "user_knowledge_progress", "user_card_progress", "study_session",
        "practice_session", "user_answer", "review_schedule", "user_mastery",
        "chapter_test_attempt", "chapter_test_answer",
    )
}
