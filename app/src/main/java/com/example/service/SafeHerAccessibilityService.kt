package com.example.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.SafeHerApplication
import com.example.ai.RiskLevel
import com.example.media.BitmapBlurUtils
import com.example.security.Sha256Integrity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Strictly scoped AccessibilityService for user-authorized messaging & social interfaces.
 * Renders inline TYPE_ACCESSIBILITY_OVERLAY shields over flagged incoming text and media thumbnails
 * while skipping password fields, editable input boxes, editable ancestors, outgoing typed text,
 * banking apps, and SafeHer itself.
 */
class SafeHerAccessibilityService : AccessibilityService() {

    private data class TextNodeCandidate(
        val overlayKey: String,
        val contentHash: String,
        val text: String,
        val rect: OverlayRect
    )

    private data class VisualNodeCandidate(
        val overlayKey: String,
        val rect: OverlayRect,
        val captionDesc: String?
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val inspectMutex = Mutex()
    private val recentTextHashes = LinkedHashMap<String, Long>(120, 0.75f, true)
    private val activeAlertIdByContentHash = ConcurrentHashMap<String, Long>()
    private val activeMediaKeyByBoundsSignature = ConcurrentHashMap<String, String>()

    private lateinit var inlineOverlayController: InlineOverlayController
    private var pendingInspectionRunnable: Runnable? = null

    private val allowedMessagingPackages = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "com.instagram.android",
        "com.zhiliaoapp.musically",
        "com.facebook.orca",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.twitter.android",
        "com.snapchat.android"
    )

    override fun onCreate() {
        super.onCreate()
        inlineOverlayController = InlineOverlayController(ownPackageName = packageName)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = WeakReference(this)
        if (!::inlineOverlayController.isInitialized) {
            inlineOverlayController = InlineOverlayController(ownPackageName = packageName)
        }
        val app = applicationContext as? SafeHerApplication ?: return
        serviceScope.launch {
            runCatching {
                app.container.protectionAgentController.recordHealthEvent(
                    routeKey = "accessibility",
                    status = "ACTIVE",
                    detail = "Accessibility service connected"
                )
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        runCatching {
            val evt = event ?: return
            val pkg = evt.packageName?.toString()
            if (pkg == packageName) {
                clearAllOverlaysNow()
                return
            }

            // Ignore transient soft-keyboard events so typing isn't interrupted needlessly unless editable focus exists
            val isInputMethod = pkg?.contains("inputmethod", ignoreCase = true) == true ||
                pkg?.contains("keyboard", ignoreCase = true) == true ||
                pkg == "com.android.systemui"

            if (evt.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !isInputMethod && pkg != null) {
                if (!allowedMessagingPackages.contains(pkg)) {
                    clearAllOverlaysNow()
                    return
                }
            }

            pendingInspectionRunnable?.let { mainHandler.removeCallbacks(it) }
            val delayMs = if (evt.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) 110L else 160L
            val runnable = Runnable { inspectActiveWindowSnapshot(pkg) }
            pendingInspectionRunnable = runnable
            mainHandler.postDelayed(runnable, delayMs)
        }
    }

    private fun inspectActiveWindowSnapshot(eventPackage: String?) {
        runCatching {
            val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
            val rootPkg = root.packageName?.toString() ?: eventPackage
            if (rootPkg.isNullOrBlank() || rootPkg == packageName) {
                clearAllOverlaysNow()
                return
            }

            val focused = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            val isEditableOrPasswordFocused = focused?.isEditable == true ||
                focused?.isPassword == true ||
                isComposerViewId(focused?.viewIdResourceName)

            if (isEditableOrPasswordFocused) {
                clearAllOverlaysNow()
                return
            }

            val textCandidates = mutableListOf<TextNodeCandidate>()
            val visualCandidates = mutableListOf<VisualNodeCandidate>()
            collectWindowCandidates(
                pkg = rootPkg,
                node = root,
                textOut = textCandidates,
                visualOut = visualCandidates,
                depth = 0
            )

            val dm = resources.displayMetrics
            val screenWidth = dm.widthPixels.coerceAtLeast(1)
            val screenHeight = dm.heightPixels.coerceAtLeast(1)

            serviceScope.launch {
                inspectMutex.withLock {
                    processWindowCandidates(
                        pkg = rootPkg,
                        isEditableOrPasswordFocused = isEditableOrPasswordFocused,
                        textCandidates = textCandidates,
                        visualCandidates = visualCandidates,
                        screenWidth = screenWidth,
                        screenHeight = screenHeight
                    )
                }
            }
        }
    }

    private suspend fun processWindowCandidates(
        pkg: String,
        isEditableOrPasswordFocused: Boolean,
        textCandidates: List<TextNodeCandidate>,
        visualCandidates: List<VisualNodeCandidate>,
        screenWidth: Int,
        screenHeight: Int
    ) {
        val app = applicationContext as? SafeHerApplication ?: return
        val controller = app.container.protectionAgentController
        val prefs = app.container.privacyPreferencesRepository.settingsFlow.first()

        if (!prefs.isProtectionActiveNow()) {
            clearAllOverlaysNow()
            return
        }

        val enabledDbPackages = runCatching {
            app.container.database.appIntegrationDao().getAllIntegrationsOnce()
                .filter { it.isEnabled }
                .flatMap { expandPackageAliases(it.packageName) }
                .toSet()
        }.getOrElse { allowedMessagingPackages }

        val effectiveEnabled = if (enabledDbPackages.isEmpty()) allowedMessagingPackages else enabledDbPackages
        if (inlineOverlayController.shouldClearOnEvent(pkg, isEditableOrPasswordFocused, effectiveEnabled)) {
            clearAllOverlaysNow()
            return
        }

        runCatching {
            controller.recordHealthEvent(
                routeKey = "accessibility",
                status = "ACTIVE",
                detail = "Inspected visible nodes in $pkg"
            )
        }

        val visibleOverlayKeys = mutableSetOf<String>()
        val callbacks = buildOverlayCallbacks(controller, prefs.selectedLanguage)
        val density = resources.displayMetrics.density
        val minTextBannerHeight = (108 * density).toInt()
        val now = System.currentTimeMillis()

        // 1. Evaluate visible incoming text nodes and render anchored inline overlays
        for (cand in textCandidates.take(10)) {
            if (inlineOverlayController.isHashSuppressed(cand.contentHash, now)) continue

            val analysis = controller.textEngine.analyze(
                rawText = cand.text,
                languagePreference = prefs.selectedLanguage,
                autoDetectLanguage = prefs.autoLanguageDetection,
                manualAnalysisLanguage = prefs.manualEngineLanguage,
                sourcePackage = pkg,
                senderLabel = "On-Screen Message"
            )

            // SAFE and LOW show nothing
            if (!analysis.isPotentiallyHarmful || analysis.wasRedactedForCredentials || analysis.riskLevel == RiskLevel.LOW) {
                continue
            }

            val existingAlertId = activeAlertIdByContentHash[cand.contentHash]
            val persistedAlertId = existingAlertId ?: run {
                val created = controller.processMonitoredText(
                    sourcePackage = pkg,
                    senderLabel = "On-Screen Message",
                    rawText = cand.text,
                    channelSource = "Accessibility",
                    inlineOverlayHandled = true
                )
                val id = created?.id ?: return@run -1L
                activeAlertIdByContentHash[cand.contentHash] = id
                if (activeAlertIdByContentHash.size > 160) {
                    activeAlertIdByContentHash.keys.firstOrNull()?.let { activeAlertIdByContentHash.remove(it) }
                }
                id
            }
            if (persistedAlertId <= 0L) continue

            val isHighOrCritical = analysis.riskLevel == RiskLevel.HIGH || analysis.riskLevel == RiskLevel.CRITICAL
            val boundedRect = InlineOverlayController.computeBoundedOverlayRect(
                nodeBounds = cand.rect,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                coverFullBounds = isHighOrCritical,
                minBannerHeightPx = minTextBannerHeight
            ) ?: continue

            val spec = InlineOverlaySpec(
                overlayKey = cand.overlayKey,
                contentHash = cand.contentHash,
                sourcePackage = pkg,
                senderLabel = "On-Screen Message",
                isMedia = false,
                riskLevel = analysis.riskLevel.displayName,
                categoryTitle = analysis.category.displayName,
                explanation = analysis.explanation,
                rawTextPreview = cand.text.take(400),
                signals = analysis.detectedSignals.take(2),
                alertId = persistedAlertId,
                targetRect = boundedRect,
                discreetBadge = prefs.streakModeEnabled
            )

            if (inlineOverlayController.registerOrUpdateSpec(spec, now)) {
                visibleOverlayKeys.add(spec.overlayKey)
                ProtectionOverlayManager.showOrUpdateInlineTextOverlay(
                    service = this,
                    spec = spec,
                    languagePreference = prefs.selectedLanguage,
                    callbacks = callbacks
                )
            }
        }

        // 2. Keep already-flagged inline media overlays smoothly anchored during cooldown
        val existingSpecsByKey = inlineOverlayController.currentActiveSpecs().associateBy { it.overlayKey }
        for (visual in visualCandidates.take(3)) {
            val activeMediaKey = activeMediaKeyByBoundsSignature[visual.overlayKey]
            val existingMediaSpec = activeMediaKey?.let { existingSpecsByKey[it] }
            if (existingMediaSpec != null && !inlineOverlayController.isHashSuppressed(existingMediaSpec.contentHash, now)) {
                val updatedRect = InlineOverlayController.computeBoundedOverlayRect(
                    nodeBounds = visual.rect,
                    screenWidth = screenWidth,
                    screenHeight = screenHeight,
                    coverFullBounds = true,
                    minBannerHeightPx = (140 * density).toInt()
                )
                if (updatedRect != null) {
                    val movedSpec = existingMediaSpec.copy(targetRect = updatedRect)
                    if (inlineOverlayController.registerOrUpdateSpec(movedSpec, now)) {
                        visibleOverlayKeys.add(movedSpec.overlayKey)
                        ProtectionOverlayManager.showOrUpdateInlineMediaOverlay(
                            service = this,
                            spec = movedSpec,
                            blurredBitmap = null,
                            languagePreference = prefs.selectedLanguage,
                            callbacks = callbacks
                        )
                    }
                }
            }
        }

        // 3. On API 30+, throttled screenshot crop classification for unscreened visible images/video thumbnails
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            visualCandidates.isNotEmpty() &&
            !isEditableOrPasswordFocused &&
            inlineOverlayController.tryAcquireScreenshotSlot(now)
        ) {
            val fullScreenBmp = captureScreenBitmapSuspending()
            if (fullScreenBmp != null) {
                try {
                    val minMediaBannerH = (140 * density).toInt()
                    for (visual in visualCandidates.take(3)) {
                        val cropLeft = visual.rect.left.coerceIn(0, (fullScreenBmp.width - 1).coerceAtLeast(0))
                        val cropTop = visual.rect.top.coerceIn(0, (fullScreenBmp.height - 1).coerceAtLeast(0))
                        val cropRight = visual.rect.right.coerceIn(cropLeft, fullScreenBmp.width)
                        val cropBottom = visual.rect.bottom.coerceIn(cropTop, fullScreenBmp.height)
                        val cropW = cropRight - cropLeft
                        val cropH = cropBottom - cropTop
                        if (cropW < 96 || cropH < 96) continue

                        var cropped: Bitmap? = null
                        try {
                            cropped = Bitmap.createBitmap(fullScreenBmp, cropLeft, cropTop, cropW, cropH)
                            val mediaHash = computeQuickMediaHash(pkg, cropped, visual.captionDesc)
                            if (inlineOverlayController.isHashSuppressed(mediaHash, now)) continue

                            val mediaResult = app.container.imageSafetyAnalyzer.analyzeBitmap(
                                bitmap = cropped,
                                mediaType = com.example.media.ScanMediaType.IMAGE,
                                accompanyingCaptionOrOcrText = visual.captionDesc,
                                languagePreference = prefs.selectedLanguage,
                                autoDetectLanguage = prefs.autoLanguageDetection,
                                manualAnalysisLanguage = prefs.manualEngineLanguage
                            )

                            if (!mediaResult.shouldBlurPreview || mediaResult.riskLevel == RiskLevel.LOW) {
                                continue
                            }

                            val existingAlertId = activeAlertIdByContentHash[mediaHash]
                            val mediaAlertId = existingAlertId ?: run {
                                val created = controller.processMonitoredBitmap(
                                    sourcePackage = pkg,
                                    senderLabel = "On-Screen Media",
                                    bitmap = cropped,
                                    captionOrOcrHint = visual.captionDesc,
                                    channelSource = "Accessibility Media",
                                    inlineOverlayHandled = true
                                )
                                val id = created?.id ?: return@run -1L
                                activeAlertIdByContentHash[mediaHash] = id
                                id
                            }
                            if (mediaAlertId <= 0L) continue

                            val boundedRect = InlineOverlayController.computeBoundedOverlayRect(
                                nodeBounds = visual.rect,
                                screenWidth = screenWidth,
                                screenHeight = screenHeight,
                                coverFullBounds = true,
                                minBannerHeightPx = minMediaBannerH
                            ) ?: continue

                            val blurredPreview = BitmapBlurUtils.blurBitmapDownsampled(
                                source = cropped,
                                targetSampleMaxDim = 96,
                                radius = 12
                            )
                            val mediaOverlayKey = "media|$pkg|$mediaHash"
                            activeMediaKeyByBoundsSignature[visual.overlayKey] = mediaOverlayKey

                            val spec = InlineOverlaySpec(
                                overlayKey = mediaOverlayKey,
                                contentHash = mediaHash,
                                sourcePackage = pkg,
                                senderLabel = "On-Screen Media",
                                isMedia = true,
                                riskLevel = mediaResult.riskLevel.displayName,
                                categoryTitle = mediaResult.threatCategory.displayName,
                                explanation = mediaResult.explanation,
                                rawTextPreview = visual.captionDesc.orEmpty(),
                                signals = mediaResult.detectedSignals.take(2),
                                alertId = mediaAlertId,
                                targetRect = boundedRect,
                                discreetBadge = prefs.streakModeEnabled
                            )

                            if (inlineOverlayController.registerOrUpdateSpec(spec, now)) {
                                visibleOverlayKeys.add(spec.overlayKey)
                                ProtectionOverlayManager.showOrUpdateInlineMediaOverlay(
                                    service = this,
                                    spec = spec,
                                    blurredBitmap = blurredPreview,
                                    languagePreference = prefs.selectedLanguage,
                                    callbacks = callbacks
                                )
                            } else if (!blurredPreview.isRecycled) {
                                blurredPreview.recycle()
                            }
                        } finally {
                            if (cropped != null && !cropped.isRecycled) {
                                cropped.recycle()
                            }
                        }
                    }
                } finally {
                    if (!fullScreenBmp.isRecycled) {
                        fullScreenBmp.recycle()
                    }
                }
            }
        }

        // Prune scrolled-off overlays
        val staleKeys = inlineOverlayController.pruneKeysNotIn(visibleOverlayKeys)
        staleKeys.forEach { key ->
            ProtectionOverlayManager.removeInlineOverlay(this, key)
        }
    }

    private fun buildOverlayCallbacks(
        controller: com.example.agent.ProtectionAgentController,
        languagePreference: com.example.ai.LanguagePreference
    ): InlineOverlayCallbacks = object : InlineOverlayCallbacks {
        override fun onReport(spec: InlineOverlaySpec) {
            inlineOverlayController.markUserActionForHash(spec.contentHash)
            ProtectionOverlayManager.removeInlineOverlay(this@SafeHerAccessibilityService, spec.overlayKey)
            ProtectionOverlayManager.launchAlertAction(
                this@SafeHerAccessibilityService,
                spec.alertId,
                AlertNotificationHelper.ACTION_REPORT
            )
        }

        override fun onBlock(spec: InlineOverlaySpec) {
            inlineOverlayController.markUserActionForHash(spec.contentHash)
            ProtectionOverlayManager.removeInlineOverlay(this@SafeHerAccessibilityService, spec.overlayKey)
            ProtectionOverlayManager.launchAlertAction(
                this@SafeHerAccessibilityService,
                spec.alertId,
                AlertNotificationHelper.ACTION_BLOCK
            )
        }

        override fun onIgnore(spec: InlineOverlaySpec) {
            inlineOverlayController.markUserActionForHash(spec.contentHash)
            ProtectionOverlayManager.removeInlineOverlay(this@SafeHerAccessibilityService, spec.overlayKey)
            serviceScope.launch {
                runCatching { controller.markAlertDecision(spec.alertId, "IGNORED") }
            }
        }

        override fun onProceed(spec: InlineOverlaySpec) {
            inlineOverlayController.markUserActionForHash(spec.contentHash)
            ProtectionOverlayManager.removeInlineOverlay(this@SafeHerAccessibilityService, spec.overlayKey)
            serviceScope.launch {
                runCatching { controller.markAlertDecision(spec.alertId, "PROCEEDED") }
            }
        }

        override fun onNotHarmful(spec: InlineOverlaySpec) {
            inlineOverlayController.markUserActionForHash(spec.contentHash)
            ProtectionOverlayManager.removeInlineOverlay(this@SafeHerAccessibilityService, spec.overlayKey)
            serviceScope.launch {
                runCatching {
                    controller.markAlertDecision(
                        alertId = spec.alertId,
                        status = "FALSE_POSITIVE",
                        markFalsePositiveText = spec.rawTextPreview,
                        sourcePackage = spec.sourcePackage,
                        senderLabel = spec.senderLabel
                    )
                }
            }
        }
    }

    private fun collectWindowCandidates(
        pkg: String,
        node: AccessibilityNodeInfo?,
        textOut: MutableList<TextNodeCandidate>,
        visualOut: MutableList<VisualNodeCandidate>,
        depth: Int
    ) {
        if (node == null || depth > 14 || (textOut.size >= 12 && visualOut.size >= 4)) return
        runCatching {
            if (!node.isVisibleToUser || node.isPassword || node.isEditable) return
            if (isComposerViewId(node.viewIdResourceName)) return

            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            val rect = OverlayRect(bounds.left, bounds.top, bounds.right, bounds.bottom)

            val candidateText = node.text?.toString()?.trim()
                ?.takeIf { it.length in 4..500 }
                ?: node.contentDescription?.toString()?.trim()?.takeIf { it.length in 10..300 }

            if (!candidateText.isNullOrBlank() &&
                textOut.size < 12 &&
                rect.width >= 48 &&
                rect.height >= 24 &&
                !isOutgoingBubbleText(candidateText) &&
                !isOrHasEditableAncestor(node)
            ) {
                val contentHash = Sha256Integrity.digestHex("$pkg|$candidateText".toByteArray(Charsets.UTF_8))
                val overlayKey = "txt|$pkg|${contentHash.take(16)}"
                textOut.add(
                    TextNodeCandidate(
                        overlayKey = overlayKey,
                        contentHash = contentHash,
                        text = candidateText,
                        rect = rect
                    )
                )
            }

            // Visual candidates: ImageView, VideoView, TextureView/SurfaceView thumbnails with reasonable aspect & size
            val className = node.className?.toString().orEmpty()
            val isVisualClass = className.endsWith("ImageView") ||
                className.endsWith("VideoView") ||
                className.endsWith("TextureView") ||
                className.endsWith("SurfaceView")
            if (isVisualClass &&
                visualOut.size < 4 &&
                rect.width >= 140 &&
                rect.height >= 140 &&
                !isComposerViewId(node.viewIdResourceName) &&
                !isOrHasEditableAncestor(node)
            ) {
                val visualSignature = "vis|$pkg|${rect.width / 24}x${rect.height / 24}|${node.viewIdResourceName.orEmpty()}"
                visualOut.add(
                    VisualNodeCandidate(
                        overlayKey = visualSignature,
                        rect = rect,
                        captionDesc = node.contentDescription?.toString()?.trim()?.takeIf { it.length in 4..200 }
                    )
                )
            }

            val count = node.childCount.coerceAtMost(40)
            for (i in 0 until count) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                collectWindowCandidates(pkg, child, textOut, visualOut, depth + 1)
            }
        }
    }

    private fun computeQuickMediaHash(pkg: String, bmp: Bitmap, caption: String?): String {
        val w = bmp.width.coerceAtLeast(1)
        val h = bmp.height.coerceAtLeast(1)
        val samples = listOf(
            bmp.getPixel(w / 4, h / 4),
            bmp.getPixel(w / 2, h / 2),
            bmp.getPixel((3 * w) / 4, (3 * h) / 4),
            bmp.getPixel(w / 4, (3 * h) / 4)
        ).joinToString(",")
        return Sha256Integrity.digestHex("$pkg|${w}x${h}|$samples|${caption.orEmpty()}".toByteArray(Charsets.UTF_8))
    }

    private suspend fun captureScreenBitmapSuspending(): Bitmap? =
        suspendCancellableCoroutine { cont ->
            captureScreenNonSecure { bmp ->
                if (cont.isActive) cont.resume(bmp)
                else if (bmp != null && !bmp.isRecycled) bmp.recycle()
            }
        }

    fun captureScreenNonSecure(onComplete: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onComplete(null)
            return
        }
        runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val bmp = runCatching {
                            val hwBuffer = screenshot.hardwareBuffer
                            val wrapped = Bitmap.wrapHardwareBuffer(hwBuffer, screenshot.colorSpace)
                            val copy = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                            wrapped?.recycle()
                            hwBuffer.close()
                            copy
                        }.getOrNull()
                        onComplete(bmp)
                    }

                    override fun onFailure(errorCode: Int) {
                        // Safely handles ERROR_TAKE_SCREENSHOT_SECURE_WINDOW (FLAG_SECURE) without crashing
                        onComplete(null)
                    }
                }
            )
        }.onFailure {
            onComplete(null)
        }
    }

    private fun clearAllOverlaysNow() {
        pendingInspectionRunnable?.let { mainHandler.removeCallbacks(it) }
        if (::inlineOverlayController.isInitialized) {
            inlineOverlayController.clearAll()
        }
        ProtectionOverlayManager.dismissAllInlineOverlays(this)
    }

    private fun expandPackageAliases(pkg: String): List<String> = when (pkg) {
        "com.whatsapp" -> listOf("com.whatsapp", "com.whatsapp.w4b")
        "com.google.android.apps.messaging" -> listOf("com.google.android.apps.messaging", "com.samsung.android.messaging")
        else -> listOf(pkg)
    }

    override fun onInterrupt() {
        clearAllOverlaysNow()
    }

    override fun onDestroy() {
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        clearAllOverlaysNow()
        super.onDestroy()
        runCatching { serviceScope.cancel() }
    }

    companion object {
        @Volatile
        private var activeInstance: WeakReference<SafeHerAccessibilityService>? = null

        private val COMPOSER_VIEW_ID_TOKENS = listOf(
            "entry", "input", "compose", "edit", "chat_input", "text_entry", "et_", "send_text", "reply_box", "search_src"
        )

        fun isAccessibilityServiceRunning(): Boolean = activeInstance?.get() != null

        fun takeSafeScreenshotIfAvailable(onComplete: (Bitmap?) -> Unit) {
            val svc = activeInstance?.get()
            if (svc == null) {
                onComplete(null)
                return
            }
            svc.captureScreenNonSecure(onComplete)
        }

        fun shouldSkipNodeText(
            isEditable: Boolean,
            isPassword: Boolean,
            hasEditableAncestor: Boolean,
            viewIdResourceName: String?,
            text: String
        ): Boolean {
            if (isEditable || isPassword || hasEditableAncestor) return true
            if (isComposerViewId(viewIdResourceName)) return true
            if (isOutgoingBubbleText(text)) return true
            return false
        }

        fun isComposerViewId(viewId: String?): Boolean {
            if (viewId.isNullOrBlank()) return false
            val lower = viewId.lowercase()
            return COMPOSER_VIEW_ID_TOKENS.any { lower.contains(it) }
        }

        fun isOutgoingBubbleText(text: String): Boolean {
            val trimmed = text.trim()
            val lower = trimmed.lowercase()
            return lower.startsWith("you:") ||
                lower.startsWith("you •") ||
                lower == "delivered" ||
                lower == "read" ||
                lower == "sent" ||
                lower == "type a message" ||
                lower == "write a message"
        }

        fun isOrHasEditableAncestor(node: AccessibilityNodeInfo?, maxHops: Int = 5): Boolean {
            var cur = node
            var hops = 0
            while (cur != null && hops < maxHops) {
                if (cur.isEditable || cur.isPassword) return true
                cur = runCatching { cur.parent }.getOrNull()
                hops++
            }
            return false
        }
    }
}
