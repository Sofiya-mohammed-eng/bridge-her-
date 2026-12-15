package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agent.PermissionStatusSnapshot
import com.example.ai.LanguagePreference
import com.example.data.local.SafetyDatabase
import com.example.data.local.SecurityAlertEntity
import com.example.data.local.SuppressedRuleEntity
import com.example.data.preferences.PrivacyPreferencesRepository
import com.example.data.preferences.PrivacySettingsState
import com.example.service.InlineOverlayController
import com.example.service.InlineOverlaySpec
import com.example.service.OverlayRect
import com.example.ui.i18n.LocalLocalizedContext
import com.example.ui.i18n.createLocalizedContext
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HelperModeScreen
import com.example.ui.screens.OnboardingChecklistScreen
import com.example.ui.theme.SafeHerTheme
import com.example.ui.viewmodel.SafeHerViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InlineOverlayAndTasksRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun findResDir(): File {
        val candidates = listOf(
            File("app/src/main/res"),
            File("src/main/res"),
            File("../app/src/main/res")
        )
        return candidates.first { it.isDirectory }
    }

    private fun findManifestFile(): File {
        val candidates = listOf(
            File("app/src/main/AndroidManifest.xml"),
            File("src/main/AndroidManifest.xml"),
            File("../app/src/main/AndroidManifest.xml")
        )
        return candidates.first { it.isFile }
    }

    @Test
    fun `inline overlay controller clears on foreground exit or password focus and honors user dismissal TTL and throttling`() {
        val controller = InlineOverlayController(
            ownPackageName = "com.example",
            screenshotCooldownMs = 1500L,
            dismissalTtlMs = 5000L
        )
        val enabledPkgs = setOf("com.whatsapp", "org.telegram.messenger")

        assertTrue(controller.shouldClearOnEvent("com.whatsapp", isEditableOrPasswordFocused = true, enabledPkgs))
        assertTrue(controller.shouldClearOnEvent("com.example", isEditableOrPasswordFocused = false, enabledPkgs))
        assertTrue(controller.shouldClearOnEvent("com.android.chrome", isEditableOrPasswordFocused = false, enabledPkgs))
        assertFalse(controller.shouldClearOnEvent("com.whatsapp", isEditableOrPasswordFocused = false, enabledPkgs))

        val spec1 = InlineOverlaySpec(
            overlayKey = "msg_1",
            contentHash = "hash_1",
            sourcePackage = "com.whatsapp",
            senderLabel = "Sender",
            isMedia = false,
            riskLevel = "HIGH",
            categoryTitle = "Blackmail",
            explanation = "Flagged",
            rawTextPreview = "Preview",
            signals = listOf("Rule"),
            alertId = 1L,
            targetRect = OverlayRect(20, 100, 600, 300)
        )
        val spec2 = spec1.copy(overlayKey = "msg_2", contentHash = "hash_2")

        assertTrue(controller.registerOrUpdateSpec(spec1, nowMs = 1000L))
        assertTrue(controller.registerOrUpdateSpec(spec2, nowMs = 1000L))
        assertEquals(2, controller.currentActiveSpecs().size)

        // Scrolling msg_1 off screen prunes it while keeping msg_2
        val pruned = controller.pruneKeysNotIn(setOf("msg_2"))
        assertEquals(listOf("msg_1"), pruned)
        assertEquals(1, controller.currentActiveSpecs().size)

        // User proceeds/ignores hash_2 -> suppressed until TTL expires
        controller.markUserActionForHash("hash_2", nowMs = 2000L)
        assertFalse(controller.canShowOverlayForHash("hash_2", nowMs = 4000L))
        assertTrue(controller.canShowOverlayForHash("hash_2", nowMs = 8000L))

        // Screenshot cooldown throttle
        assertTrue(controller.tryAcquireScreenshotSlot(nowMs = 2000L))
        assertFalse(controller.tryAcquireScreenshotSlot(nowMs = 2500L))
        assertTrue(controller.tryAcquireScreenshotSlot(nowMs = 4000L))

        // Bounded rect clamping
        val bounded = InlineOverlayController.computeBoundedOverlayRect(
            nodeBounds = OverlayRect(-20, 10, 1400, 220),
            screenWidth = 1080,
            screenHeight = 2400,
            coverFullBounds = true,
            minBannerHeightPx = 120
        )
        assertNotNull(bounded)
        assertEquals(0, bounded!!.left)
        assertEquals(1080, bounded.right)
    }

    @Test
    fun `accessibility config enables screenshots and manifest keeps INTERNET removed and CALL_PHONE absent`() {
        val resDir = findResDir()
        val a11yXml = File(resDir, "xml/safeher_accessibility_config.xml").readText()
        assertTrue(a11yXml.contains("android:canTakeScreenshot=\"true\""))
        assertTrue(a11yXml.contains("typeViewScrolled"))
        assertTrue(a11yXml.contains("typeViewFocused"))

        val manifestText = findManifestFile().readText()
        assertTrue(manifestText.contains("android.permission.INTERNET") && manifestText.contains("tools:node=\"remove\""))
        assertFalse(manifestText.contains("CALL_PHONE"))
        assertFalse(manifestText.contains("SYSTEM_ALERT_WINDOW"))
        assertFalse(manifestText.contains("FOREGROUND_SERVICE_MEDIA_PROJECTION"))
        assertFalse(manifestText.contains("SafeHerMediaProjectionService"))
    }

    @Test
    fun `room v5 migration and SuppressedRuleDao persist and clear learned rules and fallback notifications default OFF`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PrivacyPreferencesRepository(context)
        prefs.clearAllPreferences()
        val initialSettings = prefs.settingsFlow.first()
        assertFalse(
            "Fallback notifications must default OFF when inline warnings are used",
            initialSettings.fallbackNotificationsEnabled
        )

        assertEquals(4, SafetyDatabase.MIGRATION_4_5.startVersion)
        assertEquals(5, SafetyDatabase.MIGRATION_4_5.endVersion)

        val db = Room.inMemoryDatabaseBuilder(context, SafetyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db.suppressedRuleDao().upsert(
            SuppressedRuleEntity(
                ruleKey = "PHRASE:abc",
                ruleType = "PHRASE",
                normalizedTextHash = "abc",
                normalizedTextPreview = "Benign sample",
                createdAt = 123L
            )
        )
        assertTrue(db.suppressedRuleDao().existsByKey("PHRASE:abc"))
        db.suppressedRuleDao().clearAll()
        assertEquals(0, db.suppressedRuleDao().getAllOnce().size)
        db.close()
    }

    @Test
    fun `share sheet analyzes text safely and triggerSampleProtectionTest writes zero records to Room or Vault`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SafeHerApplication>()
        app.container.privacyPreferencesRepository.clearAllPreferences()
        val vm = SafeHerViewModel(app, app.container)

        val beforeAlerts = app.container.database.securityAlertDao().observeAllAlerts().first().size
        val beforeEvidence = app.container.database.evidenceDao().getAllOnce().size
        val beforeIncidents = app.container.database.incidentRecordDao().getAllOnce().size
        val beforeStalking = app.container.database.stalkingTrackerDao().getAllOnce().size

        // Test protection opens an in-memory sample alert without touching DB/Vault
        vm.triggerSampleProtectionTest()
        val sampleAlert = vm.activeWarningAlert.value
        assertNotNull(sampleAlert)
        assertTrue(sampleAlert!!.id < 0L)
        vm.saveEvidenceOnly(sampleAlert)
        assertNull(vm.activeWarningAlert.value)

        assertEquals(beforeAlerts, app.container.database.securityAlertDao().observeAllAlerts().first().size)
        assertEquals(beforeEvidence, app.container.database.evidenceDao().getAllOnce().size)
        assertEquals(beforeIncidents, app.container.database.incidentRecordDao().getAllOnce().size)
        assertEquals(beforeStalking, app.container.database.stalkingTrackerDao().getAllOnce().size)

        suspend fun awaitCondition(timeoutMs: Long = 4000L, predicate: () -> Boolean) {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (!predicate() && System.currentTimeMillis() < deadline) {
                ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(20)
            }
            ShadowLooper.idleMainLooper()
            assertTrue("Timed out awaiting condition", predicate())
        }

        // Share sheet benign text -> snackbar safe check, no warning alert
        val safeIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Good morning sister, let's drink coffee at Bole.")
        }
        vm.handleIncomingShareIntent(safeIntent)
        awaitCondition { vm.snackbarMessage.value == app.getString(R.string.msg_share_safe_checked) }
        assertNull(vm.activeWarningAlert.value)

        // Share sheet harmful text -> opens warning alert
        val threatIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "If you don't send 3000 birr I will leak your photos.")
        }
        vm.handleIncomingShareIntent(threatIntent)
        awaitCondition { vm.activeWarningAlert.value != null }
        assertNotNull(vm.activeWarningAlert.value)
        vm.dismissWarningWindow()
    }

    @Test
    fun `guided 3-step setup wizard transitions steps shows restricted settings help and HelperMode hides sensitive tabs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var showHelper by mutableStateOf(false)
        var testedProtection = false
        var openedAppInfo = false
        var finished = false

        composeRule.setContent {
            val saveableStateHolder = rememberSaveableStateHolder()
            SafeHerTheme {
                CompositionLocalProvider(
                    LocalLocalizedContext provides createLocalizedContext(context, LanguagePreference.ENGLISH)
                ) {
                    if (!showHelper) {
                        saveableStateHolder.SaveableStateProvider("wizard") {
                            OnboardingChecklistScreen(
                                permissions = PermissionStatusSnapshot(
                                    notificationListenerGranted = false,
                                    accessibilityServiceEnabled = false,
                                    postNotificationsGranted = false
                                ),
                                onRequestNotificationAccess = {},
                                onRequestPostNotifications = {},
                                onRequestAccessibilityAccess = {},
                                onOpenAppInfoSettings = { openedAppInfo = true },
                                onRequestBatteryOptimizationExemption = {},
                                onTestProtection = { testedProtection = true },
                                onOpenHelperMode = { showHelper = true },
                                onFinishOnboarding = { finished = true },
                                onBack = {}
                            )
                        }
                    } else {
                        saveableStateHolder.SaveableStateProvider("helper") {
                            HelperModeScreen(
                                onOpenGuidedSetup = { showHelper = false },
                                onTestProtection = { testedProtection = true },
                                onBack = { showHelper = false }
                            )
                        }
                    }
                }
            }
        }

        // Step 1 -> skip advances to Step 2
        composeRule.onNodeWithTag("onboarding_step_indicator").assertIsDisplayed()
        composeRule.onNodeWithText("Step 1 of 3").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_skip_step_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Step 2 of 3").assertIsDisplayed()

        // Step 2 shows Android 13+ Restricted Settings card & Open App Info button
        composeRule.onNodeWithTag("onboarding_restricted_settings_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_open_app_info_btn").performScrollTo().performClick()
        assertTrue(openedAppInfo)

        // Advance Step 2 -> Step 3
        composeRule.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Step 3 of 3").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_summary_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_battery_exemption_button").performScrollTo().assertIsDisplayed()

        // Trigger Test protection & Helper Mode from Step 3
        composeRule.onNodeWithTag("onboarding_test_protection_button").performScrollTo().performClick()
        assertTrue(testedProtection)
        composeRule.onNodeWithTag("onboarding_helper_mode_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Helper Mode must NOT expose Alerts, Vault, or Incident Logs
        composeRule.onNodeWithText(context.getString(R.string.helper_mode_title)).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("nav_alerts").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("nav_vault").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Evidence Assistant").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("helper_mode_open_wizard_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_finish_button").performScrollTo().performClick()
        assertTrue(finished)
    }

    @Test
    fun `simplified dashboard shows SafeHer Ethiopia card setup button and max 5 alerts across all three languages`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var lang by mutableStateOf(LanguagePreference.ENGLISH)
        val sixAlerts = (1L..6L).map { idx ->
            SecurityAlertEntity(
                id = idx,
                sourceAppPackage = "org.telegram.messenger",
                sourceAppName = "Telegram",
                senderLabel = "Sender $idx",
                contentPreview = "Sample message $idx",
                contentType = "TEXT",
                threatCategory = "Harassment",
                riskLevel = "HIGH",
                confidenceScore = 0.8f,
                detectedLanguage = "en",
                explanation = "Test indicator",
                warningSignalsSerialized = "[]",
                recommendedActionsSerialized = "[]",
                isUncertain = false,
                createdAt = 1_000L + idx
            )
        }

        composeRule.setContent {
            SafeHerTheme {
                CompositionLocalProvider(
                    LocalLocalizedContext provides createLocalizedContext(context, lang)
                ) {
                    DashboardScreen(
                        privacySettings = PrivacySettingsState(),
                        alerts = sixAlerts,
                        onToggleProtection = {},
                        onOpenAlert = {},
                        onNavigateToAlerts = {},
                        onNavigateToOnboarding = {}
                    )
                }
            }
        }

        for (target in listOf(LanguagePreference.ENGLISH, LanguagePreference.AMHARIC, LanguagePreference.AFAAN_OROMO)) {
            lang = target
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("dashboard_status_card").assertIsDisplayed()
            composeRule.onNodeWithTag("enable_protection_button").assertIsDisplayed()
            composeRule.onNodeWithTag("dashboard_onboarding_button").assertIsDisplayed()
            composeRule.onNodeWithTag("dashboard_see_all_alerts_button").assertIsDisplayed()
            assertTrue(composeRule.onAllNodesWithTag("badge_offline_pill").fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithTag("dashboard_trust_strip").fetchSemanticsNodes().isEmpty())
        }
        composeRule.onNodeWithTag("dashboard_alert_card_1").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("dashboard_alert_card_6").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `strings xml maintains 100 percent key and format placeholder parity across EN AM and OM`() {
        val resDir = findResDir()
        fun parse(folder: String): Map<String, String> {
            val file = File(resDir, "$folder/strings.xml")
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val list = doc.getElementsByTagName("string")
            val map = linkedMapOf<String, String>()
            for (i in 0 until list.length) {
                val n = list.item(i)
                map[n.attributes.getNamedItem("name").nodeValue] = n.textContent ?: ""
            }
            return map
        }

        val en = parse("values")
        val am = parse("values-am")
        val om = parse("values-om")

        assertEquals(en.keys, am.keys)
        assertEquals(en.keys, om.keys)

        val fmtRegex = Regex("%\\d+\\$[sd]")
        for ((key, enText) in en) {
            val expected = fmtRegex.findAll(enText).map { it.value }.toSet()
            assertEquals("AM placeholder mismatch on $key", expected, fmtRegex.findAll(am[key].orEmpty()).map { it.value }.toSet())
            assertEquals("OM placeholder mismatch on $key", expected, fmtRegex.findAll(om[key].orEmpty()).map { it.value }.toSet())
        }
    }
}
