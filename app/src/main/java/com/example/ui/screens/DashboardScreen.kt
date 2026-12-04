package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.agent.PermissionStatusSnapshot
import com.example.data.local.AppIntegrationEntity
import com.example.data.local.SecurityAlertEntity
import com.example.data.preferences.PrivacySettingsState
import com.example.ui.components.RiskLevelBadge
import com.example.ui.i18n.appStr
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElevatedNavyCard
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.RiskMediumColor
import com.example.ui.theme.SubtleLavender
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    privacySettings: PrivacySettingsState,
    alerts: List<SecurityAlertEntity>,
    evidenceCount: Int,
    integrations: List<AppIntegrationEntity>,
    permissions: PermissionStatusSnapshot,
    onToggleProtection: (Boolean) -> Unit,
    onOpenAlert: (SecurityAlertEntity) -> Unit,
    onNavigateToAgent: () -> Unit,
    onNavigateToVault: () -> Unit,
    onNavigateToSafetyHub: () -> Unit = {},
    onNavigateToHealth: () -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
    onPauseOneHour: () -> Unit = {},
    onResumeFromPause: () -> Unit = {}
) {
    val activeIntegrationsCount = integrations.count { it.isEnabled }
    val detectedThreatCount = alerts.count { it.userFeedbackStatus != "FALSE_POSITIVE" }
    val isTemporarilyPaused = privacySettings.isTemporarilyPaused()
    val isEffectivelyActive = privacySettings.isProtectionActiveNow()
    val lastAnalysisLabel = if (privacySettings.lastAnalysisTimestamp > 0L) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
            .format(Date(privacySettings.lastAnalysisTimestamp))
    } else {
        appStr(R.string.dashboard_metric_last_analysis_ready)
    }

    val buttonColor by animateColorAsState(
        targetValue = when {
            isEffectivelyActive -> RiskLowSafeColor
            isTemporarilyPaused -> RiskMediumColor
            else -> ElectricViolet
        },
        animationSpec = spring(),
        label = "protectionButtonColor"
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Protection Card
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = DeepNavySurface),
                    border = BorderStroke(
                        1.dp,
                        when {
                            isEffectivelyActive -> RiskLowSafeColor.copy(alpha = 0.5f)
                            isTemporarilyPaused -> RiskMediumColor.copy(alpha = 0.6f)
                            else -> ElectricViolet.copy(alpha = 0.45f)
                        }
                    )
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_shield_hero),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .alpha(0.32f)
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            MidnightNavy.copy(alpha = 0.45f),
                                            MidnightNavy.copy(alpha = 0.92f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isEffectivelyActive) RiskLowSafeContainer
                                            else ElectricViolet.copy(alpha = 0.22f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isEffectivelyActive) Icons.Filled.VerifiedUser else Icons.Filled.Shield,
                                        contentDescription = appStr(R.string.app_name),
                                        tint = if (isEffectivelyActive) RiskLowSafeOnContainer else SubtleLavender,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = appStr(R.string.app_name),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = PureWhite,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = Color.White.copy(alpha = 0.10f),
                                            border = BorderStroke(1.dp, SubtleLavender.copy(alpha = 0.28f)),
                                            modifier = Modifier.testTag("badge_offline_pill")
                                        ) {
                                            Text(
                                                text = appStr(R.string.badge_offline),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SubtleLavender,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = when {
                                            isTemporarilyPaused -> appStr(R.string.pause_1h_active_banner)
                                            isEffectivelyActive -> appStr(R.string.dashboard_agent_active)
                                            else -> appStr(R.string.dashboard_agent_paused)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isEffectivelyActive) RiskLowSafeOnContainer else SubtleLavender,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Text(
                                text = appStr(R.string.dashboard_hero_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = PureWhite.copy(alpha = 0.86f)
                            )

                            Button(
                                onClick = {
                                    if (isTemporarilyPaused) onResumeFromPause()
                                    else onToggleProtection(!privacySettings.protectionEnabled)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("enable_protection_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = buttonColor)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isTemporarilyPaused -> Icons.Filled.PlayCircle
                                        isEffectivelyActive -> Icons.Filled.VerifiedUser
                                        else -> Icons.Filled.Shield
                                    },
                                    contentDescription = null,
                                    tint = if (isEffectivelyActive) MidnightNavy else PureWhite
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        isTemporarilyPaused -> appStr(R.string.pause_resume_btn)
                                        isEffectivelyActive -> appStr(R.string.protection_active_tap_pause)
                                        else -> appStr(R.string.enable_protection)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isEffectivelyActive) MidnightNavy else PureWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isEffectivelyActive) {
                                OutlinedButton(
                                    onClick = onPauseOneHour,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("dashboard_pause_1h_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, SubtleLavender.copy(alpha = 0.45f))
                                ) {
                                    Icon(Icons.Filled.PauseCircle, contentDescription = null, tint = SubtleLavender, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(appStr(R.string.pause_1h_btn), color = PureWhite)
                                }
                            }
                        }
                    }
                }
            }

            // Local-Only Privacy Trust Strip
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ElevatedNavyCard,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EnhancedEncryption,
                            contentDescription = "Local Encryption",
                            tint = SubtleLavender,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = appStr(R.string.dashboard_trust_strip),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                    }
                }
            }

            // Safety Hub Entry Card on Home
            item {
                Card(
                    onClick = onNavigateToSafetyHub,
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = DeepNavySurface),
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_safety_hub_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = appStr(R.string.safety_hub_title),
                            tint = ElectricViolet,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = appStr(R.string.safety_hub_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PureWhite
                            )
                            Text(
                                text = appStr(R.string.safety_hub_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = SubtleLavender
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = SubtleLavender
                        )
                    }
                }
            }

            // 2x2 Metrics Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardMetricCard(
                            title = appStr(R.string.dashboard_metric_threats),
                            value = detectedThreatCount.toString(),
                            subtitle = appStr(R.string.dashboard_metric_threats_sub),
                            icon = Icons.Filled.Warning,
                            accent = if (detectedThreatCount > 0) RiskHighColor else SubtleLavender,
                            modifier = Modifier.weight(1f)
                        )
                        DashboardMetricCard(
                            title = appStr(R.string.dashboard_metric_reports),
                            value = evidenceCount.toString(),
                            subtitle = appStr(R.string.dashboard_metric_reports_sub),
                            icon = Icons.Filled.Lock,
                            accent = ElectricViolet,
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onNavigateToVault)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardMetricCard(
                            title = appStr(R.string.dashboard_metric_integrations),
                            value = "$activeIntegrationsCount / ${integrations.size.coerceAtLeast(7)}",
                            subtitle = if (permissions.notificationListenerGranted) {
                                appStr(R.string.dashboard_metric_listener_ready)
                            } else {
                                appStr(R.string.dashboard_metric_setup_needed)
                            },
                            icon = Icons.Filled.Apps,
                            accent = if (permissions.notificationListenerGranted) RiskLowSafeColor else SubtleLavender,
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onNavigateToAgent)
                        )
                        DashboardMetricCard(
                            title = appStr(R.string.dashboard_metric_last_analysis),
                            value = lastAnalysisLabel,
                            subtitle = appStr(R.string.dashboard_metric_on_device_engine),
                            icon = Icons.Filled.History,
                            accent = SubtleLavender,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Quick Action Row: Protection Health & Integrations (Scan Content removed from Home per nav cleanup)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onNavigateToHealth,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_health_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(appStr(R.string.health_short_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onNavigateToAgent,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_permissions_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(appStr(R.string.dashboard_btn_integrations), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    OutlinedButton(
                        onClick = onNavigateToOnboarding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dashboard_onboarding_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(appStr(R.string.onboarding_open_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Recent Security Alerts Section
            item {
                Text(
                    text = appStr(R.string.dashboard_recent_alerts),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (alerts.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = SubtleLavender,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = appStr(R.string.dashboard_no_alerts_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = appStr(R.string.dashboard_no_alerts_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender
                            )
                        }
                    }
                }
            } else {
                items(alerts.take(6), key = { it.id }) { alert ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAlert(alert) }
                            .testTag("dashboard_alert_card_${alert.id}"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RiskLevelBadge(riskLevel = alert.riskLevel)
                                    Text(
                                        text = alert.threatCategory,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${alert.sourceAppName} • ${alert.senderLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SubtleLavender
                                )
                                val maskedPreview = if (alert.userFeedbackStatus == "PENDING") {
                                    appStr(R.string.preview_hidden_tap)
                                } else {
                                    alert.contentPreview
                                }
                                Text(
                                    text = maskedPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = MutedSlateLavender
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardMetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MutedSlateLavender
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = SubtleLavender
            )
        }
    }
}
