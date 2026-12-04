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
import android.provider.Settings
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
import com.example.SafeHerApplication
import com.example.ai.LanguagePreference
import com.example.data.local.SecurityAlertEntity
import com.example.ui.i18n.createLocalizedContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

interface InlineOverlayCallbacks {
    fun onReport(spec: InlineOverlaySpec)
    fun onBlock(spec: InlineOverlaySpec)
    fun onIgnore(spec: InlineOverlaySpec)
    fun onProceed(spec: InlineOverlaySpec)
    fun onNotHarmful(spec: InlineOverlaySpec)
}

/**
 * Manages both:
 * 1. Anchored inline overlays inside supported messaging/social apps using
 *    `WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY` (no SYSTEM_ALERT_WINDOW required
 *    when AccessibilityService is enabled).
 * 2. Optional legacy `SYSTEM_ALERT_WINDOW` floating warning card when explicitly enabled.
 */
object ProtectionOverlayManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentOverlayView: View? = null

    private data class AttachedInlineOverlay(
        val view: View,
        val params: WindowManager.LayoutParams,
        val imageView: ImageView? = null,
        val ownedBitmap: Bitmap? = null
    )

    private val inlineOverlays = ConcurrentHashMap<String, AttachedInlineOverlay>()

    fun canShowOverlay(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
    }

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

    fun showFloatingWarning(
        context: Context,
        alert: SecurityAlertEntity,
        languagePreference: LanguagePreference,
        isBlurredMedia: Boolean
    ) {
        if (!canShowOverlay(context)) return
        mainHandler.post {
            runCatching {
                dismiss(context)
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@runCatching
                val locCtx = createLocalizedContext(context, languagePreference)
                val dp = context.resources.displayMetrics.density
                fun d(v: Int): Int = (v * dp).toInt()

                val root = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(d(14), d(12), d(14), d(12))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#EE11141E"))
                        cornerRadius = d(16).toFloat()
                        setStroke(d(1), riskStrokeColor(alert.riskLevel))
                    }
                    elevation = d(10).toFloat()
                }

                val headerRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val titleText = TextView(context).apply {
                    text = if (isBlurredMedia) {
                        locCtx.getString(R.string.shield_potentially_harmful_category, alert.threatCategory)
                    } else {
                        "${alert.threatCategory} • ${alert.sourceAppName}"
                    }
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val riskPill = TextView(context).apply {
                    text = alert.riskLevel.uppercase()
                    setTextColor(Color.WHITE)
                    textSize = 11f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setPadding(d(8), d(3), d(8), d(3))
                    background = GradientDrawable().apply {
                        setColor(riskStrokeColor(alert.riskLevel))
                        cornerRadius = d(8).toFloat()
                    }
                }
                val dismissBtn = TextView(context).apply {
                    text = "  ✕"
                    setTextColor(Color.parseColor("#CBD5E1"))
                    textSize = 16f
                    setPadding(d(8), d(4), d(4), d(4))
                    setOnClickListener { dismiss(context) }
                }
                headerRow.addView(titleText)
                headerRow.addView(riskPill)
                headerRow.addView(dismissBtn)
                root.addView(headerRow)

                val explanationView = TextView(context).apply {
                    text = alert.explanation
                    setTextColor(Color.parseColor("#E2E8F0"))
                    textSize = 12.5f
                    maxLines = 3
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, d(6), 0, d(4))
                }
                root.addView(explanationView)

                val signals = alert.warningSignalsSerialized.split("||").filter { it.isNotBlank() }.take(3)
                if (signals.isNotEmpty()) {
                    val signalsView = TextView(context).apply {
                        text = signals.joinToString(" • ")
                        setTextColor(Color.parseColor("#C4B5FD"))
                        textSize = 11f
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, 0, 0, d(8))
                    }
                    root.addView(signalsView)
                }

                val actionRow1 = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                val reportBtn = makeActionButton(
                    context = context,
                    label = locCtx.getString(R.string.warning_report),
                    fillColor = Color.parseColor("#7C3AED")
                ) {
                    launchAlertAction(context, alert.id, AlertNotificationHelper.ACTION_REPORT)
                    dismiss(context)
                }
                val captureBtn = makeActionButton(
                    context = context,
                    label = locCtx.getString(R.string.warning_capture_evidence),
                    fillColor = Color.parseColor("#1E293B")
                ) {
                    launchAlertAction(context, alert.id, AlertNotificationHelper.ACTION_CAPTURE_EVIDENCE)
                    dismiss(context)
                }
                actionRow1.addView(reportBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = d(6)
                })
                actionRow1.addView(captureBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                root.addView(actionRow1)

                val actionRow2 = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, d(6), 0, 0)
                }
                val blockBtn = makeActionButton(
                    context = context,
                    label = locCtx.getString(R.string.warning_block_sender),
                    fillColor = Color.parseColor("#1E293B")
                ) {
                    launchAlertAction(context, alert.id, AlertNotificationHelper.ACTION_BLOCK)
                    dismiss(context)
                }
                val ignoreBtn = makeActionButton(
                    context = context,
                    label = locCtx.getString(R.string.warning_ignore),
                    fillColor = Color.parseColor("#1E293B")
                ) {
                    val app = context.applicationContext as? SafeHerApplication
                    if (app != null) {
                        CoroutineScope(Dispatchers.IO).launch {
                            runCatching {
                                app.container.protectionAgentController.markAlertDecision(alert.id, "IGNORED")
                            }
                        }
                    }
                    dismiss(context)
                }
                actionRow2.addView(blockBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = d(6)
                })
                actionRow2.addView(ignoreBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                root.addView(actionRow2)

                val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    windowType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = d(48)
                }

                wm.addView(root, params)
                currentOverlayView = root
            }
        }
    }

    fun dismiss(context: Context) {
        mainHandler.post {
            runCatching {
                val view = currentOverlayView ?: return@runCatching
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                wm?.removeViewImmediate(view)
            }
            currentOverlayView = null
        }
    }

    private fun makeActionButton(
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
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = GradientDrawable().apply {
                setColor(fillColor)
                cornerRadius = (10 * dp)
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
