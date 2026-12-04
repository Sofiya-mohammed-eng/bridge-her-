package com.example.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.SafeHerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles quick Ignore / Dismiss notification actions locally on-device.
 */
class AlertActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val alertId = intent?.getLongExtra(AlertNotificationHelper.EXTRA_ALERT_ID, -1L) ?: -1L
        val notifId = intent?.getIntExtra(EXTRA_NOTIFICATION_ID, -1) ?: -1
        if (notifId > 0) {
            runCatching {
                context.getSystemService(NotificationManager::class.java)?.cancel(notifId)
            }
        }
        if (intent?.action == ACTION_IGNORE_ALERT && alertId > 0L) {
            val app = context.applicationContext as? SafeHerApplication ?: return
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    app.container.protectionAgentController.markAlertDecision(alertId, "IGNORED")
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_IGNORE_ALERT = "com.example.action.IGNORE_SAFEHER_ALERT"
        const val EXTRA_NOTIFICATION_ID = "extra_safeher_notification_id"
    }
}
