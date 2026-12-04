package com.example.evidence

import android.content.Context
import android.net.Uri
import com.example.data.local.EvidenceDao
import com.example.data.local.EvidenceRecordEntity
import com.example.data.local.SecurityAlertDao
import com.example.data.preferences.PrivacyPreferencesRepository
import com.example.security.KeystoreCryptoManager
import com.example.security.Sha256Integrity
import com.example.security.VaultKeyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Serializable
data class EvidencePayloadBundle(
    val referenceNumber: String,
    val createdAtIso: String,
    val sourceAppName: String,
    val senderInfo: String,
    val messageText: String,
    val threatCategory: String,
    val riskLevel: String,
    val confidenceScore: Float,
    val aiExplanation: String,
    val detectedSignals: List<String>,
    val userNotes: String
)

data class DecryptedEvidenceView(
    val record: EvidenceRecordEntity,
    val payload: EvidencePayloadBundle,
    val integrityVerified: Boolean,
    val attachmentBytes: ByteArray? = null
)

sealed interface EvidenceDecryptOutcome {
    data class Success(val view: DecryptedEvidenceView) : EvidenceDecryptOutcome
    data class Failure(val reason: String, val cause: Throwable? = null) : EvidenceDecryptOutcome
}

class EvidenceVaultRepository(
    private val context: Context,
    private val evidenceDao: EvidenceDao,
    private val alertDao: SecurityAlertDao,
    private val preferencesRepository: PrivacyPreferencesRepository,
    private val cryptoManager: KeystoreCryptoManager = KeystoreCryptoManager(),
    private val vaultKeyManager: VaultKeyManager? = null
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    private val vaultDir: File
        get() = File(context.filesDir, "vault_encrypted").apply {
            if (!exists()) mkdirs()
        }

    fun observeAllEvidence(): Flow<List<EvidenceRecordEntity>> = evidenceDao.observeAllEvidence()

    fun observeEvidenceCount(): Flow<Int> = evidenceDao.observeEvidenceCount()

    fun isKeystoreActive(): Boolean = vaultKeyManager?.isKeystoreActive() ?: cryptoManager.isKeystoreActive()

    fun getKeystoreError(): Throwable? =
        vaultKeyManager?.kekCryptoManager?.getKeystoreError() ?: cryptoManager.getKeystoreError()

    private fun encryptBytes(plainBytes: ByteArray) =
        vaultKeyManager?.encryptData(plainBytes) ?: cryptoManager.encrypt(plainBytes)

    private fun decryptBytes(cipherBytes: ByteArray, iv: ByteArray, cryptoVersion: Int) =
        vaultKeyManager?.decryptData(cipherBytes, iv, cryptoVersion) ?: cryptoManager.decrypt(cipherBytes, iv)

    private fun activeCryptoVersion(): Int =
        if (vaultKeyManager != null) VaultKeyManager.CRYPTO_VERSION_DEK else VaultKeyManager.CRYPTO_VERSION_LEGACY_KEK

    suspend fun createEncryptedEvidence(
        alertId: Long?,
        sourceAppName: String,
        senderInfo: String,
        messageText: String,
        threatCategory: String,
        riskLevel: String,
        confidenceScore: Float,
        aiExplanation: String,
        detectedSignals: List<String>,
        userNotes: String = "",
        attachmentUri: Uri? = null,
        attachmentRawBytes: ByteArray? = null,
        attachmentMimeType: String? = null,
        retentionDays: Int = 90,
        excludeMediaAttachmentBytes: Boolean = false
    ): EvidenceRecordEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val refDate = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
        val refSuffix = id.take(6).uppercase(Locale.US)
        val referenceNumber = "SH-ETH-$refDate-$refSuffix"
        val createdAtIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date(now))

        val nciiRestricted = excludeMediaAttachmentBytes ||
            threatCategory.contains("Non-Consensual", ignoreCase = true) ||
            threatCategory.equals("NON_CONSENSUAL_SHARING", ignoreCase = true)

        val safeNotes = if (nciiRestricted && (attachmentUri != null || attachmentRawBytes != null)) {
            buildString {
                if (userNotes.isNotBlank()) {
                    append(userNotes)
                    append("\n")
                }
                append("[Zero-NCII Policy] Intimate media bytes excluded from storage; only metadata, URLs/preview, sender, timestamp, and AI summary preserved.")
            }
        } else {
            userNotes
        }

        val payload = EvidencePayloadBundle(
            referenceNumber = referenceNumber,
            createdAtIso = createdAtIso,
            sourceAppName = sourceAppName,
            senderInfo = senderInfo.ifBlank { "Unknown / Hidden Sender" },
            messageText = messageText,
            threatCategory = threatCategory,
            riskLevel = riskLevel,
            confidenceScore = confidenceScore,
            aiExplanation = aiExplanation,
            detectedSignals = detectedSignals,
            userNotes = safeNotes
        )

        val payloadBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val encryptedPayload = encryptBytes(payloadBytes)
        val payloadFileName = "ev_$id.enc"
        File(vaultDir, payloadFileName).writeBytes(encryptedPayload.cipherText)

        val resolvedAttachmentBytes: ByteArray? = if (nciiRestricted) {
            null
        } else {
            attachmentRawBytes ?: attachmentUri?.let { uri ->
                try {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } catch (_: Throwable) {
                    null
                }
            }
        }

        var attachmentFileName: String? = null
        var attachmentIvHex: String? = null
        val resolvedMime = if (nciiRestricted) {
            null
        } else {
            attachmentMimeType ?: attachmentUri?.let {
                runCatching { context.contentResolver.getType(it) }.getOrNull()
            }
        }

        if (resolvedAttachmentBytes != null && resolvedAttachmentBytes.isNotEmpty()) {
            val encryptedAttachment = encryptBytes(resolvedAttachmentBytes)
            attachmentFileName = "att_$id.enc"
            attachmentIvHex = encryptedAttachment.ivHex()
            File(vaultDir, attachmentFileName).writeBytes(encryptedAttachment.cipherText)
        }

        val sha256Hash = if (resolvedAttachmentBytes != null) {
            Sha256Integrity.digestHex(payloadBytes, resolvedAttachmentBytes)
        } else {
            Sha256Integrity.digestHex(payloadBytes)
        }

        val expiresAt = if (retentionDays > 0) {
            now + retentionDays.toLong() * 24L * 60L * 60L * 1000L
        } else {
            null
        }

        val record = EvidenceRecordEntity(
            id = id,
            referenceNumber = referenceNumber,
            alertId = alertId,
            sourceAppName = sourceAppName,
            senderInfo = senderInfo.ifBlank { "Unknown / Hidden Sender" },
            category = threatCategory,
            riskLevel = riskLevel,
            summaryText = messageText.take(120).ifBlank { aiExplanation.take(120) },
            encryptedPayloadFileName = payloadFileName,
            encryptedAttachmentFileName = attachmentFileName,
            attachmentMimeType = resolvedMime,
            sha256IntegrityHash = sha256Hash,
            payloadIvHex = encryptedPayload.ivHex(),
            attachmentIvHex = attachmentIvHex,
            createdAt = now,
            expiresAt = expiresAt,
            cryptoVersion = activeCryptoVersion()
        )

        evidenceDao.insertEvidence(record)
        record
    }

    suspend fun attachMediaToExistingEvidence(
        evidenceId: String,
        attachmentUri: Uri
    ): Boolean = withContext(Dispatchers.IO) {
        val decrypted = decryptEvidence(evidenceId) ?: return@withContext false
        if (decrypted.record.category.contains("Non-Consensual", ignoreCase = true) ||
            decrypted.record.category.equals("NON_CONSENSUAL_SHARING", ignoreCase = true)
        ) {
            return@withContext false
        }
        val newBytes = runCatching {
            context.contentResolver.openInputStream(attachmentUri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext false
        if (newBytes.isEmpty()) return@withContext false

        val payloadBytes = json.encodeToString(decrypted.payload).toByteArray(Charsets.UTF_8)
        val encryptedAttachment = encryptBytes(newBytes)
        val attachmentFileName = "att_${decrypted.record.id}.enc"
        File(vaultDir, attachmentFileName).writeBytes(encryptedAttachment.cipherText)

        val newHash = Sha256Integrity.digestHex(payloadBytes, newBytes)
        val updated = decrypted.record.copy(
            encryptedAttachmentFileName = attachmentFileName,
            attachmentMimeType = runCatching { context.contentResolver.getType(attachmentUri) }.getOrNull(),
            attachmentIvHex = encryptedAttachment.ivHex(),
            sha256IntegrityHash = newHash,
            cryptoVersion = activeCryptoVersion()
        )
        evidenceDao.insertEvidence(updated)
        true
    }

    suspend fun decryptEvidenceDetailed(id: String): EvidenceDecryptOutcome = withContext(Dispatchers.IO) {
        val record = evidenceDao.getEvidenceById(id)
            ?: return@withContext EvidenceDecryptOutcome.Failure("Evidence record not found.")
        val payloadFile = File(vaultDir, record.encryptedPayloadFileName)
        if (!payloadFile.exists()) {
            val missingErr = IllegalStateException("Encrypted payload file is missing: ${record.encryptedPayloadFileName}")
            com.example.security.DiagnosticsLogger.logError(context, "EvidenceVault", missingErr)
            return@withContext EvidenceDecryptOutcome.Failure("Encrypted payload file is missing from local storage.")
        }

        val plainPayloadBytes = try {
            decryptBytes(
                cipherBytes = payloadFile.readBytes(),
                iv = KeystoreCryptoManager.hexToBytes(record.payloadIvHex),
                cryptoVersion = record.cryptoVersion
            )
        } catch (err: Throwable) {
            com.example.security.DiagnosticsLogger.logError(context, "EvidenceVault", err)
            return@withContext EvidenceDecryptOutcome.Failure(
                reason = err.message ?: "Unable to decrypt evidence record with Android Keystore.",
                cause = err
            )
        }

        val payload = try {
            json.decodeFromString<EvidencePayloadBundle>(plainPayloadBytes.toString(Charsets.UTF_8))
        } catch (err: Throwable) {
            com.example.security.DiagnosticsLogger.logError(context, "EvidenceVault", err)
            return@withContext EvidenceDecryptOutcome.Failure(
                reason = "Decrypted evidence payload is malformed.",
                cause = err
            )
        }

        var attachmentBytes: ByteArray? = null
        if (record.encryptedAttachmentFileName != null && record.attachmentIvHex != null) {
            val attFile = File(vaultDir, record.encryptedAttachmentFileName)
            if (attFile.exists()) {
                attachmentBytes = try {
                    decryptBytes(
                        cipherBytes = attFile.readBytes(),
                        iv = KeystoreCryptoManager.hexToBytes(record.attachmentIvHex),
                        cryptoVersion = record.cryptoVersion
                    )
                } catch (err: Throwable) {
                    com.example.security.DiagnosticsLogger.logError(context, "EvidenceVault", err)
                    null
                }
            }
        }

        val integrityVerified = if (attachmentBytes != null) {
            Sha256Integrity.verify(record.sha256IntegrityHash, plainPayloadBytes, attachmentBytes)
        } else {
            Sha256Integrity.verify(record.sha256IntegrityHash, plainPayloadBytes)
        }

        EvidenceDecryptOutcome.Success(
            DecryptedEvidenceView(
                record = record,
                payload = payload,
                integrityVerified = integrityVerified,
                attachmentBytes = attachmentBytes
            )
        )
    }

    suspend fun decryptEvidence(id: String): DecryptedEvidenceView? =
        when (val outcome = decryptEvidenceDetailed(id)) {
            is EvidenceDecryptOutcome.Success -> outcome.view
            is EvidenceDecryptOutcome.Failure -> null
        }

    suspend fun buildExportReportText(id: String): String? = withContext(Dispatchers.IO) {
        val decrypted = decryptEvidence(id) ?: return@withContext null
        buildString {
            appendLine("=== SAFEHER ETHIOPIA - VERIFIED LOCAL EVIDENCE EXPORT ===")
            appendLine("Reference Number : ${decrypted.record.referenceNumber}")
            appendLine("Created (ISO)    : ${decrypted.payload.createdAtIso}")
            appendLine("Source App       : ${decrypted.payload.sourceAppName}")
            appendLine("Sender Info      : ${decrypted.payload.senderInfo}")
            appendLine("Category         : ${decrypted.payload.threatCategory}")
            appendLine("Risk Level       : ${decrypted.payload.riskLevel}")
            appendLine("Match Strength   : ${(decrypted.payload.confidenceScore * 100).toInt()}%")
            appendLine("SHA-256 Digest   : ${decrypted.record.sha256IntegrityHash}")
            appendLine("Integrity Check  : ${if (decrypted.integrityVerified) "VERIFIED" else "MISMATCH"}")
            appendLine("Has Attachment   : ${decrypted.attachmentBytes != null} (${decrypted.record.attachmentMimeType ?: "none"})")
            appendLine()
            appendLine("--- SAFETY EXPLANATION ---")
            appendLine(decrypted.payload.aiExplanation)
            appendLine()
            appendLine("--- DETECTED SIGNALS ---")
            decrypted.payload.detectedSignals.forEach { appendLine("• $it") }
            appendLine()
            appendLine("--- PRESERVED CONTENT ---")
            appendLine(decrypted.payload.messageText)
            if (decrypted.payload.userNotes.isNotBlank()) {
                appendLine()
                appendLine("--- USER NOTES ---")
                appendLine(decrypted.payload.userNotes)
            }
            appendLine("==========================================================")
        }
    }

    suspend fun deleteEvidence(id: String) = withContext(Dispatchers.IO) {
        val record = evidenceDao.getEvidenceById(id)
        if (record != null) {
            File(vaultDir, record.encryptedPayloadFileName).delete()
            record.encryptedAttachmentFileName?.let { File(vaultDir, it).delete() }
        }
        evidenceDao.deleteEvidenceById(id)
    }

    suspend fun purgeExpiredEvidence(now: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val expired = evidenceDao.getExpiredEvidence(now)
        for (item in expired) {
            File(vaultDir, item.encryptedPayloadFileName).delete()
            item.encryptedAttachmentFileName?.let { File(vaultDir, it).delete() }
            evidenceDao.deleteEvidenceById(item.id)
        }
        expired.size
    }

    suspend fun deleteAllLocalData() = withContext(Dispatchers.IO) {
        vaultDir.listFiles()?.forEach { it.delete() }
        evidenceDao.clearAllEvidence()
        alertDao.clearAllAlerts()
        preferencesRepository.clearAllPreferences()
        vaultKeyManager?.wipeKeys()
    }
}
