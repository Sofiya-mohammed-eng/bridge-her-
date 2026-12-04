package com.example.ui.screens

import com.example.security.DiagnosticLogEntry
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.agent.PermissionStatusSnapshot
import com.example.ai.LanguagePreference
import com.example.data.local.AllowListEntryEntity
import com.example.data.local.AppIntegrationEntity
import com.example.data.preferences.PrivacySettingsState
import com.example.security.AppDisguisePreset
import com.example.security.CamouflageConfig
import com.example.ui.components.SafeWrapLayout
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskHighOnContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.SubtleLavender

@Composable
fun SettingsScreen(
    privacySettings: PrivacySettingsState,
    permissions: PermissionStatusSnapshot,
    integrations: List<AppIntegrationEntity>,
    allowListEntries: List<AllowListEntryEntity> = emptyList(),
    isKeystoreActive: Boolean,
    incidentCount: Int = 0,
    stalkingCount: Int = 0,
    onToggleProtection: (Boolean) -> Unit,
    onPauseOneHour: () -> Unit = {},
    onResumeFromPause: () -> Unit = {},
    onToggleHideHighRiskNotifications: (Boolean) -> Unit = {},
    onToggleFloatingOverlay: (Boolean) -> Unit = {},
    onToggleFallbackNotifications: (Boolean) -> Unit = {},
    onToggleGalleryWatcher: (Boolean) -> Unit = {},
    onRequestMediaAccessWithConsent: () -> Unit = {},
    onRequestOverlayAccess: () -> Unit = {},
    onAddAllowListEntry: (entryType: String, identifier: String, displayLabel: String) -> Unit = { _, _, _ -> },
    onRemoveAllowListEntry: (Long) -> Unit = {},
    onToggleBiometric: (Boolean) -> Unit,
    onSelectLanguage: (LanguagePreference) -> Unit,
    onToggleAutoLanguageDetection: (Boolean) -> Unit,
    onSelectManualEngineLanguage: (LanguagePreference) -> Unit,
    onClearSuppressedRules: () -> Unit = {},
    onSetRetentionDays: (Int) -> Unit,
    onChangeVaultPin: (String) -> Unit,
    onDeleteAllLocalData: () -> Unit,
    onNavigateToAgent: () -> Unit,
    onNavigateToOnboarding: () -> Unit = {},
    onNavigateToHealth: () -> Unit = {},
    onOpenHelperMode: () -> Unit = {},
    onSelectDisguisePreset: (AppDisguisePreset) -> Unit = {},
    onToggleDiscreetNotifications: (Boolean) -> Unit = {},
    onEnableStreakModeWithConsent: () -> Unit = {},
    onDisableStreakMode: () -> Unit = {},
    onLockToStreakFront: () -> Unit = {},
    onNavigateToBackup: () -> Unit = {},
    diagnosticLogs: List<DiagnosticLogEntry> = emptyList(),
    diagnosticsLoading: Boolean = false,
    onRefreshDiagnostics: () -> Unit = {},
    onCopyDiagnosticsLogs: () -> Unit = {},
    onClearDiagnostics: () -> Unit = {}
) {
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var showDeleteFinalConfirm by remember { mutableStateOf(false) }
    var showMediaConsentDialog by remember { mutableStateOf(false) }
    var showStreakConsentDialog by remember { mutableStateOf(false) }
    var streakConsentChecked by remember { mutableStateOf(false) }
    var pendingStreakAfterPin by remember { mutableStateOf(false) }

    var allowListType by remember { mutableStateOf("CONTACT") }
    var allowListInput by remember { mutableStateOf("") }

    val retentionOptions = listOf(
        0 to appStr(R.string.settings_retention_never),
        30 to appStr(R.string.settings_retention_days, 30),
        90 to appStr(R.string.settings_retention_days, 90),
        180 to appStr(R.string.settings_retention_days, 180)
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = appStr(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = appStr(R.string.settings_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlateLavender
                )
            }

            // Protection & App Integrations Summary + 1-hour pause + Health/Onboarding
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(appStr(R.string.settings_agent_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = appStr(R.string.settings_agent_summary, integrations.count { it.isEnabled }, integrations.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Switch(
                                checked = privacySettings.protectionEnabled,
                                onCheckedChange = onToggleProtection,
                                modifier = Modifier.testTag("settings_protection_switch")
                            )
                        }

                        if (privacySettings.isTemporarilyPaused()) {
                            OutlinedButton(
                                onClick = onResumeFromPause,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_resume_pause_button")
                            ) {
                                Icon(Icons.Filled.PlayCircle, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(appStr(R.string.pause_resume_btn))
                            }
                        } else if (privacySettings.protectionEnabled) {
                            OutlinedButton(
                                onClick = onPauseOneHour,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_pause_1h_button")
                            ) {
                                Icon(Icons.Filled.PauseCircle, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(appStr(R.string.pause_1h_btn))
                            }
                        }

                        OutlinedButton(
                            onClick = onNavigateToAgent,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(appStr(R.string.settings_manage_integrations))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onNavigateToOnboarding,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_onboarding_btn")
                            ) {
                                Icon(Icons.Filled.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(appStr(R.string.onboarding_short_btn))
                            }
                            OutlinedButton(
                                onClick = onNavigateToHealth,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_health_btn")
                            ) {
                                Icon(Icons.Filled.HealthAndSafety, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(appStr(R.string.health_short_btn))
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenHelperMode,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_helper_mode_btn")
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.helper_mode_title))
                        }
                    }
                }
            }

            // Live Warning & Media Options Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(appStr(R.string.settings_live_controls_title), style = MaterialTheme.typography.titleMedium)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(appStr(R.string.settings_hide_high_notif_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = appStr(R.string.settings_hide_high_notif_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Switch(
                                checked = privacySettings.hideHighRiskNotifications,
                                onCheckedChange = onToggleHideHighRiskNotifications,
                                modifier = Modifier.testTag("settings_hide_high_notif_switch")
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(appStr(R.string.settings_floating_overlay_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = appStr(R.string.settings_floating_overlay_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Switch(
                                checked = privacySettings.floatingOverlayEnabled,
                                onCheckedChange = { wantEnable ->
                                    if (wantEnable && !permissions.overlayGranted) {
                                        onRequestOverlayAccess()
                                    }
                                    onToggleFloatingOverlay(wantEnable)
                                },
                                modifier = Modifier.testTag("settings_floating_overlay_switch")
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(appStr(R.string.settings_fallback_notif_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = appStr(R.string.settings_fallback_notif_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Switch(
                                checked = privacySettings.fallbackNotificationsEnabled,
                                onCheckedChange = onToggleFallbackNotifications,
                                modifier = Modifier.testTag("settings_fallback_notif_switch")
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(appStr(R.string.settings_gallery_watcher_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = appStr(R.string.settings_gallery_watcher_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Switch(
                                checked = privacySettings.galleryWatcherEnabled,
                                onCheckedChange = { wantEnable ->
                                    if (wantEnable && !permissions.mediaAccessGranted) {
                                        showMediaConsentDialog = true
                                    } else {
                                        onToggleGalleryWatcher(wantEnable)
                                    }
                                },
                                modifier = Modifier.testTag("settings_gallery_watcher_switch")
                            )
                        }
                    }
                }
            }

            // Allow-list (Trusted Contacts & Apps)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("settings_allowlist_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(appStr(R.string.allowlist_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = appStr(R.string.allowlist_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = allowListType == "CONTACT",
                                onClick = { allowListType = "CONTACT" },
                                label = { Text(appStr(R.string.allowlist_type_contact)) },
                                modifier = Modifier.testTag("allowlist_chip_contact")
                            )
                            FilterChip(
                                selected = allowListType == "APP",
                                onClick = { allowListType = "APP" },
                                label = { Text(appStr(R.string.allowlist_type_app)) },
                                modifier = Modifier.testTag("allowlist_chip_app")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = allowListInput,
                                onValueChange = { allowListInput = it },
                                label = {
                                    Text(
                                        if (allowListType == "CONTACT") appStr(R.string.allowlist_hint_contact)
                                        else appStr(R.string.allowlist_hint_app)
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("allowlist_input")
                            )
                            Button(
                                onClick = {
                                    val clean = allowListInput.trim()
                                    if (clean.isNotBlank()) {
                                        onAddAllowListEntry(allowListType, clean, clean)
                                        allowListInput = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier.height(52.dp).testTag("allowlist_add_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = appStr(R.string.allowlist_add_btn))
                            }
                        }

                        if (allowListEntries.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                allowListEntries.forEach { entry ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(entry.displayLabel, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                                Text("${entry.entryType} • ${entry.identifier}", style = MaterialTheme.typography.labelSmall, color = MutedSlateLavender)
                                            }
                                            IconButton(
                                                onClick = { onRemoveAllowListEntry(entry.id) },
                                                modifier = Modifier.testTag("allowlist_remove_${entry.id}")
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = appStr(R.string.btn_delete), tint = RiskHighOnContainer)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Language & Analysis Section
            item {
                val manualOptions = listOf(
                    LanguagePreference.ENGLISH,
                    LanguagePreference.AMHARIC,
                    LanguagePreference.AFAAN_OROMO
                )
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("settings_language_analysis_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Translate, contentDescription = null, tint = SubtleLavender)
                                Text(appStr(R.string.settings_lang_analysis), style = MaterialTheme.typography.titleMedium)
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = appStr(
                                        if (privacySettings.autoLanguageDetection) R.string.settings_mode_auto_badge
                                        else R.string.settings_mode_manual_badge
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(appStr(R.string.settings_preferred_lang_title), style = MaterialTheme.typography.titleSmall)
                            Text(appStr(R.string.settings_preferred_lang_desc), style = MaterialTheme.typography.bodySmall, color = MutedSlateLavender)
                            SafeWrapLayout(
                                horizontalSpacing = 8.dp,
                                verticalSpacing = 4.dp
                            ) {
                                LanguagePreference.entries.forEach { pref ->
                                    val label = if (pref == LanguagePreference.AUTO) appStr(R.string.settings_match_detected) else pref.displayName
                                    FilterChip(
                                        selected = privacySettings.selectedLanguage == pref,
                                        onClick = { onSelectLanguage(pref) },
                                        label = { Text(label) },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_lang_${pref.storageKey}")
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (privacySettings.autoLanguageDetection) Icons.Filled.AutoAwesome else Icons.Filled.Tune,
                                    contentDescription = null,
                                    tint = SubtleLavender
                                )
                                Column {
                                    Text(appStr(R.string.settings_engine_detection_title), style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (privacySettings.autoLanguageDetection) {
                                            appStr(R.string.settings_engine_auto_desc)
                                        } else {
                                            appStr(R.string.settings_engine_manual_desc, privacySettings.manualEngineLanguage.displayName)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedSlateLavender
                                    )
                                }
                            }
                            Switch(
                                checked = privacySettings.autoLanguageDetection,
                                onCheckedChange = onToggleAutoLanguageDetection,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_auto_language_switch")
                            )
                        }

                        SafeWrapLayout(
                            horizontalSpacing = 8.dp,
                            verticalSpacing = 4.dp
                        ) {
                            FilterChip(
                                selected = privacySettings.autoLanguageDetection,
                                onClick = { onToggleAutoLanguageDetection(true) },
                                label = { Text(appStr(R.string.settings_automatic)) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_mode_automatic")
                            )
                            FilterChip(
                                selected = !privacySettings.autoLanguageDetection,
                                onClick = { onToggleAutoLanguageDetection(false) },
                                label = { Text(appStr(R.string.settings_manual)) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_mode_manual")
                            )
                        }

                        AnimatedVisibility(visible = !privacySettings.autoLanguageDetection) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(appStr(R.string.settings_manual_lang_title), style = MaterialTheme.typography.labelLarge, color = SubtleLavender)
                                SafeWrapLayout(
                                    horizontalSpacing = 8.dp,
                                    verticalSpacing = 4.dp
                                ) {
                                    manualOptions.forEach { lang ->
                                        FilterChip(
                                            selected = privacySettings.manualEngineLanguage == lang,
                                            onClick = { onSelectManualEngineLanguage(lang) },
                                            label = { Text(lang.displayName) },
                                            modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_manual_lang_${lang.storageKey}")
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            val engineSummary = if (privacySettings.autoLanguageDetection) appStr(R.string.settings_automatic) else privacySettings.manualEngineLanguage.displayName
                            val explanationSummary = if (privacySettings.selectedLanguage == LanguagePreference.AUTO) appStr(R.string.settings_match_detected) else privacySettings.selectedLanguage.displayName
                            Text(
                                text = appStr(R.string.settings_engine_footer_fmt, engineSummary, explanationSummary),
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlateLavender,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = onClearSuppressedRules,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_clear_suppressed_rules_button")
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.settings_clear_rules_btn))
                        }
                    }
                }
            }

            // Feature C: Disguise Mode & Quick Privacy Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("settings_disguise_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = SubtleLavender)
                            Text(appStr(R.string.disguise_section_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = appStr(R.string.disguise_section_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                        SafeWrapLayout(
                            horizontalSpacing = 8.dp,
                            verticalSpacing = 4.dp
                        ) {
                            AppDisguisePreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = com.example.security.AppDisguisePreset.fromStorageKey(privacySettings.disguisePreset) == preset,
                                    onClick = { onSelectDisguisePreset(preset) },
                                    label = { Text(appStr(preset.labelRes)) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("disguise_preset_${preset.storageKey}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(appStr(R.string.streak_mode_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = appStr(R.string.streak_mode_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Switch(
                                checked = privacySettings.streakModeEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        if (!privacySettings.hasVaultPinConfigured) {
                                            pendingStreakAfterPin = true
                                            showPinDialog = true
                                        } else {
                                            streakConsentChecked = false
                                            showStreakConsentDialog = true
                                        }
                                    } else {
                                        onDisableStreakMode()
                                    }
                                },
                                modifier = Modifier.testTag("settings_streak_mode_switch")
                            )
                        }

                        if (!privacySettings.hasVaultPinConfigured) {
                            Text(
                                text = appStr(R.string.streak_requires_pin_msg),
                                style = MaterialTheme.typography.labelSmall,
                                color = SubtleLavender
                            )
                        }

                        if (privacySettings.streakModeEnabled) {
                            OutlinedButton(
                                onClick = onLockToStreakFront,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_lock_to_streak_button")
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(appStr(R.string.streak_lock_to_front_btn))
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(appStr(R.string.discreet_notif_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = appStr(R.string.discreet_notif_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Switch(
                                checked = privacySettings.discreetNotificationsEnabled,
                                onCheckedChange = onToggleDiscreetNotifications,
                                modifier = Modifier.testTag("settings_discreet_notif_switch")
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = appStr(R.string.disguise_honest_disclosure),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSlateLavender
                                )
                                Text(
                                    text = appStr(R.string.streak_honest_disclosure),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SubtleLavender
                                )
                            }
                        }
                    }
                }
            }

            // Part 2: Coded Notification Legend Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("settings_code_legend_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.NotificationsNone, contentDescription = null, tint = SubtleLavender)
                            Text(appStr(R.string.code_legend_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = appStr(R.string.code_legend_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                        Text(
                            text = appStr(
                                R.string.code_legend_channel_fmt,
                                appStr(CamouflageConfig.REMINDER_CHANNEL_NAME_RES)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = SubtleLavender
                        )
                        CamouflageConfig.CodedAlertType.entries.forEach { entry ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = appStr(entry.codedTitleRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = appStr(entry.codedBodyRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedSlateLavender
                                    )
                                    Text(
                                        text = appStr(entry.secretMeaningRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SubtleLavender
                                    )
                                }
                            }
                        }
                        Text(
                            text = appStr(R.string.code_legend_entrance_tip),
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlateLavender
                        )
                    }
                }
            }

            // Feature B: Encrypted Local Backup & Recovery Entry Card
            item {
                val lastBackupStr = if (privacySettings.lastBackupAtMs <= 0L) {
                    appStr(R.string.backup_never_label)
                } else {
                    java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                        .format(java.util.Date(privacySettings.lastBackupAtMs))
                }
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("settings_backup_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, tint = SubtleLavender)
                            Text(appStr(R.string.backup_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = appStr(R.string.backup_last_date_fmt, lastBackupStr),
                            style = MaterialTheme.typography.bodySmall,
                            color = SubtleLavender
                        )
                        Text(
                            text = appStr(R.string.backup_new_items_fmt, privacySettings.evidenceCountSinceBackup),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                        Button(
                            onClick = onNavigateToBackup,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_open_backup_button")
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.settings_open_backup_btn))
                        }
                    }
                }
            }

            // Permission & Encryption Status Audit Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(appStr(R.string.settings_audit_title), style = MaterialTheme.typography.titleMedium, color = SubtleLavender)
                        StatusAuditRow(
                            appStr(R.string.settings_audit_notif),
                            appStr(if (permissions.notificationListenerGranted) R.string.settings_val_granted else R.string.settings_val_not_enabled)
                        )
                        StatusAuditRow(
                            appStr(R.string.settings_audit_a11y),
                            appStr(if (permissions.accessibilityServiceEnabled) R.string.settings_val_enabled_scoped else R.string.settings_val_disabled)
                        )
                        StatusAuditRow(
                            appStr(R.string.settings_audit_media),
                            appStr(if (permissions.mediaAccessGranted) R.string.settings_val_granted else R.string.settings_val_disabled)
                        )
                        StatusAuditRow(
                            appStr(R.string.settings_audit_screen),
                            appStr(if (permissions.screenCaptureConsentActive) R.string.settings_val_session_consented else R.string.settings_val_per_use)
                        )
                        StatusAuditRow(
                            appStr(R.string.settings_audit_net),
                            appStr(R.string.settings_val_none_offline),
                            positive = true
                        )
                        StatusAuditRow(
                            appStr(R.string.settings_audit_vault),
                            if (isKeystoreActive) "AES-256-GCM (Keystore)" else "AES-256-GCM",
                            positive = true
                        )
                        StatusAuditRow(
                            appStr(R.string.settings_audit_backup),
                            appStr(R.string.settings_val_backup_disabled),
                            positive = true
                        )
                    }
                }
            }

            // Vault Biometric & PIN Settings
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = SubtleLavender)
                                Column {
                                    Text(appStr(R.string.settings_biometric_title), style = MaterialTheme.typography.titleSmall)
                                    Text(appStr(R.string.settings_biometric_desc), style = MaterialTheme.typography.bodySmall, color = MutedSlateLavender)
                                }
                            }
                            Switch(
                                checked = privacySettings.biometricLockEnabled,
                                onCheckedChange = onToggleBiometric,
                                modifier = Modifier.testTag("settings_biometric_switch")
                            )
                        }

                        OutlinedButton(
                            onClick = { showPinDialog = true },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_change_pin_button")
                        ) {
                            Icon(Icons.Filled.Pin, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(if (privacySettings.hasVaultPinConfigured) R.string.settings_change_pin else R.string.settings_set_pin))
                        }
                    }
                }
            }

            // Auto-Deletion Retention Preferences
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(appStr(R.string.settings_retention_title), style = MaterialTheme.typography.titleMedium)
                        Text(appStr(R.string.settings_retention_desc), style = MaterialTheme.typography.bodySmall, color = MutedSlateLavender)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(retentionOptions) { (days, label) ->
                                FilterChip(
                                    selected = privacySettings.autoDeleteRetentionDays == days,
                                    onClick = { onSetRetentionDays(days) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("retention_chip_$days")
                                )
                            }
                        }
                    }
                }
            }

            // Privacy Policy & Documentation
            item {
                OutlinedButton(
                    onClick = { showPrivacyPolicyDialog = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("settings_privacy_policy_button")
                ) {
                    Icon(Icons.Filled.Policy, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(appStr(R.string.settings_privacy_policy_btn))
                }
            }

            // Local Error Diagnostics
            item {
                val diagContext = LocalContext.current
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = appStr(R.string.settings_diagnostics_title),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onRefreshDiagnostics,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("diagnostics_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = appStr(R.string.settings_diagnostics_refresh),
                                    tint = SubtleLavender
                                )
                            }
                        }
                        Text(appStr(R.string.settings_diagnostics_desc), style = MaterialTheme.typography.bodySmall, color = MutedSlateLavender)

                        if (diagnosticsLoading && diagnosticLogs.isEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ElectricViolet
                                )
                                Text(
                                    text = appStr(R.string.settings_diagnostics_loading),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SubtleLavender
                                )
                            }
                        } else if (diagnosticLogs.isEmpty()) {
                            Text(appStr(R.string.settings_diagnostics_empty), style = MaterialTheme.typography.bodySmall, color = SubtleLavender)
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                diagnosticLogs.forEach { entry ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.background
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = "${entry.timestampIso} • ${entry.screenName} • ${entry.exceptionType}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SubtleLavender,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = entry.shortStack,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MutedSlateLavender
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val combined = diagnosticLogs.joinToString("\n\n") {
                                            "${it.timestampIso} [${it.screenName}] ${it.exceptionType}: ${it.shortStack}"
                                        }
                                        runCatching {
                                            val clipboard = diagContext.getSystemService(android.content.ClipboardManager::class.java)
                                            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("SafeHer Diagnostics", combined))
                                        }
                                        onCopyDiagnosticsLogs()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("diagnostics_copy_button")
                                ) {
                                    Text(appStr(R.string.settings_diagnostics_copy))
                                }
                                OutlinedButton(
                                    onClick = onClearDiagnostics,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("diagnostics_clear_button"),
                                    border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.6f))
                                ) {
                                    Text(appStr(R.string.settings_diagnostics_clear), color = RiskHighOnContainer)
                                }
                            }
                        }
                    }
                }
            }

            // Prominent DELETE ALL LOCAL DATA
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)),
                    border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(appStr(R.string.settings_wipe_title), style = MaterialTheme.typography.titleMedium, color = RiskHighOnContainer)
                        Text(appStr(R.string.settings_wipe_desc, incidentCount, stalkingCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        Button(
                            onClick = { showDeleteAllConfirm = true },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("delete_all_local_data_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = RiskHighColor)
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.settings_wipe_btn), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showMediaConsentDialog) {
        AlertDialog(
            onDismissRequest = { showMediaConsentDialog = false },
            title = { Text(appStr(R.string.media_consent_dialog_title)) },
            text = { Text(appStr(R.string.media_consent_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showMediaConsentDialog = false
                        onRequestMediaAccessWithConsent()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                ) {
                    Text(appStr(R.string.btn_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMediaConsentDialog = false }) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        val minErr = appStr(R.string.vault_pin_min_error)
        val mismatchErr = appStr(R.string.vault_pin_mismatch_error)

        AlertDialog(
            onDismissRequest = {
                pendingStreakAfterPin = false
                showPinDialog = false
            },
            title = { Text(appStr(R.string.settings_change_pin)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) newPin = it },
                        label = { Text(appStr(R.string.vault_new_pin_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) confirmPin = it },
                        label = { Text(appStr(R.string.vault_confirm_pin_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    if (error != null) {
                        Text(error!!, color = RiskHighOnContainer, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        newPin.length < 4 -> error = minErr
                        newPin != confirmPin -> error = mismatchErr
                        else -> {
                            onChangeVaultPin(newPin)
                            showPinDialog = false
                            if (pendingStreakAfterPin) {
                                pendingStreakAfterPin = false
                                streakConsentChecked = false
                                showStreakConsentDialog = true
                            }
                        }
                    }
                }) {
                    Text(appStr(R.string.btn_save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingStreakAfterPin = false
                    showPinDialog = false
                }) { Text(appStr(R.string.btn_cancel)) }
            }
        )
    }

    if (showStreakConsentDialog) {
        AlertDialog(
            onDismissRequest = { showStreakConsentDialog = false },
            modifier = Modifier.testTag("camouflage_consent_dialog"),
            title = { Text(appStr(R.string.consent_owner_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = appStr(R.string.consent_owner_dialog_body),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = streakConsentChecked,
                            onCheckedChange = { streakConsentChecked = it },
                            modifier = Modifier.testTag("camouflage_consent_checkbox")
                        )
                        Text(
                            text = appStr(R.string.consent_owner_checkbox_label),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStreakConsentDialog = false
                        onEnableStreakModeWithConsent()
                    },
                    enabled = streakConsentChecked,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier.testTag("camouflage_consent_confirm_button")
                ) {
                    Text(appStr(R.string.consent_owner_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showStreakConsentDialog = false }) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }

    if (showPrivacyPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyPolicyDialog = false },
            icon = { Icon(Icons.Filled.WifiOff, contentDescription = null, tint = SubtleLavender) },
            title = { Text(appStr(R.string.settings_policy_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(appStr(R.string.settings_policy_1), style = MaterialTheme.typography.bodySmall)
                    Text(appStr(R.string.settings_policy_2), style = MaterialTheme.typography.bodySmall)
                    Text(appStr(R.string.settings_policy_3), style = MaterialTheme.typography.bodySmall)
                    Text(appStr(R.string.settings_policy_4), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = { showPrivacyPolicyDialog = false }) {
                    Text(appStr(R.string.btn_understood))
                }
            }
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text(appStr(R.string.settings_wipe_confirm_title)) },
            text = { Text(appStr(R.string.settings_wipe_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAllConfirm = false
                        showDeleteFinalConfirm = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskHighColor)
                ) {
                    Text(appStr(R.string.btn_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) { Text(appStr(R.string.btn_cancel)) }
            }
        )
    }

    if (showDeleteFinalConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteFinalConfirm = false },
            title = { Text(appStr(R.string.settings_wipe_final_title)) },
            text = { Text(appStr(R.string.settings_wipe_final_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteFinalConfirm = false
                        onDeleteAllLocalData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskHighColor),
                    modifier = Modifier.testTag("confirm_delete_all_local_data_button")
                ) {
                    Text(appStr(R.string.settings_erase_everything))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteFinalConfirm = false }) { Text(appStr(R.string.btn_cancel)) }
            }
        )
    }
}

@Composable
private fun StatusAuditRow(label: String, value: String, positive: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MutedSlateLavender
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = if (positive) RiskLowSafeOnContainer else SubtleLavender,
            fontWeight = FontWeight.SemiBold
        )
    }
}
