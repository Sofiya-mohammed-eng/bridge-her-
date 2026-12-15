package com.example

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.IncidentAttachmentDao
import com.example.data.local.IncidentAttachmentEntity
import com.example.data.local.IncidentRecordDao
import com.example.data.local.IncidentRecordEntity
import com.example.data.local.SafetyDatabase
import com.example.data.local.StalkingTrackerDao
import com.example.data.local.StalkingTrackerEntity
import com.example.data.local.SuspectIdentityDao
import com.example.data.local.SuspectIdentityEntity
import com.example.safetyhub.AttachmentKind
import com.example.safetyhub.CaptureMethod
import com.example.safetyhub.CapturedFieldValue
import com.example.safetyhub.EvidenceStrengthLevel
import com.example.safetyhub.FieldStability
import com.example.safetyhub.IncidentAttachmentView
import com.example.safetyhub.IncidentAssistantRepository
import com.example.safetyhub.IncidentCategory
import com.example.safetyhub.IncidentDetailsPayload
import com.example.safetyhub.IncidentDraftInput
import com.example.safetyhub.IncidentPdfExporter
import com.example.safetyhub.IncidentPlatform
import com.example.safetyhub.IncidentRecordView
import com.example.safetyhub.PendingAttachmentDraft
import com.example.safetyhub.PlatformEvidenceGuide
import com.example.safetyhub.PlatformFieldKey
import com.example.safetyhub.StalkingTrackerRepository
import com.example.safetyhub.SuspectIdentityDraftInput
import com.example.safetyhub.SuspectIdentityRepository
import com.example.security.ChunkedFileCrypto
import com.example.security.KeystoreCryptoManager
import com.example.security.Sha256Integrity
import com.example.security.SoftwareFallbackKeyProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.SecureRandom
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Part1EvidenceCaptureTest {

    private class InMemoryIncidentDao : IncidentRecordDao {
        private val items = MutableStateFlow<List<IncidentRecordEntity>>(emptyList())
        private var nextId = 1L
        override fun observeAllIncidents(): Flow<List<IncidentRecordEntity>> = items
        override suspend fun getAllOnce(): List<IncidentRecordEntity> = items.value
        override fun observeIncidentCount(): Flow<Int> = items.map { it.size }
        override suspend fun getIncidentById(id: Long): IncidentRecordEntity? = items.value.firstOrNull { it.id == id }
        override suspend fun insertIncident(entity: IncidentRecordEntity): Long {
            val id = if (entity.id == 0L) nextId++ else entity.id
            items.value = items.value.filterNot { it.id == id } + entity.copy(id = id)
            return id
        }
        override suspend fun updateIncident(entity: IncidentRecordEntity) {
            items.value = items.value.map { if (it.id == entity.id) entity else it }
        }
        override suspend fun deleteIncidentById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
        override suspend fun clearAllIncidents() {
            items.value = emptyList()
        }
    }

    private class InMemoryAttachmentDao : IncidentAttachmentDao {
        private val items = MutableStateFlow<List<IncidentAttachmentEntity>>(emptyList())
        private var nextId = 1L
        override fun observeAllAttachments(): Flow<List<IncidentAttachmentEntity>> = items
        override suspend fun getByIncidentId(incidentId: Long): List<IncidentAttachmentEntity> =
            items.value.filter { it.incidentId == incidentId }
        override suspend fun getAllOnce(): List<IncidentAttachmentEntity> = items.value
        override suspend fun insertAttachment(entity: IncidentAttachmentEntity): Long {
            val id = if (entity.id == 0L) nextId++ else entity.id
            items.value = items.value + entity.copy(id = id)
            return id
        }
        override suspend fun deleteById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
        override suspend fun deleteByIncidentId(incidentId: Long) {
            items.value = items.value.filterNot { it.incidentId == incidentId }
        }
        override suspend fun clearAll() {
            items.value = emptyList()
        }
    }

    private class InMemorySuspectDao : SuspectIdentityDao {
        private val items = MutableStateFlow<List<SuspectIdentityEntity>>(emptyList())
        private var nextId = 1L
        override fun observeAll(): Flow<List<SuspectIdentityEntity>> = items
        override suspend fun getAllOnce(): List<SuspectIdentityEntity> = items.value
        override suspend fun getByIncidentId(incidentId: Long): SuspectIdentityEntity? =
            items.value.firstOrNull { it.incidentId == incidentId }
        override suspend fun upsert(entity: SuspectIdentityEntity): Long {
            val existing = items.value.firstOrNull { it.incidentId == entity.incidentId }
            val id = existing?.id ?: if (entity.id == 0L) nextId++ else entity.id
            items.value = items.value.filterNot { it.incidentId == entity.incidentId } + entity.copy(id = id)
            return id
        }
        override suspend fun deleteByIncidentId(incidentId: Long) {
            items.value = items.value.filterNot { it.incidentId == incidentId }
        }
        override suspend fun clearAll() {
            items.value = emptyList()
        }
    }

    private class InMemoryStalkingDao : StalkingTrackerDao {
        private val items = MutableStateFlow<List<StalkingTrackerEntity>>(emptyList())
        private var nextId = 1L
        override fun observeAllEntries(): Flow<List<StalkingTrackerEntity>> = items
        override suspend fun getAllOnce(): List<StalkingTrackerEntity> = items.value
        override fun observeEntryCount(): Flow<Int> = items.map { it.size }
        override suspend fun getEntryById(id: Long): StalkingTrackerEntity? = items.value.firstOrNull { it.id == id }
        override suspend fun insertEntry(entity: StalkingTrackerEntity): Long {
            val id = if (entity.id == 0L) nextId++ else entity.id
            items.value = items.value + entity.copy(id = id)
            return id
        }
        override suspend fun markConvertedToIncident(entryId: Long, incidentId: Long) {
            items.value = items.value.map {
                if (it.id == entryId) it.copy(convertedIncidentId = incidentId) else it
            }
        }
        override suspend fun deleteEntryById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
        override suspend fun clearAllEntries() {
            items.value = emptyList()
        }
    }

    @Test
    fun `chunked file crypto encrypts and decrypts multi-megabyte stream and detects tampering`() {
        val tempDir = Files.createTempDirectory("safeher_chunk_test").toFile()
        try {
            val kg = KeyGenerator.getInstance("AES").apply { init(256) }
            val dek = kg.generateKey()

            // 2.3 MB spans 3 chunks (1MB + 1MB + 0.3MB)
            val plain = ByteArray(2_350_000)
            SecureRandom().nextBytes(plain)
            val expectedSha = Sha256Integrity.digestHex(plain)

            val encFile = File(tempDir, "video.shcf")
            val encryptRes = ChunkedFileCrypto.encryptStreamToFile(ByteArrayInputStream(plain), encFile, dek)
            assertEquals(plain.size.toLong(), encryptRes.plainByteSize)
            assertEquals(3, encryptRes.chunkCount)
            assertEquals(expectedSha, encryptRes.sha256Hex)

            val out = ByteArrayOutputStream()
            ChunkedFileCrypto.decryptFileToStream(encFile, dek, out)
            assertArrayEquals(plain, out.toByteArray())

            // Tampering inside encrypted payload must fail GCM tag verification
            val corrupted = encFile.readBytes()
            corrupted[corrupted.size - 10] = (corrupted[corrupted.size - 10].toInt() xor 0x5A).toByte()
            val badFile = File(tempDir, "tampered.shcf").apply { writeBytes(corrupted) }
            var tamperedFailed = false
            try {
                ChunkedFileCrypto.decryptFileToStream(badFile, dek, ByteArrayOutputStream())
            } catch (_: Throwable) {
                tamperedFailed = true
            }
            assertTrue("Tampered chunk must fail GCM authentication", tamperedFailed)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `platform guidance provides STABLE and CAN_CHANGE fields WhatsApp wa_me builder and Facebook ID extractor`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Does not change", context.getString(R.string.stability_badge_stable))
        assertEquals("Can change", context.getString(R.string.stability_badge_can_change))

        // Check all 7 platforms have guidance, non-empty fields, and ALL STABLE fields precede CAN_CHANGE fields
        for (platform in IncidentPlatform.entries) {
            val spec = PlatformEvidenceGuide.guidanceFor(platform)
            assertTrue("Missing fields for $platform", spec.fields.isNotEmpty())
            var seenCanChange = false
            for (field in spec.fields) {
                if (field.stability == FieldStability.CAN_CHANGE) {
                    seenCanChange = true
                } else if (seenCanChange) {
                    throw AssertionError("Platform $platform has STABLE field ${field.key} after CAN_CHANGE field")
                }
            }
        }
        val tg = PlatformEvidenceGuide.guidanceFor(IncidentPlatform.TELEGRAM)
        assertNotNull(tg.warningBannerRes)
        assertEquals(FieldStability.STABLE, tg.fields.first { it.key == PlatformFieldKey.STABLE_ID }.stability)
        assertEquals(FieldStability.CAN_CHANGE, tg.fields.first { it.key == PlatformFieldKey.CURRENT_USERNAME }.stability)

        val tt = PlatformEvidenceGuide.guidanceFor(IncidentPlatform.TIKTOK)
        assertTrue(tt.isWeakerEvidencePlatform)
        assertNotNull(tt.warningBannerRes)

        // WhatsApp wa.me builder
        assertEquals("https://wa.me/251911223344", PlatformEvidenceGuide.buildWaMeLink("+251 911-223-344"))
        assertNull(PlatformEvidenceGuide.buildWaMeLink("123"))

        // Facebook numeric ID extractor
        assertEquals(
            "100012345678901",
            PlatformEvidenceGuide.extractFacebookNumericId("https://www.facebook.com/profile.php?id=100012345678901&mibextid=ZbWKwL")
        )
        assertEquals(
            "100098765432100",
            PlatformEvidenceGuide.extractFacebookNumericId("https://facebook.com/100098765432100")
        )
        assertNull(PlatformEvidenceGuide.extractFacebookNumericId("https://facebook.com/custom.name"))
    }

    @Test
    fun `evidence strength analyzer scores stable identifiers higher than handle alone`() {
        val weak = PlatformEvidenceGuide.assessStrength(
            platform = IncidentPlatform.TIKTOK,
            category = IncidentCategory.ONLINE_HARASSMENT,
            suspectDraft = SuspectIdentityDraftInput(
                platform = IncidentPlatform.TIKTOK,
                currentUsername = CapturedFieldValue("@random_user")
            ),
            fallbackPhone = "",
            fallbackUsername = "@random_user",
            fallbackProfileUrl = "",
            relevantUrls = "",
            preservedMessage = "",
            description = "",
            attachmentCount = 0,
            hasLegacyScreenshot = false,
            hasProfileScreenshot = false,
            hasChatExport = false
        )
        assertEquals(EvidenceStrengthLevel.WEAK, weak.level)
        assertTrue(weak.tipResList.isNotEmpty())

        val strong = PlatformEvidenceGuide.assessStrength(
            platform = IncidentPlatform.TELEGRAM,
            category = IncidentCategory.DIGITAL_BLACKMAIL,
            suspectDraft = SuspectIdentityDraftInput(
                platform = IncidentPlatform.TELEGRAM,
                stableNumericIdOrProfileId = CapturedFieldValue("5918273645"),
                phoneNumberIntl = CapturedFieldValue("+251911223344"),
                chatExportAttached = true
            ),
            fallbackPhone = "+251911223344",
            fallbackUsername = "@extorter",
            fallbackProfileUrl = "https://t.me/extorter",
            relevantUrls = "https://t.me/publicgrp/45",
            preservedMessage = "Send 5000 birr or else",
            description = "Repeated blackmail attempts captured.",
            attachmentCount = 2,
            hasLegacyScreenshot = false,
            hasProfileScreenshot = true,
            hasChatExport = true
        )
        assertEquals(EvidenceStrengthLevel.STRONG, strong.level)
    }

    @Test
    fun `timeline grouper prioritizes phone then numeric ID then handle and detects 3-within-14-day pattern`() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 1_760_000_000_000L
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)

        fun makeIncident(id: Long, daysAgo: Long, phone: String = "", user: String = "", count: Int = 1): IncidentRecordView {
            val ts = now - daysAgo * dayMs
            return IncidentRecordView(
                id = id,
                incidentCode = "INC-$id",
                category = IncidentCategory.CYBERSTALKING,
                platform = IncidentPlatform.WHATSAPP,
                incidentDate = fmt.format(java.util.Date(ts)),
                incidentTime = "10:00",
                repeatedIncident = count > 1,
                reportedToPlatform = false,
                details = IncidentDetailsPayload(suspectUsername = user, phone = phone),
                hasNonIntimateScreenshot = false,
                attachmentMimeType = null,
                linkedAlertId = null,
                createdAt = ts,
                updatedAt = ts,
                occurrenceCount = count
            )
        }

        // Same phone number despite changing username -> grouped into 1 STABLE group & triggers pattern (>=3 in 14d)
        val incidents = listOf(
            makeIncident(1, 1, phone = "+251 911 001 122", user = "@name_one"),
            makeIncident(2, 4, phone = "251911001122", user = "@name_two"),
            makeIncident(3, 9, phone = "+251-911-001122", user = "@name_three")
        )
        val groups = PlatformEvidenceGuide.groupAndEvaluate(incidents, referenceNowMs = now)
        assertEquals(1, groups.size)
        assertTrue(groups.first().groupKey.isStableIdentifier)
        assertEquals(3, groups.first().totalOccurrences)
        assertTrue(groups.first().patternThresholdMet)
        val summary = PlatformEvidenceGuide.evaluateOverallPattern(groups)
        assertTrue(summary.patternDetected)
    }

    @Test
    fun `migration from stalking tracker to unified incidents is lossless and idempotent and zero-ncii blocks media`() = runBlocking {
        val tempDir = Files.createTempDirectory("safeher_migrate_test").toFile()
        try {
            val crypto = KeystoreCryptoManager(SoftwareFallbackKeyProvider())
            val incDao = InMemoryIncidentDao()
            val attDao = InMemoryAttachmentDao()
            val suspectDao = InMemorySuspectDao()
            val stalkingDao = InMemoryStalkingDao()

            val stalkingRepo = StalkingTrackerRepository(stalkingDao, crypto)
            val suspectRepo = SuspectIdentityRepository(
                context = null,
                suspectDao = suspectDao,
                cryptoManager = crypto,
                attachmentsRootDir = tempDir
            )
            val incRepo = IncidentAssistantRepository(
                context = null,
                incidentDao = incDao,
                cryptoManager = crypto,
                attachmentsRootDir = tempDir,
                suspectIdentityRepository = suspectRepo,
                incidentAttachmentDao = attDao
            )

            stalkingRepo.addEntry(
                dateLabel = "2026-11-15",
                timeLabel = "20:00",
                platform = IncidentPlatform.TELEGRAM,
                username = "@stalker_legacy",
                description = "Created 3 new accounts after blocking.",
                contactedBefore = true,
                usedAnotherAccount = true
            )

            val firstRun = incRepo.migrateStalkingEntriesToIncidentsIfNeeded(stalkingRepo, stalkingDao)
            assertEquals(1, firstRun)
            val secondRun = incRepo.migrateStalkingEntriesToIncidentsIfNeeded(stalkingRepo, stalkingDao)
            assertEquals(0, secondRun)

            val migratedIncidents = incRepo.observeAllIncidents().first()
            assertEquals(1, migratedIncidents.size)
            assertEquals(IncidentCategory.CYBERSTALKING, migratedIncidents.first().category)
            assertEquals("@stalker_legacy", migratedIncidents.first().details.suspectUsername)
            assertNotNull(stalkingDao.getAllOnce().first().convertedIncidentId)

            // Zero-NCII test: saving NON_CONSENSUAL_SHARING must refuse screenshot/video attachments
            val nciiId = incRepo.saveIncident(
                IncidentDraftInput(
                    category = IncidentCategory.NON_CONSENSUAL_SHARING,
                    platform = IncidentPlatform.TELEGRAM,
                    incidentDate = "2026-11-20",
                    description = "Threatened to share image",
                    approvedScreenshotBytes = byteArrayOf(1, 2, 3, 4),
                    pendingAttachmentsToAdd = listOf(
                        PendingAttachmentDraft(
                            kind = AttachmentKind.SCREENSHOT,
                            originalFileName = "secret.png",
                            mimeType = "image/png",
                            byteSize = 4,
                            rawBytes = byteArrayOf(1, 2, 3, 4)
                        ),
                        PendingAttachmentDraft(
                            kind = AttachmentKind.CHAT_EXPORT,
                            originalFileName = "export.json",
                            mimeType = "application/json",
                            byteSize = 12,
                            rawBytes = "{\"ok\":true}".toByteArray()
                        )
                    )
                )
            )
            val nciiSaved = incRepo.getIncidentById(nciiId)!!
            assertFalse(nciiSaved.hasNonIntimateScreenshot)
            assertEquals(1, nciiSaved.attachments.size)
            assertEquals(AttachmentKind.CHAT_EXPORT, nciiSaved.attachments.first().attachmentKind)

            // PDF export contains occurrence count, capture timestamp, and SHA-256 digests
            val pdfLines = IncidentPdfExporter.buildReportLines(listOf(nciiSaved))
            assertTrue(pdfLines.any { it.contains("export.json") })
            assertTrue(pdfLines.any { it.contains("SHA-256:") })
            assertTrue(pdfLines.any { it.contains("Occurrences Count:") })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `room database migration 5 to 6 preserves incident rows and creates incident_attachments table`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_5_6_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(5) {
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
                                `cryptoVersion` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO incident_records
                            (incidentCode, category, platform, incidentDate, incidentTime, repeatedIncident, reportedToPlatform, encryptedDetailsPayload, payloadIvHex, createdAt, updatedAt, cryptoVersion)
                            VALUES ('INC-LEGACY-1', 'THREATS', 'TELEGRAM', '2026-10-01', '12:00', 0, 0, 'abc', '001122', 1000, 1000, 1)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val rawDb = helper.writableDatabase
        SafetyDatabase.MIGRATION_5_6.migrate(rawDb)

        rawDb.query("SELECT incidentCode, occurrenceCount, captureTimestampMs FROM incident_records").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("INC-LEGACY-1", c.getString(0))
            assertEquals(1, c.getInt(1))
            assertEquals(0L, c.getLong(2))
        }
        rawDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='incident_attachments'").use { c ->
            assertTrue("incident_attachments table must exist after MIGRATION_5_6", c.moveToFirst())
        }
        rawDb.close()
        context.deleteDatabase(dbName)
    }
}
