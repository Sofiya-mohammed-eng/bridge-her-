package com.example.agent

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.telecom.TelecomManager
import android.text.TextUtils
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.ai.EthiopianTextThreatEngine
import com.example.ai.RiskLevel
import com.example.ai.RuleBasedThreatEngine
import com.example.ai.TextThreatResult
import com.example.data.local.AllowListDao
import com.example.data.local.AllowListEntryEntity
import com.example.data.local.AppIntegrationDao
import com.example.data.local.AppIntegrationEntity
import com.example.data.local.ProtectionHealthDao
import com.example.data.local.ProtectionHealthEventEntity
import com.example.data.local.SafetyDatabase
import com.example.data.local.SecurityAlertDao
import com.example.data.local.SecurityAlertEntity
import com.example.data.local.SuppressedRuleDao
import com.example.data.local.SuppressedRuleEntity
import com.example.data.preferences.PrivacyPreferencesRepository
import com.example.media.BitmapBlurUtils
import com.example.media.ImageSafetyAnalyzer
import com.example.media.MediaAnalysisResult
import com.example.media.ScanMediaType
import com.example.media.VideoSafetyAnalyzer
import com.example.service.AlertNotificationHelper
import com.example.service.GalleryMediaWatcher
import com.example.service.ProtectionOverlayManager
import com.example.service.SafeHerAccessibilityService
import com.example.service.SafeHerBackgroundProtectionService
import com.example.service.SafeHerNotificationListenerService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first

data class PermissionStatusSnapshot(
    val notificationListenerGranted: Boolean,
    val accessibilityServiceEnabled: Boolean,
    val postNotificationsGranted: Boolean,
    val screenCaptureConsentActive: Boolean,
    val mediaAccessGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val backgroundServiceRunning: Boolean = false
)

data class BlockActionPlan(
    val packageName: String,
    val appDisplayName: String,
    val isSmsOrCarrier: Boolean,
    val canDirectBlockInApp: Boolean,
    val canOpenSystemBlockedNumbers: Boolean,
    val honestExplanation: String,
    val stepByStepInstructions: String
)

class ProtectionAgentController(
    private val context: Context,
    private val alertDao: SecurityAlertDao,
    private val integrationDao: AppIntegrationDao,
    private val preferencesRepository: PrivacyPreferencesRepository,
    val textEngine: EthiopianTextThreatEngine = EthiopianTextThreatEngine(),
    private val allowListDao: AllowListDao? = null,
    private val protectionHealthDao: ProtectionHealthDao? = null,
    private val imageSafetyAnalyzer: ImageSafetyAnalyzer? = null,
    private val videoSafetyAnalyzer: VideoSafetyAnalyzer? = null,
    private val suppressedRuleDao: SuppressedRuleDao? = null
) {
    private val _activeWarningAlertId = MutableStateFlow<Long?>(null)
    val activeWarningAlertId: StateFlow<Long?> = _activeWarningAlertId.asStateFlow()

    private val _latestScreenCheckResult = MutableStateFlow<MediaAnalysisResult?>(null)
    val latestScreenCheckResult: StateFlow<MediaAnalysisResult?> = _latestScreenCheckResult.asStateFlow()

    fun observeAlerts(): Flow<List<SecurityAlertEntity>> = alertDao.observeAllAlerts()
    fun observeThreatCount(): Flow<Int> = alertDao.observeThreatCount()
    fun observeIntegrations(): Flow<List<AppIntegrationEntity>> = integrationDao.observeAllIntegrations()
    fun observeAllowList(): Flow<List<AllowListEntryEntity>> = allowListDao?.observeAll() ?: emptyFlow()
    fun observeHealthEvents(): Flow<List<ProtectionHealthEventEntity>> = protectionHealthDao?.observeAll() ?: emptyFlow()

    fun openWarningWindow(alertId: Long) {
        _activeWarningAlertId.value = alertId
    }

    fun dismissWarningWindow() {
        _activeWarningAlertId.value = null
    }

    fun publishScreenCheckResult(result: MediaAnalysisResult) {
        _latestScreenCheckResult.value = result
    }

    suspend fun ensureDefaultIntegrationsSeeded() {
        val existingByPkg = integrationDao.getAllIntegrationsOnce().associateBy { it.packageName }
        val defaults = SafetyDatabase.defaultSupportedIntegrations().map { def ->
            val old = existingByPkg[def.packageName]
            if (old != null) {
                def.copy(
                    isEnabled = old.isEnabled,
                    lastScannedAt = old.lastScannedAt
                )
            } else {
                def
            }
        }
        integrationDao.upsertAll(defaults)
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        preferencesRepository.setProtectionEnabled(enabled)
        syncBackgroundServiceState()
    }

    suspend fun syncBackgroundServiceState() {
        val prefs = preferencesRepository.settingsFlow.first()
        val hasMedia = GalleryMediaWatcher.hasMediaReadPermission(context)
        if (prefs.isProtectionActiveNow() && prefs.galleryWatcherEnabled && hasMedia) {
            SafeHerBackgroundProtectionService.start(context)
        } else {
            SafeHerBackgroundProtectionService.stop(context)
        }
    }

    suspend fun setAppIntegrationEnabled(packageName: String, enabled: Boolean) {
        integrationDao.setIntegrationEnabled(packageName, enabled)
    }

    suspend fun addAllowListEntry(entryType: String, identifier: String, displayLabel: String): Long {
        val dao = allowListDao ?: return -1L
        val cleanId = identifier.trim()
        if (cleanId.isBlank()) return -1L
        return dao.insert(
            AllowListEntryEntity(
                entryType = entryType.uppercase(),
                identifier = cleanId,
                displayLabel = displayLabel.ifBlank { cleanId }
            )
        )
    }

    suspend fun removeAllowListEntry(id: Long) {
        allowListDao?.deleteById(id)
    }

    suspend fun recordHealthEvent(routeKey: String, status: String, detail: String = "") {
        val dao = protectionHealthDao ?: return
        val existing = dao.getByRoute(routeKey)
        dao.upsert(
            ProtectionHealthEventEntity(
                routeKey = routeKey,
                status = status,
                lastEventAt = System.currentTimeMillis(),
                eventCount = (existing?.eventCount ?: 0) + 1,
                lastDetail = detail.take(180)
            )
        )
    }

    suspend fun isAllowListed(sourcePackage: String, senderLabel: String): Boolean {
        val entries = allowListDao?.getAllOnce() ?: return false
        val normalizedPkg = normalizePackageForMatrix(sourcePackage).lowercase()
        val rawPkg = sourcePackage.lowercase()
        val cleanSender = senderLabel.trim().lowercase()
        return entries.any { entry ->
            when (entry.entryType.uppercase()) {
                "APP" -> {
                    val target = entry.identifier.trim().lowercase()
                    target == rawPkg || target == normalizedPkg
                }
                "CONTACT" -> {
                    val target = entry.identifier.trim().lowercase()
                    target.isNotBlank() && cleanSender.isNotBlank() &&
                        (cleanSender == target || cleanSender.contains(target))
                }
                else -> false
            }
        }
    }

    fun getPermissionSnapshot(screenCaptureConsent: Boolean): PermissionStatusSnapshot {
        val notifGranted = runCatching {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        }.getOrDefault(false)

        val a11yGranted = runCatching {
            isAccessibilityServiceEnabled(
                context,
                ComponentName(context, SafeHerAccessibilityService::class.java)
            )
        }.getOrDefault(false)

        val postNotifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            true
        }

        val mediaGranted = runCatching {
            GalleryMediaWatcher.hasMediaReadPermission(context)
        }.getOrDefault(false)

        val overlayGranted = runCatching {
            ProtectionOverlayManager.canShowOverlay(context)
        }.getOrDefault(false)

        val batteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val pm = context.getSystemService(PowerManager::class.java)
                pm?.isIgnoringBatteryOptimizations(context.packageName) == true
            }.getOrDefault(false)
        } else {
            true
        }

        return PermissionStatusSnapshot(
            notificationListenerGranted = notifGranted,
            accessibilityServiceEnabled = a11yGranted,
            postNotificationsGranted = postNotifGranted,
            screenCaptureConsentActive = screenCaptureConsent,
            mediaAccessGranted = mediaGranted,
            overlayGranted = overlayGranted,
            batteryOptimizationIgnored = batteryIgnored,
            backgroundServiceRunning = SafeHerBackgroundProtectionService.isRunning
        )
    }

    fun openNotificationListenerSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openOverlaySettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }.onFailure {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(fallback) }
            }
        }
    }

    fun openBatteryOptimizationSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val directIntent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching {
                context.startActivity(directIntent)
                true
            }.getOrDefault(false)

            if (!started) {
                val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(fallback) }
            }
        }
    }

    fun requestNotificationListenerRebind(): Boolean {
        return runCatching {
            NotificationListenerService.requestRebind(
                ComponentName(context, SafeHerNotificationListenerService::class.java)
            )
            true
        }.getOrDefault(false)
    }

    fun buildBlockActionPlan(packageName: String): BlockActionPlan {
        val normalized = normalizePackageForMatrix(packageName)
        val appName = resolveFriendlyAppName(packageName)
        val isSms = normalized == "com.google.android.apps.messaging"

        if (isSms) {
            val isDefaultDialer = runCatching {
                val telecom = context.getSystemService(TelecomManager::class.java)
                telecom?.defaultDialerPackage == context.packageName
            }.getOrDefault(false)
            val isDefaultSms = runCatching {
                Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
            }.getOrDefault(false)
            val canManageBlocked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N

            return BlockActionPlan(
                packageName = packageName,
                appDisplayName = appName,
                isSmsOrCarrier = true,
                canDirectBlockInApp = isDefaultDialer || isDefaultSms,
                canOpenSystemBlockedNumbers = canManageBlocked,
                honestExplanation = "SafeHer is not your default Phone or SMS app, so Android restricts direct write access to the system Blocked Numbers list. SafeHer can open Android's system Blocked Numbers settings for you instead.",
                stepByStepInstructions = "1. Tap 'Open System Block Settings' below.\n2. Add the phone number to Android's Blocked Numbers list.\n3. Optionally block & report spam inside your SMS app."
            )
        }

        return BlockActionPlan(
            packageName = packageName,
            appDisplayName = appName,
            isSmsOrCarrier = false,
            canDirectBlockInApp = false,
            canOpenSystemBlockedNumbers = false,
            honestExplanation = "Android isolates third-party messaging apps, so SafeHer cannot remotely press Block inside $appName. SafeHer opens $appName for you so you can confirm blocking directly.",
            stepByStepInstructions = "1. Open $appName and select the conversation.\n2. Tap the sender's name or profile menu.\n3. Choose 'Block' (and optionally 'Report' / mute notifications)."
        )
    }

    fun openSystemBlockSettingsOrApp(packageName: String): Boolean {
        val plan = buildBlockActionPlan(packageName)
        if (plan.isSmsOrCarrier && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val telecom = context.getSystemService(TelecomManager::class.java)
            val blockIntent = runCatching { telecom?.createManageBlockedNumbersIntent() }.getOrNull()
            if (blockIntent != null) {
                blockIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val opened = runCatching {
                    context.startActivity(blockIntent)
                    true
                }.getOrDefault(false)
                if (opened) return true
            }
        }
        return openAppBlockGuide(packageName)
    }

    fun openAppBlockGuide(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(launchIntent); true }.getOrDefault(false)) {
                return true
            }
        }
        val appDetailsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(appDetailsIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Called by NotificationListenerService or AccessibilityService when background protection is active.
     * Strictly honors pause timer, app integration opt-in, allow-lists, and skips OTPs/credentials.
     */
    suspend fun processMonitoredText(
        sourcePackage: String,
        senderLabel: String,
        rawText: String,
        channelSource: String,
        bypassProtectionToggle: Boolean = false,
        inlineOverlayHandled: Boolean = false
    ): SecurityAlertEntity? {
        val prefs = preferencesRepository.settingsFlow.first()
        if (!bypassProtectionToggle && !prefs.isProtectionActiveNow()) return null

        val matrixPackage = normalizePackageForMatrix(sourcePackage)
        val integration = integrationDao.getIntegration(matrixPackage)
            ?: integrationDao.getIntegration(sourcePackage)
        if (!bypassProtectionToggle && (integration == null || !integration.isEnabled)) {
            return null
        }
        if (!bypassProtectionToggle && isAllowListed(sourcePackage, senderLabel)) {
            return null
        }

        val appDisplayName = integration?.appName ?: resolveFriendlyAppName(sourcePackage)
        val result: TextThreatResult = textEngine.analyze(
            rawText = rawText,
            languagePreference = prefs.selectedLanguage,
            autoDetectLanguage = prefs.autoLanguageDetection,
            manualAnalysisLanguage = prefs.manualEngineLanguage,
            sourcePackage = sourcePackage,
            senderLabel = senderLabel
        )

        val now = System.currentTimeMillis()
        preferencesRepository.updateLastAnalysisTimestamp(now)
        if (integration != null) {
            integrationDao.updateLastScanned(integration.packageName, now)
        }

        // SAFE and LOW results show nothing to the user
        if (!result.isPotentiallyHarmful || result.wasRedactedForCredentials || result.riskLevel == RiskLevel.LOW) {
            return null
        }

        val resolvedSender = senderLabel.ifBlank { "Unknown sender" }
        val alert = SecurityAlertEntity(
            sourceAppPackage = sourcePackage,
            sourceAppName = "$appDisplayName ($channelSource)",
            senderLabel = resolvedSender,
            contentPreview = rawText.trim().take(400),
            contentType = ScanMediaType.TEXT.name,
            threatCategory = result.category.displayName,
            riskLevel = result.riskLevel.displayName,
            confidenceScore = result.confidenceScore,
            detectedLanguage = result.languageDetection.displayLabel,
            explanation = result.explanation,
            warningSignalsSerialized = result.detectedSignals.joinToString("||"),
            recommendedActionsSerialized = result.recommendedActions.joinToString("||"),
            isUncertain = result.isUncertain,
            userFeedbackStatus = "PENDING",
            createdAt = now
        )

        val insertedId = alertDao.insertAlert(alert)
        val persisted = alert.copy(id = insertedId)

        if (!inlineOverlayHandled && result.riskLevel in setOf(RiskLevel.HIGH, RiskLevel.CRITICAL, RiskLevel.MEDIUM)) {
            if (prefs.fallbackNotificationsEnabled) {
                AlertNotificationHelper.showThreatAlertNotification(
                    context = context,
                    alertId = insertedId,
                    sourceAppName = appDisplayName,
                    categoryTitle = result.category.displayName,
                    riskLevel = result.riskLevel.displayName,
                    senderLabel = resolvedSender,
                    contentType = ScanMediaType.TEXT.name,
                    languagePreference = prefs.selectedLanguage,
                    discreet = true,
                    streakMode = prefs.streakModeEnabled
                )
            }
            if (prefs.floatingOverlayEnabled) {
                ProtectionOverlayManager.showFloatingWarning(
                    context = context,
                    alert = persisted,
                    languagePreference = prefs.selectedLanguage,
                    isBlurredMedia = false
                )
            }
        }
        return persisted
    }

    suspend fun processMonitoredBitmap(
        sourcePackage: String,
        senderLabel: String,
        bitmap: Bitmap,
        captionOrOcrHint: String? = null,
        channelSource: String = "Notification Image",
        bypassProtectionToggle: Boolean = false,
        inlineOverlayHandled: Boolean = false
    ): SecurityAlertEntity? {
        val analyzer = imageSafetyAnalyzer ?: return null
        val prefs = preferencesRepository.settingsFlow.first()
        if (!bypassProtectionToggle && !prefs.isProtectionActiveNow()) return null

        val matrixPackage = normalizePackageForMatrix(sourcePackage)
        val integration = integrationDao.getIntegration(matrixPackage)
            ?: integrationDao.getIntegration(sourcePackage)
        if (!bypassProtectionToggle && (integration == null || !integration.isEnabled)) {
            return null
        }
        if (!bypassProtectionToggle && isAllowListed(sourcePackage, senderLabel)) {
            return null
        }

        val mediaResult = analyzer.analyzeBitmap(
            bitmap = bitmap,
            mediaType = ScanMediaType.IMAGE,
            accompanyingCaptionOrOcrText = captionOrOcrHint,
            languagePreference = prefs.selectedLanguage,
            autoDetectLanguage = prefs.autoLanguageDetection,
            manualAnalysisLanguage = prefs.manualEngineLanguage
        )

        val now = System.currentTimeMillis()
        preferencesRepository.updateLastAnalysisTimestamp(now)
        if (integration != null) {
            integrationDao.updateLastScanned(integration.packageName, now)
        }

        if (!mediaResult.shouldBlurPreview && mediaResult.riskLevel == RiskLevel.LOW) {
            return null
        }

        val appDisplayName = integration?.appName ?: resolveFriendlyAppName(sourcePackage)
        val resolvedSender = senderLabel.ifBlank { "Unknown sender" }
        val alert = SecurityAlertEntity(
            sourceAppPackage = sourcePackage,
            sourceAppName = "$appDisplayName ($channelSource)",
            senderLabel = resolvedSender,
            contentPreview = captionOrOcrHint?.take(300) ?: "Image preview hidden for your privacy",
            contentType = ScanMediaType.IMAGE.name,
            threatCategory = mediaResult.threatCategory.displayName,
            riskLevel = mediaResult.riskLevel.displayName,
            confidenceScore = mediaResult.confidenceScore,
            detectedLanguage = mediaResult.textThreatResult?.languageDetection?.displayLabel ?: "On-Device Visual Rule + Heuristic",
            explanation = mediaResult.explanation,
            warningSignalsSerialized = mediaResult.detectedSignals.joinToString("||"),
            recommendedActionsSerialized = mediaResult.recommendedActions.joinToString("||"),
            isUncertain = mediaResult.isUncertain,
            userFeedbackStatus = "PENDING",
            createdAt = now
        )
        val id = alertDao.insertAlert(alert)
        val persisted = alert.copy(id = id)

        if (!inlineOverlayHandled && prefs.fallbackNotificationsEnabled) {
            AlertNotificationHelper.showThreatAlertNotification(
                context = context,
                alertId = id,
                sourceAppName = appDisplayName,
                categoryTitle = mediaResult.threatCategory.displayName,
                riskLevel = mediaResult.riskLevel.displayName,
                senderLabel = resolvedSender,
                contentType = ScanMediaType.IMAGE.name,
                languagePreference = prefs.selectedLanguage,
                blurredThumbnail = null,
                discreet = true,
                streakMode = prefs.streakModeEnabled
            )
        }
        if (!inlineOverlayHandled && prefs.floatingOverlayEnabled) {
            ProtectionOverlayManager.showFloatingWarning(
                context = context,
                alert = persisted,
                languagePreference = prefs.selectedLanguage,
                isBlurredMedia = true
            )
        }
        return persisted
    }

    suspend fun processGalleryMedia(
        mediaUri: Uri,
        mediaType: ScanMediaType,
        sourcePackage: String,
        displayName: String
    ): SecurityAlertEntity? {
        val prefs = preferencesRepository.settingsFlow.first()
        if (!prefs.isProtectionActiveNow() || !prefs.galleryWatcherEnabled) return null
        if (isAllowListed(sourcePackage, displayName)) return null

        val matrixPackage = normalizePackageForMatrix(sourcePackage)
        val integration = integrationDao.getIntegration(matrixPackage)
        if (integration != null && !integration.isEnabled) return null

        val result: MediaAnalysisResult? = when (mediaType) {
            ScanMediaType.VIDEO -> videoSafetyAnalyzer?.analyzeVideoWithMultilingual(
                context = context,
                uri = mediaUri,
                sampleFrames = 4,
                languagePreference = prefs.selectedLanguage,
                autoDetectLanguage = prefs.autoLanguageDetection,
                manualAnalysisLanguage = prefs.manualEngineLanguage
            )
            else -> imageSafetyAnalyzer?.analyzeUriWithOcr(
                context = context,
                uri = mediaUri,
                mediaType = ScanMediaType.IMAGE,
                languagePreference = prefs.selectedLanguage,
                autoDetectLanguage = prefs.autoLanguageDetection,
                manualAnalysisLanguage = prefs.manualEngineLanguage
            )
        }

        recordHealthEvent(
            routeKey = "gallery_watcher",
            status = "ACTIVE",
            detail = "Screened ${mediaType.name.lowercase()} ($displayName)"
        )

        if (result == null || (!result.shouldBlurPreview && result.riskLevel == RiskLevel.LOW)) {
            return null
        }

        val appDisplayName = integration?.appName ?: resolveFriendlyAppName(sourcePackage)
        val now = System.currentTimeMillis()
        preferencesRepository.updateLastAnalysisTimestamp(now)

        val alert = SecurityAlertEntity(
            sourceAppPackage = sourcePackage,
            sourceAppName = "$appDisplayName (Gallery Watcher)",
            senderLabel = displayName.ifBlank { "Saved media" },
            contentPreview = result.extractedOcrText?.take(300) ?: "Saved media hidden for safety",
            contentType = mediaType.name,
            threatCategory = result.threatCategory.displayName,
            riskLevel = result.riskLevel.displayName,
            confidenceScore = result.confidenceScore,
            detectedLanguage = result.textThreatResult?.languageDetection?.displayLabel ?: "Visual + OCR",
            explanation = result.explanation,
            warningSignalsSerialized = result.detectedSignals.joinToString("||"),
            recommendedActionsSerialized = result.recommendedActions.joinToString("||"),
            isUncertain = result.isUncertain,
            userFeedbackStatus = "PENDING",
            createdAt = now
        )
        val id = alertDao.insertAlert(alert)
        val persisted = alert.copy(id = id)

        if (prefs.fallbackNotificationsEnabled) {
            val blurredThumb = if (mediaType != ScanMediaType.VIDEO) {
                runCatching {
                    BitmapBlurUtils.loadBlurredPreviewFromUri(context, mediaUri, isVideo = false).second
                }.getOrNull()
            } else null

            AlertNotificationHelper.showThreatAlertNotification(
                context = context,
                alertId = id,
                sourceAppName = appDisplayName,
                categoryTitle = result.threatCategory.displayName,
                riskLevel = result.riskLevel.displayName,
                senderLabel = displayName,
                contentType = mediaType.name,
                languagePreference = prefs.selectedLanguage,
                blurredThumbnail = blurredThumb,
                discreet = true,
                streakMode = prefs.streakModeEnabled
            )
        }
        if (prefs.floatingOverlayEnabled) {
            ProtectionOverlayManager.showFloatingWarning(
                context = context,
                alert = persisted,
                languagePreference = prefs.selectedLanguage,
                isBlurredMedia = true
            )
        }
        return persisted
    }

    suspend fun recordScannerOrShareAlert(
        sourceAppName: String,
        senderLabel: String,
        contentPreview: String,
        mediaResult: MediaAnalysisResult
    ): SecurityAlertEntity {
        val now = System.currentTimeMillis()
        val prefs = preferencesRepository.settingsFlow.first()
        preferencesRepository.updateLastAnalysisTimestamp(now)
        recordHealthEvent(
            routeKey = "share_sheet",
            status = "ACTIVE",
            detail = "Analyzed ${mediaResult.mediaType.name.lowercase()} via $sourceAppName"
        )

        val resolvedSender = senderLabel.ifBlank { "Unknown sender" }
        val alert = SecurityAlertEntity(
            sourceAppPackage = "com.safeher.compatible.other",
            sourceAppName = sourceAppName,
            senderLabel = resolvedSender,
            contentPreview = contentPreview.take(400),
            contentType = mediaResult.mediaType.name,
            threatCategory = mediaResult.threatCategory.displayName,
            riskLevel = mediaResult.riskLevel.displayName,
            confidenceScore = mediaResult.confidenceScore,
            detectedLanguage = mediaResult.textThreatResult?.languageDetection?.displayLabel ?: "Visual / Local",
            explanation = mediaResult.explanation,
            warningSignalsSerialized = mediaResult.detectedSignals.joinToString("||"),
            recommendedActionsSerialized = mediaResult.recommendedActions.joinToString("||"),
            isUncertain = mediaResult.isUncertain,
            userFeedbackStatus = "PENDING",
            createdAt = now
        )

        val id = alertDao.insertAlert(alert)
        if (prefs.fallbackNotificationsEnabled && (mediaResult.shouldBlurPreview || mediaResult.riskLevel != RiskLevel.LOW)) {
            AlertNotificationHelper.showThreatAlertNotification(
                context = context,
                alertId = id,
                sourceAppName = sourceAppName,
                categoryTitle = mediaResult.threatCategory.displayName,
                riskLevel = mediaResult.riskLevel.displayName,
                senderLabel = resolvedSender,
                contentType = mediaResult.mediaType.name,
                languagePreference = prefs.selectedLanguage,
                discreet = true,
                streakMode = prefs.streakModeEnabled
            )
        }
        return alert.copy(id = id)
    }

    suspend fun markAlertDecision(
        alertId: Long,
        status: String,
        markFalsePositiveText: String? = null,
        sourcePackage: String = "",
        senderLabel: String = ""
    ) {
        if (alertId > 0L) {
            alertDao.updateFeedbackStatus(alertId, status)
        }
        if (status == "FALSE_POSITIVE" && !markFalsePositiveText.isNullOrBlank()) {
            textEngine.registerFalsePositive(markFalsePositiveText)
            val clean = RuleBasedThreatEngine.normalizeText(markFalsePositiveText)
            if (clean.length >= 4) {
                val (ruleKey, hash) = RuleBasedThreatEngine.buildPhraseRuleKey(markFalsePositiveText)
                suppressedRuleDao?.upsert(
                    SuppressedRuleEntity(
                        ruleKey = ruleKey,
                        ruleType = "PHRASE",
                        normalizedTextHash = hash,
                        normalizedTextPreview = clean.take(120),
                        sourcePackage = sourcePackage,
                        senderKey = senderLabel.trim().lowercase()
                    )
                )
            }
        }
    }

    suspend fun clearSuppressedRules() {
        suppressedRuleDao?.clearAll()
        textEngine.clearOverrides()
    }

    fun normalizePackageForMatrix(pkg: String): String = when (pkg) {
        "com.whatsapp.w4b" -> "com.whatsapp"
        "com.samsung.android.messaging" -> "com.google.android.apps.messaging"
        else -> pkg
    }

    private fun resolveFriendlyAppName(pkg: String): String = when (pkg) {
        "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
        "org.telegram.messenger" -> "Telegram"
        "com.instagram.android" -> "Instagram"
        "com.zhiliaoapp.musically" -> "TikTok"
        "com.facebook.orca" -> "Messenger"
        "com.google.android.apps.messaging", "com.samsung.android.messaging" -> "SMS"
        "com.twitter.android" -> "X"
        "com.snapchat.android" -> "Snapchat"
        else -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    private fun isAccessibilityServiceEnabled(context: Context, service: ComponentName): Boolean {
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val component = ComponentName.unflattenFromString(splitter.next())
            if (component != null && component == service) {
                return true
            }
        }
        return false
    }

    companion object {
        fun notificationListenerComponent(context: Context): ComponentName =
            ComponentName(context, SafeHerNotificationListenerService::class.java)
    }
}
