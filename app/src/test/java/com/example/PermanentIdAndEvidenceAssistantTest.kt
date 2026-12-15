package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.safetyhub.CaptureMethod
import com.example.safetyhub.CapturedFieldValue
import com.example.safetyhub.FieldStability
import com.example.safetyhub.IncidentCategory
import com.example.safetyhub.IncidentDetailsPayload
import com.example.safetyhub.IncidentPdfExporter
import com.example.safetyhub.IncidentPlatform
import com.example.safetyhub.IncidentRecordView
import com.example.safetyhub.PlatformEvidenceGuide
import com.example.safetyhub.PlatformFieldKey
import com.example.safetyhub.SuspectIdentityPayload
import com.example.safetyhub.SuspectIdentityView
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PermanentIdAndEvidenceAssistantTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun testCaptureMethodAndFieldValueSerialization() {
        // Verify all 6 requested user-selectable capture methods
        val expectedMethods = listOf(
            CaptureMethod.DESKTOP_SETTING,
            CaptureMethod.PAGE_SOURCE,
            CaptureMethod.LINK,
            CaptureMethod.CHAT_EXPORT,
            CaptureMethod.PHONE_NUMBER,
            CaptureMethod.OTHER
        )
        assertEquals(expectedMethods, CaptureMethod.userSelectable)

        // Verify storageKey resolution
        assertEquals(CaptureMethod.DESKTOP_SETTING, CaptureMethod.fromStorageKey("DESKTOP_SETTING"))
        assertEquals(CaptureMethod.PAGE_SOURCE, CaptureMethod.fromStorageKey("page_source"))
        assertEquals(CaptureMethod.LINK, CaptureMethod.fromStorageKey("LINK"))
        assertEquals(CaptureMethod.CHAT_EXPORT, CaptureMethod.fromStorageKey("CHAT_EXPORT"))
        assertEquals(CaptureMethod.PHONE_NUMBER, CaptureMethod.fromStorageKey("PHONE_NUMBER"))
        assertEquals(CaptureMethod.OTHER, CaptureMethod.fromStorageKey("OTHER"))
        assertEquals(CaptureMethod.OTHER, CaptureMethod.fromStorageKey("unknown_key"))

        // Legacy storage keys must still resolve
        assertEquals(CaptureMethod.TYPED, CaptureMethod.fromStorageKey("TYPED"))
        assertEquals(CaptureMethod.PASTED_FROM_LINK, CaptureMethod.fromStorageKey("PASTED_FROM_LINK"))
        assertEquals(CaptureMethod.FROM_EXPORT, CaptureMethod.fromStorageKey("FROM_EXPORT"))

        // Serialization round trip with verifiedByReopening
        val original = CapturedFieldValue(
            value = "1000123456789",
            howCaptured = CaptureMethod.DESKTOP_SETTING.storageKey,
            capturedAtIso = "2026-12-05T12:00:00Z",
            verifiedByReopening = true
        )
        val serialized = json.encodeToString(original)
        val deserialized = json.decodeFromString<CapturedFieldValue>(serialized)
        assertEquals(original.value, deserialized.value)
        assertEquals(original.howCaptured, deserialized.howCaptured)
        assertEquals(original.capturedAtIso, deserialized.capturedAtIso)
        assertTrue(deserialized.verifiedByReopening)

        // Backwards compatibility: payload without verifiedByReopening defaults to false
        val legacyJson = """{"value":"987654","howCaptured":"TYPED","capturedAtIso":"2026-12-01T00:00:00Z"}"""
        val legacyObj = json.decodeFromString<CapturedFieldValue>(legacyJson)
        assertEquals("987654", legacyObj.value)
        assertFalse(legacyObj.verifiedByReopening)
    }

    @Test
    fun testPlatformEvidenceGuideFieldOrderAndPermanentIdKeys() {
        for (platform in IncidentPlatform.entries) {
            val spec = PlatformEvidenceGuide.guidanceFor(platform)
            assertTrue("Platform $platform must have non-empty guidance fields", spec.fields.isNotEmpty())

            var seenCanChange = false
            for (field in spec.fields) {
                if (field.stability == FieldStability.CAN_CHANGE) {
                    seenCanChange = true
                } else if (seenCanChange) {
                    throw AssertionError("Platform $platform has STABLE field ${field.key} after CAN_CHANGE field")
                }
            }
        }

        // Verify permanent ID support in platform guidance
        val tgSpec = PlatformEvidenceGuide.guidanceFor(IncidentPlatform.TELEGRAM)
        assertTrue(tgSpec.fields.any { it.key == PlatformFieldKey.STABLE_ID })
        assertTrue(tgSpec.fields.any { it.key == PlatformFieldKey.PHONE_INTL })

        val fbSpec = PlatformEvidenceGuide.guidanceFor(IncidentPlatform.FACEBOOK)
        assertTrue(fbSpec.fields.any { it.key == PlatformFieldKey.STABLE_ID })

        val ttSpec = PlatformEvidenceGuide.guidanceFor(IncidentPlatform.TIKTOK)
        assertTrue("TikTok must support STABLE_ID for page-source authorId", ttSpec.fields.any { it.key == PlatformFieldKey.STABLE_ID })

        val igSpec = PlatformEvidenceGuide.guidanceFor(IncidentPlatform.INSTAGRAM)
        assertTrue("Instagram must support STABLE_ID for optional page source", igSpec.fields.any { it.key == PlatformFieldKey.STABLE_ID })

        val waSpec = PlatformEvidenceGuide.guidanceFor(IncidentPlatform.WHATSAPP)
        assertTrue(waSpec.fields.any { it.key == PlatformFieldKey.PHONE_INTL })

        val smsSpec = PlatformEvidenceGuide.guidanceFor(IncidentPlatform.SMS_CALLS)
        assertTrue(smsSpec.fields.any { it.key == PlatformFieldKey.PHONE_INTL })
    }

    @Test
    fun testPdfExportIncludesProvenanceAndReopenedVerification() {
        val suspectPayload = SuspectIdentityPayload(
            platform = "TELEGRAM",
            stableNumericIdOrProfileId = CapturedFieldValue(
                value = "512904881",
                howCaptured = CaptureMethod.DESKTOP_SETTING.storageKey,
                capturedAtIso = "2026-12-05T10:15:00Z",
                verifiedByReopening = true
            ),
            phoneNumberIntl = CapturedFieldValue(
                value = "+251911223344",
                howCaptured = CaptureMethod.PHONE_NUMBER.storageKey,
                capturedAtIso = "2026-12-05T10:16:00Z",
                verifiedByReopening = false
            ),
            currentUsername = CapturedFieldValue(
                value = "@test_attacker",
                howCaptured = CaptureMethod.LINK.storageKey,
                capturedAtIso = "2026-12-05T10:17:00Z"
            )
        )
        val suspectView = SuspectIdentityView(
            id = 1L,
            incidentId = 101L,
            platform = IncidentPlatform.TELEGRAM,
            payload = suspectPayload,
            hasProfileScreenshot = false,
            screenshotMimeType = null,
            screenshotSha256Hex = null,
            createdAt = 1000L,
            updatedAt = 1000L
        )
        val incident = IncidentRecordView(
            id = 101L,
            incidentCode = "INC-20261205-ABCDE",
            category = IncidentCategory.ONLINE_HARASSMENT,
            platform = IncidentPlatform.TELEGRAM,
            incidentDate = "2026-12-05",
            incidentTime = "10:15",
            repeatedIncident = false,
            reportedToPlatform = false,
            details = IncidentDetailsPayload(description = "Harassment incident"),
            hasNonIntimateScreenshot = false,
            attachmentMimeType = null,
            screenshotSha256Hex = null,
            suspectIdentity = suspectView,
            linkedAlertId = null,
            createdAt = 1000L,
            updatedAt = 1000L,
            occurrenceCount = 1,
            captureTimestampMs = 1000L,
            attachments = emptyList()
        )

        val reportLines = IncidentPdfExporter.buildReportLines(listOf(incident))

        // Must include permanent ID value, Method, Reopened to verify status, and captured timestamp
        assertTrue(reportLines.any { it.contains("512904881") })
        assertTrue(reportLines.any { it.contains("Method: DESKTOP_SETTING") })
        assertTrue(reportLines.any { it.contains("Reopened to verify: Yes") })
        assertTrue(reportLines.any { it.contains("Captured at: 2026-12-05T10:15:00Z") })

        // Phone field without verifiedByReopening must NOT contain "Reopened to verify: Yes"
        val phoneLine = reportLines.first { it.contains("+251911223344") }
        assertTrue(phoneLine.contains("Method: PHONE_NUMBER"))
        assertFalse(phoneLine.contains("Reopened to verify: Yes"))
    }

    @Test
    fun testStringParityAndPlaceholdersAcrossAllThreeLanguages() {
        val resDir = listOf(
            File("app/src/main/res"),
            File("src/main/res"),
            File("../app/src/main/res")
        ).firstOrNull { it.exists() }
        assertNotNull("Resource directory must exist", resDir)

        val enXml = File(resDir!!, "values/strings.xml")
        val amXml = File(resDir, "values-am/strings.xml")
        val omXml = File(resDir, "values-om/strings.xml")

        assertTrue(enXml.exists())
        assertTrue(amXml.exists())
        assertTrue(omXml.exists())

        fun parseStrings(file: File): Map<String, String> {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            val map = mutableMapOf<String, String>()
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                val name = node.attributes.getNamedItem("name")?.nodeValue ?: continue
                map[name] = node.textContent
            }
            return map
        }

        val enMap = parseStrings(enXml)
        val amMap = parseStrings(amXml)
        val omMap = parseStrings(omXml)

        assertEquals("EN and AM key count must be identical", enMap.keys.size, amMap.keys.size)
        assertEquals("EN and OM key count must be identical", enMap.keys.size, omMap.keys.size)

        // Specifically test new permanent-ID and Evidence Assistant keys
        val requiredKeys = listOf(
            "sc_perm_id_section_title",
            "sc_perm_id_tag_computer",
            "sc_perm_id_tag_phone",
            "sc_perm_id_telegram_steps",
            "sc_perm_id_facebook_steps",
            "sc_perm_id_instagram_steps",
            "sc_perm_id_tiktok_steps",
            "sc_perm_id_whatsapp_steps",
            "sc_perm_id_sms_steps",
            "suspect_how_found_label",
            "capture_method_desktop_setting",
            "capture_method_page_source",
            "capture_method_link",
            "capture_method_chat_export",
            "capture_method_phone_number",
            "capture_method_other",
            "suspect_reopened_check",
            "suspect_captured_time_fmt",
            "suspect_form_safety_reminder",
            "suspect_field_tt_id",
            "howto_tt_numeric_id",
            "suspect_field_ig_id",
            "howto_ig_numeric_id",
            "suspect_reopened_verified_yes",
            "suspect_reopened_verified_no",
            "evidence_field_phone"
        )

        for (k in requiredKeys) {
            assertTrue("Missing key $k in English strings", enMap.containsKey(k))
            assertTrue("Missing key $k in Amharic strings", amMap.containsKey(k))
            assertTrue("Missing key $k in Afaan Oromoo strings", omMap.containsKey(k))

            val enVal = enMap[k]!!
            val amVal = amMap[k]!!
            val omVal = omMap[k]!!

            assertTrue("Empty value for $k in English", enVal.isNotBlank())
            assertTrue("Empty value for $k in Amharic", amVal.isNotBlank())
            assertTrue("Empty value for $k in Afaan Oromoo", omVal.isNotBlank())

            // Format placeholders (%1$s, etc.) count must match
            val enPlaceholders = Regex("%(?:\\d+\\$)?[sdf]").findAll(enVal).map { it.value }.toList()
            val amPlaceholders = Regex("%(?:\\d+\\$)?[sdf]").findAll(amVal).map { it.value }.toList()
            val omPlaceholders = Regex("%(?:\\d+\\$)?[sdf]").findAll(omVal).map { it.value }.toList()
            assertEquals("Placeholder mismatch for $k between EN and AM", enPlaceholders.size, amPlaceholders.size)
            assertEquals("Placeholder mismatch for $k between EN and OM", enPlaceholders.size, omPlaceholders.size)
        }

        // Verify evidence_field_phone label
        assertEquals("Phone number or ID", enMap["evidence_field_phone"])
    }

    @Test
    fun testNoInternetPermissionInManifest() {
        val manifestFile = listOf(
            File("app/src/main/AndroidManifest.xml"),
            File("src/main/AndroidManifest.xml")
        ).firstOrNull { it.exists() }
        assertNotNull("AndroidManifest.xml must exist", manifestFile)
        val xml = manifestFile!!.readText()
        val internetLines = xml.lines().filter { it.contains("android.permission.INTERNET") }
        assertTrue(
            "INTERNET permission must either be absent or strictly marked tools:node=\"remove\"",
            internetLines.isEmpty() || internetLines.all { it.contains("tools:node=\"remove\"") }
        )
    }

    @Test
    fun testSafetyCenterPermanentIdStepsContent() {
        val enTg = context.getString(R.string.sc_perm_id_telegram_steps)
        assertTrue(enTg.contains("Show Peer IDs in Profile"))
        assertTrue(enTg.contains("Telegram Web"))
        assertTrue(enTg.contains("export chat history as JSON"))
        assertTrue(enTg.contains("Do not forward messages to ID bots"))

        val enFb = context.getString(R.string.sc_perm_id_facebook_steps)
        assertTrue(enFb.contains("profile.php?id=NUMBER"))
        assertTrue(enFb.contains("entity_id"))

        val enIg = context.getString(R.string.sc_perm_id_instagram_steps)
        assertTrue(enIg.contains("About this account"))
        assertTrue(enIg.contains("View page source"))

        val enTt = context.getString(R.string.sc_perm_id_tiktok_steps)
        assertTrue(enTt.contains("userID"))
        assertTrue(enTt.contains("authorId"))

        val enWa = context.getString(R.string.sc_perm_id_whatsapp_steps)
        assertTrue(enWa.contains("+251"))

        val enSms = context.getString(R.string.sc_perm_id_sms_steps)
        assertTrue(enSms.contains("+251"))

        val reminder = context.getString(R.string.suspect_form_safety_reminder)
        assertTrue(reminder.contains("Give this to the police or the platform"))
        assertTrue(reminder.contains("Do not confront the person"))
    }
}
