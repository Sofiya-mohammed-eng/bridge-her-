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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.LockPerson
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElevatedNavyCard
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskMediumColor
import com.example.ui.theme.SubtleLavender

@Composable
fun SafetyHubScreen(
    incidentCount: Int,
    stalkingEntryCount: Int = 0,
    stalkingPatternDetected: Boolean,
    onOpenEvidenceAssistant: () -> Unit,
    onOpenStalkingTracker: () -> Unit = {},
    onOpenPrivateContentProtection: () -> Unit,
    onOpenSafetyCenter: () -> Unit,
    onOpenFindHelpEthiopia: () -> Unit,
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
                            .testTag("safety_hub_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = appStr(R.string.btn_back)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appStr(R.string.safety_hub_title),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = appStr(R.string.safety_hub_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ElevatedNavyCard,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EnhancedEncryption,
                            contentDescription = null,
                            tint = RiskLowSafeColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = appStr(R.string.safety_hub_privacy_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = SubtleLavender
                        )
                    }
                }
            }

            item {
                val totalEvidenceItems = incidentCount + stalkingEntryCount
                SafetyHubFeatureCard(
                    title = appStr(R.string.hub_card_evidence_title),
                    description = appStr(R.string.hub_card_evidence_unified_desc),
                    badgeText = if (totalEvidenceItems > 0) totalEvidenceItems.toString() else null,
                    icon = Icons.Filled.Description,
                    accent = if (stalkingPatternDetected) RiskMediumColor else ElectricViolet,
                    testTag = "hub_card_evidence",
                    onClick = onOpenEvidenceAssistant
                )
            }

            item {
                SafetyHubFeatureCard(
                    title = appStr(R.string.hub_card_private_title),
                    description = appStr(R.string.hub_card_private_desc),
                    badgeText = null,
                    icon = Icons.Filled.LockPerson,
                    accent = SubtleLavender,
                    testTag = "hub_card_private",
                    onClick = onOpenPrivateContentProtection
                )
            }

            item {
                SafetyHubFeatureCard(
                    title = appStr(R.string.hub_card_safety_center_title),
                    description = appStr(R.string.hub_card_safety_center_desc),
                    badgeText = null,
                    icon = Icons.Filled.HealthAndSafety,
                    accent = RiskLowSafeColor,
                    testTag = "hub_card_safety_center",
                    onClick = onOpenSafetyCenter
                )
            }

            item {
                SafetyHubFeatureCard(
                    title = appStr(R.string.hub_card_find_help_title),
                    description = appStr(R.string.hub_card_find_help_desc),
                    badgeText = "ET",
                    icon = Icons.Filled.PhoneInTalk,
                    accent = RiskLowSafeColor,
                    testTag = "hub_card_find_help",
                    onClick = onOpenFindHelpEthiopia
                )
            }
        }
    }
}

@Composable
private fun SafetyHubFeatureCard(
    title: String,
    description: String,
    badgeText: String?,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(28.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!badgeText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = SubtleLavender,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlateLavender
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MutedSlateLavender
            )
        }
    }
}
