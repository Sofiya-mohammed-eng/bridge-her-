package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.EvidenceRecordEntity
import com.example.data.local.SafetyDatabase
import com.example.evidence.EvidenceDecryptOutcome
import com.example.safetyhub.IncidentCategory
import com.example.safetyhub.IncidentDraftInput
import com.example.safetyhub.IncidentPdfExporter
import com.example.safetyhub.IncidentPlatform
import com.example.security.DiagnosticsLogger
import com.example.security.KeystoreCryptoManager
import com.example.security.PinLockoutPolicy
import com.example.security.SecretKeyProvider
import com.example.security.SoftwareFallbackKeyProvider
import com.example.security.VaultKeyManager
import com.example.ui.viewmodel.SafeHerViewModel
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.UUID
import javax.crypto.SecretKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StabilizationAndRecoveryTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        DiagnosticsLogger.clearLogs(context)
    }

    @After
    fun tearDown() {
        DiagnosticsLogger.clearLogs(context)
    }

    private suspend fun waitUntil(timeoutMs: Long = 10_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            delay(25L)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
    }

    private suspend fun pumpMainAndIo(durationMs: Long) {
        val deadline = System.currentTimeMillis() + durationMs
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            delay(20L)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
    }

    @Test
    fun `pin lockout policy enforces zero delay under 5 attempts and exponential increasing delay from attempt 5`() {
        assertEquals(0, PinLockoutPolicy.lockoutDurationSeconds(1))
        assertEquals(0, PinLockoutPolicy.lockoutDurationSeconds(4))
        assertFalse(PinLockoutPolicy.isLockoutTriggered(4))

        assertTrue(PinLockoutPolicy.isLockoutTriggered(5))
        assertEquals(30, PinLockoutPolicy.lockoutDurationSeconds(5))
        assertEquals(60, PinLockoutPolicy.lockoutDurationSeconds(6))
        assertEquals(120, PinLockoutPolicy.lockoutDurationSeconds(7))
        assertEquals(240, PinLockoutPolicy.lockoutDurationSeconds(8))
        assertEquals(300, PinLockoutPolicy.lockoutDurationSeconds(9))
        assertEquals(300, PinLockoutPolicy.lockoutDurationSeconds(15))
    }

    @Test
    fun `keystore failure never overwrites existing dek_envelope and records error cleanly`() {
        val tempDir = Files.createTempDirectory("safeher_dek_preserve").toFile()
        try {
            val workingCrypto = KeystoreCryptoManager(SoftwareFallbackKeyProvider())
            val workingVkm = VaultKeyManager(tempDir, workingCrypto)
            val originalDek = workingVkm.getOrCreateDek()
            val envelopeFile = File(tempDir, "dek_envelope.json")
            assertTrue(envelopeFile.isFile)
            val originalEnvelopeBytes = envelopeFile.readBytes()

            val failingProvider = object : SecretKeyProvider {
                override fun getOrCreateKey(): SecretKey {
                    throw IllegalStateException("Simulated StrongBox / TEE unavailable")
                }

                override fun isHardwareBackedKeystore(): Boolean = false
            }
            val failingCrypto = KeystoreCryptoManager(failingProvider)
            val failingVkm = VaultKeyManager(tempDir, failingCrypto)

            var threw = false
            try {
                failingVkm.getOrCreateDek()
            } catch (_: IllegalStateException) {
                threw = true
            }
            assertTrue("Expected IllegalStateException when KEK unwrap fails", threw)
            assertNotNull(failingCrypto.getKeystoreError())
            assertArrayEquals(
                "Existing dek_envelope.json must never be overwritten on Keystore error",
                originalEnvelopeBytes,
                envelopeFile.readBytes()
            )
            assertArrayEquals(
                originalDek.encoded,
                VaultKeyManager(tempDir, workingCrypto).getOrCreateDek().encoded
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `vault full roundtrip covers first run pin 5-try lockout unlock add view export and delete`() = runBlocking {
        val app = context.applicationContext as SafeHerApplication
        val vm = SafeHerViewModel(context, app.container)

        waitUntil { vm.isSettingsLoaded.value }
        var cleared1 = false
        vm.deleteAllLocalData { cleared1 = true }
        waitUntil { cleared1 && !vm.privacySettings.value.hasVaultPinConfigured && vm.evidenceRecords.value.isEmpty() }

        // 1. Setup PIN
        vm.setupOrChangeVaultPin("2580")
        waitUntil { vm.privacySettings.value.hasVaultPinConfigured && vm.vaultState.value.isUnlocked }

        // 2. Lock and fail 5 wrong PIN attempts -> must lock out even for the right PIN during cooldown
        vm.lockVault()
        assertFalse(vm.vaultState.value.isUnlocked)
        repeat(5) { attempt ->
            val beforeAttempts = vm.vaultState.value.failedPinAttempts
            vm.unlockVaultWithPin("9999")
            waitUntil { vm.vaultState.value.failedPinAttempts == beforeAttempts + 1 }
        }
        assertTrue(vm.vaultState.value.lockoutRemainingSeconds > 0)
        assertFalse(vm.vaultState.value.isUnlocked)
        vm.unlockVaultWithPin("2580")
        pumpMainAndIo(80L)
        assertFalse("Unlocking during active lockout must be rejected", vm.vaultState.value.isUnlocked)

        // 3. Re-authenticate via PIN change / fresh VM unlock check and verify full manual evidence CRUD
        val vm2 = SafeHerViewModel(context, app.container)
        waitUntil { vm2.isSettingsLoaded.value }
        vm2.unlockVaultWithPin("2580")
        waitUntil { vm2.vaultState.value.isUnlocked }

        var savedDone = false
        vm2.createManualVaultEvidence(
            sourceAppName = "Telegram",
            senderInfo = "@attacker_test",
            category = "Blackmail",
            messageText = "Send money or I will share photos",
            userNotes = "Manual vault test note",
            attachmentUri = null
        ) { ok ->
            savedDone = ok
        }
        waitUntil { savedDone && vm2.evidenceRecords.value.isNotEmpty() }

        val record = vm2.evidenceRecords.value.first()
        vm2.openEvidenceDetail(record.id)
        waitUntil { vm2.vaultState.value.selectedEvidence != null }

        val detail = vm2.vaultState.value.selectedEvidence!!
        assertTrue(detail.integrityVerified)
        assertTrue(detail.record.sha256IntegrityHash.isNotBlank())
        assertEquals("Send money or I will share photos", detail.payload.messageText)

        // Prepare & export report to a temp file URI
        vm2.prepareExportReport(record.id)
        waitUntil { !vm2.vaultState.value.pendingExportReport.isNullOrBlank() }
        val exportFile = File.createTempFile("safeher_vault_export_", ".txt", context.cacheDir)
        vm2.writeExportToUri(Uri.fromFile(exportFile))
        waitUntil { vm2.vaultState.value.pendingExportReport == null }
        val exportedText = exportFile.readText(Charsets.UTF_8)
        assertTrue(exportedText.contains(record.referenceNumber))
        assertTrue(exportedText.contains("SHA-256"))
        exportFile.delete()

        // Delete item and verify cleanup
        vm2.deleteEvidence(record.id)
        waitUntil { vm2.evidenceRecords.value.none { it.id == record.id } }
        var clearedEnd = false
        vm2.deleteAllLocalData { clearedEnd = true }
        waitUntil { clearedEnd && !vm2.privacySettings.value.hasVaultPinConfigured }
    }

    @Test
    fun `evidence assistant full roundtrip create edit pdf export delete and error surfacing`() = runBlocking {
        val app = context.applicationContext as SafeHerApplication
        val vm = SafeHerViewModel(context, app.container)

        waitUntil { vm.isSettingsLoaded.value && !vm.incidentsUiState.value.isLoading }
        var clearedInit = false
        vm.deleteAllLocalData { clearedInit = true }
        waitUntil { clearedInit && vm.incidentsUiState.value.items.isEmpty() }

        // Create incident
        vm.saveIncident(
            IncidentDraftInput(
                category = IncidentCategory.DIGITAL_BLACKMAIL,
                platform = IncidentPlatform.TELEGRAM,
                incidentDate = "2026-12-01",
                incidentTime = "14:20",
                suspectUsername = "@test_handle",
                phone = "+251900000000",
                description = "Repeated blackmail demands",
                preservedOriginalMessage = "Pay today",
                evidenceNotes = "Saved locally"
            )
        )
        waitUntil { vm.incidentsUiState.value.items.size == 1 }
        val created = vm.incidentsUiState.value.items.first()
        assertEquals("@test_handle", created.details.suspectUsername)

        // Edit incident
        vm.saveIncident(
            IncidentDraftInput(
                id = created.id,
                category = IncidentCategory.DIGITAL_BLACKMAIL,
                platform = IncidentPlatform.TELEGRAM,
                incidentDate = created.incidentDate,
                incidentTime = created.incidentTime,
                suspectUsername = "@updated_handle",
                phone = created.details.phone,
                description = "Updated description details",
                preservedOriginalMessage = created.details.preservedOriginalMessage,
                evidenceNotes = created.details.evidenceNotes
            )
        )
        waitUntil { vm.incidentsUiState.value.items.firstOrNull()?.details?.suspectUsername == "@updated_handle" }

        // Export PDF to file URI and check %PDF header
        val pdfFile = File.createTempFile("safeher_incidents_", ".pdf", context.cacheDir)
        vm.exportIncidentsPdfToUri(Uri.fromFile(pdfFile))
        waitUntil { pdfFile.length() > 10L }
        val pdfBytes = pdfFile.readBytes()
        assertEquals("%PDF-", String(pdfBytes.copyOfRange(0, 5), Charsets.US_ASCII))
        pdfFile.delete()

        // Also test IncidentPdfExporter directly on empty & non-empty streams
        val directOut = ByteArrayOutputStream()
        assertTrue(IncidentPdfExporter.exportToPdf(vm.incidentsUiState.value.items, directOut))
        assertTrue(String(directOut.toByteArray().copyOfRange(0, 5), Charsets.US_ASCII) == "%PDF-")

        // Delete incident
        vm.deleteIncident(created.id)
        waitUntil { vm.incidentsUiState.value.items.isEmpty() }

        // Verify decryption failure on Vault record surfaces Failure and writes DiagnosticsLogger
        val corruptedRecord = EvidenceRecordEntity(
            id = UUID.randomUUID().toString(),
            referenceNumber = "SH-CORRUPT-001",
            alertId = null,
            sourceAppName = "Telegram",
            senderInfo = "@bad",
            category = "Threat",
            riskLevel = "HIGH",
            summaryText = "Corrupt test",
            encryptedPayloadFileName = "missing_corrupt_payload.bin",
            payloadIvHex = "invalid_hex_iv",
            encryptedAttachmentFileName = null,
            attachmentIvHex = null,
            attachmentMimeType = null,
            sha256IntegrityHash = "00",
            expiresAt = null,
            createdAt = System.currentTimeMillis()
        )
        app.container.database.evidenceDao().insertEvidence(corruptedRecord)
        val decryptOutcome = app.container.evidenceVaultRepository.decryptEvidenceDetailed(corruptedRecord.id)
        assertTrue(decryptOutcome is EvidenceDecryptOutcome.Failure)
        assertTrue(DiagnosticsLogger.getLogs(context).isNotEmpty())

        var cleared2 = false
        vm.deleteAllLocalData { cleared2 = true }
        waitUntil { cleared2 && vm.evidenceRecords.value.isEmpty() }
    }

    @Test
    fun `share sheet handles null intent null extras and invalid uri without crashing or creating records`() = runBlocking {
        val app = context.applicationContext as SafeHerApplication
        val vm = SafeHerViewModel(context, app.container)
        waitUntil { vm.isSettingsLoaded.value }
        var clearedShare = false
        vm.deleteAllLocalData { clearedShare = true }
        waitUntil {
            clearedShare &&
                vm.evidenceRecords.value.isEmpty() &&
                vm.incidentsUiState.value.items.isEmpty() &&
                vm.alerts.value.isEmpty()
        }

        // 1. Null intent
        vm.handleIncomingShareIntent(null)

        // 2. Empty ACTION_SEND with null stream and blank text
        val emptyShare = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_TEXT, "   ")
        }
        vm.handleIncomingShareIntent(emptyShare)

        // 3. ACTION_SEND with invalid/unreadable content URI
        val invalidUriShare = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, Uri.parse("content://com.safeher.invalid.provider/nonexistent/999"))
        }
        vm.handleIncomingShareIntent(invalidUriShare)

        pumpMainAndIo(200L)
        assertTrue(vm.evidenceRecords.value.isEmpty())
        assertTrue(vm.incidentsUiState.value.items.isEmpty())
        assertTrue(vm.alerts.value.isEmpty())
    }

    @Test
    fun `diagnostics logger caps stored entries at 20 and clears cleanly`() {
        DiagnosticsLogger.clearLogs(context)
        repeat(25) { idx ->
            DiagnosticsLogger.logError(context, "Screen$idx", IllegalStateException("Error $idx"))
        }
        val logs = DiagnosticsLogger.getLogs(context)
        assertEquals(20, logs.size)
        assertEquals("Screen24", logs.first().screenName)

        DiagnosticsLogger.clearLogs(context)
        assertTrue(DiagnosticsLogger.getLogs(context).isEmpty())
    }
}
