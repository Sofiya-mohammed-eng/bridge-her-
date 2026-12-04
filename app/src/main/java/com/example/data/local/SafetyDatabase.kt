package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SecurityAlertEntity::class,
        EvidenceRecordEntity::class,
        AppIntegrationEntity::class,
        IncidentRecordEntity::class,
        StalkingTrackerEntity::class,
        AllowListEntryEntity::class,
        ProtectionHealthEventEntity::class,
        SuspectIdentityEntity::class,
        SuppressedRuleEntity::class,
        IncidentAttachmentEntity::class,
        HabitItemEntity::class,
        HabitCheckinEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class SafetyDatabase : RoomDatabase() {
    abstract fun securityAlertDao(): SecurityAlertDao
    abstract fun evidenceDao(): EvidenceDao
    abstract fun appIntegrationDao(): AppIntegrationDao
    abstract fun incidentRecordDao(): IncidentRecordDao
    abstract fun incidentAttachmentDao(): IncidentAttachmentDao
    abstract fun stalkingTrackerDao(): StalkingTrackerDao
    abstract fun allowListDao(): AllowListDao
    abstract fun protectionHealthDao(): ProtectionHealthDao
    abstract fun suspectIdentityDao(): SuspectIdentityDao
    abstract fun suppressedRuleDao(): SuppressedRuleDao
    abstract fun habitTrackerDao(): HabitTrackerDao

    companion object {
        @Volatile
        private var INSTANCE: SafetyDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
                        `linkedAlertId` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `stalking_tracker_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `dateLabel` TEXT NOT NULL,
                        `timeLabel` TEXT NOT NULL,
                        `platform` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `normalizedUsername` TEXT NOT NULL,
                        `encryptedDescription` TEXT NOT NULL,
                        `descriptionIvHex` TEXT NOT NULL,
                        `contactedBefore` INTEGER NOT NULL,
                        `usedAnotherAccount` INTEGER NOT NULL,
                        `convertedIncidentId` INTEGER,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `app_integrations` ADD COLUMN `notifTextSupported` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `app_integrations` ADD COLUMN `notifPictureSupported` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_integrations` ADD COLUMN `accessibilityTextSupported` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_integrations` ADD COLUMN `galleryWatcherSupported` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_integrations` ADD COLUMN `shareSheetSupported` INTEGER NOT NULL DEFAULT 1")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `allow_list_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `entryType` TEXT NOT NULL,
                        `identifier` TEXT NOT NULL,
                        `displayLabel` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `protection_health_events` (
                        `routeKey` TEXT NOT NULL PRIMARY KEY,
                        `status` TEXT NOT NULL,
                        `lastEventAt` INTEGER NOT NULL,
                        `eventCount` INTEGER NOT NULL,
                        `lastDetail` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `evidence_records` ADD COLUMN `cryptoVersion` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `incident_records` ADD COLUMN `screenshotSha256Hex` TEXT")
                db.execSQL("ALTER TABLE `incident_records` ADD COLUMN `cryptoVersion` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `stalking_tracker_entries` ADD COLUMN `cryptoVersion` INTEGER NOT NULL DEFAULT 1")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `suspect_identities` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `incidentId` INTEGER NOT NULL,
                        `platform` TEXT NOT NULL,
                        `encryptedPayload` TEXT NOT NULL,
                        `payloadIvHex` TEXT NOT NULL,
                        `encryptedScreenshotFileName` TEXT,
                        `screenshotIvHex` TEXT,
                        `screenshotMimeType` TEXT,
                        `screenshotSha256Hex` TEXT,
                        `cryptoVersion` INTEGER NOT NULL DEFAULT 2,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`incidentId`) REFERENCES `incident_records`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_suspect_identities_incidentId` ON `suspect_identities` (`incidentId`)"
                )
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `suppressed_rules` (
                        `ruleKey` TEXT NOT NULL PRIMARY KEY,
                        `ruleType` TEXT NOT NULL,
                        `normalizedTextHash` TEXT NOT NULL,
                        `normalizedTextPreview` TEXT NOT NULL,
                        `sourcePackage` TEXT NOT NULL,
                        `senderKey` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `incident_records` ADD COLUMN `occurrenceCount` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `incident_records` ADD COLUMN `captureTimestampMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `incident_attachments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `incidentId` INTEGER NOT NULL,
                        `attachmentKind` TEXT NOT NULL,
                        `originalFileName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `byteSize` INTEGER NOT NULL,
                        `sha256Hex` TEXT NOT NULL,
                        `encryptedFileName` TEXT NOT NULL,
                        `ivHex` TEXT NOT NULL DEFAULT '',
                        `isChunked` INTEGER NOT NULL DEFAULT 0,
                        `chunkCount` INTEGER NOT NULL DEFAULT 0,
                        `cryptoVersion` INTEGER NOT NULL DEFAULT 2,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`incidentId`) REFERENCES `incident_records`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_incident_attachments_incidentId` ON `incident_attachments` (`incidentId`)"
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `habit_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `targetDaysPerWeek` INTEGER NOT NULL DEFAULT 7,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `habit_checkins` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `habitId` INTEGER NOT NULL,
                        `dateIso` TEXT NOT NULL,
                        `completedAtMs` INTEGER NOT NULL,
                        FOREIGN KEY(`habitId`) REFERENCES `habit_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_checkins_habitId_dateIso` ON `habit_checkins` (`habitId`, `dateIso`)"
                )
            }
        }

        fun getInstance(context: Context): SafetyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SafetyDatabase::class.java,
                    "safeher_local_vault.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun defaultSupportedIntegrations(): List<AppIntegrationEntity> = listOf(
            AppIntegrationEntity(
                packageName = "com.whatsapp",
                appName = "WhatsApp",
                category = "Messaging",
                isEnabled = true,
                integrationStatus = "SUPPORTED",
                supportedContentTypes = "Notification text & picture previews, Accessibility visible chat text, Saved media watcher, Share Sheet",
                requiredPermissions = "Notification Access, Accessibility (optional), Media Access (optional), Share Sheet",
                knownLimitations = "End-to-end encrypted photos/videos cannot be inspected until shown on screen (Android 11+ Accessibility) or shared to SafeHer. Inline playback in other apps cannot be intercepted; voice notes require manual Share.",
                notifTextSupported = true,
                notifPictureSupported = true,
                accessibilityTextSupported = true,
                galleryWatcherSupported = true,
                shareSheetSupported = true
            ),
            AppIntegrationEntity(
                packageName = "org.telegram.messenger",
                appName = "Telegram",
                category = "Messaging",
                isEnabled = true,
                integrationStatus = "SUPPORTED",
                supportedContentTypes = "Notification text & picture previews, Accessibility inline text & Android 11+ image shield, Saved media watcher, Share Sheet",
                requiredPermissions = "Notification Access, Accessibility (optional), Media Access (optional), Share Sheet",
                knownLimitations = "Secret Chats use FLAG_SECURE and cannot be captured or blurred inline; Share downloaded files to SafeHer. Video playback inside Telegram cannot be paused by SafeHer (thumbnail screening only on Android 11+).",
                notifTextSupported = true,
                notifPictureSupported = true,
                accessibilityTextSupported = true,
                galleryWatcherSupported = true,
                shareSheetSupported = true
            ),
            AppIntegrationEntity(
                packageName = "com.instagram.android",
                appName = "Instagram",
                category = "Social Media",
                isEnabled = true,
                integrationStatus = "PARTIAL",
                supportedContentTypes = "DM notification text, Accessibility inline DM text & Android 11+ thumbnail blur, Share Sheet",
                requiredPermissions = "Notification Access, Accessibility (optional), Share Sheet",
                knownLimitations = "Vanishing photos, Stories, and in-feed reels cannot be blocked during playback. Android <11 supports inline text warnings only (Share screenshots to SafeHer for visual check).",
                notifTextSupported = true,
                notifPictureSupported = false,
                accessibilityTextSupported = true,
                galleryWatcherSupported = false,
                shareSheetSupported = true
            ),
            AppIntegrationEntity(
                packageName = "com.zhiliaoapp.musically",
                appName = "TikTok",
                category = "Short Video & DMs",
                isEnabled = true,
                integrationStatus = "SHARE_ONLY",
                supportedContentTypes = "DM/comment notifications, User-saved videos via Gallery Watcher, Share Sheet",
                requiredPermissions = "Notification Access (DM previews), Media Access (saved videos), Share Sheet",
                knownLimitations = "TikTok in-feed video playback cannot be intercepted or blocked inside TikTok. SafeHer only checks static thumbnail previews or clips you save/share via Share Sheet.",
                notifTextSupported = true,
                notifPictureSupported = false,
                accessibilityTextSupported = false,
                galleryWatcherSupported = true,
                shareSheetSupported = true
            ),
            AppIntegrationEntity(
                packageName = "com.facebook.orca",
                appName = "Facebook Messenger",
                category = "Messaging",
                isEnabled = true,
                integrationStatus = "SUPPORTED",
                supportedContentTypes = "Notification text & picture previews, Accessibility inline text & Android 11+ thumbnail blur, Saved media watcher, Share Sheet",
                requiredPermissions = "Notification Access, Accessibility (optional), Media Access (optional), Share Sheet",
                knownLimitations = "Encrypted secret chats and floating chat heads may hide preview text; Share media directly to SafeHer anytime. Video playback inside Messenger is not controllable by SafeHer.",
                notifTextSupported = true,
                notifPictureSupported = true,
                accessibilityTextSupported = true,
                galleryWatcherSupported = true,
                shareSheetSupported = true
            ),
            AppIntegrationEntity(
                packageName = "com.google.android.apps.messaging",
                appName = "SMS Messaging",
                category = "SMS / Carrier",
                isEnabled = true,
                integrationStatus = "SUPPORTED",
                supportedContentTypes = "Incoming SMS notification text, Visible SMS thread text, MMS picture previews, Share Sheet",
                requiredPermissions = "Notification Access, Accessibility (optional) — no broad READ_SMS requested",
                knownLimitations = "OTP, Telebirr, CBE, and banking codes are skipped locally. Blocking numbers opens Android system call/SMS block settings.",
                notifTextSupported = true,
                notifPictureSupported = true,
                accessibilityTextSupported = true,
                galleryWatcherSupported = false,
                shareSheetSupported = true
            ),
            AppIntegrationEntity(
                packageName = "com.safeher.compatible.other",
                appName = "Other Compatible Apps",
                category = "General Apps",
                isEnabled = true,
                integrationStatus = "SHARE_ONLY",
                supportedContentTypes = "Any text, image, screenshot, video, or audio shared via Android Share Menu",
                requiredPermissions = "Zero special permissions (Android Share Sheet & Photo Picker)",
                knownLimitations = "SafeHer never intercepts arbitrary background apps; inspect content anytime via Android Share -> SafeHer.",
                notifTextSupported = false,
                notifPictureSupported = false,
                accessibilityTextSupported = false,
                galleryWatcherSupported = false,
                shareSheetSupported = true
            )
        )
    }
}
