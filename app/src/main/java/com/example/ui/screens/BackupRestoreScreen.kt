package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.backup.PassphraseKdfManager
import com.example.backup.PassphraseStrength
import com.example.backup.RestoreMode
import com.example.data.preferences.PrivacySettingsState
import com.example.safetyhub.currentLocalDateString
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskHighOnContainer
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.RiskMediumColor
import com.example.ui.theme.SubtleLavender
import com.example.ui.viewmodel.BackupUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BackupExportIntentMode {
    SAVE_SAF,
    SHARE_SHEET
}

@Composable
fun BackupRestoreScreen(
    privacySettings: PrivacySettingsState,
    backupState: BackupUiState,
    onRegenerateSuggestion: () -> Unit,
    onSetOrChangePassphrase: (current: String?, newPass: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onPrepareRecoveryCard: () -> Unit,
    onWriteRecoveryCardUri: (Uri) -> Unit,
    onClearPendingRecoveryCard: () -> Unit,
    onWriteBackupUri: (Uri, String, (Boolean) -> Unit) -> Unit,
    onShareBackupFile: (String, (Uri) -> Unit) -> Unit,
    onInspectBackupUri: (Uri, String) -> Unit,
    onApplyRestore: (RestoreMode, () -> Unit) -> Unit,
    onClearRestorePreview: () -> Unit,
    onToggleBackupReminder: (Boolean) -> Unit,
    onSelectBackupReminderThreshold: (Int) -> Unit,
    onQuickExit: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var currentPassInput by remember { mutableStateOf("") }
    var newPassInput by remember { mutableStateOf("") }
    var confirmPassInput by remember { mutableStateOf("") }
    var understandIrrecoverable by remember { mutableStateOf(false) }
    var passphraseFeedback by remember { mutableStateOf<String?>(null) }

    var exportPassInput by remember { mutableStateOf("") }
    var pendingExportMode by remember { mutableStateOf<BackupExportIntentMode?>(null) }
    var showExportConfirmDialog by remember { mutableStateOf(false) }
    var showCloudPassphraseDialog by remember { mutableStateOf(false) }
    var pendingCloudMode by remember { mutableStateOf<BackupExportIntentMode?>(null) }
    var cloudPassInput by remember { mutableStateOf("") }

    var pendingInspectUri by remember { mutableStateOf<Uri?>(null) }
    var restorePassInput by remember { mutableStateOf("") }
    var showReplaceConfirmDialog by remember { mutableStateOf(false) }

    val validation = remember(newPassInput) { PassphraseKdfManager.validatePassphrase(newPassInput) }
    val dateStamp = remember { currentLocalDateString().replace("-", "") }

    val recoveryCardLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            onWriteRecoveryCardUri(uri)
        } else {
            onClearPendingRecoveryCard()
        }
    }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            val pass = exportPassInput
            onWriteBackupUri(uri, pass) { ok ->
                if (ok) exportPassInput = ""
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingInspectUri = uri
            restorePassInput = ""
        }
    }

    LaunchedEffect(backupState.pendingRecoveryCardText) {
        if (backupState.pendingRecoveryCardText != null) {
            recoveryCardLauncher.launch("SafeHer_Recovery_Card_$dateStamp.txt")
        }
    }

    val lastBackupFormatted = remember(privacySettings.lastBackupAtMs) {
        if (privacySettings.lastBackupAtMs <= 0L) null
        else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(privacySettings.lastBackupAtMs))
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("backup_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = appStr(R.string.btn_back))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(appStr(R.string.backup_title), style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = appStr(R.string.backup_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                    }
                    OutlinedButton(
                        onClick = onQuickExit,
                        border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("backup_quick_exit_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            tint = RiskHighOnContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(appStr(R.string.quick_exit_btn), color = RiskHighOnContainer)
                    }
                }
            }

            if (backupState.isBusy) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            // Status & Optional Off-by-Default Reminder Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.EnhancedEncryption, contentDescription = null, tint = RiskLowSafeColor)
                            Text(appStr(R.string.backup_status_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = appStr(
                                R.string.backup_last_date_fmt,
                                lastBackupFormatted ?: appStr(R.string.backup_never_label)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = SubtleLavender
                        )
                        Text(
                            text = appStr(R.string.backup_new_items_fmt, privacySettings.evidenceCountSinceBackup),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                        Text(
                            text = appStr(
                                if (privacySettings.recoveryPassphraseConfigured) R.string.backup_passphrase_set_status
                                else R.string.backup_passphrase_unset_status
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (privacySettings.recoveryPassphraseConfigured) RiskLowSafeOnContainer else SubtleLavender
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(appStr(R.string.backup_reminder_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = appStr(R.string.backup_reminder_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlateLavender
                                )
                            }
                            Switch(
                                checked = privacySettings.backupReminderEnabled,
                                onCheckedChange = onToggleBackupReminder,
                                modifier = Modifier.testTag("backup_reminder_switch")
                            )
                        }
                        if (privacySettings.backupReminderEnabled) {
                            Text(
                                text = appStr(R.string.backup_reminder_threshold_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = SubtleLavender
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(3, 5, 10).forEach { threshold ->
                                    FilterChip(
                                        selected = privacySettings.backupReminderThreshold == threshold,
                                        onClick = { onSelectBackupReminderThreshold(threshold) },
                                        label = { Text("$threshold") },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Prominent "Save to my cloud" card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_save_cloud_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = ElectricViolet)
                            Text(
                                text = appStr(R.string.backup_cloud_card_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = appStr(R.string.backup_cloud_card_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = RiskMediumColor, modifier = Modifier.size(16.dp))
                                    Text(appStr(R.string.backup_cloud_warn_1), style = MaterialTheme.typography.bodySmall, color = MutedSlateLavender)
                                }
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = RiskMediumColor, modifier = Modifier.size(16.dp))
                                    Text(appStr(R.string.backup_cloud_warn_2), style = MaterialTheme.typography.bodySmall, color = MutedSlateLavender)
                                }
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.EnhancedEncryption, contentDescription = null, tint = RiskLowSafeColor, modifier = Modifier.size(16.dp))
                                    Text(appStr(R.string.backup_cloud_warn_3), style = MaterialTheme.typography.bodySmall, color = MutedSlateLavender)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (PassphraseKdfManager.validatePassphrase(exportPassInput).isValid) {
                                        pendingExportMode = BackupExportIntentMode.SHARE_SHEET
                                        showExportConfirmDialog = true
                                    } else {
                                        cloudPassInput = exportPassInput
                                        pendingCloudMode = BackupExportIntentMode.SHARE_SHEET
                                        showCloudPassphraseDialog = true
                                    }
                                },
                                enabled = !backupState.isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("backup_cloud_share_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(appStr(R.string.backup_cloud_share_btn))
                            }
                            OutlinedButton(
                                onClick = {
                                    if (PassphraseKdfManager.validatePassphrase(exportPassInput).isValid) {
                                        pendingExportMode = BackupExportIntentMode.SAVE_SAF
                                        showExportConfirmDialog = true
                                    } else {
                                        cloudPassInput = exportPassInput
                                        pendingCloudMode = BackupExportIntentMode.SAVE_SAF
                                        showCloudPassphraseDialog = true
                                    }
                                },
                                enabled = !backupState.isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("backup_cloud_save_picker_button")
                            ) {
                                Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(appStr(R.string.backup_cloud_picker_btn))
                            }
                        }
                    }
                }
            }

            // Card 1: Recovery Passphrase Setup & Plain-Language Recovery Card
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, tint = SubtleLavender)
                            Text(
                                text = appStr(
                                    if (privacySettings.recoveryPassphraseConfigured) R.string.backup_change_passphrase_title
                                    else R.string.backup_setup_passphrase_title
                                ),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = appStr(R.string.backup_passphrase_rules),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = appStr(R.string.backup_suggested_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SubtleLavender
                                )
                                Text(
                                    text = backupState.suggestedPassphrase,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = onRegenerateSuggestion,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(appStr(R.string.backup_regen_suggestion_btn))
                                    }
                                    TextButton(
                                        onClick = {
                                            newPassInput = backupState.suggestedPassphrase
                                            confirmPassInput = backupState.suggestedPassphrase
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text(appStr(R.string.backup_use_suggestion_btn))
                                    }
                                }
                            }
                        }

                        if (privacySettings.recoveryPassphraseConfigured) {
                            OutlinedTextField(
                                value = currentPassInput,
                                onValueChange = { currentPassInput = it },
                                label = { Text(appStr(R.string.backup_current_passphrase_hint)) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backup_current_pass_input")
                            )
                        }

                        OutlinedTextField(
                            value = newPassInput,
                            onValueChange = {
                                newPassInput = it
                                passphraseFeedback = null
                            },
                            label = { Text(appStr(R.string.backup_new_passphrase_hint)) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_new_pass_input")
                        )

                        if (newPassInput.isNotEmpty()) {
                            val strengthColor = when (validation.strength) {
                                PassphraseStrength.STRONG -> RiskLowSafeColor
                                PassphraseStrength.GOOD -> ElectricViolet
                                PassphraseStrength.FAIR -> RiskMediumColor
                                PassphraseStrength.WEAK, PassphraseStrength.TOO_SHORT -> RiskHighOnContainer
                            }
                            val strengthLabel = when (validation.strength) {
                                PassphraseStrength.STRONG -> appStr(R.string.backup_strength_strong)
                                PassphraseStrength.GOOD -> appStr(R.string.backup_strength_good)
                                PassphraseStrength.FAIR -> appStr(R.string.backup_strength_fair)
                                PassphraseStrength.WEAK, PassphraseStrength.TOO_SHORT -> appStr(R.string.backup_strength_weak)
                            }
                            Text(
                                text = "$strengthLabel (${validation.length} chars, ${validation.wordCount} words)",
                                style = MaterialTheme.typography.labelMedium,
                                color = strengthColor
                            )
                        }

                        OutlinedTextField(
                            value = confirmPassInput,
                            onValueChange = {
                                confirmPassInput = it
                                passphraseFeedback = null
                            },
                            label = { Text(appStr(R.string.backup_confirm_passphrase_hint)) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_confirm_pass_input")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = understandIrrecoverable,
                                onCheckedChange = { understandIrrecoverable = it },
                                modifier = Modifier.testTag("backup_understand_checkbox")
                            )
                            Text(
                                text = appStr(R.string.backup_cannot_recover_checkbox),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (!passphraseFeedback.isNullOrBlank()) {
                            Text(
                                text = passphraseFeedback!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskHighOnContainer
                            )
                        }

                        val mismatchMsg = appStr(R.string.backup_passphrase_mismatch_error)
                        val weakMsg = appStr(R.string.backup_passphrase_weak_error)
                        val ackMsg = appStr(R.string.backup_cannot_recover_error)

                        Button(
                            onClick = {
                                when {
                                    !validation.isValid -> passphraseFeedback = weakMsg
                                    newPassInput != confirmPassInput -> passphraseFeedback = mismatchMsg
                                    !understandIrrecoverable -> passphraseFeedback = ackMsg
                                    else -> {
                                        onSetOrChangePassphrase(
                                            currentPassInput.takeIf { privacySettings.recoveryPassphraseConfigured },
                                            newPassInput
                                        ) { ok, err ->
                                            if (ok) {
                                                currentPassInput = ""
                                                newPassInput = ""
                                                confirmPassInput = ""
                                                understandIrrecoverable = false
                                                passphraseFeedback = null
                                            } else {
                                                passphraseFeedback = err
                                            }
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_save_passphrase_button")
                        ) {
                            Text(appStr(R.string.backup_save_passphrase_btn))
                        }

                        OutlinedButton(
                            onClick = onPrepareRecoveryCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_export_recovery_card_button")
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.backup_export_recovery_card_btn))
                        }
                    }
                }
            }

            // Card 2: Export Encrypted .shbak Backup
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, tint = SubtleLavender)
                            Text(appStr(R.string.backup_create_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = appStr(R.string.backup_create_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                        OutlinedTextField(
                            value = exportPassInput,
                            onValueChange = { exportPassInput = it },
                            label = { Text(appStr(R.string.backup_enter_export_passphrase)) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_export_pass_input")
                        )
                        val exportValid = PassphraseKdfManager.validatePassphrase(exportPassInput).isValid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    pendingExportMode = BackupExportIntentMode.SAVE_SAF
                                    showExportConfirmDialog = true
                                },
                                enabled = exportValid && !backupState.isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("backup_save_file_button")
                            ) {
                                Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(appStr(R.string.backup_save_to_device_btn))
                            }
                            OutlinedButton(
                                onClick = {
                                    pendingExportMode = BackupExportIntentMode.SHARE_SHEET
                                    showExportConfirmDialog = true
                                },
                                enabled = exportValid && !backupState.isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("backup_share_file_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(appStr(R.string.backup_share_sheet_btn))
                            }
                        }
                    }
                }
            }

            // Card 3: Restore from .shbak File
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, tint = SubtleLavender)
                            Text(appStr(R.string.backup_restore_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = appStr(R.string.backup_restore_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateLavender
                        )
                        OutlinedButton(
                            onClick = { openBackupLauncher.launch(arrayOf("*/*")) },
                            enabled = !backupState.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_pick_restore_file_button")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.backup_choose_file_btn))
                        }

                        if (!backupState.inspectError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = backupState.inspectError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RiskHighOnContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                )
                            }
                        }

                        val summary = backupState.inspectSummary
                        if (summary != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RiskLowSafeContainer
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Filled.Verified, contentDescription = null, tint = RiskLowSafeOnContainer, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = appStr(R.string.backup_preview_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = RiskLowSafeOnContainer
                                        )
                                    }
                                    Text(
                                        text = appStr(
                                            R.string.backup_preview_counts,
                                            summary.createdAtIso,
                                            summary.incidentCount,
                                            summary.suspectIdentityCount,
                                            summary.stalkingEntryCount,
                                            summary.evidenceCount
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RiskLowSafeOnContainer
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onApplyRestore(RestoreMode.MERGE) {} },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("backup_restore_merge_button")
                                ) {
                                    Text(appStr(R.string.backup_restore_merge_btn))
                                }
                                OutlinedButton(
                                    onClick = { showReplaceConfirmDialog = true },
                                    border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("backup_restore_replace_button")
                                ) {
                                    Text(appStr(R.string.backup_restore_replace_btn), color = RiskHighOnContainer)
                                }
                            }
                            TextButton(
                                onClick = onClearRestorePreview,
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text(appStr(R.string.btn_cancel))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportConfirmDialog && pendingExportMode != null) {
        val shareSheetTitle = appStr(R.string.backup_share_chooser_title)
        AlertDialog(
            onDismissRequest = {
                showExportConfirmDialog = false
                pendingExportMode = null
            },
            title = { Text(appStr(R.string.backup_export_confirm_title)) },
            text = { Text(appStr(R.string.backup_export_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        val mode = pendingExportMode
                        showExportConfirmDialog = false
                        pendingExportMode = null
                        if (mode == BackupExportIntentMode.SAVE_SAF) {
                            saveBackupLauncher.launch("safeher-backup-$dateStamp.shbak")
                        } else if (mode == BackupExportIntentMode.SHARE_SHEET) {
                            val pass = exportPassInput
                            onShareBackupFile(pass) { shareUri ->
                                exportPassInput = ""
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/octet-stream"
                                    putExtra(Intent.EXTRA_STREAM, shareUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, shareSheetTitle))
                            }
                        }
                    },
                    modifier = Modifier.testTag("backup_export_confirm_proceed")
                ) {
                    Text(appStr(R.string.btn_continue))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExportConfirmDialog = false
                        pendingExportMode = null
                    }
                ) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }

    val uriToInspect = pendingInspectUri
    if (uriToInspect != null) {
        AlertDialog(
            onDismissRequest = { pendingInspectUri = null },
            title = { Text(appStr(R.string.backup_unlock_file_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(appStr(R.string.backup_unlock_file_body), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = restorePassInput,
                        onValueChange = { restorePassInput = it },
                        label = { Text(appStr(R.string.backup_enter_restore_passphrase)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_restore_pass_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = uriToInspect
                        val pass = restorePassInput
                        pendingInspectUri = null
                        restorePassInput = ""
                        onInspectBackupUri(target, pass)
                    },
                    enabled = restorePassInput.isNotBlank(),
                    modifier = Modifier.testTag("backup_unlock_file_confirm")
                ) {
                    Text(appStr(R.string.backup_verify_preview_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingInspectUri = null
                        restorePassInput = ""
                    }
                ) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }

    if (showReplaceConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showReplaceConfirmDialog = false },
            title = { Text(appStr(R.string.backup_replace_confirm_title)) },
            text = { Text(appStr(R.string.backup_replace_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showReplaceConfirmDialog = false
                        onApplyRestore(RestoreMode.REPLACE) {}
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskHighColor)
                ) {
                    Text(appStr(R.string.backup_restore_replace_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirmDialog = false }) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }

    if (showCloudPassphraseDialog && pendingCloudMode != null) {
        val cloudPassValid = PassphraseKdfManager.validatePassphrase(cloudPassInput).isValid
        AlertDialog(
            onDismissRequest = {
                showCloudPassphraseDialog = false
                pendingCloudMode = null
            },
            title = { Text(appStr(R.string.backup_create_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = appStr(R.string.backup_passphrase_rules),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )
                    OutlinedTextField(
                        value = cloudPassInput,
                        onValueChange = { cloudPassInput = it },
                        label = { Text(appStr(R.string.backup_enter_export_passphrase)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_cloud_pass_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        exportPassInput = cloudPassInput
                        pendingExportMode = pendingCloudMode
                        showCloudPassphraseDialog = false
                        pendingCloudMode = null
                        showExportConfirmDialog = true
                    },
                    enabled = cloudPassValid,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier.testTag("backup_cloud_pass_confirm")
                ) {
                    Text(appStr(R.string.btn_continue))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCloudPassphraseDialog = false
                        pendingCloudMode = null
                    }
                ) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }
}
