package com.example.security

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.R

/**
 * Single source of truth controlling Streak Mode camouflage identity, secret entrance timing,
 * neutral notification channel, and coded notification mappings.
 */
object CamouflageConfig {
    const val DEFAULT_NEUTRAL_APP_NAME: String = "Daily Streaks"
    const val NEUTRAL_ALIAS_CLASS: String = "com.example.MainAliasStreaks"
    const val SECRET_LONG_PRESS_MS: Long = 2000L
    const val REMINDER_CHANNEL_ID: String = "daily_reminders"

    @StringRes
    val NEUTRAL_APP_NAME_RES: Int = R.string.streak_neutral_app_name

    @StringRes
    val DEFAULT_HABIT_NAME_RES: Int = R.string.streak_default_habit_title

    @StringRes
    val REMINDER_CHANNEL_NAME_RES: Int = R.string.notif_channel_daily_reminders

    @StringRes
    val REMINDER_CHANNEL_DESC_RES: Int = R.string.notif_channel_daily_reminders_desc

    @DrawableRes
    val NEUTRAL_ICON_RES: Int = R.mipmap.ic_launcher_streaks

    enum class CodedAlertType(
        @StringRes val codedTitleRes: Int,
        @StringRes val codedBodyRes: Int,
        @StringRes val secretMeaningRes: Int
    ) {
        WARNING_DETECTED(
            codedTitleRes = R.string.coded_notif_warning_title,
            codedBodyRes = R.string.coded_notif_warning_body,
            secretMeaningRes = R.string.code_legend_warning_meaning
        ),
        HIGH_RISK_ALERT(
            codedTitleRes = R.string.coded_notif_high_title,
            codedBodyRes = R.string.coded_notif_high_body,
            secretMeaningRes = R.string.code_legend_high_meaning
        ),
        BACKUP_REMINDER(
            codedTitleRes = R.string.coded_notif_backup_title,
            codedBodyRes = R.string.coded_notif_backup_body,
            secretMeaningRes = R.string.code_legend_backup_meaning
        ),
        SERVICE_ACTIVE(
            codedTitleRes = R.string.coded_notif_service_title,
            codedBodyRes = R.string.coded_notif_service_body,
            secretMeaningRes = R.string.code_legend_service_meaning
        )
    }

    fun resolveAlertTypeForRisk(riskLevel: String): CodedAlertType {
        return if (riskLevel.equals("HIGH", ignoreCase = true) ||
            riskLevel.equals("CRITICAL", ignoreCase = true)
        ) {
            CodedAlertType.HIGH_RISK_ALERT
        } else {
            CodedAlertType.WARNING_DETECTED
        }
    }
}
