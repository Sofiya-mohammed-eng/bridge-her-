package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.safetyhub.AttachmentKind
import com.example.safetyhub.CaptureMethod
import com.example.safetyhub.CapturedFieldValue
import com.example.safetyhub.EvidenceStrengthAssessment
import com.example.safetyhub.EvidenceStrengthLevel
import com.example.safetyhub.FieldStability
import com.example.safetyhub.GuidedPlatformField
import com.example.safetyhub.IncidentAttachmentView
import com.example.safetyhub.IncidentCategory
import com.example.safetyhub.IncidentPlatform
import com.example.safetyhub.IncidentRecordView
import com.example.safetyhub.IncidentTimelineGroup
import com.example.safetyhub.PendingAttachmentDraft
import com.example.safetyhub.PlatformEvidenceGuide
import com.example.safetyhub.PlatformFieldKey
import com.example.safetyhub.SuspectIdentityDraftInput
import com.example.safetyhub.TimelinePatternSummary
import com.example.security.Sha256Integrity
import com.example.security.VaultKeyManager
import com.example.ui.components.SafeWrapLayout
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElevatedNavyCard
import com.example.ui.theme.MutedSlateLavender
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
import java.util.Locale

@Composable
fun EvidenceTimelineListContent(
    timelineGroups: List<IncidentTimelineGroup>,
    patternSummary: TimelinePatternSummary,
    onOpenNewForm: () -> Unit,
    onOpenEditForm: (IncidentRecordView) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onOpenNewForm,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("timeline_new_incident_button")
            ) {
                Text(appStr(R.string.evidence_new_btn))
            }
        }

        if (patternSummary.patternDetected) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = RiskMediumContainer),
                    border = BorderStroke(1.dp, RiskMediumColor.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("timeline_pattern_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = RiskMediumOnContainer
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = appStr(R.string.stalking_pattern_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskMediumOnContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (!patternSummary.matchedLabel.isNullOrBlank()) {
                                Text(
                                    text = "${patternSummary.matchedLabel} (${patternSummary.maxMatchingCount} / ${patternSummary.windowDays}d)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskMediumOnContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        if (timelineGroups.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.testTag("timeline_empty_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timeline,
                            contentDescription = null,
                            tint = SubtleLavender,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = appStr(R.string.timeline_empty_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = appStr(R.string.timeline_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                    }
                }
            }
        } else {
            items(timelineGroups, key = { it.groupKey.key }) { group ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (group.patternThresholdMet) RiskMediumColor.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("timeline_group_${group.groupKey.key}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.groupKey.displayLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${appStr(group.groupKey.platform.labelRes)} · ${
                                        appStr(R.string.timeline_occurrences_fmt, group.incidents.size, group.totalOccurrences)
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (group.groupKey.isStableIdentifier) RiskLowSafeContainer else RiskMediumContainer
                            ) {
                                Text(
                                    text = appStr(
                                        if (group.groupKey.isStableIdentifier) {
                                            R.string.timeline_stable_group_badge
                                        } else {
                                            R.string.timeline_handle_group_badge
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (group.groupKey.isStableIdentifier) RiskLowSafeOnContainer else RiskMediumOnContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        group.incidents.forEach { inc ->
                            Surface(
                                onClick = { onOpenEditForm(inc) },
                                shape = RoundedCornerShape(10.dp),
                                color = ElevatedNavyCard,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${inc.incidentDate} ${inc.incidentTime}".trim(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SubtleLavender,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${appStr(inc.category.labelRes)} (×${inc.occurrenceCount})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedSlateLavender
                                        )
                                    }
                                    if (inc.details.description.isNotBlank()) {
                                        Text(
                                            text = inc.details.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val handleChanges = inc.suspectIdentity?.payload?.handleHistory.orEmpty()
                                    if (handleChanges.isNotEmpty()) {
                                        val last = handleChanges.last()
                                        Text(
                                            text = appStr(
                                                R.string.suspect_handle_history_row,
                                                last.oldHandle,
                                                last.newHandle,
                                                last.changedAtIso
                                            ),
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
}

@Composable
fun EvidenceStrengthCard(
    assessment: EvidenceStrengthAssessment,
    modifier: Modifier = Modifier
) {
    val containerColor = when (assessment.level) {
        EvidenceStrengthLevel.STRONG -> RiskLowSafeContainer
        EvidenceStrengthLevel.MEDIUM -> RiskMediumContainer
        EvidenceStrengthLevel.WEAK -> RiskHighContainer
    }
    val textColor = when (assessment.level) {
        EvidenceStrengthLevel.STRONG -> RiskLowSafeOnContainer
        EvidenceStrengthLevel.MEDIUM -> RiskMediumOnContainer
        EvidenceStrengthLevel.WEAK -> RiskHighOnContainer
    }
    val barColor = when (assessment.level) {
        EvidenceStrengthLevel.STRONG -> RiskLowSafeColor
        EvidenceStrengthLevel.MEDIUM -> RiskMediumColor
        EvidenceStrengthLevel.WEAK -> RiskHighColor
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor.copy(alpha = 0.72f)),
        border = BorderStroke(1.dp, barColor.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("evidence_strength_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = appStr(R.string.evidence_strength_title, appStr(assessment.level.labelRes)),
                    style = MaterialTheme.typography.titleSmall,
                    color = textColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${assessment.score}/100",
                    style = MaterialTheme.typography.labelMedium,
                    color = textColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
            LinearProgressIndicator(
                progress = { (assessment.score / 100f).coerceIn(0.05f, 1f) },
                color = barColor,
                trackColor = MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
            )
            assessment.tipResList.forEach { tipRes ->
                Text(
                    text = "• ${appStr(tipRes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor
                )
            }
            Text(
                text = appStr(assessment.disclaimerRes),
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.9f),
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun GuidedSuspectFieldsSection(
    platform: IncidentPlatform,
    suspectDraft: SuspectIdentityDraftInput,
    onUpdateDraft: (SuspectIdentityDraftInput) -> Unit,
    onSyncUsername: (String) -> Unit,
    onSyncPhone: (String) -> Unit,
    onSyncProfileUrl: (String) -> Unit,
    onOpenHandleChangeDialog: () -> Unit,
    onPickProfileScreenshot: () -> Unit,
    hasProfileScreenshot: Boolean,
    profileScreenshotShaPreview: String?,
    onRemoveProfileScreenshot: () -> Unit,
    isNciiRestricted: Boolean,
    onNotifyMessage: (String) -> Unit
) {
    val spec = PlatformEvidenceGuide.guidanceFor(platform)
    val invalidWaMsg = appStr(R.string.wa_build_link_invalid)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (spec.warningBannerRes != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RiskMediumContainer,
                border = BorderStroke(1.dp, RiskMediumColor.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = RiskMediumOnContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = appStr(spec.warningBannerRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskMediumOnContainer
                    )
                }
            }
        }

        if (spec.extraExportNoteRes != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.background
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = SubtleLavender,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = appStr(spec.extraExportNoteRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )
                }
            }
        }

        spec.fields.forEach { fieldSpec ->
            val currentFieldValue = readFieldFromDraft(suspectDraft, fieldSpec.key)
            GuidedFieldInputBlock(
                fieldSpec = fieldSpec,
                value = currentFieldValue,
                onChange = { updated ->
                    val nextDraft = writeFieldToDraft(suspectDraft, fieldSpec.key, updated)
                    onUpdateDraft(nextDraft)
                    when (fieldSpec.key) {
                        PlatformFieldKey.CURRENT_USERNAME,
                        PlatformFieldKey.WHATSAPP_USERNAME -> {
                            if (updated.value.isNotBlank()) onSyncUsername(updated.value)
                        }
                        PlatformFieldKey.PHONE_INTL -> {
                            if (updated.value.isNotBlank()) onSyncPhone(updated.value)
                        }
                        PlatformFieldKey.PROFILE_LINK -> {
                            if (updated.value.isNotBlank()) onSyncProfileUrl(updated.value)
                        }
                        else -> Unit
                    }
                }
            )

            // Platform helper buttons
            if (platform == IncidentPlatform.WHATSAPP && fieldSpec.key == PlatformFieldKey.PHONE_INTL) {
                OutlinedButton(
                    onClick = {
                        val built = PlatformEvidenceGuide.buildWaMeLink(suspectDraft.phoneNumberIntl.value)
                        if (built == null) {
                            onNotifyMessage(invalidWaMsg)
                        } else {
                            onUpdateDraft(
                                suspectDraft.copy(
                                    profileOrShareLink = CapturedFieldValue(
                                        value = built,
                                        howCaptured = CaptureMethod.PASTED_FROM_LINK.storageKey,
                                        capturedAtIso = VaultKeyManager.utcIsoNow()
                                    )
                                )
                            )
                            onSyncProfileUrl(built)
                        }
                    },
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("wa_build_link_btn")
                ) {
                    Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(appStr(R.string.wa_build_link_btn))
                }
                if (suspectDraft.profileOrShareLink.isNonBlank()) {
                    Text(
                        text = suspectDraft.profileOrShareLink.value,
                        style = MaterialTheme.typography.labelSmall,
                        color = RiskLowSafeOnContainer
                    )
                }
            }

            if (platform == IncidentPlatform.FACEBOOK && fieldSpec.key == PlatformFieldKey.PROFILE_LINK) {
                val extractedId = PlatformEvidenceGuide.extractFacebookNumericId(suspectDraft.profileOrShareLink.value)
                if (!extractedId.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            onUpdateDraft(
                                suspectDraft.copy(
                                    stableNumericIdOrProfileId = CapturedFieldValue(
                                        value = extractedId,
                                        howCaptured = CaptureMethod.PASTED_FROM_LINK.storageKey,
                                        capturedAtIso = VaultKeyManager.utcIsoNow()
                                    )
                                )
                            )
                        },
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("fb_extract_id_btn")
                    ) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(appStr(R.string.fb_extract_id_btn, extractedId))
                    }
                }
            }
        }

        if (platform == IncidentPlatform.INSTAGRAM) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = suspectDraft.instagramAboutScreenshotCaptured,
                    onCheckedChange = { checked ->
                        onUpdateDraft(suspectDraft.copy(instagramAboutScreenshotCaptured = checked))
                    },
                    modifier = Modifier.testTag("ig_about_captured_check")
                )
                Text(
                    text = appStr(R.string.ig_about_captured_check),
                    style = MaterialTheme.typography.bodySmall,
                    color = SubtleLavender
                )
            }
        }

        // Handle Changed action & timestamped history
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = appStr(R.string.suspect_handle_history_title),
                style = MaterialTheme.typography.labelMedium,
                color = SubtleLavender
            )
            OutlinedButton(
                onClick = onOpenHandleChangeDialog,
                modifier = Modifier
                    .height(44.dp)
                    .testTag("suspect_handle_changed_button")
            ) {
                Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(appStr(R.string.suspect_handle_changed_btn))
            }
        }

        if (suspectDraft.handleHistory.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                suspectDraft.handleHistory.forEach { hc ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Text(
                            text = appStr(R.string.suspect_handle_history_row, hc.oldHandle, hc.newHandle, hc.changedAtIso),
                            style = MaterialTheme.typography.labelSmall,
                            color = SubtleLavender,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp)
                        )
                    }
                }
            }
        }

        if (!isNciiRestricted) {
            OutlinedButton(
                onClick = onPickProfileScreenshot,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("suspect_attach_profile_screenshot_button")
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(appStr(R.string.suspect_attach_profile_screenshot_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            if (hasProfileScreenshot) {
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
                        if (!profileScreenshotShaPreview.isNullOrBlank()) {
                            Text(
                                text = "SHA-256: $profileScreenshotShaPreview",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlateLavender
                            )
                        }
                    }
                    TextButton(onClick = onRemoveProfileScreenshot) {
                        Text(appStr(R.string.evidence_remove_screenshot), color = RiskHighOnContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun GuidedFieldInputBlock(
    fieldSpec: GuidedPlatformField,
    value: CapturedFieldValue,
    onChange: (CapturedFieldValue) -> Unit
) {
    val isStable = fieldSpec.stability == FieldStability.STABLE
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = appStr(fieldSpec.labelRes),
                style = MaterialTheme.typography.labelMedium,
                color = SubtleLavender,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isStable) RiskLowSafeContainer else RiskMediumContainer,
                modifier = Modifier.testTag("badge_${fieldSpec.key.name.lowercase(Locale.US)}_${fieldSpec.stability.name}")
            ) {
                Text(
                    text = appStr(fieldSpec.stability.badgeRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isStable) RiskLowSafeOnContainer else RiskMediumOnContainer,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        OutlinedTextField(
            value = value.value,
            onValueChange = { newVal ->
                onChange(
                    value.copy(
                        value = newVal,
                        capturedAtIso = if (newVal.isNotBlank()) value.capturedAtIso.ifBlank { VaultKeyManager.utcIsoNow() } else ""
                    )
                )
            },
            label = { Text(appStr(fieldSpec.labelRes)) },
            singleLine = fieldSpec.key != PlatformFieldKey.MESSAGE_OR_POST_LINKS,
            minLines = if (fieldSpec.key == PlatformFieldKey.MESSAGE_OR_POST_LINKS) 2 else 1,
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("guided_input_${fieldSpec.key.name.lowercase(Locale.US)}")
        )

        Text(
            text = appStr(fieldSpec.howToFindRes),
            style = MaterialTheme.typography.labelSmall,
            color = MutedSlateLavender
        )

        Text(
            text = appStr(R.string.suspect_how_found_label),
            style = MaterialTheme.typography.labelSmall,
            color = SubtleLavender,
            fontWeight = FontWeight.SemiBold
        )

        SafeWrapLayout(
            horizontalSpacing = 6.dp,
            verticalSpacing = 2.dp
        ) {
            CaptureMethod.userSelectable.forEach { method ->
                val selected = value.howCaptured == method.storageKey
                FilterChip(
                    selected = selected,
                    onClick = {
                        onChange(
                            value.copy(
                                howCaptured = method.storageKey,
                                capturedAtIso = value.capturedAtIso.ifBlank { VaultKeyManager.utcIsoNow() }
                            )
                        )
                    },
                    label = { Text(appStr(method.labelRes), style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("method_chip_${fieldSpec.key.name.lowercase(Locale.US)}_${method.storageKey.lowercase(Locale.US)}")
                )
            }
        }

        // Verification checkbox: "I reopened the profile with this ID to check it"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = value.verifiedByReopening,
                onCheckedChange = { checked ->
                    onChange(
                        value.copy(
                            verifiedByReopening = checked,
                            capturedAtIso = value.capturedAtIso.ifBlank { VaultKeyManager.utcIsoNow() }
                        )
                    )
                },
                modifier = Modifier.testTag("reopened_check_${fieldSpec.key.name.lowercase(Locale.US)}")
            )
            Text(
                text = appStr(R.string.suspect_reopened_check),
                style = MaterialTheme.typography.bodySmall,
                color = SubtleLavender
            )
        }

        // Date and time captured
        if (value.capturedAtIso.isNotBlank()) {
            Text(
                text = appStr(R.string.suspect_captured_time_fmt, value.capturedAtIso),
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlateLavender,
                modifier = Modifier.testTag("captured_time_${fieldSpec.key.name.lowercase(Locale.US)}")
            )
        }
    }
}

@Composable
fun MultiAttachmentSection(
    isNciiRestricted: Boolean,
    existingAttachments: List<IncidentAttachmentView>,
    removedAttachmentIds: Set<Long>,
    pendingAttachments: List<PendingAttachmentDraft>,
    onPickScreenshots: () -> Unit,
    onPickVideo: () -> Unit,
    onPickChatExport: () -> Unit,
    onRemoveExisting: (Long) -> Unit,
    onRemovePending: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ElevatedNavyCard),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = appStr(R.string.evidence_attachments_section_title),
                style = MaterialTheme.typography.titleSmall,
                color = SubtleLavender,
                fontWeight = FontWeight.SemiBold
            )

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
                        text = appStr(R.string.evidence_screenshot_checklist_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = SubtleLavender,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = appStr(R.string.evidence_screenshot_checklist_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )
                }
            }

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
                        text = appStr(R.string.evidence_screen_rec_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = SubtleLavender,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = appStr(R.string.evidence_screen_rec_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = RiskHighContainer.copy(alpha = 0.7f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = RiskHighOnContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = appStr(
                            if (isNciiRestricted) R.string.evidence_ncii_category_media_blocked
                            else R.string.evidence_zero_ncii_warning
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskHighOnContainer
                    )
                }
            }

            SafeWrapLayout(
                horizontalSpacing = 8.dp,
                verticalSpacing = 8.dp
            ) {
                OutlinedButton(
                    onClick = onPickScreenshots,
                    enabled = !isNciiRestricted,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("incident_add_multi_screenshots_button")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(appStr(R.string.evidence_add_screenshots_btn))
                }
                OutlinedButton(
                    onClick = onPickVideo,
                    enabled = !isNciiRestricted,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("incident_add_video_button")
                ) {
                    Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(appStr(R.string.evidence_add_video_btn))
                }
                OutlinedButton(
                    onClick = onPickChatExport,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("incident_add_chat_export_button")
                ) {
                    Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(appStr(R.string.evidence_add_chat_export_btn))
                }
            }

            val visibleExisting = existingAttachments.filter { it.id !in removedAttachmentIds }
            visibleExisting.forEach { att ->
                AttachmentSummaryRow(
                    kind = att.attachmentKind,
                    fileName = att.originalFileName,
                    byteSize = att.byteSize,
                    sha256Preview = att.sha256Hex.take(18),
                    exceedsVideoWarning = false,
                    onRemove = { onRemoveExisting(att.id) }
                )
            }
            pendingAttachments.forEach { pending ->
                val shaPreview = pending.rawBytes?.let { Sha256Integrity.digestHex(it).take(18) }
                    ?: pending.sha256Hex.take(18)
                AttachmentSummaryRow(
                    kind = pending.kind,
                    fileName = pending.originalFileName,
                    byteSize = pending.byteSize,
                    sha256Preview = shaPreview,
                    exceedsVideoWarning = pending.exceedsLargeVideoWarning,
                    onRemove = { onRemovePending(pending.localTempKey) }
                )
            }
        }
    }
}

@Composable
private fun AttachmentSummaryRow(
    kind: AttachmentKind,
    fileName: String,
    byteSize: Long,
    sha256Preview: String,
    exceedsVideoWarning: Boolean,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = RiskLowSafeColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "${appStr(kind.labelRes)} · $fileName",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatByteSize(byteSize) +
                                if (sha256Preview.isNotBlank()) " · SHA-256: $sha256Preview…" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlateLavender
                        )
                    }
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = appStr(R.string.btn_delete),
                        tint = RiskHighOnContainer
                    )
                }
            }
            if (exceedsVideoWarning) {
                Text(
                    text = appStr(R.string.evidence_video_large_warning),
                    style = MaterialTheme.typography.labelSmall,
                    color = RiskMediumOnContainer
                )
            }
        }
    }
}

private fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        "${(bytes / 1024.0).coerceAtLeast(1.0).toInt()} KB"
    }
}

private fun readFieldFromDraft(draft: SuspectIdentityDraftInput, key: PlatformFieldKey): CapturedFieldValue =
    when (key) {
        PlatformFieldKey.STABLE_ID -> draft.stableNumericIdOrProfileId
        PlatformFieldKey.PHONE_INTL -> draft.phoneNumberIntl
        PlatformFieldKey.CURRENT_USERNAME -> draft.currentUsername
        PlatformFieldKey.WHATSAPP_USERNAME -> draft.whatsappUsernameIfShown
        PlatformFieldKey.DISPLAY_NAME -> draft.displayName
        PlatformFieldKey.PROFILE_LINK -> draft.profileOrShareLink
        PlatformFieldKey.MESSAGE_OR_POST_LINKS -> draft.messageOrPostLinks
        PlatformFieldKey.GROUP_NAME -> draft.groupOrChannelName
        PlatformFieldKey.GROUP_LINK -> draft.groupInviteOrChannelLink
        PlatformFieldKey.IG_BIO_AND_FOLLOWERS -> draft.bioAndFollowerCount
        PlatformFieldKey.SMS_CARRIER -> draft.smsCarrier
        PlatformFieldKey.SMS_CALL_TIMESTAMP -> draft.callOrSmsTimestamp
    }

private fun writeFieldToDraft(
    draft: SuspectIdentityDraftInput,
    key: PlatformFieldKey,
    value: CapturedFieldValue
): SuspectIdentityDraftInput = when (key) {
    PlatformFieldKey.STABLE_ID -> draft.copy(stableNumericIdOrProfileId = value)
    PlatformFieldKey.PHONE_INTL -> draft.copy(phoneNumberIntl = value)
    PlatformFieldKey.CURRENT_USERNAME -> draft.copy(currentUsername = value)
    PlatformFieldKey.WHATSAPP_USERNAME -> draft.copy(whatsappUsernameIfShown = value)
    PlatformFieldKey.DISPLAY_NAME -> draft.copy(displayName = value)
    PlatformFieldKey.PROFILE_LINK -> draft.copy(profileOrShareLink = value)
    PlatformFieldKey.MESSAGE_OR_POST_LINKS -> draft.copy(messageOrPostLinks = value)
    PlatformFieldKey.GROUP_NAME -> draft.copy(groupOrChannelName = value)
    PlatformFieldKey.GROUP_LINK -> draft.copy(groupInviteOrChannelLink = value)
    PlatformFieldKey.IG_BIO_AND_FOLLOWERS -> draft.copy(bioAndFollowerCount = value)
    PlatformFieldKey.SMS_CARRIER -> draft.copy(smsCarrier = value)
    PlatformFieldKey.SMS_CALL_TIMESTAMP -> draft.copy(callOrSmsTimestamp = value)
}
