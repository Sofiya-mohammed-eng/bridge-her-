package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.LanguagePreference
import com.example.security.CamouflageConfig
import com.example.ui.i18n.createLocalizedContext

object AlertNotificationHelper {
    const val CHANNEL_ALERTS = "safeher_security_alerts"
    const val CHANNEL_PROTECTION = "safeher_protection_service"
    const val CHANNEL_REMINDERS = CamouflageConfig.REMINDER_CHANNEL_ID
    const val EXTRA_ALERT_ID = "extra_safeher_alert_id"
    const val EXTRA_ALERT_ACTION = "extra_safeher_alert_action"

    const val ACTION_REPORT = "REPORT"
    const val ACTION_CAPTURE_EVIDENCE = "CAPTURE_EVIDENCE"
    const val ACTION_BLOCK = "BLOCK"

    private const val BACKUP_REMINDER_NOTIF_ID = 4901

    fun ensureChannels(
        context: Context,
        languagePreference: LanguagePreference = LanguagePreference.AUTO
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val locCtx = createLocalizedContext(context, languagePreference)
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                val alertChannel = NotificationChannel(
                    CHANNEL_ALERTS,
                    locCtx.getString(R.string.notif_channel_alerts_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = locCtx.getString(R.string.notif_channel_alerts_desc)
                }
                val serviceChannel = NotificationChannel(
                    CHANNEL_PROTECTION,
                    locCtx.getString(R.string.notif_channel_service_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = locCtx.getString(R.string.notif_channel_service_desc)
                }
                val remindersChannel = NotificationChannel(
                    CHANNEL_REMINDERS,
                    locCtx.getString(CamouflageConfig.REMINDER_CHANNEL_NAME_RES),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = locCtx.getString(CamouflageConfig.REMINDER_CHANNEL_DESC_RES)
                }
                manager.createNotificationChannel(alertChannel)
                manager.createNotificationChannel(serviceChannel)
                manager.createNotificationChannel(remindersChannel)
            }
        }
    }

    fun showThreatAlertNotification(
        context: Context,
        alertId: Long,
        sourceAppName: String,
        categoryTitle: String,
        riskLevel: String,
        senderLabel: String = "",
        contentType: String = "TEXT",
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        blurredThumbnail: Bitmap? = null,
        discreet: Boolean = false,
        streakMode: Boolean = false
    ) {
        val builder = buildThreatAlertNotification(
            context = context,
            alertId = alertId,
            sourceAppName = sourceAppName,
            categoryTitle = categoryTitle,
            riskLevel = riskLevel,
            senderLabel = senderLabel,
            contentType = contentType,
            languagePreference = languagePreference,
            blurredThumbnail = blurredThumbnail,
            discreet = discreet,
            streakMode = streakMode
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        runCatching {
            val notifId = (1000 + (alertId % 9000)).toInt()
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.notify(notifId, builder)
        }
    }

    fun buildThreatAlertNotification(
        context: Context,
        alertId: Long,
        sourceAppName: String,
        categoryTitle: String,
        riskLevel: String,
        senderLabel: String = "",
        contentType: String = "TEXT",
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        blurredThumbnail: Bitmap? = null,
        discreet: Boolean = false,
        streakMode: Boolean = false
    ): Notification {
        val locCtx = createLocalizedContext(context, languagePreference)
        ensureChannels(context, languagePreference)
        val notifId = (1000 + (alertId % 9000)).toInt()

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_ALERT_ID, alertId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            alertId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val reportIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_ALERT_ID, alertId)
            putExtra(EXTRA_ALERT_ACTION, ACTION_REPORT)
        }
        val reportPendingIntent = PendingIntent.getActivity(
            context,
            (alertId.toInt() + 200_000),
            reportIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ignoreIntent = Intent(context, AlertActionReceiver::class.java).apply {
            action = AlertActionReceiver.ACTION_IGNORE_ALERT
            putExtra(EXTRA_ALERT_ID, alertId)
            putExtra(AlertActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
        }
        val ignorePendingIntent = PendingIntent.getBroadcast(
            context,
            (alertId.toInt() + 100_000),
            ignoreIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priority = if (riskLevel.equals("CRITICAL", ignoreCase = true)) {
            NotificationCompat.PRIORITY_MAX
        } else {
            NotificationCompat.PRIORITY_HIGH
        }

        if (streakMode) {
            val coded = CamouflageConfig.resolveAlertTypeForRisk(riskLevel)
            val codedTitle = locCtx.getString(coded.codedTitleRes)
            val codedBody = locCtx.getString(coded.codedBodyRes)
            val codedPublic = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification_streak)
                .setContentTitle(codedTitle)
                .setContentText(codedBody)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()

            return NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification_streak)
                .setContentTitle(codedTitle)
                .setContentText(codedBody)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(codedPublic)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
        }

        val neutralTitle = locCtx.getString(R.string.notif_discreet_title)
        val neutralBody = locCtx.getString(R.string.notif_discreet_body)
        val publicNotification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(neutralTitle)
            .setContentText(neutralBody)
            .setPriority(priority)
            .setAutoCancel(true)
            .build()

        if (discreet) {
            return NotificationCompat.Builder(context, CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_notification_shield)
                .setContentTitle(neutralTitle)
                .setContentText(neutralBody)
                .setPriority(priority)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicNotification)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
        }

        val typeLabel = when (contentType.uppercase()) {
            "VIDEO" -> locCtx.getString(R.string.notif_type_video)
            "IMAGE", "SCREENSHOT" -> locCtx.getString(R.string.notif_type_image)
            "AUDIO" -> locCtx.getString(R.string.notif_type_audio)
            else -> locCtx.getString(R.string.notif_type_text)
        }
        val isMedia = contentType.uppercase() in setOf("VIDEO", "IMAGE", "SCREENSHOT")
        val headline = if (isMedia) {
            locCtx.getString(R.string.shield_potentially_harmful_category, categoryTitle)
        } else {
            "$categoryTitle (${riskLevel.uppercase()})"
        }
        val resolvedSender = senderLabel.ifBlank { locCtx.getString(R.string.notif_unknown_sender) }
        val summary = locCtx.getString(R.string.notif_summary_format, resolvedSender, typeLabel, sourceAppName)
        val bigText = locCtx.getString(R.string.notif_big_text_format, summary)

        val builder = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(headline)
            .setContentText(summary)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(headline)
                    .bigText(bigText)
            )
            .setPriority(priority)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, locCtx.getString(R.string.notif_action_review), pendingIntent)
            .addAction(0, locCtx.getString(R.string.warning_report), reportPendingIntent)
            .addAction(0, locCtx.getString(R.string.notif_action_ignore), ignorePendingIntent)

        if (blurredThumbnail != null && !blurredThumbnail.isRecycled) {
            builder.setLargeIcon(blurredThumbnail)
        }

        return builder.build()
    }

    fun showBackupReminderNotification(
        context: Context,
        newItemCount: Int,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        discreet: Boolean = false,
        streakMode: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        runCatching {
            val notif = buildBackupReminderNotification(
                context = context,
                newItemCount = newItemCount,
                languagePreference = languagePreference,
                discreet = discreet,
                streakMode = streakMode
            )
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.notify(BACKUP_REMINDER_NOTIF_ID, notif)
        }
    }

    fun buildBackupReminderNotification(
        context: Context,
        newItemCount: Int,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        discreet: Boolean = false,
        streakMode: Boolean = false
    ): Notification {
        val locCtx = createLocalizedContext(context, languagePreference)
        ensureChannels(context, languagePreference)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            BACKUP_REMINDER_NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (streakMode) {
            val coded = CamouflageConfig.CodedAlertType.BACKUP_REMINDER
            val title = locCtx.getString(coded.codedTitleRes)
            val body = locCtx.getString(coded.codedBodyRes)
            val publicVersion = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification_streak)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(true)
                .build()
            return NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification_streak)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
        }

        val title = if (discreet) {
            locCtx.getString(R.string.notif_discreet_title)
        } else {
            locCtx.getString(R.string.backup_reminder_notif_title)
        }
        val body = if (discreet) {
            locCtx.getString(R.string.notif_discreet_body)
        } else {
            locCtx.getString(R.string.backup_reminder_notif_body, newItemCount)
        }
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_PROTECTION)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(locCtx.getString(R.string.notif_discreet_title))
            .setContentText(locCtx.getString(R.string.notif_discreet_body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build()

        return NotificationCompat.Builder(context, CHANNEL_PROTECTION)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun buildMediaProjectionForegroundNotification(
        context: Context,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        discreet: Boolean = false,
        streakMode: Boolean = false
    ): Notification {
        val locCtx = createLocalizedContext(context, languagePreference)
        ensureChannels(context, languagePreference)
        if (streakMode) {
            val coded = CamouflageConfig.CodedAlertType.SERVICE_ACTIVE
            return NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification_streak)
                .setContentTitle(locCtx.getString(coded.codedTitleRes))
                .setContentText(locCtx.getString(coded.codedBodyRes))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setOngoing(true)
                .build()
        }
        val title = if (discreet) {
            locCtx.getString(R.string.notif_discreet_fg_title)
        } else {
            locCtx.getString(R.string.notif_screen_check_title)
        }
        val body = if (discreet) {
            locCtx.getString(R.string.notif_discreet_fg_body)
        } else {
            locCtx.getString(R.string.notif_screen_check_body)
        }
        return NotificationCompat.Builder(context, CHANNEL_PROTECTION)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .build()
    }

    fun buildBackgroundProtectionNotification(
        context: Context,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        discreet: Boolean = false,
        streakMode: Boolean = false
    ): Notification {
        val locCtx = createLocalizedContext(context, languagePreference)
        ensureChannels(context, languagePreference)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            4108,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (streakMode) {
            val coded = CamouflageConfig.CodedAlertType.SERVICE_ACTIVE
            val title = locCtx.getString(coded.codedTitleRes)
            val body = locCtx.getString(coded.codedBodyRes)
            val publicVersion = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification_streak)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .build()
            return NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification_streak)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setOngoing(true)
                .setContentIntent(pendingIntent)
                .build()
        }
        val neutralTitle = locCtx.getString(R.string.notif_discreet_fg_title)
        val neutralBody = locCtx.getString(R.string.notif_discreet_fg_body)
        val publicNotification = NotificationCompat.Builder(context, CHANNEL_PROTECTION)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(neutralTitle)
            .setContentText(neutralBody)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

        return NotificationCompat.Builder(context, CHANNEL_PROTECTION)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(
                if (discreet) neutralTitle else locCtx.getString(R.string.notif_bg_protection_title)
            )
            .setContentText(
                if (discreet) neutralBody else locCtx.getString(R.string.notif_bg_protection_body)
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }
}
