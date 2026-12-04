package com.example

import android.app.Activity
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupFileHeader
import com.example.backup.BackupInspectResult
import com.example.backup.EncryptedBackupManager
import com.example.backup.PassphraseKdfManager
import com.example.backup.PassphraseStrength
import com.example.backup.RestoreMode
import com.example.data.local.EvidenceRecordEntity
import com.example.data.local.IncidentRecordEntity
import com.example.data.local.SafetyDatabase
import com.example.data.local.StalkingTrackerEntity
import com.example.data.preferences.PrivacyPreferencesRepository
import com.example.evidence.EvidencePayloadBundle
import com.example.evidence.EvidenceVaultRepository
import com.example.media.ImageSafetyAnalyzer
import com.example.safetyhub.CaptureMethod
import com.example.safetyhub.CapturedFieldValue
import com.example.safetyhub.IncidentAssistantRepository
import com.example.safetyhub.IncidentCategory
import com.example.safetyhub.IncidentDraftInput
import com.example.safetyhub.IncidentPdfExporter
import com.example.safetyhub.IncidentPlatform
import com.example.safetyhub.PrivateContentResources
import com.example.safetyhub.ScreenshotCheckOutcome
import com.example.safetyhub.StalkingTrackerRepository
import com.example.safetyhub.SuspectIdentityDraftInput
import com.example.safetyhub.SuspectIdentityRepository
import com.example.security.AppDisguisePreset
import com.example.security.DekMigrationManager
import com.example.security.DekMigrationResult
import com.example.security.DisguiseModeManager
import com.example.security.KeystoreCryptoManager
import com.example.security.QuickExitHelper
import com.example.security.Sha256Integrity
import com.example.security.SoftwareFallbackKeyProvider
import com.example.security.VaultKeyManager
import com.example.security.WindowPrivacyController
import com.example.service.AlertNotificationHelper
import com.example.ui.navigation.SafeHerRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SafeHerFeaturesADTest {

    private fun createInMemoryDb(context: Context): SafetyDatabase =
        Room.inMemoryDatabaseBuilder(context, SafetyDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    @Test
    fun `feature A suspect identity encrypts fields records handle changes and includes sha256 disclaimer in pdf`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempRoot = Files.createTempDirectory("safeher_feat_a").toFile()
        val db = createInMemoryDb(context)
        try {
            val crypto = KeystoreCryptoManager(SoftwareFallbackKeyProvider())
            val vaultKeyManager = VaultKeyManager(File(tempRoot, "keymeta"), crypto)
            val suspectRepo = SuspectIdentityRepository(
                context = context,
                suspectDao = db.suspectIdentityDao(),
                cryptoManager = crypto,
                vaultKeyManager = vaultKeyManager,
                attachmentsRootDir = File(tempRoot, "suspect_att")
            )
            val incidentRepo = IncidentAssistantRepository(
                context = context,
                incidentDao = db.incidentRecordDao(),
                cryptoManager = crypto,
                imageSafetyAnalyzer = ImageSafetyAnalyzer(),
                attachmentsRootDir = File(tempRoot, "inc_att"),
                vaultKeyManager = vaultKeyManager,
                suspectIdentityRepository = suspectRepo
            )

            val initialDraft = SuspectIdentityDraftInput(
                platform = IncidentPlatform.TELEGRAM,
                stableNumericIdOrProfileId = CapturedFieldValue("512904881", CaptureMethod.FROM_EXPORT.storageKey, "2026-12-01T10:00:00Z"),
                phoneNumberIntl = CapturedFieldValue("+251911223344", CaptureMethod.TYPED.storageKey, "2026-12-01T10:01:00Z"),
                currentUsername = CapturedFieldValue("@old_harasser", CaptureMethod.PASTED_FROM_LINK.storageKey, "2026-12-01T10:02:00Z"),
                profileOrShareLink = CapturedFieldValue("https://t.me/old_harasser", CaptureMethod.PASTED_FROM_LINK.storageKey, "2026-12-01T10:02:00Z"),
                approvedProfileScreenshotBytes = byteArrayOf(11, 22, 33, 44, 55),
                approvedProfileScreenshotMime = "image/png"
            )
            val updatedDraft = SuspectIdentityDraftInput.recordHandleChange(
                current = initialDraft,
                newHandle = "@renamed_acct",
                note = "Changed handle after chat export",
                nowIso = "2026-12-02T08:30:00Z"
            )

            val incidentId = incidentRepo.saveIncident(
                IncidentDraftInput(
                    category = IncidentCategory.ONLINE_HARASSMENT,
                    platform = IncidentPlatform.TELEGRAM,
                    incidentDate = "2026-12-01",
                    incidentTime = "10:05",
                    suspectUsername = "@renamed_acct",
                    description = "Sent repeated threatening messages.",
                    approvedScreenshotBytes = byteArrayOf(1, 2, 3, 4),
                    approvedScreenshotMime = "image/png",
                    suspectIdentityDraft = updatedDraft
                )
            )

            // Raw DB row must be DEK-encrypted (cryptoVersion == 2) and contain zero plaintext sensitive info
            val rawSuspect = db.suspectIdentityDao().getByIncidentId(incidentId)!!
            assertEquals(VaultKeyManager.CRYPTO_VERSION_DEK, rawSuspect.cryptoVersion)
            assertFalse(rawSuspect.encryptedPayload.contains("512904881"))
            assertFalse(rawSuspect.encryptedPayload.contains("+251911223344"))
            assertFalse(rawSuspect.encryptedPayload.contains("@renamed_acct"))
            assertNotNull(rawSuspect.screenshotSha256Hex)

            // Decrypted view retains stable numeric ID, phone, handle change history & provenance
            val decrypted = suspectRepo.getByIncidentId(incidentId)!!
            assertEquals("512904881", decrypted.payload.stableNumericIdOrProfileId.value)
            assertEquals(CaptureMethod.FROM_EXPORT.storageKey, decrypted.payload.stableNumericIdOrProfileId.howCaptured)
            assertEquals("+251911223344", decrypted.payload.phoneNumberIntl.value)
            assertEquals("@renamed_acct", decrypted.payload.currentUsername.value)
            assertEquals(1, decrypted.payload.handleHistory.size)
            assertEquals("@old_harasser", decrypted.payload.handleHistory[0].oldHandle)
            assertEquals("@renamed_acct", decrypted.payload.handleHistory[0].newHandle)

            // Intimate profile screenshot is blocked by Zero-NCII screening
            val skinArgb = (0xFF shl 24) or (210 shl 16) or (150 shl 8) or 115
            val blocked = incidentRepo.screenScreenshotRgbGrid(
                argbPixels = IntArray(64 * 64) { skinArgb },
                width = 64,
                height = 64,
                rawBytes = byteArrayOf(9, 9, 9)
            )
            assertTrue(blocked is ScreenshotCheckOutcome.BlockedIntimateContent)

            // PDF export includes Suspect Identity fields, SHA-256 checksums & legal honesty disclaimer
            val incView = incidentRepo.getIncidentById(incidentId)!!.copy(suspectIdentity = decrypted)
            val lines = IncidentPdfExporter.buildReportLines(listOf(incView))
            assertTrue(lines.any { it.contains("512904881") })
            assertTrue(lines.any { it.contains("@old_harasser -> @renamed_acct") })
            assertTrue(lines.any { it.contains("SHA-256") })
            assertTrue(lines.any { it.contains("does NOT prove authenticity") })

            val pdfOut = ByteArrayOutputStream()
            assertTrue(IncidentPdfExporter.exportToPdf(listOf(incView), pdfOut))
            assertTrue(pdfOut.toByteArray().toString(Charsets.US_ASCII).startsWith("%PDF-"))
        } finally {
            db.close()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `feature B dek migration upgrades legacy kek records and rolls back cleanly on fault`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempRoot = Files.createTempDirectory("safeher_mig_dek").toFile()
        val db = createInMemoryDb(context)
        try {
            val crypto = KeystoreCryptoManager(SoftwareFallbackKeyProvider())
            val vaultKeyManager = VaultKeyManager(File(tempRoot, "keymeta"), crypto)
            val vaultDir = File(tempRoot, "vault_enc").apply { mkdirs() }
            val incDir = File(tempRoot, "inc_att").apply { mkdirs() }

            // Seed legacy v1 (KEK-direct) encrypted incident & attachment
            val legacyDetails = """{"description":"Legacy v1 threat note"}""".toByteArray(Charsets.UTF_8)
            val encDetails = crypto.encrypt(legacyDetails)
            val legacyAttPlain = byteArrayOf(7, 8, 9, 10)
            val encAtt = crypto.encrypt(legacyAttPlain)
            File(incDir, "legacy_inc.enc").writeBytes(encAtt.cipherText)

            val incId = db.incidentRecordDao().insertIncident(
                IncidentRecordEntity(
                    incidentCode = "INC-LEGACY-001",
                    category = IncidentCategory.THREATS.storageKey,
                    platform = IncidentPlatform.WHATSAPP.storageKey,
                    incidentDate = "2026-11-01",
                    incidentTime = "12:00",
                    repeatedIncident = false,
                    reportedToPlatform = false,
                    encryptedDetailsPayload = KeystoreCryptoManager.encodeBase64(encDetails.cipherText),
                    payloadIvHex = encDetails.ivHex(),
                    encryptedAttachmentFileName = "legacy_inc.enc",
                    attachmentIvHex = encAtt.ivHex(),
                    attachmentMimeType = "image/png",
                    screenshotSha256Hex = Sha256Integrity.digestHex(legacyAttPlain),
                    linkedAlertId = null,
                    createdAt = 1000L,
                    updatedAt = 1000L,
                    cryptoVersion = VaultKeyManager.CRYPTO_VERSION_LEGACY_KEK
                )
            )

            val legacyTrackerEnc = crypto.encrypt("Legacy v1 tracker log".toByteArray(Charsets.UTF_8))
            db.stalkingTrackerDao().insertEntry(
                StalkingTrackerEntity(
                    timestampMs = 1000L,
                    dateLabel = "2026-11-01",
                    timeLabel = "12:00",
                    platform = IncidentPlatform.TELEGRAM.storageKey,
                    username = "@legacy",
                    normalizedUsername = "legacy",
                    encryptedDescription = KeystoreCryptoManager.encodeBase64(legacyTrackerEnc.cipherText),
                    descriptionIvHex = legacyTrackerEnc.ivHex(),
                    contactedBefore = true,
                    usedAnotherAccount = false,
                    convertedIncidentId = null,
                    createdAt = 1000L,
                    cryptoVersion = VaultKeyManager.CRYPTO_VERSION_LEGACY_KEK
                )
            )

            val migManager = DekMigrationManager(
                context = context,
                database = db,
                vaultKeyManager = vaultKeyManager,
                vaultDir = vaultDir,
                incidentAttachmentsDir = incDir
            )

            // 1. Inject fault before transaction commit -> must roll back leaving v1 intact & zero staged files leaked
            val rollbackRes = migManager.migrateLegacyRecordsIfNeeded(
                faultInjectionBeforeCommit = { error("Simulated mid-migration crash") }
            )
            assertTrue(rollbackRes is DekMigrationResult.RolledBack)
            val stillV1 = db.incidentRecordDao().getIncidentById(incId)!!
            assertEquals(VaultKeyManager.CRYPTO_VERSION_LEGACY_KEK, stillV1.cryptoVersion)
            assertEquals("legacy_inc.enc", stillV1.encryptedAttachmentFileName)
            assertArrayEquals(legacyAttPlain, crypto.decrypt(File(incDir, "legacy_inc.enc").readBytes(), KeystoreCryptoManager.hexToBytes(stillV1.attachmentIvHex!!)))
            assertEquals(1, incDir.listFiles()?.size ?: 0)

            // 2. Clean migration -> upgrades v1 records to v2 DEK cleanly
            val okRes = migManager.migrateLegacyRecordsIfNeeded()
            assertTrue(okRes is DekMigrationResult.Migrated)
            val migrated = okRes as DekMigrationResult.Migrated
            assertEquals(1, migrated.incidentCount)
            assertEquals(1, migrated.trackerCount)

            val nowV2 = db.incidentRecordDao().getIncidentById(incId)!!
            assertEquals(VaultKeyManager.CRYPTO_VERSION_DEK, nowV2.cryptoVersion)
            val decDetails = vaultKeyManager.decryptData(
                KeystoreCryptoManager.decodeBase64(nowV2.encryptedDetailsPayload),
                KeystoreCryptoManager.hexToBytes(nowV2.payloadIvHex),
                nowV2.cryptoVersion
            ).toString(Charsets.UTF_8)
            assertTrue(decDetails.contains("Legacy v1 threat note"))

            val decAtt = vaultKeyManager.decryptData(
                File(incDir, nowV2.encryptedAttachmentFileName!!).readBytes(),
                KeystoreCryptoManager.hexToBytes(nowV2.attachmentIvHex!!),
                nowV2.cryptoVersion
            )
            assertArrayEquals(legacyAttPlain, decAtt)

            // 3. Re-running returns AlreadyUpToDate
            assertTrue(migManager.migrateLegacyRecordsIfNeeded() is DekMigrationResult.AlreadyUpToDate)
        } finally {
            db.close()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `feature B encrypted backup roundtrip enforces zero ncii 600k kdf aad tamper detection and wrong passphrase safety`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempRoot = Files.createTempDirectory("safeher_backup_rt").toFile()
        val db = createInMemoryDb(context)
        val prefs = PrivacyPreferencesRepository(context)
        prefs.clearAllPreferences()
        prefs.saveVaultPin("SENSITIVE_PIN_HASH_SHOULD_NOT_EXPORT", "SENSITIVE_SALT")

        try {
            val crypto = KeystoreCryptoManager(SoftwareFallbackKeyProvider())
            val vaultKeyManager = VaultKeyManager(File(tempRoot, "keymeta"), crypto)
            val passphraseMgr = PassphraseKdfManager(File(tempRoot, "keymeta"), vaultKeyManager)

            val vaultDir = File(context.filesDir, "vault_encrypted").apply {
                if (exists()) listFiles()?.forEach { it.delete() } else mkdirs()
            }
            val incDir = File(tempRoot, "inc_att").apply { mkdirs() }
            val suspectDir = File(tempRoot, "sus_att").apply { mkdirs() }

            // Passphrase suggestion, strength & secret-free recovery card checks
            val suggested = PassphraseKdfManager.suggestWordsPassphrase()
            assertTrue(suggested.split("-").size >= 5)
            val validation = PassphraseKdfManager.validatePassphrase(suggested)
            assertTrue(validation.isValid)
            assertEquals(PassphraseStrength.TOO_SHORT, PassphraseKdfManager.validatePassphrase("short").strength)

            val passphrase = "acacia-addis-shield-harbor-river"
            passphraseMgr.setOrChangeRecoveryPassphrase(passphrase.toCharArray())
            assertTrue(passphraseMgr.getConfiguredIterations() >= PassphraseKdfManager.MIN_ITERATIONS)
            assertTrue(passphraseMgr.verifyCurrentRecoveryPassphrase(passphrase.toCharArray()))
            assertFalse(passphraseMgr.verifyCurrentRecoveryPassphrase("wrong-passphrase-attempt-here".toCharArray()))

            val recoveryCard = PassphraseKdfManager.buildPlainLanguageRecoveryCard()
            assertFalse(recoveryCard.contains(passphrase))
            assertFalse(recoveryCard.contains(suggested))
            assertTrue(recoveryCard.contains("NO SECRETS PRINTED"))

            val vaultRepo = EvidenceVaultRepository(
                context = context,
                evidenceDao = db.evidenceDao(),
                alertDao = db.securityAlertDao(),
                preferencesRepository = prefs,
                cryptoManager = crypto,
                vaultKeyManager = vaultKeyManager
            )
            val suspectRepo = SuspectIdentityRepository(
                context = context,
                suspectDao = db.suspectIdentityDao(),
                cryptoManager = crypto,
                vaultKeyManager = vaultKeyManager,
                attachmentsRootDir = suspectDir
            )
            val incidentRepo = IncidentAssistantRepository(
                context = context,
                incidentDao = db.incidentRecordDao(),
                cryptoManager = crypto,
                imageSafetyAnalyzer = ImageSafetyAnalyzer(),
                attachmentsRootDir = incDir,
                vaultKeyManager = vaultKeyManager,
                suspectIdentityRepository = suspectRepo
            )
            val trackerRepo = StalkingTrackerRepository(db.stalkingTrackerDao(), crypto, vaultKeyManager)

            val safeShot = byteArrayOf(10, 20, 30, 40)
            val incId = incidentRepo.saveIncident(
                IncidentDraftInput(
                    category = IncidentCategory.CYBERSTALKING,
                    platform = IncidentPlatform.WHATSAPP,
                    incidentDate = "2026-12-01",
                    incidentTime = "14:00",
                    suspectUsername = "@stalker_one",
                    description = "Keep calm and record safely",
                    approvedScreenshotBytes = safeShot,
                    approvedScreenshotMime = "image/png",
                    suspectIdentityDraft = SuspectIdentityDraftInput(
                        platform = IncidentPlatform.WHATSAPP,
                        phoneNumberIntl = CapturedFieldValue("+251900112233", CaptureMethod.TYPED.storageKey, "2026-12-01T14:00:00Z"),
                        currentUsername = CapturedFieldValue("@stalker_one", CaptureMethod.TYPED.storageKey, "2026-12-01T14:00:00Z")
                    )
                )
            )
            // Seed an NCII-restricted incident that has a leftover file on disk to verify Zero-NCII backup exclusion
            val nciiDummyAtt = byteArrayOf(99, 88, 77)
            val nciiEnc = vaultKeyManager.encryptData(nciiDummyAtt)
            File(incDir, "ncii_forbidden.enc").writeBytes(nciiEnc.cipherText)
            val nciiPayloadEnc = vaultKeyManager.encryptData("""{"description":"NCII text only"}""".toByteArray(Charsets.UTF_8))
            db.incidentRecordDao().insertIncident(
                IncidentRecordEntity(
                    incidentCode = "INC-NCII-001",
                    category = IncidentCategory.NON_CONSENSUAL_SHARING.storageKey,
                    platform = IncidentPlatform.TELEGRAM.storageKey,
                    incidentDate = "2026-12-01",
                    incidentTime = "15:00",
                    repeatedIncident = false,
                    reportedToPlatform = false,
                    encryptedDetailsPayload = KeystoreCryptoManager.encodeBase64(nciiPayloadEnc.cipherText),
                    payloadIvHex = nciiPayloadEnc.ivHex(),
                    encryptedAttachmentFileName = "ncii_forbidden.enc",
                    attachmentIvHex = nciiEnc.ivHex(),
                    attachmentMimeType = "image/png",
                    screenshotSha256Hex = Sha256Integrity.digestHex(nciiDummyAtt),
                    linkedAlertId = null,
                    createdAt = 2000L,
                    updatedAt = 2000L,
                    cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK
                )
            )
            trackerRepo.addEntry("2026-12-01", "16:00", IncidentPlatform.WHATSAPP, "@stalker_one", "Follow-up call", true, false)

            // Seed Vault item
            val evPayloadBytes = Json.encodeToString(
                EvidencePayloadBundle(
                    referenceNumber = "SH-ETH-20261201-9999",
                    createdAtIso = "2026-12-01T16:10:00Z",
                    sourceAppName = "WhatsApp",
                    senderInfo = "+251900112233",
                    messageText = "Send money tonight",
                    threatCategory = "THREATS",
                    riskLevel = "HIGH",
                    confidenceScore = 0.91f,
                    aiExplanation = "Threat text evidence",
                    detectedSignals = listOf("Extortion / Money Demand"),
                    userNotes = "Preserved locally"
                )
            ).toByteArray(Charsets.UTF_8)
            val evEnc = vaultKeyManager.encryptData(evPayloadBytes)
            File(vaultDir, "ev_1.enc").writeBytes(evEnc.cipherText)
            db.evidenceDao().insertEvidence(
                EvidenceRecordEntity(
                    id = UUID.randomUUID().toString(),
                    referenceNumber = "SH-ETH-20261201-9999",
                    alertId = null,
                    sourceAppName = "WhatsApp",
                    senderInfo = "+251900112233",
                    category = "THREATS",
                    riskLevel = "HIGH",
                    summaryText = "Threat text evidence",
                    encryptedPayloadFileName = "ev_1.enc",
                    payloadIvHex = evEnc.ivHex(),
                    encryptedAttachmentFileName = null,
                    attachmentIvHex = null,
                    attachmentMimeType = null,
                    sha256IntegrityHash = Sha256Integrity.digestHex(evPayloadBytes),
                    createdAt = 3000L,
                    expiresAt = null,
                    cryptoVersion = VaultKeyManager.CRYPTO_VERSION_DEK
                )
            )

            val backupManager = EncryptedBackupManager(
                context = context,
                database = db,
                preferencesRepository = prefs,
                vaultKeyManager = vaultKeyManager,
                passphraseKdfManager = passphraseMgr,
                evidenceVaultRepository = vaultRepo,
                incidentAssistantRepository = incidentRepo,
                suspectIdentityRepository = suspectRepo,
                stalkingTrackerRepository = trackerRepo,
                vaultDir = vaultDir,
                incidentAttachmentsDir = incDir,
                suspectAttachmentsDir = suspectDir
            )

            val backupBytes = backupManager.createEncryptedBackupBytes(passphrase.toCharArray())
            assertTrue(backupBytes.copyOfRange(0, 4).contentEquals("SHBK".toByteArray(Charsets.US_ASCII)))
            val headerLen = ByteBuffer.wrap(backupBytes, 4, 4).int
            val headerJson = backupBytes.copyOfRange(8, 8 + headerLen).toString(Charsets.UTF_8)
            val parsedHeader = Json { ignoreUnknownKeys = true }.decodeFromString<BackupFileHeader>(headerJson)
            assertTrue(parsedHeader.kdfIterations >= PassphraseKdfManager.MIN_ITERATIONS)

            // Raw .shbak must not contain plaintext sensitive payload strings
            val rawAsText = backupBytes.toString(Charsets.ISO_8859_1)
            assertFalse(rawAsText.contains("Send money tonight"))
            assertFalse(rawAsText.contains("SENSITIVE_PIN_HASH_SHOULD_NOT_EXPORT"))

            // Wrong passphrase fails safely without mutating DB
            val wrongRes = backupManager.inspectBackupBytes(backupBytes, "wrong-passphrase-never-works".toCharArray())
            assertTrue(wrongRes is BackupInspectResult.Failure)
            assertEquals(2, db.incidentRecordDao().getAllOnce().size)

            // Tamper payload ciphertext -> GCM fails cleanly
            val tamperedPayload = backupBytes.copyOf()
            tamperedPayload[tamperedPayload.lastIndex] = (tamperedPayload[tamperedPayload.lastIndex].toInt() xor 0xFF).toByte()
            assertTrue(backupManager.inspectBackupBytes(tamperedPayload, passphrase.toCharArray()) is BackupInspectResult.Failure)

            // Tamper canonical header JSON (e.g. flip incidentCount) -> GCM AAD check fails!
            val modifiedHeaderJson = headerJson.replace("\"incidentCount\":2", "\"incidentCount\":9")
            assertFalse(modifiedHeaderJson == headerJson)
            val tamperedHeaderBytes = modifiedHeaderJson.toByteArray(Charsets.UTF_8)
            val rebuiltWithTamperedHeader = ByteArrayOutputStream().apply {
                write("SHBK".toByteArray(Charsets.US_ASCII))
                write(ByteBuffer.allocate(4).putInt(tamperedHeaderBytes.size).array())
                write(tamperedHeaderBytes)
                write(backupBytes.copyOfRange(8 + headerLen, backupBytes.size))
            }.toByteArray()
            assertTrue(backupManager.inspectBackupBytes(rebuiltWithTamperedHeader, passphrase.toCharArray()) is BackupInspectResult.Failure)

            // Valid inspect reveals summary + enforces Zero-NCII + zero PIN/passphrase secrets
            val inspectOk = backupManager.inspectBackupBytes(backupBytes, passphrase.toCharArray()) as BackupInspectResult.Success
            assertEquals(2, inspectOk.summary.incidentCount)
            assertEquals(1, inspectOk.summary.suspectIdentityCount)
            assertEquals(1, inspectOk.summary.stalkingEntryCount)
            assertEquals(1, inspectOk.summary.evidenceCount)
            val nciiItem = inspectOk.payload.incidents.first { it.incidentCode == "INC-NCII-001" }
            assertNull("Zero-NCII: NCII incident screenshot must never be exported", nciiItem.nonIntimateScreenshotBase64)
            val serializedPayload = Json.encodeToString(inspectOk.payload)
            assertFalse(serializedPayload.contains("SENSITIVE_PIN_HASH_SHOULD_NOT_EXPORT"))
            assertFalse(serializedPayload.contains(passphrase))

            // Wipe local DB + keys (simulate reinstall / new device restore) and restore via REPLACE
            db.suspectIdentityDao().clearAll()
            db.incidentRecordDao().clearAllIncidents()
            db.stalkingTrackerDao().clearAllEntries()
            db.evidenceDao().clearAllEvidence()
            vaultDir.listFiles()?.forEach { it.delete() }
            incDir.listFiles()?.forEach { it.delete() }
            suspectDir.listFiles()?.forEach { it.delete() }
            vaultKeyManager.wipeKeys()

            val applied = backupManager.applyRestore(inspectOk, RestoreMode.REPLACE)
            assertEquals(2, applied.incidentsRestored)
            assertEquals(1, applied.suspectIdentitiesRestored)
            assertEquals(1, applied.stalkingEntriesRestored)
            assertEquals(1, applied.evidenceRestored)

            // DEK was restored and re-wrapped under KEK on this device; all decrypted items match!
            assertTrue(vaultKeyManager.hasDekConfigured())
            val restoredIncidents = incidentRepo.observeAllIncidents().first()
            assertEquals(2, restoredIncidents.size)
            val restoredNonNcii = restoredIncidents.first { it.category == IncidentCategory.CYBERSTALKING }
            val restoredSuspect = suspectRepo.getByIncidentId(restoredNonNcii.id)!!
            assertEquals("+251900112233", restoredSuspect.payload.phoneNumberIntl.value)

            // Merge mode does not duplicate existing incident codes
            val mergeAgain = backupManager.applyRestore(inspectOk, RestoreMode.MERGE)
            assertEquals(0, mergeAgain.incidentsRestored)
            assertEquals(2, db.incidentRecordDao().getAllOnce().size)
        } finally {
            db.close()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `feature C disguise aliases discreet notifications flag secure and quick exit`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Disguise aliases enable selected before disabling others
        DisguiseModeManager.applyPreset(context, AppDisguisePreset.NOTES)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, DisguiseModeManager.getComponentState(context, AppDisguisePreset.NOTES))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, DisguiseModeManager.getComponentState(context, AppDisguisePreset.DEFAULT))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, DisguiseModeManager.getComponentState(context, AppDisguisePreset.CALCULATOR))

        DisguiseModeManager.applyPreset(context, AppDisguisePreset.DEFAULT)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, DisguiseModeManager.getComponentState(context, AppDisguisePreset.DEFAULT))

        // 2. Discreet notification replaces sensitive threat details with neutral text & publicVersion
        val discreetNotif = AlertNotificationHelper.buildThreatAlertNotification(
            context = context,
            alertId = 42L,
            sourceAppName = "Telegram",
            senderLabel = "@attacker",
            contentType = "TEXT",
            categoryTitle = "Digital Blackmail",
            riskLevel = "CRITICAL",
            discreet = true
        )
        assertEquals(Notification.VISIBILITY_PRIVATE, discreetNotif.visibility)
        assertNotNull(discreetNotif.publicVersion)
        val notifTitle = discreetNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        assertFalse(notifTitle.contains("Blackmail", ignoreCase = true))
        assertEquals(context.getString(R.string.notif_discreet_title), notifTitle)

        // 3. Dynamic FLAG_SECURE on sensitive routes vs cleared on non-sensitive routes
        assertTrue(WindowPrivacyController.isSensitiveRoute(SafeHerRoute.Vault))
        assertTrue(WindowPrivacyController.isSensitiveRoute(SafeHerRoute.EvidenceAssistant))
        assertTrue(WindowPrivacyController.isSensitiveRoute(SafeHerRoute.PrivateContentProtection))
        assertTrue(WindowPrivacyController.isSensitiveRoute(SafeHerRoute.BackupRestore))
        assertFalse(WindowPrivacyController.isSensitiveRoute(SafeHerRoute.Dashboard))
        assertFalse(WindowPrivacyController.isSensitiveRoute(SafeHerRoute.Settings))

        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        WindowPrivacyController.syncFlagSecure(activity, true)
        assertTrue((activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0)
        WindowPrivacyController.syncFlagSecure(activity, false)
        assertEquals(0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)

        // 4. Quick Exit clears sensitive state and finishes activity
        var cleared = false
        QuickExitHelper.executeQuickExit(context, activity) { cleared = true }
        assertTrue(cleared)
        assertTrue(activity.isFinishing)
    }

    @Test
    fun `feature D private content resources note telegram and whatsapp exclusion and use https`() {
        assertTrue(PrivateContentResources.STOPNCII_URL.startsWith("https://"))
        assertTrue(PrivateContentResources.TAKE_IT_DOWN_URL.startsWith("https://"))
        assertTrue(PrivateContentResources.GOOGLE_REMOVAL_HELP_URL.startsWith("https://"))
        assertTrue(PrivateContentResources.notOnCheckedPartnerList.contains("Telegram"))
        assertTrue(PrivateContentResources.notOnCheckedPartnerList.contains("WhatsApp"))
    }

    @Test
    fun `room migration 3 to 4 preserves existing rows and adds suspect identities table`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.currentTimeMillis()}.db"
        val dbFile = context.getDatabasePath(dbName)
        try {
            // Create schema v3 manually and insert a v3 incident row
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                """
                                CREATE TABLE `evidence_records` (
                                    `id` TEXT NOT NULL PRIMARY KEY,
                                    `referenceNumber` TEXT NOT NULL,
                                    `alertId` INTEGER,
                                    `sourceAppName` TEXT NOT NULL,
                                    `senderInfo` TEXT NOT NULL,
                                    `category` TEXT NOT NULL,
                                    `riskLevel` TEXT NOT NULL,
                                    `summaryText` TEXT NOT NULL,
                                    `encryptedPayloadFileName` TEXT NOT NULL,
                                    `payloadIvHex` TEXT NOT NULL,
                                    `encryptedAttachmentFileName` TEXT,
                                    `attachmentIvHex` TEXT,
                                    `attachmentMimeType` TEXT,
                                    `sha256IntegrityHash` TEXT NOT NULL,
                                    `createdAt` INTEGER NOT NULL,
                                    `expiresAt` INTEGER
                                )
                                """.trimIndent()
                            )
                            db.execSQL(
                                """
                                CREATE TABLE `incident_records` (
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
                                CREATE TABLE `stalking_tracker_entries` (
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
                            db.execSQL(
                                """
                                INSERT INTO `incident_records` VALUES (
                                    1, 'INC-V3-001', 'THREATS', 'TELEGRAM', '2026-11-15', '11:00',
                                    0, 0, 'CIPHER', '00112233445566778899aabb', NULL, NULL, NULL, NULL, 100, 100
                                )
                                """.trimIndent()
                            )
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                    })
                    .build()
            )
            val sqliteDb = helper.writableDatabase
            SafetyDatabase.MIGRATION_3_4.migrate(sqliteDb)

            // Verify existing v3 row survived with default cryptoVersion == 1 and suspect_identities table exists
            sqliteDb.query("SELECT incidentCode, cryptoVersion FROM incident_records WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("INC-V3-001", c.getString(0))
                assertEquals(1, c.getInt(1))
            }
            sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='suspect_identities'").use { c ->
                assertTrue(c.moveToFirst())
            }
            sqliteDb.close()
            helper.close()
        } finally {
            dbFile.delete()
        }
    }

    @Test
    fun `manifest declares disguise aliases and preserves zero internet and backup disabled`() {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).first { it.exists() }
        val xml = manifestFile.readText()
        assertTrue(xml.contains("MainAliasDefault"))
        assertTrue(xml.contains("MainAliasNotes"))
        assertTrue(xml.contains("MainAliasCalculator"))
        assertTrue(xml.contains("android:allowBackup=\"false\""))
        assertTrue(xml.contains("android.permission.INTERNET") && xml.contains("tools:node=\"remove\""))
    }
}
