package com.example

import android.content.Context
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.security.CrashGuardHandler
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UiSmokeRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private var previousUncaughtHandler: Thread.UncaughtExceptionHandler? = null
    private var caughtException: Throwable? = null

    @Before
    fun installFailureCatcher() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CrashGuardHandler.clearPendingCrash(context)
        caughtException = null
        previousUncaughtHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            if (caughtException == null) {
                caughtException = throwable
            }
        }
    }

    @After
    fun restoreHandlerAndAssertNoUncaughtExceptions() {
        Thread.setDefaultUncaughtExceptionHandler(previousUncaughtHandler)
        val context = ApplicationProvider.getApplicationContext<Context>()
        CrashGuardHandler.clearPendingCrash(context)
        caughtException?.let { throw AssertionError("Uncaught exception during UI smoke test", it) }
    }

    private fun idleAll() {
        ShadowLooper.idleMainLooper()
        composeRule.waitForIdle()
        caughtException?.let { throw AssertionError("Uncaught exception during UI smoke test", it) }
    }

    private fun scrollCurrentScreenLists() {
        idleAll()
        val indexScrollables: SemanticsNodeInteractionCollection = composeRule.onAllNodes(hasScrollToIndexAction())
        val lazyCount = indexScrollables.fetchSemanticsNodes().size
        for (i in 0 until lazyCount) {
            val node = indexScrollables[i]
            node.performTouchInput {
                swipeUp()
                swipeUp()
            }
            idleAll()
            node.performScrollToIndex(0)
            idleAll()
        }
        if (lazyCount == 0) {
            val genericScrollables = composeRule.onAllNodes(hasScrollAction())
            val genericCount = genericScrollables.fetchSemanticsNodes().size
            for (i in 0 until genericCount) {
                val node = genericScrollables[i]
                node.performTouchInput {
                    swipeUp()
                    swipeDown()
                }
                idleAll()
            }
        }
    }

    @Test
    fun `smoke test visits every bottom tab and every Safety Hub screen and scrolls each list without exception`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        idleAll()

        // Unlock SafeHer from ClockScreen disguise
        composeRule.onNodeWithTag("secret_unlock_trigger").performClick()
        idleAll()

        // 1. Visit all 6 bottom navigation tabs and scroll each screen's list
        val bottomTabs = listOf(
            "nav_dashboard",
            "nav_find_help",
            "nav_alerts",
            "nav_vault",
            "nav_safety_hub",
            "nav_settings"
        )
        for (tabTag in bottomTabs) {
            composeRule.onNodeWithTag(tabTag).assertIsDisplayed().performClick()
            scrollCurrentScreenLists()
        }

        // Verify Home shows simplified 3-part layout without Trust Strip or OFFLINE pill
        composeRule.onNodeWithTag("nav_dashboard").performClick()
        idleAll()
        composeRule.onNodeWithTag("dashboard_status_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_onboarding_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_see_all_alerts_button").assertIsDisplayed()
        assert(composeRule.onAllNodes(hasTestTag("dashboard_trust_strip")).fetchSemanticsNodes().isEmpty())
        assert(composeRule.onAllNodes(hasTestTag("badge_offline_pill")).fetchSemanticsNodes().isEmpty())

        // Verify Find Help tab shows Immediate Crisis card
        composeRule.onNodeWithTag("nav_find_help").performClick()
        idleAll()
        composeRule.onNodeWithTag("crisis_support_card").assertIsDisplayed()

        // 2. Open Safety Hub and visit every Safety Hub screen, scrolling each list
        fun openSafetyHubCard(index: Int, tag: String) {
            val hubLists = composeRule.onAllNodes(hasScrollToIndexAction())
            if (hubLists.fetchSemanticsNodes().isNotEmpty()) {
                hubLists[0].performScrollToIndex(index)
                idleAll()
            }
            composeRule.onNodeWithTag(tag).performClick()
            idleAll()
        }

        composeRule.onNodeWithTag("nav_safety_hub").performClick()
        idleAll()
        assert(composeRule.onAllNodes(hasTestTag("hub_card_find_help")).fetchSemanticsNodes().isEmpty())

        // 2a. Unified Evidence Assistant (Incidents + Timeline tabs + New Incident Form)
        openSafetyHubCard(2, "hub_card_evidence")
        scrollCurrentScreenLists()
        composeRule.onNodeWithTag("evidence_tab_timeline").performClick()
        idleAll()
        scrollCurrentScreenLists()
        composeRule.onNodeWithTag("evidence_tab_incidents").performClick()
        idleAll()
        val evidenceLists = composeRule.onAllNodes(hasScrollToIndexAction())
        if (evidenceLists.fetchSemanticsNodes().isNotEmpty()) {
            evidenceLists[0].performScrollToIndex(1)
            idleAll()
        }
        composeRule.onNodeWithTag("evidence_new_button").performClick()
        idleAll()
        composeRule.onNodeWithTag("incident_form_title").assertExists()
        composeRule.onNodeWithTag("evidence_strength_card").performScrollTo().assertExists()
        composeRule.onNodeWithTag("incident_cancel_button").performScrollTo().performClick()
        idleAll()
        composeRule.onNodeWithTag("evidence_assistant_back_button").performClick()
        idleAll()

        // 2b. Private Content Protection (exercise collapsible sections too)
        openSafetyHubCard(3, "hub_card_private")
        val pcpLists = composeRule.onAllNodes(hasScrollToIndexAction())
        if (pcpLists.fetchSemanticsNodes().isNotEmpty()) {
            pcpLists[0].performScrollToIndex(5)
            idleAll()
        }
        composeRule.onNodeWithTag("pcp_toggle_pcp_section_3").performClick()
        idleAll()
        composeRule.onNodeWithTag("pcp_toggle_pcp_section_3").performClick()
        idleAll()
        scrollCurrentScreenLists()
        composeRule.onNodeWithTag("private_content_back_button").performClick()
        idleAll()

        // 2c. Safety Center + "How to collect evidence" collapsible platform guides
        openSafetyHubCard(4, "hub_card_safety_center")
        val scLists = composeRule.onAllNodes(hasScrollToIndexAction())
        if (scLists.fetchSemanticsNodes().isNotEmpty()) {
            scLists[0].performScrollToNode(hasTestTag("sc_collect_card_telegram"))
            idleAll()
        }
        composeRule.onNodeWithTag("sc_collect_toggle_telegram").performClick()
        idleAll()
        if (scLists.fetchSemanticsNodes().isNotEmpty()) {
            scLists[0].performScrollToNode(hasTestTag("sc_start_incident_telegram"))
            idleAll()
        }
        composeRule.onNodeWithTag("sc_start_incident_telegram").performClick()
        idleAll()
        composeRule.onNodeWithTag("incident_form_title").assertExists()
        composeRule.onNodeWithTag("incident_cancel_button").performScrollTo().performClick()
        idleAll()
        composeRule.onNodeWithTag("evidence_assistant_back_button").performClick()
        idleAll()
        composeRule.onNodeWithTag("nav_safety_hub").performClick()
        idleAll()

        // 3. Open 3-step Setup from Home and advance to Step 3 Monitored Apps
        composeRule.onNodeWithTag("nav_dashboard").performClick()
        idleAll()
        composeRule.onNodeWithTag("dashboard_onboarding_button").performClick()
        idleAll()
        repeat(2) {
            composeRule.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
            idleAll()
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            ShadowLooper.idleMainLooper()
            composeRule.onAllNodes(hasTestTag("toggle_app_com.whatsapp")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("toggle_app_com.whatsapp").performScrollTo().assertIsDisplayed()
        scrollCurrentScreenLists()
    }
}
