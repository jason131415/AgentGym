package com.jason.agentgym.core.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.jason.agentgym.core.ui.components.AgentGymBottomBar
import com.jason.agentgym.feature.chaptertest.ChapterTestIntroScreen
import com.jason.agentgym.feature.glossary.GlossaryScreen
import com.jason.agentgym.feature.chaptertest.ChapterTestResultScreen
import com.jason.agentgym.feature.chaptertest.ChapterTestSessionScreen
import com.jason.agentgym.feature.home.HomeScreen
import com.jason.agentgym.feature.knowledgemap.KnowledgeMapScreen
import com.jason.agentgym.feature.learn.LearnScreen
import com.jason.agentgym.feature.learningtools.FavoritesScreen
import com.jason.agentgym.feature.learningtools.HighlightsScreen
import com.jason.agentgym.feature.learningtools.LearningToolsScreen
import com.jason.agentgym.feature.learningtools.NotesScreen
import com.jason.agentgym.feature.practice.PracticeScreen
import com.jason.agentgym.feature.practice.PracticeSessionScreen
import com.jason.agentgym.feature.profile.AboutScreen
import com.jason.agentgym.feature.profile.ProfileScreen
import com.jason.agentgym.feature.reader.KnowledgePointReaderScreen
import com.jason.agentgym.feature.review.ReviewScreen
import com.jason.agentgym.feature.search.SearchScreen
import com.jason.agentgym.feature.wronghistory.WrongAnswerHistoryScreen

/**
 * Top-level Compose root: owns the Navigation3 back stack, the app Scaffold and the
 * bottom tab bar, and maps route keys to feature screens.
 *
 * Navigation behavior (P1-01 contract):
 *  - App starts on [HomeRoute].
 *  - Tapping the current tab is a no-op (no duplicate push).
 *  - Tapping another tab resets the stack to that tab's root.
 *  - [KnowledgeMapRoute] / [KnowledgePointReaderRoute] are pushed on top of
 *    [LearnRoute]; system back / onBack pops them.
 *
 * Immersive second-level pages (P1-03 reader + P1-04 practice session): the
 * 5-tab bottom bar is hidden while one is on top, and restored as soon as Back
 * pops it (returning to [LearnRoute] / [PracticeRoute]). AG-UI-02 extends the
 * same rule to [AboutRoute]: the About page is reached from Profile and keeps
 * only its top back action.
 */
@Composable
fun AgentGymRoot() {
    val navBackStack: NavBackStack<NavKey> = rememberNavBackStack(HomeRoute)
    var retakeRequested by rememberSaveable { mutableStateOf(false) }

    // A second-level page keeps its parent tab highlighted. A practice session
    // (CHECKPOINT or REVIEW) highlights the tab that pushed it: Review sessions
    // keep the Review tab lit, tab-launched checkpoint sessions light Practice,
    // reader-launched ones light Learn (P2-01 §68).
    val currentRoute = navBackStack.lastOrNull()
    val isImmersivePage =
        currentRoute is KnowledgePointReaderRoute ||
            currentRoute is PracticeSessionRoute ||
            currentRoute is ChapterTestIntroRoute ||
            currentRoute is ChapterTestSessionRoute ||
            currentRoute is ChapterTestResultRoute ||
            // AG-UI-02: About is a read-only second-level page; it keeps the top
            // back action and drops the 5-tab bar so it does not read as a tab.
            currentRoute is AboutRoute
    val selectedTabRoute: NavKey? = when (currentRoute) {
        KnowledgeMapRoute, is KnowledgePointReaderRoute -> LearnRoute
        AboutRoute -> ProfileRoute
        WrongAnswerHistoryRoute -> PracticeRoute
        // Learning Tools second-level pages keep Profile highlighted (P5-02D §5).
        LearningToolsRoute, FavoritesRoute, NotesRoute, HighlightsRoute -> ProfileRoute
        SearchRoute -> if (navBackStack.getOrNull(navBackStack.size - 2) == LearningToolsRoute)
            ProfileRoute else LearnRoute
        // Chapter test second-level pages highlight the tab that pushed them:
        // Learn card -> Learn, Practice tab -> Practice.
        is ChapterTestIntroRoute, is ChapterTestSessionRoute, is ChapterTestResultRoute -> {
            val parent = navBackStack.getOrNull(navBackStack.size - 2)
            when (parent) {
                PracticeRoute -> PracticeRoute
                else -> LearnRoute
            }
        }
        is PracticeSessionRoute -> {
            val parent = navBackStack.getOrNull(navBackStack.size - 2)
            when (parent) {
                ReviewRoute -> ReviewRoute
                PracticeRoute -> PracticeRoute
                else -> LearnRoute
            }
        }
        else -> currentRoute
    }

    Scaffold(
        bottomBar = {
            // The reader and the practice session are immersive second-level
            // pages: hide the 5-tab bottom bar while one is on top.
            if (!isImmersivePage) {
                AgentGymBottomBar(
                    selectedRoute = selectedTabRoute,
                    onTabSelected = { route ->
                        val current = navBackStack.lastOrNull()
                        if (current != route) {
                            // Reset the stack to the selected tab root.
                            navBackStack.clear()
                            navBackStack.add(route)
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        NavDisplay(
            backStack = navBackStack,
            modifier = Modifier.padding(innerPadding),
            onBack = {
                if (navBackStack.size > 1) {
                    // removeLast() requires API 35; removeAt(lastIndex) is fine on 24+.
                    navBackStack.removeAt(navBackStack.lastIndex)
                }
            },
        ) { key ->
            NavEntry(key) {
                when (key) {
                    HomeRoute -> HomeScreen(
                        onOpenKnowledgePoint = { knowledgePointId ->
                            navBackStack.clear()
                            navBackStack += LearnRoute
                            navBackStack += KnowledgePointReaderRoute(knowledgePointId)
                        },
                        onOpenReview = {
                            navBackStack.clear()
                            navBackStack += ReviewRoute
                        },
                        onOpenPractice = {
                            navBackStack.clear()
                            navBackStack += PracticeRoute
                        },
                    )
                    LearnRoute -> LearnScreen(
                        onOpenSearch = { navBackStack += SearchRoute },
                        onOpenKnowledgeMap = { navBackStack += KnowledgeMapRoute },
                        onOpenKnowledgePoint = { knowledgePointId ->
                            navBackStack += KnowledgePointReaderRoute(knowledgePointId)
                        },
                        onOpenChapterTest = { chapterId ->
                            navBackStack += ChapterTestIntroRoute(chapterId)
                        },
                        onOpenGlossary = { navBackStack += GlossaryRoute },
                    )
                    GlossaryRoute -> GlossaryScreen(
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                    )
                    KnowledgeMapRoute -> KnowledgeMapScreen(
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onOpenKnowledgePoint = { knowledgePointId ->
                            navBackStack += KnowledgePointReaderRoute(knowledgePointId)
                        },
                    )
                    is KnowledgePointReaderRoute -> KnowledgePointReaderScreen(
                        knowledgePointId = key.knowledgePointId,
                        anchorBlockId = key.anchorBlockId,
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onOpenGlossary = { navBackStack += GlossaryRoute },
                        onStartPractice = { sessionId ->
                            navBackStack += PracticeSessionRoute(sessionId)
                        },
                    )
                    PracticeRoute -> PracticeScreen(
                        onStartPractice = { sessionId ->
                            navBackStack += PracticeSessionRoute(sessionId)
                        },
                        onOpenChapterTest = { chapterId ->
                            navBackStack += ChapterTestIntroRoute(chapterId)
                        },
                        onOpenWrongHistory = { navBackStack += WrongAnswerHistoryRoute },
                    )
                    WrongAnswerHistoryRoute -> WrongAnswerHistoryScreen(
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onStartPractice = { sessionId -> navBackStack += PracticeSessionRoute(sessionId) },
                    )
                    is PracticeSessionRoute -> PracticeSessionScreen(
                        sessionId = key.sessionId,
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onRelearn = { knowledgePointId ->
                            // Relearn pushes the Reader ON TOP of the practice
                            // session; Back pops it and restores the exact
                            // explanation context.
                            navBackStack += KnowledgePointReaderRoute(knowledgePointId)
                        },
                    )
                    ReviewRoute -> ReviewScreen(
                        onStartReview = { sessionId ->
                            // Review sessions reuse PracticeSessionRoute — the
                            // same question UI, immersive (BottomBar hidden);
                            // Back pops to the Review tab.
                            navBackStack += PracticeSessionRoute(sessionId)
                        },
                    )
                    is ChapterTestIntroRoute -> ChapterTestIntroScreen(
                        chapterId = key.chapterId,
                        autoStart = retakeRequested,
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onStart = { attemptId ->
                            retakeRequested = false
                            navBackStack += ChapterTestSessionRoute(attemptId)
                        },
                    )
                    is ChapterTestSessionRoute -> ChapterTestSessionScreen(
                        attemptId = key.attemptId,
                        onBack = {
                            // Back from an IN_PROGRESS session returns to the
                            // Intro; the attempt stays IN_PROGRESS (resumable).
                            navBackStack.removeAt(navBackStack.lastIndex)
                        },
                        // REPLACE semantics (§22): the completed Session is
                        // removed from the stack, so Result Back can never land
                        // on a completed Session.
                        onCompleted = { attemptId ->
                            navBackStack.removeAt(navBackStack.lastIndex)
                            navBackStack += ChapterTestResultRoute(attemptId)
                        },
                        onRelearn = { knowledgePointId ->
                            navBackStack += KnowledgePointReaderRoute(knowledgePointId)
                        },
                    )
                    is ChapterTestResultRoute -> ChapterTestResultScreen(
                        attemptId = key.attemptId,
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onRetake = {
                            // Pop Result synchronously; Intro starts a fresh
                            // attempt through the normal start path. Each
                            // navigation step changes the stack once.
                            retakeRequested = true
                            navBackStack.removeAt(navBackStack.lastIndex)
                        },
                        onRelearn = { knowledgePointId ->
                            // Relearn pushes the Reader on top; Back pops it and
                            // returns to THIS Result.
                            navBackStack += KnowledgePointReaderRoute(knowledgePointId)
                        },
                    )
                    ProfileRoute -> ProfileScreen(
                        onOpenAbout = { navBackStack += AboutRoute },
                        onOpenLearningTools = { navBackStack += LearningToolsRoute },
                    )
                    LearningToolsRoute -> LearningToolsScreen(
                        onOpenSearch = { navBackStack += SearchRoute },
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onOpenFavorites = { navBackStack += FavoritesRoute },
                        onOpenNotes = { navBackStack += NotesRoute },
                        onOpenHighlights = { navBackStack += HighlightsRoute },
                    )
                    FavoritesRoute -> FavoritesScreen(
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onOpenKnowledgePoint = { knowledgePointId ->
                            navBackStack += KnowledgePointReaderRoute(knowledgePointId)
                        },
                    )
                    NotesRoute -> NotesScreen(
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onOpenKnowledgePoint = { knowledgePointId, blockId ->
                            navBackStack += KnowledgePointReaderRoute(knowledgePointId, blockId)
                        },
                    )
                    HighlightsRoute -> HighlightsScreen(
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onOpenKnowledgePoint = { knowledgePointId, blockId ->
                            navBackStack += KnowledgePointReaderRoute(knowledgePointId, blockId)
                        },
                    )
                    SearchRoute -> SearchScreen(
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                        onOpenResult = { result ->
                            if (result.isCurrentAnchorAvailable) {
                                navBackStack += KnowledgePointReaderRoute(result.knowledgePointId, result.anchorBlockId)
                            }
                        },
                    )
                    AboutRoute -> AboutScreen(
                        onBack = { navBackStack.removeAt(navBackStack.lastIndex) },
                    )
                    else -> error("Unregistered route key: $key")
                }
            }
        }
    }
}
