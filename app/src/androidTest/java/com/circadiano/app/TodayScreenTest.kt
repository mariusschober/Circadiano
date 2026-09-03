package com.circadiano.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class TodayScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun todayShowsTheCoreDayCompassWithoutInput() {
        compose.onNodeWithText("NOW").assertIsDisplayed()
        compose.onNodeWithText("TODAY").assertIsDisplayed()
        compose.onNodeWithText("Light & environment details").assertIsDisplayed()
        compose.onNodeWithText("Eating").assertIsDisplayed()
        compose.onNodeWithText("Focus").assertIsDisplayed()
        compose.onNodeWithText("Workout").assertIsDisplayed()
        compose.onNodeWithText("Add signal").assertIsDisplayed()
    }

    @Test
    fun optionalSignalSheetCanLogAFirstMeal() {
        // Dismiss morning check-in if shown
        runCatching { compose.onNodeWithText("Skip for today").performClick() }
        compose.onNodeWithText("Add signal").performClick()
        compose.onNodeWithText("Add a signal").assertIsDisplayed()
        compose.onNodeWithText("Now").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Eating").assertIsDisplayed()
    }

    @Test
    fun eatingWindowOpensProtocolAndSeparateTimerTabs() {
        compose.onNodeWithText("Eating").performClick()
        compose.onNodeWithText("Choose a protocol").assertIsDisplayed()
        compose.onNodeWithText("16:8").performClick()
        compose.onNodeWithText("Fasting timer").performClick()
        compose.onNodeWithText("Start fasting timer").assertIsDisplayed()
    }

    @Test
    fun locationCanBeRefinedWithoutBlockingTheDayCompass() {
        compose.onNodeWithContentDescription("Settings and more").performClick()
        compose.onNodeWithText("Location").performClick()
        compose.onNodeWithText("Or search for a place").assertIsDisplayed()
        compose.onNodeWithText("Use approximate device location").assertIsDisplayed()
    }

    @Test
    fun reminderEditorIncludesSolarCustomAndAlertControls() {
        compose.onNodeWithContentDescription("Settings and more").performClick()
        compose.onNodeWithText("Reminders & alarms").performClick()
        compose.onNodeWithText("Add reminder").performClick()
        compose.onNodeWithText("Sunrise").assertIsDisplayed()
        compose.onNodeWithText("Custom").assertIsDisplayed()
        compose.onNodeWithText("Sound").assertIsDisplayed()
        compose.onNodeWithText("Vibration").assertIsDisplayed()
    }
}
