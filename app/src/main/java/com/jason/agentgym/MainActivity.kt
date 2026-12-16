package com.jason.agentgym

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jason.agentgym.core.navigation.AgentGymRoot
import com.jason.agentgym.core.ui.theme.AgentGymTheme
import com.jason.agentgym.core.ui.theme.ThemeViewModel
import com.jason.agentgym.core.datastore.ThemeMode
import dagger.hilt.android.AndroidEntryPoint

/**
 * MainActivity only hosts the Compose root.
 *
 * Layer chain (see docs/architecture.md):
 *   AgentGymApp -> MainActivity -> AgentGymRoot -> AppScaffold -> Navigation -> Feature Screen
 *
 * All business logic lives outside this class; the theme mode is driven by
 * [ThemeViewModel] (which owns DataStore access), never by the Activity directly.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeViewModel: ThemeViewModel = hiltViewModel()
            val themeMode by themeViewModel.themeMode.collectAsStateWithLifecycle()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            SideEffect {
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            AgentGymTheme(themeMode = themeMode) {
                AgentGymRoot()
            }
        }
    }
}
