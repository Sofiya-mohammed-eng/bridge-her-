package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import com.example.R
import com.example.ai.LanguagePreference
import com.example.ui.i18n.createLocalizedContext
import java.util.concurrent.ConcurrentHashMap

interface InlineOverlayCallbacks {
    fun onReport(spec: InlineOverlaySpec)
    fun onBlock(spec: InlineOverlaySpec)
    fun onIgnore(spec: InlineOverlaySpec)
    fun onProceed(spec: InlineOverlaySpec)
    fun onNotHarmful(spec: InlineOverlaySpec)
}

/**
 * Manages anchored inline overlays inside supported messaging/social apps using
 * `WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY` (no SYSTEM_ALERT_WINDOW required
 * when AccessibilityService is enabled).
 */
object ProtectionOverlayManager {

    private val mainHandler = Handler(Looper.getMainLooper())

    private data class AttachedInlineOverlay(
        val view: View,
        val params: WindowManager.LayoutParams,
        val imageView: ImageView? = null,
        val ownedBitmap: Bitmap? = null
    )

    private val inlineOverlays = ConcurrentHashMap<String, AttachedInlineOverlay>()

    fun showOrUpdateInlineTextOverlay(
        service: AccessibilityService,
        spec: InlineOverlaySpec,
        languagePreference: LanguagePreference,
        callbacks: InlineOverlayCallbacks
    ) {
        mainHandler.post {
            runCatching {
                val wm = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@runCatching
                val existing = inlineOverlays[spec.overlayKey]
                if (existing != null && existing.view.isAttachedToWindow) {
                    val params = existing.params
                    val changed = params.x != spec.targetRect.left ||
                        params.y != spec.targetRect.top ||
                        params.width != spec.targetRect.width ||
                        params.height != spec.targetRect.height
                    if (changed) {
                        params.x = spec.targetRect.left
                        params.y = spec.targetRect.top
                        params.width = spec.targetRect.width
                        params.height = spec.targetRect.height
                        wm.updateViewLayout(existing.view, params)
                    }
                    return@runCatching
                }

                removeInlineOverlayInternal(wm, spec.overlayKey)
                val view = buildInlineTextCardView(service, spec, languagePreference, callbacks)
                val params = createAccessibilityOverlayLayoutParams(spec.targetRect)
                wm.addView(view, params)
                inlineOverlays[spec.overlayKey] = AttachedInlineOverlay(view = view, params = params)
            }
        }
    }

    fun showOrUpdateInlineMediaOverlay(
        service: AccessibilityService,
        spec: InlineOverlaySpec,
        blurredBitmap: Bitmap?,
        languagePreference: LanguagePreference,
        callbacks: InlineOverlayCallbacks
    ) {
        mainHandler.post {
            runCatching {
                val wm = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: run {
                    if (blurredBitmap != null && !blurredBitmap.isRecycled) blurredBitmap.recycle()
                    return@runCatching
                }
                val existing = inlineOverlays[spec.overlayKey]
                if (existing != null && existing.view.isAttachedToWindow) {
                    val params = existing.params
                    val changed = params.x != spec.targetRect.left ||
                        params.y != spec.targetRect.top ||
                        params.width != spec.targetRect.width ||
                        params.height != spec.targetRect.height
                    if (changed) {
                        params.x = spec.targetRect.left
                        params.y = spec.targetRect.top
                        params.width = spec.targetRect.width
                        params.height = spec.targetRect.height
                        wm.updateViewLayout(existing.view, params)
                    }
                    if (blurredBitmap != null && !blurredBitmap.isRecycled) {
                        blurredBitmap.recycle()
                    }
                    return@runCatching
                }

                removeInlineOverlayInternal(wm, spec.overlayKey)
                val (view, imageView) = buildInlineMediaShieldView(
                    context = service,
                    spec = spec,
                    blurredBitmap = blurredBitmap,
                    languagePreference = languagePreference,
                    callbacks = callbacks
                )
                val params = createAccessibilityOverlayLayoutParams(spec.targetRect)
                wm.addView(view, params)
                inlineOverlays[spec.overlayKey] = AttachedInlineOverlay(
                    view = view,
                    params = params,
                    imageView = imageView,
                    ownedBitmap = blurredBitmap
                )
            }.onFailure {
                if (blurredBitmap != null && !blurredBitmap.isRecycled) {
                    runCatching { blurredBitmap.recycle() }
                }
            }
        }
    }

    fun removeInlineOverlay(context: Context, overlayKey: String) {
        mainHandler.post {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            removeInlineOverlayInternal(wm, overlayKey)
        }
    }

    fun dismissAllInlineOverlays(context: Context) {
        mainHandler.post {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            val keys = inlineOverlays.keys.toList()
            keys.forEach { key ->
                removeInlineOverlayInternal(wm, key)
            }
        }
    }

    private fun removeInlineOverlayInternal(wm: WindowManager, overlayKey: String) {
        val attached = inlineOverlays.remove(overlayKey) ?: return
        runCatching {
            attached.imageView?.setImageDrawable(null)
            if (attached.view.isAttachedToWindow) {
                wm.removeViewImmediate(attached.view)
            }
        }
        attached.ownedBitmap?.let { bmp ->
            if (!bmp.isRecycled) {
                runCatching { bmp.recycle() }
            }
        }
    }

    private fun createAccessibilityOverlayLayoutParams(rect: OverlayRect): WindowManager.LayoutParams {
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }
        return WindowManager.LayoutParams(
            rect.width.coerceAtLeast(120),
            rect.height.coerceAtLeast(96),
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = rect.left
            y = rect.top
        }
    }

    private fun buildInlineTextCardView(
        context: Context,
        spec: InlineOverlaySpec,
        languagePreference: LanguagePreference,
        callbacks: InlineOverlayCallbacks
    ): View {
        val locCtx = createLocalizedContext(context, languagePreference)
        val dp = context.resources.displayMetrics.density
        fun d(v: Int): Int = (v * dp).toInt()

        val fillHex = if (spec.isHighOrCritical) "#FA0F1320" else "#EB141A29"
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(10), d(8), d(10), d(8))
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor(fillHex))
                cornerRadius = d(12).toFloat()
                setStroke(d(1).coerceAtLeast(2), riskStrokeColor(spec.riskLevel))
            }
            elevation = d(6).toFloat()
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = if (spec.discreetBadge) {
                locCtx.getString(R.string.streak_overlay_discreet_title)
            } else {
                "SafeHer • ${spec.categoryTitle}"
            }
            setTextColor(Color.WHITE)
            textSize = 12.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val riskPill = TextView(context).apply {
            text = if (spec.discreetBadge) {
                locCtx.getString(R.string.streak_overlay_discreet_pill)
            } else {
                spec.riskLevel.uppercase()
            }
            setTextColor(Color.WHITE)
            textSize = 10f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(d(6), d(2), d(6), d(2))
            background = GradientDrawable().apply {
                setColor(riskStrokeColor(spec.riskLevel))
                cornerRadius = d(6).toFloat()
            }
        }
        header.addView(title)
        header.addView(riskPill)
        root.addView(header)

        val reasonText = TextView(context).apply {
            val signalLine = spec.signals.firstOrNull().orEmpty()
            text = if (spec.isHighOrCritical && signalLine.isNotBlank()) {
                "${spec.explanation} ($signalLine)"
            } else {
                spec.explanation
            }
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11f
            maxLines = if (spec.isHighOrCritical) 3 else 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, d(4), 0, d(6))
        }
        root.addView(reasonText)

        // Single compact row of actions: REPORT | BLOCK | IGNORE | PROCEED | Not harmful
        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val buttons = listOf(
            Triple(locCtx.getString(R.string.warning_report), Color.parseColor("#7C3AED")) { callbacks.onReport(spec) },
            Triple(locCtx.getString(R.string.warning_block_sender), Color.parseColor("#334155")) { callbacks.onBlock(spec) },
            Triple(locCtx.getString(R.string.warning_ignore), Color.parseColor("#1E293B")) { callbacks.onIgnore(spec) },
            Triple(locCtx.getString(R.string.warning_proceed_short), Color.parseColor("#1E293B")) { callbacks.onProceed(spec) },
            Triple(locCtx.getString(R.string.warning_not_harmful), Color.parseColor("#0F766E")) { callbacks.onNotHarmful(spec) }
        )
        buttons.forEachIndexed { idx, (label, color, action) ->
            val btn = makeCompactInlineButton(context, label, color, action)
            val lp = LinearLayout.LayoutParams(0, d(34), 1f).apply {
                if (idx < buttons.lastIndex) marginEnd = d(4)
            }
            actionRow.addView(btn, lp)
        }
        root.addView(actionRow)
        return root
    }

    private fun buildInlineMediaShieldView(
        context: Context,
        spec: InlineOverlaySpec,
        blurredBitmap: Bitmap?,
        languagePreference: LanguagePreference,
        callbacks: InlineOverlayCallbacks
    ): Pair<View, ImageView?> {
        val locCtx = createLocalizedContext(context, languagePreference)
        val dp = context.resources.displayMetrics.density
        fun d(v: Int): Int = (v * dp).toInt()

        val frame = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F50F172A"))
                cornerRadius = d(12).toFloat()
                setStroke(d(2), Color.parseColor("#EF4444"))
            }
            clipToOutline = true
            elevation = d(6).toFloat()
        }

        var bgImageView: ImageView? = null
        if (blurredBitmap != null && !blurredBitmap.isRecycled) {
            bgImageView = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(blurredBitmap)
                alpha = 0.85f
            }
            frame.addView(
                bgImageView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        // Dark frosted scrim so underlying raw image pixels remain completely concealed
        val scrim = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(d(12), d(10), d(12), d(10))
            setBackgroundColor(Color.parseColor("#B80B101D"))
        }

        val headline = TextView(context).apply {
            text = if (spec.discreetBadge) {
                locCtx.getString(R.string.inline_media_shield_discreet_headline)
            } else {
                locCtx.getString(R.string.inline_media_shield_headline)
            }
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        scrim.addView(headline)

        val detail = TextView(context).apply {
            text = spec.explanation
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11f
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, d(4), 0, d(8))
        }
        scrim.addView(detail)

        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val buttons = listOf(
            Triple(locCtx.getString(R.string.warning_report), Color.parseColor("#7C3AED")) { callbacks.onReport(spec) },
            Triple(locCtx.getString(R.string.warning_block_sender), Color.parseColor("#334155")) { callbacks.onBlock(spec) },
            Triple(locCtx.getString(R.string.warning_ignore), Color.parseColor("#1E293B")) { callbacks.onIgnore(spec) },
            Triple(locCtx.getString(R.string.warning_proceed_short), Color.parseColor("#1E293B")) { callbacks.onProceed(spec) }
        )
        buttons.forEachIndexed { idx, (label, color, action) ->
            val btn = makeCompactInlineButton(context, label, color, action)
            val lp = LinearLayout.LayoutParams(0, d(36), 1f).apply {
                if (idx < buttons.lastIndex) marginEnd = d(4)
            }
            actionRow.addView(btn, lp)
        }
        scrim.addView(actionRow)

        frame.addView(
            scrim,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        return frame to bgImageView
    }

    private fun makeCompactInlineButton(
        context: Context,
        label: String,
        fillColor: Int,
        onClick: () -> Unit
    ): Button {
        val dp = context.resources.displayMetrics.density
        return Button(context).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 10f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding((4 * dp).toInt(), 0, (4 * dp).toInt(), 0)
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            background = GradientDrawable().apply {
                setColor(fillColor)
                cornerRadius = 8 * dp
                setStroke((1 * dp).toInt(), Color.parseColor("#475569"))
            }
            setOnClickListener { onClick() }
        }
    }

    fun launchAlertAction(context: Context, alertId: Long, action: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlertNotificationHelper.EXTRA_ALERT_ID, alertId)
            putExtra(AlertNotificationHelper.EXTRA_ALERT_ACTION, action)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun riskStrokeColor(riskLevel: String): Int = when (riskLevel.uppercase()) {
        "CRITICAL" -> Color.parseColor("#B91C1C")
        "HIGH" -> Color.parseColor("#EF4444")
        "MEDIUM" -> Color.parseColor("#F59E0B")
        else -> Color.parseColor("#7C3AED")
    }
}
