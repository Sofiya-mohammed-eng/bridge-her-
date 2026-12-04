package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.safetyhub.IncidentPlatform
import com.example.safetyhub.StalkingPatternSummary
import com.example.safetyhub.StalkingTrackerEntryView
import com.example.safetyhub.currentLocalDateString
import com.example.safetyhub.currentLocalTimeString
import com.example.ui.components.SafeWrapLayout
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskHighOnContainer
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.RiskMediumColor
import com.example.ui.theme.RiskMediumContainer
import com.example.ui.theme.RiskMediumOnContainer
import com.example.ui.theme.SubtleLavender

@Composable
fun StalkingTrackerScreen(
    entries: List<StalkingTrackerEntryView>,
    patternSummary: StalkingPatternSummary,
    onAddEntry: (
        dateLabel: String,
        timeLabel: String,
        platform: IncidentPlatform,
        username: String,
        description: String,
        contactedBefore: Boolean,
        usedAnotherAccount: Boolean
    ) -> Unit,
    onConvertToIncident: (StalkingTrackerEntryView) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var dateLabel by remember { mutableStateOf(currentLocalDateString()) }
    var timeLabel by remember { mutableStateOf(currentLocalTimeString()) }
    var platform by remember { mutableStateOf(IncidentPlatform.TELEGRAM) }
    var username by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var contactedBefore by remember { mutableStateOf(false) }
    var usedAnotherAccount by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<StalkingTrackerEntryView?>(null) }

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
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("stalking_tracker_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = appStr(R.string.btn_back)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appStr(R.string.stalking_tracker_title),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = appStr(R.string.stalking_tracker_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                    }
                }
            }

            if (patternSummary.patternDetected) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = RiskMediumContainer),
                        border = BorderStroke(1.dp, RiskMediumColor.copy(alpha = 0.7f)),
                        modifier = Modifier.testTag("stalking_pattern_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = RiskMediumOnContainer
                                )
                                Text(
                                    text = appStr(R.string.stalking_pattern_notice),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RiskMediumOnContainer
                                )
                            }
                            Text(
                                text = appStr(
                                    R.string.stalking_pattern_meta,
                                    patternSummary.matchingCount,
                                    patternSummary.windowDays
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskMediumOnContainer.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            // Log new unwanted contact card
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
                        Text(
                            text = appStr(R.string.stalking_add_btn),
                            style = MaterialTheme.typography.titleMedium,
                            color = SubtleLavender
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = dateLabel,
                                onValueChange = { dateLabel = it },
                                label = { Text(appStr(R.string.evidence_field_date)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = timeLabel,
                                onValueChange = { timeLabel = it },
                                label = { Text(appStr(R.string.evidence_field_time)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        SafeWrapLayout(
                            horizontalSpacing = 8.dp,
                            verticalSpacing = 4.dp
                        ) {
                            IncidentPlatform.entries.forEach { plat ->
                                FilterChip(
                                    selected = platform == plat,
                                    onClick = { platform = plat },
                                    label = { Text(appStr(plat.labelRes)) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }

                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(appStr(R.string.evidence_field_username)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stalking_username_input")
                        )

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text(appStr(R.string.evidence_field_description)) },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stalking_description_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = appStr(R.string.stalking_field_contacted_before),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = contactedBefore,
                                onCheckedChange = { contactedBefore = it }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = appStr(R.string.stalking_field_another_account),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = usedAnotherAccount,
                                onCheckedChange = { usedAnotherAccount = it }
                            )
                        }

                        Button(
                            onClick = {
                                onAddEntry(
                                    dateLabel,
                                    timeLabel,
                                    platform,
                                    username,
                                    description,
                                    contactedBefore,
                                    usedAnotherAccount
                                )
                                username = ""
                                description = ""
                                contactedBefore = false
                                usedAnotherAccount = false
                                dateLabel = currentLocalDateString()
                                timeLabel = currentLocalTimeString()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("stalking_save_entry_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(appStr(R.string.btn_save))
                        }
                    }
                }
            }

            item {
                Text(
                    text = appStr(R.string.stalking_timeline_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = SubtleLavender
                )
            }

            if (entries.isEmpty()) {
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
                                imageVector = Icons.Filled.Timeline,
                                contentDescription = null,
                                tint = SubtleLavender,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = appStr(R.string.stalking_empty_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = appStr(R.string.stalking_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender
                            )
                        }
                    }
                }
            } else {
                items(entries, key = { it.id }) { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (entry.usedAnotherAccount) RiskMediumColor else ElectricViolet
                                    )
                            )
                        }

                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stalking_entry_card_${entry.id}"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                    Text(
                                        text = "${entry.dateLabel} • ${entry.timeLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SubtleLavender,
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(
                                        onClick = { pendingDelete = entry },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = appStr(R.string.btn_delete),
                                            tint = RiskHighOnContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = buildString {
                                        append(appStr(entry.platform.labelRes))
                                        if (entry.username.isNotBlank()) {
                                            append(" • ")
                                            append(entry.username)
                                        }
                                    },
                                    style = MaterialTheme.typography.titleSmall
                                )

                                if (entry.description.isNotBlank()) {
                                    Text(
                                        text = entry.description,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (entry.contactedBefore) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = appStr(R.string.stalking_field_contacted_before),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SubtleLavender,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    if (entry.usedAnotherAccount) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = RiskMediumContainer
                                        ) {
                                            Text(
                                                text = appStr(R.string.stalking_field_another_account),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RiskMediumOnContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }

                                if (entry.convertedIncidentId != null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = RiskLowSafeContainer
                                    ) {
                                        Text(
                                            text = appStr(R.string.stalking_converted_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskLowSafeOnContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onConvertToIncident(entry) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("stalking_convert_btn_${entry.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Description,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(appStr(R.string.stalking_convert_btn))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingDelete != null) {
        val target = pendingDelete!!
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(appStr(R.string.stalking_delete_confirm_title)) },
            text = { Text(appStr(R.string.stalking_delete_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        onDeleteEntry(target.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskHighColor)
                ) {
                    Text(appStr(R.string.btn_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }
}
