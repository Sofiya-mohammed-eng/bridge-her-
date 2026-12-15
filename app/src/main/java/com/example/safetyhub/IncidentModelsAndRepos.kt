package com.example.safetyhub

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import androidx.room.withTransaction
import com.example.R
import com.example.ai.RiskLevel
import com.example.ai.ThreatCategory
import com.example.data.local.IncidentAttachmentDao
import com.example.data.local.IncidentAttachmentEntity
import com.example.data.local.IncidentRecordDao
import com.example.data.local.IncidentRecordEntity
import com.example.data.local.SafetyDatabase
import com.example.data.local.StalkingTrackerDao
import com.example.media.ImageSafetyAnalyzer
import com.example.media.ScanMediaType
import com.example.media.VideoSafetyAnalyzer
import com.example.security.ChunkedFileCrypto
import com.example.security.KeystoreCryptoManager
import com.example.security.Sha256Integrity
import com.example.security.VaultKeyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class IncidentCategory(@StringRes val labelRes: Int, val storageKey: String) {
    CYBERSTALKING(R.string.incident_cat_cyberstalking, "CYBERSTALKING"),
    ONLINE_HARASSMENT(R.string.incident_cat_harassment, "ONLINE_HARASSMENT"),
    NON_CONSENSUAL_SHARING(R.string.incident_cat_ncii, "NON_CONSENSUAL_SHARING"),
    DIGITAL_BLACKMAIL(R.string.incident_cat_blackmail, "DIGITAL_BLACKMAIL"),
    THREATS(R.string.incident_cat_threats, "THREATS"),
    DOXXING(R.string.incident_cat_doxxing, "DOXXING");

    companion object {
        fun fromStorageKey(key: String?): IncidentCategory =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) }
                ?: ONLINE_HARASSMENT

        fun fromThreatCategory(threatCategory: ThreatCategory): IncidentCategory = when (threatCategory) {
            ThreatCategory.CYBERSTALKING -> CYBERSTALKING
            ThreatCategory.BLACKMAIL -> DIGITAL_BLACKMAIL
            ThreatCategory.THREAT, ThreatCategory.COERCION -> THREATS
            ThreatCategory.DOXXING -> DOXXING
            ThreatCategory.NON_CONSENSUAL_SHARING -> NON_CONSENSUAL_SHARING
            ThreatCategory.SEXUAL_HARASSMENT,
            ThreatCategory.HARASSMENT,
            ThreatCategory.IMPERSONATION,
            ThreatCategory.MANIPULATIVE,
            ThreatCategory.UNCLEAR_HARMFUL,
            ThreatCategory.SAFE -> ONLINE_HARASSMENT
        }

        fun fromAlertCategoryLabel(label: String): IncidentCategory {
            val lower = label.lowercase()
            return when {
                lower.contains("stalk") -> CYBERSTALKING
                lower.contains("blackmail") || lower.contains("extort") -> DIGITAL_BLACKMAIL
                lower.contains("doxx") -> DOXXING
                lower.contains("threat") || lower.contains("coercion") -> THREATS
                lower.contains("non-consensual") || lower.contains("private content") -> NON_CONSENSUAL_SHARING
                else -> ONLINE_HARASSMENT
            }
        }
    }
}

enum class IncidentPlatform(@StringRes val labelRes: Int, val storageKey: String) {
    TELEGRAM(R.string.platform_telegram, "TELEGRAM"),
    WHATSAPP(R.string.platform_whatsapp, "WHATSAPP"),
    FACEBOOK(R.string.platform_facebook, "FACEBOOK"),
    INSTAGRAM(R.string.platform_instagram, "INSTAGRAM"),
    TIKTOK(R.string.platform_tiktok, "TIKTOK"),
    SMS_CALLS(R.string.platform_sms_calls, "SMS_CALLS"),
    OTHER(R.string.platform_other, "OTHER");

    companion object {
        fun fromStorageKey(key: String?): IncidentPlatform =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: OTHER

        fun fromSourceLabel(label: String?): IncidentPlatform {
            val lower = label.orEmpty().lowercase()
            return when {
                lower.contains("telegram") -> TELEGRAM
                lower.contains("whatsapp") -> WHATSAPP
                lower.contains("facebook") || lower.contains("messenger") -> FACEBOOK
                lower.contains("instagram") -> INSTAGRAM
                lower.contains("tiktok") -> TIKTOK
                lower.contains("sms") || lower.contains("call") || lower.contains("phone") -> SMS_CALLS
                else -> OTHER
            }
        }
    }
}

enum class AttachmentKind(@StringRes val labelRes: Int, val storageKey: String) {
    SCREENSHOT(R.string.attachment_kind_screenshot, "SCREENSHOT"),
    SCREEN_RECORDING_VIDEO(R.string.attachment_kind_video, "SCREEN_RECORDING_VIDEO"),
    CHAT_EXPORT(R.string.attachment_kind_chat_export, "CHAT_EXPORT"),
    OTHER_FILE(R.string.attachment_kind_other, "OTHER_FILE");

    companion object {
        fun fromStorageKey(key: String?): AttachmentKind =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: OTHER_FILE
    }
}

data class IncidentAttachmentView(
    val id: Long,
    val incidentId: Long,
    val attachmentKind: AttachmentKind,
    val originalFileName: String,
    val mimeType: String,
    val byteSize: Long,
    val sha256Hex: String,
    val isChunked: Boolean,
    val chunkCount: Int,
    val createdAt: Long
)

data class PendingAttachmentDraft(
    val localTempKey: String = UUID.randomUUID().toString(),
    val kind: AttachmentKind,
    val originalFileName: String,
    val mimeType: String,
    val byteSize: Long,
    val sha256Hex: String = "",
    val rawBytes: ByteArray? = null,
    val sourceUri: Uri? = null,
    val exceedsLargeVideoWarning: Boolean = false
)

@Serializable
data class IncidentDetailsPayload(
    val suspectUsername: String = "",
    val profileUrl: String = "",
    val phone: String = "",
    val description: String = "",
    val evidenceNotes: String = "",
    val relevantUrls: String = "",
    val externalReportReference: String = "",
    val preservedOriginalMessage: String = "",
    val aiRiskLevel: String = "",
    val aiSignals: List<String> = emptyList(),
    val screenshotNote: String = ""
)

data class IncidentRecordView(
    val id: Long,
    val incidentCode: String,
    val category: IncidentCategory,
    val platform: IncidentPlatform,
    val incidentDate: String,
    val incidentTime: String,
    val repeatedIncident: Boolean,
    val reportedToPlatform: Boolean,
    val details: IncidentDetailsPayload,
    val hasNonIntimateScreenshot: Boolean,
    val attachmentMimeType: String?,
    val screenshotSha256Hex: String? = null,
    val suspectIdentity: SuspectIdentityView? = null,
    val linkedAlertId: Long?,
    val createdAt: Long,
    val updatedAt: Long,
    val occurrenceCount: Int = 1,
    val captureTimestampMs: Long = createdAt,
    val attachments: List<IncidentAttachmentView> = emptyList()
)

data class IncidentPrefillDraft(
    val category: IncidentCategory = IncidentCategory.ONLINE_HARASSMENT,
    val platform: IncidentPlatform = IncidentPlatform.OTHER,
    val incidentDate: String = currentLocalDateString(),
    val incidentTime: String = currentLocalTimeString(),
    val suspectUsername: String = "",
    val description: String = "",
    val evidenceNotes: String = "",
    val preservedOriginalMessage: String = "",
    val aiRiskLevel: String = "",
    val aiSignals: List<String> = emptyList(),
    val repeatedIncident: Boolean = false,
    val occurrenceCount: Int = 1,
    val captureTimestampMs: Long = System.currentTimeMillis(),
    val linkedAlertId: Long? = null,
    val sourceStalkingEntryId: Long? = null,
    val showFollowUpSupportLinks: Boolean = false,
    val suspectIdentityDraft: SuspectIdentityDraftInput? = null
)

sealed interface ScreenshotCheckOutcome {
    data class SafeApproved(
        val rawBytes: ByteArray,
        val mimeType: String,
        val sha256Hex: String = Sha256Integrity.digestHex(rawBytes),
        val displayName: String = "screenshot.png"
    ) : ScreenshotCheckOutcome

    data class BlockedIntimateContent(
        val riskLevel: RiskLevel,
        val signals: List<String>
    ) : ScreenshotCheckOutcome

    data object Unreadable : ScreenshotCheckOutcome
}

sealed interface VideoCheckOutcome {
    data class SafeApproved(
        val uri: Uri,
        val displayName: String,
        val mimeType: String,
        val byteSize: Long,
        val exceedsWarningSize: Boolean
    ) : VideoCheckOutcome

    data class BlockedIntimateContent(
        val riskLevel: RiskLevel,
        val signals: List<String>
    ) : VideoCheckOutcome

    data class OversizedOrUnreadable(
        val tooLarge: Boolean,
        val byteSize: Long
    ) : VideoCheckOutcome
}

sealed interface ChatExportCheckOutcome {
    data class Ready(
        val uri: Uri,
        val displayName: String,
        val mimeType: String,
        val byteSize: Long
    ) : ChatExportCheckOutcome

    data object TooLargeOrUnreadable : ChatExportCheckOutcome
}

data class IncidentDraftInput(
    val id: Long? = null,
    val category: IncidentCategory,
    val platform: IncidentPlatform,
    val incidentDate: String,
    val incidentTime: String = "",
    val suspectUsername: String = "",
    val profileUrl: String = "",
    val phone: String = "",
    val description: String = "",
    val evidenceNotes: String = "",
    val relevantUrls: String = "",
    val repeatedIncident: Boolean = false,
    val occurrenceCount: Int = 1,
    val captureTimestampMs: Long = System.currentTimeMillis(),
    val reportedToPlatform: Boolean = false,
    val externalReportReference: String = "",
    val preservedOriginalMessage: String = "",
    val aiRiskLevel: String = "",
    val aiSignals: List<String> = emptyList(),
    val linkedAlertId: Long? = null,
    val approvedScreenshotBytes: ByteArray? = null,
    val approvedScreenshotMime: String? = null,
    val removeExistingScreenshot: Boolean = false,
    val pendingAttachmentsToAdd: List<PendingAttachmentDraft> = emptyList(),
    val attachmentIdsToRemove: List<Long> = emptyList(),
    val suspectIdentityDraft: SuspectIdentityDraftInput? = null
)

class IncidentAssistantRepository(
    private val context: Context?,
    private val incidentDao: IncidentRecordDao,
    private val cryptoManager: KeystoreCryptoManager = KeystoreCryptoManager(),
    private val imageSafetyAnalyzer: ImageSafetyAnalyzer = ImageSafetyAnalyzer(),
    private val attachmentsRootDir: File? = null,
    private val vaultKeyManager: VaultKeyManager? = null,
    private val suspectIdentityRepository: SuspectIdentityRepository? = null,
    private val incidentAttachmentDao: IncidentAttachmentDao? = null,
    private val videoSafetyAnalyzer: VideoSafetyAnalyzer = VideoSafetyAnalyzer()
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val attachmentsDir: File?
        get() = (attachmentsRootDir ?: context?.let { File(it.filesDir, "incident_attachments_enc") })?.apply {
            if (!exists()) mkdirs()
        }

    data class IncidentsLoadResult(
        val items: List<IncidentRecordView>,
        val failedCount: Int,
        val lastError: Throwable?
    )

    fun observeAllIncidents(): Flow<List<IncidentRecordView>> =
        observeIncidentsWithStatus().map { it.items }

    fun observeIncidentsWithStatus(): Flow<IncidentsLoadResult> {
        val baseFlow = incidentDao.observeAllIncidents()
        val attachmentsFlow = incidentAttachmentDao?.observeAllAttachments() ?: flowOf(emptyList())
        val suspectFlow = suspectIdentityRepository?.observeAllWithStatus()
            ?: flowOf(SuspectIdentityRepository.SuspectIdentityLoadResult(emptyMap(), 0, null))

        return combine(baseFlow, suspectFlow, attachmentsFlow) { list, suspectResult, allAttachments ->
            val byIncident = allAttachments
                .map { it.toView() }
                .groupBy { it.incidentId }
            val ok = mutableListOf<IncidentRecordView>()
            var failed = 0
            var lastErr: Throwable? = suspectResult.lastError
            for (entity in list) {
                val res = decryptEntityResult(
                    entity = entity,
                    suspectIdentity = suspectResult.map[entity.id],
                    attachments = byIncident[entity.id].orEmpty()
                )
                if (res.isSuccess) {
                    ok.add(res.getOrThrow())
                } else {
                    failed++
                    lastErr = res.exceptionOrNull()
                }
            }
            if (lastErr != null) {
                context?.let { com.example.security.DiagnosticsLogger.logError(it, "EvidenceAssistant", lastErr) }
            }
            IncidentsLoadResult(
                items = sortChronologicallyNewestFirst(ok),
                failedCount = failed + suspectResult.failedCount,
                lastError = lastErr
            )
        }
    }

    fun observeIncidentCount(): Flow<Int> = incidentDao.observeIncidentCount()

    suspend fun getIncidentById(id: Long): IncidentRecordView? = withContext(Dispatchers.IO) {
        val entity = incidentDao.getIncidentById(id) ?: return@withContext null
        val suspect = suspectIdentityRepository?.getByIncidentId(id)
        val atts = incidentAttachmentDao?.getByIncidentId(id)?.map { it.toView() }.orEmpty()
        decryptEntity(entity, suspect, atts)
    }

    suspend fun screenScreenshotUri(uri: Uri): ScreenshotCheckOutcome = withContext(Dispatchers.IO) {
        val ctx = context ?: return@withContext ScreenshotCheckOutcome.Unreadable
        val analysis = imageSafetyAnalyzer.analyzeUri(
            context = ctx,
            uri = uri,
            mediaType = ScanMediaType.SCREENSHOT
        )
        if (analysis.riskLevel == RiskLevel.HIGH ||
            analysis.riskLevel == RiskLevel.CRITICAL ||
            analysis.threatCategory == ThreatCategory.SEXUAL_HARASSMENT ||
            analysis.threatCategory == ThreatCategory.NON_CONSENSUAL_SHARING ||
            analysis.shouldBlurPreview
        ) {
            return@withContext ScreenshotCheckOutcome.BlockedIntimateContent(
                riskLevel = analysis.riskLevel,
                signals = analysis.detectedSignals
            )
        }
        val bytes = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext ScreenshotCheckOutcome.Unreadable
        if (bytes.isEmpty()) return@withContext ScreenshotCheckOutcome.Unreadable
        val mime = runCatching { ctx.contentResolver.getType(uri) }.getOrNull() ?: "image/png"
        val displayName = queryDisplayName(ctx, uri) ?: "screenshot.png"
        ScreenshotCheckOutcome.SafeApproved(
            rawBytes = bytes,
            mimeType = mime,
            sha256Hex = Sha256Integrity.digestHex(bytes),
            displayName = displayName
        )
    }

    suspend fun screenVideoUri(uri: Uri): VideoCheckOutcome = withContext(Dispatchers.IO) {
        val ctx = context ?: return@withContext VideoCheckOutcome.OversizedOrUnreadable(false, 0L)
        val size = queryFileSize(ctx, uri)
        if (size > ChunkedFileCrypto.MAX_ATTACHMENT_BYTES) {
            return@withContext VideoCheckOutcome.OversizedOrUnreadable(tooLarge = true, byteSize = size)
        }
        val canOpen = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { it.read() }
        }.getOrNull()
        if (canOpen == null || canOpen < 0) {
            return@withContext VideoCheckOutcome.OversizedOrUnreadable(tooLarge = false, byteSize = size)
        }

        val analysis = runCatching {
            videoSafetyAnalyzer.analyzeVideoWithMultilingual(
                context = ctx,
                uri = uri,
                sampleFrames = 5
            )
        }.getOrNull()

        if (analysis != null && (
                analysis.riskLevel == RiskLevel.HIGH ||
                    analysis.riskLevel == RiskLevel.CRITICAL ||
                    analysis.threatCategory == ThreatCategory.SEXUAL_HARASSMENT ||
                    analysis.threatCategory == ThreatCategory.NON_CONSENSUAL_SHARING ||
                    analysis.shouldBlurPreview
                )
        ) {
            return@withContext VideoCheckOutcome.BlockedIntimateContent(
                riskLevel = analysis.riskLevel,
                signals = analysis.detectedSignals
            )
        }

        val displayName = queryDisplayName(ctx, uri) ?: "screen_recording.mp4"
        val mime = runCatching { ctx.contentResolver.getType(uri) }.getOrNull() ?: "video/mp4"
        VideoCheckOutcome.SafeApproved(
            uri = uri,
            displayName = displayName,
            mimeType = mime,
            byteSize = size,
            exceedsWarningSize = size > ChunkedFileCrypto.LARGE_VIDEO_WARNING_BYTES
        )
    }

    suspend fun inspectChatExportUri(uri: Uri): ChatExportCheckOutcome = withContext(Dispatchers.IO) {
        val ctx = context ?: return@withContext ChatExportCheckOutcome.TooLargeOrUnreadable
        val size = queryFileSize(ctx, uri)
        if (size > ChunkedFileCrypto.MAX_ATTACHMENT_BYTES) {
            return@withContext ChatExportCheckOutcome.TooLargeOrUnreadable
        }
        val readable = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { it.read() != -1 } ?: false
        }.getOrDefault(false)
        if (!readable) return@withContext ChatExportCheckOutcome.TooLargeOrUnreadable

        val displayName = queryDisplayName(ctx, uri) ?: "chat_export.json"
        val mime = runCatching { ctx.contentResolver.getType(uri) }.getOrNull()
            ?: if (displayName.endsWith(".json", ignoreCase = true)) "application/json" else "text/plain"
        ChatExportCheckOutcome.Ready(
            uri = uri,
            displayName = displayName,
            mimeType = mime,
            byteSize = size
        )
    }

    fun screenScreenshotRgbGrid(
        argbPixels: IntArray,
        width: Int,
        height: Int,
        rawBytes: ByteArray,
        mimeType: String = "image/png"
    ): ScreenshotCheckOutcome {
        val analysis = imageSafetyAnalyzer.analyzeRgbGrid(
            argbPixels = argbPixels,
            width = width,
            height = height,
            mediaType = ScanMediaType.SCREENSHOT
        )
        return if (analysis.riskLevel == RiskLevel.HIGH ||
            analysis.riskLevel == RiskLevel.CRITICAL ||
            analysis.threatCategory == ThreatCategory.SEXUAL_HARASSMENT ||
            analysis.threatCategory == ThreatCategory.NON_CONSENSUAL_SHARING ||
            analysis.shouldBlurPreview
        ) {
            ScreenshotCheckOutcome.BlockedIntimateContent(
                riskLevel = analysis.riskLevel,
                signals = analysis.detectedSignals
            )
        } else {
            ScreenshotCheckOutcome.SafeApproved(
                rawBytes = rawBytes,
                mimeType = mimeType,
                sha256Hex = Sha256Integrity.digestHex(rawBytes)
            )
        }
    }

    private fun encryptBytes(plainBytes: ByteArray) =
        vaultKeyManager?.encryptData(plainBytes) ?: cryptoManager.encrypt(plainBytes)

    private fun decryptBytes(cipherBytes: ByteArray, iv: ByteArray, cryptoVersion: Int) =
        vaultKeyManager?.decryptData(cipherBytes, iv, cryptoVersion) ?: cryptoManager.decrypt(cipherBytes, iv)

    private fun activeCryptoVersion(): Int =
        if (vaultKeyManager != null) VaultKeyManager.CRYPTO_VERSION_DEK
        else VaultKeyManager.CRYPTO_VERSION_LEGACY_KEK

    private fun resolveDekForStreaming(): javax.crypto.SecretKey =
        vaultKeyManager?.getOrCreateDek() ?: cryptoManager.resolveKeyForTestOrSoftware()

    suspend fun saveIncident(input: IncidentDraftInput): Long = withContext(Dispatchers.IO) {
        require(input.incidentDate.isNotBlank()) { "Incident date is required." }

        val now = System.currentTimeMillis()
        val existing = input.id?.let { incidentDao.getIncidentById(it) }
        val isNciiRestricted = (input.category == IncidentCategory.NON_CONSENSUAL_SHARING)

        val payload = IncidentDetailsPayload(
            suspectUsername = input.suspectUsername.trim(),
            profileUrl = input.profileUrl.trim(),
            phone = input.phone.trim(),
            description = input.description.trim(),
            evidenceNotes = input.evidenceNotes.trim(),
            relevantUrls = input.relevantUrls.trim(),
            externalReportReference = input.externalReportReference.trim(),
            preservedOriginalMessage = input.preservedOriginalMessage,
            aiRiskLevel = input.aiRiskLevel.trim(),
            aiSignals = input.aiSignals
        )
        val payloadBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val encrypted = encryptBytes(payloadBytes)
        val encodedCipher = KeystoreCryptoManager.encodeBase64(encrypted.cipherText)

        var attachmentFileName = existing?.encryptedAttachmentFileName
        var attachmentIvHex = existing?.attachmentIvHex
        var attachmentMime = existing?.attachmentMimeType
        var screenshotSha256Hex = existing?.screenshotSha256Hex

        if ((input.removeExistingScreenshot || isNciiRestricted) && attachmentFileName != null) {
            attachmentsDir?.let { dir -> File(dir, attachmentFileName).delete() }
            attachmentFileName = null
            attachmentIvHex = null
            attachmentMime = null
            screenshotSha256Hex = null
        }

        // Zero-NCII Hard Rule 3: disallow attaching screenshots/videos on NON_CONSENSUAL_SHARING
        if (!isNciiRestricted && input.approvedScreenshotBytes != null && input.approvedScreenshotBytes.isNotEmpty()) {
            val sha256 = Sha256Integrity.digestHex(input.approvedScreenshotBytes)
            val dir = attachmentsDir
            if (dir != null) {
                if (attachmentFileName != null) {
                    File(dir, attachmentFileName).delete()
                }
                val encAtt = encryptBytes(input.approvedScreenshotBytes)
                val newName = "inc_${UUID.randomUUID()}.enc"
                File(dir, newName).writeBytes(encAtt.cipherText)
                attachmentFileName = newName
                attachmentIvHex = encAtt.ivHex()
                attachmentMime = input.approvedScreenshotMime ?: "image/png"
                screenshotSha256Hex = sha256
            } else {
                screenshotSha256Hex = sha256
            }
        }

        val incidentCode = existing?.incidentCode ?: buildIncidentCode(input.incidentDate)
        val effectiveCount = input.occurrenceCount.coerceAtLeast(1)
        val effectiveCaptureTs = existing?.captureTimestampMs?.takeIf { it > 0L }
            ?: input.captureTimestampMs.takeIf { it > 0L }
            ?: now

        val entity = IncidentRecordEntity(
            id = existing?.id ?: 0L,
            incidentCode = incidentCode,
            category = input.category.storageKey,
            platform = input.platform.storageKey,
            incidentDate = input.incidentDate.trim(),
            incidentTime = input.incidentTime.trim(),
            repeatedIncident = input.repeatedIncident || effectiveCount > 1,
            reportedToPlatform = input.reportedToPlatform,
            encryptedDetailsPayload = encodedCipher,
            payloadIvHex = encrypted.ivHex(),
            encryptedAttachmentFileName = attachmentFileName,
            attachmentIvHex = attachmentIvHex,
            attachmentMimeType = attachmentMime,
            screenshotSha256Hex = screenshotSha256Hex,
            linkedAlertId = input.linkedAlertId ?: existing?.linkedAlertId,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            cryptoVersion = activeCryptoVersion(),
            occurrenceCount = effectiveCount,
            captureTimestampMs = effectiveCaptureTs
        )

        val savedId = if (existing != null) {
            incidentDao.updateIncident(entity)
            existing.id
        } else {
            incidentDao.insertIncident(entity)
        }

        // Remove requested multi-attachments (or all image/video attachments if switched to NCII)
        val attDao = incidentAttachmentDao
        if (attDao != null) {
            val currentAtts = attDao.getByIncidentId(savedId)
            val idsToDelete = input.attachmentIdsToRemove.toMutableSet()
            if (isNciiRestricted) {
                currentAtts.filter {
                    it.attachmentKind == AttachmentKind.SCREENSHOT.storageKey ||
                        it.attachmentKind == AttachmentKind.SCREEN_RECORDING_VIDEO.storageKey
                }.forEach { idsToDelete.add(it.id) }
            }
            for (att in currentAtts.filter { it.id in idsToDelete }) {
                attachmentsDir?.let { File(it, att.encryptedFileName).delete() }
                attDao.deleteById(att.id)
            }

            // Persist new multi-attachments (streaming 1 MB chunks for videos/chat exports/large files)
            var hasChatExport = currentAtts.any {
                it.id !in idsToDelete && it.attachmentKind == AttachmentKind.CHAT_EXPORT.storageKey
            }
            for (draftAtt in input.pendingAttachmentsToAdd) {
                if (isNciiRestricted && (
                        draftAtt.kind == AttachmentKind.SCREENSHOT ||
                            draftAtt.kind == AttachmentKind.SCREEN_RECORDING_VIDEO
                        )
                ) {
                    continue
                }
                val dir = attachmentsDir ?: continue
                val destName = "att_${savedId}_${UUID.randomUUID()}.shcf"
                val destFile = File(dir, destName)
                val dek = resolveDekForStreaming()
                val streamResult = when {
                    draftAtt.rawBytes != null -> ByteArrayInputStream(draftAtt.rawBytes).use { inp ->
                        ChunkedFileCrypto.encryptStreamToFile(inp, destFile, dek)
                    }
                    draftAtt.sourceUri != null && context != null -> {
                        val opened = context.contentResolver.openInputStream(draftAtt.sourceUri)
                        if (opened == null) continue
                        opened.use { inp ->
                            ChunkedFileCrypto.encryptStreamToFile(inp, destFile, dek)
                        }
                    }
                    else -> continue
                }

                attDao.insertAttachment(
                    IncidentAttachmentEntity(
                        incidentId = savedId,
                        attachmentKind = draftAtt.kind.storageKey,
                        originalFileName = draftAtt.originalFileName,
                        mimeType = draftAtt.mimeType,
                        byteSize = streamResult.plainByteSize,
                        sha256Hex = streamResult.sha256Hex,
                        encryptedFileName = destName,
                        ivHex = "",
                        isChunked = true,
                        chunkCount = streamResult.chunkCount,
                        cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK,
                        createdAt = now
                    )
                )
                if (draftAtt.kind == AttachmentKind.CHAT_EXPORT) {
                    hasChatExport = true
                }
            }

            val suspectRepo = suspectIdentityRepository
            val suspectDraft = input.suspectIdentityDraft
            if (suspectRepo != null && suspectDraft != null) {
                val safeSuspectDraft = if (isNciiRestricted) {
                    suspectDraft.copy(
                        platform = input.platform,
                        approvedProfileScreenshotBytes = null,
                        approvedProfileScreenshotMime = null,
                        removeExistingProfileScreenshot = true,
                        chatExportAttached = suspectDraft.chatExportAttached || hasChatExport
                    )
                } else {
                    suspectDraft.copy(
                        platform = input.platform,
                        chatExportAttached = suspectDraft.chatExportAttached || hasChatExport
                    )
                }
                suspectRepo.saveForIncident(savedId, safeSuspectDraft)
            }
        } else {
            val suspectRepo = suspectIdentityRepository
            val suspectDraft = input.suspectIdentityDraft
            if (suspectRepo != null && suspectDraft != null) {
                val safeSuspectDraft = if (isNciiRestricted) {
                    suspectDraft.copy(
                        platform = input.platform,
                        approvedProfileScreenshotBytes = null,
                        approvedProfileScreenshotMime = null,
                        removeExistingProfileScreenshot = true
                    )
                } else {
                    suspectDraft.copy(platform = input.platform)
                }
                suspectRepo.saveForIncident(savedId, safeSuspectDraft)
            }
        }
        savedId
    }

    suspend fun decryptAttachmentToStream(attachmentId: Long, outputStream: OutputStream): Boolean =
        withContext(Dispatchers.IO) {
            val attDao = incidentAttachmentDao ?: return@withContext false
            val entity = attDao.getAllOnce().firstOrNull { it.id == attachmentId } ?: return@withContext false
            val dir = attachmentsDir ?: return@withContext false
            val file = File(dir, entity.encryptedFileName)
            if (!file.isFile) return@withContext false
            runCatching {
                if (entity.isChunked) {
                    ChunkedFileCrypto.decryptFileToStream(file, resolveDekForStreaming(), outputStream)
                } else {
                    val plain = decryptBytes(
                        file.readBytes(),
                        KeystoreCryptoManager.hexToBytes(entity.ivHex),
                        entity.cryptoVersion
                    )
                    outputStream.write(plain)
                    outputStream.flush()
                }
                true
            }.getOrDefault(false)
        }

    /**
     * Lossless, idempotent migration from legacy Cyberstalking Tracker rows into unified
     * Evidence Assistant incidents + Suspect Identity cards.
     */
    suspend fun migrateStalkingEntriesToIncidentsIfNeeded(
        stalkingTrackerRepository: StalkingTrackerRepository,
        stalkingDao: StalkingTrackerDao,
        database: SafetyDatabase? = null
    ): Int = withContext(Dispatchers.IO) {
        val unconverted = stalkingDao.getAllOnce().filter { it.convertedIncidentId == null }
        if (unconverted.isEmpty()) return@withContext 0

        var migratedCount = 0
        val runBlock: suspend () -> Unit = {
            for (rawEntry in unconverted) {
                val existingCheck = stalkingDao.getEntryById(rawEntry.id)
                if (existingCheck == null || existingCheck.convertedIncidentId != null) continue

                val decrypted = stalkingTrackerRepository.decryptEntity(rawEntry) ?: continue
                val extraNote = buildString {
                    append("Migrated from Cyberstalking Tracker.")
                    if (decrypted.contactedBefore) append(" Contacted before.")
                    if (decrypted.usedAnotherAccount) append(" Used another/alternate account.")
                }

                val detailsPayload = IncidentDetailsPayload(
                    suspectUsername = decrypted.username,
                    description = decrypted.description,
                    evidenceNotes = extraNote
                )
                val encryptedDetails = encryptBytes(json.encodeToString(detailsPayload).toByteArray(Charsets.UTF_8))
                val incEntity = IncidentRecordEntity(
                    incidentCode = "INC-${decrypted.dateLabel.replace("-", "").take(8)}-TRK${decrypted.id}",
                    category = IncidentCategory.CYBERSTALKING.storageKey,
                    platform = decrypted.platform.storageKey,
                    incidentDate = decrypted.dateLabel,
                    incidentTime = decrypted.timeLabel,
                    repeatedIncident = decrypted.contactedBefore || decrypted.usedAnotherAccount,
                    reportedToPlatform = false,
                    encryptedDetailsPayload = KeystoreCryptoManager.encodeBase64(encryptedDetails.cipherText),
                    payloadIvHex = encryptedDetails.ivHex(),
                    createdAt = decrypted.createdAt,
                    updatedAt = System.currentTimeMillis(),
                    cryptoVersion = activeCryptoVersion(),
                    occurrenceCount = 1,
                    captureTimestampMs = decrypted.createdAt
                )
                val newIncidentId = incidentDao.insertIncident(incEntity)

                val capturedIso = VaultKeyManager.utcIsoNow(decrypted.createdAt)
                val suspectDraft = SuspectIdentityDraftInput(
                    platform = decrypted.platform,
                    currentUsername = if (decrypted.username.isNotBlank()) {
                        CapturedFieldValue(decrypted.username, CaptureMethod.TYPED.storageKey, capturedIso)
                    } else CapturedFieldValue(),
                    callOrSmsTimestamp = if (decrypted.platform == IncidentPlatform.SMS_CALLS) {
                        CapturedFieldValue("${decrypted.dateLabel} ${decrypted.timeLabel}".trim(), CaptureMethod.TYPED.storageKey, capturedIso)
                    } else CapturedFieldValue(),
                    preservationNotes = extraNote
                )
                if (suspectDraft.toPayload().hasAnyData()) {
                    suspectIdentityRepository?.saveForIncident(newIncidentId, suspectDraft)
                }

                stalkingDao.markConvertedToIncident(decrypted.id, newIncidentId)
                migratedCount++
            }
        }

        if (database != null) {
            database.withTransaction { runBlock() }
        } else {
            runBlock()
        }
        migratedCount
    }

    suspend fun deleteIncident(id: Long) = withContext(Dispatchers.IO) {
        val existing = incidentDao.getIncidentById(id)
        if (existing?.encryptedAttachmentFileName != null) {
            attachmentsDir?.let { File(it, existing.encryptedAttachmentFileName).delete() }
        }
        incidentAttachmentDao?.getByIncidentId(id)?.forEach { att ->
            attachmentsDir?.let { File(it, att.encryptedFileName).delete() }
        }
        incidentAttachmentDao?.deleteByIncidentId(id)
        suspectIdentityRepository?.deleteByIncidentId(id)
        incidentDao.deleteIncidentById(id)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        attachmentsDir?.listFiles()?.forEach { it.delete() }
        incidentAttachmentDao?.clearAll()
        suspectIdentityRepository?.clearAll()
        incidentDao.clearAllIncidents()
    }

    suspend fun readDecryptedScreenshotBytes(entity: IncidentRecordEntity): ByteArray? = withContext(Dispatchers.IO) {
        val name = entity.encryptedAttachmentFileName ?: return@withContext null
        val ivHex = entity.attachmentIvHex ?: return@withContext null
        val dir = attachmentsDir ?: return@withContext null
        val file = File(dir, name)
        if (!file.isFile) return@withContext null
        runCatching {
            decryptBytes(file.readBytes(), KeystoreCryptoManager.hexToBytes(ivHex), entity.cryptoVersion)
        }.getOrNull()
    }

    fun decryptEntityResult(
        entity: IncidentRecordEntity,
        suspectIdentity: SuspectIdentityView? = null,
        attachments: List<IncidentAttachmentView> = emptyList()
    ): Result<IncidentRecordView> = runCatching {
        val cipherBytes = KeystoreCryptoManager.decodeBase64(entity.encryptedDetailsPayload)
        val iv = KeystoreCryptoManager.hexToBytes(entity.payloadIvHex)
        val plainBytes = decryptBytes(cipherBytes, iv, entity.cryptoVersion)
        val details = runCatching {
            json.decodeFromString<IncidentDetailsPayload>(plainBytes.toString(Charsets.UTF_8))
        }.getOrElse { IncidentDetailsPayload() }

        IncidentRecordView(
            id = entity.id,
            incidentCode = entity.incidentCode,
            category = IncidentCategory.fromStorageKey(entity.category),
            platform = IncidentPlatform.fromStorageKey(entity.platform),
            incidentDate = entity.incidentDate,
            incidentTime = entity.incidentTime,
            repeatedIncident = entity.repeatedIncident,
            reportedToPlatform = entity.reportedToPlatform,
            details = details,
            hasNonIntimateScreenshot = !entity.encryptedAttachmentFileName.isNullOrBlank(),
            attachmentMimeType = entity.attachmentMimeType,
            screenshotSha256Hex = entity.screenshotSha256Hex,
            suspectIdentity = suspectIdentity,
            linkedAlertId = entity.linkedAlertId,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            occurrenceCount = entity.occurrenceCount.coerceAtLeast(1),
            captureTimestampMs = entity.captureTimestampMs.takeIf { it > 0L } ?: entity.createdAt,
            attachments = attachments
        )
    }

    fun decryptEntity(
        entity: IncidentRecordEntity,
        suspectIdentity: SuspectIdentityView? = null,
        attachments: List<IncidentAttachmentView> = emptyList()
    ): IncidentRecordView? = decryptEntityResult(entity, suspectIdentity, attachments).getOrNull()

    private fun IncidentAttachmentEntity.toView() = IncidentAttachmentView(
        id = id,
        incidentId = incidentId,
        attachmentKind = AttachmentKind.fromStorageKey(attachmentKind),
        originalFileName = originalFileName,
        mimeType = mimeType,
        byteSize = byteSize,
        sha256Hex = sha256Hex,
        isChunked = isChunked,
        chunkCount = chunkCount,
        createdAt = createdAt
    )

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun queryFileSize(context: Context, uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
    }.getOrNull() ?: 0L

    companion object {
        fun sortChronologicallyNewestFirst(items: List<IncidentRecordView>): List<IncidentRecordView> =
            items.sortedWith(
                compareByDescending<IncidentRecordView> { it.incidentDate }
                    .thenByDescending { it.incidentTime }
                    .thenByDescending { it.createdAt }
            )

        private fun buildIncidentCode(date: String): String {
            val cleanDate = date.replace("-", "").take(8).ifBlank { "00000000" }
            val suffix = UUID.randomUUID().toString().take(5).uppercase(Locale.US)
            return "INC-$cleanDate-$suffix"
        }
    }
}

object IncidentPdfExporter {

    const val SHA256_LEGAL_HONESTY_NOTE =
        "Integrity Notice: A SHA-256 digest only checks that a saved file did not change after SafeHer stored it; it does NOT prove authenticity, origin, a crime, or an attacker's real identity."

    fun buildReportLines(incidents: List<IncidentRecordView>): List<String> {
        val generatedAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        return buildList {
            add("SafeHer Ethiopia - Local Incident Documentation Export")
            add("Generated locally on device: $generatedAt")
            add("Privacy Notice: Exported strictly at user request. Nothing is uploaded.")
            add("AI Disclaimer: Any indicators are guidance only, not proof of a crime or legal advice.")
            add(SHA256_LEGAL_HONESTY_NOTE)
            add("Total Incident Records: ${incidents.size}")
            add("------------------------------------------------------------")
            incidents.forEachIndexed { index, inc ->
                add("")
                add("${index + 1}. ${inc.incidentCode} | ${inc.category.storageKey} | ${inc.platform.storageKey}")
                add("   Incident Date & Time: ${inc.incidentDate} ${inc.incidentTime.ifBlank { "(time not specified)" }}")
                add("   Captured on Device (UTC): ${VaultKeyManager.utcIsoNow(inc.captureTimestampMs)}")
                add("   Occurrences Count: ${inc.occurrenceCount} | Repeated: ${if (inc.repeatedIncident) "Yes" else "No"} | Reported: ${if (inc.reportedToPlatform) "Yes" else "No"}")
                if (inc.details.suspectUsername.isNotBlank()) {
                    add("   Username/Handle: ${inc.details.suspectUsername}")
                }
                if (inc.details.profileUrl.isNotBlank()) {
                    add("   Profile URL: ${inc.details.profileUrl}")
                }
                if (inc.details.phone.isNotBlank()) {
                    add("   Phone: ${inc.details.phone}")
                }
                if (inc.details.externalReportReference.isNotBlank()) {
                    add("   External Report Ref: ${inc.details.externalReportReference}")
                }
                if (inc.details.aiRiskLevel.isNotBlank()) {
                    add("   Match Indicator: ${inc.details.aiRiskLevel}")
                }
                if (inc.details.preservedOriginalMessage.isNotBlank()) {
                    add("   Preserved Original Message:")
                    wrapLines(inc.details.preservedOriginalMessage, 78).forEach { add("     $it") }
                }
                if (inc.details.description.isNotBlank()) {
                    add("   Description:")
                    wrapLines(inc.details.description, 78).forEach { add("     $it") }
                }
                if (inc.details.evidenceNotes.isNotBlank()) {
                    add("   Evidence Notes:")
                    wrapLines(inc.details.evidenceNotes, 78).forEach { add("     $it") }
                }
                if (inc.details.relevantUrls.isNotBlank()) {
                    add("   Relevant URLs: ${inc.details.relevantUrls}")
                }
                if (inc.hasNonIntimateScreenshot || !inc.screenshotSha256Hex.isNullOrBlank()) {
                    add("   Primary Screenshot Attached (encrypted in app storage; not embedded in PDF)")
                    if (!inc.screenshotSha256Hex.isNullOrBlank()) {
                        add("   Primary Screenshot SHA-256: ${inc.screenshotSha256Hex}")
                    }
                }
                if (inc.attachments.isNotEmpty()) {
                    add("   -- Encrypted Attachments (${inc.attachments.size}) --")
                    inc.attachments.forEachIndexed { aIdx, att ->
                        add("     ${aIdx + 1}) [${att.attachmentKind.storageKey}] ${att.originalFileName} (${att.mimeType}, ${att.byteSize} B)")
                        add("        SHA-256: ${att.sha256Hex}")
                    }
                }
                val suspect = inc.suspectIdentity
                if (suspect != null && suspect.payload.hasAnyData()) {
                    add("   -- Suspect Identity Card (${suspect.platform.storageKey}) --")
                    fun addField(label: String, field: CapturedFieldValue) {
                        if (field.isNonBlank()) {
                            val metaParts = mutableListOf<String>()
                            if (field.howCaptured.isNotBlank()) {
                                metaParts.add("Method: ${field.howCaptured}")
                            }
                            if (field.verifiedByReopening) {
                                metaParts.add("Reopened to verify: Yes")
                            }
                            if (field.capturedAtIso.isNotBlank()) {
                                metaParts.add("Captured at: ${field.capturedAtIso}")
                            }
                            val meta = if (metaParts.isNotEmpty()) " [${metaParts.joinToString(", ")}]" else ""
                            add("     $label: ${field.value}$meta")
                        }
                    }
                    val p = suspect.payload
                    addField("Stable Numeric / Profile ID [STABLE]", p.stableNumericIdOrProfileId)
                    addField("Phone (Intl Format) [STABLE]", p.phoneNumberIntl)
                    addField("Current @Username / Handle [CAN CHANGE]", p.currentUsername)
                    addField("WhatsApp Username (if shown) [CAN CHANGE]", p.whatsappUsernameIfShown)
                    addField("Display Name [CAN CHANGE]", p.displayName)
                    addField("Profile / Share Link", p.profileOrShareLink)
                    addField("Message / Post Permalinks", p.messageOrPostLinks)
                    addField("Group / Channel Name", p.groupOrChannelName)
                    addField("Group / Channel Invite Link", p.groupInviteOrChannelLink)
                    addField("Bio / Visible Follower Count", p.bioAndFollowerCount)
                    addField("SMS / Call Carrier", p.smsCarrier)
                    addField("Call / SMS Timestamp", p.callOrSmsTimestamp)
                    if (p.instagramAboutScreenshotCaptured) {
                        add("     Instagram 'About this account' screenshot noted: Yes")
                    }
                    if (p.chatExportAttached) {
                        add("     Exported chat file attached: Yes")
                    }
                    if (p.handleHistory.isNotEmpty()) {
                        add("     Handle Change History (same stable ID/phone):")
                        p.handleHistory.forEach { hc ->
                            add("       - ${hc.changedAtIso}: ${hc.oldHandle} -> ${hc.newHandle}${if (hc.note.isNotBlank()) " (${hc.note})" else ""}")
                        }
                    }
                    if (p.preservationNotes.isNotBlank()) {
                        add("     Suspect Notes: ${p.preservationNotes}")
                    }
                    if (!suspect.screenshotSha256Hex.isNullOrBlank()) {
                        add("     Profile Screenshot SHA-256: ${suspect.screenshotSha256Hex}")
                    }
                }
            }
        }
    }

    fun exportToPdf(incidents: List<IncidentRecordView>, outputStream: OutputStream): Boolean {
        val lines = buildReportLines(incidents)
        val doc = PdfDocument()
        return try {
            val pageWidth = 595
            val pageHeight = 842
            val margin = 40f
            val lineHeight = 16f
            val linesPerPage = 44

            val titlePaint = Paint().apply {
                color = Color.BLACK
                textSize = 14f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = Color.DKGRAY
                textSize = 10.5f
            }

            val chunks = lines.chunked(linesPerPage).ifEmpty { listOf(listOf("No incidents recorded.")) }
            chunks.forEachIndexed { pageIndex, pageLines ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas: Canvas = page.canvas
                var y = margin + 12f
                pageLines.forEachIndexed { lineIdx, line ->
                    val paint = if (pageIndex == 0 && lineIdx == 0) titlePaint else bodyPaint
                    canvas.drawText(line.take(90), margin, y, paint)
                    y += lineHeight
                }
                doc.finishPage(page)
            }
            doc.writeTo(outputStream)
            outputStream.flush()
            true
        } catch (err: Throwable) {
            val isAndroidRuntime = System.getProperty("java.vm.name")
                ?.contains("Dalvik", ignoreCase = true) == true
            if (!isAndroidRuntime && (err is RuntimeException || err is UnsatisfiedLinkError)) {
                runCatching {
                    writeFallbackPdfBytes(lines, outputStream)
                    true
                }.getOrDefault(false)
            } else {
                false
            }
        } finally {
            runCatching { doc.close() }
        }
    }

    private fun writeFallbackPdfBytes(lines: List<String>, outputStream: OutputStream) {
        val escaped = lines.take(48).mapIndexed { idx, line ->
            val clean = line
                .replace("\\", "\\\\")
                .replace("(", "\\(")
                .replace(")", "\\)")
                .filter { it.code in 32..126 }
                .take(88)
            val y = 805 - (idx * 15)
            "BT /F1 9 Tf 36 $y Td ($clean) Tj ET"
        }.joinToString("\n")
        val contentBytes = escaped.toByteArray(Charsets.US_ASCII)

        val objects = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n",
            "4 0 obj\n<< /Length ${contentBytes.size} >>\nstream\n$escaped\nendstream\nendobj\n",
            "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"
        )

        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        objects.forEach { obj ->
            offsets.add(sb.length)
            sb.append(obj)
        }
        val xrefPos = sb.length
        sb.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { off -> sb.append("%010d 00000 n \n".format(off)) }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        outputStream.write(sb.toString().toByteArray(Charsets.US_ASCII))
        outputStream.flush()
    }

    private fun wrapLines(text: String, maxChars: Int): List<String> {
        val out = mutableListOf<String>()
        text.lines().forEach { paragraph ->
            if (paragraph.length <= maxChars) {
                out.add(paragraph)
            } else {
                var remaining = paragraph.trim()
                while (remaining.length > maxChars) {
                    val splitAt = remaining.lastIndexOf(' ', maxChars).let { if (it <= 10) maxChars else it }
                    out.add(remaining.substring(0, splitAt).trim())
                    remaining = remaining.substring(splitAt).trim()
                }
                if (remaining.isNotEmpty()) out.add(remaining)
            }
        }
        return out
    }
}

fun currentLocalDateString(nowMs: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))

fun currentLocalTimeString(nowMs: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("HH:mm", Locale.US).format(Date(nowMs))
