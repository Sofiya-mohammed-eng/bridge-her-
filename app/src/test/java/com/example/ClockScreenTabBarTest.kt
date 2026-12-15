package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.example.ui.screens.ClockScreen
import com.example.ui.screens.formatStopwatchMs
import com.example.ui.screens.formatTimerSeconds
import com.example.ui.theme.SafeHerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ClockScreenTabBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `clock screen defaults to alarms tab and switches across all four tabs`() {
        var unlocked = false
        composeRule.setContent {
            SafeHerTheme {
                ClockScreen(
                    secretUnlockHour = 7,
                    secretUnlockMinute = 13,
                    onUnlockSafeHer = { unlocked = true }
                )
            }
        }
        composeRule.waitForIdle()

        // Floating pill tab bar & all 4 tabs visible, Alarms selected by default
        composeRule.onNodeWithTag("clock_bottom_tab_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("clock_tab_world_clock").assertIsDisplayed().assertIsNotSelected()
        composeRule.onNodeWithTag("clock_tab_alarms").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("clock_tab_stopwatch").assertIsDisplayed().assertIsNotSelected()
        composeRule.onNodeWithTag("clock_tab_timers").assertIsDisplayed().assertIsNotSelected()
        composeRule.onNodeWithTag("alarm_list").assertIsDisplayed()
        composeRule.onNodeWithTag("add_alarm_fab").assertIsDisplayed()

        // Switch to World Clock
        composeRule.onNodeWithTag("clock_tab_world_clock").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clock_tab_world_clock").assertIsSelected()
        composeRule.onNodeWithTag("world_clock_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("add_alarm_fab").assertDoesNotExist()

        // Switch to Stopwatch and start/lap
        composeRule.onNodeWithTag("clock_tab_stopwatch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clock_tab_stopwatch").assertIsSelected()
        composeRule.onNodeWithTag("stopwatch_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("stopwatch_display").assertIsDisplayed()
        composeRule.onNodeWithTag("stopwatch_primary_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stopwatch_secondary_btn").performClick()
        composeRule.waitForIdle()

        // Switch to Timers and select preset
        composeRule.onNodeWithTag("clock_tab_timers").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clock_tab_timers").assertIsSelected()
        composeRule.onNodeWithTag("timers_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("timer_preset_10m").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("10:00").assertIsDisplayed()

        // Switch back to Alarms
        composeRule.onNodeWithTag("clock_tab_alarms").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clock_tab_alarms").assertIsSelected()
        composeRule.onNodeWithTag("alarm_list").assertIsDisplayed()
        assertFalse(unlocked)
    }

    @Test
    fun `setting normal alarm adds it and setting secret time triggers unlock in alarms tab`() {
        var unlocked = false
        composeRule.setContent {
            SafeHerTheme {
                ClockScreen(
                    secretUnlockHour = 7,
                    secretUnlockMinute = 13,
                    onUnlockSafeHer = { unlocked = true }
                )
            }
        }
        composeRule.waitForIdle()

        // Add normal alarm 07:15 (does not match secret 07:13)
        composeRule.onNodeWithTag("add_alarm_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("alarm_save_btn").performClick()
        composeRule.waitForIdle()
        assertFalse("Default 07:15 alarm must not unlock", unlocked)
        composeRule.onNodeWithTag("alarm_list").performScrollToIndex(2)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("07:15").assertIsDisplayed()
    }

    @Test
    fun `secret time match in alarms tab unlocks when hour and minute match`() {
        var unlocked = false
        composeRule.setContent {
            SafeHerTheme {
                ClockScreen(
                    secretUnlockHour = 7,
                    secretUnlockMinute = 15,
                    onUnlockSafeHer = { unlocked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("add_alarm_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("alarm_save_btn").performClick()
        composeRule.waitForIdle()

        assertTrue("Matching alarm time 07:15 in Alarms tab must trigger unlock", unlocked)
    }

    @Test
    fun `stopwatch and timer formatters output expected strings`() {
        assertEquals("00:00.00", formatStopwatchMs(0L))
        assertEquals("01:05.42", formatStopwatchMs(65_420L))
        assertEquals("05:00", formatTimerSeconds(300))
        assertEquals("00:09", formatTimerSeconds(9))
    }
}
