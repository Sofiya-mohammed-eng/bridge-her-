package com.example

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import com.example.safetyhub.EthiopiaHelpDirectory
import com.example.ui.screens.FindHelpEthiopiaScreen
import com.example.ui.theme.SafeHerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FindHelpEthiopiaTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun findManifestFile(): File {
        val candidates = listOf(
            File("app/src/main/AndroidManifest.xml"),
            File("src/main/AndroidManifest.xml"),
            File("../app/src/main/AndroidManifest.xml")
        )
        return candidates.first { it.isFile }
    }

    @Test
    fun `manifest strictly prohibits INTERNET and CALL_PHONE permissions`() {
        val manifestText = findManifestFile().readText()
        assertFalse("CALL_PHONE must NEVER be declared in manifest", manifestText.contains("CALL_PHONE"))
        assertFalse("ACCESS_NETWORK_STATE must NEVER be declared in manifest", manifestText.contains("ACCESS_NETWORK_STATE"))
        assertTrue(
            "INTERNET permission must remain explicitly removed",
            manifestText.contains("android.permission.INTERNET") && manifestText.contains("tools:node=\"remove\"")
        )
    }

    @Test
    fun `crisis hotlines list contains GBV 7711 and Police 991 with safe ACTION_DIAL intents`() {
        val hotlines = EthiopiaHelpDirectory.crisisHotlines
        assertEquals(2, hotlines.size)

        val gbv = hotlines.first { it.id == "crisis_gbv" }
        assertEquals("7711", gbv.phoneNumber)
        assertTrue(gbv.isTollFree)
        assertFalse(gbv.verified)
        assertTrue(gbv.lastVerified.isEmpty())
        assertTrue(gbv.languagesRes != 0)
        assertTrue(gbv.dialButtonLabelRes != 0)

        val police = hotlines.first { it.id == "crisis_police" }
        assertEquals("991", police.phoneNumber)
        assertFalse(police.isTollFree)
        assertFalse(police.verified)
        assertTrue(police.lastVerified.isEmpty())
        assertTrue(police.languagesRes != 0)
        assertTrue(police.dialButtonLabelRes != 0)

        for (hotline in hotlines) {
            val dialIntent = EthiopiaHelpDirectory.buildDialIntent(hotline.phoneNumber)
            assertEquals(Intent.ACTION_DIAL, dialIntent.action)
            assertNotNull(dialIntent.data)
            assertEquals("tel:${hotline.phoneNumber}", dialIntent.data.toString())
        }
    }

    @Test
    fun `ewla entry has empty landline, verification note, linked 7711 hotline, and unverified status`() {
        val orgs = EthiopiaHelpDirectory.organizations
        val ewla = orgs.first { it.id == "ewla" }

        assertNull("EWLA landline must remain null because two sources disagree", ewla.phoneNumber)
        assertNotNull("EWLA must have a contactNoteRes pointing to the verification note", ewla.contactNoteRes)
        assertEquals("7711", ewla.linkedHotline)
        assertNotNull("EWLA must specify linkedHotlineDialLabelRes", ewla.linkedHotlineDialLabelRes)
        assertFalse("EWLA must be marked verified=false", ewla.verified)
        assertTrue("EWLA lastVerified must be empty", ewla.lastVerified.isEmpty())
        assertNotNull("EWLA must have languagesRes", ewla.languagesRes)
        assertNotNull("EWLA must have howToPrepareRes", ewla.howToPrepareRes)

        val linkedDialIntent = EthiopiaHelpDirectory.buildDialIntent(ewla.linkedHotline!!)
        assertEquals(Intent.ACTION_DIAL, linkedDialIntent.action)
        assertEquals("tel:7711", linkedDialIntent.data.toString())
    }

    @Test
    fun `all organizations have required fields, unverified status, and safe intents`() {
        val orgs = EthiopiaHelpDirectory.organizations
        assertTrue("Organizations must have at least 5 entries", orgs.size >= 5)

        for (org in orgs) {
            assertFalse("${org.id} must be marked verified=false", org.verified)
            assertTrue("${org.id} lastVerified must be empty", org.lastVerified.isEmpty())
            assertNotNull("${org.id} must have languagesRes", org.languagesRes)
            assertNotNull("${org.id} must have howToPrepareRes", org.howToPrepareRes)

            if (!org.phoneNumber.isNullOrBlank()) {
                val dialIntent = EthiopiaHelpDirectory.buildDialIntent(org.phoneNumber)
                assertEquals(Intent.ACTION_DIAL, dialIntent.action)
                assertTrue(dialIntent.data.toString().startsWith("tel:"))
            }

            if (!org.websiteUrl.isNullOrBlank()) {
                val webIntent = EthiopiaHelpDirectory.buildBrowserIntent(org.websiteUrl)
                assertEquals(Intent.ACTION_VIEW, webIntent.action)
                assertTrue(webIntent.data.toString().startsWith("https://"))
            }
        }
    }

    @Test
    fun `find help screen renders crisis card, buttons, and badges without crashing`() {
        var backClicked = false
        composeRule.setContent {
            SafeHerTheme {
                FindHelpEthiopiaScreen(
                    onUserMessage = {},
                    onBack = { backClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("find_help_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("crisis_support_card").assertIsDisplayed()
        composeRule.onNodeWithTag("crisis_dial_7711").assertIsDisplayed()
        composeRule.onNodeWithTag("crisis_not_verified_badge_crisis_gbv").assertIsDisplayed()
        composeRule.onNodeWithTag("crisis_dial_991").assertExists()
        composeRule.onNodeWithTag("crisis_not_verified_badge_crisis_police").assertExists()

        val lists = composeRule.onAllNodes(hasScrollToIndexAction())
        if (lists.fetchSemanticsNodes().isNotEmpty()) {
            lists[0].performScrollToNode(hasTestTag("help_org_card_ethio_cert"))
        }
        composeRule.onNodeWithTag("help_org_card_ethio_cert").assertExists()
        composeRule.onNodeWithTag("help_not_verified_badge_ethio_cert").assertExists()
        composeRule.onNodeWithTag("help_dial_ethio_cert").assertExists()

        if (lists.fetchSemanticsNodes().isNotEmpty()) {
            lists[0].performScrollToNode(hasTestTag("help_org_card_ewla"))
        }
        composeRule.onNodeWithTag("help_org_card_ewla").assertExists()
        composeRule.onNodeWithTag("help_not_verified_badge_ewla").assertExists()
        composeRule.onNodeWithTag("help_dial_linked_ewla").assertExists()

        if (lists.fetchSemanticsNodes().isNotEmpty()) {
            lists[0].performScrollToIndex(0)
        }
        composeRule.onNodeWithTag("find_help_back_button").performClick()
        assertTrue(backClicked)
    }
}
