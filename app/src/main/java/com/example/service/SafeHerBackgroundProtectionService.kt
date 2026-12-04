package com.example.service

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.SafeHerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Optional local foreground service keeping GalleryMediaWatcher active when user enables
 * SafeHer protection and media access, without uploading anything off-device.
 */
class SafeHerBackgroundProtectionService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var galleryWatcher: GalleryMediaWatcher? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunningFlag.set(true)
        galleryWatcher = GalleryMediaWatcher(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val app = applicationContext as? SafeHerApplication
        val cachedStreakMode = com.example.data.preferences.PrivacyPreferencesRepository.isStreakModeCachedSync(this)
        val notification = AlertNotificationHelper.buildBackgroundProtectionNotification(
            context = this,
            discreet = cachedStreakMode,
            streakMode = cachedStreakMode
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    FOREGROUND_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(FOREGROUND_ID, notification)
            }
        }.onFailure {
            stopSelf()
            return START_NOT_STICKY
        }

        serviceScope.launch {
            runCatching {
                val prefs = app?.container?.privacyPreferencesRepository?.settingsFlow?.first()
                if (prefs == null || !prefs.isProtectionActiveNow()) {
                    stopSelf()
                    return@launch
                }
                if (prefs.discreetNotificationsEnabled || prefs.streakModeEnabled) {
                    val updatedNotif = AlertNotificationHelper.buildBackgroundProtectionNotification(
                        context = applicationContext,
                        languagePreference = prefs.selectedLanguage,
                        discreet = prefs.discreetNotificationsEnabled || prefs.streakModeEnabled,
                        streakMode = prefs.streakModeEnabled
                    )
                    val nm = getSystemService(android.app.NotificationManager::class.java)
                    nm?.notify(FOREGROUND_ID, updatedNotif)
                }
                if (prefs.galleryWatcherEnabled && GalleryMediaWatcher.hasMediaReadPermission(applicationContext)) {
                    galleryWatcher?.start()
                    app.container.protectionAgentController.recordHealthEvent(
                        routeKey = "gallery_watcher",
                        status = "ACTIVE",
                        detail = "Gallery watcher active on-device"
                    )
                } else {
                    galleryWatcher?.stop()
                }

                if (NotificationManagerCompat.getEnabledListenerPackages(applicationContext).contains(packageName)) {
                    runCatching {
                        NotificationListenerService.requestRebind(
                            ComponentName(applicationContext, SafeHerNotificationListenerService::class.java)
                        )
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunningFlag.set(false)
        galleryWatcher?.destroy()
        galleryWatcher = null
        runCatching { serviceScope.cancel() }
        super.onDestroy()
    }

    companion object {
        private const val FOREGROUND_ID = 4108
        const val ACTION_START = "com.example.action.START_BACKGROUND_PROTECTION"
        const val ACTION_STOP = "com.example.action.STOP_BACKGROUND_PROTECTION"

        private val isRunningFlag = AtomicBoolean(false)
        val isRunning: Boolean
            get() = isRunningFlag.get()

        fun start(context: Context) {
            val intent = Intent(context, SafeHerBackgroundProtectionService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, SafeHerBackgroundProtectionService::class.java))
            }
        }
    }
}
