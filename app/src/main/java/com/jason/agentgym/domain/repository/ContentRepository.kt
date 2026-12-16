package com.jason.agentgym.domain.repository

import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.domain.model.ChapterOutline
import com.jason.agentgym.domain.model.CourseSummary
import com.jason.agentgym.domain.model.KnowledgePointDetail
import kotlinx.coroutines.flow.Flow

/**
 * Course-content repository (P1-02 / P1-03). Only the APIs actually used are
 * declared: bundled import bootstrap, Learn outline observation and the reader
 * detail assembly. All data flows from Room3; the UI never reads the bundled
 * JSON directly and never parses itemsJson / headersJson / rowsJson itself —
 * that decoding happens here.
 */
interface ContentRepository {

    /**
     * Reads the bundled sample pack from assets and imports it into Room3.
     * Idempotent: an already-imported package returns [ContentImportResult.AlreadyCurrent].
     */
    suspend fun ensureBundledContent(): ContentImportResult

    /** Observable course summary, null when the course is not imported. */
    fun observeCourse(courseId: String): Flow<CourseSummary?>

    /** Observable chapter outline tree (sections + knowledge points), ordered. */
    fun observeChapters(courseId: String): Flow<List<ChapterOutline>>

    /**
     * Observable full reader detail for one knowledge point: knowledge point
     * meta + cards (ordered) + parsed blocks + source refs. Null when the
     * knowledge point does not exist in the current content.
     */
    fun observeKnowledgePointDetail(knowledgePointId: String): Flow<KnowledgePointDetail?>

    /** Current contentVersion of the package owning the knowledge point. */
    suspend fun currentContentVersion(knowledgePointId: String): String?

    /** Observable knowledge-point title (practice explanation 相关知识点). */
    fun observeKnowledgePointTitle(knowledgePointId: String): Flow<String?>
}
