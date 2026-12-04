package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.security.CrashGuardHandler
import com.example.ui.components.SafeWrapLayout
import com.example.ui.components.WrapRow
import com.example.ui.theme.SafeHerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SafeWrapLayoutRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `safeWrapLayout wraps overflowing items into multiple lines without experimental APIs`() {
        composeRule.setContent {
            SafeHerTheme {
                Box(modifier = Modifier.width(120.dp)) {
                    SafeWrapLayout(horizontalSpacing = 8.dp, verticalSpacing = 6.dp) {
                        Box(modifier = Modifier.size(width = 70.dp, height = 24.dp).testTag("safe_wrap_item_1")) {
                            Text("One")
                        }
                        Box(modifier = Modifier.size(width = 70.dp, height = 24.dp).testTag("safe_wrap_item_2")) {
                            Text("Two")
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val firstBounds = composeRule.onNodeWithTag("safe_wrap_item_1").fetchSemanticsNode().boundsInRoot
        val secondBounds = composeRule.onNodeWithTag("safe_wrap_item_2").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected second SafeWrapLayout item to wrap onto next line (firstBottom=${firstBounds.bottom}, secondTop=${secondBounds.top})",
            secondBounds.top >= firstBounds.bottom
        )
    }

    @Test
    fun `safeWrapLayout handles empty content cleanly`() {
        composeRule.setContent {
            SafeHerTheme {
                SafeWrapLayout(modifier = Modifier.testTag("empty_safe_wrap_layout")) {}
            }
        }
        composeRule.waitForIdle()
        val size = composeRule.onNodeWithTag("empty_safe_wrap_layout").fetchSemanticsNode().size
        assertEquals(0, size.width)
        assertEquals(0, size.height)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WrapRowRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `wrapRow wraps overflowing items into multiple lines without experimental APIs`() {
        composeRule.setContent {
            SafeHerTheme {
                Box(modifier = Modifier.width(120.dp)) {
                    WrapRow(horizontalSpacing = 8.dp, verticalSpacing = 6.dp) {
                        Box(modifier = Modifier.size(width = 70.dp, height = 24.dp).testTag("wrap_item_1")) {
                            Text("One")
                        }
                        Box(modifier = Modifier.size(width = 70.dp, height = 24.dp).testTag("wrap_item_2")) {
                            Text("Two")
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val firstBounds = composeRule.onNodeWithTag("wrap_item_1").fetchSemanticsNode().boundsInRoot
        val secondBounds = composeRule.onNodeWithTag("wrap_item_2").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected second WrapRow item to wrap onto next line (firstBottom=${firstBounds.bottom}, secondTop=${secondBounds.top})",
            secondBounds.top >= firstBounds.bottom
        )
    }

    @Test
    fun `wrapRow handles empty content cleanly`() {
        composeRule.setContent {
            SafeHerTheme {
                WrapRow(modifier = Modifier.testTag("empty_wrap_row")) {}
            }
        }
        composeRule.waitForIdle()
        val size = composeRule.onNodeWithTag("empty_wrap_row").fetchSemanticsNode().size
        assertEquals(0, size.width)
        assertEquals(0, size.height)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CrashGuardRobolectricTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @After
    fun cleanup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CrashGuardHandler.clearPendingCrash(context)
    }

    @Test
    fun `crash guard writes local crash log and surfaces Something went wrong dialog on next launch`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CrashGuardHandler.clearPendingCrash(context)
        CrashGuardHandler.writeCrashSummary(
            filesDir = context.filesDir,
            threadName = "main",
            throwable = IllegalStateException("Simulated phone +251911223344 crash \"secret\"")
        )
        val report = CrashGuardHandler.readPendingCrash(context)
        assertTrue(report != null && report.exceptionType.contains("IllegalStateException"))

        ActivityScenario.launch(MainActivity::class.java).use {
            val crashTitle = context.getString(R.string.crash_recovery_title)
            val deadline = System.currentTimeMillis() + 5_000L
            while (composeRule.onAllNodesWithText(crashTitle).fetchSemanticsNodes().isEmpty() &&
                System.currentTimeMillis() < deadline
            ) {
                Thread.sleep(20L)
                ShadowLooper.idleMainLooper()
                composeRule.waitForIdle()
            }

            composeRule.onNodeWithText(crashTitle).assertExists()
            composeRule.onNodeWithText(context.getString(R.string.btn_understood)).assertExists().performClick()

            ShadowLooper.idleMainLooper()
            composeRule.waitForIdle()

            assertTrue(
                composeRule.onAllNodesWithText(context.getString(R.string.crash_recovery_title))
                    .fetchSemanticsNodes()
                    .isEmpty()
            )
            assertNull(CrashGuardHandler.readPendingCrash(context))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Pbkdf2FallbackRobolectricTest {

    @Test
    fun `pbkdf2HmacSha256Fallback matches SecretKeyFactory output byte-for-byte`() {
        val password = "test-passphrase-1234".toCharArray()
        val salt = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16)
        val iterations = 1_000
        val keyBytes = 32

        val spec = javax.crypto.spec.PBEKeySpec(password, salt, iterations, keyBytes * 8)
        val std = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
        spec.clearPassword()

        val fallback = com.example.security.PinSecurityManager.pbkdf2HmacSha256Fallback(
            chars = password,
            salt = salt,
            iterations = iterations,
            keyLengthBytes = keyBytes
        )
        org.junit.Assert.assertArrayEquals(std, fallback)

        val hashed = com.example.security.PinSecurityManager.hashPin("2468")
        assertTrue(com.example.security.PinSecurityManager.verifyPin("2468", hashed.hashBase64, hashed.saltBase64))
    }
}

