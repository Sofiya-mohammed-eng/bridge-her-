package com.example

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agent.ProtectionAgentController
import com.example.ai.EthiopianTextThreatEngine
import com.example.ai.LanguagePreference
import com.example.ai.RiskLevel
import com.example.ai.ThreatCategory
import com.example.ai.litert.LiteRtVisualSafetyClassifier
import com.example.ai.litert.MultilingualThreatEngine
import com.example.data.local.SafetyDatabase
import com.example.data.preferences.PrivacyPreferencesRepository
import com.example.evidence.EvidenceVaultRepository
import com.example.media.BitmapBlurUtils
import com.example.media.ImageSafetyAnalyzer
import com.example.media.MediaAnalysisResult
import com.example.media.ScanMediaType
import com.example.security.CrashGuardHandler
import com.example.security.KeystoreCryptoManager
import com.example.security.SoftwareFallbackKeyProvider
import com.example.service.SafeHerAccessibilityService
import com.example.service.SafeHerNotificationListenerService
import com.example.ui.components.PrivacyShieldEvaluator
import com.example.ui.viewmodel.SafeHerViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SafeHerGrammarlyProtectionRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun createInMemoryDb(context: Context): SafetyDatabase {
        return Room.inMemoryDatabaseBuilder(context, SafetyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun `notification route skips OTP and outgoing messages while catching multilingual threats`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = createInMemoryDb(context)
        val prefs = PrivacyPreferencesRepository(context)
        prefs.clearAllPreferences()
        prefs.setProtectionEnabled(true)

        val engine = EthiopianTextThreatEngine(liteRtEngine = MultilingualThreatEngine.fromBundledFiles())
        val controller = ProtectionAgentController(
            context = context,
            alertDao = db.securityAlertDao(),
            integrationDao = db.appIntegrationDao(),
            preferencesRepository = prefs,
            textEngine = engine,
            allowListDao = db.allowListDao(),
            protectionHealthDao = db.protectionHealthDao()
        )
        controller.ensureDefaultIntegrationsSeeded()

        // 1. OTP & own outgoing filters
        assertTrue(SafeHerNotificationListenerService.isOtpOrOutgoingMessage("Telebirr", "Your Telebirr OTP is 482910. Do not share."))
        assertTrue(SafeHerNotificationListenerService.isOtpOrOutgoingMessage("You", "I am outside now"))
        assertTrue(SafeHerNotificationListenerService.isOtpOrOutgoingMessage("Selam", "You: Stop messaging me", selfDisplayName = "Me"))
        assertFalse(SafeHerNotificationListenerService.isOtpOrOutgoingMessage("Unknown", "Send 5000 birr or I will leak your photo"))

        // 2. MessagingStyle line extraction excludes outgoing self lines
        val incomingLine = Bundle().apply {
            putCharSequence("sender", "Harasser")
            putCharSequence("text", "ገንዘብ ካልላክሽ ፎቶሽን እለቀዋለሁ")
        }
        val selfLine = Bundle().apply {
            putCharSequence("sender", "Me")
            putCharSequence("text", "Leave me alone")
        }
        val notifExtras = Bundle().apply {
            putParcelableArray(Notification.EXTRA_MESSAGES, arrayOf(selfLine, incomingLine))
        }
        val extracted = SafeHerNotificationListenerService.extractMessagingStyleIncomingLines(notifExtras, selfDisplayName = "Me")
        assertEquals(1, extracted.size)
        assertEquals("Harasser", extracted.first().first)

        // 3. Monitored threat produces local alert; harmless text does not
        val threatAlert = controller.processMonitoredText(
            sourcePackage = "com.whatsapp",
            senderLabel = "Unknown +251...",
            rawText = "Send 5000 ETB or I will leak your photos online tonight",
            channelSource = "Notification"
        )
        assertNotNull(threatAlert)
        assertEquals("WhatsApp (Notification)", threatAlert!!.sourceAppName)

        val harmlessAlert = controller.processMonitoredText(
            sourcePackage = "org.telegram.messenger",
            senderLabel = "Sister",
            rawText = "Selam! Are we meeting for coffee at 4pm?",
            channelSource = "Notification"
        )
        assertNull(harmlessAlert)
        db.close()
    }

    @Test
    fun `accessibility node filtering strictly skips editable password composer and outgoing nodes`() {
        assertTrue(
            SafeHerAccessibilityService.shouldSkipNodeText(
                isEditable = true,
                isPassword = false,
                hasEditableAncestor = false,
                viewIdResourceName = "com.whatsapp:id/message_text",
                text = "draft message"
            )
        )
        assertTrue(
            SafeHerAccessibilityService.shouldSkipNodeText(
                isEditable = false,
                isPassword = true,
                hasEditableAncestor = false,
                viewIdResourceName = "android:id/text1",
                text = "secret123"
            )
        )
        assertTrue(
            SafeHerAccessibilityService.shouldSkipNodeText(
                isEditable = false,
                isPassword = false,
                hasEditableAncestor = true,
                viewIdResourceName = "android:id/text1",
                text = "typing reply"
            )
        )
        assertTrue(
            SafeHerAccessibilityService.shouldSkipNodeText(
                isEditable = false,
                isPassword = false,
                hasEditableAncestor = false,
                viewIdResourceName = "com.whatsapp:id/entry",
                text = "hello"
            )
        )
        assertTrue(
            SafeHerAccessibilityService.shouldSkipNodeText(
                isEditable = false,
                isPassword = false,
                hasEditableAncestor = false,
                viewIdResourceName = "com.whatsapp:id/message_text",
                text = "You: stop contacting me"
            )
        )
        assertFalse(
            SafeHerAccessibilityService.shouldSkipNodeText(
                isEditable = false,
                isPassword = false,
                hasEditableAncestor = false,
                viewIdResourceName = "com.whatsapp:id/message_text",
                text = "I know where you live and will follow you home"
            )
        )
    }

    @Test
    fun `visual classifier CPU blur and privacy shield evaluate critical high risk until dismissed`() {
        val classifier = LiteRtVisualSafetyClassifier.fromBundledFiles()
        assertNotNull("Bundled LiteRT visual classifier must load", classifier)

        // Safe dark vector vs high skin exposure / edge density feature vector
        val safeVec = FloatArray(LiteRtVisualSafetyClassifier.FEATURE_DIM) { 0.05f }
        val safePred = classifier!!.classify(safeVec)
        assertEquals("SAFE", safePred.predictedLabel)

        val highSkinVec = FloatArray(LiteRtVisualSafetyClassifier.FEATURE_DIM) { idx ->
            when {
                idx < 6 -> 0.85f
                idx < 12 -> 0.72f
                else -> 0.40f
            }
        }
        val riskyPred = classifier.classify(highSkinVec)
        assertTrue("High-skin feature vector should elevate non-safe probability", riskyPred.harmfulScore > safePred.harmfulScore)
        classifier.close()

        // Verify CPU pixel blur transforms a sharp half-white / half-black pattern
        val w = 32
        val h = 32
        val sharp = IntArray(w * h) { idx ->
            val x = idx % w
            if (x < w / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val blurred = BitmapBlurUtils.blurPixels(sharp, w, h, radius = 4, passes = 2)
        assertEquals(sharp.size, blurred.size)
        assertFalse("CPU blur must modify sharp edges across all APIs", blurred.contentEquals(sharp))
        val boundaryPixel = blurred[16 * w + (w / 2)]
        val redChannel = (boundaryPixel ushr 16) and 0xFF
        assertTrue("Boundary pixel after blur should blend black and white ($redChannel)", redChannel in 40..220)

        // Verify PrivacyShieldEvaluator activates for CRITICAL media until Show / Ignore
        val criticalMedia = MediaAnalysisResult(
            mediaType = ScanMediaType.IMAGE,
            threatCategory = ThreatCategory.NON_CONSENSUAL_SHARING,
            riskLevel = RiskLevel.CRITICAL,
            confidenceScore = 0.91f,
            shouldBlurPreview = true,
            explanation = "Flagged visual indicator",
            detectedSignals = listOf("Visual indicator"),
            recommendedActions = emptyList()
        )
        val shielded = PrivacyShieldEvaluator.evaluate(
            mediaType = ScanMediaType.IMAGE,
            mediaAnalysisResult = criticalMedia,
            languagePreference = LanguagePreference.ENGLISH
        )
        assertTrue(shielded.isShieldActive)
        assertTrue(shielded.shouldApplyGaussianBlur)
        assertTrue(shielded.isHighRisk)

        val shown = PrivacyShieldEvaluator.evaluate(
            mediaType = ScanMediaType.IMAGE,
            mediaAnalysisResult = criticalMedia,
            isExplicitlyShown = true
        )
        assertFalse(shown.isShieldActive)
        assertFalse(shown.shouldApplyGaussianBlur)
    }

    @Test
    fun `evidence vault enforces zero NCII exclusion while encrypting text and allowed screenshots`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = createInMemoryDb(context)
        val prefs = PrivacyPreferencesRepository(context)
        val crypto = KeystoreCryptoManager(SoftwareFallbackKeyProvider())
        val vault = EvidenceVaultRepository(
            context = context,
            evidenceDao = db.evidenceDao(),
            alertDao = db.securityAlertDao(),
            preferencesRepository = prefs,
            cryptoManager = crypto
        )

        val fakeMediaBytes = byteArrayOf(1, 2, 3, 4, 5, 6)
        val nciiRecord = vault.createEncryptedEvidence(
            alertId = null,
            sourceAppName = "Telegram",
            senderInfo = "@attacker",
            messageText = "Threatening to share private photo",
            threatCategory = ThreatCategory.NON_CONSENSUAL_SHARING.displayName,
            riskLevel = RiskLevel.CRITICAL.displayName,
            confidenceScore = 0.9f,
            aiExplanation = "Potentially harmful NCII threat",
            detectedSignals = listOf("NCII threat phrase"),
            attachmentRawBytes = fakeMediaBytes,
            attachmentMimeType = "image/png",
            excludeMediaAttachmentBytes = true
        )
        assertNull("Zero-NCII policy must NEVER write intimate media attachment filename", nciiRecord.encryptedAttachmentFileName)
        val decryptedNcii = vault.decryptEvidence(nciiRecord.id)
        assertNull("Decrypted NCII view must have null attachmentBytes", decryptedNcii?.attachmentBytes)
        assertTrue(decryptedNcii?.payload?.userNotes?.contains("[Zero-NCII Policy]") == true)

        val textRecord = vault.createEncryptedEvidence(
            alertId = null,
            sourceAppName = "WhatsApp",
            senderInfo = "Unknown",
            messageText = "I will follow you tonight",
            threatCategory = ThreatCategory.THREAT.displayName,
            riskLevel = RiskLevel.HIGH.displayName,
            confidenceScore = 0.86f,
            aiExplanation = "Threatening language detected",
            detectedSignals = listOf("Direct threat"),
            excludeMediaAttachmentBytes = false
        )
        val decryptedText = vault.decryptEvidence(textRecord.id)
        assertNotNull(decryptedText)
        assertTrue(decryptedText!!.integrityVerified)
        assertEquals("I will follow you tonight", decryptedText.payload.messageText)
        db.close()
    }

    @Test
    fun `allow list 1h pause and honest block plan work strictly locally`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = createInMemoryDb(context)
        val prefs = PrivacyPreferencesRepository(context)
        prefs.clearAllPreferences()
        prefs.setProtectionEnabled(true)

        val controller = ProtectionAgentController(
            context = context,
            alertDao = db.securityAlertDao(),
            integrationDao = db.appIntegrationDao(),
            preferencesRepository = prefs,
            textEngine = EthiopianTextThreatEngine(liteRtEngine = MultilingualThreatEngine.fromBundledFiles()),
            allowListDao = db.allowListDao(),
            protectionHealthDao = db.protectionHealthDao()
        )
        controller.ensureDefaultIntegrationsSeeded()

        // Allow-listed contact suppresses live alert
        controller.addAllowListEntry("CONTACT", "Trusted Lawyer", "Trusted Lawyer")
        val skippedForContact = controller.processMonitoredText(
            sourcePackage = "com.whatsapp",
            senderLabel = "Trusted Lawyer",
            rawText = "I will leak your photo test",
            channelSource = "Notification"
        )
        assertNull(skippedForContact)

        // Allow-listed app package suppresses live alert
        controller.addAllowListEntry("APP", "org.telegram.messenger", "Telegram")
        val skippedForApp = controller.processMonitoredText(
            sourcePackage = "org.telegram.messenger",
            senderLabel = "Stranger",
            rawText = "Send 5000 birr or I will expose your photos",
            channelSource = "Notification"
        )
        assertNull(skippedForApp)

        // 1-hour pause suppresses enabled non-allow-listed app until resumed
        prefs.pauseProtectionForOneHour()
        val pausedState = prefs.settingsFlow.first()
        assertTrue(pausedState.isTemporarilyPaused())
        assertFalse(pausedState.isProtectionActiveNow())

        val skippedWhilePaused = controller.processMonitoredText(
            sourcePackage = "com.whatsapp",
            senderLabel = "Stranger",
            rawText = "I will kill you tonight",
            channelSource = "Notification"
        )
        assertNull(skippedWhilePaused)

        prefs.resumeProtectionFromPause()
        val alertAfterResume = controller.processMonitoredText(
            sourcePackage = "com.whatsapp",
            senderLabel = "Stranger",
            rawText = "Send 5000 birr or I will leak your photos",
            channelSource = "Notification"
        )
        assertNotNull(alertAfterResume)

        // Honest Block Action Plans
        val smsPlan = controller.buildBlockActionPlan("com.google.android.apps.messaging")
        assertTrue(smsPlan.isSmsOrCarrier)
        assertFalse(smsPlan.canDirectBlockInApp)
        assertTrue(smsPlan.canOpenSystemBlockedNumbers)

        val waPlan = controller.buildBlockActionPlan("com.whatsapp")
        assertFalse(waPlan.isSmsOrCarrier)
        assertFalse(waPlan.canDirectBlockInApp)
        assertFalse(waPlan.canOpenSystemBlockedNumbers)
        db.close()
    }

    @Test
    fun `crash guard handler writes redacted summary and clears safely`() {
        val tempDir = java.nio.file.Files.createTempDirectory("safeher_crash_test").toFile()
        try {
            CrashGuardHandler.writeCrashSummary(
                filesDir = tempDir,
                threadName = "main",
                throwable = IllegalStateException("Failed reading 'sensitive text' id 123456789")
            )
            val report = CrashGuardHandler.readPendingCrashFromDir(tempDir)
            assertNotNull(report)
            assertEquals("IllegalStateException", report!!.exceptionType)
            assertFalse(report.summary.contains("sensitive text"))
            assertFalse(report.summary.contains("123456789"))
            assertTrue(report.summary.contains("[redacted]"))

            CrashGuardHandler.clearPendingCrashInDir(tempDir)
            assertNull(CrashGuardHandler.readPendingCrashFromDir(tempDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `all string resources and format placeholders match across en am and om`() {
        val resRoot = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        fun parseStrings(folder: String): Map<String, String> {
            val file = File(resRoot, "$folder/strings.xml")
            assertTrue("Missing $folder/strings.xml", file.isFile)
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            val result = mutableMapOf<String, String>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i)
                val name = el.attributes.getNamedItem("name").nodeValue
                result[name] = el.textContent ?: ""
            }
            return result
        }

        val en = parseStrings("values")
        val am = parseStrings("values-am")
        val om = parseStrings("values-om")

        assertEquals("Amharic strings must match English keys", en.keys, am.keys)
        assertEquals("Afaan Oromoo strings must match English keys", en.keys, om.keys)

        val fmtRegex = Regex("%\\d+\\$[sd]")
        for ((key, enVal) in en) {
            val enPlaceholders = fmtRegex.findAll(enVal).map { it.value }.toSet()
            val amPlaceholders = fmtRegex.findAll(am[key].orEmpty()).map { it.value }.toSet()
            val omPlaceholders = fmtRegex.findAll(om[key].orEmpty()).map { it.value }.toSet()
            assertEquals("Amharic format specifiers mismatch for $key", enPlaceholders, amPlaceholders)
            assertEquals("Afaan Oromoo format specifiers mismatch for $key", enPlaceholders, omPlaceholders)
        }
    }

    @Test
    fun `compose ui navigates across all six bottom tabs subscreens and handles malformed share intent without crashing`() {
        composeRule.waitForIdle()

        // Verify all 6 bottom tabs (Dashboard, Agent, Alerts, Vault, Safety Hub, Settings)
        composeRule.onNodeWithTag("nav_dashboard").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_scanner").assertDoesNotExist()

        composeRule.onNodeWithTag("nav_agent").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("agent_master_switch").assertIsDisplayed()

        // Open Guided Setup Wizard from Agent screen, advance through steps 1..5, then finish
        composeRule.onNodeWithTag("agent_open_onboarding_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_step_indicator").assertIsDisplayed()
        repeat(4) {
            composeRule.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("onboarding_finish_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Open Protection Health from Agent screen, then navigate back
        composeRule.onNodeWithTag("agent_open_health_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("health_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_alerts").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_vault").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_safety_hub").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_settings").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Test malformed/unreadable ACTION_SEND Share Intent handling never crashes and shows friendly message
        val app = ApplicationProvider.getApplicationContext<SafeHerApplication>()
        val viewModel = SafeHerViewModel(app, app.container)
        val brokenShareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, Uri.parse("content://invalid.safeher.test/nonexistent/photo.png"))
        }
        viewModel.handleIncomingShareIntent(
            intent = brokenShareIntent,
            onNavigateToEvidenceAssistant = {}
        )
        composeRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            viewModel.snackbarMessage.value != null
        }
        assertEquals(
            app.getString(R.string.msg_share_intent_unreadable),
            viewModel.snackbarMessage.value
        )
    }
}
