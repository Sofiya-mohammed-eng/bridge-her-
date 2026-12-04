package com.example.service

import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import com.example.SafeHerApplication
import com.example.media.ScanMediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Explicit user-consented single-frame MediaProjection foreground service.
 * Never performs continuous background screen recording; captures one frame on demand,
 * analyzes it locally on-device, and releases all projection resources immediately.
 */
class SafeHerMediaProjectionService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val cachedStreakMode = com.example.data.preferences.PrivacyPreferencesRepository.isStreakModeCachedSync(this)
            val notification = AlertNotificationHelper.buildMediaProjectionForegroundNotification(
                context = this,
                discreet = cachedStreakMode,
                streakMode = cachedStreakMode
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }

            val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                ?: Activity.RESULT_CANCELED
            @Suppress("DEPRECATION")
            val dataIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent?.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
            } else {
                intent?.getParcelableExtra(EXTRA_DATA_INTENT)
            }

            if (resultCode != Activity.RESULT_OK || dataIntent == null) {
                stopSelfCleanly()
                return START_NOT_STICKY
            }

            val projectionManager = getSystemService(MediaProjectionManager::class.java)
            val projection = projectionManager?.getMediaProjection(resultCode, dataIntent)
            if (projection == null) {
                stopSelfCleanly()
                return START_NOT_STICKY
            }

            mediaProjection = projection
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    releaseProjectionResources()
                    stopSelfCleanly()
                }
            }, Handler(Looper.getMainLooper()))

            captureSingleFrameAndAnalyze(projection)
        } catch (_: Throwable) {
            releaseProjectionResources()
            stopSelfCleanly()
        }
        return START_NOT_STICKY
    }

    private fun captureSingleFrameAndAnalyze(projection: MediaProjection) {
        val wm = getSystemService(WindowManager::class.java)
        val (width, height, dpi) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            Triple(bounds.width().coerceAtLeast(360), bounds.height().coerceAtLeast(640), resources.displayMetrics.densityDpi)
        } else {
            val dm = resources.displayMetrics
            Triple(dm.widthPixels.coerceAtLeast(360), dm.heightPixels.coerceAtLeast(640), dm.densityDpi)
        }

        val scaledW = (width / 2).coerceAtLeast(240)
        val scaledH = (height / 2).coerceAtLeast(320)

        val reader = ImageReader.newInstance(scaledW, scaledH, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        var frameCaptured = false
        reader.setOnImageAvailableListener({ r ->
            if (frameCaptured) return@setOnImageAvailableListener
            val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            frameCaptured = true
            try {
                val plane = image.planes.firstOrNull()
                if (plane != null && plane.pixelStride > 0) {
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = (rowStride - pixelStride * scaledW).coerceAtLeast(0)
                    val paddedWidth = scaledW + (rowPadding / pixelStride)
                    val rawBitmap = Bitmap.createBitmap(
                        paddedWidth,
                        scaledH,
                        Bitmap.Config.ARGB_8888
                    )
                    rawBitmap.copyPixelsFromBuffer(buffer)
                    val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, scaledW, scaledH)
                    if (cropped !== rawBitmap) rawBitmap.recycle()
                    analyzeCapturedBitmap(cropped)
                } else {
                    stopSelfCleanly()
                }
            } catch (_: Throwable) {
                stopSelfCleanly()
            } finally {
                runCatching { image.close() }
                releaseProjectionResources()
            }
        }, Handler(Looper.getMainLooper()))

        virtualDisplay = projection.createVirtualDisplay(
            "SafeHerScreenCheck",
            scaledW,
            scaledH,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            null
        )

        Handler(Looper.getMainLooper()).postDelayed({
            if (!frameCaptured) {
                releaseProjectionResources()
                stopSelfCleanly()
            }
        }, 4000L)
    }

    private fun analyzeCapturedBitmap(bitmap: Bitmap) {
        val app = applicationContext as? SafeHerApplication
        if (app == null) {
            bitmap.recycle()
            stopSelfCleanly()
            return
        }

        serviceScope.launch {
            try {
                val result = app.container.imageSafetyAnalyzer.analyzeBitmap(
                    bitmap = bitmap,
                    mediaType = ScanMediaType.SCREENSHOT
                )
                app.container.protectionAgentController.publishScreenCheckResult(result)
                if (result.shouldBlurPreview) {
                    val prefs = app.container.privacyPreferencesRepository.settingsFlow.first()
                    val alert = app.container.protectionAgentController.recordScannerOrShareAlert(
                        sourceAppName = "On-Demand Screen Check",
                        senderLabel = "Active Screen",
                        contentPreview = "On-demand screen check flagged ${result.threatCategory.displayName}",
                        mediaResult = result
                    )
                    AlertNotificationHelper.showThreatAlertNotification(
                        context = this@SafeHerMediaProjectionService,
                        alertId = alert.id,
                        sourceAppName = "Screen Check",
                        categoryTitle = result.threatCategory.displayName,
                        riskLevel = result.riskLevel.displayName,
                        senderLabel = "Active Screen",
                        contentType = ScanMediaType.SCREENSHOT.name,
                        languagePreference = prefs.selectedLanguage,
                        discreet = prefs.discreetNotificationsEnabled || prefs.streakModeEnabled,
                        streakMode = prefs.streakModeEnabled
                    )
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { bitmap.recycle() }
                stopSelfCleanly()
            }
        }
    }

    private fun releaseProjectionResources() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    private fun stopSelfCleanly() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { stopSelf() }
    }

    override fun onDestroy() {
        releaseProjectionResources()
        runCatching { serviceScope.cancel() }
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 7742
        const val EXTRA_RESULT_CODE = "extra_projection_result_code"
        const val EXTRA_DATA_INTENT = "extra_projection_data_intent"

        fun createStartIntent(context: Context, resultCode: Int, data: Intent): Intent {
            return Intent(context, SafeHerMediaProjectionService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA_INTENT, data)
            }
        }
    }
}
