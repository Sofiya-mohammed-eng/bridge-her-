package com.example.ui.screens

import android.content.ActivityNotFoundException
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.safetyhub.EthiopiaHelpDirectory
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElevatedNavyCard
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskMediumContainer
import com.example.ui.theme.RiskMediumOnContainer
import com.example.ui.theme.SubtleLavender

@Composable
fun FindHelpEthiopiaScreen(
    onUserMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val noDialerMsg = appStr(R.string.msg_no_dialer_app)
    val noBrowserMsg = appStr(R.string.msg_no_browser_app)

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
                            .testTag("find_help_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = appStr(R.string.btn_back)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appStr(R.string.find_help_title),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = appStr(R.string.find_help_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                    }
                }
            }

            // Immediate Crisis or Confidential Support Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = ElevatedNavyCard),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("crisis_support_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = appStr(R.string.find_help_crisis_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = appStr(R.string.find_help_crisis_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )

                        EthiopiaHelpDirectory.crisisHotlines.forEach { hotline ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("crisis_hotline_card_${hotline.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = appStr(hotline.nameRes),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (!hotline.verified) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                                                modifier = Modifier.testTag("crisis_not_verified_badge_${hotline.id}")
                                            ) {
                                                Text(
                                                    text = appStr(R.string.help_not_yet_verified),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = appStr(hotline.descriptionRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SubtleLavender
                                    )
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "${appStr(R.string.help_label_type_of_help)} ",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = SubtleLavender
                                        )
                                        Text(
                                            text = appStr(hotline.typeOfHelpRes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedSlateLavender
                                        )
                                    }
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "${appStr(R.string.help_label_languages)} ",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = SubtleLavender
                                        )
                                        Text(
                                            text = appStr(hotline.languagesRes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedSlateLavender
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Button(
                                        onClick = {
                                            try {
                                                context.startActivity(
                                                    EthiopiaHelpDirectory.buildDialIntent(hotline.phoneNumber)
                                                )
                                            } catch (_: ActivityNotFoundException) {
                                                onUserMessage(noDialerMsg)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (hotline.phoneNumber == "991") MaterialTheme.colorScheme.error else ElectricViolet
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("crisis_dial_${hotline.phoneNumber}")
                                    ) {
                                        Icon(Icons.Filled.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(appStr(hotline.dialButtonLabelRes))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Disclaimer Notice
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = RiskMediumContainer,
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
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = RiskMediumOnContainer
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = appStr(R.string.find_help_disclaimer),
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskMediumOnContainer
                            )
                            Text(
                                text = appStr(R.string.find_help_browser_notice),
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskMediumOnContainer.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            // Directory Organization Cards
            items(EthiopiaHelpDirectory.organizations, key = { it.id }) { org ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("help_org_card_${org.id}")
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
                                text = appStr(org.nameRes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!org.verified) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                                    modifier = Modifier.testTag("help_not_verified_badge_${org.id}")
                                ) {
                                    Text(
                                        text = appStr(R.string.help_not_yet_verified),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = appStr(org.descriptionRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = SubtleLavender
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "${appStr(R.string.help_label_type_of_help)} ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = SubtleLavender
                            )
                            Text(
                                text = appStr(org.typeOfHelpRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender
                            )
                        }
                        org.languagesRes?.let { langRes ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "${appStr(R.string.help_label_languages)} ",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = SubtleLavender
                                )
                                Text(
                                    text = appStr(langRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                        }
                        org.howToPrepareRes?.let { prepRes ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = appStr(R.string.help_label_how_to_prepare),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = SubtleLavender
                                )
                                Text(
                                    text = appStr(prepRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                        }
                        org.contactNoteRes?.let { noteRes ->
                            Text(
                                text = appStr(noteRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (org.phoneNumber.isNullOrBlank() && org.linkedHotline != null)
                                    RiskMediumOnContainer else RiskLowSafeColor
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!org.phoneNumber.isNullOrBlank()) {
                                Button(
                                    onClick = {
                                        try {
                                            context.startActivity(
                                                EthiopiaHelpDirectory.buildDialIntent(org.phoneNumber)
                                            )
                                        } catch (_: ActivityNotFoundException) {
                                            onUserMessage(noDialerMsg)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("help_dial_${org.id}")
                                ) {
                                    Icon(Icons.Filled.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(appStr(R.string.find_help_dial_btn, org.phoneNumber))
                                }
                            } else if (!org.linkedHotline.isNullOrBlank()) {
                                Button(
                                    onClick = {
                                        try {
                                            context.startActivity(
                                                EthiopiaHelpDirectory.buildDialIntent(org.linkedHotline)
                                            )
                                        } catch (_: ActivityNotFoundException) {
                                            onUserMessage(noDialerMsg)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("help_dial_linked_${org.id}")
                                ) {
                                    Icon(Icons.Filled.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(appStr(org.linkedHotlineDialLabelRes ?: R.string.find_help_dial_btn, org.linkedHotline))
                                }
                            }
                            if (!org.websiteUrl.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            context.startActivity(
                                                EthiopiaHelpDirectory.buildBrowserIntent(org.websiteUrl)
                                            )
                                        } catch (_: ActivityNotFoundException) {
                                            onUserMessage(noBrowserMsg)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("help_web_${org.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(appStr(R.string.find_help_website_btn))
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = ElevatedNavyCard),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = appStr(R.string.find_help_prepare_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = SubtleLavender
                        )
                        EthiopiaHelpDirectory.prepareBeforeReportingSteps.forEach { stepRes ->
                            Text(
                                text = appStr(stepRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = ElevatedNavyCard),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = appStr(R.string.find_help_steps_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = SubtleLavender
                        )
                        EthiopiaHelpDirectory.reportingSteps.forEach { stepRes ->
                            Text(
                                text = appStr(stepRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender
                            )
                        }
                    }
                }
            }
        }
    }
}
