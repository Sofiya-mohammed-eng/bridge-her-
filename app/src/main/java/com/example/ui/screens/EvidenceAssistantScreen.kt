package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import com.example.R
import com.example.safetyhub.AttachmentKind
import com.example.safetyhub.CaptureMethod
import com.example.safetyhub.CapturedFieldValue
import com.example.safetyhub.IncidentCategory
import com.example.safetyhub.IncidentDraftInput
import com.example.safetyhub.IncidentPlatform
import com.example.safetyhub.IncidentPrefillDraft
import com.example.safetyhub.IncidentRecordView
import com.example.safetyhub.IncidentTimelineGroup
import com.example.safetyhub.PendingAttachmentDraft
import com.example.safetyhub.PlatformEvidenceGuide
import com.example.safetyhub.SuspectIdentityDraftInput
import com.example.safetyhub.TimelinePatternSummary
import com.example.safetyhub.currentLocalDateString
import com.example.safetyhub.currentLocalTimeString
import com.example.security.Sha256Integrity
import com.example.security.VaultKeyManager
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElevatedNavyCard
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskHighOnContainer
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.RiskMediumColor
import com.example.ui.theme.RiskMediumContainer
import com.example.ui.theme.RiskMediumOnContainer
import com.example.ui.components.SafeWrapLayout
import com.example.ui.theme.SubtleLavender
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator

@Composable
fun EvidenceAssistantScreen(
    incidents: List<IncidentRecordView>,
    isFormOpen: Boolean,
    editingIncident: IncidentRecordView?,
    prefillDraft: IncidentPrefillDraft?,
    screenshotBlockReason: String?,
    pendingPdfExport: Boolean,
    showPostSaveSupportDialog: Boolean,
    onOpenNewForm: () -> Unit,
    onOpenEditForm: (IncidentRecordView) -> Unit,
    onCloseForm: () -> Unit,
    onSaveIncident: (IncidentDraftInput) -> Unit,
    onDeleteIncident: (Long) -> Unit,
    onScreenScreenshot: (Uri, (ByteArray, String) -> Unit) -> Unit,
    onDismissScreenshotBlocked: () -> Unit,
    onRequestPdfExport: () -> Unit,
    onCancelPdfExport: () -> Unit,
    onConfirmPdfUri: (Uri) -> Unit,
    onDismissPostSaveSupport: () -> Unit,
    onNavigateToFindHelp: () -> Unit,
    onNavigateToSafetyCenter: () -> Unit,
    onQuickExit: () -> Unit = {},
    onBack: () -> Unit,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    failedDecryptCount: Int = 0,
    onRetry: () -> Unit = {},
    timelineGroups: List<IncidentTimelineGroup> = remember(incidents) { PlatformEvidenceGuide.groupAndEvaluate(incidents) },
    timelinePatternSummary: TimelinePatternSummary = remember(timelineGroups) { PlatformEvidenceGuide.evaluateOverallPattern(timelineGroups) },
    selectedTab: Int = 0,
    onSelectTab: (Int) -> Unit = {},
    onScreenMultipleImages: (List<Uri>, (List<PendingAttachmentDraft>) -> Unit) -> Unit = { _, _ -> },
    onScreenVideo: (Uri, (PendingAttachmentDraft) -> Unit) -> Unit = { _, _ -> },
    onInspectChatExport: (Uri, (PendingAttachmentDraft) -> Unit) -> Unit = { _, _ -> },
    onShowMessage: (String) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    var pendingDeleteIncident by remember { mutableStateOf<IncidentRecordView?>(null) }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            onConfirmPdfUri(uri)
        } else {
            onCancelPdfExport()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("evidence_assistant_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = appStr(R.string.btn_back)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appStr(R.string.evidence_assistant_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = appStr(R.string.evidence_assistant_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )
                }
                OutlinedButton(
                    onClick = onQuickExit,
                    border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("evidence_quick_exit_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                        contentDescription = null,
                        tint = RiskHighOnContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(appStr(R.string.quick_exit_btn), color = RiskHighOnContainer)
                }
            }

            TabRow(
                selectedTabIndex = selectedTab.coerceIn(0, 1),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = SubtleLavender
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    text = { Text(appStr(R.string.evidence_tab_incidents)) },
                    modifier = Modifier.testTag("evidence_tab_incidents")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    text = { Text(appStr(R.string.evidence_tab_timeline)) },
                    modifier = Modifier.testTag("evidence_tab_timeline")
                )
            }

            if (selectedTab == 1) {
                EvidenceTimelineListContent(
                    timelineGroups = timelineGroups,
                    patternSummary = timelinePatternSummary,
                    onOpenNewForm = onOpenNewForm,
                    onOpenEditForm = onOpenEditForm,
                    modifier = Modifier.weight(1f)
                )
            } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ElevatedNavyCard,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EnhancedEncryption,
                                contentDescription = null,
                                tint = RiskLowSafeColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = appStr(R.string.evidence_assistant_privacy_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = SubtleLavender
                            )
                        }
                        Text(
                            text = appStr(R.string.suspect_sha256_honesty_disclaimer),
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlateLavender
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenNewForm,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("evidence_new_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(appStr(R.string.evidence_new_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (incidents.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onRequestPdfExport,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("evidence_export_pdf_button")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(appStr(R.string.evidence_export_pdf_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            if (failedDecryptCount > 0 && incidents.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = RiskMediumContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.testTag("evidence_partial_warning_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = RiskMediumOnContainer)
                                Text(
                                    text = appStr(R.string.evidence_partial_decrypt_warning_fmt, failedDecryptCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RiskMediumOnContainer
                                )
                            }
                            OutlinedButton(
                                onClick = onRetry,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("evidence_partial_retry_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(appStr(R.string.btn_retry))
                            }
                        }
                    }
                }
            }

            if (isLoading && incidents.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.testTag("evidence_loading_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = ElectricViolet)
                            Text(
                                text = appStr(R.string.state_loading_data),
                                style = MaterialTheme.typography.titleSmall,
                                color = SubtleLavender
                            )
                        }
                    }
                }
            } else if (!errorMessage.isNullOrBlank() && incidents.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)),
                        border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.65f)),
                        modifier = Modifier.testTag("evidence_error_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = RiskHighOnContainer)
                                Text(
                                    text = appStr(R.string.evidence_load_error_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RiskHighOnContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = appStr(R.string.error_keystore_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlateLavender
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onRetry,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("evidence_retry_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(appStr(R.string.btn_retry))
                                }
                                OutlinedButton(
                                    onClick = onBack,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("evidence_error_back_button")
                                ) {
                                    Text(appStr(R.string.btn_back))
                                }
                            }
                        }
                    }
                }
            } else if (incidents.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = SubtleLavender,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = appStr(R.string.evidence_empty_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = appStr(R.string.evidence_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender
                            )
                        }
                    }
                }
            } else {
                items(incidents, key = { it.id }) { inc ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("incident_card_${inc.id}"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = inc.incidentCode,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SubtleLavender,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${inc.incidentDate} ${inc.incidentTime}".trim(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSlateLavender
                                )
                            }

                            Text(
                                text = "${appStr(inc.category.labelRes)} • ${appStr(inc.platform.labelRes)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )

                            if (inc.details.suspectUsername.isNotBlank()) {
                                Text(
                                    text = "${appStr(R.string.evidence_field_username)}: ${inc.details.suspectUsername}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SubtleLavender
                                )
                            }
                            if (inc.details.description.isNotBlank()) {
                                Text(
                                    text = inc.details.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (inc.details.preservedOriginalMessage.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.background
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = appStr(R.string.evidence_field_original_msg),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SubtleLavender
                                        )
                                        Text(
                                            text = inc.details.preservedOriginalMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            val suspect = inc.suspectIdentity
                            if (suspect != null && (suspect.payload.hasAnyData() || suspect.hasProfileScreenshot)) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ElevatedNavyCard,
                                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.35f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Badge,
                                                contentDescription = null,
                                                tint = SubtleLavender,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = appStr(R.string.suspect_card_title),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SubtleLavender,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        val p = suspect.payload
                                        if (p.stableNumericIdOrProfileId.isNonBlank()) {
                                            Text(
                                                text = "ID: ${p.stableNumericIdOrProfileId.value} [${p.stableNumericIdOrProfileId.howCaptured}]",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        if (p.phoneNumberIntl.isNonBlank()) {
                                            Text(
                                                text = "${appStr(R.string.evidence_field_phone)}: ${p.phoneNumberIntl.value}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        if (p.currentUsername.isNonBlank()) {
                                            Text(
                                                text = "${appStr(R.string.suspect_current_handle)}: ${p.currentUsername.value}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        if (p.handleHistory.isNotEmpty()) {
                                            p.handleHistory.forEach { hc ->
                                                Text(
                                                    text = appStr(R.string.suspect_handle_history_row, hc.oldHandle, hc.newHandle, hc.changedAtIso),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MutedSlateLavender
                                                )
                                            }
                                        }
                                        if (!suspect.screenshotSha256Hex.isNullOrBlank()) {
                                            Text(
                                                text = appStr(R.string.suspect_profile_sha_fmt, suspect.screenshotSha256Hex.take(18)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RiskLowSafeOnContainer
                                            )
                                        }
                                    }
                                }
                            }

                            val strength = PlatformEvidenceGuide.assessStrength(inc)
                            SafeWrapLayout(
                                horizontalSpacing = 8.dp,
                                verticalSpacing = 6.dp
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when (strength.level) {
                                        com.example.safetyhub.EvidenceStrengthLevel.STRONG -> RiskLowSafeContainer
                                        com.example.safetyhub.EvidenceStrengthLevel.MEDIUM -> RiskMediumContainer
                                        com.example.safetyhub.EvidenceStrengthLevel.WEAK -> com.example.ui.theme.RiskHighContainer
                                    }
                                ) {
                                    Text(
                                        text = appStr(R.string.evidence_strength_title, appStr(strength.level.labelRes)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (strength.level) {
                                            com.example.safetyhub.EvidenceStrengthLevel.STRONG -> RiskLowSafeOnContainer
                                            com.example.safetyhub.EvidenceStrengthLevel.MEDIUM -> RiskMediumOnContainer
                                            com.example.safetyhub.EvidenceStrengthLevel.WEAK -> RiskHighOnContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (inc.occurrenceCount > 1) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = "${appStr(R.string.evidence_field_occurrence_count)}: ${inc.occurrenceCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SubtleLavender,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (inc.attachments.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = RiskLowSafeContainer
                                    ) {
                                        Text(
                                            text = appStr(R.string.evidence_attachment_count_fmt, inc.attachments.size),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskLowSafeOnContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (inc.hasNonIntimateScreenshot) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = RiskLowSafeContainer
                                    ) {
                                        Text(
                                            text = if (!inc.screenshotSha256Hex.isNullOrBlank()) {
                                                "${appStr(R.string.evidence_screenshot_attached)} (${inc.screenshotSha256Hex.take(12)}...)"
                                            } else {
                                                appStr(R.string.evidence_screenshot_attached)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskLowSafeOnContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (inc.repeatedIncident) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = appStr(R.string.evidence_field_repeated),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SubtleLavender,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { onOpenEditForm(inc) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("incident_edit_${inc.id}")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(appStr(R.string.btn_edit))
                                }
                                TextButton(
                                    onClick = { pendingDeleteIncident = inc },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("incident_delete_${inc.id}")
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = RiskHighOnContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(appStr(R.string.btn_delete), color = RiskHighOnContainer)
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
    }

    if (isFormOpen) {
        IncidentFormDialog(
            editingIncident = editingIncident,
            prefillDraft = prefillDraft,
            onSave = onSaveIncident,
            onDismiss = onCloseForm,
            onScreenScreenshot = onScreenScreenshot,
            onScreenMultipleImages = onScreenMultipleImages,
            onScreenVideo = onScreenVideo,
            onInspectChatExport = onInspectChatExport,
            onShowMessage = onShowMessage
        )
    }

    if (pendingDeleteIncident != null) {
        val target = pendingDeleteIncident!!
        AlertDialog(
            onDismissRequest = { pendingDeleteIncident = null },
            title = { Text(appStr(R.string.evidence_delete_confirm_title)) },
            text = { Text(appStr(R.string.evidence_delete_confirm_body, target.incidentCode)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteIncident = null
                        onDeleteIncident(target.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskHighColor)
                ) {
                    Text(appStr(R.string.btn_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteIncident = null }) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }

    if (!screenshotBlockReason.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = onDismissScreenshotBlocked,
            title = { Text(appStr(R.string.evidence_screenshot_blocked_title)) },
            text = { Text(screenshotBlockReason) },
            confirmButton = {
                Button(onClick = onDismissScreenshotBlocked) {
                    Text(appStr(R.string.btn_understood))
                }
            }
        )
    }

    if (pendingPdfExport) {
        AlertDialog(
            onDismissRequest = onCancelPdfExport,
            icon = { Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = ElectricViolet) },
            title = { Text(appStr(R.string.evidence_pdf_confirm_title)) },
            text = { Text(appStr(R.string.evidence_pdf_confirm_body, incidents.size)) },
            confirmButton = {
                Button(
                    onClick = {
                        pdfExportLauncher.launch("SafeHer_Incidents_${currentLocalDateString()}.pdf")
                    },
                    modifier = Modifier.testTag("confirm_pdf_export_button")
                ) {
                    Text(appStr(R.string.vault_choose_save_location))
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelPdfExport) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }

    if (showPostSaveSupportDialog) {
        AlertDialog(
            onDismissRequest = onDismissPostSaveSupport,
            title = { Text(appStr(R.string.evidence_follow_up_title)) },
            text = { Text(appStr(R.string.evidence_follow_up_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissPostSaveSupport()
                        onNavigateToFindHelp()
                    }
                ) {
                    Text(appStr(R.string.hub_card_find_help_title))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            onDismissPostSaveSupport()
                            onNavigateToSafetyCenter()
                        }
                    ) {
                        Text(appStr(R.string.hub_card_safety_center_title))
                    }
                    TextButton(onClick = onDismissPostSaveSupport) {
                        Text(appStr(R.string.btn_done))
                    }
                }
            }
        )
    }
}

@Composable
private fun IncidentFormDialog(
    editingIncident: IncidentRecordView?,
    prefillDraft: IncidentPrefillDraft?,
    onSave: (IncidentDraftInput) -> Unit,
    onDismiss: () -> Unit,
    onScreenScreenshot: (Uri, (ByteArray, String) -> Unit) -> Unit,
    onScreenMultipleImages: (List<Uri>, (List<PendingAttachmentDraft>) -> Unit) -> Unit,
    onScreenVideo: (Uri, (PendingAttachmentDraft) -> Unit) -> Unit,
    onInspectChatExport: (Uri, (PendingAttachmentDraft) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit
) {
    var category by remember(editingIncident, prefillDraft) {
        mutableStateOf(
            editingIncident?.category ?: prefillDraft?.category ?: IncidentCategory.ONLINE_HARASSMENT
        )
    }
    var platform by remember(editingIncident, prefillDraft) {
        mutableStateOf(
            editingIncident?.platform ?: prefillDraft?.platform ?: IncidentPlatform.OTHER
        )
    }
    var dateText by remember(editingIncident, prefillDraft) {
        mutableStateOf(
            editingIncident?.incidentDate ?: prefillDraft?.incidentDate ?: currentLocalDateString()
        )
    }
    var timeText by remember(editingIncident, prefillDraft) {
        mutableStateOf(
            editingIncident?.incidentTime ?: prefillDraft?.incidentTime ?: currentLocalTimeString()
        )
    }
    var suspectUsername by remember(editingIncident, prefillDraft) {
        mutableStateOf(
            editingIncident?.details?.suspectUsername ?: prefillDraft?.suspectUsername.orEmpty()
        )
    }
    var profileUrl by remember(editingIncident, prefillDraft) {
        mutableStateOf(editingIncident?.details?.profileUrl.orEmpty())
    }
    var phone by remember(editingIncident, prefillDraft) {
        mutableStateOf(editingIncident?.details?.phone.orEmpty())
    }
    var description by remember(editingIncident, prefillDraft) {
        mutableStateOf(
            editingIncident?.details?.description ?: prefillDraft?.description.orEmpty()
        )
    }
    var evidenceNotes by remember(editingIncident, prefillDraft) {
        mutableStateOf(
            editingIncident?.details?.evidenceNotes ?: prefillDraft?.evidenceNotes.orEmpty()
        )
    }
    var relevantUrls by remember(editingIncident, prefillDraft) {
        mutableStateOf(editingIncident?.details?.relevantUrls.orEmpty())
    }
    var repeatedIncident by remember(editingIncident, prefillDraft) {
        mutableStateOf(
            editingIncident?.repeatedIncident ?: prefillDraft?.repeatedIncident ?: false
        )
    }
    var reportedToPlatform by remember(editingIncident, prefillDraft) {
        mutableStateOf(editingIncident?.reportedToPlatform ?: false)
    }
    var externalReportRef by remember(editingIncident, prefillDraft) {
        mutableStateOf(editingIncident?.details?.externalReportReference.orEmpty())
    }
    val preservedOriginalMessage = editingIncident?.details?.preservedOriginalMessage
        ?: prefillDraft?.preservedOriginalMessage.orEmpty()
    val aiRiskLevel = editingIncident?.details?.aiRiskLevel
        ?: prefillDraft?.aiRiskLevel.orEmpty()
    val aiSignals = editingIncident?.details?.aiSignals
        ?: prefillDraft?.aiSignals.orEmpty()

    var occurrenceCount by remember(editingIncident, prefillDraft) {
        mutableStateOf(
            (editingIncident?.occurrenceCount ?: prefillDraft?.occurrenceCount ?: 1).coerceAtLeast(1)
        )
    }
    val captureTimestampMs = remember(editingIncident, prefillDraft) {
        editingIncident?.captureTimestampMs?.takeIf { it > 0L }
            ?: prefillDraft?.captureTimestampMs?.takeIf { it > 0L }
            ?: System.currentTimeMillis()
    }
    val captureTimeLabel = remember(captureTimestampMs) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(captureTimestampMs))
    }

    var approvedScreenshotBytes by remember(editingIncident) { mutableStateOf<ByteArray?>(null) }
    var approvedScreenshotMime by remember(editingIncident) { mutableStateOf<String?>(null) }
    var removeExistingScreenshot by remember(editingIncident) { mutableStateOf(false) }
    var pendingMultiAttachments by remember(editingIncident, prefillDraft) {
        mutableStateOf<List<PendingAttachmentDraft>>(emptyList())
    }
    var removedAttachmentIds by remember(editingIncident, prefillDraft) {
        mutableStateOf<Set<Long>>(emptySet())
    }
    var dateError by remember { mutableStateOf(false) }

    val isNciiRestricted = (category == IncidentCategory.NON_CONSENSUAL_SHARING)

    // Suspect Identity Card state
    var suspectSectionExpanded by remember(editingIncident, prefillDraft) { mutableStateOf(true) }
    var suspectDraft by remember(editingIncident, prefillDraft) {
        mutableStateOf(
            editingIncident?.suspectIdentity?.let(SuspectIdentityDraftInput::fromView)
                ?: prefillDraft?.suspectIdentityDraft
                ?: SuspectIdentityDraftInput(
                    platform = platform,
                    currentUsername = if (suspectUsername.isNotBlank()) {
                        CapturedFieldValue(suspectUsername, CaptureMethod.TYPED.storageKey, VaultKeyManager.utcIsoNow())
                    } else {
                        CapturedFieldValue()
                    }
                )
        )
    }
    var showHandleChangeDialog by remember { mutableStateOf(false) }

    val hasScreenshotAfterEdit = !isNciiRestricted && ((approvedScreenshotBytes != null) ||
        (editingIncident?.hasNonIntimateScreenshot == true && !removeExistingScreenshot))
    val incidentScreenshotShaPreview = remember(approvedScreenshotBytes, editingIncident, removeExistingScreenshot, isNciiRestricted) {
        if (isNciiRestricted) null
        else when {
            approvedScreenshotBytes != null -> Sha256Integrity.digestHex(approvedScreenshotBytes!!)
            editingIncident?.hasNonIntimateScreenshot == true && !removeExistingScreenshot -> editingIncident.screenshotSha256Hex
            else -> null
        }
    }

    val hasProfileScreenshotAfterEdit = !isNciiRestricted && ((suspectDraft.approvedProfileScreenshotBytes != null) ||
        (editingIncident?.suspectIdentity?.hasProfileScreenshot == true && !suspectDraft.removeExistingProfileScreenshot))
    val profileScreenshotShaPreview = remember(suspectDraft, editingIncident, isNciiRestricted) {
        if (isNciiRestricted) null
        else when {
            suspectDraft.approvedProfileScreenshotBytes != null ->
                Sha256Integrity.digestHex(suspectDraft.approvedProfileScreenshotBytes!!)
            editingIncident?.suspectIdentity?.hasProfileScreenshot == true && !suspectDraft.removeExistingProfileScreenshot ->
                editingIncident.suspectIdentity.screenshotSha256Hex
            else -> null
        }
    }

    val suspectScreenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && !isNciiRestricted) {
            onScreenScreenshot(uri) { bytes, mime ->
                suspectDraft = suspectDraft.copy(
                    approvedProfileScreenshotBytes = bytes,
                    approvedProfileScreenshotMime = mime,
                    removeExistingProfileScreenshot = false
                )
            }
        }
    }

    val multiScreenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty() && !isNciiRestricted) {
            onScreenMultipleImages(uris) { approvedList ->
                pendingMultiAttachments = pendingMultiAttachments + approvedList
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && !isNciiRestricted) {
            onScreenVideo(uri) { approvedVideo ->
                pendingMultiAttachments = pendingMultiAttachments + approvedVideo
            }
        }
    }

    val chatExportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onInspectChatExport(uri) { readyExport ->
                pendingMultiAttachments = pendingMultiAttachments + readyExport
                suspectDraft = suspectDraft.copy(chatExportAttached = true)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = appStr(
                        if (editingIncident != null) R.string.evidence_edit_title
                        else R.string.evidence_new_title
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.testTag("incident_form_title")
                )

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = RiskMediumContainer.copy(alpha = 0.85f)),
                    border = BorderStroke(1.dp, RiskMediumColor.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("suspect_form_safety_reminder_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = RiskMediumOnContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = appStr(R.string.suspect_form_safety_reminder),
                            style = MaterialTheme.typography.bodySmall,
                            color = RiskMediumOnContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = appStr(R.string.evidence_field_category),
                    style = MaterialTheme.typography.labelLarge,
                    color = SubtleLavender
                )
                SafeWrapLayout(
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 4.dp
                ) {
                    IncidentCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(appStr(cat.labelRes)) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }

                Text(
                    text = appStr(R.string.evidence_field_platform),
                    style = MaterialTheme.typography.labelLarge,
                    color = SubtleLavender
                )
                SafeWrapLayout(
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 4.dp
                ) {
                    IncidentPlatform.entries.forEach { plat ->
                        FilterChip(
                            selected = platform == plat,
                            onClick = {
                                platform = plat
                                suspectDraft = suspectDraft.copy(platform = plat)
                            },
                            label = { Text(appStr(plat.labelRes)) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }

                Text(
                    text = appStr(R.string.evidence_capture_timestamp_fmt, captureTimeLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSlateLavender
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = {
                            dateText = it
                            dateError = false
                        },
                        label = { Text(appStr(R.string.evidence_field_date)) },
                        isError = dateError,
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("incident_date_input")
                    )
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text(appStr(R.string.evidence_field_time)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (dateError) {
                    Text(
                        text = appStr(R.string.evidence_date_required_err),
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskHighOnContainer
                    )
                }

                // Occurrence count stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = appStr(R.string.evidence_field_occurrence_count),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (occurrenceCount > 1) occurrenceCount-- },
                            enabled = occurrenceCount > 1,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("incident_occurrence_minus")
                        ) {
                            Text("-")
                        }
                        Text(
                            text = occurrenceCount.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = {
                                occurrenceCount++
                                if (occurrenceCount > 1) repeatedIncident = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("incident_occurrence_plus")
                        ) {
                            Text("+")
                        }
                    }
                }

                if (preservedOriginalMessage.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = appStr(R.string.evidence_field_original_msg),
                                style = MaterialTheme.typography.labelSmall,
                                color = SubtleLavender
                            )
                            Text(
                                text = preservedOriginalMessage,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                // Feature A: Suspect Identity Card Section (Survives Handle Changes)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = ElevatedNavyCard),
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("suspect_identity_section")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                Icon(Icons.Filled.Badge, contentDescription = null, tint = ElectricViolet)
                                Column {
                                    Text(
                                        text = appStr(R.string.suspect_card_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SubtleLavender
                                    )
                                    Text(
                                        text = appStr(R.string.suspect_card_subtitle),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedSlateLavender
                                    )
                                }
                            }
                            IconButton(
                                onClick = { suspectSectionExpanded = !suspectSectionExpanded },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (suspectSectionExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = appStr(R.string.suspect_card_title)
                                )
                            }
                        }

                        AnimatedVisibility(visible = suspectSectionExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // Reminders: capture before block + preserve threats + no auto numeric ID claim
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = RiskMediumContainer.copy(alpha = 0.85f)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Info,
                                                contentDescription = null,
                                                tint = RiskMediumOnContainer,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = appStr(R.string.suspect_preserve_before_block_title),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = RiskMediumOnContainer,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Text(
                                            text = appStr(R.string.suspect_preserve_before_block_body),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RiskMediumOnContainer
                                        )
                                        Text(
                                            text = appStr(R.string.suspect_no_auto_id_honesty),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskMediumOnContainer
                                        )
                                    }
                                }

                                GuidedSuspectFieldsSection(
                                    platform = platform,
                                    suspectDraft = suspectDraft,
                                    onUpdateDraft = { suspectDraft = it },
                                    onSyncUsername = { suspectUsername = it },
                                    onSyncPhone = { phone = it },
                                    onSyncProfileUrl = { profileUrl = it },
                                    onOpenHandleChangeDialog = { showHandleChangeDialog = true },
                                    onPickProfileScreenshot = {
                                        suspectScreenshotPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    hasProfileScreenshot = hasProfileScreenshotAfterEdit,
                                    profileScreenshotShaPreview = profileScreenshotShaPreview,
                                    onRemoveProfileScreenshot = {
                                        suspectDraft = suspectDraft.copy(
                                            approvedProfileScreenshotBytes = null,
                                            approvedProfileScreenshotMime = null,
                                            removeExistingProfileScreenshot = true
                                        )
                                    },
                                    isNciiRestricted = isNciiRestricted,
                                    onNotifyMessage = onShowMessage
                                )
                            }
                        }
                    }
                }

                // Live Evidence Strength Meter
                val existingVisibleAttachments = editingIncident?.attachments.orEmpty()
                    .filter { it.id !in removedAttachmentIds }
                val activeAttachmentCount = existingVisibleAttachments.size + pendingMultiAttachments.size
                val hasChatExport = suspectDraft.chatExportAttached ||
                    existingVisibleAttachments.any { it.attachmentKind == AttachmentKind.CHAT_EXPORT } ||
                    pendingMultiAttachments.any { it.kind == AttachmentKind.CHAT_EXPORT }
                val liveStrength = PlatformEvidenceGuide.assessStrength(
                    platform = platform,
                    category = category,
                    suspectDraft = suspectDraft,
                    fallbackPhone = phone,
                    fallbackUsername = suspectUsername,
                    fallbackProfileUrl = profileUrl,
                    relevantUrls = relevantUrls,
                    preservedMessage = preservedOriginalMessage,
                    description = description,
                    attachmentCount = activeAttachmentCount,
                    hasLegacyScreenshot = hasScreenshotAfterEdit,
                    hasProfileScreenshot = hasProfileScreenshotAfterEdit,
                    hasChatExport = hasChatExport
                )
                EvidenceStrengthCard(assessment = liveStrength)

                OutlinedTextField(
                    value = suspectUsername,
                    onValueChange = { suspectUsername = it },
                    label = { Text(appStr(R.string.evidence_field_username)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = profileUrl,
                    onValueChange = { profileUrl = it },
                    label = { Text(appStr(R.string.evidence_field_profile_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(appStr(R.string.evidence_field_phone)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(appStr(R.string.evidence_field_description)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = evidenceNotes,
                    onValueChange = { evidenceNotes = it },
                    label = { Text(appStr(R.string.evidence_field_notes)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = relevantUrls,
                    onValueChange = { relevantUrls = it },
                    label = { Text(appStr(R.string.evidence_field_urls)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = appStr(R.string.evidence_field_repeated),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = repeatedIncident,
                        onCheckedChange = { repeatedIncident = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = appStr(R.string.evidence_field_reported),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = reportedToPlatform,
                        onCheckedChange = { reportedToPlatform = it }
                    )
                }

                if (reportedToPlatform) {
                    OutlinedTextField(
                        value = externalReportRef,
                        onValueChange = { externalReportRef = it },
                        label = { Text(appStr(R.string.evidence_field_report_ref)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                MultiAttachmentSection(
                    isNciiRestricted = isNciiRestricted,
                    existingAttachments = editingIncident?.attachments.orEmpty(),
                    removedAttachmentIds = removedAttachmentIds,
                    pendingAttachments = pendingMultiAttachments,
                    onPickScreenshots = {
                        multiScreenshotPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickVideo = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onPickChatExport = {
                        chatExportPicker.launch(arrayOf("*/*"))
                    },
                    onRemoveExisting = { attId ->
                        removedAttachmentIds = removedAttachmentIds + attId
                    },
                    onRemovePending = { tempKey ->
                        pendingMultiAttachments = pendingMultiAttachments.filterNot { it.localTempKey == tempKey }
                    }
                )

                if (hasScreenshotAfterEdit) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = appStr(R.string.evidence_screenshot_attached),
                                style = MaterialTheme.typography.labelMedium,
                                color = RiskLowSafeOnContainer
                            )
                            if (!incidentScreenshotShaPreview.isNullOrBlank()) {
                                Text(
                                    text = "SHA-256: $incidentScreenshotShaPreview",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSlateLavender
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                approvedScreenshotBytes = null
                                approvedScreenshotMime = null
                                removeExistingScreenshot = true
                            }
                        ) {
                            Text(appStr(R.string.evidence_remove_screenshot), color = RiskHighOnContainer)
                        }
                    }
                }

                Text(
                    text = appStr(R.string.suspect_sha256_honesty_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSlateLavender
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("incident_cancel_button")
                    ) {
                        Text(appStr(R.string.btn_cancel))
                    }
                    Button(
                        onClick = {
                            val trimmedDate = dateText.trim()
                            if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmedDate)) {
                                dateError = true
                            } else {
                                val resolvedSuspect = suspectDraft.copy(
                                    platform = platform,
                                    currentUsername = if (suspectDraft.currentUsername.isNonBlank()) {
                                        suspectDraft.currentUsername
                                    } else if (suspectUsername.isNotBlank()) {
                                        CapturedFieldValue(suspectUsername.trim(), CaptureMethod.TYPED.storageKey, VaultKeyManager.utcIsoNow())
                                    } else {
                                        suspectDraft.currentUsername
                                    },
                                    phoneNumberIntl = if (suspectDraft.phoneNumberIntl.isNonBlank()) {
                                        suspectDraft.phoneNumberIntl
                                    } else if (phone.isNotBlank()) {
                                        CapturedFieldValue(phone.trim(), CaptureMethod.TYPED.storageKey, VaultKeyManager.utcIsoNow())
                                    } else {
                                        suspectDraft.phoneNumberIntl
                                    },
                                    profileOrShareLink = if (suspectDraft.profileOrShareLink.isNonBlank()) {
                                        suspectDraft.profileOrShareLink
                                    } else if (profileUrl.isNotBlank()) {
                                        CapturedFieldValue(profileUrl.trim(), CaptureMethod.PASTED_FROM_LINK.storageKey, VaultKeyManager.utcIsoNow())
                                    } else {
                                        suspectDraft.profileOrShareLink
                                    }
                                )
                                val effectiveUsername = suspectUsername.ifBlank { resolvedSuspect.currentUsername.value }
                                val effectiveProfileUrl = profileUrl.ifBlank { resolvedSuspect.profileOrShareLink.value }
                                val effectivePhone = phone.ifBlank { resolvedSuspect.phoneNumberIntl.value }

                                val safePendingAttachments = if (isNciiRestricted) {
                                    pendingMultiAttachments.filter {
                                        it.kind != AttachmentKind.SCREENSHOT &&
                                            it.kind != AttachmentKind.SCREEN_RECORDING_VIDEO
                                    }
                                } else {
                                    pendingMultiAttachments
                                }
                                onSave(
                                    IncidentDraftInput(
                                        id = editingIncident?.id,
                                        category = category,
                                        platform = platform,
                                        incidentDate = trimmedDate,
                                        incidentTime = timeText.trim(),
                                        suspectUsername = effectiveUsername,
                                        profileUrl = effectiveProfileUrl,
                                        phone = effectivePhone,
                                        description = description,
                                        evidenceNotes = evidenceNotes,
                                        relevantUrls = relevantUrls,
                                        repeatedIncident = repeatedIncident || occurrenceCount > 1,
                                        occurrenceCount = occurrenceCount,
                                        captureTimestampMs = captureTimestampMs,
                                        reportedToPlatform = reportedToPlatform,
                                        externalReportReference = externalReportRef,
                                        preservedOriginalMessage = preservedOriginalMessage,
                                        aiRiskLevel = aiRiskLevel,
                                        aiSignals = aiSignals,
                                        linkedAlertId = editingIncident?.linkedAlertId ?: prefillDraft?.linkedAlertId,
                                        approvedScreenshotBytes = if (isNciiRestricted) null else approvedScreenshotBytes,
                                        approvedScreenshotMime = if (isNciiRestricted) null else approvedScreenshotMime,
                                        removeExistingScreenshot = removeExistingScreenshot || isNciiRestricted,
                                        pendingAttachmentsToAdd = safePendingAttachments,
                                        attachmentIdsToRemove = removedAttachmentIds.toList(),
                                        suspectIdentityDraft = if (isNciiRestricted) {
                                            resolvedSuspect.copy(
                                                approvedProfileScreenshotBytes = null,
                                                approvedProfileScreenshotMime = null,
                                                removeExistingProfileScreenshot = true
                                            )
                                        } else {
                                            resolvedSuspect
                                        }
                                    )
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("incident_save_button")
                    ) {
                        Text(appStr(R.string.btn_save))
                    }
                }
            }
        }
    }

    if (showHandleChangeDialog) {
        var newHandleInput by remember { mutableStateOf("") }
        var changeNoteInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showHandleChangeDialog = false },
            title = { Text(appStr(R.string.suspect_handle_changed_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = appStr(R.string.suspect_handle_changed_dialog_body),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = newHandleInput,
                        onValueChange = { newHandleInput = it },
                        label = { Text(appStr(R.string.suspect_new_handle_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("suspect_new_handle_input")
                    )
                    OutlinedTextField(
                        value = changeNoteInput,
                        onValueChange = { changeNoteInput = it },
                        label = { Text(appStr(R.string.suspect_handle_note_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        suspectDraft = SuspectIdentityDraftInput.recordHandleChange(
                            current = suspectDraft,
                            newHandle = newHandleInput,
                            note = changeNoteInput
                        )
                        if (newHandleInput.isNotBlank()) {
                            suspectUsername = newHandleInput.trim()
                        }
                        showHandleChangeDialog = false
                    },
                    enabled = newHandleInput.isNotBlank(),
                    modifier = Modifier.testTag("suspect_confirm_handle_change_btn")
                ) {
                    Text(appStr(R.string.btn_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showHandleChangeDialog = false }) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }
}
