package com.jason.agentgym

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose UI smoke test: MainActivity renders without crashing and the
 * navigation shell (bottom bar) is present.
 */
@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun activityRendersWithoutCrash() {
        composeRule.onRoot().assertExists()
        composeRule.onNodeWithText("AgentGym").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_home").assertIsDisplayed()
    }
}
