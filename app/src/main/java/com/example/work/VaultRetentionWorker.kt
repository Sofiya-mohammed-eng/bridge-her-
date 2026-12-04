package com.example.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.SafeHerApplication
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Offline-only periodic WorkManager job that enforces user-configured local retention
 * preferences by securely deleting expired evidence files and old alert records.
 */
class VaultRetentionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SafeHerApplication ?: return Result.success()
        val container = app.container

        return try {
            container.evidenceVaultRepository.purgeExpiredEvidence()
            val prefs = container.privacyPreferencesRepository.settingsFlow.first()
            if (prefs.autoDeleteRetentionDays > 0) {
                val cutoff = System.currentTimeMillis() -
                    prefs.autoDeleteRetentionDays.toLong() * 24L * 60L * 60L * 1000L
                container.database.securityAlertDao().deleteAlertsOlderThan(cutoff)
            }
            if (prefs.backupReminderEnabled &&
                prefs.evidenceCountSinceBackup >= prefs.backupReminderThreshold
            ) {
                com.example.service.AlertNotificationHelper.showBackupReminderNotification(
                    context = applicationContext,
                    newItemCount = prefs.evidenceCountSinceBackup,
                    languagePreference = prefs.selectedLanguage,
                    discreet = prefs.discreetNotificationsEnabled || prefs.streakModeEnabled,
                    streakMode = prefs.streakModeEnabled
                )
            }
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "safeher_local_retention_worker"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<VaultRetentionWorker>(
                24, TimeUnit.HOURS
            ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
