package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.agent.PermissionStatusSnapshot
import com.example.data.local.ProtectionHealthEventEntity
import com.example.data.preferences.PrivacySettingsState
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskMediumColor
import com.example.ui.theme.SubtleLavender
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProtectionHealthScreen(
    privacySettings: PrivacySettingsState,
    permissions: PermissionStatusSnapshot,
    healthEvents: List<ProtectionHealthEventEntity>,
    onRequestNotificationAccess: () -> Unit,
    onRequestAccessibilityAccess: () -> Unit,
    onRebindListener: () -> Unit,
    onRequestBatteryOptimizationExemption: () -> Unit,
    onResumeFromPause: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val eventByRoute = healthEvents.associateBy { it.routeKey }
    val routes = listOf(
        Triple("notification", appStr(R.string.health_route_notif), permissions.notificationListenerGranted),
        Triple("accessibility", appStr(R.string.health_route_a11y), permissions.accessibilityServiceEnabled),
        Triple("gallery_watcher", appStr(R.string.health_route_gallery), permissions.mediaAccessGranted && privacySettings.galleryWatcherEnabled),
        Triple("share_sheet", appStr(R.string.health_route_share), true),
        Triple("screen_check", appStr(R.string.health_route_screen), permissions.screenCaptureConsentActive)
    )

    val hasRevokedOrStopped = privacySettings.protectionEnabled && (
        !permissions.notificationListenerGranted ||
            !permissions.postNotificationsGranted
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("health_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = appStr(R.string.btn_back))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appStr(R.string.health_title),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = appStr(R.string.health_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                    }
                }
            }

            if (privacySettings.isTemporarilyPaused()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, RiskMediumColor)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(appStr(R.string.pause_1h_active_banner), style = MaterialTheme.typography.titleSmall)
                            Button(
                                onClick = onResumeFromPause,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text(appStr(R.string.pause_resume_btn))
                            }
                        }
                    }
                }
            }

            if (hasRevokedOrStopped) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)),
                        border = BorderStroke(1.dp, RiskHighColor),
                        modifier = Modifier.testTag("health_warning_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = RiskHighColor)
                                Text(
                                    text = appStr(R.string.health_warning_revoked_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = appStr(R.string.health_warning_revoked_body),
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(
                                onClick = onOpenOnboarding,
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text(appStr(R.string.onboarding_open_btn))
                            }
                        }
                    }
                }
            }

            // Route heartbeats & status cards
            items(routes) { (routeKey, routeTitle, enabledOnOs) ->
                val evt = eventByRoute[routeKey]
                val lastSeen = if (evt != null && evt.lastEventAt > 0L) {
                    SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(evt.lastEventAt))
                } else {
                    appStr(R.string.health_never_seen)
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (enabledOnOs) RiskLowSafeColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.testTag("health_route_card_$routeKey")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (enabledOnOs) Icons.Filled.CheckCircle else Icons.Filled.HealthAndSafety,
                                    contentDescription = null,
                                    tint = if (enabledOnOs) RiskLowSafeColor else SubtleLavender
                                )
                                Text(routeTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = if (enabledOnOs) appStr(R.string.health_status_ready) else appStr(R.string.health_status_inactive),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (enabledOnOs) RiskLowSafeColor else MutedSlateLavender,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = appStr(R.string.health_last_event, lastSeen),
                            style = MaterialTheme.typography.bodySmall,
                            color = SubtleLavender
                        )
                        if (!evt?.lastDetail.isNullOrBlank()) {
                            Text(
                                text = evt!!.lastDetail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlateLavender
                            )
                        }
                        if (routeKey == "notification" && !permissions.notificationListenerGranted) {
                            OutlinedButton(
                                onClick = onRequestNotificationAccess,
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text(appStr(R.string.agent_perm_notif_grant))
                            }
                        } else if (routeKey == "accessibility" && !permissions.accessibilityServiceEnabled) {
                            OutlinedButton(
                                onClick = onRequestAccessibilityAccess,
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text(appStr(R.string.agent_perm_a11y_enable))
                            }
                        }
                    }
                }
            }

            // Service reliability & battery optimization card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (permissions.batteryOptimizationIgnored) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryAlert,
                                contentDescription = null,
                                tint = if (permissions.batteryOptimizationIgnored) RiskLowSafeColor else RiskMediumColor
                            )
                            Text(
                                text = appStr(R.string.health_reliability_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = appStr(
                                if (permissions.batteryOptimizationIgnored) R.string.health_battery_ok
                                else R.string.health_battery_needed
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                        Button(
                            onClick = onRequestBatteryOptimizationExemption,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("health_battery_exemption_button")
                        ) {
                            Text(appStr(R.string.health_battery_btn))
                        }
                        OutlinedButton(
                            onClick = onRebindListener,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("health_rebind_listener_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.health_rebind_btn))
                        }
                    }
                }
            }
        }
    }
}
