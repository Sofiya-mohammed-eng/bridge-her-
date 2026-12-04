package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.agent.PermissionStatusSnapshot
import com.example.data.local.AppIntegrationEntity
import com.example.data.preferences.PrivacySettingsState
import com.example.media.MediaAnalysisResult
import com.example.ui.components.IntegrationStatusBadge
import com.example.ui.components.SafeWrapLayout
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.RiskMediumColor
import com.example.ui.theme.SubtleLavender

@Composable
fun ProtectionAgentScreen(
    privacySettings: PrivacySettingsState,
    permissions: PermissionStatusSnapshot,
    integrations: List<AppIntegrationEntity>,
    latestScreenCheckResult: MediaAnalysisResult?,
    onToggleProtection: (Boolean) -> Unit,
    onToggleAppIntegration: (String, Boolean) -> Unit,
    onRequestNotificationAccess: () -> Unit,
    onRequestAccessibilityAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestMediaAccessWithConsent: () -> Unit = {},
    onRequestOverlayAccess: () -> Unit = {},
    onRequestOneShotScreenCheck: () -> Unit,
    onNavigateToSafetyHub: () -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
    onNavigateToHealth: () -> Unit = {},
    onTestProtection: () -> Unit = {},
    onOpenHelperMode: () -> Unit = {},
    onAcceptOwnerConsent: () -> Unit = {}
) {
    var showMediaConsentDialog by remember { mutableStateOf(false) }
    var showOwnerConsentDialog by remember { mutableStateOf(false) }
    var ownerConsentChecked by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = appStr(R.string.agent_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = appStr(R.string.agent_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlateLavender
                )
            }

            // Master Protection Switch Card + Quick Setup / Health links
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = appStr(R.string.agent_master_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (privacySettings.isProtectionActiveNow()) {
                                        appStr(R.string.agent_master_on)
                                    } else {
                                        appStr(R.string.agent_master_off)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = privacySettings.protectionEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && !privacySettings.camouflageConsentAccepted) {
                                        ownerConsentChecked = false
                                        showOwnerConsentDialog = true
                                    } else {
                                        onToggleProtection(enabled)
                                    }
                                },
                                modifier = Modifier.testTag("agent_master_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onNavigateToOnboarding,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("agent_open_onboarding_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(appStr(R.string.onboarding_short_btn))
                            }
                            OutlinedButton(
                                onClick = onNavigateToHealth,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("agent_open_health_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.HealthAndSafety, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(appStr(R.string.health_short_btn))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onTestProtection,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("agent_test_protection_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(appStr(R.string.test_protection_btn))
                            }
                            OutlinedButton(
                                onClick = onOpenHelperMode,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("agent_helper_mode_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(appStr(R.string.helper_mode_title))
                            }
                        }
                    }
                }
            }

            // Safety Hub Section inside Agent Tab
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("agent_safety_hub_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = appStr(R.string.safety_hub_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = SubtleLavender,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = appStr(R.string.safety_hub_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                        Button(
                            onClick = onNavigateToSafetyHub,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("agent_open_safety_hub_button")
                        ) {
                            Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.safety_hub_open_btn))
                        }
                    }
                }
            }

            // Android Permissions Section
            item {
                Text(
                    text = appStr(R.string.agent_permissions_header),
                    style = MaterialTheme.typography.titleMedium,
                    color = SubtleLavender
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PermissionIntegrationCard(
                        title = appStr(R.string.agent_perm_notif_title),
                        description = appStr(R.string.agent_perm_notif_desc),
                        granted = permissions.notificationListenerGranted,
                        actionLabel = if (permissions.notificationListenerGranted) {
                            appStr(R.string.agent_perm_notif_manage)
                        } else {
                            appStr(R.string.agent_perm_notif_grant)
                        },
                        icon = Icons.Filled.Notifications,
                        testTag = "grant_notification_access_button",
                        onClick = onRequestNotificationAccess
                    )
                    PermissionIntegrationCard(
                        title = appStr(R.string.agent_perm_a11y_title),
                        description = appStr(R.string.agent_perm_a11y_desc),
                        granted = permissions.accessibilityServiceEnabled,
                        actionLabel = if (permissions.accessibilityServiceEnabled) {
                            appStr(R.string.agent_perm_notif_manage)
                        } else {
                            appStr(R.string.agent_perm_a11y_enable)
                        },
                        icon = Icons.Filled.AccessibilityNew,
                        testTag = "grant_accessibility_button",
                        onClick = onRequestAccessibilityAccess
                    )
                    PermissionIntegrationCard(
                        title = appStr(R.string.agent_perm_post_title),
                        description = appStr(R.string.agent_perm_post_desc),
                        granted = permissions.postNotificationsGranted,
                        actionLabel = if (permissions.postNotificationsGranted) {
                            appStr(R.string.agent_perm_post_allowed)
                        } else {
                            appStr(R.string.agent_perm_post_allow)
                        },
                        icon = Icons.Filled.NotificationsActive,
                        testTag = "grant_post_notifications_button",
                        onClick = onRequestPostNotifications
                    )
                    PermissionIntegrationCard(
                        title = appStr(R.string.onboarding_media_title),
                        description = appStr(R.string.onboarding_media_desc),
                        granted = permissions.mediaAccessGranted,
                        actionLabel = if (permissions.mediaAccessGranted) {
                            appStr(R.string.settings_val_granted)
                        } else {
                            appStr(R.string.onboarding_media_grant)
                        },
                        icon = Icons.Filled.PermMedia,
                        testTag = "grant_media_watcher_button",
                        onClick = { showMediaConsentDialog = true }
                    )
                    PermissionIntegrationCard(
                        title = appStr(R.string.onboarding_overlay_title),
                        description = appStr(R.string.onboarding_overlay_desc),
                        granted = permissions.overlayGranted,
                        actionLabel = if (permissions.overlayGranted) {
                            appStr(R.string.agent_perm_notif_manage)
                        } else {
                            appStr(R.string.onboarding_overlay_grant)
                        },
                        icon = Icons.Filled.Layers,
                        testTag = "grant_overlay_button",
                        onClick = onRequestOverlayAccess
                    )
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Filled.ScreenshotMonitor, contentDescription = null, tint = SubtleLavender)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = appStr(R.string.agent_perm_screen_title),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = appStr(R.string.agent_perm_screen_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedSlateLavender
                                    )
                                }
                            }
                            if (latestScreenCheckResult != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = appStr(
                                            R.string.agent_last_screen_check,
                                            latestScreenCheckResult.threatCategory.displayName,
                                            latestScreenCheckResult.riskLevel.displayName
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SubtleLavender,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            Button(
                                onClick = onRequestOneShotScreenCheck,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("run_screen_check_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                            ) {
                                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(appStr(R.string.agent_run_screen_check))
                            }
                        }
                    }
                }
            }

            // Supported Applications Compatibility Matrix (per-app, per-route)
            item {
                Text(
                    text = appStr(R.string.agent_compat_header),
                    style = MaterialTheme.typography.titleMedium,
                    color = SubtleLavender,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            items(integrations, key = { it.packageName }) { app ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    IntegrationStatusBadge(status = app.integrationStatus)
                                }
                                Text(
                                    text = app.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Switch(
                                checked = app.isEnabled,
                                onCheckedChange = { onToggleAppIntegration(app.packageName, it) },
                                modifier = Modifier.testTag("toggle_app_${app.packageName}")
                            )
                        }

                        // Per-route capability pills
                        SafeWrapLayout(
                            horizontalSpacing = 6.dp,
                            verticalSpacing = 6.dp
                        ) {
                            RouteCapPill(appStr(R.string.route_pill_notif_text), app.notifTextSupported)
                            RouteCapPill(appStr(R.string.route_pill_notif_pic), app.notifPictureSupported)
                            RouteCapPill(appStr(R.string.route_pill_a11y), app.accessibilityTextSupported)
                            RouteCapPill(appStr(R.string.route_pill_gallery), app.galleryWatcherSupported)
                            RouteCapPill(appStr(R.string.route_pill_share), app.shareSheetSupported)
                        }

                        Text(
                            text = appStr(R.string.agent_supported_content, app.supportedContentTypes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                        )
                        Text(
                            text = appStr(R.string.agent_permissions_req, app.requiredPermissions),
                            style = MaterialTheme.typography.bodySmall,
                            color = SubtleLavender
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = appStr(R.string.agent_known_limits, app.knownLimitations),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender,
                                modifier = Modifier.padding(10.dp)
                            )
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

    if (showOwnerConsentDialog) {
        AlertDialog(
            onDismissRequest = { showOwnerConsentDialog = false },
            modifier = Modifier.testTag("agent_owner_consent_dialog"),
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
                            checked = ownerConsentChecked,
                            onCheckedChange = { ownerConsentChecked = it },
                            modifier = Modifier.testTag("agent_owner_consent_checkbox")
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
                        showOwnerConsentDialog = false
                        onAcceptOwnerConsent()
                        onToggleProtection(true)
                    },
                    enabled = ownerConsentChecked,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier.testTag("agent_owner_consent_confirm_button")
                ) {
                    Text(appStr(R.string.consent_owner_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showOwnerConsentDialog = false }) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }
}

@Composable
private fun RouteCapPill(label: String, supported: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (supported) RiskLowSafeContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = if (supported) "✓ $label" else "— $label",
            style = MaterialTheme.typography.labelSmall,
            color = if (supported) RiskLowSafeOnContainer else MutedSlateLavender,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun PermissionIntegrationCard(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (granted) RiskLowSafeColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) RiskLowSafeColor else SubtleLavender
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )
                }
                Icon(
                    imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = if (granted) "Granted" else "Not granted",
                    tint = if (granted) RiskLowSafeColor else RiskMediumColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(testTag),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}
