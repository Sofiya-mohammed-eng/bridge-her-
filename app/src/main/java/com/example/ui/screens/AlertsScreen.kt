package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SecurityAlertEntity
import com.example.ui.components.RiskLevelBadge
import com.example.ui.i18n.appStr
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.SubtleLavender
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AlertsScreen(
    alerts: List<SecurityAlertEntity>,
    onOpenAlert: (SecurityAlertEntity) -> Unit,
    onDocumentIncident: (SecurityAlertEntity) -> Unit = {}
) {
    var selectedFilter by remember { mutableStateOf("ALL") }
    val filters = listOf(
        "ALL" to appStr(R.string.filter_all),
        "HIGH" to appStr(R.string.filter_high),
        "PENDING" to appStr(R.string.filter_pending),
        "REPORTED" to appStr(R.string.filter_reported)
    )

    val filtered = remember(alerts, selectedFilter) {
        alerts.filter { alert ->
            when (selectedFilter) {
                "HIGH" -> alert.riskLevel.equals("HIGH", ignoreCase = true) ||
                    alert.riskLevel.equals("CRITICAL", ignoreCase = true)
                "PENDING" -> alert.userFeedbackStatus == "PENDING"
                "REPORTED" -> alert.userFeedbackStatus == "REPORTED"
                else -> true
            }
        }
    }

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
                    text = appStr(R.string.alerts_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = appStr(R.string.alerts_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlateLavender
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filters) { (key, label) ->
                        FilterChip(
                            selected = selectedFilter == key,
                            onClick = { selectedFilter = key },
                            label = { Text(label) },
                            modifier = Modifier.testTag("alert_filter_$key")
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                val activeLabel = filters.firstOrNull { it.first == selectedFilter }?.second ?: selectedFilter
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
                                imageVector = Icons.Filled.NotificationsNone,
                                contentDescription = null,
                                tint = SubtleLavender,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = appStr(R.string.alerts_empty_title, activeLabel),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = appStr(R.string.alerts_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { alert ->
                    val timeLabel = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                        .format(Date(alert.createdAt))
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAlert(alert) }
                            .testTag("alert_item_${alert.id}"),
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RiskLevelBadge(riskLevel = alert.riskLevel)
                                    Text(
                                        text = alert.threatCategory,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = alert.userFeedbackStatus,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SubtleLavender,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${alert.sourceAppName} • ${alert.senderLabel} • ${alert.detectedLanguage}",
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
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (alert.userFeedbackStatus == "PENDING") MutedSlateLavender else MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = appStr(R.string.alerts_confidence_format, (alert.confidenceScore * 100).toInt()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSlateLavender
                                )
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSlateLavender
                                )
                            }
                            androidx.compose.material3.OutlinedButton(
                                onClick = { onDocumentIncident(alert) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("alert_document_incident_${alert.id}")
                            ) {
                                Text(appStr(R.string.action_document_incident))
                            }
                        }
                    }
                }
            }
        }
    }
}
