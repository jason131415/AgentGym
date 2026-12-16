package com.jason.agentgym.domain.model

/**
 * AG-UI-02: single source of truth for the facts the About page states about
 * the bundled beginner course.
 *
 * The numbers mirror the shipped assets (`content/hello-agents/beginner-full-v1.0.json`,
 * `content/beginner/learning-path.json`, `content/beginner/beginner-terms.json`).
 * They live in one place instead of being typed into the Composable, and the
 * instrumented `BundledCourseFactsTest` parses those assets and fails as soon as
 * the bundle and this model disagree.
 */
data class BundledCourseFacts(
    val chapters: Int,
    val sections: Int,
    val knowledgePoints: Int,
    val questions: Int,
    val learningPathStations: Int,
    val terms: Int,
) {
    companion object {
        /** Values for the course bundle shipped with this build. */
        val Bundled = BundledCourseFacts(
            chapters = 16,
            sections = 78,
            knowledgePoints = 176,
            questions = 352,
            learningPathStations = 14,
            terms = 322,
        )
    }
}
