package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.example.ui.ArrowPuzzleApp
import com.example.ui.Routes
import com.example.viewmodel.ArrowPuzzleViewModel
import kotlinx.coroutines.cancel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ArrowPuzzleUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fullAppNavigationScreensAndGameplayRenderWithoutCrashing() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ArrowPuzzleViewModel(app)
        try {
            composeRule.setContent {
                ArrowPuzzleApp(
                    viewModel = viewModel,
                    startDestination = Routes.ROUTE_HOME
                )
            }
            composeRule.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()

            // Home Screen renders logo, play button, daily challenge card, levels button
            composeRule.onNodeWithTag("home_app_logo").assertIsDisplayed()
            composeRule.onNodeWithTag("home_play_button").assertIsDisplayed()
            composeRule.onNodeWithTag("home_daily_button").performScrollTo().assertIsDisplayed()

            // Open Level Select Screen & inspect progress card + tiers + endless levels
            composeRule.onNodeWithTag("home_levels_button").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("level_progress_overview_card").assertIsDisplayed()
            composeRule.onNodeWithTag("level_tier_chips_row")
                .performScrollToNode(hasTestTag("tier_chip_advanced_extreme"))
            composeRule.onNodeWithTag("tier_chip_advanced_extreme").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("level_tile_1001").assertIsDisplayed()

            // Return Home and start Play (Level 1)
            composeRule.onNodeWithTag("levels_back_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_play_button").performScrollTo().performClick()
            composeRule.waitForIdle()

            val deadline = System.currentTimeMillis() + 8_000L
            while (viewModel.gameplayState.value.isGeneratingLevel && System.currentTimeMillis() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(15L)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("puzzle_board").assertIsDisplayed()
            composeRule.onNodeWithTag("gameplay_hint_modes_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("hint_mode_basic_button").assertIsDisplayed()
            composeRule.onNodeWithTag("hint_mode_advanced_button").assertIsDisplayed()
            composeRule.onNodeWithTag("hint_mode_solution_button").performClick()
            composeRule.waitForIdle()

            // Solve every arrow in order -> triggers Level Complete screen -> Next Level (Level 2)
            val seq = viewModel.gameplayState.value.level.solutionSequence
            for (arrowId in seq) {
                viewModel.onArrowTapped(arrowId)
            }
            val completeDeadline = System.currentTimeMillis() + 8_000L
            while (viewModel.lastCompletion.value == null && System.currentTimeMillis() < completeDeadline) {
                shadowOf(Looper.getMainLooper()).idleFor(100L, java.util.concurrent.TimeUnit.MILLISECONDS)
                Thread.sleep(15L)
            }
            org.junit.Assert.assertNotNull("lastCompletion should be populated after clearing all arrows", viewModel.lastCompletion.value)
            // Let LaunchedEffect collect OpenLevelComplete and schedule the 2.5s interstitial timeout
            composeRule.waitForIdle()
            shadowOf(Looper.getMainLooper()).idleFor(3000L, java.util.concurrent.TimeUnit.MILLISECONDS)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("level_complete_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("complete_next_level_button").performScrollTo().performClick()
            composeRule.waitForIdle()

            val nextDeadline = System.currentTimeMillis() + 8_000L
            while ((viewModel.gameplayState.value.isGeneratingLevel || viewModel.gameplayState.value.level.levelNumber != 2) &&
                System.currentTimeMillis() < nextDeadline
            ) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(15L)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("puzzle_board").assertIsDisplayed()

            // Navigate to Daily Challenge screen via back -> home -> daily
            composeRule.onNodeWithTag("gameplay_back_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_daily_button").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("daily_challenge_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("daily_back_button").performClick()
            composeRule.waitForIdle()

            // Open Themes, Rewards, Settings, and Privacy Policy screens
            composeRule.onNodeWithTag("home_themes_button").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("theme_selection_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("themes_back_button").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("home_rewards_button").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reward_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("rewards_back_button").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("home_settings_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("settings_privacy_button").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_screen").assertDoesNotExist()
        } finally {
            viewModel.viewModelScope.cancel()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
