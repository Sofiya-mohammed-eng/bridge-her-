package com.example

import com.example.ai.EthiopianTextThreatEngine
import com.example.ai.LanguagePreference
import com.example.ai.ThreatCategory
import com.example.data.local.IncidentRecordDao
import com.example.data.local.IncidentRecordEntity
import com.example.data.local.SafetyDatabase
import com.example.data.local.StalkingTrackerDao
import com.example.data.local.StalkingTrackerEntity
import com.example.safetyhub.EthiopiaHelpDirectory
import com.example.safetyhub.IncidentAssistantRepository
import com.example.safetyhub.IncidentCategory
import com.example.safetyhub.IncidentDraftInput
import com.example.safetyhub.IncidentPdfExporter
import com.example.safetyhub.IncidentPlatform
import com.example.safetyhub.IncidentRecordView
import com.example.safetyhub.ScreenshotCheckOutcome
import com.example.safetyhub.StalkingPatternAnalyzer
import com.example.safetyhub.StalkingTrackerEntryView
import com.example.safetyhub.StalkingTrackerRepository
import com.example.security.KeystoreCryptoManager
import com.example.security.SoftwareFallbackKeyProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.xml.parsers.DocumentBuilderFactory

class SafetyHubAndLocalizationTest {

    private class FakeIncidentRecordDao : IncidentRecordDao {
        private val items = MutableStateFlow<List<IncidentRecordEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAllIncidents(): Flow<List<IncidentRecordEntity>> = items
        override suspend fun getAllOnce(): List<IncidentRecordEntity> = items.value
        override fun observeIncidentCount(): Flow<Int> = items.map { it.size }
        override suspend fun getIncidentById(id: Long): IncidentRecordEntity? =
            items.value.firstOrNull { it.id == id }

        override suspend fun insertIncident(entity: IncidentRecordEntity): Long {
            val assigned = if (entity.id == 0L) nextId++ else entity.id
            val stored = entity.copy(id = assigned)
            items.value = items.value.filterNot { it.id == assigned } + stored
            return assigned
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

    private class FakeStalkingTrackerDao : StalkingTrackerDao {
        private val items = MutableStateFlow<List<StalkingTrackerEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAllEntries(): Flow<List<StalkingTrackerEntity>> = items
        override suspend fun getAllOnce(): List<StalkingTrackerEntity> = items.value
        override fun observeEntryCount(): Flow<Int> = items.map { it.size }
        override suspend fun getEntryById(id: Long): StalkingTrackerEntity? =
            items.value.firstOrNull { it.id == id }

        override suspend fun insertEntry(entity: StalkingTrackerEntity): Long {
            val assigned = if (entity.id == 0L) nextId++ else entity.id
            val stored = entity.copy(id = assigned)
            items.value = items.value.filterNot { it.id == assigned } + stored
            return assigned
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
    fun `incident assistant repository encrypts details performs CRUD and sorts chronologically`() = runBlocking {
        val tempDir = Files.createTempDirectory("safeher_inc_test").toFile()
        try {
            val dao = FakeIncidentRecordDao()
            val crypto = KeystoreCryptoManager(SoftwareFallbackKeyProvider())
            val repo = IncidentAssistantRepository(
                context = null,
                incidentDao = dao,
                cryptoManager = crypto,
                attachmentsRootDir = tempDir
            )

            val verbatimMessage = "Original exact message?! ዛሬ ማታ እንዳትቀሪ"
            val idOld = repo.saveIncident(
                IncidentDraftInput(
                    category = IncidentCategory.ONLINE_HARASSMENT,
                    platform = IncidentPlatform.TELEGRAM,
                    incidentDate = "2026-11-10",
                    incidentTime = "09:15",
                    suspectUsername = "@example_acct",
                    description = "Sent hostile messages in group chat.",
                    preservedOriginalMessage = verbatimMessage,
                    approvedScreenshotBytes = byteArrayOf(1, 2, 3, 4),
                    approvedScreenshotMime = "image/png"
                )
            )

            val idNew = repo.saveIncident(
                IncidentDraftInput(
                    category = IncidentCategory.CYBERSTALKING,
                    platform = IncidentPlatform.WHATSAPP,
                    incidentDate = "2026-11-28",
                    incidentTime = "21:30",
                    suspectUsername = "@repeat_sender",
                    description = "Repeated missed calls and messages.",
                    repeatedIncident = true
                )
            )

            val rawOld = dao.getIncidentById(idOld)!!
            // Verify sensitive details payload is AES-256-GCM encrypted (not plaintext)
            assertFalse(rawOld.encryptedDetailsPayload.contains("Sent hostile messages"))
            assertFalse(rawOld.encryptedDetailsPayload.contains("@example_acct"))
            assertTrue(rawOld.payloadIvHex.length >= 24)
            assertNotNull(rawOld.encryptedAttachmentFileName)

            val list = repo.observeAllIncidents().first()
            assertEquals(2, list.size)
            assertEquals(idNew, list[0].id)
            assertEquals(idOld, list[1].id)
            assertEquals(verbatimMessage, list[1].details.preservedOriginalMessage)
            assertTrue(list[1].hasNonIntimateScreenshot)

            // Edit older record
            repo.saveIncident(
                IncidentDraftInput(
                    id = idOld,
                    category = IncidentCategory.THREATS,
                    platform = IncidentPlatform.TELEGRAM,
                    incidentDate = "2026-11-10",
                    incidentTime = "09:15",
                    suspectUsername = "@example_acct",
                    description = "Updated description note",
                    reportedToPlatform = true,
                    externalReportReference = "TG-REF-99",
                    preservedOriginalMessage = verbatimMessage
                )
            )
            val updated = repo.getIncidentById(idOld)!!
            assertEquals(IncidentCategory.THREATS, updated.category)
            assertEquals("Updated description note", updated.details.description)
            assertTrue(updated.reportedToPlatform)
            assertEquals("TG-REF-99", updated.details.externalReportReference)

            repo.deleteIncident(idOld)
            assertEquals(1, repo.observeAllIncidents().first().size)

            repo.clearAll()
            assertTrue(repo.observeAllIncidents().first().isEmpty())
            assertEquals(0, tempDir.listFiles()?.size ?: 0)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `screenshot screening blocks intimate skin-heavy frames and allows safe screenshots`() {
        val dao = FakeIncidentRecordDao()
        val repo = IncidentAssistantRepository(
            context = null,
            incidentDao = dao,
            cryptoManager = KeystoreCryptoManager(SoftwareFallbackKeyProvider())
        )
        val w = 64
        val h = 64

        val skinArgb = (0xFF shl 24) or (210 shl 16) or (150 shl 8) or 115
        val skinPixels = IntArray(w * h) { skinArgb }
        val blocked = repo.screenScreenshotRgbGrid(
            argbPixels = skinPixels,
            width = w,
            height = h,
            rawBytes = byteArrayOf(9, 8, 7)
        )
        assertTrue(blocked is ScreenshotCheckOutcome.BlockedIntimateContent)

        val darkArgb = (0xFF shl 24) or (14 shl 16) or (22 shl 8) or 56
        val safePixels = IntArray(w * h) { darkArgb }
        val approved = repo.screenScreenshotRgbGrid(
            argbPixels = safePixels,
            width = w,
            height = h,
            rawBytes = byteArrayOf(1, 2, 3, 4)
        )
        assertTrue(approved is ScreenshotCheckOutcome.SafeApproved)
    }

    @Test
    fun `pdf exporter creates valid pdf stream with incident details and disclaimer`() {
        val sample = IncidentRecordView(
            id = 1L,
            incidentCode = "INC-20261201-AB12C",
            category = IncidentCategory.DIGITAL_BLACKMAIL,
            platform = IncidentPlatform.TELEGRAM,
            incidentDate = "2026-12-01",
            incidentTime = "14:20",
            repeatedIncident = true,
            reportedToPlatform = false,
            details = com.example.safetyhub.IncidentDetailsPayload(
                suspectUsername = "@extort_handle",
                description = "Threatened to share edited photos unless paid.",
                preservedOriginalMessage = "Send money tonight",
                aiRiskLevel = "HIGH"
            ),
            hasNonIntimateScreenshot = true,
            attachmentMimeType = "image/png",
            linkedAlertId = null,
            createdAt = 1700000000000L,
            updatedAt = 1700000000000L
        )
        val lines = IncidentPdfExporter.buildReportLines(listOf(sample))
        assertTrue(lines.any { it.contains("AI Disclaimer:") })
        assertTrue(lines.any { it.contains("INC-20261201-AB12C") })
        assertTrue(lines.any { it.contains("@extort_handle") })

        val out = ByteArrayOutputStream()
        val exported = IncidentPdfExporter.exportToPdf(listOf(sample), out)
        assertTrue(exported)
        val pdfText = out.toByteArray().toString(Charsets.US_ASCII)
        assertTrue(pdfText.startsWith("%PDF-"))
        assertTrue(pdfText.contains("INC-20261201-AB12C"))
    }

    @Test
    fun `stalking pattern analyzer triggers only at threshold within 14 day window`() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 1_760_000_000_000L

        fun entry(id: Long, daysAgo: Long, user: String, prev: Boolean = false, alt: Boolean = false) =
            StalkingTrackerEntryView(
                id = id,
                timestampMs = now - (daysAgo * dayMs),
                dateLabel = "2026-11-20",
                timeLabel = "10:00",
                platform = IncidentPlatform.TELEGRAM,
                username = user,
                normalizedUsername = StalkingPatternAnalyzer.normalizeUsername(user),
                description = "Unwanted contact",
                contactedBefore = prev,
                usedAnotherAccount = alt,
                convertedIncidentId = null,
                createdAt = now - (daysAgo * dayMs)
            )

        // Below threshold (2 entries) -> false
        val below = StalkingPatternAnalyzer.evaluate(
            listOf(entry(1, 1, "@UserA"), entry(2, 3, "usera")),
            referenceNowMs = now
        )
        assertFalse(below.patternDetected)

        // Spread outside 14-day window (1 within window, 2 at 20 and 25 days ago) -> false
        val outsideWindow = StalkingPatternAnalyzer.evaluate(
            listOf(entry(1, 1, "@UserA"), entry(2, 20, "@UserA"), entry(3, 25, "@UserA")),
            referenceNowMs = now
        )
        assertFalse(outsideWindow.patternDetected)

        // 3 entries for normalized handle within 14 days -> true
        val triggeredByHandle = StalkingPatternAnalyzer.evaluate(
            listOf(entry(1, 0, "@UserA"), entry(2, 5, "usera"), entry(3, 13, "UserA")),
            referenceNowMs = now
        )
        assertTrue(triggeredByHandle.patternDetected)
        assertEquals(3, triggeredByHandle.matchingCount)

        // 3 entries using alternate/repeated accounts within 14 days -> true
        val triggeredByAlt = StalkingPatternAnalyzer.evaluate(
            listOf(
                entry(1, 1, "acct1", alt = true),
                entry(2, 4, "acct2", prev = true),
                entry(3, 8, "acct3", alt = true)
            ),
            referenceNowMs = now
        )
        assertTrue(triggeredByAlt.patternDetected)
        assertEquals(3, triggeredByAlt.matchingCount)
    }

    @Test
    fun `stalking tracker repository converts entry to incident draft accurately`() = runBlocking {
        val dao = FakeStalkingTrackerDao()
        val repo = StalkingTrackerRepository(
            trackerDao = dao,
            cryptoManager = KeystoreCryptoManager(SoftwareFallbackKeyProvider())
        )
        val entryId = repo.addEntry(
            dateLabel = "2026-11-29",
            timeLabel = "18:45",
            platform = IncidentPlatform.INSTAGRAM,
            username = "@new_profile",
            description = "Messaged me after I blocked the first account.",
            contactedBefore = true,
            usedAnotherAccount = true
        )
        val entries = repo.observeAllEntries().first()
        assertEquals(1, entries.size)
        val draft = repo.buildIncidentDraftFromEntry(entries.first())
        assertEquals(IncidentCategory.CYBERSTALKING, draft.category)
        assertEquals(IncidentPlatform.INSTAGRAM, draft.platform)
        assertEquals("2026-11-29", draft.incidentDate)
        assertEquals("@new_profile", draft.suspectUsername)
        assertEquals(entryId, draft.sourceStalkingEntryId)
        assertTrue(draft.repeatedIncident)
    }

    @Test
    fun `ethiopia help directory contains verified contacts and safe URI builders`() {
        val orgs = EthiopiaHelpDirectory.organizations
        val ethioCert = orgs.first { it.id == "ethio_cert" }
        val insa = orgs.first { it.id == "insa" }
        val police = orgs.first { it.id == "federal_police" }
        val hiwot = orgs.first { it.id == "hiwot_ethiopia" }

        assertEquals("933", ethioCert.phoneNumber)
        assertEquals("https://www.ethiocert.gov.et/", ethioCert.websiteUrl)
        assertEquals("https://insa.gov.et/", insa.websiteUrl)
        assertEquals("991", police.phoneNumber)
        assertEquals("https://hiwotet.org/", hiwot.websiteUrl)

        assertEquals("tel:933", EthiopiaHelpDirectory.normalizeDialUriString("933"))
        assertEquals("tel:991", EthiopiaHelpDirectory.normalizeDialUriString("991"))
        assertEquals(
            "https://www.ethiocert.gov.et/",
            EthiopiaHelpDirectory.normalizeBrowserUrl("https://www.ethiocert.gov.et/")
        )
        assertEquals("https://insa.gov.et/", EthiopiaHelpDirectory.normalizeBrowserUrl("insa.gov.et/"))
        assertTrue(EthiopiaHelpDirectory.prepareBeforeReportingSteps.isNotEmpty())
        assertTrue(EthiopiaHelpDirectory.reportingSteps.isNotEmpty())
    }

    @Test
    fun `text engine defaults unrecognized local phrasing to safe while preserving original text and disclaimer`() {
        val engine = EthiopianTextThreatEngine()
        val obscureLocalMessage = "Biyyoo dhagaa"
        val res = engine.analyze(obscureLocalMessage, languagePreference = LanguagePreference.ENGLISH)

        assertEquals(obscureLocalMessage, res.originalText)
        assertEquals(ThreatCategory.SAFE, res.category)
        assertFalse(res.isPotentiallyHarmful)
        assertTrue(res.indicatorDisclaimer.isNotBlank())

        // Known threat in Amharic/Oromo/English also preserves originalText verbatim and populates disclaimer
        val threatMsg = "If you don't send 3000 birr I will leak your photos"
        val enRes = engine.analyze(threatMsg, languagePreference = LanguagePreference.ENGLISH)
        val amRes = engine.analyze(threatMsg, languagePreference = LanguagePreference.AMHARIC)
        val omRes = engine.analyze(threatMsg, languagePreference = LanguagePreference.AFAAN_OROMO)
        assertEquals(threatMsg, enRes.originalText)
        assertNotEquals(enRes.explanation, amRes.explanation)
        assertNotEquals(enRes.explanation, omRes.explanation)
        assertTrue(enRes.indicatorDisclaimer.isNotBlank())
        assertTrue(amRes.indicatorDisclaimer.isNotBlank())
        assertTrue(omRes.indicatorDisclaimer.isNotBlank())
    }

    @Test
    fun `string resources maintain 100 percent key parity across en am and om`() {
        val baseDir = findAppResDir()
        val enStrings = parseStringsXml(File(baseDir, "values/strings.xml"))
        val amStrings = parseStringsXml(File(baseDir, "values-am/strings.xml"))
        val omStrings = parseStringsXml(File(baseDir, "values-om/strings.xml"))

        assertEquals("Amharic strings keys must match English", enStrings.keys, amStrings.keys)
        assertEquals("Afaan Oromoo strings keys must match English", enStrings.keys, omStrings.keys)
        enStrings.forEach { (k, v) ->
            assertTrue("Empty EN string: $k", v.isNotBlank())
            assertTrue("Empty AM string: $k", amStrings[k]!!.isNotBlank())
            assertTrue("Empty OM string: $k", omStrings[k]!!.isNotBlank())
        }
        assertEquals(
            "These records may indicate a pattern of repeated unwanted contact. Consider reviewing your privacy settings and seeking appropriate support.",
            enStrings["stalking_pattern_notice"]
        )
    }

    @Test
    fun `manifest enforces offline zero call_phone constraints and room migration 1 to 2 exists`() {
        val manifestFile = findManifestFile()
        val manifestText = manifestFile.readText()
        assertFalse("CALL_PHONE must never be declared", manifestText.contains("CALL_PHONE"))
        assertTrue(
            "INTERNET permission must remain explicitly removed",
            manifestText.contains("android.permission.INTERNET") && manifestText.contains("tools:node=\"remove\"")
        )
        assertEquals(1, SafetyDatabase.MIGRATION_1_2.startVersion)
        assertEquals(2, SafetyDatabase.MIGRATION_1_2.endVersion)
    }

    private fun findAppResDir(): File {
        val candidates = listOf(File("src/main/res"), File("app/src/main/res"))
        return candidates.first { it.exists() }
    }

    private fun findManifestFile(): File {
        val candidates = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml"))
        return candidates.first { it.exists() }
    }

    private fun parseStringsXml(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val elem = nodes.item(i) as org.w3c.dom.Element
            val name = elem.getAttribute("name")
            map[name] = elem.textContent.orEmpty()
        }
        return map
    }
}
