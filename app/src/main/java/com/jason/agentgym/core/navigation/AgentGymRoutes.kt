package com.jason.agentgym.core.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Navigation3 type-safe route keys.
 *
 * P1-01 has exactly six destinations:
 *  - five top-level tabs: home / learn / practice / review / profile
 *  - one second-level page: knowledge-map (child of learn, NOT a tab)
 *
 * Routes must be @Serializable and implement [NavKey] so the back stack can be
 * saved/restored by Navigation3 (androidx.navigation3:runtime).
 */
@Serializable
data object HomeRoute : NavKey

@Serializable
data object LearnRoute : NavKey

@Serializable
data object PracticeRoute : NavKey

@Serializable
data object WrongAnswerHistoryRoute : NavKey

@Serializable
data object ReviewRoute : NavKey

@Serializable
data object ProfileRoute : NavKey

/**
 * About page (P3-02): pushed on top of [ProfileRoute]; shows beta version,
 * local-data privacy and content attribution. Not a tab; Back pops to Profile.
 */
@Serializable
data object AboutRoute : NavKey

@Serializable
data object KnowledgeMapRoute : NavKey

/**
 * Learning Tools second-level pages (P5-02D): reached from Profile, they push
 * on top of [ProfileRoute] and Back pops to it. They are NOT tabs and are NOT
 * immersive: the 5-tab bottom bar stays visible with Profile highlighted.
 *  - LearningTools: overview with three entries (favorites / notes / highlights).
 *  - Favorites / Notes / Highlights: list pages; current anchors open the
 *    KnowledgePointReaderRoute on top, historical anchors never navigate.
 */
@Serializable
data object LearningToolsRoute : NavKey

@Serializable
data object FavoritesRoute : NavKey

@Serializable
data object NotesRoute : NavKey

@Serializable
data object HighlightsRoute : NavKey

@Serializable
data object SearchRoute : NavKey

/**
 * 术语查阅 (AG-BEG-02): second-level page reached from the Learn header and
 * every knowledge point reader; Back pops to wherever it was opened from.
 */
@Serializable
data object GlossaryRoute : NavKey

/**
 * Knowledge point reader (P1-03): pushed on top of [LearnRoute], carries the
 * stable knowledgePointId. Not a tab; system back pops it back to Learn.
 */
@Serializable
data class KnowledgePointReaderRoute(
    val knowledgePointId: String,
    val anchorBlockId: String? = null,
) : NavKey

/**
 * Practice session (P1-04): immersive one-question-per-screen page, carries the
 * stable practice session id. Pushed on top of Learn (from the Reader) or the
 * Practice tab. Reader "重新学习" is pushed ON TOP of this route; Back pops it
 * and the original explanation context is restored.
 */
@Serializable
data class PracticeSessionRoute(val sessionId: String) : NavKey

/**
 * Chapter Test flow (P4-01 §22). Intro is pushed from the Learn chapter card
 * or the Practice tab; Session and Result are immersive (bottom bar hidden).
 * Stack semantics: Intro -> Session (push); Session -> Result (REPLACE, so
 * Result Back never returns to a completed Session); Result Back -> Intro;
 * Result 重新学习 pushes the Reader on top and Back returns to this Result.
 */
@Serializable
data class ChapterTestIntroRoute(val chapterId: String) : NavKey

@Serializable
data class ChapterTestSessionRoute(val attemptId: String) : NavKey

@Serializable
data class ChapterTestResultRoute(val attemptId: String) : NavKey

/** The five fixed bottom-tab destinations, in display order. */
val TopLevelRoutes: List<NavKey> =
    listOf(HomeRoute, LearnRoute, PracticeRoute, ReviewRoute, ProfileRoute)
