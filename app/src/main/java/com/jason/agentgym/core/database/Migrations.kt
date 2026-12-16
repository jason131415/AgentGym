package com.jason.agentgym.core.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Explicit Room3 migrations.
 *
 * Migration 1 -> 2 (P1-01 TEMP INFRA -> P1-02 formal content schema):
 *  1. Drops the placeholder table `temp_infra_meta`.
 *  2. Creates the 15 formal content tables with column names / nullability /
 *     foreign keys that exactly match the @Entity definitions in
 *     [ContentEntities].
 *
 * Constraints mirror the entity definitions:
 *  - nullable fields (generatedAt, sourceBranch, summary, difficulty, complex
 *    block fields, optionals on question/sourceRef/asset) stay nullable;
 *  - every other column is NOT NULL;
 *  - child tables cascade on parent delete (chapter -> section -> knowledge
 *    point -> learning card -> content block / checkpoint refs; question ->
 *    option / knowledge point refs).
 */
val MIGRATION_1_2: Migration = Migration(1, 2) { connection: SQLiteConnection ->
    connection.execSQL("DROP TABLE IF EXISTS `temp_infra_meta`")

    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `content_package` (
            `packageId` TEXT NOT NULL,
            `schemaVersion` TEXT NOT NULL,
            `contentVersion` TEXT NOT NULL,
            `generatedAt` TEXT,
            `courseId` TEXT NOT NULL,
            `payloadSha256` TEXT NOT NULL,
            `importedAt` INTEGER NOT NULL,
            PRIMARY KEY(`packageId`)
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `course` (
            `id` TEXT NOT NULL,
            `packageId` TEXT NOT NULL,
            `title` TEXT NOT NULL,
            `language` TEXT NOT NULL,
            `sourceRepository` TEXT NOT NULL,
            `sourceBranch` TEXT,
            `license` TEXT NOT NULL,
            `attribution` TEXT,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`packageId`) REFERENCES `content_package`(`packageId`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `chapter` (
            `id` TEXT NOT NULL,
            `courseId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            `title` TEXT NOT NULL,
            `summary` TEXT,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`courseId`) REFERENCES `course`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `section` (
            `id` TEXT NOT NULL,
            `chapterId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            `title` TEXT NOT NULL,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`chapterId`) REFERENCES `chapter`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `knowledge_point` (
            `id` TEXT NOT NULL,
            `sectionId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            `title` TEXT NOT NULL,
            `summary` TEXT NOT NULL,
            `estimatedMinutes` INTEGER NOT NULL,
            `difficulty` TEXT,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`sectionId`) REFERENCES `section`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `knowledge_point_prerequisite` (
            `knowledgePointId` TEXT NOT NULL,
            `prerequisiteId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            PRIMARY KEY(`knowledgePointId`, `prerequisiteId`),
            FOREIGN KEY(`knowledgePointId`) REFERENCES `knowledge_point`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`prerequisiteId`) REFERENCES `knowledge_point`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `knowledge_point_tag` (
            `knowledgePointId` TEXT NOT NULL,
            `tag` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            PRIMARY KEY(`knowledgePointId`, `tag`),
            FOREIGN KEY(`knowledgePointId`) REFERENCES `knowledge_point`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `learning_card` (
            `id` TEXT NOT NULL,
            `knowledgePointId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            `title` TEXT NOT NULL,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`knowledgePointId`) REFERENCES `knowledge_point`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `content_block` (
            `id` TEXT NOT NULL,
            `cardId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            `type` TEXT NOT NULL,
            `text` TEXT,
            `itemsJson` TEXT,
            `language` TEXT,
            `code` TEXT,
            `assetId` TEXT,
            `caption` TEXT,
            `headersJson` TEXT,
            `rowsJson` TEXT,
            `style` TEXT,
            PRIMARY KEY(`id`),
            FOREIGN KEY(`cardId`) REFERENCES `learning_card`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `question` (
            `id` TEXT NOT NULL,
            `type` TEXT NOT NULL,
            `difficulty` TEXT NOT NULL,
            `scenarioContext` TEXT,
            `stem` TEXT NOT NULL,
            `explanation` TEXT NOT NULL,
            `reviewStatus` TEXT NOT NULL,
            `reviewedBy` TEXT,
            `version` INTEGER,
            `shuffleOptions` INTEGER,
            `estimatedSeconds` INTEGER,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `card_checkpoint_question` (
            `cardId` TEXT NOT NULL,
            `questionId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            PRIMARY KEY(`cardId`, `questionId`),
            FOREIGN KEY(`cardId`) REFERENCES `learning_card`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`questionId`) REFERENCES `question`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `question_option` (
            `questionId` TEXT NOT NULL,
            `optionId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            `text` TEXT NOT NULL,
            `isCorrect` INTEGER NOT NULL,
            PRIMARY KEY(`questionId`, `optionId`),
            FOREIGN KEY(`questionId`) REFERENCES `question`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `question_knowledge_point` (
            `questionId` TEXT NOT NULL,
            `knowledgePointId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            PRIMARY KEY(`questionId`, `knowledgePointId`),
            FOREIGN KEY(`questionId`) REFERENCES `question`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`knowledgePointId`) REFERENCES `knowledge_point`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `source_ref` (
            `id` TEXT NOT NULL,
            `ownerType` TEXT NOT NULL,
            `ownerId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            `repository` TEXT NOT NULL,
            `path` TEXT NOT NULL,
            `sourceSha` TEXT NOT NULL,
            `headingPathJson` TEXT NOT NULL,
            `lineStart` INTEGER,
            `lineEnd` INTEGER,
            `url` TEXT,
            `attribution` TEXT,
            `license` TEXT,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `asset` (
            `id` TEXT NOT NULL,
            `type` TEXT NOT NULL,
            `path` TEXT NOT NULL,
            `sha256` TEXT,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )

    // Indices mirror the @Index declarations in the entity definitions.
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_course_package` ON `course` (`packageId`)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_chapter_course` ON `chapter` (`courseId`)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_section_chapter` ON `section` (`chapterId`)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_knowledge_point_section` ON `knowledge_point` (`sectionId`)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_kp_prerequisite_prereq` ON `knowledge_point_prerequisite` (`prerequisiteId`)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_learning_card_kp` ON `learning_card` (`knowledgePointId`)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_content_block_card` ON `content_block` (`cardId`)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_card_checkpoint_question` ON `card_checkpoint_question` (`questionId`)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_question_knowledge_point_kp` ON `question_knowledge_point` (`knowledgePointId`)")
}

/**
 * Migration 2 -> 3 (P1-02 formal content schema -> P1-03 user learning data).
 *
 * P1-03 adds the three USER-owned tables:
 *  - user_knowledge_progress
 *  - user_card_progress
 *  - study_session
 *
 * Content tables are NOT touched: no column change, no DROP, no ALTER. The only
 * guarantees needed by the migration test are:
 *  1. every P1-02 row survives untouched (v2 -> v3 is additive);
 *  2. the three new tables exist with the exact @Entity column layout;
 *  3. the new tables carry NO ForeignKey to content tables (user data must never
 *     be cascade-deleted by a course content update / replacement).
 */
val MIGRATION_2_3: Migration = Migration(2, 3) { connection: SQLiteConnection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `user_knowledge_progress` (
            `knowledgePointId` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `firstStartedAt` INTEGER,
            `lastStudiedAt` INTEGER,
            `completedAt` INTEGER,
            `completedContentVersion` TEXT,
            `currentCardId` TEXT,
            `currentBlockIndex` INTEGER,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`knowledgePointId`)
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `user_card_progress` (
            `cardId` TEXT NOT NULL,
            `knowledgePointId` TEXT NOT NULL,
            `lastBlockIndex` INTEGER NOT NULL,
            `completedAt` INTEGER,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`cardId`)
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `study_session` (
            `id` TEXT NOT NULL,
            `knowledgePointId` TEXT NOT NULL,
            `cardId` TEXT,
            `startedAt` INTEGER NOT NULL,
            `lastResumedAt` INTEGER,
            `endedAt` INTEGER,
            `durationMillis` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )

    // Indices mirror the @Index declarations on the new entities. There are no
    // FK columns, hence no FK indices.
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_user_card_progress_kp` ON `user_card_progress` (`knowledgePointId`)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_study_session_kp` ON `study_session` (`knowledgePointId`)")
}

/**
 * Migration 3 -> 4 (P1-03 user learning schema -> P1-04 practice schema).
 *
 * P1-04 adds the two USER-owned practice tables:
 *  - practice_session (one row per checkpoint practice run)
 *  - user_answer (one row per answered question, historical snapshot)
 *
 * Content tables and P1-03 user tables are NOT touched: no column change, no
 * DROP, no ALTER. Guarantees verified by the migration test:
 *  1. every P1-02 content row survives untouched (1 course / 1 chapter /
 *     3 sections / 8 KP / 8 cards / 15 blocks / 11 questions / 40 options / …);
 *  2. every P1-03 user row survives untouched (user_knowledge_progress /
 *     user_card_progress / study_session);
 *  3. the two new tables exist with the exact @Entity column layout and the
 *     unique (sessionId, questionId) index;
 *  4. the new tables carry NO ForeignKey to content tables — answer history can
 *     never be cascade-deleted by a course content update or question removal.
 */
val MIGRATION_3_4: Migration = Migration(3, 4) { connection: SQLiteConnection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `practice_session` (
            `id` TEXT NOT NULL,
            `mode` TEXT NOT NULL,
            `knowledgePointId` TEXT NOT NULL,
            `cardId` TEXT,
            `contentVersion` TEXT NOT NULL,
            `questionIdsJson` TEXT NOT NULL,
            `currentQuestionIndex` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `startedAt` INTEGER NOT NULL,
            `completedAt` INTEGER,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `user_answer` (
            `id` TEXT NOT NULL,
            `sessionId` TEXT NOT NULL,
            `questionId` TEXT NOT NULL,
            `knowledgePointId` TEXT NOT NULL,
            `questionVersion` INTEGER,
            `contentVersion` TEXT NOT NULL,
            `selectedOptionIdsJson` TEXT NOT NULL,
            `correctOptionIdsJson` TEXT NOT NULL,
            `isCorrect` INTEGER NOT NULL,
            `answeredAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )

    // Indices mirror the @Index declarations on the new entities. The unique
    // (sessionId, questionId) index is the database-level dedupe guard against
    // double submission of the same question.
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_practice_session_kp` ON `practice_session` (`knowledgePointId`)")
    connection.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_user_answer_sessionId_questionId` ON `user_answer` (`sessionId`, `questionId`)",
    )
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_user_answer_kp` ON `user_answer` (`knowledgePointId`)")
}

/**
 * Migration 4 -> 5 (P1-04 practice schema -> P2-01 review scheduling).
 *
 * P2-01 adds ONE user-owned review table + ONE nullable column:
 *  - `review_schedule` (the user's own review state; NO ForeignKey to content
 *    tables — question deletion / content replacement can never cascade-delete
 *    review schedules);
 *  - `practice_session.reviewScheduleId` (nullable TEXT, default NULL) so a
 *    REVIEW-mode session points at its ReviewSchedule. Existing CHECKPOINT
 *    sessions keep NULL.
 *
 * Nothing is dropped or rebuilt: content tables, P1-03 user tables and P1-04
 * practice tables are untouched, so v4 user data survives with ZERO loss
 * (verified by the migration test, see Migration45Test).
 */
val MIGRATION_4_5: Migration = Migration(4, 5) { connection: SQLiteConnection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `review_schedule` (
            `id` TEXT NOT NULL,
            `knowledgePointId` TEXT NOT NULL,
            `questionId` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `stage` INTEGER NOT NULL,
            `nextDueAt` INTEGER,
            `firstScheduledAt` INTEGER NOT NULL,
            `lastReviewedAt` INTEGER,
            `completedAt` INTEGER,
            `reviewCount` INTEGER NOT NULL,
            `lastReviewAnswerId` TEXT,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )

    // Indices mirror the @Index declarations on ReviewScheduleEntity.
    connection.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_review_schedule_kp_question` ON `review_schedule` (`knowledgePointId`, `questionId`)",
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `idx_review_schedule_status_due` ON `review_schedule` (`status`, `nextDueAt`)",
    )

    // Nullable column on the existing practice table; old rows default to NULL.
    connection.execSQL("ALTER TABLE `practice_session` ADD COLUMN `reviewScheduleId` TEXT")
}

/** Add only the user-owned mastery snapshot; all v5 rows remain untouched. */
val MIGRATION_5_6: Migration = Migration(5, 6) { connection: SQLiteConnection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `user_mastery` (
            `knowledgePointId` TEXT NOT NULL,
            `score` INTEGER NOT NULL,
            `readingScore` INTEGER NOT NULL,
            `assessmentScore` INTEGER NOT NULL,
            `retentionScore` INTEGER NOT NULL,
            `questionCountAtCalculation` INTEGER NOT NULL,
            `algorithmVersion` INTEGER NOT NULL,
            `contentVersionAtCalculation` TEXT,
            `lastEvidenceAt` INTEGER,
            `calculatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`knowledgePointId`)
        )
        """.trimIndent(),
    )
}

/**
 * Migration 6 -> 7 (P4-01 Chapter Test).
 *
 * Adds exactly THREE tables and their supporting indices:
 *  - `chapter_test_question`  — CONTENT-OWNED relation table: chapter ->
 *    question refs with orderIndex, FKs to chapter / question (CASCADE). A
 *    content replace cascades these rows away with their parents.
 *  - `chapter_test_attempt`   — USER-OWNED attempt history, NO content FK:
 *    full question snapshot JSON keeps results explainable after content
 *    updates / question deletion (P4-01 §10).
 *  - `chapter_test_answer`    — USER-OWNED per-question answers, NO content FK,
 *    UNIQUE(attemptId, questionId) as the DB-level double-submit guard.
 *
 * No DROP, no ALTER, no rebuild of any existing v1..v6 table: every old
 * content / learning / practice / review / mastery row survives untouched
 * (verified by Migration67Test and the updated v1->…->v7 chain test).
 */
val MIGRATION_6_7: Migration = Migration(6, 7) { connection: SQLiteConnection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `chapter_test_question` (
            `chapterId` TEXT NOT NULL,
            `questionId` TEXT NOT NULL,
            `orderIndex` INTEGER NOT NULL,
            PRIMARY KEY(`chapterId`, `questionId`),
            FOREIGN KEY(`chapterId`) REFERENCES `chapter`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`questionId`) REFERENCES `question`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `chapter_test_attempt` (
            `id` TEXT NOT NULL,
            `chapterId` TEXT NOT NULL,
            `chapterTitleSnapshot` TEXT NOT NULL,
            `contentVersion` TEXT NOT NULL,
            `questionIdsJson` TEXT NOT NULL,
            `questionSnapshotsJson` TEXT NOT NULL,
            `currentQuestionIndex` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `totalQuestions` INTEGER NOT NULL,
            `correctCount` INTEGER NOT NULL,
            `scorePercent` INTEGER,
            `passed` INTEGER,
            `startedAt` INTEGER NOT NULL,
            `completedAt` INTEGER,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `chapter_test_answer` (
            `id` TEXT NOT NULL,
            `attemptId` TEXT NOT NULL,
            `questionId` TEXT NOT NULL,
            `relatedKnowledgePointIdsJson` TEXT NOT NULL,
            `selectedOptionIdsJson` TEXT NOT NULL,
            `correctOptionIdsJson` TEXT NOT NULL,
            `isCorrect` INTEGER NOT NULL,
            `answeredAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )

    // Indices mirror the @Index declarations on the new entities.
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_chapter_test_question` ON `chapter_test_question` (`questionId`)")
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `idx_chapter_test_attempt_chapter_status` ON `chapter_test_attempt` (`chapterId`, `status`)",
    )
    connection.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_chapter_test_answer_attemptId_questionId` ON `chapter_test_answer` (`attemptId`, `questionId`)",
    )
    connection.execSQL("CREATE INDEX IF NOT EXISTS `idx_chapter_test_answer_attempt` ON `chapter_test_answer` (`attemptId`)")
}

/** Rebuild only the user-owned practice session table to allow course scope. */
val MIGRATION_7_8: Migration = Migration(7, 8) { connection: SQLiteConnection ->
    connection.execSQL(
        """
        CREATE TABLE `practice_session_new` (
            `id` TEXT NOT NULL,
            `mode` TEXT NOT NULL,
            `knowledgePointId` TEXT,
            `cardId` TEXT,
            `contentVersion` TEXT NOT NULL,
            `questionIdsJson` TEXT NOT NULL,
            `currentQuestionIndex` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `startedAt` INTEGER NOT NULL,
            `completedAt` INTEGER,
            `updatedAt` INTEGER NOT NULL,
            `reviewScheduleId` TEXT,
            `sessionKind` TEXT NOT NULL,
            `questionKnowledgePointIdsJson` TEXT NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        INSERT INTO `practice_session_new` (
            `id`, `mode`, `knowledgePointId`, `cardId`, `contentVersion`,
            `questionIdsJson`, `currentQuestionIndex`, `status`, `startedAt`,
            `completedAt`, `updatedAt`, `reviewScheduleId`, `sessionKind`,
            `questionKnowledgePointIdsJson`
        ) SELECT `id`, `mode`, `knowledgePointId`, `cardId`, `contentVersion`,
            `questionIdsJson`, `currentQuestionIndex`, `status`, `startedAt`,
            `completedAt`, `updatedAt`, `reviewScheduleId`,
            CASE WHEN `mode` = 'REVIEW' THEN 'REVIEW' ELSE 'KNOWLEDGE_POINT' END,
            '[]'
        FROM `practice_session`
        """.trimIndent(),
    )
    connection.execSQL("DROP TABLE `practice_session`")
    connection.execSQL("ALTER TABLE `practice_session_new` RENAME TO `practice_session`")
    connection.execSQL("CREATE INDEX `idx_practice_session_kp` ON `practice_session` (`knowledgePointId`)")
}

/**
 * Migration 8 -> 9 (P5-02B Learning Tools).
 *
 * Adds exactly THREE USER-owned tables and their supporting indices:
 *  - `user_knowledge_favorite` — one row per favorited knowledge point
 *    (stable KP id + title / section / chapter snapshots + contentVersion).
 *  - `user_block_note`        — one row per noted content block (stable
 *    blockId / knowledgePointId / cardId + title / readable block-text
 *    snapshots + user noteText + contentVersion).
 *  - `user_block_highlight`   — one row per highlighted content block (same
 *    anchor + snapshot contract as the note table).
 *
 * COMPLETELY ADDITIVE: the only statements are CREATE TABLE / CREATE INDEX.
 * No DROP, no ALTER, no DELETE, no UPDATE of any existing v1..v8 table — every
 * existing content / learning / practice / review / mastery / chapter-test row
 * survives untouched (verified by Migration89Test and the updated
 * v1 -> … -> v9 chain test).
 *
 * USER-OWNED HARD GATE (P5-02 §6): none of the three tables declares a
 * ForeignKey to any content table (`content_package`, `course`, `chapter`,
 * `section`, `knowledge_point`, `learning_card`, `content_block`), and none
 * carries `ON DELETE CASCADE`. A course content replace / contentVersion update
 * can therefore never cascade-delete user favorites / notes / highlights.
 *
 * The SQL schema below matches the @Entity definitions in
 * [LearningToolsEntities] column-for-column (name, type, nullability, PK,
 * indices).
 */
val MIGRATION_8_9: Migration = Migration(8, 9) { connection: SQLiteConnection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `user_knowledge_favorite` (
            `knowledgePointId` TEXT NOT NULL,
            `knowledgePointTitleSnapshot` TEXT NOT NULL,
            `sectionTitleSnapshot` TEXT,
            `chapterTitleSnapshot` TEXT,
            `contentVersion` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`knowledgePointId`)
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `user_block_note` (
            `blockId` TEXT NOT NULL,
            `knowledgePointId` TEXT NOT NULL,
            `cardId` TEXT NOT NULL,
            `knowledgePointTitleSnapshot` TEXT NOT NULL,
            `cardTitleSnapshot` TEXT NOT NULL,
            `blockTypeSnapshot` TEXT NOT NULL,
            `blockTextSnapshot` TEXT NOT NULL,
            `noteText` TEXT NOT NULL,
            `contentVersion` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`blockId`)
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `user_block_highlight` (
            `blockId` TEXT NOT NULL,
            `knowledgePointId` TEXT NOT NULL,
            `cardId` TEXT NOT NULL,
            `knowledgePointTitleSnapshot` TEXT NOT NULL,
            `cardTitleSnapshot` TEXT NOT NULL,
            `blockTypeSnapshot` TEXT NOT NULL,
            `blockTextSnapshot` TEXT NOT NULL,
            `contentVersion` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`blockId`)
        )
        """.trimIndent(),
    )

    // Indices mirror the @Index declarations on the three new entities. There
    // are no FK columns, hence no FK indices.
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `idx_user_knowledge_favorite_updated_at` ON `user_knowledge_favorite` (`updatedAt`)",
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `idx_user_block_note_kp` ON `user_block_note` (`knowledgePointId`)",
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `idx_user_block_note_card` ON `user_block_note` (`cardId`)",
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `idx_user_block_note_updated_at` ON `user_block_note` (`updatedAt`)",
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `idx_user_block_highlight_kp` ON `user_block_highlight` (`knowledgePointId`)",
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `idx_user_block_highlight_card` ON `user_block_highlight` (`cardId`)",
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `idx_user_block_highlight_updated_at` ON `user_block_highlight` (`updatedAt`)",
    )
}


/**
 * Migration 10 -> 11 (AG-BEG-02, Content Package V1.2): adds the optional
 * per-option misconception explanation to `question_option`. Nullable column,
 * no default - existing rows read as null and legacy packages keep importing.
 */
val MIGRATION_10_11: Migration = Migration(10, 11) { connection: SQLiteConnection ->
    connection.execSQL("ALTER TABLE `question_option` ADD COLUMN `misconception` TEXT")
}
