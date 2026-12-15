package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.ui.components.SafeWrapLayout
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElevatedNavyCard
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.RiskMediumColor
import com.example.ui.theme.RiskMediumContainer
import com.example.ui.theme.RiskMediumOnContainer
import com.example.ui.theme.SubtleLavender

private const val TOTAL_WIZARD_STEPS = 3

@Composable
fun OnboardingChecklistScreen(
    permissions: PermissionStatusSnapshot,
    integrations: List<AppIntegrationEntity> = emptyList(),
    onToggleAppIntegration: (packageName: String, enabled: Boolean) -> Unit = { _, _ -> },
    onRequestNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestAccessibilityAccess: () -> Unit,
    onOpenAppInfoSettings: () -> Unit = {},
    onRequestBatteryOptimizationExemption: () -> Unit = {},
    onTestProtection: () -> Unit = {},
    onOpenHelperMode: () -> Unit = {},
    onFinishOnboarding: () -> Unit,
    onBack: () -> Unit
) {
    var currentStep by rememberSaveable { mutableIntStateOf(1) }
    var skippedStepsList by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val skippedSteps = skippedStepsList.toSet()

    BackHandler {
        if (currentStep > 1) {
            currentStep -= 1
        } else {
            onBack()
        }
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(currentStep) {
        scrollState.scrollTo(0)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        if (currentStep > 1) currentStep -= 1 else onBack()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("onboarding_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = appStr(R.string.btn_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appStr(R.string.onboarding_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = appStr(R.string.onboarding_step_fmt, currentStep, TOTAL_WIZARD_STEPS),
                        style = MaterialTheme.typography.labelLarge,
                        color = SubtleLavender,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("onboarding_step_indicator")
                    )
                }
            }

            LinearProgressIndicator(
                progress = { currentStep.toFloat() / TOTAL_WIZARD_STEPS.toFloat() },
                modifier = Modifier.fillMaxWidth(),
                color = ElectricViolet
            )

            Text(
                text = appStr(R.string.onboarding_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MutedSlateLavender
            )

            when (currentStep) {
                1 -> {
                    val stepGranted = permissions.notificationListenerGranted && permissions.postNotificationsGranted
                    WizardPermissionStepCard(
                        stepNumber = 1,
                        title = appStr(R.string.agent_perm_notif_title),
                        description = appStr(R.string.agent_perm_notif_desc),
                        impactNote = appStr(R.string.onboarding_impact_step_1),
                        granted = stepGranted,
                        skipped = skippedSteps.contains(1),
                        icon = Icons.Filled.Notifications,
                        primaryLabel = if (permissions.notificationListenerGranted) {
                            appStr(R.string.agent_perm_notif_manage)
                        } else {
                            appStr(R.string.onboarding_open_settings)
                        },
                        onPrimaryClick = onRequestNotificationAccess,
                        primaryTestTag = "onboarding_grant_notif_listener",
                        secondaryLabel = if (permissions.postNotificationsGranted) {
                            appStr(R.string.agent_perm_post_allowed)
                        } else {
                            appStr(R.string.agent_perm_post_allow)
                        },
                        secondaryIcon = Icons.Filled.NotificationsActive,
                        onSecondaryClick = onRequestPostNotifications,
                        secondaryTestTag = "onboarding_grant_post_notif",
                        onSkip = {
                            if (!skippedStepsList.contains(1)) skippedStepsList = skippedStepsList + 1
                            currentStep = 2
                        }
                    )
                }

                2 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        WizardPermissionStepCard(
                            stepNumber = 2,
                            title = appStr(R.string.agent_perm_a11y_title),
                            description = appStr(R.string.onboarding_a11y_plain_desc),
                            impactNote = appStr(R.string.onboarding_impact_step_2),
                            granted = permissions.accessibilityServiceEnabled,
                            skipped = skippedSteps.contains(2),
                            icon = Icons.Filled.AccessibilityNew,
                            primaryLabel = if (permissions.accessibilityServiceEnabled) {
                                appStr(R.string.agent_perm_notif_manage)
                            } else {
                                appStr(R.string.onboarding_open_settings)
                            },
                            onPrimaryClick = onRequestAccessibilityAccess,
                            primaryTestTag = "onboarding_grant_accessibility",
                            onSkip = {
                                if (!skippedStepsList.contains(2)) skippedStepsList = skippedStepsList + 2
                                currentStep = 3
                            }
                        )

                        // Restricted settings help card for Android 13+
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = ElevatedNavyCard),
                            border = BorderStroke(1.dp, SubtleLavender.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_restricted_settings_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = SubtleLavender,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = appStr(R.string.onboarding_restricted_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SubtleLavender,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = appStr(R.string.onboarding_restricted_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OutlinedButton(
                                    onClick = onOpenAppInfoSettings,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("onboarding_open_app_info_btn")
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(appStr(R.string.onboarding_open_app_info_btn))
                                }
                            }
                        }
                    }
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_summary_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = appStr(R.string.onboarding_summary_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = appStr(R.string.onboarding_summary_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                                WizardSummaryRow(
                                    label = appStr(R.string.agent_perm_notif_title),
                                    granted = permissions.notificationListenerGranted && permissions.postNotificationsGranted,
                                    skipped = skippedSteps.contains(1)
                                )
                                WizardSummaryRow(
                                    label = appStr(R.string.agent_perm_a11y_title),
                                    granted = permissions.accessibilityServiceEnabled,
                                    skipped = skippedSteps.contains(2)
                                )
                                WizardSummaryRow(
                                    label = appStr(R.string.health_reliability_title),
                                    granted = permissions.batteryOptimizationIgnored,
                                    skipped = false
                                )

                                if (!permissions.batteryOptimizationIgnored) {
                                    OutlinedButton(
                                        onClick = onRequestBatteryOptimizationExemption,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("onboarding_battery_exemption_button")
                                    ) {
                                        Icon(Icons.Filled.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(appStr(R.string.health_battery_btn))
                                    }
                                }

                                OutlinedButton(
                                    onClick = onTestProtection,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("onboarding_test_protection_button")
                                ) {
                                    Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(appStr(R.string.test_protection_btn))
                                }

                                OutlinedButton(
                                    onClick = onOpenHelperMode,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("onboarding_helper_mode_button")
                                ) {
                                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(appStr(R.string.helper_mode_title))
                                }

                                Button(
                                    onClick = {
                                        onFinishOnboarding()
                                        onBack()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("onboarding_finish_button")
                                ) {
                                    Icon(Icons.Filled.Shield, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(appStr(R.string.onboarding_finish_btn), fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Monitored Apps card migrated from removed Agent screen
                        if (integrations.isNotEmpty()) {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_monitored_apps_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Filled.Apps, contentDescription = null, tint = SubtleLavender)
                                        Text(
                                            text = appStr(R.string.onboarding_setup_apps_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = appStr(R.string.onboarding_setup_apps_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedSlateLavender
                                    )

                                    integrations.forEachIndexed { index, app ->
                                        if (index > 0) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = app.appName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = app.category,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MutedSlateLavender
                                                        )
                                                        WizardIntegrationStatusBadge(status = app.integrationStatus)
                                                    }
                                                }
                                                Switch(
                                                    checked = app.isEnabled,
                                                    onCheckedChange = { checked ->
                                                        onToggleAppIntegration(app.packageName, checked)
                                                    },
                                                    modifier = Modifier.testTag("toggle_app_${app.packageName}")
                                                )
                                            }
                                            SafeWrapLayout(horizontalSpacing = 6.dp, verticalSpacing = 6.dp) {
                                                if (app.notifTextSupported) {
                                                    WizardRouteCapPill(appStr(R.string.route_pill_notif_text))
                                                }
                                                if (app.notifPictureSupported) {
                                                    WizardRouteCapPill(appStr(R.string.route_pill_notif_pic))
                                                }
                                                if (app.accessibilityTextSupported) {
                                                    WizardRouteCapPill(appStr(R.string.route_pill_a11y))
                                                }
                                                if (app.galleryWatcherSupported) {
                                                    WizardRouteCapPill(appStr(R.string.route_pill_gallery))
                                                }
                                                if (app.shareSheetSupported) {
                                                    WizardRouteCapPill(appStr(R.string.route_pill_share))
                                                }
                                            }
                                            if (app.knownLimitations.isNotBlank()) {
                                                Text(
                                                    text = app.knownLimitations,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MutedSlateLavender
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { if (currentStep > 1) currentStep -= 1 else onBack() },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("onboarding_prev_button")
                ) {
                    Text(appStr(R.string.onboarding_prev))
                }
                if (currentStep < TOTAL_WIZARD_STEPS) {
                    Button(
                        onClick = { currentStep += 1 },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("onboarding_next_button")
                    ) {
                        Text(appStr(R.string.onboarding_next), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardIntegrationStatusBadge(status: String) {
    val (bg, fg, label) = when (status.uppercase()) {
        "SUPPORTED" -> Triple(RiskLowSafeContainer, RiskLowSafeOnContainer, appStr(R.string.status_supported))
        "PARTIAL" -> Triple(RiskMediumContainer, RiskMediumOnContainer, appStr(R.string.status_partial))
        else -> Triple(MaterialTheme.colorScheme.surfaceVariant, SubtleLavender, appStr(R.string.status_share_only))
    }
    Surface(shape = RoundedCornerShape(8.dp), color = bg) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun WizardRouteCapPill(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SubtleLavender,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun WizardPermissionStepCard(
    stepNumber: Int,
    title: String,
    description: String,
    impactNote: String,
    granted: Boolean,
    skipped: Boolean,
    icon: ImageVector,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    primaryTestTag: String,
    secondaryLabel: String? = null,
    secondaryIcon: ImageVector? = null,
    onSecondaryClick: (() -> Unit)? = null,
    secondaryTestTag: String? = null,
    onSkip: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (granted) RiskLowSafeColor.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_step_card_$stepNumber")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) RiskLowSafeColor else SubtleLavender,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (granted) RiskLowSafeContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                            contentDescription = null,
                            tint = if (granted) RiskLowSafeOnContainer else RiskMediumColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = appStr(
                                when {
                                    granted -> R.string.settings_val_granted
                                    skipped -> R.string.onboarding_skipped
                                    else -> R.string.settings_val_not_enabled
                                }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (granted) RiskLowSafeOnContainer else SubtleLavender,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Text(
                    text = impactNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlateLavender,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                )
            }

            Button(
                onClick = onPrimaryClick,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(primaryTestTag)
            ) {
                Text(primaryLabel, fontWeight = FontWeight.Bold)
            }

            if (secondaryLabel != null && onSecondaryClick != null && secondaryTestTag != null) {
                OutlinedButton(
                    onClick = onSecondaryClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag(secondaryTestTag)
                ) {
                    if (secondaryIcon != null) {
                        Icon(secondaryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(secondaryLabel)
                }
            }

            if (!granted) {
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier
                        .align(Alignment.End)
                        .minimumInteractiveComponentSize()
                        .testTag("onboarding_skip_step_button")
                ) {
                    Text(appStr(R.string.onboarding_skip))
                }
            }
        }
    }
}

@Composable
private fun WizardSummaryRow(
    label: String,
    granted: Boolean,
    skipped: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = appStr(
                when {
                    granted -> R.string.settings_val_granted
                    skipped -> R.string.onboarding_skipped
                    else -> R.string.settings_val_not_enabled
                }
            ),
            style = MaterialTheme.typography.labelSmall,
            color = if (granted) RiskLowSafeOnContainer else MutedSlateLavender,
            fontWeight = FontWeight.SemiBold
        )
    }
}
