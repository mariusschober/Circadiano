package com.circadiano.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import org.junit.Before
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class TodayScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun dismissOptionalCheckIn() {
        compose.waitForIdle()
        if (compose.onAllNodesWithText("Skip for today").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Skip for today").performScrollTo().performClick()
        }
    }

    private fun today(label: String) {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
        compose.onNodeWithText(label).assertIsDisplayed()
    }

    private fun openTodayItem(label: String) {
        today(label)
        compose.onNodeWithText(label).performClick()
    }

    @Test
    fun todayShowsTheCoreDayCompassWithoutInput() {
        listOf("NOW", "TODAY", "Eating", "Focus", "Workout", "Light & environment details", "Add signal")
            .forEach(::today)
    }

    @Test
    fun coastOpensBeforeAnyMarineResponse() {
        openTodayItem("Settings")
        compose.onNodeWithText("Open-Meteo").performScrollTo().performClick()
        androidx.test.espresso.Espresso.pressBack()
        openTodayItem("Check nearby sea conditions")
        compose.onNodeWithText("Coast").assertIsDisplayed()
    }

    @Test
    fun optionalSignalSheetCanLogAFirstMeal() {
        openTodayItem("Add signal")
        compose.onNodeWithText("Add a signal").assertIsDisplayed()
        compose.onNodeWithText("First meal").performScrollTo()
        compose.onAllNodesWithText("Now")[0].performScrollTo().performClick()
        compose.onNodeWithText("Done · update Next").performScrollTo().performClick()
        today("Eating")
    }

    @Test
    fun eatingWindowOpensProtocolAndSeparateTimerTabs() {
        openTodayItem("EATING WINDOW")
        compose.onNodeWithText("Choose a protocol").assertIsDisplayed()
        compose.onNodeWithText("16:8").performClick()
        compose.onNodeWithText("Fasting timer").performClick()
        compose.onNodeWithText("Start fasting timer").assertIsDisplayed()
    }

    @Test
    fun locationCanBeRefinedWithoutBlockingTheDayCompass() {
        openTodayItem("Settings")
        compose.onNodeWithText("Location").performScrollTo().performClick()
        compose.onNodeWithText("Or search for a place").assertIsDisplayed()
        compose.onNodeWithText("Use approximate device location").assertIsDisplayed()
    }

    @Test
    fun reminderEditorIncludesSolarCustomAndAlertControls() {
        openTodayItem("Settings")
        compose.onNodeWithText("Reminders").performScrollTo().performClick()
        compose.onNodeWithText("Add reminder").performScrollTo().performClick()
        compose.onNodeWithText("Sunrise").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Custom").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Sound").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Vibration").performScrollTo().assertIsDisplayed()
    }
}
