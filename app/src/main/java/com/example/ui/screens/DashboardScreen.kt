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
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SecurityAlertEntity
import com.example.data.preferences.PrivacySettingsState
import com.example.ui.components.RiskLevelBadge
import com.example.ui.i18n.appStr
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.RiskMediumColor
import com.example.ui.theme.SubtleLavender

@Composable
fun DashboardScreen(
    privacySettings: PrivacySettingsState,
    alerts: List<SecurityAlertEntity>,
    onToggleProtection: (Boolean) -> Unit,
    onOpenAlert: (SecurityAlertEntity) -> Unit,
    onNavigateToAlerts: () -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
    onResumeFromPause: () -> Unit = {},
    onAcceptOwnerConsent: () -> Unit = {}
) {
    val isTemporarilyPaused = privacySettings.isTemporarilyPaused()
    val isEffectivelyActive = privacySettings.isProtectionActiveNow()
    var showOwnerConsentDialog by remember { mutableStateOf(false) }
    var ownerConsentChecked by remember { mutableStateOf(false) }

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
            // 1. SafeHer Ethiopia Status Card with one primary button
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
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_status_card")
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
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isEffectivelyActive) RiskLowSafeContainer
                                            else ElectricViolet.copy(alpha = 0.22f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isEffectivelyActive) Icons.Filled.VerifiedUser else Icons.Filled.Shield,
                                        contentDescription = appStr(R.string.safeher_ethiopia_title),
                                        tint = if (isEffectivelyActive) RiskLowSafeOnContainer else SubtleLavender,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = appStr(R.string.safeher_ethiopia_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = PureWhite,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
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

                            Button(
                                onClick = {
                                    when {
                                        isTemporarilyPaused -> onResumeFromPause()
                                        !privacySettings.protectionEnabled && !privacySettings.camouflageConsentAccepted -> {
                                            ownerConsentChecked = false
                                            showOwnerConsentDialog = true
                                        }
                                        else -> onToggleProtection(!privacySettings.protectionEnabled)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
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
                        }
                    }
                }
            }

            // 2. Open Setup Button
            item {
                OutlinedButton(
                    onClick = onNavigateToOnboarding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("dashboard_onboarding_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(appStr(R.string.onboarding_open_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // 3. Recent Alerts Header + See all
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = appStr(R.string.dashboard_recent_alerts),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onNavigateToAlerts,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_see_all_alerts_button")
                    ) {
                        Text(appStr(R.string.dashboard_see_all_alerts))
                    }
                }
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
                items(alerts.take(5), key = { it.id }) { alert ->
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

    if (showOwnerConsentDialog) {
        AlertDialog(
            onDismissRequest = { showOwnerConsentDialog = false },
            modifier = Modifier.testTag("dashboard_owner_consent_dialog"),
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
                            modifier = Modifier.testTag("dashboard_consent_checkbox")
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
                    modifier = Modifier.testTag("dashboard_consent_confirm_button")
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
