package com.example.safetyhub

import android.content.Context
import androidx.annotation.StringRes
import com.example.R
import com.example.data.local.SuspectIdentityDao
import com.example.data.local.SuspectIdentityEntity
import com.example.security.KeystoreCryptoManager
import com.example.security.Sha256Integrity
import com.example.security.VaultKeyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

enum class CaptureMethod(@StringRes val labelRes: Int, val storageKey: String) {
    DESKTOP_SETTING(R.string.capture_method_desktop_setting, "DESKTOP_SETTING"),
    PAGE_SOURCE(R.string.capture_method_page_source, "PAGE_SOURCE"),
    LINK(R.string.capture_method_link, "LINK"),
    CHAT_EXPORT(R.string.capture_method_chat_export, "CHAT_EXPORT"),
    PHONE_NUMBER(R.string.capture_method_phone_number, "PHONE_NUMBER"),
    OTHER(R.string.capture_method_other, "OTHER"),

    // Legacy methods preserved for backward compatibility
    TYPED(R.string.capture_method_typed, "TYPED"),
    PASTED_FROM_LINK(R.string.capture_method_pasted_link, "PASTED_FROM_LINK"),
    FROM_EXPORT(R.string.capture_method_export, "FROM_EXPORT");

    companion object {
        val userSelectable: List<CaptureMethod> = listOf(
            DESKTOP_SETTING,
            PAGE_SOURCE,
            LINK,
            CHAT_EXPORT,
            PHONE_NUMBER,
            OTHER
        )

        fun fromStorageKey(key: String?): CaptureMethod =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: OTHER
    }
}

@Serializable
data class CapturedFieldValue(
    val value: String = "",
    val howCaptured: String = "OTHER",
    val capturedAtIso: String = "",
    val verifiedByReopening: Boolean = false
) {
    fun isNonBlank(): Boolean = value.isNotBlank()
}

@Serializable
data class HandleChangeRecord(
    val oldHandle: String,
    val newHandle: String,
    val changedAtIso: String,
    val note: String = ""
)

@Serializable
data class SuspectIdentityPayload(
    val platform: String = "OTHER",
    val stableNumericIdOrProfileId: CapturedFieldValue = CapturedFieldValue(),
    val phoneNumberIntl: CapturedFieldValue = CapturedFieldValue(),
    val currentUsername: CapturedFieldValue = CapturedFieldValue(),
    val displayName: CapturedFieldValue = CapturedFieldValue(),
    val profileOrShareLink: CapturedFieldValue = CapturedFieldValue(),
    val messageOrPostLinks: CapturedFieldValue = CapturedFieldValue(),
    val groupOrChannelName: CapturedFieldValue = CapturedFieldValue(),
    val groupInviteOrChannelLink: CapturedFieldValue = CapturedFieldValue(),
    val bioAndFollowerCount: CapturedFieldValue = CapturedFieldValue(),
    val callOrSmsTimestamp: CapturedFieldValue = CapturedFieldValue(),
    val smsCarrier: CapturedFieldValue = CapturedFieldValue(),
    val whatsappUsernameIfShown: CapturedFieldValue = CapturedFieldValue(),
    val instagramAboutScreenshotCaptured: Boolean = false,
    val chatExportAttached: Boolean = false,
    val tiktokWeakerEvidenceAcknowledged: Boolean = false,
    val handleHistory: List<HandleChangeRecord> = emptyList(),
    val preservationNotes: String = ""
) {
    fun hasAnyData(): Boolean = listOf(
        stableNumericIdOrProfileId,
        phoneNumberIntl,
        currentUsername,
        displayName,
        profileOrShareLink,
        messageOrPostLinks,
        groupOrChannelName,
        groupInviteOrChannelLink,
        bioAndFollowerCount,
        callOrSmsTimestamp,
        smsCarrier,
        whatsappUsernameIfShown
    ).any { it.isNonBlank() } ||
        instagramAboutScreenshotCaptured ||
        chatExportAttached ||
        handleHistory.isNotEmpty() ||
        preservationNotes.isNotBlank()
}

data class SuspectIdentityView(
    val id: Long,
    val incidentId: Long,
    val platform: IncidentPlatform,
    val payload: SuspectIdentityPayload,
    val hasProfileScreenshot: Boolean,
    val screenshotMimeType: String?,
    val screenshotSha256Hex: String?,
    val createdAt: Long,
    val updatedAt: Long
)

data class SuspectIdentityDraftInput(
    val platform: IncidentPlatform,
    val stableNumericIdOrProfileId: CapturedFieldValue = CapturedFieldValue(),
    val phoneNumberIntl: CapturedFieldValue = CapturedFieldValue(),
    val currentUsername: CapturedFieldValue = CapturedFieldValue(),
    val displayName: CapturedFieldValue = CapturedFieldValue(),
    val profileOrShareLink: CapturedFieldValue = CapturedFieldValue(),
    val messageOrPostLinks: CapturedFieldValue = CapturedFieldValue(),
    val groupOrChannelName: CapturedFieldValue = CapturedFieldValue(),
    val groupInviteOrChannelLink: CapturedFieldValue = CapturedFieldValue(),
    val bioAndFollowerCount: CapturedFieldValue = CapturedFieldValue(),
    val callOrSmsTimestamp: CapturedFieldValue = CapturedFieldValue(),
    val smsCarrier: CapturedFieldValue = CapturedFieldValue(),
    val whatsappUsernameIfShown: CapturedFieldValue = CapturedFieldValue(),
    val instagramAboutScreenshotCaptured: Boolean = false,
    val chatExportAttached: Boolean = false,
    val tiktokWeakerEvidenceAcknowledged: Boolean = false,
    val handleHistory: List<HandleChangeRecord> = emptyList(),
    val preservationNotes: String = "",
    val approvedProfileScreenshotBytes: ByteArray? = null,
    val approvedProfileScreenshotMime: String? = null,
    val removeExistingProfileScreenshot: Boolean = false
) {
    fun toPayload(): SuspectIdentityPayload = SuspectIdentityPayload(
        platform = platform.storageKey,
        stableNumericIdOrProfileId = normalizeField(stableNumericIdOrProfileId),
        phoneNumberIntl = normalizeField(phoneNumberIntl),
        currentUsername = normalizeField(currentUsername),
        displayName = normalizeField(displayName),
        profileOrShareLink = normalizeField(profileOrShareLink),
        messageOrPostLinks = normalizeField(messageOrPostLinks),
        groupOrChannelName = normalizeField(groupOrChannelName),
        groupInviteOrChannelLink = normalizeField(groupInviteOrChannelLink),
        bioAndFollowerCount = normalizeField(bioAndFollowerCount),
        callOrSmsTimestamp = normalizeField(callOrSmsTimestamp),
        smsCarrier = normalizeField(smsCarrier),
        whatsappUsernameIfShown = normalizeField(whatsappUsernameIfShown),
        instagramAboutScreenshotCaptured = instagramAboutScreenshotCaptured,
        chatExportAttached = chatExportAttached,
        tiktokWeakerEvidenceAcknowledged = tiktokWeakerEvidenceAcknowledged,
        handleHistory = handleHistory,
        preservationNotes = preservationNotes.trim()
    )

    companion object {
        private fun normalizeField(field: CapturedFieldValue): CapturedFieldValue {
            val clean = field.value.trim()
            if (clean.isBlank()) return CapturedFieldValue()
            return field.copy(
                value = clean,
                howCaptured = CaptureMethod.fromStorageKey(field.howCaptured).storageKey,
                capturedAtIso = field.capturedAtIso.ifBlank { VaultKeyManager.utcIsoNow() }
            )
        }

        fun fromView(view: SuspectIdentityView): SuspectIdentityDraftInput = SuspectIdentityDraftInput(
            platform = view.platform,
            stableNumericIdOrProfileId = view.payload.stableNumericIdOrProfileId,
            phoneNumberIntl = view.payload.phoneNumberIntl,
            currentUsername = view.payload.currentUsername,
            displayName = view.payload.displayName,
            profileOrShareLink = view.payload.profileOrShareLink,
            messageOrPostLinks = view.payload.messageOrPostLinks,
            groupOrChannelName = view.payload.groupOrChannelName,
            groupInviteOrChannelLink = view.payload.groupInviteOrChannelLink,
            bioAndFollowerCount = view.payload.bioAndFollowerCount,
            callOrSmsTimestamp = view.payload.callOrSmsTimestamp,
            smsCarrier = view.payload.smsCarrier,
            whatsappUsernameIfShown = view.payload.whatsappUsernameIfShown,
            instagramAboutScreenshotCaptured = view.payload.instagramAboutScreenshotCaptured,
            chatExportAttached = view.payload.chatExportAttached,
            tiktokWeakerEvidenceAcknowledged = view.payload.tiktokWeakerEvidenceAcknowledged,
            handleHistory = view.payload.handleHistory,
            preservationNotes = view.payload.preservationNotes
        )

        /**
         * Records a handle/username change on the SAME stable numeric ID / phone identity,
         * keeping prior handles with timestamps.
         */
        fun recordHandleChange(
            current: SuspectIdentityDraftInput,
            newHandle: String,
            note: String = "",
            nowIso: String = VaultKeyManager.utcIsoNow()
        ): SuspectIdentityDraftInput {
            val trimmedNew = newHandle.trim()
            if (trimmedNew.isBlank()) return current
            val oldHandle = current.currentUsername.value.trim()
            val updatedHistory = if (oldHandle.isNotBlank() && !oldHandle.equals(trimmedNew, ignoreCase = false)) {
                current.handleHistory + HandleChangeRecord(
                    oldHandle = oldHandle,
                    newHandle = trimmedNew,
                    changedAtIso = nowIso,
                    note = note.trim()
                )
            } else if (oldHandle.isBlank()) {
                current.handleHistory + HandleChangeRecord(
                    oldHandle = "(unknown prior handle)",
                    newHandle = trimmedNew,
                    changedAtIso = nowIso,
                    note = note.trim()
                )
            } else {
                current.handleHistory
            }
            return current.copy(
                currentUsername = CapturedFieldValue(
                    value = trimmedNew,
                    howCaptured = CaptureMethod.TYPED.storageKey,
                    capturedAtIso = nowIso
                ),
                handleHistory = updatedHistory
            )
        }
    }
}

object SuspectChecklistHelper {
    @StringRes
    fun checklistStepsFor(platform: IncidentPlatform): List<Int> = when (platform) {
        IncidentPlatform.TELEGRAM -> listOf(
            R.string.suspect_guide_tg_1,
            R.string.suspect_guide_tg_2,
            R.string.suspect_guide_tg_3
        )
        IncidentPlatform.WHATSAPP -> listOf(
            R.string.suspect_guide_wa_1,
            R.string.suspect_guide_wa_2
        )
        IncidentPlatform.FACEBOOK -> listOf(
            R.string.suspect_guide_fb_1,
            R.string.suspect_guide_fb_2
        )
        IncidentPlatform.INSTAGRAM -> listOf(
            R.string.suspect_guide_ig_1,
            R.string.suspect_guide_ig_2
        )
        IncidentPlatform.TIKTOK -> listOf(
            R.string.suspect_guide_tt_1,
            R.string.suspect_guide_tt_2
        )
        IncidentPlatform.SMS_CALLS -> listOf(
            R.string.suspect_guide_sms_1,
            R.string.suspect_guide_sms_2
        )
        IncidentPlatform.OTHER -> listOf(
            R.string.suspect_guide_other_1,
            R.string.suspect_guide_other_2
        )
    }
}

class SuspectIdentityRepository(
    private val context: Context?,
    private val suspectDao: SuspectIdentityDao,
    private val cryptoManager: KeystoreCryptoManager = KeystoreCryptoManager(),
    private val vaultKeyManager: VaultKeyManager? = null,
    private val attachmentsRootDir: File? = null
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val attachmentsDir: File?
        get() = (attachmentsRootDir ?: context?.let { File(it.filesDir, "suspect_attachments_enc") })?.apply {
            if (!exists()) mkdirs()
        }

    data class SuspectIdentityLoadResult(
        val map: Map<Long, SuspectIdentityView>,
        val failedCount: Int,
        val lastError: Throwable?
    )

    fun observeAll(): Flow<Map<Long, SuspectIdentityView>> =
        suspectDao.observeAll().map { entities ->
            entities.mapNotNull(::decryptEntity).associateBy { it.incidentId }
        }

    fun observeAllWithStatus(): Flow<SuspectIdentityLoadResult> =
        suspectDao.observeAll().map { entities ->
            val ok = linkedMapOf<Long, SuspectIdentityView>()
            var failed = 0
            var lastErr: Throwable? = null
            for (entity in entities) {
                val res = decryptEntityResult(entity)
                if (res.isSuccess) {
                    val view = res.getOrThrow()
                    ok[view.incidentId] = view
                } else {
                    failed++
                    lastErr = res.exceptionOrNull()
                }
            }
            if (lastErr != null) {
                context?.let { com.example.security.DiagnosticsLogger.logError(it, "SuspectIdentity", lastErr) }
            }
            SuspectIdentityLoadResult(map = ok, failedCount = failed, lastError = lastErr)
        }

    suspend fun getByIncidentId(incidentId: Long): SuspectIdentityView? = withContext(Dispatchers.IO) {
        suspectDao.getByIncidentId(incidentId)?.let(::decryptEntity)
    }

    suspend fun getAllOnce(): List<SuspectIdentityView> = withContext(Dispatchers.IO) {
        suspectDao.getAllOnce().mapNotNull(::decryptEntity)
    }

    suspend fun saveForIncident(incidentId: Long, draft: SuspectIdentityDraftInput): Long? =
        withContext(Dispatchers.IO) {
            val payload = draft.toPayload()
            val existing = suspectDao.getByIncidentId(incidentId)

            if (!payload.hasAnyData() &&
                draft.approvedProfileScreenshotBytes == null &&
                (existing?.encryptedScreenshotFileName == null || draft.removeExistingProfileScreenshot)
            ) {
                if (existing != null) {
                    existing.encryptedScreenshotFileName?.let { f ->
                        attachmentsDir?.let { File(it, f).delete() }
                    }
                    suspectDao.deleteByIncidentId(incidentId)
                }
                return@withContext null
            }

            val now = System.currentTimeMillis()
            val plainBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
            val encrypted = encryptBytes(plainBytes)
            val cipherBase64 = KeystoreCryptoManager.encodeBase64(encrypted.cipherText)

            var screenshotFileName = existing?.encryptedScreenshotFileName
            var screenshotIvHex = existing?.screenshotIvHex
            var screenshotMime = existing?.screenshotMimeType
            var screenshotSha256 = existing?.screenshotSha256Hex

            if (draft.removeExistingProfileScreenshot && screenshotFileName != null) {
                attachmentsDir?.let { File(it, screenshotFileName).delete() }
                screenshotFileName = null
                screenshotIvHex = null
                screenshotMime = null
                screenshotSha256 = null
            }

            if (draft.approvedProfileScreenshotBytes != null && draft.approvedProfileScreenshotBytes.isNotEmpty()) {
                val sha256 = Sha256Integrity.digestHex(draft.approvedProfileScreenshotBytes)
                val dir = attachmentsDir
                if (dir != null) {
                    if (screenshotFileName != null) {
                        File(dir, screenshotFileName).delete()
                    }
                    val encShot = encryptBytes(draft.approvedProfileScreenshotBytes)
                    val newName = "sus_${UUID.randomUUID()}.enc"
                    File(dir, newName).writeBytes(encShot.cipherText)
                    screenshotFileName = newName
                    screenshotIvHex = encShot.ivHex()
                    screenshotMime = draft.approvedProfileScreenshotMime ?: "image/png"
                    screenshotSha256 = sha256
                } else {
                    screenshotSha256 = sha256
                }
            }

            val entity = SuspectIdentityEntity(
                id = existing?.id ?: 0L,
                incidentId = incidentId,
                platform = draft.platform.storageKey,
                encryptedPayload = cipherBase64,
                payloadIvHex = encrypted.ivHex(),
                encryptedScreenshotFileName = screenshotFileName,
                screenshotIvHex = screenshotIvHex,
                screenshotMimeType = screenshotMime,
                screenshotSha256Hex = screenshotSha256,
                cryptoVersion = currentCryptoVersion(),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            suspectDao.upsert(entity)
        }

    suspend fun deleteByIncidentId(incidentId: Long) = withContext(Dispatchers.IO) {
        val existing = suspectDao.getByIncidentId(incidentId)
        existing?.encryptedScreenshotFileName?.let { file ->
            attachmentsDir?.let { File(it, file).delete() }
        }
        suspectDao.deleteByIncidentId(incidentId)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        attachmentsDir?.listFiles()?.forEach { it.delete() }
        suspectDao.clearAll()
    }

    suspend fun readDecryptedScreenshotBytes(entity: SuspectIdentityEntity): ByteArray? = withContext(Dispatchers.IO) {
        val name = entity.encryptedScreenshotFileName ?: return@withContext null
        val ivHex = entity.screenshotIvHex ?: return@withContext null
        val dir = attachmentsDir ?: return@withContext null
        val file = File(dir, name)
        if (!file.isFile) return@withContext null
        runCatching {
            decryptBytes(file.readBytes(), KeystoreCryptoManager.hexToBytes(ivHex), entity.cryptoVersion)
        }.getOrNull()
    }

    fun decryptEntityResult(entity: SuspectIdentityEntity): Result<SuspectIdentityView> = runCatching {
        val cipherBytes = KeystoreCryptoManager.decodeBase64(entity.encryptedPayload)
        val iv = KeystoreCryptoManager.hexToBytes(entity.payloadIvHex)
        val plainBytes = decryptBytes(cipherBytes, iv, entity.cryptoVersion)
        val payload = runCatching {
            json.decodeFromString<SuspectIdentityPayload>(plainBytes.toString(Charsets.UTF_8))
        }.getOrElse { SuspectIdentityPayload(platform = entity.platform) }

        SuspectIdentityView(
            id = entity.id,
            incidentId = entity.incidentId,
            platform = IncidentPlatform.fromStorageKey(entity.platform),
            payload = payload,
            hasProfileScreenshot = !entity.encryptedScreenshotFileName.isNullOrBlank(),
            screenshotMimeType = entity.screenshotMimeType,
            screenshotSha256Hex = entity.screenshotSha256Hex,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }

    fun decryptEntity(entity: SuspectIdentityEntity): SuspectIdentityView? =
        decryptEntityResult(entity).getOrNull()

    private fun currentCryptoVersion(): Int =
        if (vaultKeyManager != null) VaultKeyManager.CRYPTO_VERSION_DEK else VaultKeyManager.CRYPTO_VERSION_LEGACY_KEK

    private fun encryptBytes(plainBytes: ByteArray) =
        vaultKeyManager?.encryptData(plainBytes) ?: cryptoManager.encrypt(plainBytes)

    private fun decryptBytes(cipherBytes: ByteArray, iv: ByteArray, cryptoVersion: Int) =
        vaultKeyManager?.decryptData(cipherBytes, iv, cryptoVersion) ?: cryptoManager.decrypt(cipherBytes, iv)
}
