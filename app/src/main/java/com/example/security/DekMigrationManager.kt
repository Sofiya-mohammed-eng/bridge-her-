package com.example.security

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.EvidenceRecordEntity
import com.example.data.local.IncidentRecordEntity
import com.example.data.local.SafetyDatabase
import com.example.data.local.StalkingTrackerEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed interface DekMigrationResult {
    data object AlreadyUpToDate : DekMigrationResult
    data class Migrated(
        val evidenceCount: Int,
        val incidentCount: Int,
        val trackerCount: Int
    ) : DekMigrationResult

    data class RolledBack(val reason: String) : DekMigrationResult
}

/**
 * Safely migrates legacy direct-Keystore (cryptoVersion == 1) records and encrypted
 * attachment files to random-DEK (cryptoVersion == 2) encryption.
 *
 * Staging + verification guarantee:
 * - New encrypted files are staged alongside originals and verified against DEK decryption.
 * - DB rows are updated inside a single Room transaction.
 * - Any failure before commit deletes staged files and rolls back DB updates so
 *   legacy records and original files remain 100% intact.
 */
class DekMigrationManager(
    private val context: Context,
    private val database: SafetyDatabase,
    private val vaultKeyManager: VaultKeyManager,
    private val vaultDir: File = File(context.filesDir, "vault_encrypted"),
    private val incidentAttachmentsDir: File = File(context.filesDir, "incident_attachments_enc")
) {
    suspend fun migrateLegacyRecordsIfNeeded(
        faultInjectionBeforeCommit: () -> Unit = {}
    ): DekMigrationResult = withContext(Dispatchers.IO) {
        val evidenceDao = database.evidenceDao()
        val incidentDao = database.incidentRecordDao()
        val trackerDao = database.stalkingTrackerDao()

        val legacyEvidence = evidenceDao.getAllOnce()
            .filter { it.cryptoVersion < VaultKeyManager.CRYPTO_VERSION_DEK }
        val legacyIncidents = incidentDao.getAllOnce()
            .filter { it.cryptoVersion < VaultKeyManager.CRYPTO_VERSION_DEK }
        val legacyTrackers = trackerDao.getAllOnce()
            .filter { it.cryptoVersion < VaultKeyManager.CRYPTO_VERSION_DEK }

        if (legacyEvidence.isEmpty() && legacyIncidents.isEmpty() && legacyTrackers.isEmpty()) {
            vaultKeyManager.getOrCreateDek()
            return@withContext DekMigrationResult.AlreadyUpToDate
        }

        // Ensure DEK exists before staging
        vaultKeyManager.getOrCreateDek()

        val stagedFiles = mutableListOf<Pair<File, File>>() // (stagedTmpFile, finalTargetFile)
        val rollbackBackupFiles = mutableListOf<Pair<File, ByteArray>>()

        try {
            val updatedEvidence = mutableListOf<EvidenceRecordEntity>()
            for (ev in legacyEvidence) {
                val payloadFile = File(vaultDir, ev.encryptedPayloadFileName)
                if (!payloadFile.isFile) {
                    throw IllegalStateException("Missing payload file for evidence ${ev.id}")
                }
                val plainPayload = vaultKeyManager.decryptLegacyKekOnly(
                    payloadFile.readBytes(),
                    KeystoreCryptoManager.hexToBytes(ev.payloadIvHex)
                )
                val encPayload = vaultKeyManager.encryptData(plainPayload)
                val checkPayload = vaultKeyManager.decryptData(encPayload.cipherText, encPayload.iv)
                require(checkPayload.contentEquals(plainPayload)) { "DEK payload verification failed" }

                val stagedPayload = File(vaultDir, "${ev.encryptedPayloadFileName}.migrating")
                stagedPayload.writeBytes(encPayload.cipherText)
                stagedFiles.add(stagedPayload to payloadFile)
                rollbackBackupFiles.add(payloadFile to payloadFile.readBytes())

                var newAttIvHex = ev.attachmentIvHex
                if (ev.encryptedAttachmentFileName != null && ev.attachmentIvHex != null) {
                    val attFile = File(vaultDir, ev.encryptedAttachmentFileName)
                    if (attFile.isFile) {
                        val plainAtt = vaultKeyManager.decryptLegacyKekOnly(
                            attFile.readBytes(),
                            KeystoreCryptoManager.hexToBytes(ev.attachmentIvHex)
                        )
                        val encAtt = vaultKeyManager.encryptData(plainAtt)
                        val checkAtt = vaultKeyManager.decryptData(encAtt.cipherText, encAtt.iv)
                        require(checkAtt.contentEquals(plainAtt)) { "DEK attachment verification failed" }

                        val stagedAtt = File(vaultDir, "${ev.encryptedAttachmentFileName}.migrating")
                        stagedAtt.writeBytes(encAtt.cipherText)
                        stagedFiles.add(stagedAtt to attFile)
                        rollbackBackupFiles.add(attFile to attFile.readBytes())
                        newAttIvHex = encAtt.ivHex()
                    }
                }

                updatedEvidence.add(
                    ev.copy(
                        payloadIvHex = encPayload.ivHex(),
                        attachmentIvHex = newAttIvHex,
                        cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK
                    )
                )
            }

            val updatedIncidents = mutableListOf<IncidentRecordEntity>()
            for (inc in legacyIncidents) {
                val plainDetails = vaultKeyManager.decryptLegacyKekOnly(
                    KeystoreCryptoManager.decodeBase64(inc.encryptedDetailsPayload),
                    KeystoreCryptoManager.hexToBytes(inc.payloadIvHex)
                )
                val encDetails = vaultKeyManager.encryptData(plainDetails)
                val checkDetails = vaultKeyManager.decryptData(encDetails.cipherText, encDetails.iv)
                require(checkDetails.contentEquals(plainDetails)) { "DEK incident verification failed" }

                var newAttIv = inc.attachmentIvHex
                if (inc.encryptedAttachmentFileName != null && inc.attachmentIvHex != null) {
                    val incAttFile = File(incidentAttachmentsDir, inc.encryptedAttachmentFileName)
                    if (incAttFile.isFile) {
                        val plainAtt = vaultKeyManager.decryptLegacyKekOnly(
                            incAttFile.readBytes(),
                            KeystoreCryptoManager.hexToBytes(inc.attachmentIvHex)
                        )
                        val encAtt = vaultKeyManager.encryptData(plainAtt)
                        val checkAtt = vaultKeyManager.decryptData(encAtt.cipherText, encAtt.iv)
                        require(checkAtt.contentEquals(plainAtt)) { "DEK incident screenshot check failed" }

                        val stagedAtt = File(incidentAttachmentsDir, "${inc.encryptedAttachmentFileName}.migrating")
                        stagedAtt.writeBytes(encAtt.cipherText)
                        stagedFiles.add(stagedAtt to incAttFile)
                        rollbackBackupFiles.add(incAttFile to incAttFile.readBytes())
                        newAttIv = encAtt.ivHex()
                    }
                }

                updatedIncidents.add(
                    inc.copy(
                        encryptedDetailsPayload = KeystoreCryptoManager.encodeBase64(encDetails.cipherText),
                        payloadIvHex = encDetails.ivHex(),
                        attachmentIvHex = newAttIv,
                        cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK
                    )
                )
            }

            val updatedTrackers = mutableListOf<StalkingTrackerEntity>()
            for (tr in legacyTrackers) {
                val plainDesc = vaultKeyManager.decryptLegacyKekOnly(
                    KeystoreCryptoManager.decodeBase64(tr.encryptedDescription),
                    KeystoreCryptoManager.hexToBytes(tr.descriptionIvHex)
                )
                val encDesc = vaultKeyManager.encryptData(plainDesc)
                val checkDesc = vaultKeyManager.decryptData(encDesc.cipherText, encDesc.iv)
                require(checkDesc.contentEquals(plainDesc)) { "DEK tracker verification failed" }

                updatedTrackers.add(
                    tr.copy(
                        encryptedDescription = KeystoreCryptoManager.encodeBase64(encDesc.cipherText),
                        descriptionIvHex = encDesc.ivHex(),
                        cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK
                    )
                )
            }

            // Optional fault-injection point for unit tests verifying rollback atomicity
            faultInjectionBeforeCommit()

            database.withTransaction {
                updatedEvidence.forEach { evidenceDao.insertEvidence(it) }
                updatedIncidents.forEach { incidentDao.updateIncident(it) }
                updatedTrackers.forEach { trackerDao.insertEntry(it) }
            }

            // Commit staged files onto targets
            for ((staged, target) in stagedFiles) {
                if (target.exists()) target.delete()
                if (!staged.renameTo(target)) {
                    target.writeBytes(staged.readBytes())
                    staged.delete()
                }
            }

            DekMigrationResult.Migrated(
                evidenceCount = updatedEvidence.size,
                incidentCount = updatedIncidents.size,
                trackerCount = updatedTrackers.size
            )
        } catch (err: Throwable) {
            // Complete rollback of any staged or swapped files
            stagedFiles.forEach { (staged, _) -> runCatching { staged.delete() } }
            rollbackBackupFiles.forEach { (target, originalBytes) ->
                runCatching { target.writeBytes(originalBytes) }
            }
            DekMigrationResult.RolledBack(err.message ?: "Migration aborted and rolled back safely.")
        }
    }
}
