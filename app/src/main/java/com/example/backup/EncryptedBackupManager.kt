package com.example.backup

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.EvidenceRecordEntity
import com.example.data.local.IncidentRecordEntity
import com.example.data.local.SafetyDatabase
import com.example.data.local.StalkingTrackerEntity
import com.example.data.local.SuspectIdentityEntity
import com.example.data.preferences.PrivacyPreferencesRepository
import com.example.evidence.EvidenceVaultRepository
import com.example.safetyhub.IncidentAssistantRepository
import com.example.safetyhub.SuspectIdentityPayload
import com.example.safetyhub.SuspectIdentityRepository
import com.example.security.KeystoreCryptoManager
import com.example.security.Sha256Integrity
import com.example.security.VaultKeyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import javax.crypto.SecretKey

enum class RestoreMode {
    MERGE,
    REPLACE
}

@Serializable
data class BackupFileHeader(
    val magic: String = EncryptedBackupManager.MAGIC_STRING,
    val formatVersion: Int = EncryptedBackupManager.FORMAT_VERSION,
    val kdfAlgorithm: String = PassphraseKdfManager.KDF_ALGORITHM,
    val kdfIterations: Int = PassphraseKdfManager.DEFAULT_ITERATIONS,
    val saltBase64: String,
    val wrappedDekCipherBase64: String,
    val wrappedDekIvHex: String,
    val payloadIvHex: String,
    val payloadSha256Hex: String,
    val createdAtIso: String,
    val incidentCount: Int,
    val suspectIdentityCount: Int,
    val stalkingEntryCount: Int,
    val evidenceCount: Int
)

@Serializable
data class BackupAttachmentMetaItem(
    val attachmentKind: String,
    val originalFileName: String,
    val mimeType: String,
    val byteSize: Long,
    val sha256Hex: String,
    val nonIntimateContentBase64: String? = null,
    val createdAt: Long
)

@Serializable
data class BackupIncidentItem(
    val originalId: Long,
    val incidentCode: String,
    val category: String,
    val platform: String,
    val incidentDate: String,
    val incidentTime: String,
    val repeatedIncident: Boolean,
    val reportedToPlatform: Boolean,
    val detailsJson: String,
    val nonIntimateScreenshotBase64: String? = null,
    val attachmentMimeType: String? = null,
    val screenshotSha256Hex: String? = null,
    val linkedAlertId: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val occurrenceCount: Int = 1,
    val captureTimestampMs: Long = 0L,
    val attachments: List<BackupAttachmentMetaItem> = emptyList()
)

@Serializable
data class BackupSuspectIdentityItem(
    val originalIncidentId: Long,
    val platform: String,
    val payload: SuspectIdentityPayload,
    val nonIntimateScreenshotBase64: String? = null,
    val screenshotMimeType: String? = null,
    val screenshotSha256Hex: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupStalkingTrackerItem(
    val timestampMs: Long,
    val dateLabel: String,
    val timeLabel: String,
    val platform: String,
    val username: String,
    val normalizedUsername: String,
    val descriptionPlain: String,
    val contactedBefore: Boolean,
    val usedAnotherAccount: Boolean,
    val createdAt: Long
)

@Serializable
data class BackupEvidenceItem(
    val id: String,
    val referenceNumber: String,
    val alertId: Long?,
    val sourceAppName: String,
    val senderInfo: String,
    val category: String,
    val riskLevel: String,
    val summaryText: String,
    val payloadJson: String,
    val nonIntimateAttachmentBase64: String? = null,
    val attachmentMimeType: String? = null,
    val sha256IntegrityHash: String,
    val createdAt: Long,
    val expiresAt: Long? = null
)

@Serializable
data class BackupSafeSettings(
    val selectedLanguage: String,
    val autoLanguageDetection: Boolean,
    val manualEngineLanguage: String,
    val autoDeleteRetentionDays: Int,
    val hideHighRiskNotifications: Boolean,
    val floatingOverlayEnabled: Boolean,
    val discreetNotificationsEnabled: Boolean,
    val backupReminderEnabled: Boolean,
    val backupReminderThreshold: Int
)

@Serializable
data class BackupPayload(
    val createdAtIso: String,
    val incidents: List<BackupIncidentItem>,
    val suspectIdentities: List<BackupSuspectIdentityItem>,
    val stalkingEntries: List<BackupStalkingTrackerItem>,
    val evidenceItems: List<BackupEvidenceItem>,
    val safeSettings: BackupSafeSettings
)

data class BackupPreviewSummary(
    val createdAtIso: String,
    val formatVersion: Int,
    val kdfIterations: Int,
    val incidentCount: Int,
    val suspectIdentityCount: Int,
    val stalkingEntryCount: Int,
    val evidenceCount: Int,
    val sha256Verified: Boolean
)

sealed interface BackupInspectResult {
    data class Success(
        val summary: BackupPreviewSummary,
        val payload: BackupPayload,
        val restoredDek: SecretKey
    ) : BackupInspectResult

    data class Failure(val reason: String) : BackupInspectResult
}

data class RestoreApplyResult(
    val incidentsRestored: Int,
    val suspectIdentitiesRestored: Int,
    val stalkingEntriesRestored: Int,
    val evidenceRestored: Int
)

/**
 * Creates and restores encrypted `.shbak` local backups without network/cloud usage.
 *
 * Security design:
 * - File header (formatVersion, KDF params, salt, wrapped DEK, payload SHA-256, counts) is
 *   authenticated as AES-256-GCM AAD on the payload ciphertext.
 * - Fresh random 12-byte IV for every encrypted blob (wrapped DEK, payload, restored local blobs).
 * - Never includes Vault PIN hashes/salts, recovery passphrases, Keystore material, or intimate media.
 */
class EncryptedBackupManager(
    private val context: Context,
    private val database: SafetyDatabase,
    private val preferencesRepository: PrivacyPreferencesRepository,
    private val vaultKeyManager: VaultKeyManager,
    private val passphraseKdfManager: PassphraseKdfManager,
    private val evidenceVaultRepository: EvidenceVaultRepository,
    private val incidentAssistantRepository: IncidentAssistantRepository,
    private val suspectIdentityRepository: SuspectIdentityRepository,
    private val stalkingTrackerRepository: com.example.safetyhub.StalkingTrackerRepository,
    private val vaultDir: File = File(context.filesDir, "vault_encrypted"),
    private val incidentAttachmentsDir: File = File(context.filesDir, "incident_attachments_enc"),
    private val suspectAttachmentsDir: File = File(context.filesDir, "suspect_attachments_enc")
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun createEncryptedBackupBytes(
        passphrase: CharArray,
        iterations: Int = PassphraseKdfManager.DEFAULT_ITERATIONS
    ): ByteArray = withContext(Dispatchers.IO) {
        val validation = PassphraseKdfManager.validatePassphrase(passphrase.concatToString())
        require(validation.isValid) { "Recovery passphrase does not meet minimum strength requirements." }
        require(iterations >= PassphraseKdfManager.MIN_ITERATIONS) {
            "PBKDF2 iterations must be at least ${PassphraseKdfManager.MIN_ITERATIONS}."
        }

        val nowIso = VaultKeyManager.utcIsoNow()
        val settings = preferencesRepository.settingsFlow.first()

        // Gather incidents + approved non-intimate screenshots (excluding NCII categories)
        val rawIncidents = database.incidentRecordDao().getAllOnce()
        val rawAttachmentsByIncident = database.incidentAttachmentDao().getAllOnce().groupBy { it.incidentId }
        val dek = vaultKeyManager.getOrCreateDek()
        val incidentItems = rawIncidents.mapNotNull { entity ->
            val detailsPlain = runCatching {
                vaultKeyManager.decryptData(
                    KeystoreCryptoManager.decodeBase64(entity.encryptedDetailsPayload),
                    KeystoreCryptoManager.hexToBytes(entity.payloadIvHex),
                    entity.cryptoVersion
                ).toString(Charsets.UTF_8)
            }.getOrNull() ?: return@mapNotNull null

            val isNcii = isNciiRestrictedCategory(entity.category)
            val attBytes = if (!isNcii) incidentAssistantRepository.readDecryptedScreenshotBytes(entity) else null
            val multiAtts = rawAttachmentsByIncident[entity.id].orEmpty().map { att ->
                val isVisual = att.attachmentKind == "SCREENSHOT" || att.attachmentKind == "SCREEN_RECORDING_VIDEO"
                val inlineBase64 = if (!isNcii && !(isVisual && att.attachmentKind == "SCREEN_RECORDING_VIDEO") && att.byteSize <= 2L * 1024L * 1024L) {
                    val f = File(incidentAttachmentsDir, att.encryptedFileName)
                    if (f.isFile && att.isChunked) {
                        runCatching {
                            val baos = ByteArrayOutputStream()
                            com.example.security.ChunkedFileCrypto.decryptFileToStream(f, dek, baos)
                            KeystoreCryptoManager.encodeBase64(baos.toByteArray())
                        }.getOrNull()
                    } else null
                } else null

                BackupAttachmentMetaItem(
                    attachmentKind = att.attachmentKind,
                    originalFileName = att.originalFileName,
                    mimeType = att.mimeType,
                    byteSize = att.byteSize,
                    sha256Hex = att.sha256Hex,
                    nonIntimateContentBase64 = inlineBase64,
                    createdAt = att.createdAt
                )
            }

            BackupIncidentItem(
                originalId = entity.id,
                incidentCode = entity.incidentCode,
                category = entity.category,
                platform = entity.platform,
                incidentDate = entity.incidentDate,
                incidentTime = entity.incidentTime,
                repeatedIncident = entity.repeatedIncident,
                reportedToPlatform = entity.reportedToPlatform,
                detailsJson = detailsPlain,
                nonIntimateScreenshotBase64 = attBytes?.let(KeystoreCryptoManager::encodeBase64),
                attachmentMimeType = if (attBytes != null) entity.attachmentMimeType else null,
                screenshotSha256Hex = if (attBytes != null) entity.screenshotSha256Hex else null,
                linkedAlertId = entity.linkedAlertId,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                occurrenceCount = entity.occurrenceCount.coerceAtLeast(1),
                captureTimestampMs = entity.captureTimestampMs,
                attachments = multiAtts
            )
        }

        // Gather suspect identities
        val rawSuspects = database.suspectIdentityDao().getAllOnce()
        val suspectItems = rawSuspects.mapNotNull { entity ->
            val view = suspectIdentityRepository.decryptEntity(entity) ?: return@mapNotNull null
            val linkedInc = rawIncidents.firstOrNull { it.id == entity.incidentId }
            val isNcii = linkedInc != null && isNciiRestrictedCategory(linkedInc.category)
            val attBytes = if (!isNcii) suspectIdentityRepository.readDecryptedScreenshotBytes(entity) else null
            BackupSuspectIdentityItem(
                originalIncidentId = entity.incidentId,
                platform = entity.platform,
                payload = view.payload,
                nonIntimateScreenshotBase64 = attBytes?.let(KeystoreCryptoManager::encodeBase64),
                screenshotMimeType = if (attBytes != null) entity.screenshotMimeType else null,
                screenshotSha256Hex = if (attBytes != null) entity.screenshotSha256Hex else null,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt
            )
        }

        // Gather stalking tracker entries
        val trackerItems = database.stalkingTrackerDao().getAllOnce().mapNotNull { entity ->
            val view = stalkingTrackerRepository.decryptEntity(entity) ?: return@mapNotNull null
            BackupStalkingTrackerItem(
                timestampMs = entity.timestampMs,
                dateLabel = entity.dateLabel,
                timeLabel = entity.timeLabel,
                platform = entity.platform,
                username = entity.username,
                normalizedUsername = entity.normalizedUsername,
                descriptionPlain = view.description,
                contactedBefore = entity.contactedBefore,
                usedAnotherAccount = entity.usedAnotherAccount,
                createdAt = entity.createdAt
            )
        }

        // Gather vault evidence items (non-intimate attachments only; Zero-NCII enforced)
        val evidenceItems = database.evidenceDao().getAllOnce().mapNotNull { entity ->
            val payloadFile = File(vaultDir, entity.encryptedPayloadFileName)
            if (!payloadFile.isFile) return@mapNotNull null
            val payloadPlain = runCatching {
                vaultKeyManager.decryptData(
                    payloadFile.readBytes(),
                    KeystoreCryptoManager.hexToBytes(entity.payloadIvHex),
                    entity.cryptoVersion
                ).toString(Charsets.UTF_8)
            }.getOrNull() ?: return@mapNotNull null

            val isNcii = isNciiRestrictedCategory(entity.category)
            val attBytes = if (!isNcii && entity.encryptedAttachmentFileName != null && entity.attachmentIvHex != null) {
                val f = File(vaultDir, entity.encryptedAttachmentFileName)
                if (f.isFile) {
                    runCatching {
                        vaultKeyManager.decryptData(
                            f.readBytes(),
                            KeystoreCryptoManager.hexToBytes(entity.attachmentIvHex),
                            entity.cryptoVersion
                        )
                    }.getOrNull()
                } else null
            } else null

            BackupEvidenceItem(
                id = entity.id,
                referenceNumber = entity.referenceNumber,
                alertId = entity.alertId,
                sourceAppName = entity.sourceAppName,
                senderInfo = entity.senderInfo,
                category = entity.category,
                riskLevel = entity.riskLevel,
                summaryText = entity.summaryText,
                payloadJson = payloadPlain,
                nonIntimateAttachmentBase64 = attBytes?.let(KeystoreCryptoManager::encodeBase64),
                attachmentMimeType = if (attBytes != null) entity.attachmentMimeType else null,
                sha256IntegrityHash = entity.sha256IntegrityHash,
                createdAt = entity.createdAt,
                expiresAt = entity.expiresAt
            )
        }

        val backupPayload = BackupPayload(
            createdAtIso = nowIso,
            incidents = incidentItems,
            suspectIdentities = suspectItems,
            stalkingEntries = trackerItems,
            evidenceItems = evidenceItems,
            safeSettings = BackupSafeSettings(
                selectedLanguage = settings.selectedLanguage.storageKey,
                autoLanguageDetection = settings.autoLanguageDetection,
                manualEngineLanguage = settings.manualEngineLanguage.storageKey,
                autoDeleteRetentionDays = settings.autoDeleteRetentionDays,
                hideHighRiskNotifications = settings.hideHighRiskNotifications,
                floatingOverlayEnabled = settings.floatingOverlayEnabled,
                discreetNotificationsEnabled = settings.discreetNotificationsEnabled,
                backupReminderEnabled = settings.backupReminderEnabled,
                backupReminderThreshold = settings.backupReminderThreshold
            )
        )

        val payloadBytes = json.encodeToString(backupPayload).toByteArray(Charsets.UTF_8)
        val payloadSha256Hex = Sha256Integrity.digestHex(payloadBytes)

        val (salt, wrappedDekBlob, usedIterations) = passphraseKdfManager.wrapActiveDekForBackup(
            passphrase = passphrase,
            iterations = iterations
        )
        val rawDekBytes = vaultKeyManager.exportRawDekCopy()
        try {
            val dek = javax.crypto.spec.SecretKeySpec(rawDekBytes, "AES")
            // Pre-generate fresh payload IV via encryptWithKey after building canonical header bytes with payloadIvHex!
            // Wait: encryptWithKey generates a fresh random IV, or we can supply a fresh random IV directly so header contains payloadIvHex BEFORE encrypting with headerBytes as AAD!
            val payloadIv = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
            val header = BackupFileHeader(
                magic = MAGIC_STRING,
                formatVersion = FORMAT_VERSION,
                kdfAlgorithm = PassphraseKdfManager.KDF_ALGORITHM,
                kdfIterations = usedIterations,
                saltBase64 = KeystoreCryptoManager.encodeBase64(salt),
                wrappedDekCipherBase64 = KeystoreCryptoManager.encodeBase64(wrappedDekBlob.cipherText),
                wrappedDekIvHex = wrappedDekBlob.ivHex(),
                payloadIvHex = payloadIv.joinToString("") { "%02x".format(it) },
                payloadSha256Hex = payloadSha256Hex,
                createdAtIso = nowIso,
                incidentCount = incidentItems.size,
                suspectIdentityCount = suspectItems.size,
                stalkingEntryCount = trackerItems.size,
                evidenceCount = evidenceItems.size
            )
            val headerBytes = json.encodeToString(header).toByteArray(Charsets.UTF_8)

            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                javax.crypto.Cipher.ENCRYPT_MODE,
                dek,
                javax.crypto.spec.GCMParameterSpec(128, payloadIv)
            )
            cipher.updateAAD(headerBytes)
            val payloadCipherText = cipher.doFinal(payloadBytes)

            val out = ByteArrayOutputStream()
            out.write(MAGIC_BYTES)
            out.write(ByteBuffer.allocate(4).putInt(headerBytes.size).array())
            out.write(headerBytes)
            out.write(payloadCipherText)
            out.toByteArray()
        } finally {
            rawDekBytes.fill(0)
        }
    }

    suspend fun inspectBackupBytes(
        backupBytes: ByteArray,
        passphrase: CharArray
    ): BackupInspectResult = withContext(Dispatchers.IO) {
        if (passphrase.isEmpty()) {
            return@withContext BackupInspectResult.Failure("Recovery passphrase is required.")
        }
        return@withContext runCatching {
            require(backupBytes.size > 12) { "Backup file is too short or corrupted." }
            val magicSlice = backupBytes.copyOfRange(0, 4)
            require(magicSlice.contentEquals(MAGIC_BYTES)) { "Not a valid SafeHer .shbak backup file." }

            val headerLen = ByteBuffer.wrap(backupBytes, 4, 4).int
            require(headerLen in 20..(1024 * 1024)) { "Invalid backup header length." }
            require(backupBytes.size > 8 + headerLen) { "Truncated backup file." }

            val headerBytes = backupBytes.copyOfRange(8, 8 + headerLen)
            val payloadCipherText = backupBytes.copyOfRange(8 + headerLen, backupBytes.size)
            val header = json.decodeFromString<BackupFileHeader>(headerBytes.toString(Charsets.UTF_8))

            require(header.magic == MAGIC_STRING) { "Invalid backup header magic." }
            require(header.formatVersion == FORMAT_VERSION) { "Unsupported backup format version (${header.formatVersion})." }
            require(header.kdfAlgorithm == PassphraseKdfManager.KDF_ALGORITHM) { "Unsupported KDF algorithm." }
            require(header.kdfIterations >= PassphraseKdfManager.MIN_ITERATIONS) { "Unsupported KDF iteration count." }

            val salt = KeystoreCryptoManager.decodeBase64(header.saltBase64)
            val wrappedDekCipher = KeystoreCryptoManager.decodeBase64(header.wrappedDekCipherBase64)
            val wrappedDekIv = KeystoreCryptoManager.hexToBytes(header.wrappedDekIvHex)

            val dek = passphraseKdfManager.unwrapDekFromBackup(
                passphrase = passphrase,
                salt = salt,
                iterations = header.kdfIterations,
                wrappedDekCipherText = wrappedDekCipher,
                wrappedDekIv = wrappedDekIv
            )

            val payloadIv = KeystoreCryptoManager.hexToBytes(header.payloadIvHex)
            val plainPayloadBytes = KeystoreCryptoManager.decryptWithKey(
                key = dek,
                cipherText = payloadCipherText,
                iv = payloadIv,
                aad = headerBytes
            )

            val shaOk = Sha256Integrity.verify(header.payloadSha256Hex, plainPayloadBytes)
            require(shaOk) { "Backup SHA-256 integrity verification failed." }

            val payload = json.decodeFromString<BackupPayload>(plainPayloadBytes.toString(Charsets.UTF_8))
            require(payload.incidents.size == header.incidentCount) { "Incident count mismatch in backup header." }
            require(payload.suspectIdentities.size == header.suspectIdentityCount) { "Suspect count mismatch in backup header." }
            require(payload.stalkingEntries.size == header.stalkingEntryCount) { "Tracker count mismatch in backup header." }
            require(payload.evidenceItems.size == header.evidenceCount) { "Evidence count mismatch in backup header." }

            val summary = BackupPreviewSummary(
                createdAtIso = header.createdAtIso,
                formatVersion = header.formatVersion,
                kdfIterations = header.kdfIterations,
                incidentCount = payload.incidents.size,
                suspectIdentityCount = payload.suspectIdentities.size,
                stalkingEntryCount = payload.stalkingEntries.size,
                evidenceCount = payload.evidenceItems.size,
                sha256Verified = true
            )
            BackupInspectResult.Success(
                summary = summary,
                payload = payload,
                restoredDek = dek
            )
        }.getOrElse { err ->
            BackupInspectResult.Failure(err.message ?: "Incorrect recovery passphrase or corrupted/tampered backup.")
        }
    }

    suspend fun applyRestore(
        inspected: BackupInspectResult.Success,
        mode: RestoreMode
    ): RestoreApplyResult = withContext(Dispatchers.IO) {
        val payload = inspected.payload

        // Ensure restored DEK is wrapped under THIS device's Keystore KEK cleanly on Replace,
        // or keep active DEK on Merge and re-encrypt restored items with active DEK.
        if (mode == RestoreMode.REPLACE) {
            vaultKeyManager.replaceDekAfterRestore(inspected.restoredDek)
        } else {
            vaultKeyManager.getOrCreateDek()
        }

        vaultDir.mkdirs()
        incidentAttachmentsDir.mkdirs()
        suspectAttachmentsDir.mkdirs()

        val incDao = database.incidentRecordDao()
        val incAttDao = database.incidentAttachmentDao()
        val suspectDao = database.suspectIdentityDao()
        val trackerDao = database.stalkingTrackerDao()
        val evDao = database.evidenceDao()

        var incCount = 0
        var suspectCount = 0
        var trackerCount = 0
        var evCount = 0

        database.withTransaction {
            if (mode == RestoreMode.REPLACE) {
                suspectDao.clearAll()
                incAttDao.clearAll()
                incDao.clearAllIncidents()
                trackerDao.clearAllEntries()
                evDao.clearAllEvidence()
                vaultDir.listFiles()?.forEach { it.delete() }
                incidentAttachmentsDir.listFiles()?.forEach { it.delete() }
                suspectAttachmentsDir.listFiles()?.forEach { it.delete() }
            }

            val existingCodes = incDao.getAllOnce().map { it.incidentCode }.toMutableSet()
            val incidentIdMap = mutableMapOf<Long, Long>()
            val activeDek = vaultKeyManager.getOrCreateDek()

            for (item in payload.incidents) {
                if (mode == RestoreMode.MERGE && existingCodes.contains(item.incidentCode)) {
                    val match = incDao.getAllOnce().firstOrNull { it.incidentCode == item.incidentCode }
                    if (match != null) incidentIdMap[item.originalId] = match.id
                    continue
                }
                val encDetails = vaultKeyManager.encryptData(item.detailsJson.toByteArray(Charsets.UTF_8))
                val isNcii = isNciiRestrictedCategory(item.category)
                var attName: String? = null
                var attIv: String? = null
                var attMime: String? = null
                var attSha: String? = null

                if (!isNcii && !item.nonIntimateScreenshotBase64.isNullOrBlank()) {
                    val rawAtt = runCatching {
                        KeystoreCryptoManager.decodeBase64(item.nonIntimateScreenshotBase64)
                    }.getOrNull()
                    if (rawAtt != null && rawAtt.isNotEmpty()) {
                        val encAtt = vaultKeyManager.encryptData(rawAtt)
                        attName = "inc_${UUID.randomUUID()}.enc"
                        File(incidentAttachmentsDir, attName).writeBytes(encAtt.cipherText)
                        attIv = encAtt.ivHex()
                        attMime = item.attachmentMimeType ?: "image/png"
                        attSha = item.screenshotSha256Hex ?: Sha256Integrity.digestHex(rawAtt)
                    }
                }

                val entity = IncidentRecordEntity(
                    id = 0L,
                    incidentCode = item.incidentCode,
                    category = item.category,
                    platform = item.platform,
                    incidentDate = item.incidentDate,
                    incidentTime = item.incidentTime,
                    repeatedIncident = item.repeatedIncident,
                    reportedToPlatform = item.reportedToPlatform,
                    encryptedDetailsPayload = KeystoreCryptoManager.encodeBase64(encDetails.cipherText),
                    payloadIvHex = encDetails.ivHex(),
                    encryptedAttachmentFileName = attName,
                    attachmentIvHex = attIv,
                    attachmentMimeType = attMime,
                    screenshotSha256Hex = attSha,
                    linkedAlertId = item.linkedAlertId,
                    createdAt = item.createdAt,
                    updatedAt = item.updatedAt,
                    cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK,
                    occurrenceCount = item.occurrenceCount.coerceAtLeast(1),
                    captureTimestampMs = item.captureTimestampMs
                )
                val newId = incDao.insertIncident(entity)
                for (attMeta in item.attachments) {
                    val isVisual = attMeta.attachmentKind == "SCREENSHOT" || attMeta.attachmentKind == "SCREEN_RECORDING_VIDEO"
                    if (isNcii && isVisual) continue
                    val rawBytes = if (!attMeta.nonIntimateContentBase64.isNullOrBlank()) {
                        runCatching { KeystoreCryptoManager.decodeBase64(attMeta.nonIntimateContentBase64) }.getOrNull()
                    } else null
                    if (rawBytes != null && rawBytes.isNotEmpty()) {
                        val destName = "att_${newId}_${UUID.randomUUID()}.shcf"
                        val chunkRes = java.io.ByteArrayInputStream(rawBytes).use { inp ->
                            com.example.security.ChunkedFileCrypto.encryptStreamToFile(
                                inp,
                                File(incidentAttachmentsDir, destName),
                                activeDek
                            )
                        }
                        incAttDao.insertAttachment(
                            com.example.data.local.IncidentAttachmentEntity(
                                incidentId = newId,
                                attachmentKind = attMeta.attachmentKind,
                                originalFileName = attMeta.originalFileName,
                                mimeType = attMeta.mimeType,
                                byteSize = chunkRes.plainByteSize,
                                sha256Hex = chunkRes.sha256Hex,
                                encryptedFileName = destName,
                                isChunked = true,
                                chunkCount = chunkRes.chunkCount,
                                cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK,
                                createdAt = attMeta.createdAt
                            )
                        )
                    }
                }
                incidentIdMap[item.originalId] = newId
                existingCodes.add(item.incidentCode)
                incCount++
            }

            for (s in payload.suspectIdentities) {
                val targetIncidentId = incidentIdMap[s.originalIncidentId] ?: continue
                if (mode == RestoreMode.MERGE && suspectDao.getByIncidentId(targetIncidentId) != null) {
                    continue
                }
                val linkedInc = incDao.getIncidentById(targetIncidentId)
                val isNcii = linkedInc != null && isNciiRestrictedCategory(linkedInc.category)

                val plainPayloadBytes = json.encodeToString(s.payload).toByteArray(Charsets.UTF_8)
                val encPayload = vaultKeyManager.encryptData(plainPayloadBytes)

                var shotName: String? = null
                var shotIv: String? = null
                var shotMime: String? = null
                var shotSha: String? = null
                if (!isNcii && !s.nonIntimateScreenshotBase64.isNullOrBlank()) {
                    val rawShot = runCatching {
                        KeystoreCryptoManager.decodeBase64(s.nonIntimateScreenshotBase64)
                    }.getOrNull()
                    if (rawShot != null && rawShot.isNotEmpty()) {
                        val encShot = vaultKeyManager.encryptData(rawShot)
                        shotName = "sus_${UUID.randomUUID()}.enc"
                        File(suspectAttachmentsDir, shotName).writeBytes(encShot.cipherText)
                        shotIv = encShot.ivHex()
                        shotMime = s.screenshotMimeType ?: "image/png"
                        shotSha = s.screenshotSha256Hex ?: Sha256Integrity.digestHex(rawShot)
                    }
                }

                suspectDao.upsert(
                    SuspectIdentityEntity(
                        id = 0L,
                        incidentId = targetIncidentId,
                        platform = s.platform,
                        encryptedPayload = KeystoreCryptoManager.encodeBase64(encPayload.cipherText),
                        payloadIvHex = encPayload.ivHex(),
                        encryptedScreenshotFileName = shotName,
                        screenshotIvHex = shotIv,
                        screenshotMimeType = shotMime,
                        screenshotSha256Hex = shotSha,
                        cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK,
                        createdAt = s.createdAt,
                        updatedAt = s.updatedAt
                    )
                )
                suspectCount++
            }

            val existingTrackers = trackerDao.getAllOnce()
                .map { Triple(it.timestampMs, it.platform, it.normalizedUsername) }
                .toMutableSet()
            for (tr in payload.stalkingEntries) {
                val key = Triple(tr.timestampMs, tr.platform, tr.normalizedUsername)
                if (mode == RestoreMode.MERGE && existingTrackers.contains(key)) continue
                val encDesc = vaultKeyManager.encryptData(tr.descriptionPlain.toByteArray(Charsets.UTF_8))
                trackerDao.insertEntry(
                    StalkingTrackerEntity(
                        id = 0L,
                        timestampMs = tr.timestampMs,
                        dateLabel = tr.dateLabel,
                        timeLabel = tr.timeLabel,
                        platform = tr.platform,
                        username = tr.username,
                        normalizedUsername = tr.normalizedUsername,
                        encryptedDescription = KeystoreCryptoManager.encodeBase64(encDesc.cipherText),
                        descriptionIvHex = encDesc.ivHex(),
                        contactedBefore = tr.contactedBefore,
                        usedAnotherAccount = tr.usedAnotherAccount,
                        convertedIncidentId = null,
                        createdAt = tr.createdAt,
                        cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK
                    )
                )
                existingTrackers.add(key)
                trackerCount++
            }

            val existingEvidenceIds = evDao.getAllOnce().map { it.id }.toMutableSet()
            for (ev in payload.evidenceItems) {
                if (mode == RestoreMode.MERGE && existingEvidenceIds.contains(ev.id)) continue
                val payloadBytes = ev.payloadJson.toByteArray(Charsets.UTF_8)
                val encPayload = vaultKeyManager.encryptData(payloadBytes)
                val payloadFileName = "ev_${ev.id}.enc"
                File(vaultDir, payloadFileName).writeBytes(encPayload.cipherText)

                val isNcii = isNciiRestrictedCategory(ev.category)
                var attFileName: String? = null
                var attIvHex: String? = null
                var attMime: String? = null
                if (!isNcii && !ev.nonIntimateAttachmentBase64.isNullOrBlank()) {
                    val rawAtt = runCatching {
                        KeystoreCryptoManager.decodeBase64(ev.nonIntimateAttachmentBase64)
                    }.getOrNull()
                    if (rawAtt != null && rawAtt.isNotEmpty()) {
                        val encAtt = vaultKeyManager.encryptData(rawAtt)
                        attFileName = "att_${ev.id}.enc"
                        File(vaultDir, attFileName).writeBytes(encAtt.cipherText)
                        attIvHex = encAtt.ivHex()
                        attMime = ev.attachmentMimeType
                    }
                }

                evDao.insertEvidence(
                    EvidenceRecordEntity(
                        id = ev.id,
                        referenceNumber = ev.referenceNumber,
                        alertId = ev.alertId,
                        sourceAppName = ev.sourceAppName,
                        senderInfo = ev.senderInfo,
                        category = ev.category,
                        riskLevel = ev.riskLevel,
                        summaryText = ev.summaryText,
                        encryptedPayloadFileName = payloadFileName,
                        encryptedAttachmentFileName = attFileName,
                        attachmentMimeType = attMime,
                        sha256IntegrityHash = ev.sha256IntegrityHash,
                        payloadIvHex = encPayload.ivHex(),
                        attachmentIvHex = attIvHex,
                        createdAt = ev.createdAt,
                        expiresAt = ev.expiresAt,
                        cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK
                    )
                )
                existingEvidenceIds.add(ev.id)
                evCount++
            }
        }

        preferencesRepository.applySafeRestoredSettings(
            selectedLanguage = payload.safeSettings.selectedLanguage,
            autoLanguageDetection = payload.safeSettings.autoLanguageDetection,
            manualEngineLanguage = payload.safeSettings.manualEngineLanguage,
            autoDeleteRetentionDays = payload.safeSettings.autoDeleteRetentionDays,
            hideHighRiskNotifications = payload.safeSettings.hideHighRiskNotifications,
            floatingOverlayEnabled = payload.safeSettings.floatingOverlayEnabled,
            discreetNotificationsEnabled = payload.safeSettings.discreetNotificationsEnabled,
            backupReminderEnabled = payload.safeSettings.backupReminderEnabled,
            backupReminderThreshold = payload.safeSettings.backupReminderThreshold
        )

        RestoreApplyResult(
            incidentsRestored = incCount,
            suspectIdentitiesRestored = suspectCount,
            stalkingEntriesRestored = trackerCount,
            evidenceRestored = evCount
        )
    }

    companion object {
        const val MAGIC_STRING = "SHBK"
        val MAGIC_BYTES = MAGIC_STRING.toByteArray(Charsets.US_ASCII)
        const val FORMAT_VERSION = 1

        fun defaultBackupFileName(dateStr: String): String = "safeher-backup-$dateStr.shbak"

        fun isNciiRestrictedCategory(category: String): Boolean {
            val lower = category.lowercase()
            return lower.contains("non-consensual") ||
                lower.contains("non_consensual") ||
                lower.contains("ncii") ||
                lower.contains("sexual")
        }
    }
}
