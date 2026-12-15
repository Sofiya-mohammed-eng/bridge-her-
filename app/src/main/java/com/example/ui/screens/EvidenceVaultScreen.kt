package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.data.local.EvidenceRecordEntity
import com.example.data.preferences.PrivacySettingsState
import com.example.evidence.DecryptedEvidenceView
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricAvailability
import com.example.ui.components.RiskLevelBadge
import com.example.ui.i18n.appStr
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MutedSlateLavender
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskHighOnContainer
import com.example.ui.theme.RiskLowSafeColor
import com.example.ui.theme.RiskLowSafeContainer
import com.example.ui.theme.RiskLowSafeOnContainer
import com.example.ui.theme.SubtleLavender
import com.example.ui.viewmodel.VaultUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun EvidenceVaultScreen(
    privacySettings: PrivacySettingsState,
    vaultState: VaultUiState,
    evidenceList: List<EvidenceRecordEntity>,
    isKeystoreActive: Boolean,
    onSetupPin: (String) -> Unit,
    onUnlockWithPin: (String) -> Unit,
    onUnlockViaBiometric: () -> Unit,
    onLockVault: () -> Unit,
    onSearchChange: (String) -> Unit,
    onCategoryFilterChange: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onCloseDetail: () -> Unit,
    onAttachScreenshot: (String, Uri) -> Unit,
    onPrepareExport: (String) -> Unit,
    onConfirmExportUri: (Uri) -> Unit,
    onCancelExport: () -> Unit,
    onDeleteEvidence: (String) -> Unit,
    onOpenBackupRestore: () -> Unit = {},
    onQuickExit: () -> Unit = {},
    isSettingsLoaded: Boolean = true,
    onAddManualEvidence: (
        sourceAppName: String,
        senderInfo: String,
        category: String,
        messageText: String,
        userNotes: String,
        attachmentUri: Uri?,
        onDone: (Boolean) -> Unit
    ) -> Unit = { _, _, _, _, _, _, onDone -> onDone(false) },
    onRetryKeystoreCheck: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var biometricStatus by remember { mutableStateOf(BiometricAvailability.UNAVAILABLE) }
    var biometricMessage by remember(vaultState.isUnlocked) { mutableStateOf<String?>(null) }

    LaunchedEffect(context) {
        biometricStatus = withContext(Dispatchers.Default) {
            BiometricAuthHelper.checkAvailability(context)
        }
    }

    val biometricTitle = appStr(R.string.vault_biometric_title)
    val biometricSubtitle = appStr(R.string.vault_biometric_subtitle)
    val biometricUsePinText = appStr(R.string.vault_use_pin_btn)
    val biometricFailedText = appStr(R.string.vault_biometric_failed_msg)
    val biometricUnavailableText = appStr(R.string.vault_biometric_unavailable_msg)

    if (!vaultState.isUnlocked) {
        VaultLockGate(
            isSettingsLoaded = isSettingsLoaded,
            hasPinConfigured = privacySettings.hasVaultPinConfigured,
            biometricEnabled = privacySettings.biometricLockEnabled,
            biometricAvailable = biometricStatus == BiometricAvailability.AVAILABLE && activity != null,
            pinError = vaultState.pinError,
            biometricError = biometricMessage,
            lockoutRemainingSeconds = vaultState.lockoutRemainingSeconds,
            onSetupPin = onSetupPin,
            onUnlockWithPin = onUnlockWithPin,
            onRequestBiometric = {
                if (activity != null) {
                    biometricMessage = null
                    BiometricAuthHelper.authenticate(
                        activity = activity,
                        title = biometricTitle,
                        subtitle = biometricSubtitle,
                        negativeButtonText = biometricUsePinText,
                        mismatchMessage = biometricFailedText,
                        unavailableMessage = biometricUnavailableText,
                        onSuccess = {
                            biometricMessage = null
                            onUnlockViaBiometric()
                        },
                        onError = { msg ->
                            if (msg.isNotBlank() && msg != biometricUsePinText) {
                                biometricMessage = msg
                            }
                        }
                    )
                } else {
                    biometricMessage = biometricUnavailableText
                }
            },
            onQuickExit = onQuickExit
        )
        return
    }

    var showAddEvidenceDialog by remember { mutableStateOf(false) }

    val categories = listOf("ALL", "Blackmail", "Threat", "Harassment", "Stalking", "Sexual", "Coercion")

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            onConfirmExportUri(uri)
        } else {
            onCancelExport()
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appStr(R.string.vault_title),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = if (isKeystoreActive) {
                                appStr(R.string.vault_subtitle_keystore)
                            } else {
                                appStr(R.string.vault_subtitle_local)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskLowSafeOnContainer
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenBackupRestore,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_backup_button")
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(appStr(R.string.backup_short_btn))
                        }
                        OutlinedButton(
                            onClick = onLockVault,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_lock_button")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(appStr(R.string.vault_lock_btn))
                        }
                        OutlinedButton(
                            onClick = onQuickExit,
                            border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_quick_exit_button")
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
            }

            item {
                val lastBackupFormatted = remember(privacySettings.lastBackupAtMs) {
                    if (privacySettings.lastBackupAtMs <= 0L) null
                    else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(privacySettings.lastBackupAtMs))
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = appStr(
                            R.string.vault_last_backup_fmt,
                            lastBackupFormatted ?: appStr(R.string.backup_never_label)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = SubtleLavender,
                        modifier = Modifier.testTag("vault_last_backup_text")
                    )
                    if (privacySettings.evidenceCountSinceBackup >= 5) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_backup_reminder_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Backup,
                                    contentDescription = null,
                                    tint = ElectricViolet,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = appStr(R.string.vault_backup_reminder_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = appStr(R.string.vault_backup_reminder_body, privacySettings.evidenceCountSinceBackup),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedSlateLavender
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenBackupRestore,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("vault_reminder_open_backup_btn")
                                ) {
                                    Text(appStr(R.string.vault_open_backup_btn))
                                }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = vaultState.searchQuery,
                    onValueChange = onSearchChange,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    label = { Text(appStr(R.string.vault_search_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_search_input")
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { cat ->
                        val chipLabel = if (cat == "ALL") appStr(R.string.filter_all) else cat
                        FilterChip(
                            selected = vaultState.selectedCategoryFilter == cat,
                            onClick = { onCategoryFilterChange(cat) },
                            label = { Text(chipLabel) },
                            modifier = Modifier.testTag("vault_filter_$cat")
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = { showAddEvidenceDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("vault_add_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(appStr(R.string.vault_add_manual_btn))
                }
            }

            if (vaultState.isLoading || vaultState.detailLoading) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_loading_bar")
                    )
                }
            }

            if (!vaultState.errorMessage.isNullOrBlank()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)),
                        border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.65f)),
                        modifier = Modifier.testTag("vault_error_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = RiskHighOnContainer)
                                Text(
                                    text = appStr(R.string.vault_decrypt_error_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RiskHighOnContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = vaultState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = appStr(R.string.error_keystore_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlateLavender
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onRetryKeystoreCheck,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("vault_retry_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(appStr(R.string.btn_retry))
                                }
                                OutlinedButton(
                                    onClick = onLockVault,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(appStr(R.string.vault_lock_btn))
                                }
                            }
                        }
                    }
                }
            }

            if (evidenceList.isEmpty()) {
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
                                imageVector = Icons.Filled.EnhancedEncryption,
                                contentDescription = null,
                                tint = SubtleLavender,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = appStr(R.string.vault_empty_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = appStr(R.string.vault_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender
                            )
                        }
                    }
                }
            } else {
                items(evidenceList, key = { it.id }) { record ->
                    val timeStr = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault())
                        .format(Date(record.createdAt))
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDetail(record.id) }
                            .testTag("vault_record_${record.id}"),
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
                                Text(
                                    text = record.referenceNumber,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SubtleLavender,
                                    fontWeight = FontWeight.Bold
                                )
                                RiskLevelBadge(riskLevel = record.riskLevel)
                            }
                            Text(
                                text = "${record.category} • ${record.sourceAppName}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = appStr(R.string.vault_sender_format, record.senderInfo),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlateLavender
                            )
                            Text(
                                text = record.summaryText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "SHA-256: ${record.sha256IntegrityHash.take(14)}...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskLowSafeOnContainer
                                )
                                Text(
                                    text = timeStr,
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

    // Decrypted Evidence Detail Dialog
    val detail = vaultState.selectedEvidence
    if (detail != null) {
        EvidenceDetailDialog(
            detail = detail,
            onAttachScreenshot = { uri -> onAttachScreenshot(detail.record.id, uri) },
            onRequestExport = { onPrepareExport(detail.record.id) },
            onDelete = { onDeleteEvidence(detail.record.id) },
            onDismiss = onCloseDetail
        )
    }

    // Explicit User Confirmation before Export
    if (vaultState.pendingExportReport != null && detail != null) {
        AlertDialog(
            onDismissRequest = onCancelExport,
            icon = { Icon(Icons.Filled.Download, contentDescription = null, tint = ElectricViolet) },
            title = { Text(appStr(R.string.vault_export_confirm_title)) },
            text = {
                Text(appStr(R.string.vault_export_confirm_body, detail.record.referenceNumber))
            },
            confirmButton = {
                Button(
                    onClick = {
                        exportDocumentLauncher.launch("${detail.record.referenceNumber}_evidence.txt")
                    },
                    modifier = Modifier.testTag("confirm_export_button")
                ) {
                    Text(appStr(R.string.vault_choose_save_location))
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelExport) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }

    if (showAddEvidenceDialog) {
        AddManualVaultEvidenceDialog(
            isBusy = vaultState.isLoading,
            onSave = { sourceApp, sender, category, msg, notes, uri ->
                onAddManualEvidence(sourceApp, sender, category, msg, notes, uri) { saved ->
                    if (saved) showAddEvidenceDialog = false
                }
            },
            onDismiss = { showAddEvidenceDialog = false }
        )
    }
}

@Composable
private fun VaultLockGate(
    isSettingsLoaded: Boolean,
    hasPinConfigured: Boolean,
    biometricEnabled: Boolean,
    biometricAvailable: Boolean,
    pinError: String?,
    biometricError: String?,
    lockoutRemainingSeconds: Int,
    onSetupPin: (String) -> Unit,
    onUnlockWithPin: (String) -> Unit,
    onRequestBiometric: () -> Unit,
    onQuickExit: () -> Unit = {}
) {
    var pinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val minErrorText = appStr(R.string.vault_pin_min_error)
    val mismatchErrorText = appStr(R.string.vault_pin_mismatch_error)
    val isLockedOut = hasPinConfigured && lockoutRemainingSeconds > 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 460.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!isSettingsLoaded) {
                    CircularProgressIndicator(
                        color = ElectricViolet,
                        modifier = Modifier.testTag("vault_settings_loading_indicator")
                    )
                    Text(
                        text = appStr(R.string.state_loading_data),
                        style = MaterialTheme.typography.titleSmall,
                        color = SubtleLavender
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = appStr(R.string.vault_unlock_title),
                        tint = SubtleLavender,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = appStr(if (hasPinConfigured) R.string.vault_unlock_title else R.string.vault_create_pin_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = appStr(if (hasPinConfigured) R.string.vault_unlock_desc else R.string.vault_create_pin_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlateLavender
                    )

                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pinInput = it },
                        label = { Text(appStr(if (hasPinConfigured) R.string.vault_enter_pin_hint else R.string.vault_new_pin_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_pin_input")
                    )

                    if (!hasPinConfigured) {
                        OutlinedTextField(
                            value = confirmPinInput,
                            onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) confirmPinInput = it },
                            label = { Text(appStr(R.string.vault_confirm_pin_hint)) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_pin_confirm_input")
                        )
                    }

                    val errorMsg = localError ?: pinError ?: biometricError
                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = RiskHighOnContainer,
                            modifier = Modifier.testTag("vault_pin_error_text")
                        )
                    }

                    Button(
                        onClick = {
                            localError = null
                            if (hasPinConfigured) {
                                onUnlockWithPin(pinInput)
                            } else {
                                when {
                                    pinInput.length < 4 -> localError = minErrorText
                                    pinInput != confirmPinInput -> localError = mismatchErrorText
                                    else -> onSetupPin(pinInput)
                                }
                            }
                        },
                        enabled = !isLockedOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("vault_unlock_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                    ) {
                        Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(appStr(if (hasPinConfigured) R.string.vault_unlock_btn else R.string.vault_set_pin_btn))
                    }

                    if (hasPinConfigured && biometricEnabled && biometricAvailable && !isLockedOut) {
                        OutlinedButton(
                            onClick = onRequestBiometric,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("vault_biometric_button")
                        ) {
                            Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(appStr(R.string.vault_biometric_btn))
                        }
                    }
                }

                OutlinedButton(
                    onClick = onQuickExit,
                    border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("vault_gate_quick_exit_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ExitToApp,
                        contentDescription = null,
                        tint = RiskHighOnContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(appStr(R.string.quick_exit_btn), color = RiskHighOnContainer)
                }
            }
        }
    }
}

@Composable
private fun AddManualVaultEvidenceDialog(
    isBusy: Boolean,
    onSave: (
        sourceAppName: String,
        senderInfo: String,
        category: String,
        messageText: String,
        userNotes: String,
        attachmentUri: Uri?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var sourceApp by remember { mutableStateOf("") }
    var senderInfo by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Harassment") }
    var messageText by remember { mutableStateOf("") }
    var userNotes by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<Uri?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val requiredMsg = appStr(R.string.vault_field_required_msg)
    val categories = listOf("Harassment", "Blackmail", "Threat", "Stalking", "Sexual", "Coercion")

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) attachmentUri = uri
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = appStr(R.string.vault_add_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.testTag("vault_add_dialog_title")
                )

                OutlinedTextField(
                    value = sourceApp,
                    onValueChange = { sourceApp = it },
                    label = { Text(appStr(R.string.vault_field_source_app)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_add_source_input")
                )

                OutlinedTextField(
                    value = senderInfo,
                    onValueChange = { senderInfo = it },
                    label = { Text(appStr(R.string.vault_field_sender)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_add_sender_input")
                )

                Text(
                    text = appStr(R.string.vault_field_category),
                    style = MaterialTheme.typography.labelLarge,
                    color = SubtleLavender
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                OutlinedTextField(
                    value = messageText,
                    onValueChange = { messageText = it },
                    label = { Text(appStr(R.string.vault_field_message)) },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_add_message_input")
                )

                OutlinedTextField(
                    value = userNotes,
                    onValueChange = { userNotes = it },
                    label = { Text(appStr(R.string.vault_field_notes)) },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_add_notes_input")
                )

                OutlinedButton(
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (attachmentUri == null) {
                            appStr(R.string.vault_attach_screenshot)
                        } else {
                            appStr(R.string.evidence_screenshot_attached)
                        }
                    )
                }

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskHighOnContainer
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vault_add_cancel_button")
                    ) {
                        Text(appStr(R.string.btn_cancel))
                    }
                    Button(
                        onClick = {
                            if (sourceApp.isBlank() || messageText.isBlank()) {
                                validationError = requiredMsg
                            } else {
                                validationError = null
                                onSave(sourceApp, senderInfo, category, messageText, userNotes, attachmentUri)
                            }
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vault_add_save_button")
                    ) {
                        Text(appStr(R.string.btn_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun EvidenceDetailDialog(
    detail: DecryptedEvidenceView,
    onAttachScreenshot: (Uri) -> Unit,
    onRequestExport: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }

    val attachPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAttachScreenshot(uri)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = detail.record.referenceNumber,
                            style = MaterialTheme.typography.titleMedium,
                            color = SubtleLavender
                        )
                        Text(
                            text = detail.payload.createdAtIso,
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlateLavender
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (detail.integrityVerified) RiskLowSafeContainer else MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (detail.integrityVerified) Icons.Filled.Verified else Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (detail.integrityVerified) RiskLowSafeOnContainer else RiskHighOnContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = appStr(if (detail.integrityVerified) R.string.vault_hash_verified else R.string.vault_hash_mismatch),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (detail.integrityVerified) RiskLowSafeOnContainer else RiskHighOnContainer
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "${detail.payload.sourceAppName} • ${detail.payload.senderInfo}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SubtleLavender
                )
                Text(
                    text = "${detail.payload.threatCategory} (${detail.payload.riskLevel})",
                    style = MaterialTheme.typography.titleSmall
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Text(
                        text = detail.payload.messageText.ifBlank { "(Media)" },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }

                Text(
                    text = detail.payload.aiExplanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlateLavender
                )

                if (detail.payload.userNotes.isNotBlank()) {
                    Text(
                        text = detail.payload.userNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = SubtleLavender
                    )
                }

                Text(
                    text = "SHA-256: ${detail.record.sha256IntegrityHash}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSlateLavender
                )

                if (detail.attachmentBytes != null) {
                    Text(
                        text = "${detail.attachmentBytes.size / 1024} KB • ${detail.record.attachmentMimeType ?: "media"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = RiskLowSafeOnContainer
                    )
                }

                OutlinedButton(
                    onClick = {
                        attachPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("attach_screenshot_button")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(appStr(R.string.vault_attach_screenshot))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRequestExport,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_evidence_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(appStr(R.string.btn_export))
                    }
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("delete_evidence_button"),
                        border = BorderStroke(1.dp, RiskHighColor.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = RiskHighOnContainer, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(appStr(R.string.btn_delete), color = RiskHighOnContainer)
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(appStr(R.string.btn_close))
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(appStr(R.string.vault_delete_title)) },
            text = { Text(appStr(R.string.vault_delete_body, detail.record.referenceNumber)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskHighColor)
                ) {
                    Text(appStr(R.string.vault_delete_permanently))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(appStr(R.string.btn_cancel))
                }
            }
        )
    }
}
