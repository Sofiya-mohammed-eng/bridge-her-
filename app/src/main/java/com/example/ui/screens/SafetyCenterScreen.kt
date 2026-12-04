package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.SafeWrapLayout
import com.example.ui.i18n.appStr
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.SubtleLavender

@Composable
fun SafetyCenterScreen(
    onOpenTracker: () -> Unit,
    onOpenEvidenceAssistant: () -> Unit,
    onOpenPrivateContentProtection: () -> Unit,
    onOpenFindHelp: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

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
                            .testTag("safety_center_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = appStr(R.string.btn_back)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appStr(R.string.safety_center_title),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = appStr(R.string.safety_center_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                    }
                }
            }

            item {
                SafetyCenterGuideCard(
                    title = appStr(R.string.sc_cyberstalking_title),
                    body = appStr(R.string.sc_cyberstalking_body),
                    actions = listOf(
                        appStr(R.string.sc_btn_open_tracker) to onOpenTracker,
                        appStr(R.string.sc_btn_open_evidence) to onOpenEvidenceAssistant
                    )
                )
            }

            item {
                SafetyCenterGuideCard(
                    title = appStr(R.string.sc_harassment_title),
                    body = appStr(R.string.sc_harassment_body),
                    actions = listOf(
                        appStr(R.string.sc_btn_open_evidence) to onOpenEvidenceAssistant,
                        appStr(R.string.sc_btn_open_help) to onOpenFindHelp
                    )
                )
            }

            item {
                SafetyCenterGuideCard(
                    title = appStr(R.string.sc_blackmail_title),
                    body = appStr(R.string.sc_blackmail_body),
                    actions = listOf(
                        appStr(R.string.sc_btn_open_evidence) to onOpenEvidenceAssistant,
                        appStr(R.string.sc_btn_open_help) to onOpenFindHelp
                    )
                )
            }

            item {
                SafetyCenterGuideCard(
                    title = appStr(R.string.sc_ncii_title),
                    body = appStr(R.string.sc_ncii_body),
                    actions = listOf(
                        appStr(R.string.sc_btn_open_private) to onOpenPrivateContentProtection,
                        appStr(R.string.sc_btn_open_help) to onOpenFindHelp
                    )
                )
            }
        }
    }
}

@Composable
private fun SafetyCenterGuideCard(
    title: String,
    body: String,
    actions: List<Pair<String, () -> Unit>>
) {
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
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = SubtleLavender,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            SafeWrapLayout(
                horizontalSpacing = 8.dp,
                verticalSpacing = 8.dp
            ) {
                actions.forEach { (label, onClick) ->
                    OutlinedButton(
                        onClick = onClick,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(label)
                    }
                }
            }
        }
    }
}
