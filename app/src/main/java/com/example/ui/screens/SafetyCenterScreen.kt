package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.safetyhub.IncidentPlatform
import com.example.ui.components.SafeWrapLayout
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElevatedNavyCard
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.RiskMediumContainer
import com.example.ui.theme.RiskMediumOnContainer
import com.example.ui.theme.SubtleLavender

private data class EvidenceCollectGuideSpec(
    val key: String,
    val titleRes: Int,
    val stepsRes: Int,
    val deviceTagRes: Int,
    val isComputerBest: Boolean,
    val platform: IncidentPlatform? = null,
    val permanentIdStepsRes: Int? = null
)

@Composable
fun SafetyCenterScreen(
    onOpenTracker: () -> Unit,
    onOpenEvidenceAssistant: () -> Unit,
    onOpenPrivateContentProtection: () -> Unit,
    onOpenFindHelp: () -> Unit,
    onStartIncidentForPlatform: (IncidentPlatform) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var expandedKeys by rememberSaveable { mutableStateOf(listOf("all")) }

    val collectionGuides = listOf(
        EvidenceCollectGuideSpec(
            key = "all",
            titleRes = R.string.sc_collect_all_title,
            stepsRes = R.string.sc_collect_all_steps,
            deviceTagRes = R.string.tag_on_your_phone,
            isComputerBest = false,
            platform = null,
            permanentIdStepsRes = null
        ),
        EvidenceCollectGuideSpec(
            key = "telegram",
            titleRes = R.string.platform_telegram,
            stepsRes = R.string.sc_collect_telegram_steps,
            deviceTagRes = R.string.tag_best_on_computer,
            isComputerBest = true,
            platform = IncidentPlatform.TELEGRAM,
            permanentIdStepsRes = R.string.sc_perm_id_telegram_steps
        ),
        EvidenceCollectGuideSpec(
            key = "whatsapp",
            titleRes = R.string.platform_whatsapp,
            stepsRes = R.string.sc_collect_whatsapp_steps,
            deviceTagRes = R.string.tag_on_your_phone,
            isComputerBest = false,
            platform = IncidentPlatform.WHATSAPP,
            permanentIdStepsRes = R.string.sc_perm_id_whatsapp_steps
        ),
        EvidenceCollectGuideSpec(
            key = "facebook",
            titleRes = R.string.platform_facebook,
            stepsRes = R.string.sc_collect_facebook_steps,
            deviceTagRes = R.string.tag_best_on_computer,
            isComputerBest = true,
            platform = IncidentPlatform.FACEBOOK,
            permanentIdStepsRes = R.string.sc_perm_id_facebook_steps
        ),
        EvidenceCollectGuideSpec(
            key = "instagram",
            titleRes = R.string.platform_instagram,
            stepsRes = R.string.sc_collect_instagram_steps,
            deviceTagRes = R.string.tag_on_your_phone,
            isComputerBest = false,
            platform = IncidentPlatform.INSTAGRAM,
            permanentIdStepsRes = R.string.sc_perm_id_instagram_steps
        ),
        EvidenceCollectGuideSpec(
            key = "tiktok",
            titleRes = R.string.platform_tiktok,
            stepsRes = R.string.sc_collect_tiktok_steps,
            deviceTagRes = R.string.tag_on_your_phone,
            isComputerBest = false,
            platform = IncidentPlatform.TIKTOK,
            permanentIdStepsRes = R.string.sc_perm_id_tiktok_steps
        ),
        EvidenceCollectGuideSpec(
            key = "sms_calls",
            titleRes = R.string.platform_sms_calls,
            stepsRes = R.string.sc_collect_sms_steps,
            deviceTagRes = R.string.tag_on_your_phone,
            isComputerBest = false,
            platform = IncidentPlatform.SMS_CALLS,
            permanentIdStepsRes = R.string.sc_perm_id_sms_steps
        )
    )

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

            // "How to collect evidence" section
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = appStr(R.string.sc_collect_section_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = SubtleLavender,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("sc_collect_section_header")
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ElevatedNavyCard,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = SubtleLavender,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = appStr(R.string.sc_verify_app_version_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender
                            )
                        }
                    }
                }
            }

            items(collectionGuides, key = { it.key }) { guide ->
                val isExpanded = expandedKeys.contains(guide.key)
                EvidenceCollectionCollapsibleCard(
                    guide = guide,
                    expanded = isExpanded,
                    onToggle = {
                        expandedKeys = if (isExpanded) expandedKeys - guide.key else expandedKeys + guide.key
                    },
                    onStartIncident = guide.platform?.let { plat ->
                        { onStartIncidentForPlatform(plat) }
                    }
                )
            }
        }
    }
}

@Composable
private fun EvidenceCollectionCollapsibleCard(
    guide: EvidenceCollectGuideSpec,
    expanded: Boolean,
    onToggle: () -> Unit,
    onStartIncident: (() -> Unit)?
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sc_collect_card_${guide.key}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggle)
                    .testTag("sc_collect_toggle_${guide.key}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = appStr(guide.titleRes),
                        style = MaterialTheme.typography.titleMedium,
                        color = SubtleLavender,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (guide.isComputerBest) RiskMediumContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = appStr(guide.deviceTagRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (guide.isComputerBest) RiskMediumOnContainer else SubtleLavender,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = appStr(if (expanded) R.string.pcp_section_collapse else R.string.pcp_section_expand),
                    tint = SubtleLavender
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (guide.permanentIdStepsRes != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ElevatedNavyCard,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sc_perm_id_section_${guide.key}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = appStr(R.string.sc_perm_id_section_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SubtleLavender,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = RiskLowSafeContainer,
                                        modifier = Modifier.testTag("sc_perm_id_badge_${guide.key}")
                                    ) {
                                        Text(
                                            text = appStr(R.string.stability_badge_stable),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskLowSafeOnContainer,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = appStr(guide.permanentIdStepsRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Text(
                        text = appStr(guide.stepsRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = appStr(R.string.sc_verify_app_version_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlateLavender
                    )
                    if (onStartIncident != null && guide.platform != null) {
                        Button(
                            onClick = onStartIncident,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sc_start_incident_${guide.platform.name.lowercase()}")
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.sc_start_incident_btn), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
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
