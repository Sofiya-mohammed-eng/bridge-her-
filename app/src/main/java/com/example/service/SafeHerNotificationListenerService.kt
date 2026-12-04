package com.example.service

import android.app.Notification
import android.app.Person
import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.SafeHerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Listens to incoming notifications from explicitly user-enabled messaging applications
 * only when SafeHer Protection Agent is turned on. Runs 100% locally on-device.
 */
class SafeHerNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val recentHashes = LinkedHashMap<Int, Long>(80, 0.75f, true)

    override fun onListenerConnected() {
        super.onListenerConnected()
        val app = applicationContext as? SafeHerApplication ?: return
        serviceScope.launch {
            runCatching {
                app.container.protectionAgentController.recordHealthEvent(
                    routeKey = "notification",
                    status = "ACTIVE",
                    detail = "Notification listener connected"
                )
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        val app = applicationContext as? SafeHerApplication
        if (app != null) {
            serviceScope.launch {
                runCatching {
                    app.container.protectionAgentController.recordHealthEvent(
                        routeKey = "notification",
                        status = "REVOKED",
                        detail = "Notification listener disconnected; requesting rebind"
                    )
                }
            }
        }
        runCatching {
            requestRebind(ComponentName(applicationContext, SafeHerNotificationListenerService::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        runCatching {
            val notification = sbn?.notification ?: return
            val pkg = sbn.packageName ?: return
            if (pkg == packageName) return
            if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

            val extras = notification.extras ?: return
            val title = runCatching {
                extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            }.getOrDefault("")
            val selfDisplayName = runCatching {
                extras.getCharSequence(Notification.EXTRA_SELF_DISPLAY_NAME)?.toString()?.trim().orEmpty()
            }.getOrDefault("")

            val messagingLines = extractMessagingStyleIncomingLines(extras, selfDisplayName)
            val bigText = runCatching {
                extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
            }.getOrDefault("")
            val text = runCatching {
                extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            }.getOrDefault("")

            val combined = when {
                messagingLines.isNotEmpty() -> messagingLines.joinToString("\n") { it.second }
                else -> bigText.ifBlank { text }
            }
            val effectiveSender = messagingLines.lastOrNull()?.first?.takeIf { it.isNotBlank() } ?: title

            val extractedBitmap = extractNotificationPicture(extras)
            val hasTextToAnalyze = combined.length >= 3 && !isOtpOrOutgoingMessage(effectiveSender, combined, selfDisplayName)
            if (!hasTextToAnalyze && extractedBitmap == null) return

            val dedupKey = "$pkg|$effectiveSender|$combined|${extractedBitmap != null}".hashCode()
            val now = System.currentTimeMillis()
            synchronized(recentHashes) {
                val prev = recentHashes[dedupKey]
                if (prev != null && (now - prev) < 15_000L) return
                recentHashes[dedupKey] = now
                if (recentHashes.size > 80) {
                    val eldest = recentHashes.entries.firstOrNull()?.key
                    if (eldest != null) recentHashes.remove(eldest)
                }
            }

            val app = applicationContext as? SafeHerApplication ?: return
            serviceScope.launch {
                runCatching {
                    val controller = app.container.protectionAgentController
                    controller.recordHealthEvent(
                        routeKey = "notification",
                        status = "ACTIVE",
                        detail = "Inspected notification from $pkg"
                    )

                    var createdHighAlert = false
                    if (hasTextToAnalyze) {
                        val alert = controller.processMonitoredText(
                            sourcePackage = pkg,
                            senderLabel = effectiveSender,
                            rawText = combined,
                            channelSource = "Notification"
                        )
                        if (alert != null && alert.riskLevel.uppercase() in setOf("HIGH", "CRITICAL")) {
                            createdHighAlert = true
                        }
                    }

                    if (extractedBitmap != null) {
                        val mediaAlert = controller.processMonitoredBitmap(
                            sourcePackage = pkg,
                            senderLabel = effectiveSender,
                            bitmap = extractedBitmap,
                            captionOrOcrHint = combined.takeIf { it.isNotBlank() },
                            channelSource = "Notification Image"
                        )
                        if (mediaAlert != null && mediaAlert.riskLevel.uppercase() in setOf("HIGH", "CRITICAL")) {
                            createdHighAlert = true
                        }
                    }

                    if (createdHighAlert) {
                        val prefs = app.container.privacyPreferencesRepository.settingsFlow.first()
                        if (prefs.hideHighRiskNotifications) {
                            runCatching { cancelNotification(sbn.key) }
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractNotificationPicture(extras: Bundle): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelable(Notification.EXTRA_PICTURE, Bitmap::class.java)
            } else {
                extras.getParcelable(Notification.EXTRA_PICTURE) as? Bitmap
            }
        }.getOrNull()
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { serviceScope.cancel() }
    }

    companion object {
        private val OTP_REGEX = Regex("""\b\d{4,8}\b""")
        private val OTP_HINT_WORDS = listOf(
            "otp", "one-time", "verification code", "security code", "login code",
            "pin code", "telebirr", "cbe birr", "dashen", "awash", "abyssinia",
            "balance:", "credited", "debited", "transaction id", "password reset"
        )
        private val THREAT_OVERRIDE_WORDS = listOf(
            "kill", "leak", "blackmail", "extort", "expose", "nude", "photo",
            "threat", "ፎቶ", "እገድላለሁ", "እለቀዋለሁ", "suuraa", "ajjeesa", "maxxansa"
        )

        fun extractMessagingStyleIncomingLines(
            extras: Bundle,
            selfDisplayName: String = ""
        ): List<Pair<String, String>> {
            val rawArray = runCatching {
                @Suppress("DEPRECATION")
                extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            }.getOrNull() ?: return emptyList()

            val lines = mutableListOf<Pair<String, String>>()
            for (item in rawArray) {
                val bundle = item as? Bundle ?: continue
                val msgText = bundle.getCharSequence("text")?.toString()?.trim().orEmpty()
                if (msgText.isBlank()) continue
                val senderFromText = bundle.getCharSequence("sender")?.toString()?.trim().orEmpty()
                val senderFromPerson = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        val person = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            bundle.getParcelable("sender_person", Person::class.java)
                        } else {
                            bundle.getParcelable("sender_person") as? Person
                        }
                        person?.name?.toString()?.trim().orEmpty()
                    }.getOrDefault("")
                } else {
                    ""
                }
                val sender = senderFromPerson.ifBlank { senderFromText }
                if (!isOutgoingSenderLabel(sender, selfDisplayName) && !isOtpOrOutgoingMessage(sender, msgText, selfDisplayName)) {
                    lines.add(sender to msgText)
                }
            }
            return lines
        }

        fun isOutgoingSenderLabel(sender: String, selfDisplayName: String = ""): Boolean {
            val clean = sender.trim()
            if (clean.isEmpty()) return false
            val lower = clean.lowercase()
            if (lower == "you" || lower == "me" || lower == "myself" || lower.startsWith("you:")) return true
            if (selfDisplayName.isNotBlank() && clean.equals(selfDisplayName.trim(), ignoreCase = true)) return true
            return false
        }

        fun isOtpOrOutgoingMessage(
            sender: String,
            text: String,
            selfDisplayName: String = ""
        ): Boolean {
            if (isOutgoingSenderLabel(sender, selfDisplayName)) return true
            val trimmed = text.trim()
            val lower = trimmed.lowercase()
            if (lower.startsWith("you:") || lower.startsWith("me:")) return true

            val hasThreatWord = THREAT_OVERRIDE_WORDS.any { lower.contains(it) }
            if (hasThreatWord) return false

            val hasOtpDigit = OTP_REGEX.containsMatchIn(lower)
            val hasOtpKeyword = OTP_HINT_WORDS.any { lower.contains(it) }
            if (hasOtpKeyword && (hasOtpDigit || lower.contains("etb") || lower.contains("code"))) {
                return true
            }
            return false
        }
    }
}
