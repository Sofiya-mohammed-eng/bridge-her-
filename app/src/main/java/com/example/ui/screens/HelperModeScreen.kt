package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.SubtleLavender

/**
 * Calm setup checklist for a trusted helper (friend, family member, or counselor)
 * helping configure SafeHer on the user's phone without exposing Alerts, Vault, or Incidents.
 */
@Composable
fun HelperModeScreen(
    onOpenGuidedSetup: () -> Unit,
    onTestProtection: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val steps = listOf(
        appStr(R.string.helper_step_1_title) to appStr(R.string.helper_step_1_body),
        appStr(R.string.helper_step_2_title) to appStr(R.string.helper_step_2_body),
        appStr(R.string.helper_step_3_title) to appStr(R.string.helper_step_3_body),
        appStr(R.string.helper_step_4_title) to appStr(R.string.helper_step_4_body)
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("helper_mode_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = appStr(R.string.btn_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appStr(R.string.helper_mode_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = appStr(R.string.helper_mode_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = RiskLowSafeContainer,
                border = BorderStroke(1.dp, RiskLowSafeColor.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = RiskLowSafeOnContainer
                    )
                    Text(
                        text = appStr(R.string.helper_mode_privacy_guard),
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskLowSafeOnContainer
                    )
                }
            }

            steps.forEachIndexed { index, (title, body) ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${index + 1}. $title",
                            style = MaterialTheme.typography.titleSmall,
                            color = SubtleLavender,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                    }
                }
            }

            Button(
                onClick = onOpenGuidedSetup,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("helper_mode_open_wizard_button")
            ) {
                Icon(Icons.Filled.Checklist, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(appStr(R.string.helper_mode_start_setup_btn), fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onTestProtection,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("helper_mode_test_protection_button")
            ) {
                Icon(Icons.Filled.Shield, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(appStr(R.string.test_protection_btn))
            }

            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("helper_mode_done_button")
            ) {
                Icon(Icons.Filled.VerifiedUser, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(appStr(R.string.btn_done))
            }
        }
    }
}
