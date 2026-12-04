package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.LanguagePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.safeHerDataStore: DataStore<Preferences> by preferencesDataStore(name = "safeher_privacy_prefs")

data class PrivacySettingsState(
    val protectionEnabled: Boolean = false,
    val screenCaptureConsentActive: Boolean = false,
    val biometricLockEnabled: Boolean = true,
    val vaultPinHash: String = "",
    val vaultPinSalt: String = "",
    val autoDeleteRetentionDays: Int = 90, // 0 = Never, 30, 90, 180
    val lastAnalysisTimestamp: Long = 0L,
    val strictOfflineMode: Boolean = true,
    val consentBannerDismissed: Boolean = false,
    val selectedLanguage: LanguagePreference = LanguagePreference.AUTO,
    val autoLanguageDetection: Boolean = true,
    val manualEngineLanguage: LanguagePreference = LanguagePreference.ENGLISH,
    val pausedUntilTimestampMs: Long = 0L,
    val hideHighRiskNotifications: Boolean = false,
    val floatingOverlayEnabled: Boolean = false,
    val galleryWatcherEnabled: Boolean = false,
    val galleryWatcherConsentShown: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val disguisePreset: String = "DEFAULT",
    val discreetNotificationsEnabled: Boolean = false,
    val lastBackupAtMs: Long = 0L,
    val evidenceCountSinceBackup: Int = 0,
    val backupReminderEnabled: Boolean = false,
    val backupReminderThreshold: Int = 5,
    val recoveryPassphraseConfigured: Boolean = false,
    val fallbackNotificationsEnabled: Boolean = false,
    val streakModeEnabled: Boolean = false,
    val camouflageConsentAccepted: Boolean = false
) {
    val hasVaultPinConfigured: Boolean
        get() = vaultPinHash.isNotBlank() && vaultPinSalt.isNotBlank()

    fun isTemporarilyPaused(nowMs: Long = System.currentTimeMillis()): Boolean =
        pausedUntilTimestampMs > nowMs

    fun isProtectionActiveNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        protectionEnabled && !isTemporarilyPaused(nowMs)
}

class PrivacyPreferencesRepository(private val context: Context) {

    private object Keys {
        val PROTECTION_ENABLED = booleanPreferencesKey("protection_enabled")
        val SCREEN_CAPTURE_CONSENT = booleanPreferencesKey("screen_capture_consent")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_PIN_SALT = stringPreferencesKey("vault_pin_salt")
        val RETENTION_DAYS = intPreferencesKey("retention_days")
        val LAST_ANALYSIS_TS = longPreferencesKey("last_analysis_ts")
        val STRICT_OFFLINE_MODE = booleanPreferencesKey("strict_offline_mode")
        val CONSENT_BANNER_DISMISSED = booleanPreferencesKey("consent_banner_dismissed")
        val SELECTED_LANGUAGE = stringPreferencesKey("selected_language")
        val AUTO_LANGUAGE_DETECTION = booleanPreferencesKey("auto_language_detection")
        val MANUAL_ENGINE_LANGUAGE = stringPreferencesKey("manual_engine_language")
        val PAUSED_UNTIL_TS = longPreferencesKey("paused_until_ts")
        val HIDE_HIGH_RISK_NOTIFICATIONS = booleanPreferencesKey("hide_high_risk_notifications")
        val FLOATING_OVERLAY_ENABLED = booleanPreferencesKey("floating_overlay_enabled")
        val GALLERY_WATCHER_ENABLED = booleanPreferencesKey("gallery_watcher_enabled")
        val GALLERY_WATCHER_CONSENT_SHOWN = booleanPreferencesKey("gallery_watcher_consent_shown")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DISGUISE_PRESET = stringPreferencesKey("disguise_preset")
        val DISCREET_NOTIFICATIONS_ENABLED = booleanPreferencesKey("discreet_notifications_enabled")
        val LAST_BACKUP_AT_MS = longPreferencesKey("last_backup_at_ms")
        val EVIDENCE_COUNT_SINCE_BACKUP = intPreferencesKey("evidence_count_since_backup")
        val BACKUP_REMINDER_ENABLED = booleanPreferencesKey("backup_reminder_enabled")
        val BACKUP_REMINDER_THRESHOLD = intPreferencesKey("backup_reminder_threshold")
        val RECOVERY_PASSPHRASE_CONFIGURED = booleanPreferencesKey("recovery_passphrase_configured")
        val FALLBACK_NOTIFICATIONS_ENABLED = booleanPreferencesKey("fallback_notifications_enabled")
        val STREAK_MODE_ENABLED = booleanPreferencesKey("streak_mode_enabled")
        val CAMOUFLAGE_CONSENT_ACCEPTED = booleanPreferencesKey("camouflage_consent_accepted")
    }

    val settingsFlow: Flow<PrivacySettingsState> = context.safeHerDataStore.data.map { prefs ->
        val manualRaw = LanguagePreference.fromStorageKey(prefs[Keys.MANUAL_ENGINE_LANGUAGE])
        val safeManual = if (manualRaw == LanguagePreference.AUTO) LanguagePreference.ENGLISH else manualRaw
        PrivacySettingsState(
            protectionEnabled = prefs[Keys.PROTECTION_ENABLED] ?: false,
            screenCaptureConsentActive = prefs[Keys.SCREEN_CAPTURE_CONSENT] ?: false,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: true,
            vaultPinHash = prefs[Keys.VAULT_PIN_HASH] ?: "",
            vaultPinSalt = prefs[Keys.VAULT_PIN_SALT] ?: "",
            autoDeleteRetentionDays = prefs[Keys.RETENTION_DAYS] ?: 90,
            lastAnalysisTimestamp = prefs[Keys.LAST_ANALYSIS_TS] ?: 0L,
            strictOfflineMode = prefs[Keys.STRICT_OFFLINE_MODE] ?: true,
            consentBannerDismissed = prefs[Keys.CONSENT_BANNER_DISMISSED] ?: false,
            selectedLanguage = LanguagePreference.fromStorageKey(prefs[Keys.SELECTED_LANGUAGE]),
            autoLanguageDetection = prefs[Keys.AUTO_LANGUAGE_DETECTION] ?: true,
            manualEngineLanguage = safeManual,
            pausedUntilTimestampMs = prefs[Keys.PAUSED_UNTIL_TS] ?: 0L,
            hideHighRiskNotifications = prefs[Keys.HIDE_HIGH_RISK_NOTIFICATIONS] ?: false,
            floatingOverlayEnabled = prefs[Keys.FLOATING_OVERLAY_ENABLED] ?: false,
            galleryWatcherEnabled = prefs[Keys.GALLERY_WATCHER_ENABLED] ?: false,
            galleryWatcherConsentShown = prefs[Keys.GALLERY_WATCHER_CONSENT_SHOWN] ?: false,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            disguisePreset = prefs[Keys.DISGUISE_PRESET] ?: "DEFAULT",
            discreetNotificationsEnabled = prefs[Keys.DISCREET_NOTIFICATIONS_ENABLED] ?: false,
            lastBackupAtMs = prefs[Keys.LAST_BACKUP_AT_MS] ?: 0L,
            evidenceCountSinceBackup = prefs[Keys.EVIDENCE_COUNT_SINCE_BACKUP] ?: 0,
            backupReminderEnabled = prefs[Keys.BACKUP_REMINDER_ENABLED] ?: false,
            backupReminderThreshold = prefs[Keys.BACKUP_REMINDER_THRESHOLD] ?: 5,
            recoveryPassphraseConfigured = prefs[Keys.RECOVERY_PASSPHRASE_CONFIGURED] ?: false,
            fallbackNotificationsEnabled = prefs[Keys.FALLBACK_NOTIFICATIONS_ENABLED] ?: false,
            streakModeEnabled = prefs[Keys.STREAK_MODE_ENABLED] ?: false,
            camouflageConsentAccepted = prefs[Keys.CAMOUFLAGE_CONSENT_ACCEPTED] ?: false
        )
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        context.safeHerDataStore.edit {
            it[Keys.PROTECTION_ENABLED] = enabled
            if (enabled) {
                it[Keys.PAUSED_UNTIL_TS] = 0L
            }
        }
    }

    suspend fun pauseProtectionForOneHour(nowMs: Long = System.currentTimeMillis()) {
        context.safeHerDataStore.edit {
            it[Keys.PAUSED_UNTIL_TS] = nowMs + ONE_HOUR_MS
        }
    }

    suspend fun resumeProtectionFromPause() {
        context.safeHerDataStore.edit {
            it[Keys.PAUSED_UNTIL_TS] = 0L
        }
    }

    suspend fun setHideHighRiskNotifications(enabled: Boolean) {
        context.safeHerDataStore.edit { it[Keys.HIDE_HIGH_RISK_NOTIFICATIONS] = enabled }
    }

    suspend fun setFloatingOverlayEnabled(enabled: Boolean) {
        context.safeHerDataStore.edit { it[Keys.FLOATING_OVERLAY_ENABLED] = enabled }
    }

    suspend fun setGalleryWatcherEnabled(enabled: Boolean) {
        context.safeHerDataStore.edit {
            it[Keys.GALLERY_WATCHER_ENABLED] = enabled
            if (enabled) it[Keys.GALLERY_WATCHER_CONSENT_SHOWN] = true
        }
    }

    suspend fun setGalleryWatcherConsentShown(shown: Boolean) {
        context.safeHerDataStore.edit { it[Keys.GALLERY_WATCHER_CONSENT_SHOWN] = shown }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.safeHerDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setScreenCaptureConsent(active: Boolean) {
        context.safeHerDataStore.edit { it[Keys.SCREEN_CAPTURE_CONSENT] = active }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.safeHerDataStore.edit { it[Keys.BIOMETRIC_LOCK_ENABLED] = enabled }
    }

    suspend fun saveVaultPin(hashBase64: String, saltBase64: String) {
        context.safeHerDataStore.edit {
            it[Keys.VAULT_PIN_HASH] = hashBase64
            it[Keys.VAULT_PIN_SALT] = saltBase64
        }
    }

    suspend fun setRetentionDays(days: Int) {
        context.safeHerDataStore.edit { it[Keys.RETENTION_DAYS] = days }
    }

    suspend fun setSelectedLanguage(language: LanguagePreference) {
        context.safeHerDataStore.edit { it[Keys.SELECTED_LANGUAGE] = language.storageKey }
    }

    suspend fun setAutoLanguageDetection(enabled: Boolean) {
        context.safeHerDataStore.edit { it[Keys.AUTO_LANGUAGE_DETECTION] = enabled }
    }

    suspend fun setManualEngineLanguage(language: LanguagePreference) {
        val normalized = if (language == LanguagePreference.AUTO) LanguagePreference.ENGLISH else language
        context.safeHerDataStore.edit { it[Keys.MANUAL_ENGINE_LANGUAGE] = normalized.storageKey }
    }

    suspend fun updateLastAnalysisTimestamp(timestamp: Long = System.currentTimeMillis()) {
        context.safeHerDataStore.edit { it[Keys.LAST_ANALYSIS_TS] = timestamp }
    }

    suspend fun dismissConsentBanner() {
        context.safeHerDataStore.edit { it[Keys.CONSENT_BANNER_DISMISSED] = true }
    }

    suspend fun setDisguisePreset(presetKey: String) {
        context.safeHerDataStore.edit { it[Keys.DISGUISE_PRESET] = presetKey }
    }

    suspend fun setDiscreetNotificationsEnabled(enabled: Boolean) {
        context.safeHerDataStore.edit { it[Keys.DISCREET_NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setBackupReminderEnabled(enabled: Boolean) {
        context.safeHerDataStore.edit { it[Keys.BACKUP_REMINDER_ENABLED] = enabled }
    }

    suspend fun setBackupReminderThreshold(threshold: Int) {
        context.safeHerDataStore.edit { it[Keys.BACKUP_REMINDER_THRESHOLD] = threshold.coerceIn(1, 50) }
    }

    suspend fun setRecoveryPassphraseConfigured(configured: Boolean) {
        context.safeHerDataStore.edit { it[Keys.RECOVERY_PASSPHRASE_CONFIGURED] = configured }
    }

    suspend fun setFallbackNotificationsEnabled(enabled: Boolean) {
        context.safeHerDataStore.edit { it[Keys.FALLBACK_NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setStreakModeEnabled(enabled: Boolean) {
        context.safeHerDataStore.edit { it[Keys.STREAK_MODE_ENABLED] = enabled }
        context.getSharedPreferences(FAST_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(FAST_KEY_STREAK_MODE, enabled)
            .apply()
    }

    suspend fun setCamouflageConsentAccepted(accepted: Boolean) {
        context.safeHerDataStore.edit { it[Keys.CAMOUFLAGE_CONSENT_ACCEPTED] = accepted }
    }

    suspend fun incrementEvidenceSinceBackup() {
        context.safeHerDataStore.edit {
            val current = it[Keys.EVIDENCE_COUNT_SINCE_BACKUP] ?: 0
            it[Keys.EVIDENCE_COUNT_SINCE_BACKUP] = current + 1
        }
    }

    suspend fun markBackupCompleted(timestampMs: Long = System.currentTimeMillis()) {
        context.safeHerDataStore.edit {
            it[Keys.LAST_BACKUP_AT_MS] = timestampMs
            it[Keys.EVIDENCE_COUNT_SINCE_BACKUP] = 0
        }
    }

    /**
     * Applies only safe-to-restore settings from a verified .shbak backup.
     * Never overwrites PINs, passphrases, or hardware permission states.
     */
    suspend fun applySafeRestoredSettings(
        selectedLanguage: String,
        autoLanguageDetection: Boolean,
        manualEngineLanguage: String,
        autoDeleteRetentionDays: Int,
        hideHighRiskNotifications: Boolean,
        floatingOverlayEnabled: Boolean,
        discreetNotificationsEnabled: Boolean,
        backupReminderEnabled: Boolean,
        backupReminderThreshold: Int
    ) {
        val safeManual = LanguagePreference.fromStorageKey(manualEngineLanguage)
            .let { if (it == LanguagePreference.AUTO) LanguagePreference.ENGLISH else it }
        context.safeHerDataStore.edit {
            it[Keys.SELECTED_LANGUAGE] = LanguagePreference.fromStorageKey(selectedLanguage).storageKey
            it[Keys.AUTO_LANGUAGE_DETECTION] = autoLanguageDetection
            it[Keys.MANUAL_ENGINE_LANGUAGE] = safeManual.storageKey
            it[Keys.RETENTION_DAYS] = autoDeleteRetentionDays
            it[Keys.HIDE_HIGH_RISK_NOTIFICATIONS] = hideHighRiskNotifications
            it[Keys.FLOATING_OVERLAY_ENABLED] = floatingOverlayEnabled
            it[Keys.DISCREET_NOTIFICATIONS_ENABLED] = discreetNotificationsEnabled
            it[Keys.BACKUP_REMINDER_ENABLED] = backupReminderEnabled
            it[Keys.BACKUP_REMINDER_THRESHOLD] = backupReminderThreshold.coerceIn(1, 50)
        }
    }

    suspend fun clearAllPreferences() {
        context.safeHerDataStore.edit { it.clear() }
        context.getSharedPreferences(FAST_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    companion object {
        const val ONE_HOUR_MS = 60L * 60L * 1000L
        private const val FAST_PREFS_NAME = "safeher_camouflage_fast"
        private const val FAST_KEY_STREAK_MODE = "streak_mode_fast"

        fun isStreakModeCachedSync(context: Context): Boolean =
            runCatching {
                context.getSharedPreferences(FAST_PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(FAST_KEY_STREAK_MODE, false)
            }.getOrDefault(false)
    }
}
