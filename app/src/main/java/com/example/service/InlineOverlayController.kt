package com.example.service

import java.util.concurrent.ConcurrentHashMap

data class OverlayRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

data class InlineOverlaySpec(
    val overlayKey: String,
    val contentHash: String,
    val sourcePackage: String,
    val senderLabel: String,
    val isMedia: Boolean,
    val riskLevel: String,
    val categoryTitle: String,
    val explanation: String,
    val rawTextPreview: String,
    val signals: List<String>,
    val alertId: Long,
    val targetRect: OverlayRect,
    val discreetBadge: Boolean = false
) {
    val isHighOrCritical: Boolean
        get() = riskLevel.equals("HIGH", ignoreCase = true) ||
            riskLevel.equals("CRITICAL", ignoreCase = true)
}

/**
 * Pure, unit-testable coordinator managing inline TYPE_ACCESSIBILITY_OVERLAY placement,
 * dismissed/proceeded/suppressed content hashes, foreground exit clearing, and screenshot throttling.
 */
class InlineOverlayController(
    private val ownPackageName: String,
    private val screenshotCooldownMs: Long = 1600L,
    private val dismissalTtlMs: Long = 10 * 60 * 1000L
) {
    private val activeSpecs = ConcurrentHashMap<String, InlineOverlaySpec>()
    private val suppressedContentHashes = ConcurrentHashMap<String, Long>()
    @Volatile
    private var lastScreenshotAtMs: Long = 0L

    fun currentActiveSpecs(): List<InlineOverlaySpec> = activeSpecs.values.toList()

    fun shouldClearOnEvent(
        foregroundPackage: String?,
        isEditableOrPasswordFocused: Boolean,
        enabledPackages: Set<String>
    ): Boolean {
        if (isEditableOrPasswordFocused) return true
        if (foregroundPackage.isNullOrBlank()) return false
        if (foregroundPackage == ownPackageName) return true
        return !enabledPackages.contains(foregroundPackage)
    }

    fun markUserActionForHash(contentHash: String, nowMs: Long = System.currentTimeMillis()) {
        if (contentHash.isNotBlank()) {
            suppressedContentHashes[contentHash] = nowMs
        }
        activeSpecs.entries.removeIf { it.value.contentHash == contentHash }
    }

    fun isHashSuppressed(contentHash: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val ts = suppressedContentHashes[contentHash] ?: return false
        if (nowMs - ts > dismissalTtlMs) {
            suppressedContentHashes.remove(contentHash)
            return false
        }
        return true
    }

    fun canShowOverlayForHash(contentHash: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        return !isHashSuppressed(contentHash, nowMs)
    }

    fun registerOrUpdateSpec(spec: InlineOverlaySpec, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isHashSuppressed(spec.contentHash, nowMs)) return false
        activeSpecs[spec.overlayKey] = spec
        return true
    }

    fun pruneKeysNotIn(visibleKeys: Set<String>): List<String> {
        val removed = mutableListOf<String>()
        val iter = activeSpecs.keys.iterator()
        while (iter.hasNext()) {
            val key = iter.next()
            if (!visibleKeys.contains(key)) {
                iter.remove()
                removed.add(key)
            }
        }
        return removed
    }

    fun clearAll(): List<String> {
        val keys = activeSpecs.keys.toList()
        activeSpecs.clear()
        return keys
    }

    fun tryAcquireScreenshotSlot(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (nowMs - lastScreenshotAtMs < screenshotCooldownMs) return false
        lastScreenshotAtMs = nowMs
        return true
    }

    fun clearDismissals() {
        suppressedContentHashes.clear()
    }

    companion object {
        fun computeBoundedOverlayRect(
            nodeBounds: OverlayRect,
            screenWidth: Int,
            screenHeight: Int,
            coverFullBounds: Boolean,
            minBannerHeightPx: Int
        ): OverlayRect? {
            if (screenWidth <= 0 || screenHeight <= 0) return null
            val clampedLeft = nodeBounds.left.coerceIn(0, screenWidth)
            val clampedRight = nodeBounds.right.coerceIn(0, screenWidth)
            val clampedTop = nodeBounds.top.coerceIn(0, screenHeight)
            val clampedBottom = nodeBounds.bottom.coerceIn(0, screenHeight)
            if (clampedRight - clampedLeft < 48 || clampedBottom - clampedTop < 28) {
                return null
            }

            return if (coverFullBounds) {
                val height = (clampedBottom - clampedTop).coerceAtLeast(minBannerHeightPx.coerceAtMost(screenHeight))
                val bottom = (clampedTop + height).coerceAtMost(screenHeight)
                val top = (bottom - height).coerceAtLeast(0)
                OverlayRect(clampedLeft, top, clampedRight, bottom)
            } else {
                // Compact banner anchored right above or at top of a MEDIUM-risk message
                val bannerHeight = minBannerHeightPx.coerceAtMost(screenHeight / 3)
                val top = if (clampedTop >= bannerHeight + 12) {
                    clampedTop - bannerHeight
                } else {
                    clampedTop
                }
                val bottom = (top + bannerHeight).coerceAtMost(screenHeight)
                OverlayRect(clampedLeft, top, clampedRight, bottom)
            }
        }
    }
}
