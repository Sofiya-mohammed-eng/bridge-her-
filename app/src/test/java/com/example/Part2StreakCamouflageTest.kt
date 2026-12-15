package com.example

import android.app.Notification
import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.app.NotificationCompat
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.agent.PermissionStatusSnapshot
import com.example.ai.LanguagePreference
import com.example.data.local.HabitItemEntity
import com.example.data.local.SafetyDatabase
import com.example.data.preferences.PrivacySettingsState
import com.example.security.CamouflageConfig
import com.example.security.HabitStreakRepository
import com.example.security.HabitWithStreakView
import com.example.service.AlertNotificationHelper
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.EvidenceVaultScreen
import com.example.ui.screens.HabitStreakFrontScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SafeHerTheme
import com.example.ui.viewmodel.BackupUiState
import com.example.ui.viewmodel.VaultUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class Part2StreakCamouflageTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun findManifestFile(): File {
        val candidates = listOf(
            File("app/src/main/AndroidManifest.xml"),
            File("src/main/AndroidManifest.xml"),
            File("../app/src/main/AndroidManifest.xml")
        )
        return candidates.first { it.isFile }
    }

    @Test
    fun `room migration 6 to 7 creates habit_items and habit_checkins without losing v6 data`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_6_7_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `incident_records` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `incidentCode` TEXT NOT NULL,
                                `category` TEXT NOT NULL,
                                `platform` TEXT NOT NULL,
                                `incidentDate` TEXT NOT NULL,
                                `incidentTime` TEXT NOT NULL,
                                `repeatedIncident` INTEGER NOT NULL,
                                `reportedToPlatform` INTEGER NOT NULL,
                                `encryptedDetailsPayload` TEXT NOT NULL,
                                `payloadIvHex` TEXT NOT NULL,
                                `encryptedAttachmentFileName` TEXT,
                                `attachmentIvHex` TEXT,
                                `attachmentMimeType` TEXT,
                                `screenshotSha256Hex` TEXT,
                                `linkedAlertId` INTEGER,
                                `createdAt` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL,
                                `cryptoVersion` INTEGER NOT NULL,
                                `occurrenceCount` INTEGER NOT NULL DEFAULT 1,
                                `captureTimestampMs` INTEGER NOT NULL DEFAULT 0
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO incident_records
                            (incidentCode, category, platform, incidentDate, incidentTime, repeatedIncident, reportedToPlatform, encryptedDetailsPayload, payloadIvHex, createdAt, updatedAt, cryptoVersion)
                            VALUES ('INC-V6-01', 'THREATS', 'TELEGRAM', '2026-11-15', '09:30', 0, 0, 'enc', 'iv01', 1000, 1000, 2)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val rawDb = helper.writableDatabase
        SafetyDatabase.MIGRATION_6_7.migrate(rawDb)

        rawDb.query("SELECT incidentCode FROM incident_records").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("INC-V6-01", c.getString(0))
        }
        rawDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='habit_items'").use { c ->
            assertTrue("habit_items table must exist after MIGRATION_6_7", c.moveToFirst())
        }
        rawDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='habit_checkins'").use { c ->
            assertTrue("habit_checkins table must exist after MIGRATION_6_7", c.moveToFirst())
        }
        rawDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `habit streak repository logs checkins calculates consecutive streaks and wipes cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SafetyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = HabitStreakRepository(db.habitTrackerDao())
            repo.seedDefaultHabitIfEmpty("Morning hydration & walk")
            val addedId = repo.addHabit("Read 15 mins", targetDaysPerWeek = 5)

            // Log 3 consecutive days ending on 2026-11-30
            assertTrue(repo.toggleCheckinForDay(addedId, "2026-11-28"))
            assertTrue(repo.toggleCheckinForDay(addedId, "2026-11-29"))
            assertTrue(repo.toggleCheckinForDay(addedId, "2026-11-30"))

            val activeView = repo.observeHabitsWithStreaks { "2026-11-30" }.first()
                .first { it.habit.id == addedId }
            assertEquals(3, activeView.currentStreakDays)
            assertEquals(3, activeView.longestStreakDays)
            assertTrue(activeView.completedToday)
            assertEquals(3, activeView.weeklyDoneCount)

            // Skipping 2 days resets active streak while preserving longest streak
            val missedView = repo.observeHabitsWithStreaks { "2026-12-03" }.first()
                .first { it.habit.id == addedId }
            assertEquals(0, missedView.currentStreakDays)
            assertEquals(3, missedView.longestStreakDays)
            assertFalse(missedView.completedToday)

            // Full local wipe removes all habits and checkins
            repo.clearAll()
            assertTrue(repo.observeHabitsWithStreaks { "2026-11-30" }.first().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `coded streak mode notifications use daily_reminders channel and leak zero sensitive terms`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val highNotif = AlertNotificationHelper.buildThreatAlertNotification(
            context = context,
            alertId = 42L,
            sourceAppName = "Telegram",
            categoryTitle = "Blackmail",
            riskLevel = "HIGH",
            senderLabel = "Abebe Bekele",
            contentType = "TEXT",
            languagePreference = LanguagePreference.ENGLISH,
            discreet = false,
            streakMode = true
        )
        val medNotif = AlertNotificationHelper.buildThreatAlertNotification(
            context = context,
            alertId = 43L,
            sourceAppName = "WhatsApp",
            categoryTitle = "Harassment",
            riskLevel = "MEDIUM",
            senderLabel = "+251911000111",
            contentType = "TEXT",
            languagePreference = LanguagePreference.ENGLISH,
            discreet = false,
            streakMode = true
        )
        val backupNotif = AlertNotificationHelper.buildBackupReminderNotification(
            context = context,
            newItemCount = 6,
            languagePreference = LanguagePreference.ENGLISH,
            discreet = false,
            streakMode = true
        )
        val serviceNotif = AlertNotificationHelper.buildBackgroundProtectionNotification(
            context = context,
            languagePreference = LanguagePreference.ENGLISH,
            discreet = false,
            streakMode = true
        )

        val notifications = listOf(
            highNotif to context.getString(R.string.coded_notif_high_title),
            medNotif to context.getString(R.string.coded_notif_warning_title),
            backupNotif to context.getString(R.string.coded_notif_backup_title),
            serviceNotif to context.getString(R.string.coded_notif_service_title)
        )

        val forbiddenFragments = listOf(
            "SafeHer",
            "Telegram",
            "WhatsApp",
            "Blackmail",
            "Harassment",
            "Abebe",
            "+251911000111",
            "HIGH",
            "MEDIUM",
            ".shbak",
            "backup",
            "Threat"
        )

        notifications.forEach { (notif, expectedTitle) ->
            assertEquals(CamouflageConfig.REMINDER_CHANNEL_ID, notif.channelId)
            assertEquals(NotificationCompat.VISIBILITY_PRIVATE, notif.visibility)
            assertNotNull("Public lockscreen version must exist", notif.publicVersion)
            assertTrue("Coded notifications must have zero Report/Ignore actions", notif.actions.isNullOrEmpty())

            val title = notif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body = notif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val pubTitle = notif.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            assertEquals(expectedTitle, title)
            assertEquals(expectedTitle, pubTitle)

            val combined = "$title | $body | $pubTitle"
            forbiddenFragments.forEach { sensitive ->
                assertFalse(
                    "Coded notification leaked sensitive term '$sensitive': $combined",
                    combined.contains(sensitive, ignoreCase = true)
                )
            }
        }
    }

    @Test
    fun `streak front long press 2s opens pin dialog and wrong pin silently returns to tracker`() {
        var unlocked = false
        val sampleHabit = HabitWithStreakView(
            habit = HabitItemEntity(id = 1L, title = "Drink water", targetDaysPerWeek = 7, createdAt = 100L),
            currentStreakDays = 4,
            longestStreakDays = 7,
            completedToday = true,
            completedDatesIso = setOf("2026-11-30"),
            weeklyDoneCount = 4
        )

        composeRule.setContent {
            SafeHerTheme {
                HabitStreakFrontScreen(
                    habits = listOf(sampleHabit),
                    biometricEnabled = false,
                    hasVaultPinConfigured = true,
                    onToggleHabitToday = {},
                    onAddHabit = { _, _ -> },
                    onDeleteHabit = {},
                    onVerifySecretPin = { pin, cb ->
                        val ok = (pin == "1234")
                        if (ok) unlocked = true
                        cb(ok)
                    },
                    onUnlockViaBiometric = { unlocked = true }
                )
            }
        }

        // Public front shows habits and hides unlock prompt initially
        composeRule.onNodeWithText("Drink water").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("streak_unlock_dialog").fetchSemanticsNodes().isEmpty())

        // Press and hold streak counter for > 2 seconds
        composeRule.onNodeWithTag("streak_counter_secret_trigger").performTouchInput {
            down(center)
            advanceEventTime(CamouflageConfig.SECRET_LONG_PRESS_MS + 150L)
            moveBy(Offset(1f, 0f))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("streak_unlock_dialog").assertIsDisplayed()

        // Wrong PIN silently closes dialog without showing error hints or unlocking
        composeRule.onNodeWithTag("streak_unlock_pin_input").performTextInput("0000")
        composeRule.onNodeWithTag("streak_unlock_submit_button").performClick()
        composeRule.waitForIdle()

        assertFalse(unlocked)
        assertTrue(composeRule.onAllNodesWithTag("streak_unlock_dialog").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Wrong", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Error", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("SafeHer", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("Drink water").assertIsDisplayed()

        // Second 2s long press + correct PIN unlocks
        composeRule.onNodeWithTag("streak_counter_secret_trigger").performTouchInput {
            down(center)
            advanceEventTime(CamouflageConfig.SECRET_LONG_PRESS_MS + 150L)
            moveBy(Offset(1f, 0f))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("streak_unlock_pin_input").performTextInput("1234")
        composeRule.onNodeWithTag("streak_unlock_submit_button").performClick()
        composeRule.waitForIdle()

        assertTrue(unlocked)
    }

    @Test
    fun `settings screen shows coded legend and requires owner consent before enabling streak mode`() {
        var consentConfirmed = false
        val context = ApplicationProvider.getApplicationContext<Context>()

        composeRule.setContent {
            SafeHerTheme {
                SettingsScreen(
                    privacySettings = PrivacySettingsState(
                        vaultPinHash = "hash",
                        vaultPinSalt = "salt",
                        streakModeEnabled = false
                    ),
                    permissions = PermissionStatusSnapshot(
                        notificationListenerGranted = false,
                        accessibilityServiceEnabled = false,
                        postNotificationsGranted = false
                    ),
                    integrations = emptyList(),
                    isKeystoreActive = true,
                    onToggleProtection = {},
                    onToggleBiometric = {},
                    onSelectLanguage = {},
                    onToggleAutoLanguageDetection = {},
                    onSelectManualEngineLanguage = {},
                    onSetRetentionDays = {},
                    onChangeVaultPin = {},
                    onDeleteAllLocalData = {},
                    onNavigateToSetup = {},
                    onEnableStreakModeWithConsent = { consentConfirmed = true }
                )
            }
        }

        // Removed floating overlay & trusted contact allow-list controls must stay absent
        assertTrue(composeRule.onAllNodesWithTag("settings_floating_overlay_switch").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("allowlist_chip_contact").fetchSemanticsNodes().isEmpty())

        // Code Legend card renders coded titles + real meanings inside the Settings LazyColumn
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("settings_code_legend_card"))
        composeRule.onNodeWithTag("settings_code_legend_card").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.coded_notif_warning_title), substring = true)
            .assertIsDisplayed()

        // Toggling Streak Mode requires explicit Device Owner Consent confirmation
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("settings_disguise_card"))
        composeRule.onNodeWithTag("settings_streak_mode_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camouflage_consent_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("camouflage_consent_confirm_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("camouflage_consent_checkbox").performClick()
        composeRule.onNodeWithTag("camouflage_consent_confirm_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertTrue(consentConfirmed)
    }

    @Test
    fun `unlocked vault displays last backup and 5-item reminder and backup screen displays Save to my cloud card`() {
        var openBackupClicked = false
        composeRule.setContent {
            SafeHerTheme {
                EvidenceVaultScreen(
                    privacySettings = PrivacySettingsState(
                        vaultPinHash = "hash",
                        vaultPinSalt = "salt",
                        lastBackupAtMs = 0L,
                        evidenceCountSinceBackup = 5
                    ),
                    vaultState = VaultUiState(isUnlocked = true),
                    evidenceList = emptyList(),
                    isKeystoreActive = true,
                    onSetupPin = {},
                    onUnlockWithPin = {},
                    onUnlockViaBiometric = {},
                    onLockVault = {},
                    onSearchChange = {},
                    onCategoryFilterChange = {},
                    onOpenDetail = {},
                    onCloseDetail = {},
                    onAttachScreenshot = { _, _ -> },
                    onPrepareExport = {},
                    onConfirmExportUri = {},
                    onCancelExport = {},
                    onDeleteEvidence = {},
                    onOpenBackupRestore = { openBackupClicked = true }
                )
            }
        }
        composeRule.onNodeWithTag("vault_last_backup_text").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_backup_reminder_card").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_reminder_open_backup_btn").performClick()
        assertTrue(openBackupClicked)
    }

    @Test
    fun `backup restore screen prominently renders Save to my cloud card and actions`() {
        composeRule.setContent {
            SafeHerTheme {
                BackupRestoreScreen(
                    privacySettings = PrivacySettingsState(),
                    backupState = BackupUiState(suggestedPassphrase = "solar-river-mountain-shield-9"),
                    onRegenerateSuggestion = {},
                    onSetOrChangePassphrase = { _, _, cb -> cb(true, null) },
                    onPrepareRecoveryCard = {},
                    onWriteRecoveryCardUri = {},
                    onClearPendingRecoveryCard = {},
                    onWriteBackupUri = { _, _, cb -> cb(true) },
                    onShareBackupFile = { _, _ -> },
                    onInspectBackupUri = { _, _ -> },
                    onApplyRestore = { _, cb -> cb() },
                    onClearRestorePreview = {},
                    onToggleBackupReminder = {},
                    onSelectBackupReminderThreshold = {},
                    onQuickExit = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("backup_save_cloud_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup_cloud_share_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup_cloud_save_picker_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `manifest uses neutral service labels declares streak alias and zero stalkerware or internet permissions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(findManifestFile())
        doc.documentElement.normalize()

        // Verify zero active forbidden permissions (INTERNET may only appear with tools:node="remove")
        val permNodes = doc.getElementsByTagName("uses-permission")
        val activePerms = mutableListOf<String>()
        for (i in 0 until permNodes.length) {
            val attrs = permNodes.item(i).attributes
            val name = attrs.getNamedItem("android:name")?.nodeValue.orEmpty()
            val toolsNode = attrs.getNamedItem("tools:node")?.nodeValue
            if (name == "android.permission.INTERNET") {
                assertEquals("remove", toolsNode)
            }
            if (toolsNode != "remove") {
                activePerms.add(name)
            }
        }
        assertFalse(activePerms.contains("android.permission.INTERNET"))
        assertFalse(activePerms.contains("android.permission.CALL_PHONE"))
        assertFalse(activePerms.contains("android.permission.BIND_DEVICE_ADMIN"))

        // Verify allowBackup="false"
        val appEl = doc.getElementsByTagName("application").item(0)
        assertEquals("false", appEl.attributes.getNamedItem("android:allowBackup")?.nodeValue)

        // Verify .MainAliasStreaks exists
        val aliasNodes = doc.getElementsByTagName("activity-alias")
        val aliasNames = (0 until aliasNodes.length).map {
            aliasNodes.item(it).attributes.getNamedItem("android:name")?.nodeValue.orEmpty()
        }
        assertTrue("Manifest must register .MainAliasStreaks", aliasNames.contains(".MainAliasStreaks"))

        // Verify accessibility and notification listener services use neutral labels (no "SafeHer" in localized labels)
        val serviceNodes = doc.getElementsByTagName("service")
        val serviceLabels = (0 until serviceNodes.length).associate { idx ->
            val attrs = serviceNodes.item(idx).attributes
            attrs.getNamedItem("android:name")?.nodeValue.orEmpty() to
                attrs.getNamedItem("android:label")?.nodeValue.orEmpty()
        }
        assertEquals("@string/accessibility_service_label", serviceLabels[".service.SafeHerAccessibilityService"])
        assertEquals("@string/notification_listener_label", serviceLabels[".service.SafeHerNotificationListenerService"])

        val a11yLabel = context.getString(R.string.accessibility_service_label)
        val notifLabel = context.getString(R.string.notification_listener_label)
        assertFalse(a11yLabel.contains("SafeHer", ignoreCase = true))
        assertFalse(notifLabel.contains("SafeHer", ignoreCase = true))
    }
}
