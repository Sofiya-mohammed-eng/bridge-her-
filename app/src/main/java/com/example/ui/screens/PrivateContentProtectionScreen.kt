package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockPerson
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.safetyhub.PrivateContentResources
import com.example.security.DiagnosticsLogger
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElevatedNavyCard
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskHighContainer
import com.example.ui.theme.RiskHighOnContainer
import com.example.ui.theme.RiskMediumContainer
import com.example.ui.theme.RiskMediumOnContainer
import com.example.ui.theme.SubtleLavender

@Composable
fun PrivateContentProtectionScreen(
    onOpenFindHelp: () -> Unit,
    onOpenEvidenceAssistant: () -> Unit,
    onDocumentNciiIncident: () -> Unit = onOpenEvidenceAssistant,
    onUserMessage: (String) -> Unit = {},
    onQuickExit: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val noBrowserMsg = appStr(R.string.msg_no_browser_app)
    val invalidUrlMsg = appStr(R.string.pcp_invalid_url_msg)

    val accountChecklistState = remember { mutableStateMapOf<Int, Boolean>() }
    val safetyPlanState = remember { mutableStateMapOf<Int, Boolean>() }

    fun openExternalBrowser(url: String) {
        val parsed = runCatching { Uri.parse(url.trim()) }.getOrNull()
        if (parsed == null || !parsed.scheme.equals("https", ignoreCase = true) || parsed.host.isNullOrBlank()) {
            DiagnosticsLogger.logError(context, "PrivateContentProtection", IllegalArgumentException("Blocked unsafe external URL scheme"))
            onUserMessage(invalidUrlMsg)
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                onUserMessage(noBrowserMsg)
            }
        } catch (t: Throwable) {
            DiagnosticsLogger.logError(context, "PrivateContentProtection", t)
            onUserMessage(noBrowserMsg)
        }
    }

    val accountSteps = listOf(
        R.string.pcp_account_step_1,
        R.string.pcp_account_step_2,
        R.string.pcp_account_step_3,
        R.string.pcp_account_step_4
    )

    val safetyPlanSteps = listOf(
        R.string.pcp_safety_plan_1,
        R.string.pcp_safety_plan_2,
        R.string.pcp_safety_plan_3,
        R.string.pcp_safety_plan_4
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
                            .testTag("private_content_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = appStr(R.string.btn_back)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appStr(R.string.private_content_title),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = appStr(R.string.private_content_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                    }
                    OutlinedButton(
                        onClick = onQuickExit,
                        border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("pcp_quick_exit_button")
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
            }

            // Section 2 Banner: Strict Zero-NCII Rule
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = RiskHighContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, RiskHighOnContainer.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LockPerson,
                            contentDescription = null,
                            tint = RiskHighOnContainer
                        )
                        Text(
                            text = appStr(R.string.private_content_banner),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = RiskHighOnContainer
                        )
                    }
                }
            }

            // Primary CTA: Document this incident
            item {
                Button(
                    onClick = onDocumentNciiIncident,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("pcp_document_incident_button")
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(appStr(R.string.pcp_document_incident_btn))
                }
            }

            // Section 1: Supportive non-blame message
            item {
                PcpSectionCard(
                    tag = "pcp_section_1",
                    title = appStr(R.string.pcp_sec1_title),
                    body = appStr(R.string.pcp_sec1_body)
                )
            }

            // Section 2: Safe documentation rule (no intimate screenshots)
            item {
                PcpSectionCard(
                    tag = "pcp_section_2",
                    title = appStr(R.string.pcp_sec2_title),
                    body = appStr(R.string.pcp_sec2_body)
                )
            }

            // Section 3: Per-platform reporting steps (Facebook, Instagram, TikTok, Telegram)
            item {
                PcpCollapsibleSectionCard(
                    tag = "pcp_section_3",
                    title = appStr(R.string.pcp_sec3_title)
                ) {
                    Text(
                        text = appStr(R.string.pcp_sec3_body),
                        style = MaterialTheme.typography.bodySmall
                    )
                    PrivateContentResources.platformReportingGuides.forEach { guide ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ElevatedNavyCard
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = appStr(guide.nameRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SubtleLavender
                                )
                                Text(
                                    text = appStr(guide.stepsRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                        }
                    }
                }
            }

            // Section 4: StopNCII.org + partner list + honest limits
            item {
                PcpCollapsibleSectionCard(
                    tag = "pcp_section_4_stopncii",
                    title = appStr(R.string.pcp_stopncii_title)
                ) {
                    Text(
                        text = appStr(R.string.pcp_stopncii_body),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = appStr(
                            R.string.pcp_stopncii_partners_fmt,
                            PrivateContentResources.PARTNER_LIST_CHECKED_DATE,
                            PrivateContentResources.stopNciiParticipatingPlatforms.joinToString(", ")
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )
                    Text(
                        text = appStr(
                            R.string.pcp_stopncii_not_listed_fmt,
                            PrivateContentResources.notOnCheckedPartnerList.joinToString(", ")
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskHighOnContainer
                    )
                    Text(
                        text = appStr(R.string.pcp_browser_leave_notice),
                        style = MaterialTheme.typography.labelSmall,
                        color = SubtleLavender
                    )
                    OutlinedButton(
                        onClick = { openExternalBrowser(PrivateContentResources.STOPNCII_URL) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pcp_open_stopncii_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(appStr(R.string.pcp_open_stopncii_btn))
                    }
                }
            }

            // Section 5: Minors (Under 18) + Take It Down
            item {
                PcpCollapsibleSectionCard(
                    tag = "pcp_section_5",
                    title = appStr(R.string.pcp_sec5_title)
                ) {
                    Text(
                        text = appStr(R.string.pcp_sec5_body),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = appStr(R.string.pcp_minors_verify_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlateLavender
                    )
                    OutlinedButton(
                        onClick = { openExternalBrowser(PrivateContentResources.TAKE_IT_DOWN_URL) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pcp_open_takeitdown_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(appStr(R.string.pcp_open_takeitdown_btn))
                    }
                }
            }

            // Section 6: Search Engine Removal (Google)
            item {
                PcpCollapsibleSectionCard(
                    tag = "pcp_section_6_search",
                    title = appStr(R.string.pcp_search_removal_title)
                ) {
                    Text(
                        text = appStr(R.string.pcp_search_removal_body),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = { openExternalBrowser(PrivateContentResources.GOOGLE_REMOVAL_HELP_URL) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pcp_open_google_removal_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(appStr(R.string.pcp_open_google_removal_btn))
                    }
                }
            }

            // Section 7: Interactive Account Security Checklist
            item {
                PcpCollapsibleSectionCard(
                    tag = "pcp_section_4",
                    title = appStr(R.string.pcp_sec4_title),
                    leadingIcon = Icons.Filled.Security
                ) {
                    Text(
                        text = appStr(R.string.pcp_sec4_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )
                    accountSteps.forEachIndexed { idx, stepRes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = accountChecklistState[idx] == true,
                                onCheckedChange = { accountChecklistState[idx] = it }
                            )
                            Text(
                                text = appStr(stepRes),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Section 8: Legal & Local Help in Ethiopia (non-legal-advice disclaimer)
            item {
                PcpCollapsibleSectionCard(
                    tag = "pcp_section_8_legal",
                    title = appStr(R.string.pcp_legal_title),
                    containerColor = RiskMediumContainer,
                    titleColor = RiskMediumOnContainer,
                    leadingIcon = Icons.Filled.Info
                ) {
                    Text(
                        text = appStr(R.string.pcp_legal_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskMediumOnContainer
                    )
                    Button(
                        onClick = onOpenFindHelp,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pcp_open_help_button")
                    ) {
                        Icon(Icons.Filled.PhoneInTalk, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(appStr(R.string.pcp_open_help_btn))
                    }
                }
            }

            // Section 9: Emotional Support & Physical Safety Planning Checklist
            item {
                PcpCollapsibleSectionCard(
                    tag = "pcp_section_9_safety",
                    title = appStr(R.string.pcp_safety_plan_title)
                ) {
                    Text(
                        text = appStr(R.string.pcp_safety_plan_intro),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    safetyPlanSteps.forEachIndexed { idx, stepRes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = safetyPlanState[idx] == true,
                                onCheckedChange = { safetyPlanState[idx] = it }
                            )
                            Text(
                                text = appStr(stepRes),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onOpenEvidenceAssistant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pcp_open_evidence_button")
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(appStr(R.string.sc_btn_open_evidence))
                }
            }
        }
    }
}

@Composable
private fun PcpSectionCard(
    tag: String,
    title: String,
    body: String
) {
    PcpCollapsibleSectionCard(tag = tag, title = title) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun PcpCollapsibleSectionCard(
    tag: String,
    title: String,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    titleColor: Color = SubtleLavender,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(true) }
    val toggleDesc = appStr(
        if (expanded) R.string.pcp_section_collapse else R.string.pcp_section_expand
    )
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .testTag("pcp_toggle_$tag"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (leadingIcon != null) {
                        Icon(leadingIcon, contentDescription = null, tint = titleColor)
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = toggleDesc,
                        tint = titleColor
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}
