package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "security_alerts")
data class SecurityAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceAppPackage: String,
    val sourceAppName: String,
    val senderLabel: String,
    val contentPreview: String,
    val contentType: String,
    val threatCategory: String,
    val riskLevel: String,
    val confidenceScore: Float,
    val detectedLanguage: String,
    val explanation: String,
    val warningSignalsSerialized: String,
    val recommendedActionsSerialized: String,
    val isUncertain: Boolean,
    val userFeedbackStatus: String = "PENDING", // PENDING, REPORTED, BLOCKED, IGNORED, PROCEEDED, FALSE_POSITIVE, SAVED_EVIDENCE
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "evidence_records")
data class EvidenceRecordEntity(
    @PrimaryKey val id: String,
    val referenceNumber: String,
    val alertId: Long?,
    val sourceAppName: String,
    val senderInfo: String,
    val category: String,
    val riskLevel: String,
    val summaryText: String,
    val encryptedPayloadFileName: String,
    val encryptedAttachmentFileName: String? = null,
    val attachmentMimeType: String? = null,
    val sha256IntegrityHash: String,
    val payloadIvHex: String,
    val attachmentIvHex: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long? = null,
    val cryptoVersion: Int = 2
)

@Entity(tableName = "app_integrations")
data class AppIntegrationEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val category: String,
    val isEnabled: Boolean,
    val integrationStatus: String, // SUPPORTED, PARTIAL, SHARE_ONLY
    val supportedContentTypes: String,
    val requiredPermissions: String,
    val knownLimitations: String,
    val lastScannedAt: Long? = null,
    val notifTextSupported: Boolean = true,
    val notifPictureSupported: Boolean = false,
    val accessibilityTextSupported: Boolean = false,
    val galleryWatcherSupported: Boolean = false,
    val shareSheetSupported: Boolean = true
)

@Entity(tableName = "incident_records")
data class IncidentRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val incidentCode: String,
    val category: String,
    val platform: String,
    val incidentDate: String, // yyyy-MM-dd
    val incidentTime: String, // HH:mm (optional)
    val repeatedIncident: Boolean = false,
    val reportedToPlatform: Boolean = false,
    val encryptedDetailsPayload: String, // Base64 AES-256-GCM encrypted JSON
    val payloadIvHex: String,
    val encryptedAttachmentFileName: String? = null,
    val attachmentIvHex: String? = null,
    val attachmentMimeType: String? = null,
    val screenshotSha256Hex: String? = null,
    val linkedAlertId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val cryptoVersion: Int = 2,
    val occurrenceCount: Int = 1,
    val captureTimestampMs: Long = 0L
)

@Entity(
    tableName = "incident_attachments",
    foreignKeys = [
        androidx.room.ForeignKey(
            entity = IncidentRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["incidentId"],
            onDelete = androidx.room.ForeignKey.CASCADE
        )
    ],
    indices = [androidx.room.Index(value = ["incidentId"])]
)
data class IncidentAttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val incidentId: Long,
    val attachmentKind: String, // SCREENSHOT, SCREEN_RECORDING_VIDEO, CHAT_EXPORT, OTHER_FILE
    val originalFileName: String,
    val mimeType: String,
    val byteSize: Long,
    val sha256Hex: String,
    val encryptedFileName: String,
    val ivHex: String = "",
    val isChunked: Boolean = false,
    val chunkCount: Int = 0,
    val cryptoVersion: Int = 2,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "suspect_identities",
    foreignKeys = [
        androidx.room.ForeignKey(
            entity = IncidentRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["incidentId"],
            onDelete = androidx.room.ForeignKey.CASCADE
        )
    ],
    indices = [androidx.room.Index(value = ["incidentId"], unique = true)]
)
data class SuspectIdentityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val incidentId: Long,
    val platform: String,
    val encryptedPayload: String, // Base64 AES-256-GCM encrypted JSON of SuspectIdentityPayload
    val payloadIvHex: String,
    val encryptedScreenshotFileName: String? = null,
    val screenshotIvHex: String? = null,
    val screenshotMimeType: String? = null,
    val screenshotSha256Hex: String? = null,
    val cryptoVersion: Int = 2,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "stalking_tracker_entries")
data class StalkingTrackerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val dateLabel: String, // yyyy-MM-dd
    val timeLabel: String, // HH:mm
    val platform: String,
    val username: String,
    val normalizedUsername: String,
    val encryptedDescription: String, // Base64 AES-256-GCM ciphertext
    val descriptionIvHex: String,
    val contactedBefore: Boolean = false,
    val usedAnotherAccount: Boolean = false,
    val convertedIncidentId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val cryptoVersion: Int = 2
)

@Entity(tableName = "allow_list_entries")
data class AllowListEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entryType: String, // "APP" or "CONTACT"
    val identifier: String,
    val displayLabel: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "protection_health_events")
data class ProtectionHealthEventEntity(
    @PrimaryKey val routeKey: String, // notification, accessibility, gallery_watcher, share_sheet, screen_check
    val status: String, // ACTIVE, IDLE, REVOKED, PAUSED, ERROR
    val lastEventAt: Long = 0L,
    val eventCount: Int = 0,
    val lastDetail: String = ""
)

@Entity(tableName = "suppressed_rules")
data class SuppressedRuleEntity(
    @PrimaryKey val ruleKey: String, // "PHRASE:<sha256>" or "SENDER:<pkg>|<normalizedSender>"
    val ruleType: String, // "PHRASE" or "SENDER"
    val normalizedTextHash: String,
    val normalizedTextPreview: String,
    val sourcePackage: String = "",
    val senderKey: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "habit_items")
data class HabitItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val targetDaysPerWeek: Int = 7,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "habit_checkins",
    foreignKeys = [
        ForeignKey(
            entity = HabitItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["habitId", "dateIso"], unique = true)]
)
data class HabitCheckinEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val habitId: Long,
    val dateIso: String, // yyyy-MM-dd
    val completedAtMs: Long = System.currentTimeMillis()
)


