package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.agent.BlockActionPlan
import com.example.ai.LanguagePreference
import com.example.data.local.SecurityAlertEntity
import com.example.media.ScanMediaType
import com.example.ui.i18n.appStr
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskHighContainer
import com.example.ui.theme.RiskHighOnContainer
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.RiskMediumColor
import com.example.ui.theme.RiskMediumContainer
import com.example.ui.theme.RiskMediumOnContainer
import com.example.ui.theme.SubtleLavender

@Composable
fun WrapRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 0.dp,
    verticalSpacing: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    SafeWrapLayout(
        modifier = modifier,
        horizontalSpacing = horizontalSpacing,
        verticalSpacing = verticalSpacing,
        content = content
    )
}

@Composable
fun SafeHerTopLanguageBar(
    selectedLanguage: LanguagePreference,
    onSelectLanguage: (LanguagePreference) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabOrder = listOf(
        LanguagePreference.ENGLISH to appStr(R.string.lang_tab_en),
        LanguagePreference.AMHARIC to appStr(R.string.lang_tab_am),
        LanguagePreference.AFAAN_OROMO to appStr(R.string.lang_tab_om),
        LanguagePreference.AUTO to appStr(R.string.lang_tab_auto)
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = DeepNavySurface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(ElectricViolet.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "SafeHer",
                            tint = SubtleLavender,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Translate,
                        contentDescription = "Language tabs",
                        tint = MutedSlateLavender,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabOrder.forEach { (pref, shortLabel) ->
                        val selected = selectedLanguage == pref
                        Surface(
                            onClick = { onSelectLanguage(pref) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) ElectricViolet else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) ElectricViolet else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("top_lang_tab_${pref.storageKey}")
                        ) {
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) PureWhite else SubtleLavender,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
fun RiskLevelBadge(riskLevel: String, modifier: Modifier = Modifier) {
    val (bg, fg) = when (riskLevel.uppercase()) {
        "CRITICAL" -> Color(0xFF7F1D1D) to Color(0xFFFEE2E2)
        "HIGH" -> RiskHighContainer to RiskHighOnContainer
        "MEDIUM" -> RiskMediumContainer to RiskMediumOnContainer
        else -> RiskLowSafeContainer to RiskLowSafeOnContainer
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Text(
            text = riskLevel.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun IntegrationStatusBadge(status: String, modifier: Modifier = Modifier) {
    val (bg, fg, label) = when (status.uppercase()) {
        "SUPPORTED" -> Triple(RiskLowSafeContainer, RiskLowSafeOnContainer, appStr(R.string.status_supported))
        "PARTIAL" -> Triple(RiskMediumContainer, RiskMediumOnContainer, appStr(R.string.status_partial))
        else -> Triple(MaterialTheme.colorScheme.secondaryContainer, SubtleLavender, appStr(R.string.status_share_only))
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ProtectiveWarningDialog(
    alert: SecurityAlertEntity,
    attachedMediaUri: Uri?,
    selectedLanguage: LanguagePreference = LanguagePreference.AUTO,
    onReport: (userNotes: String) -> Unit,
    onBlock: () -> Unit,
    onSaveEvidence: (userNotes: String) -> Unit = onReport,
    onDocumentIncident: () -> Unit = {},
    onIgnore: () -> Unit,
    onProceed: () -> Unit,
    onMarkFalsePositive: () -> Unit,
    onDismiss: () -> Unit
) {
    var userNotes by remember { mutableStateOf("") }
    var previewUnblurred by remember { mutableStateOf(false) }
    var shieldIgnored by remember { mutableStateOf(false) }

    val parsedScanType = remember(alert.contentType) {
        runCatching { ScanMediaType.valueOf(alert.contentType.uppercase()) }
            .getOrDefault(ScanMediaType.TEXT)
    }
    val shieldState = remember(alert, previewUnblurred, shieldIgnored, selectedLanguage) {
        PrivacyShieldEvaluator.evaluate(
            mediaType = parsedScanType,
            alertRiskLevel = PrivacyShieldEvaluator.parseRiskLevel(alert.riskLevel),
            alertCategoryLabel = alert.threatCategory,
            alertDetectedLanguage = alert.detectedLanguage,
            languagePreference = selectedLanguage,
            isExplicitlyShown = previewUnblurred,
            isIgnored = shieldIgnored
        )
    }

    val isMediaContent = alert.contentType.uppercase() in setOf("VIDEO", "IMAGE", "SCREENSHOT")
    val isGallerySource = alert.sourceAppName.contains("Gallery", ignoreCase = true)
    val senderText = alert.senderLabel.ifBlank { appStr(R.string.notif_unknown_sender) }
    val attachmentTypeLabel = when (alert.contentType.uppercase()) {
        "VIDEO" -> appStr(R.string.notif_type_video)
        "IMAGE", "SCREENSHOT" -> appStr(R.string.notif_type_image)
        "AUDIO" -> appStr(R.string.notif_type_audio)
        else -> appStr(R.string.notif_type_text)
    }

    val headerTitle = if (isMediaContent) {
        appStr(R.string.shield_potentially_harmful_category, alert.threatCategory)
    } else {
        alert.threatCategory
    }

    val reportLabel = appStr(R.string.warning_report)
    val captureEvidenceLabel = appStr(R.string.warning_capture_evidence)
    val blockLabel = appStr(R.string.warning_block_sender)
    val ignoreLabel = appStr(R.string.warning_ignore)
    val harmlessLabel = appStr(R.string.warning_not_harmful)
    val dismissLabel = appStr(R.string.warning_dismiss)

    val cardBg = Color(0xFF0A0C10)
    val tileBg = Color(0xFF0E1117)
    val tileBorder = Color(0xFF282C37)
    val riskAccent = when (alert.riskLevel.uppercase()) {
        "CRITICAL" -> Color(0xFFDC2626)
        "HIGH" -> Color(0xFFEF4444)
        "MEDIUM" -> RiskMediumColor
        else -> RiskLowSafeColor
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = RoundedCornerShape(22.dp),
            color = cardBg,
            border = BorderStroke(1.2.dp, Color(0xFF2A2E39)),
            tonalElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (alert.id < 0L) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ElectricViolet.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sample_preview_banner")
                    ) {
                        Text(
                            text = appStr(R.string.sample_preview_banner),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SubtleLavender,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(34.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GppMaybe,
                            contentDescription = "SafeHer Warning Shield",
                            tint = riskAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$senderText · $attachmentTypeLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9EA4B0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${alert.sourceAppName} • ${appStr(R.string.alerts_confidence_format, (alert.confidenceScore * 100).toInt())} • ${alert.detectedLanguage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SubtleLavender.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    RiskLevelBadge(riskLevel = alert.riskLevel)
                }

                // Privacy Shield Overlay with CPU pre-blurred preview + Gaussian blur until Show Anyway / Ignore
                PrivacyShieldOverlay(
                    shieldState = shieldState,
                    languagePreference = selectedLanguage,
                    onShowClick = { previewUnblurred = true },
                    onIgnoreClick = {
                        shieldIgnored = true
                        previewUnblurred = true
                    },
                    onRehideClick = {
                        previewUnblurred = false
                        shieldIgnored = false
                    },
                    testTagPrefix = "dialog_privacy_shield"
                ) {
                    LocalMediaThumbnailPreview(
                        uri = attachedMediaUri,
                        mediaType = parsedScanType,
                        fallbackText = alert.contentPreview,
                        isShielded = shieldState.isShieldActive
                    )
                }

                // Explanation & Detected Signals (always visible so user can decide BEFORE reading raw text/media)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tileBg,
                    border = BorderStroke(1.dp, tileBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = alert.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE2E6EE)
                        )
                        val signals = alert.warningSignalsSerialized.split("||").filter { it.isNotBlank() }
                        if (signals.isNotEmpty()) {
                            SafeWrapLayout(
                                horizontalSpacing = 6.dp,
                                verticalSpacing = 6.dp
                            ) {
                                signals.forEach { sig ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = sig,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SubtleLavender,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (isMediaContent && isGallerySource) {
                            Text(
                                text = appStr(R.string.warning_hide_in_gallery_tip),
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskMediumOnContainer
                            )
                        }
                        if (alert.isUncertain) {
                            Text(
                                text = appStr(R.string.warning_uncertain_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskMediumOnContainer
                            )
                        }
                        Text(
                            text = appStr(R.string.ai_indicator_disclaimer),
                            style = MaterialTheme.typography.labelSmall,
                            color = SubtleLavender
                        )
                    }
                }

                if (previewUnblurred) {
                    OutlinedTextField(
                        value = userNotes,
                        onValueChange = { userNotes = it },
                        label = { Text(appStr(R.string.warning_notes_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("warning_notes_input"),
                        maxLines = 2
                    )
                }

                // 2x2 Outlined Dark Action Grid: REPORT | CAPTURE EVIDENCE / BLOCK | IGNORE
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WarningActionTile(
                            icon = Icons.Outlined.Flag,
                            label = reportLabel,
                            containerColor = ElectricViolet.copy(alpha = 0.2f),
                            borderColor = ElectricViolet.copy(alpha = 0.7f),
                            onClick = { onReport(userNotes) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("warning_report_button")
                        )
                        WarningActionTile(
                            icon = Icons.Outlined.Inventory2,
                            label = captureEvidenceLabel,
                            containerColor = tileBg,
                            borderColor = tileBorder,
                            onClick = { onSaveEvidence(userNotes) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("warning_save_evidence_button")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WarningActionTile(
                            icon = Icons.Outlined.Block,
                            label = blockLabel,
                            containerColor = tileBg,
                            borderColor = tileBorder,
                            onClick = onBlock,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("warning_block_button")
                        )
                        WarningActionTile(
                            icon = Icons.Outlined.VisibilityOff,
                            label = ignoreLabel,
                            containerColor = tileBg,
                            borderColor = tileBorder,
                            onClick = onIgnore,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("warning_ignore_button")
                        )
                    }
                }

                androidx.compose.material3.OutlinedButton(
                    onClick = onDocumentIncident,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("warning_document_incident_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = appStr(R.string.action_document_incident),
                        color = SubtleLavender,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            if (!previewUnblurred) {
                                previewUnblurred = true
                            } else {
                                onProceed()
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("warning_proceed_button")
                    ) {
                        Text(
                            text = if (!previewUnblurred) appStr(R.string.shield_show_anyway) else appStr(R.string.warning_proceed_safely),
                            color = Color(0xFFB3B8C4)
                        )
                    }
                    TextButton(
                        onClick = onMarkFalsePositive,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("warning_false_positive_button")
                    ) {
                        Icon(
                            Icons.Filled.Flag,
                            contentDescription = null,
                            tint = MutedSlateLavender,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(harmlessLabel, color = MutedSlateLavender)
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("warning_dismiss_button")
                    ) {
                        Text(dismissLabel, color = SubtleLavender)
                    }
                }
            }
        }
    }
}

@Composable
private fun WarningActionTile(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 72.dp),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color(0xFFD2D6DF),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = PureWhite,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BlockGuideDialog(
    packageName: String,
    blockPlan: BlockActionPlan? = null,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val appName = blockPlan?.appDisplayName ?: when (packageName) {
        "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
        "org.telegram.messenger" -> "Telegram"
        "com.instagram.android" -> "Instagram"
        "com.zhiliaoapp.musically" -> "TikTok"
        "com.facebook.orca" -> "Facebook Messenger"
        "com.google.android.apps.messaging", "com.samsung.android.messaging" -> "SMS Messaging"
        else -> "Messaging App"
    }

    val isSms = blockPlan?.isSmsOrCarrier == true ||
        packageName == "com.google.android.apps.messaging" ||
        packageName == "com.samsung.android.messaging"

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Security, contentDescription = null, tint = ElectricViolet) },
        title = {
            Text(
                if (isSms) appStr(R.string.block_sms_title)
                else appStr(R.string.block_dialog_title, appName)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = blockPlan?.honestExplanation ?: if (isSms) {
                        appStr(R.string.block_sms_body)
                    } else {
                        appStr(R.string.block_dialog_body)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = blockPlan?.stepByStepInstructions ?: if (isSms) {
                        appStr(R.string.block_sms_steps)
                    } else {
                        appStr(R.string.block_dialog_steps, appName)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlateLavender
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenApp,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
            ) {
                Text(
                    if (isSms) appStr(R.string.block_sms_open_settings)
                    else appStr(R.string.block_dialog_open_app, appName)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(appStr(R.string.btn_done))
            }
        }
    )
}
