package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.core.content.FileProvider
import com.example.AppContainer
import com.example.R
import com.example.agent.BlockActionPlan
import com.example.agent.PermissionStatusSnapshot
import com.example.ai.TextThreatResult
import com.example.backup.BackupInspectResult
import com.example.backup.BackupPreviewSummary
import com.example.backup.PassphraseKdfManager
import com.example.backup.RestoreMode
import com.example.data.local.AllowListEntryEntity
import com.example.data.local.AppIntegrationEntity
import com.example.data.local.EvidenceRecordEntity
import com.example.data.local.ProtectionHealthEventEntity
import com.example.data.local.SecurityAlertEntity
import com.example.data.preferences.PrivacySettingsState
import com.example.evidence.DecryptedEvidenceView
import com.example.evidence.EvidenceDecryptOutcome
import com.example.media.MediaAnalysisResult
import com.example.media.ScanMediaType
import com.example.safetyhub.AttachmentKind
import com.example.safetyhub.ChatExportCheckOutcome
import com.example.safetyhub.IncidentAssistantRepository
import com.example.safetyhub.IncidentCategory
import com.example.safetyhub.IncidentDraftInput
import com.example.safetyhub.IncidentPdfExporter
import com.example.safetyhub.IncidentPlatform
import com.example.safetyhub.IncidentPrefillDraft
import com.example.safetyhub.IncidentRecordView
import com.example.safetyhub.IncidentTimelineGroup
import com.example.safetyhub.PendingAttachmentDraft
import com.example.safetyhub.PlatformEvidenceGuide
import com.example.safetyhub.ScreenshotCheckOutcome
import com.example.safetyhub.StalkingPatternAnalyzer
import com.example.safetyhub.StalkingPatternSummary
import com.example.safetyhub.StalkingTrackerEntryView
import com.example.safetyhub.TimelinePatternSummary
import com.example.safetyhub.VideoCheckOutcome
import com.example.safetyhub.currentLocalDateString
import com.example.safetyhub.currentLocalTimeString
import com.example.security.AppDisguisePreset
import com.example.security.CamouflageConfig
import com.example.security.CrashGuardHandler
import com.example.security.DiagnosticLogEntry
import com.example.security.DiagnosticsLogger
import com.example.security.DisguiseModeManager
import com.example.security.HabitWithStreakView
import com.example.security.PinLockoutPolicy
import com.example.security.PinSecurityManager
import com.example.service.AlertNotificationHelper
import com.example.service.SafeHerAccessibilityService
import com.example.ui.i18n.createLocalizedContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class VaultUiState(
    val isUnlocked: Boolean = false,
    val isLoading: Boolean = false,
    val detailLoading: Boolean = false,
    val searchQuery: String = "",
    val selectedCategoryFilter: String = "ALL",
    val pinError: String? = null,
    val errorMessage: String? = null,
    val failedPinAttempts: Int = 0,
    val lockoutRemainingSeconds: Int = 0,
    val selectedEvidence: DecryptedEvidenceView? = null,
    val pendingExportReport: String? = null,
    val statusMessage: String? = null
)

data class IncidentsUiState(
    val isLoading: Boolean = true,
    val items: List<IncidentRecordView> = emptyList(),
    val failedDecryptCount: Int = 0,
    val errorMessage: String? = null
)

data class BackupUiState(
    val suggestedPassphrase: String = PassphraseKdfManager.suggestWordsPassphrase(),
    val pendingRecoveryCardText: String? = null,
    val inspectSummary: BackupPreviewSummary? = null,
    val inspectError: String? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null
)

class SafeHerViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    private val _isSettingsLoaded = MutableStateFlow(false)
    val isSettingsLoaded: StateFlow<Boolean> = _isSettingsLoaded.asStateFlow()

    val privacySettings: StateFlow<PrivacySettingsState> =
        container.privacyPreferencesRepository.settingsFlow
            .onEach { _isSettingsLoaded.value = true }
            .stateIn(viewModelScope, SharingStarted.Eagerly, PrivacySettingsState())

    val habitsWithStreaks: StateFlow<List<HabitWithStreakView>> =
        container.habitStreakRepository.observeHabitsWithStreaks()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isCamouflageUnlocked = MutableStateFlow(false)
    val isCamouflageUnlocked: StateFlow<Boolean> = _isCamouflageUnlocked.asStateFlow()

    val alerts: StateFlow<List<SecurityAlertEntity>> =
        container.protectionAgentController.observeAlerts()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val evidenceRecords: StateFlow<List<EvidenceRecordEntity>> =
        container.evidenceVaultRepository.observeAllEvidence()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val integrations: StateFlow<List<AppIntegrationEntity>> =
        container.protectionAgentController.observeIntegrations()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allowListEntries: StateFlow<List<AllowListEntryEntity>> =
        container.protectionAgentController.observeAllowList()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val healthEvents: StateFlow<List<ProtectionHealthEventEntity>> =
        container.protectionAgentController.observeHealthEvents()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _permissionSnapshot = MutableStateFlow(PermissionStatusSnapshot())
    val permissionSnapshot: StateFlow<PermissionStatusSnapshot> = _permissionSnapshot.asStateFlow()

    private val _isKeystoreActive = MutableStateFlow(false)
    val isKeystoreActiveState: StateFlow<Boolean> = _isKeystoreActive.asStateFlow()

    private val _diagnosticLogs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val diagnosticLogs: StateFlow<List<DiagnosticLogEntry>> = _diagnosticLogs.asStateFlow()

    private val _diagnosticsLoading = MutableStateFlow(true)
    val diagnosticsLoading: StateFlow<Boolean> = _diagnosticsLoading.asStateFlow()

    private val _vaultState = MutableStateFlow(VaultUiState())
    val vaultState: StateFlow<VaultUiState> = _vaultState.asStateFlow()

    private var lockoutUntilEpochMs: Long = 0L
    private var lockoutCountdownJob: Job? = null

    private val _activeWarningAlert = MutableStateFlow<SecurityAlertEntity?>(null)
    val activeWarningAlert: StateFlow<SecurityAlertEntity?> = _activeWarningAlert.asStateFlow()

    private val _activeWarningMediaUri = MutableStateFlow<Uri?>(null)
    val activeWarningMediaUri: StateFlow<Uri?> = _activeWarningMediaUri.asStateFlow()

    private val _blockGuideAppPackage = MutableStateFlow<String?>(null)
    val blockGuideAppPackage: StateFlow<String?> = _blockGuideAppPackage.asStateFlow()

    private val _blockGuidePlan = MutableStateFlow<BlockActionPlan?>(null)
    val blockGuidePlan: StateFlow<BlockActionPlan?> = _blockGuidePlan.asStateFlow()

    private val _pendingCrashReport = MutableStateFlow<String?>(null)
    val pendingCrashReport: StateFlow<String?> = _pendingCrashReport.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    // --- Safety Hub: Evidence Assistant & Cyberstalking Tracker ---
    private val _incidentsUiState = MutableStateFlow(IncidentsUiState())
    val incidentsUiState: StateFlow<IncidentsUiState> = _incidentsUiState.asStateFlow()
    private var incidentsObserveJob: Job? = null

    val incidents: StateFlow<List<IncidentRecordView>> =
        incidentsUiState
            .map { it.items }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val incidentTimelineGroups: StateFlow<List<IncidentTimelineGroup>> =
        incidents
            .map { PlatformEvidenceGuide.groupAndEvaluate(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val timelinePatternSummary: StateFlow<TimelinePatternSummary> =
        incidentTimelineGroups
            .map { PlatformEvidenceGuide.evaluateOverallPattern(it) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                TimelinePatternSummary(patternDetected = false, maxMatchingCount = 0)
            )

    private val _requestedEvidenceTab = MutableStateFlow(0)
    val requestedEvidenceTab: StateFlow<Int> = _requestedEvidenceTab.asStateFlow()

    val stalkingEntries: StateFlow<List<StalkingTrackerEntryView>> =
        container.stalkingTrackerRepository.observeAllEntries()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stalkingPatternSummary: StateFlow<StalkingPatternSummary> =
        stalkingEntries
            .map { StalkingPatternAnalyzer.evaluate(it) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                StalkingPatternSummary(
                    patternDetected = false,
                    matchingCount = 0,
                    windowDays = StalkingPatternAnalyzer.PATTERN_WINDOW_DAYS,
                    matchedIdentifier = null
                )
            )

    private val _isIncidentFormOpen = MutableStateFlow(false)
    val isIncidentFormOpen: StateFlow<Boolean> = _isIncidentFormOpen.asStateFlow()

    private val _incidentFormDraft = MutableStateFlow<IncidentPrefillDraft?>(null)
    val incidentFormDraft: StateFlow<IncidentPrefillDraft?> = _incidentFormDraft.asStateFlow()

    private val _editingIncident = MutableStateFlow<IncidentRecordView?>(null)
    val editingIncident: StateFlow<IncidentRecordView?> = _editingIncident.asStateFlow()

    private val _screenshotBlockReason = MutableStateFlow<String?>(null)
    val screenshotBlockReason: StateFlow<String?> = _screenshotBlockReason.asStateFlow()

    private val _pendingPdfExport = MutableStateFlow(false)
    val pendingPdfExport: StateFlow<Boolean> = _pendingPdfExport.asStateFlow()

    private val _showPostSaveSupportDialog = MutableStateFlow(false)
    val showPostSaveSupportDialog: StateFlow<Boolean> = _showPostSaveSupportDialog.asStateFlow()

    private val _backupState = MutableStateFlow(BackupUiState())
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    private var pendingInspectResult: BackupInspectResult.Success? = null

    private fun locStr(@StringRes id: Int, vararg args: Any): String {
        val ctx = createLocalizedContext(appContext, privacySettings.value.selectedLanguage)
        return if (args.isEmpty()) ctx.getString(id) else ctx.getString(id, *args)
    }

    val filteredEvidence: StateFlow<List<EvidenceRecordEntity>> = combine(
        evidenceRecords,
        _vaultState
    ) { records, state ->
        records.filter { rec ->
            val matchesCategory = state.selectedCategoryFilter == "ALL" ||
                rec.category.contains(state.selectedCategoryFilter, ignoreCase = true)
            val query = state.searchQuery.trim()
            val matchesQuery = query.isEmpty() ||
                rec.referenceNumber.contains(query, ignoreCase = true) ||
                rec.sourceAppName.contains(query, ignoreCase = true) ||
                rec.senderInfo.contains(query, ignoreCase = true) ||
                rec.summaryText.contains(query, ignoreCase = true) ||
                rec.category.contains(query, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshPermissions()
        refreshKeystoreStatusAsync()
        refreshDiagnostics()
        loadPendingCrashAsync()
        loadIncidents()
    }

    private fun refreshKeystoreStatusAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            val active = runCatching { container.evidenceVaultRepository.isKeystoreActive() }.getOrDefault(false)
            val ksErr = runCatching { container.evidenceVaultRepository.getKeystoreError() }.getOrNull()
                ?.let { it.message ?: it::class.java.simpleName }
            _isKeystoreActive.value = active
            if (!ksErr.isNullOrBlank()) {
                _vaultState.update { it.copy(errorMessage = it.errorMessage ?: ksErr) }
            }
        }
    }

    private fun loadPendingCrashAsync() {
        val crash = runCatching {
            CrashGuardHandler.readPendingCrash(appContext)?.let { "${it.exceptionType}: ${it.summary}" }
        }.getOrNull()
        _pendingCrashReport.value = crash
    }

    fun retryLoadIncidents() {
        loadIncidents()
    }

    private fun loadIncidents() {
        incidentsObserveJob?.cancel()
        _incidentsUiState.update { it.copy(isLoading = true, errorMessage = null) }
        incidentsObserveJob = viewModelScope.launch {
            container.incidentAssistantRepository.observeIncidentsWithStatus()
                .catch { err ->
                    DiagnosticsLogger.logError(appContext, "EvidenceAssistant", err)
                    _incidentsUiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: locStr(R.string.evidence_load_error_title)
                        )
                    }
                }
                .collect { res: IncidentAssistantRepository.IncidentsLoadResult ->
                    _incidentsUiState.value = IncidentsUiState(
                        isLoading = false,
                        items = res.items,
                        failedDecryptCount = res.failedCount,
                        errorMessage = if (res.items.isEmpty() && res.failedCount > 0) {
                            res.lastError?.message ?: locStr(R.string.evidence_load_error_title)
                        } else {
                            null
                        }
                    )
                }
        }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            _diagnosticsLoading.value = true
            val logs = withContext(Dispatchers.IO) {
                runCatching { DiagnosticsLogger.getLogs(appContext) }.getOrDefault(emptyList())
            }
            _diagnosticLogs.value = logs
            _diagnosticsLoading.value = false
        }
    }

    fun onDiagnosticsLogsCopied() {
        _snackbarMessage.value = locStr(R.string.msg_logs_copied)
    }

    fun clearDiagnostics() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { DiagnosticsLogger.clearLogs(appContext) }
            }
            _diagnosticLogs.value = emptyList()
            _snackbarMessage.value = locStr(R.string.msg_logs_cleared)
        }
    }

    fun refreshPermissions() {
        viewModelScope.launch(Dispatchers.IO) {
            val snap = runCatching {
                container.protectionAgentController.getPermissionSnapshot()
            }.getOrNull() ?: return@launch
            _permissionSnapshot.value = snap
        }
    }

    fun dismissCrashRecovery() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { CrashGuardHandler.clearPendingCrash(appContext) }
        }
        _pendingCrashReport.value = null
    }

    fun toggleProtectionAgent(enabled: Boolean) {
        viewModelScope.launch {
            container.protectionAgentController.setProtectionEnabled(enabled)
            refreshPermissions()
            _snackbarMessage.value = if (enabled) {
                locStr(R.string.msg_protection_enabled)
            } else {
                locStr(R.string.msg_protection_paused)
            }
        }
    }

    fun pauseProtectionOneHour() {
        viewModelScope.launch {
            container.privacyPreferencesRepository.pauseProtectionForOneHour()
            container.protectionAgentController.syncBackgroundServiceState()
            refreshPermissions()
            _snackbarMessage.value = locStr(R.string.msg_protection_paused_1h)
        }
    }

    fun resumeProtectionFromPause() {
        viewModelScope.launch {
            container.privacyPreferencesRepository.resumeProtectionFromPause()
            container.protectionAgentController.syncBackgroundServiceState()
            refreshPermissions()
            _snackbarMessage.value = locStr(R.string.msg_protection_enabled)
        }
    }

    fun setHideHighRiskNotifications(enabled: Boolean) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setHideHighRiskNotifications(enabled)
        }
    }

    fun setGalleryWatcherEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setGalleryWatcherEnabled(enabled)
            container.protectionAgentController.syncBackgroundServiceState()
            refreshPermissions()
        }
    }

    fun setFallbackNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setFallbackNotificationsEnabled(enabled)
        }
    }

    fun clearSuppressedRules() {
        viewModelScope.launch {
            container.protectionAgentController.clearSuppressedRules()
            _snackbarMessage.value = locStr(R.string.msg_suppressed_rules_cleared)
        }
    }

    fun markOnboardingCompleted() {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun addAllowListEntry(entryType: String, identifier: String, displayLabel: String = identifier) {
        if (identifier.isBlank() || !entryType.equals("APP", ignoreCase = true)) return
        viewModelScope.launch {
            container.protectionAgentController.addAllowListEntry("APP", identifier, displayLabel)
            _snackbarMessage.value = locStr(R.string.msg_allowlist_added, displayLabel.ifBlank { identifier })
        }
    }

    fun removeAllowListEntry(id: Long) {
        viewModelScope.launch {
            container.protectionAgentController.removeAllowListEntry(id)
        }
    }

    fun toggleAppIntegration(packageName: String, enabled: Boolean) {
        viewModelScope.launch {
            container.protectionAgentController.setAppIntegrationEnabled(packageName, enabled)
        }
    }

    fun openNotificationSettings() {
        container.protectionAgentController.openNotificationListenerSettings()
    }

    fun openAccessibilitySettings() {
        container.protectionAgentController.openAccessibilitySettings()
    }

    fun openAppInfoSettings() {
        runCatching {
            val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", appContext.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure {
            _snackbarMessage.value = locStr(R.string.error_generic_title)
        }
    }

    fun openBatteryOptimizationSettings() {
        container.protectionAgentController.openBatteryOptimizationSettings()
    }

    fun requestNotificationListenerRebind() {
        val ok = container.protectionAgentController.requestNotificationListenerRebind()
        viewModelScope.launch {
            if (ok) {
                container.protectionAgentController.recordHealthEvent(
                    routeKey = "notification",
                    status = if (permissionSnapshot.value.notificationListenerGranted) "ACTIVE" else "IDLE",
                    detail = "Manual listener rebind requested"
                )
            }
            _snackbarMessage.value = locStr(
                if (ok) R.string.msg_rebind_requested else R.string.msg_rebind_failed
            )
        }
    }

    fun dismissConsentBanner() {
        viewModelScope.launch {
            container.privacyPreferencesRepository.dismissConsentBanner()
        }
    }

    fun setLanguagePreference(preference: com.example.ai.LanguagePreference) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setSelectedLanguage(preference)
            _snackbarMessage.value = locStr(R.string.msg_lang_selected, preference.displayName)
        }
    }

    fun selectTopLanguageTab(preference: com.example.ai.LanguagePreference) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setSelectedLanguage(preference)
            if (preference == com.example.ai.LanguagePreference.AUTO) {
                container.privacyPreferencesRepository.setAutoLanguageDetection(true)
                _snackbarMessage.value = locStr(R.string.msg_lang_auto)
            } else {
                container.privacyPreferencesRepository.setManualEngineLanguage(preference)
                _snackbarMessage.value = locStr(R.string.msg_lang_selected, preference.displayName)
            }
        }
    }

    fun setAutoLanguageDetection(enabled: Boolean) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setAutoLanguageDetection(enabled)
            _snackbarMessage.value = if (enabled) {
                locStr(R.string.msg_engine_auto)
            } else {
                locStr(R.string.msg_engine_manual, privacySettings.value.manualEngineLanguage.displayName)
            }
        }
    }

    fun setManualEngineLanguage(preference: com.example.ai.LanguagePreference) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setManualEngineLanguage(preference)
            _snackbarMessage.value = locStr(R.string.msg_engine_manual, preference.displayName)
        }
    }

    fun showUserMessage(message: String) {
        _snackbarMessage.value = message
    }

    /**
     * Triggers an in-memory fictional sample warning dialog so users or helpers can preview
     * SafeHer's protective actions without writing fake records to Room or Vault.
     */
    fun triggerSampleProtectionTest() {
        val sampleAlert = SecurityAlertEntity(
            id = SAMPLE_TEST_ALERT_ID,
            sourceAppPackage = "com.safeher.sample",
            sourceAppName = locStr(R.string.sample_test_source_name),
            senderLabel = locStr(R.string.sample_test_sender_label),
            contentPreview = locStr(R.string.sample_test_preview_text),
            contentType = ScanMediaType.TEXT.name,
            threatCategory = locStr(R.string.sample_test_category),
            riskLevel = "HIGH",
            confidenceScore = 0.88f,
            detectedLanguage = "English (Sample)",
            explanation = locStr(R.string.sample_test_explanation),
            warningSignalsSerialized = locStr(R.string.sample_test_signal),
            recommendedActionsSerialized = "Review options safely",
            isUncertain = false,
            userFeedbackStatus = "SAMPLE_PREVIEW",
            createdAt = System.currentTimeMillis()
        )
        _activeWarningMediaUri.value = null
        _activeWarningAlert.value = sampleAlert
    }

    /**
     * Handles incoming Android Share Menu (ACTION_SEND) and notification/overlay action intents locally.
     * Always wrapped in try/catch to guard against BadParcelableException or unreadable URIs.
     */
    fun handleIncomingShareIntent(
        intent: Intent?,
        onNavigateToEvidenceAssistant: () -> Unit = {}
    ) {
        if (intent == null) return
        try {
            val alertIdExtra = intent.getLongExtra(AlertNotificationHelper.EXTRA_ALERT_ID, -1L)
            val actionExtra = intent.getStringExtra(AlertNotificationHelper.EXTRA_ALERT_ACTION)
            if (alertIdExtra > 0L) {
                viewModelScope.launch {
                    val alert = container.database.securityAlertDao().getAlertById(alertIdExtra) ?: return@launch
                    when (actionExtra) {
                        AlertNotificationHelper.ACTION_REPORT -> {
                            openEvidenceAssistantFromAlert(alert)
                            onNavigateToEvidenceAssistant()
                        }
                        AlertNotificationHelper.ACTION_CAPTURE_EVIDENCE -> {
                            captureEvidenceFromAlert(alert)
                        }
                        AlertNotificationHelper.ACTION_BLOCK -> {
                            chooseBlockForAlert(alert)
                        }
                        else -> _activeWarningAlert.value = alert
                    }
                }
                return
            }

            if (intent.action != Intent.ACTION_SEND) return
            val mime = intent.type.orEmpty()
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            @Suppress("DEPRECATION")
            val sharedUri: Uri? = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }.getOrNull()

            if (sharedText.isBlank() && sharedUri == null) return

            val scanType = when {
                mime.startsWith("image/") -> ScanMediaType.IMAGE
                mime.startsWith("video/") -> ScanMediaType.VIDEO
                mime.startsWith("audio/") -> ScanMediaType.AUDIO
                else -> ScanMediaType.TEXT
            }

            viewModelScope.launch {
                val settings = privacySettings.value
                val outcome = withContext(Dispatchers.Default) {
                    runCatching {
                        when (scanType) {
                            ScanMediaType.TEXT -> {
                                val textRes = container.textThreatEngine.analyze(
                                    rawText = sharedText,
                                    languagePreference = settings.selectedLanguage,
                                    autoDetectLanguage = settings.autoLanguageDetection,
                                    manualAnalysisLanguage = settings.manualEngineLanguage
                                )
                                MediaAnalysisResult(
                                    mediaType = ScanMediaType.TEXT,
                                    threatCategory = textRes.category,
                                    riskLevel = textRes.riskLevel,
                                    confidenceScore = textRes.confidenceScore,
                                    shouldBlurPreview = textRes.isPotentiallyHarmful,
                                    explanation = textRes.explanation,
                                    detectedSignals = textRes.detectedSignals,
                                    recommendedActions = textRes.recommendedActions,
                                    textThreatResult = textRes,
                                    isUncertain = textRes.isUncertain
                                )
                            }
                            ScanMediaType.IMAGE, ScanMediaType.SCREENSHOT -> {
                                val uri = sharedUri ?: error("Missing image URI")
                                // Verify stream contains readable bytes before analyzing
                                val firstByte = appContext.contentResolver.openInputStream(uri)?.use { it.read() } ?: -1
                                if (firstByte < 0) error("Unreadable image stream")
                                val analyzed = container.imageSafetyAnalyzer.analyzeUriWithOcr(
                                    context = appContext,
                                    uri = uri,
                                    mediaType = scanType,
                                    accompanyingCaptionOrOcrText = sharedText.takeIf { it.isNotBlank() },
                                    languagePreference = settings.selectedLanguage,
                                    autoDetectLanguage = settings.autoLanguageDetection,
                                    manualAnalysisLanguage = settings.manualEngineLanguage
                                )
                                if (analyzed.detectedSignals.contains("Local image decode failed")) {
                                    error("Local image decode failed")
                                }
                                analyzed
                            }
                            ScanMediaType.VIDEO -> {
                                val uri = sharedUri ?: error("Missing video URI")
                                container.videoSafetyAnalyzer.analyzeVideoWithMultilingual(
                                    context = appContext,
                                    uri = uri,
                                    sampleFrames = 4,
                                    accompanyingTranscriptOrCaption = sharedText.takeIf { it.isNotBlank() },
                                    languagePreference = settings.selectedLanguage,
                                    autoDetectLanguage = settings.autoLanguageDetection,
                                    manualAnalysisLanguage = settings.manualEngineLanguage
                                )
                            }
                            ScanMediaType.AUDIO -> {
                                container.audioSafetyAnalyzer.analyzeAudio(
                                    context = appContext,
                                    uri = sharedUri,
                                    transcriptText = sharedText,
                                    languagePreference = settings.selectedLanguage,
                                    autoDetectLanguage = settings.autoLanguageDetection,
                                    manualAnalysisLanguage = settings.manualEngineLanguage
                                )
                            }
                        }
                    }
                }

                val result = outcome.getOrElse {
                    _snackbarMessage.value = locStr(R.string.msg_share_intent_unreadable)
                    return@launch
                }

                runCatching { container.privacyPreferencesRepository.updateLastAnalysisTimestamp() }

                val isHarmful = result.shouldBlurPreview ||
                    (result.riskLevel != com.example.ai.RiskLevel.LOW &&
                        result.threatCategory != com.example.ai.ThreatCategory.SAFE)

                if (isHarmful) {
                    val preview = sharedText.ifBlank { "${scanType.label} shared for safety check" }
                    val created = runCatching {
                        container.protectionAgentController.recordScannerOrShareAlert(
                            sourceAppName = "Shared via Android Menu",
                            senderLabel = "Shared Content",
                            contentPreview = preview,
                            mediaResult = result
                        )
                    }.getOrNull()
                    if (created != null) {
                        _activeWarningMediaUri.value = sharedUri
                        _activeWarningAlert.value = created
                    }
                } else {
                    _snackbarMessage.value = locStr(R.string.msg_share_safe_checked)
                }
            }
        } catch (_: Throwable) {
            _snackbarMessage.value = locStr(R.string.msg_share_intent_unreadable)
        }
    }

    // --- Protective Warning Window Actions ---
    fun openAlertWarning(alertId: Long) {
        viewModelScope.launch {
            val alert = container.database.securityAlertDao().getAlertById(alertId)
            if (alert != null) {
                _activeWarningAlert.value = alert
            }
        }
    }

    fun openAlertWarning(alert: SecurityAlertEntity) {
        _activeWarningAlert.value = alert
    }

    fun dismissWarningWindow() {
        _activeWarningAlert.value = null
        _activeWarningMediaUri.value = null
    }

    fun reportAlertToVault(
        alert: SecurityAlertEntity,
        userNotes: String = "",
        attachmentUri: Uri? = _activeWarningMediaUri.value
    ) {
        if (alert.id < 0L) {
            dismissWarningWindow()
            _snackbarMessage.value = locStr(R.string.msg_sample_test_done)
            return
        }
        viewModelScope.launch {
            runCatching {
                val retention = privacySettings.value.autoDeleteRetentionDays
                val record = container.evidenceVaultRepository.createEncryptedEvidence(
                    alertId = alert.id,
                    sourceAppName = alert.sourceAppName,
                    senderInfo = alert.senderLabel,
                    messageText = alert.contentPreview,
                    threatCategory = alert.threatCategory,
                    riskLevel = alert.riskLevel,
                    confidenceScore = alert.confidenceScore,
                    aiExplanation = alert.explanation,
                    detectedSignals = alert.warningSignalsSerialized.split("||").filter { it.isNotBlank() },
                    userNotes = userNotes,
                    attachmentUri = attachmentUri,
                    retentionDays = retention
                )
                container.protectionAgentController.markAlertDecision(alert.id, "REPORTED")
                container.privacyPreferencesRepository.incrementEvidenceSinceBackup()
                record.referenceNumber
            }.onSuccess { ref ->
                _activeWarningAlert.value = null
                _activeWarningMediaUri.value = null
                _snackbarMessage.value = locStr(R.string.msg_vault_report_saved, ref)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "ReportToVault", err)
                _vaultState.update { it.copy(errorMessage = err.message) }
                _snackbarMessage.value = locStr(R.string.msg_vault_report_failed)
            }
        }
    }

    fun captureEvidenceFromAlert(
        alert: SecurityAlertEntity,
        userNotes: String = "",
        attachmentUri: Uri? = _activeWarningMediaUri.value
    ) {
        if (alert.id < 0L) {
            dismissWarningWindow()
            _snackbarMessage.value = locStr(R.string.msg_sample_test_done)
            return
        }
        viewModelScope.launch {
            runCatching {
                val retention = privacySettings.value.autoDeleteRetentionDays
                val isSensitiveMediaOrNcii = alert.contentType.uppercase() in setOf("IMAGE", "VIDEO", "SCREENSHOT") ||
                    alert.threatCategory.contains("Non-consensual", ignoreCase = true) ||
                    alert.threatCategory.contains("Sexual", ignoreCase = true)

                val optionalScreenshotBytes: ByteArray? = if (!isSensitiveMediaOrNcii &&
                    attachmentUri == null &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    SafeHerAccessibilityService.isAccessibilityServiceRunning()
                ) {
                    val bmp = suspendCancellableCoroutine<android.graphics.Bitmap?> { cont ->
                        SafeHerAccessibilityService.takeSafeScreenshotIfAvailable { result ->
                            if (cont.isActive) cont.resume(result)
                        }
                    }
                    bmp?.let { b ->
                        withContext(Dispatchers.Default) {
                            val stream = ByteArrayOutputStream()
                            b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, stream)
                            b.recycle()
                            stream.toByteArray()
                        }
                    }
                } else null

                val record = container.evidenceVaultRepository.createEncryptedEvidence(
                    alertId = alert.id,
                    sourceAppName = alert.sourceAppName,
                    senderInfo = alert.senderLabel,
                    messageText = alert.contentPreview,
                    threatCategory = alert.threatCategory,
                    riskLevel = alert.riskLevel,
                    confidenceScore = alert.confidenceScore,
                    aiExplanation = alert.explanation,
                    detectedSignals = alert.warningSignalsSerialized.split("||").filter { it.isNotBlank() },
                    userNotes = userNotes,
                    attachmentUri = if (isSensitiveMediaOrNcii) null else attachmentUri,
                    attachmentRawBytes = optionalScreenshotBytes,
                    attachmentMimeType = if (optionalScreenshotBytes != null) "image/png" else null,
                    retentionDays = retention,
                    excludeMediaAttachmentBytes = isSensitiveMediaOrNcii
                )
                container.protectionAgentController.markAlertDecision(alert.id, "SAVED_EVIDENCE")
                container.privacyPreferencesRepository.incrementEvidenceSinceBackup()
                Triple(record.referenceNumber, optionalScreenshotBytes != null, isSensitiveMediaOrNcii)
            }.onSuccess { (ref, tookScreenshot, excludedMedia) ->
                _activeWarningAlert.value = null
                _activeWarningMediaUri.value = null
                _snackbarMessage.value = when {
                    excludedMedia -> locStr(R.string.msg_evidence_captured_zero_ncii, ref)
                    tookScreenshot -> locStr(R.string.msg_evidence_captured_screenshot, ref)
                    else -> locStr(R.string.msg_vault_item_saved, ref)
                }
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "CaptureEvidence", err)
                _vaultState.update { it.copy(errorMessage = err.message) }
                _snackbarMessage.value = locStr(R.string.msg_vault_save_failed)
            }
        }
    }

    fun saveEvidenceOnly(
        alert: SecurityAlertEntity,
        userNotes: String = "",
        attachmentUri: Uri? = _activeWarningMediaUri.value
    ) {
        captureEvidenceFromAlert(alert, userNotes, attachmentUri)
    }

    fun chooseBlockForAlert(alert: SecurityAlertEntity) {
        if (alert.id < 0L) {
            dismissWarningWindow()
            _snackbarMessage.value = locStr(R.string.msg_sample_test_done)
            return
        }
        viewModelScope.launch {
            container.protectionAgentController.markAlertDecision(alert.id, "BLOCKED")
            _blockGuideAppPackage.value = alert.sourceAppPackage
            _blockGuidePlan.value = container.protectionAgentController.buildBlockActionPlan(alert.sourceAppPackage)
            _activeWarningAlert.value = null
        }
    }

    fun dismissBlockGuide() {
        _blockGuideAppPackage.value = null
        _blockGuidePlan.value = null
    }

    fun openSourceAppForBlocking(packageName: String) {
        container.protectionAgentController.openSystemBlockSettingsOrApp(packageName)
        _blockGuideAppPackage.value = null
        _blockGuidePlan.value = null
    }

    fun ignoreAlert(alert: SecurityAlertEntity) {
        if (alert.id < 0L) {
            dismissWarningWindow()
            _snackbarMessage.value = locStr(R.string.msg_sample_test_done)
            return
        }
        viewModelScope.launch {
            container.protectionAgentController.markAlertDecision(alert.id, "IGNORED")
            _activeWarningAlert.value = null
            _activeWarningMediaUri.value = null
            _snackbarMessage.value = locStr(R.string.msg_alert_ignored)
        }
    }

    fun proceedAlert(alert: SecurityAlertEntity) {
        if (alert.id < 0L) {
            dismissWarningWindow()
            _snackbarMessage.value = locStr(R.string.msg_sample_test_done)
            return
        }
        viewModelScope.launch {
            container.protectionAgentController.markAlertDecision(alert.id, "PROCEEDED")
            _activeWarningAlert.value = null
            _snackbarMessage.value = locStr(R.string.msg_alert_proceeded)
        }
    }

    fun markFalsePositive(alert: SecurityAlertEntity) {
        if (alert.id < 0L) {
            dismissWarningWindow()
            _snackbarMessage.value = locStr(R.string.msg_sample_test_done)
            return
        }
        viewModelScope.launch {
            container.protectionAgentController.markAlertDecision(
                alertId = alert.id,
                status = "FALSE_POSITIVE",
                markFalsePositiveText = alert.contentPreview,
                sourcePackage = alert.sourceAppPackage,
                senderLabel = alert.senderLabel
            )
            _activeWarningAlert.value = null
            _snackbarMessage.value = locStr(R.string.msg_feedback_saved)
        }
    }

    // --- Evidence Vault Auth & CRUD ---
    private fun startLockoutCountdown(durationSeconds: Int) {
        lockoutCountdownJob?.cancel()
        val now = System.currentTimeMillis()
        lockoutUntilEpochMs = now + (durationSeconds * 1000L)
        lockoutCountdownJob = viewModelScope.launch {
            while (true) {
                val remainingMs = lockoutUntilEpochMs - System.currentTimeMillis()
                if (remainingMs <= 0L) {
                    lockoutUntilEpochMs = 0L
                    _vaultState.update {
                        it.copy(
                            lockoutRemainingSeconds = 0,
                            pinError = locStr(R.string.msg_vault_pin_wrong)
                        )
                    }
                    break
                }
                val remSec = ceil(remainingMs / 1000.0).toInt().coerceAtLeast(1)
                _vaultState.update {
                    it.copy(
                        lockoutRemainingSeconds = remSec,
                        pinError = locStr(R.string.vault_pin_lockout_fmt, remSec)
                    )
                }
                delay(1000L)
            }
        }
    }

    fun setupOrChangeVaultPin(newPin: String) {
        if (newPin.length !in 4..8 || !newPin.all { it.isDigit() }) {
            _vaultState.update { it.copy(pinError = locStr(R.string.msg_vault_pin_format_error)) }
            return
        }
        viewModelScope.launch {
            runCatching {
                val hashed = withContext(Dispatchers.Default) {
                    PinSecurityManager.hashPin(newPin)
                }
                container.privacyPreferencesRepository.saveVaultPin(hashed.hashBase64, hashed.saltBase64)
            }.onSuccess {
                lockoutCountdownJob?.cancel()
                lockoutUntilEpochMs = 0L
                val ksError = withContext(Dispatchers.IO) {
                    container.evidenceVaultRepository.getKeystoreError()?.let { it.message ?: it::class.java.simpleName }
                }
                _vaultState.update {
                    it.copy(
                        isUnlocked = true,
                        pinError = null,
                        errorMessage = ksError,
                        failedPinAttempts = 0,
                        lockoutRemainingSeconds = 0,
                        statusMessage = locStr(R.string.msg_vault_pin_saved)
                    )
                }
                _snackbarMessage.value = locStr(R.string.msg_vault_pin_saved)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "VaultPinSetup", err)
                _vaultState.update { it.copy(pinError = err.message ?: locStr(R.string.msg_vault_save_failed)) }
            }
        }
    }

    fun unlockVaultWithPin(pin: String) {
        val now = System.currentTimeMillis()
        if (now < lockoutUntilEpochMs) {
            val remSec = ceil((lockoutUntilEpochMs - now) / 1000.0).toInt().coerceAtLeast(1)
            _vaultState.update {
                it.copy(
                    lockoutRemainingSeconds = remSec,
                    pinError = locStr(R.string.vault_pin_lockout_fmt, remSec)
                )
            }
            return
        }
        val settings = privacySettings.value
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) {
                PinSecurityManager.verifyPin(pin, settings.vaultPinHash, settings.vaultPinSalt)
            }
            if (ok) {
                lockoutCountdownJob?.cancel()
                lockoutUntilEpochMs = 0L
                val ksActive = withContext(Dispatchers.IO) { container.evidenceVaultRepository.isKeystoreActive() }
                val ksError = withContext(Dispatchers.IO) {
                    container.evidenceVaultRepository.getKeystoreError()?.let { it.message ?: it::class.java.simpleName }
                }
                _isKeystoreActive.value = ksActive
                _vaultState.update {
                    it.copy(
                        isUnlocked = true,
                        pinError = null,
                        errorMessage = ksError,
                        failedPinAttempts = 0,
                        lockoutRemainingSeconds = 0
                    )
                }
            } else {
                val attempts = _vaultState.value.failedPinAttempts + 1
                val lockoutSec = PinLockoutPolicy.lockoutDurationSeconds(attempts)
                _vaultState.update {
                    it.copy(
                        failedPinAttempts = attempts,
                        lockoutRemainingSeconds = lockoutSec,
                        pinError = if (lockoutSec > 0) {
                            locStr(R.string.vault_pin_lockout_fmt, lockoutSec)
                        } else {
                            locStr(R.string.msg_vault_pin_wrong)
                        }
                    )
                }
                if (lockoutSec > 0) {
                    startLockoutCountdown(lockoutSec)
                }
            }
        }
    }

    fun unlockVaultViaBiometric() {
        lockoutCountdownJob?.cancel()
        lockoutUntilEpochMs = 0L
        viewModelScope.launch {
            val ksActive = withContext(Dispatchers.IO) { container.evidenceVaultRepository.isKeystoreActive() }
            val ksError = withContext(Dispatchers.IO) {
                container.evidenceVaultRepository.getKeystoreError()?.let { it.message ?: it::class.java.simpleName }
            }
            _isKeystoreActive.value = ksActive
            _vaultState.update {
                it.copy(
                    isUnlocked = true,
                    pinError = null,
                    errorMessage = ksError,
                    failedPinAttempts = 0,
                    lockoutRemainingSeconds = 0
                )
            }
        }
    }

    fun lockVault() {
        _vaultState.update {
            it.copy(
                isUnlocked = false,
                detailLoading = false,
                selectedEvidence = null,
                pendingExportReport = null,
                pinError = null
            )
        }
    }

    fun clearVaultError() {
        _vaultState.update { it.copy(errorMessage = null) }
    }

    fun retryVaultKeystoreCheck() {
        viewModelScope.launch {
            _vaultState.update { it.copy(isLoading = true, errorMessage = null) }
            val active = withContext(Dispatchers.IO) { container.evidenceVaultRepository.isKeystoreActive() }
            val err = withContext(Dispatchers.IO) {
                container.evidenceVaultRepository.getKeystoreError()?.let { it.message ?: it::class.java.simpleName }
            }
            _isKeystoreActive.value = active
            _vaultState.update { it.copy(isLoading = false, errorMessage = err) }
        }
    }

    fun updateVaultSearch(query: String) {
        _vaultState.update { it.copy(searchQuery = query) }
    }

    fun updateVaultCategoryFilter(category: String) {
        _vaultState.update { it.copy(selectedCategoryFilter = category) }
    }

    fun createManualVaultEvidence(
        sourceAppName: String,
        senderInfo: String,
        category: String,
        messageText: String,
        userNotes: String,
        attachmentUri: Uri? = null,
        onDone: (Boolean) -> Unit = {}
    ) {
        val trimmedSource = sourceAppName.trim()
        val trimmedMsg = messageText.trim()
        if (trimmedSource.isBlank() || trimmedMsg.isBlank()) {
            _snackbarMessage.value = locStr(R.string.vault_field_required_msg)
            onDone(false)
            return
        }
        viewModelScope.launch {
            _vaultState.update { it.copy(isLoading = true, errorMessage = null) }
            val outcome = runCatching {
                var approvedRawBytes: ByteArray? = null
                var approvedMime: String? = null
                var excludeIntimateMedia = false

                if (attachmentUri != null) {
                    when (val check = container.incidentAssistantRepository.screenScreenshotUri(attachmentUri)) {
                        is ScreenshotCheckOutcome.SafeApproved -> {
                            approvedRawBytes = check.rawBytes
                            approvedMime = check.mimeType
                        }
                        is ScreenshotCheckOutcome.BlockedIntimateContent -> {
                            excludeIntimateMedia = true
                            val reasons = check.signals.joinToString(", ").ifBlank { check.riskLevel.displayName }
                            _screenshotBlockReason.value = locStr(R.string.evidence_screenshot_blocked_msg, reasons)
                        }
                        ScreenshotCheckOutcome.Unreadable -> {
                            _snackbarMessage.value = locStr(R.string.msg_vault_attach_failed)
                        }
                    }
                }

                val retention = privacySettings.value.autoDeleteRetentionDays
                val record = container.evidenceVaultRepository.createEncryptedEvidence(
                    alertId = null,
                    sourceAppName = trimmedSource,
                    senderInfo = senderInfo.trim().ifBlank { "Unknown" },
                    messageText = trimmedMsg,
                    threatCategory = category.ifBlank { "Harassment" },
                    riskLevel = "MANUAL",
                    confidenceScore = 1.0f,
                    aiExplanation = locStr(R.string.msg_vault_item_saved, "NEW"),
                    detectedSignals = listOf("Manual Vault Entry"),
                    userNotes = userNotes.trim(),
                    attachmentRawBytes = approvedRawBytes,
                    attachmentMimeType = approvedMime,
                    retentionDays = retention,
                    excludeMediaAttachmentBytes = excludeIntimateMedia
                )
                container.privacyPreferencesRepository.incrementEvidenceSinceBackup()
                record
            }
            outcome.onSuccess { record ->
                _vaultState.update { it.copy(isLoading = false, errorMessage = null) }
                _snackbarMessage.value = locStr(R.string.msg_vault_item_saved, record.referenceNumber)
                onDone(true)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "VaultManualAdd", err)
                _vaultState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: locStr(R.string.msg_vault_save_failed)
                    )
                }
                _snackbarMessage.value = locStr(R.string.msg_vault_save_failed)
                onDone(false)
            }
        }
    }

    fun openEvidenceDetail(recordId: String) {
        viewModelScope.launch {
            _vaultState.update { it.copy(detailLoading = true, errorMessage = null) }
            when (val outcome = container.evidenceVaultRepository.decryptEvidenceDetailed(recordId)) {
                is EvidenceDecryptOutcome.Success -> {
                    _vaultState.update {
                        it.copy(detailLoading = false, selectedEvidence = outcome.view, errorMessage = null)
                    }
                }
                is EvidenceDecryptOutcome.Failure -> {
                    _vaultState.update {
                        it.copy(
                            detailLoading = false,
                            selectedEvidence = null,
                            errorMessage = outcome.reason
                        )
                    }
                    _snackbarMessage.value = outcome.reason
                }
            }
        }
    }

    fun closeEvidenceDetail() {
        _vaultState.update { it.copy(selectedEvidence = null, pendingExportReport = null, detailLoading = false) }
    }

    fun attachManualScreenshotToEvidence(evidenceId: String, uri: Uri) {
        viewModelScope.launch {
            _vaultState.update { it.copy(detailLoading = true) }
            when (val check = container.incidentAssistantRepository.screenScreenshotUri(uri)) {
                is ScreenshotCheckOutcome.SafeApproved -> {
                    val attached = runCatching {
                        container.evidenceVaultRepository.attachMediaToExistingEvidence(evidenceId, uri)
                    }.onFailure { err ->
                        DiagnosticsLogger.logError(appContext, "VaultAttach", err)
                    }.getOrDefault(false)
                    if (attached) {
                        when (val refreshed = container.evidenceVaultRepository.decryptEvidenceDetailed(evidenceId)) {
                            is EvidenceDecryptOutcome.Success -> {
                                _vaultState.update { it.copy(detailLoading = false, selectedEvidence = refreshed.view) }
                                _snackbarMessage.value = locStr(R.string.msg_vault_screenshot_attached)
                            }
                            is EvidenceDecryptOutcome.Failure -> {
                                _vaultState.update { it.copy(detailLoading = false, errorMessage = refreshed.reason) }
                            }
                        }
                    } else {
                        _vaultState.update { it.copy(detailLoading = false) }
                        _snackbarMessage.value = locStr(R.string.msg_vault_attach_failed)
                    }
                }
                is ScreenshotCheckOutcome.BlockedIntimateContent -> {
                    _vaultState.update { it.copy(detailLoading = false) }
                    val reasons = check.signals.joinToString(", ").ifBlank { check.riskLevel.displayName }
                    _screenshotBlockReason.value = locStr(R.string.evidence_screenshot_blocked_msg, reasons)
                }
                ScreenshotCheckOutcome.Unreadable -> {
                    _vaultState.update { it.copy(detailLoading = false) }
                    _snackbarMessage.value = locStr(R.string.msg_vault_attach_failed)
                }
            }
        }
    }

    fun prepareExportReport(evidenceId: String) {
        viewModelScope.launch {
            runCatching {
                container.evidenceVaultRepository.buildExportReportText(evidenceId)
            }.onSuccess { text ->
                if (text.isNullOrBlank()) {
                    _snackbarMessage.value = locStr(R.string.msg_vault_export_failed)
                } else {
                    _vaultState.update { it.copy(pendingExportReport = text) }
                }
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "VaultPrepareExport", err)
                _vaultState.update { it.copy(errorMessage = err.message) }
                _snackbarMessage.value = locStr(R.string.msg_vault_export_failed)
            }
        }
    }

    fun writeExportToUri(uri: Uri) {
        val report = _vaultState.value.pendingExportReport ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val out = appContext.contentResolver.openOutputStream(uri)
                        ?: return@withContext false
                    out.use { it.write(report.toByteArray(Charsets.UTF_8)) }
                    true
                } catch (t: Throwable) {
                    DiagnosticsLogger.logError(appContext, "VaultWriteExport", t)
                    false
                }
            }
            _vaultState.update { it.copy(pendingExportReport = null) }
            _snackbarMessage.value = if (ok) {
                locStr(R.string.msg_vault_export_ok)
            } else {
                locStr(R.string.msg_vault_export_failed)
            }
        }
    }

    fun clearPendingExport() {
        _vaultState.update { it.copy(pendingExportReport = null) }
    }

    fun deleteEvidence(evidenceId: String) {
        viewModelScope.launch {
            runCatching {
                container.evidenceVaultRepository.deleteEvidence(evidenceId)
            }.onSuccess {
                _vaultState.update { it.copy(selectedEvidence = null) }
                _snackbarMessage.value = locStr(R.string.msg_vault_deleted)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "VaultDelete", err)
                _vaultState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    // --- Privacy Settings ---
    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setBiometricLockEnabled(enabled)
        }
    }

    fun setRetentionDays(days: Int) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setRetentionDays(days)
            _snackbarMessage.value = if (days == 0) {
                locStr(R.string.msg_retention_never)
            } else {
                locStr(R.string.msg_retention_days, days)
            }
        }
    }

    // --- Safety Hub: Evidence Assistant & Cyberstalking Tracker ---
    fun openNewIncidentForm() {
        _editingIncident.value = null
        _incidentFormDraft.value = IncidentPrefillDraft()
        _isIncidentFormOpen.value = true
    }

    fun openNewIncidentFormForPlatform(platform: IncidentPlatform) {
        _editingIncident.value = null
        _incidentFormDraft.value = IncidentPrefillDraft(
            platform = platform,
            incidentDate = currentLocalDateString(),
            incidentTime = currentLocalTimeString()
        )
        _requestedEvidenceTab.value = 0
        _isIncidentFormOpen.value = true
    }

    fun openEditIncidentForm(incident: IncidentRecordView) {
        _editingIncident.value = incident
        _incidentFormDraft.value = null
        _isIncidentFormOpen.value = true
    }

    fun closeIncidentForm() {
        _isIncidentFormOpen.value = false
        _editingIncident.value = null
        _incidentFormDraft.value = null
    }

    fun openEvidenceAssistantFromTextAnalysis(
        sourceApp: String,
        sender: String,
        mediaResult: MediaAnalysisResult,
        preservedFallbackText: String = "",
        linkedAlertId: Long? = null
    ) {
        val textResult: TextThreatResult? = mediaResult.textThreatResult
        val preserved = textResult?.originalText?.ifBlank { preservedFallbackText }
            ?: preservedFallbackText
        val category = textResult?.category?.let { IncidentCategory.fromThreatCategory(it) }
            ?: IncidentCategory.fromThreatCategory(mediaResult.threatCategory)
        val signals = mediaResult.detectedSignals
        val notes = buildString {
            if (mediaResult.explanation.isNotBlank()) {
                append(mediaResult.explanation)
            }
            if (signals.isNotEmpty()) {
                if (isNotEmpty()) append("\n")
                append("Rule Signals: ")
                append(signals.joinToString("; "))
            }
            if (!textResult?.indicatorDisclaimer.isNullOrBlank()) {
                if (isNotEmpty()) append("\n")
                append(textResult.indicatorDisclaimer)
            }
        }
        _editingIncident.value = null
        _incidentFormDraft.value = IncidentPrefillDraft(
            category = category,
            platform = IncidentPlatform.fromSourceLabel(sourceApp),
            incidentDate = currentLocalDateString(),
            incidentTime = currentLocalTimeString(),
            suspectUsername = sender.trim(),
            description = mediaResult.explanation,
            evidenceNotes = notes,
            preservedOriginalMessage = preserved,
            aiRiskLevel = mediaResult.riskLevel.displayName,
            aiSignals = signals,
            linkedAlertId = linkedAlertId,
            showFollowUpSupportLinks = true
        )
        _isIncidentFormOpen.value = true
    }

    fun openEvidenceAssistantFromAlert(alert: SecurityAlertEntity) {
        if (alert.id < 0L) {
            dismissWarningWindow()
            _snackbarMessage.value = locStr(R.string.msg_sample_test_done)
            return
        }
        val signals = alert.warningSignalsSerialized.split("||").filter { it.isNotBlank() }
        val notes = buildString {
            if (alert.explanation.isNotBlank()) append(alert.explanation)
            if (signals.isNotEmpty()) {
                if (isNotEmpty()) append("\n")
                append("Rule Signals: ")
                append(signals.joinToString("; "))
            }
        }
        _editingIncident.value = null
        _incidentFormDraft.value = IncidentPrefillDraft(
            category = IncidentCategory.fromAlertCategoryLabel(alert.threatCategory),
            platform = IncidentPlatform.fromSourceLabel(alert.sourceAppName),
            incidentDate = currentLocalDateString(alert.createdAt),
            incidentTime = currentLocalTimeString(alert.createdAt),
            suspectUsername = if (alert.senderLabel == "Unknown sender") "" else alert.senderLabel,
            description = alert.explanation,
            evidenceNotes = notes,
            preservedOriginalMessage = alert.contentPreview,
            aiRiskLevel = alert.riskLevel,
            aiSignals = signals,
            linkedAlertId = alert.id,
            showFollowUpSupportLinks = true
        )
        _activeWarningAlert.value = null
        _isIncidentFormOpen.value = true
    }

    fun convertStalkingEntryToIncident(entry: StalkingTrackerEntryView) {
        _editingIncident.value = null
        _incidentFormDraft.value = container.stalkingTrackerRepository.buildIncidentDraftFromEntry(entry)
            .copy(showFollowUpSupportLinks = true)
        _isIncidentFormOpen.value = true
    }

    fun selectEvidenceTab(tabIndex: Int) {
        _requestedEvidenceTab.value = tabIndex.coerceIn(0, 1)
    }

    fun screenAndAttachScreenshot(
        uri: Uri,
        onApproved: (ByteArray, String) -> Unit
    ) {
        viewModelScope.launch {
            when (val outcome = container.incidentAssistantRepository.screenScreenshotUri(uri)) {
                is ScreenshotCheckOutcome.SafeApproved -> {
                    onApproved(outcome.rawBytes, outcome.mimeType)
                }
                is ScreenshotCheckOutcome.BlockedIntimateContent -> {
                    val reasons = outcome.signals.joinToString(", ").ifBlank { outcome.riskLevel.displayName }
                    _screenshotBlockReason.value = locStr(R.string.evidence_screenshot_blocked_msg, reasons)
                }
                ScreenshotCheckOutcome.Unreadable -> {
                    _snackbarMessage.value = locStr(R.string.msg_evidence_screenshot_unreadable)
                }
            }
        }
    }

    fun screenAndPrepareAttachmentImages(
        uris: List<Uri>,
        onApproved: (List<PendingAttachmentDraft>) -> Unit
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val approved = mutableListOf<PendingAttachmentDraft>()
            var blockedReason: String? = null
            var unreadableCount = 0
            for (uri in uris) {
                when (val outcome = container.incidentAssistantRepository.screenScreenshotUri(uri)) {
                    is ScreenshotCheckOutcome.SafeApproved -> {
                        approved.add(
                            PendingAttachmentDraft(
                                kind = AttachmentKind.SCREENSHOT,
                                originalFileName = outcome.displayName,
                                mimeType = outcome.mimeType,
                                byteSize = outcome.rawBytes.size.toLong(),
                                sha256Hex = outcome.sha256Hex,
                                rawBytes = outcome.rawBytes
                            )
                        )
                    }
                    is ScreenshotCheckOutcome.BlockedIntimateContent -> {
                        val reasons = outcome.signals.joinToString(", ").ifBlank { outcome.riskLevel.displayName }
                        blockedReason = locStr(R.string.evidence_screenshot_blocked_msg, reasons)
                    }
                    ScreenshotCheckOutcome.Unreadable -> unreadableCount++
                }
            }
            if (approved.isNotEmpty()) {
                onApproved(approved)
            }
            if (blockedReason != null) {
                _screenshotBlockReason.value = blockedReason
            } else if (unreadableCount > 0 && approved.isEmpty()) {
                _snackbarMessage.value = locStr(R.string.msg_evidence_screenshot_unreadable)
            }
        }
    }

    fun screenAndPrepareAttachmentVideo(
        uri: Uri,
        onApproved: (PendingAttachmentDraft) -> Unit
    ) {
        viewModelScope.launch {
            when (val outcome = container.incidentAssistantRepository.screenVideoUri(uri)) {
                is VideoCheckOutcome.SafeApproved -> {
                    onApproved(
                        PendingAttachmentDraft(
                            kind = AttachmentKind.SCREEN_RECORDING_VIDEO,
                            originalFileName = outcome.displayName,
                            mimeType = outcome.mimeType,
                            byteSize = outcome.byteSize,
                            sourceUri = outcome.uri,
                            exceedsLargeVideoWarning = outcome.exceedsWarningSize
                        )
                    )
                }
                is VideoCheckOutcome.BlockedIntimateContent -> {
                    _screenshotBlockReason.value = locStr(R.string.msg_video_blocked_ncii)
                }
                is VideoCheckOutcome.OversizedOrUnreadable -> {
                    _snackbarMessage.value = locStr(R.string.msg_video_too_large)
                }
            }
        }
    }

    fun prepareChatExportAttachment(
        uri: Uri,
        onReady: (PendingAttachmentDraft) -> Unit
    ) {
        viewModelScope.launch {
            when (val outcome = container.incidentAssistantRepository.inspectChatExportUri(uri)) {
                is ChatExportCheckOutcome.Ready -> {
                    onReady(
                        PendingAttachmentDraft(
                            kind = AttachmentKind.CHAT_EXPORT,
                            originalFileName = outcome.displayName,
                            mimeType = outcome.mimeType,
                            byteSize = outcome.byteSize,
                            sourceUri = outcome.uri
                        )
                    )
                }
                ChatExportCheckOutcome.TooLargeOrUnreadable -> {
                    _snackbarMessage.value = locStr(R.string.msg_chat_export_unreadable)
                }
            }
        }
    }

    fun dismissScreenshotBlockedDialog() {
        _screenshotBlockReason.value = null
    }

    fun saveIncident(input: IncidentDraftInput) {
        val currentDraft = _incidentFormDraft.value
        val isNewIncident = input.id == null
        viewModelScope.launch {
            runCatching {
                val savedId = container.incidentAssistantRepository.saveIncident(input)
                val sourceTrackerId = currentDraft?.sourceStalkingEntryId
                if (sourceTrackerId != null) {
                    container.stalkingTrackerRepository.markConvertedToIncident(sourceTrackerId, savedId)
                }
                if (isNewIncident) {
                    container.privacyPreferencesRepository.incrementEvidenceSinceBackup()
                }
                savedId
            }.onSuccess {
                _isIncidentFormOpen.value = false
                _editingIncident.value = null
                _incidentFormDraft.value = null
                _snackbarMessage.value = locStr(R.string.msg_incident_saved)
                if (currentDraft?.showFollowUpSupportLinks == true) {
                    _showPostSaveSupportDialog.value = true
                }
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "EvidenceAssistantSave", err)
                _snackbarMessage.value = err.message ?: locStr(R.string.msg_pdf_failed)
            }
        }
    }

    fun dismissPostSaveSupportDialog() {
        _showPostSaveSupportDialog.value = false
    }

    fun deleteIncident(id: Long) {
        viewModelScope.launch {
            runCatching {
                container.incidentAssistantRepository.deleteIncident(id)
            }.onSuccess {
                _snackbarMessage.value = locStr(R.string.msg_incident_deleted)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "EvidenceAssistantDelete", err)
                _snackbarMessage.value = err.message ?: locStr(R.string.msg_pdf_failed)
            }
        }
    }

    fun requestPdfExport() {
        _pendingPdfExport.value = true
    }

    fun cancelPdfExport() {
        _pendingPdfExport.value = false
    }

    fun exportIncidentsPdfToUri(uri: Uri) {
        val snapshot = incidents.value
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val out = appContext.contentResolver.openOutputStream(uri)
                        ?: return@withContext false
                    out.use { stream ->
                        IncidentPdfExporter.exportToPdf(snapshot, stream)
                    }
                } catch (t: Throwable) {
                    DiagnosticsLogger.logError(appContext, "EvidenceAssistantPdfExport", t)
                    false
                }
            }
            _pendingPdfExport.value = false
            _snackbarMessage.value = if (ok) {
                locStr(R.string.msg_pdf_exported)
            } else {
                locStr(R.string.msg_pdf_failed)
            }
        }
    }

    fun addStalkingEntry(
        dateLabel: String,
        timeLabel: String,
        platform: IncidentPlatform,
        username: String,
        description: String,
        contactedBefore: Boolean,
        usedAnotherAccount: Boolean
    ) {
        viewModelScope.launch {
            runCatching {
                container.stalkingTrackerRepository.addEntry(
                    dateLabel = dateLabel,
                    timeLabel = timeLabel,
                    platform = platform,
                    username = username,
                    description = description,
                    contactedBefore = contactedBefore,
                    usedAnotherAccount = usedAnotherAccount
                )
                container.privacyPreferencesRepository.incrementEvidenceSinceBackup()
            }.onSuccess {
                _snackbarMessage.value = locStr(R.string.msg_tracker_saved)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "StalkingTrackerSave", err)
                _snackbarMessage.value = err.message ?: locStr(R.string.error_generic_title)
            }
        }
    }

    fun deleteStalkingEntry(entryId: Long) {
        viewModelScope.launch {
            runCatching {
                container.stalkingTrackerRepository.deleteEntry(entryId)
            }.onSuccess {
                _snackbarMessage.value = locStr(R.string.msg_tracker_deleted)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "StalkingTrackerDelete", err)
                _snackbarMessage.value = err.message ?: locStr(R.string.error_generic_title)
            }
        }
    }

    // --- Feature C: Disguise Mode, Discreet Notifications & Quick Exit ---
    fun setDisguisePreset(preset: AppDisguisePreset) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    DisguiseModeManager.applyPreset(appContext, preset)
                }
                container.privacyPreferencesRepository.setDisguisePreset(preset.storageKey)
            }.onSuccess {
                _snackbarMessage.value = locStr(R.string.msg_disguise_updated, locStr(preset.labelRes))
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "DisguiseMode", err)
                _snackbarMessage.value = err.message ?: locStr(R.string.error_generic_title)
            }
        }
    }

    fun setSecretUnlockTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setSecretUnlockTime(hour, minute)
            _snackbarMessage.value = "Secret unlock alarm time updated to %02d:%02d".format(hour, minute)
        }
    }

    fun setDiscreetNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setDiscreetNotificationsEnabled(enabled)
            container.protectionAgentController.syncBackgroundServiceState()
            _snackbarMessage.value = locStr(
                if (enabled) R.string.msg_discreet_notif_enabled else R.string.msg_discreet_notif_disabled
            )
        }
    }

    fun openPrivateContentNciiIncident() {
        _editingIncident.value = null
        _incidentFormDraft.value = IncidentPrefillDraft(
            category = IncidentCategory.NON_CONSENSUAL_SHARING,
            platform = IncidentPlatform.OTHER,
            incidentDate = currentLocalDateString(),
            incidentTime = currentLocalTimeString(),
            evidenceNotes = locStr(R.string.pcp_prefill_ncii_note),
            showFollowUpSupportLinks = true
        )
        _isIncidentFormOpen.value = true
    }

    fun lockAllSensitiveScreensForQuickExit() {
        lockVault()
        closeIncidentForm()
        dismissWarningWindow()
        _pendingPdfExport.value = false
        clearRestorePreview()
        _isCamouflageUnlocked.value = false
    }

    // --- Part 2: Streak Mode Camouflage & Habit Tracker ---
    fun verifyStreakPinAndUnlock(pin: String, onResult: (Boolean) -> Unit) {
        val settings = privacySettings.value
        if (!settings.hasVaultPinConfigured) {
            _isCamouflageUnlocked.value = true
            onResult(true)
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) {
                runCatching {
                    PinSecurityManager.verifyPin(
                        pin = pin,
                        storedHashHex = settings.vaultPinHash,
                        storedSaltHex = settings.vaultPinSalt
                    )
                }.getOrDefault(false)
            }
            if (ok) {
                _isCamouflageUnlocked.value = true
            }
            // Silent when wrong: never emit snackbar or error state to keep camouflage discreet
            onResult(ok)
        }
    }

    fun unlockCamouflageViaBiometric() {
        _isCamouflageUnlocked.value = true
    }

    fun lockToStreakFront() {
        _isCamouflageUnlocked.value = false
    }

    fun acceptCamouflageConsent() {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setCamouflageConsentAccepted(true)
        }
    }

    fun enableStreakModeWithConsent() {
        viewModelScope.launch {
            val settings = privacySettings.value
            if (!settings.hasVaultPinConfigured) {
                _snackbarMessage.value = locStr(R.string.streak_requires_pin_msg)
                return@launch
            }
            runCatching {
                container.habitStreakRepository.seedDefaultHabitIfEmpty(
                    locStr(CamouflageConfig.DEFAULT_HABIT_NAME_RES)
                )
                container.privacyPreferencesRepository.setCamouflageConsentAccepted(true)
                container.privacyPreferencesRepository.setStreakModeEnabled(true)
                container.privacyPreferencesRepository.setDiscreetNotificationsEnabled(true)
                container.privacyPreferencesRepository.setDisguisePreset(AppDisguisePreset.STREAKS.storageKey)
                withContext(Dispatchers.IO) {
                    DisguiseModeManager.applyPreset(appContext, AppDisguisePreset.STREAKS)
                }
                _isCamouflageUnlocked.value = true
                container.protectionAgentController.syncBackgroundServiceState()
            }.onSuccess {
                _snackbarMessage.value = locStr(R.string.msg_streak_mode_enabled)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "StreakMode", err)
                _snackbarMessage.value = err.message ?: locStr(R.string.error_generic_title)
            }
        }
    }

    fun disableStreakMode() {
        viewModelScope.launch {
            runCatching {
                container.privacyPreferencesRepository.setStreakModeEnabled(false)
                if (AppDisguisePreset.fromStorageKey(privacySettings.value.disguisePreset) == AppDisguisePreset.STREAKS) {
                    container.privacyPreferencesRepository.setDisguisePreset(AppDisguisePreset.DEFAULT.storageKey)
                    withContext(Dispatchers.IO) {
                        DisguiseModeManager.applyPreset(appContext, AppDisguisePreset.DEFAULT)
                    }
                }
                container.protectionAgentController.syncBackgroundServiceState()
            }.onSuccess {
                _snackbarMessage.value = locStr(R.string.msg_streak_mode_disabled)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "StreakMode", err)
                _snackbarMessage.value = err.message ?: locStr(R.string.error_generic_title)
            }
        }
    }

    fun addHabit(title: String, targetDaysPerWeek: Int = 7) {
        if (title.isBlank()) return
        viewModelScope.launch {
            runCatching {
                container.habitStreakRepository.addHabit(title, targetDaysPerWeek)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "HabitAdd", err)
            }
        }
    }

    fun toggleHabitToday(habitId: Long) {
        viewModelScope.launch {
            runCatching {
                container.habitStreakRepository.toggleCheckinForDay(habitId)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "HabitToggle", err)
            }
        }
    }

    fun deleteHabit(habitId: Long) {
        viewModelScope.launch {
            runCatching {
                container.habitStreakRepository.deleteHabit(habitId)
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "HabitDelete", err)
            }
        }
    }

    // --- Feature B: Encrypted Backup & Restore ---
    fun setBackupReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setBackupReminderEnabled(enabled)
        }
    }

    fun setBackupReminderThreshold(threshold: Int) {
        viewModelScope.launch {
            container.privacyPreferencesRepository.setBackupReminderThreshold(threshold)
        }
    }

    fun regenerateSuggestedPassphrase() {
        _backupState.update {
            it.copy(suggestedPassphrase = PassphraseKdfManager.suggestWordsPassphrase())
        }
    }

    fun setOrChangeRecoveryPassphrase(
        currentPassphrase: String?,
        newPassphrase: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            val validation = PassphraseKdfManager.validatePassphrase(newPassphrase)
            if (!validation.isValid) {
                onResult(false, locStr(R.string.backup_passphrase_weak_error))
                return@launch
            }
            val alreadyConfigured = privacySettings.value.recoveryPassphraseConfigured
            if (alreadyConfigured) {
                val cur = currentPassphrase.orEmpty()
                val verified = withContext(Dispatchers.IO) {
                    container.passphraseKdfManager.verifyCurrentRecoveryPassphrase(cur.toCharArray())
                }
                if (!verified) {
                    onResult(false, locStr(R.string.backup_current_passphrase_wrong))
                    return@launch
                }
            }
            _backupState.update { it.copy(isBusy = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    container.passphraseKdfManager.setOrChangeRecoveryPassphrase(newPassphrase.toCharArray())
                }
            }
            if (result.isSuccess) {
                container.privacyPreferencesRepository.setRecoveryPassphraseConfigured(true)
                _backupState.update {
                    it.copy(isBusy = false, statusMessage = locStr(R.string.msg_recovery_passphrase_saved))
                }
                _snackbarMessage.value = locStr(R.string.msg_recovery_passphrase_saved)
                onResult(true, null)
            } else {
                _backupState.update { it.copy(isBusy = false) }
                onResult(false, result.exceptionOrNull()?.message ?: locStr(R.string.msg_backup_failed))
            }
        }
    }

    fun prepareRecoveryCardExport() {
        val text = PassphraseKdfManager.buildPlainLanguageRecoveryCard()
        _backupState.update { it.copy(pendingRecoveryCardText = text) }
    }

    fun clearPendingRecoveryCard() {
        _backupState.update { it.copy(pendingRecoveryCardText = null) }
    }

    fun writeRecoveryCardToUri(uri: Uri) {
        val text = _backupState.value.pendingRecoveryCardText ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    }
                    true
                }.getOrDefault(false)
            }
            _backupState.update { it.copy(pendingRecoveryCardText = null) }
            _snackbarMessage.value = locStr(
                if (ok) R.string.msg_recovery_card_saved else R.string.msg_backup_failed
            )
        }
    }

    fun createAndWriteBackupToUri(
        uri: Uri,
        passphrase: String,
        onDone: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            _backupState.update { it.copy(isBusy = true, statusMessage = null) }
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = container.encryptedBackupManager.createEncryptedBackupBytes(
                        passphrase = passphrase.toCharArray()
                    )
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: error("Could not open destination output stream")
                }
            }
            if (outcome.isSuccess) {
                container.privacyPreferencesRepository.markBackupCompleted()
                _backupState.update {
                    it.copy(isBusy = false, statusMessage = locStr(R.string.msg_backup_exported))
                }
                _snackbarMessage.value = locStr(R.string.msg_backup_exported)
                onDone(true)
            } else {
                _backupState.update { it.copy(isBusy = false) }
                _snackbarMessage.value = outcome.exceptionOrNull()?.message ?: locStr(R.string.msg_backup_failed)
                onDone(false)
            }
        }
    }

    fun createAndShareBackupFile(
        passphrase: String,
        onReadyToShare: (Uri) -> Unit
    ) {
        viewModelScope.launch {
            _backupState.update { it.copy(isBusy = true, statusMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = container.encryptedBackupManager.createEncryptedBackupBytes(
                        passphrase = passphrase.toCharArray()
                    )
                    val shareDir = File(appContext.cacheDir, "backups_share").apply { mkdirs() }
                    val stamp = currentLocalDateString().replace("-", "")
                    val outFile = File(shareDir, "safeher-backup-$stamp.shbak")
                    outFile.writeBytes(bytes)
                    FileProvider.getUriForFile(
                        appContext,
                        "${appContext.packageName}.fileprovider",
                        outFile
                    )
                }
            }
            if (result.isSuccess) {
                container.privacyPreferencesRepository.markBackupCompleted()
                _backupState.update {
                    it.copy(isBusy = false, statusMessage = locStr(R.string.msg_backup_exported))
                }
                onReadyToShare(result.getOrThrow())
            } else {
                _backupState.update { it.copy(isBusy = false) }
                _snackbarMessage.value = result.exceptionOrNull()?.message ?: locStr(R.string.msg_backup_failed)
            }
        }
    }

    fun inspectBackupUri(uri: Uri, passphrase: String) {
        viewModelScope.launch {
            _backupState.update { it.copy(isBusy = true, inspectError = null, inspectSummary = null) }
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                _backupState.update {
                    it.copy(isBusy = false, inspectError = locStr(R.string.msg_backup_read_error))
                }
                return@launch
            }
            when (val res = container.encryptedBackupManager.inspectBackupBytes(bytes, passphrase.toCharArray())) {
                is BackupInspectResult.Success -> {
                    pendingInspectResult = res
                    _backupState.update {
                        it.copy(isBusy = false, inspectSummary = res.summary, inspectError = null)
                    }
                }
                is BackupInspectResult.Failure -> {
                    pendingInspectResult = null
                    _backupState.update {
                        it.copy(isBusy = false, inspectSummary = null, inspectError = res.reason)
                    }
                }
            }
        }
    }

    fun applyBackupRestore(mode: RestoreMode, onDone: () -> Unit = {}) {
        val inspect = pendingInspectResult ?: return
        viewModelScope.launch {
            _backupState.update { it.copy(isBusy = true) }
            val result = runCatching {
                container.encryptedBackupManager.applyRestore(inspect, mode)
            }
            if (result.isSuccess) {
                val counts = result.getOrThrow()
                pendingInspectResult = null
                _backupState.update {
                    it.copy(
                        isBusy = false,
                        inspectSummary = null,
                        inspectError = null,
                        statusMessage = locStr(
                            R.string.msg_backup_restored,
                            counts.incidentsRestored,
                            counts.evidenceRestored,
                            counts.stalkingEntriesRestored
                        )
                    )
                }
                _snackbarMessage.value = locStr(
                    R.string.msg_backup_restored,
                    counts.incidentsRestored,
                    counts.evidenceRestored,
                    counts.stalkingEntriesRestored
                )
                onDone()
            } else {
                _backupState.update {
                    it.copy(
                        isBusy = false,
                        inspectError = result.exceptionOrNull()?.message ?: locStr(R.string.msg_backup_failed)
                    )
                }
            }
        }
    }

    fun clearRestorePreview() {
        pendingInspectResult = null
        _backupState.update {
            it.copy(inspectSummary = null, inspectError = null)
        }
    }

    fun deleteAllLocalData(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching {
                container.evidenceVaultRepository.deleteAllLocalData()
                container.incidentAssistantRepository.clearAll()
                container.stalkingTrackerRepository.clearAll()
                container.habitStreakRepository.clearAll()
                container.database.allowListDao().clearAll()
                container.database.protectionHealthDao().clearAll()
                container.database.suppressedRuleDao().clearAll()
                container.textThreatEngine.clearOverrides()
                withContext(Dispatchers.IO) {
                    container.passphraseKdfManager.wipeRecoveryEnvelope()
                    container.vaultKeyManager.wipeKeys()
                    DiagnosticsLogger.clearLogs(appContext)
                }
                container.privacyPreferencesRepository.setRecoveryPassphraseConfigured(false)
                withContext(Dispatchers.IO) {
                    DisguiseModeManager.applyPreset(appContext, AppDisguisePreset.DEFAULT)
                }
                container.privacyPreferencesRepository.setDisguisePreset(AppDisguisePreset.DEFAULT.storageKey)
                container.privacyPreferencesRepository.setDiscreetNotificationsEnabled(false)
                container.privacyPreferencesRepository.setStreakModeEnabled(false)
                container.privacyPreferencesRepository.setCamouflageConsentAccepted(false)
                _isCamouflageUnlocked.value = false
                container.protectionAgentController.syncBackgroundServiceState()
            }.onFailure { err ->
                DiagnosticsLogger.logError(appContext, "DeleteAllLocalData", err)
            }
            lockoutCountdownJob?.cancel()
            lockoutUntilEpochMs = 0L
            _diagnosticLogs.value = emptyList()
            _vaultState.value = VaultUiState()
            _backupState.value = BackupUiState()
            pendingInspectResult = null
            _activeWarningAlert.value = null
            _blockGuideAppPackage.value = null
            _blockGuidePlan.value = null
            _isIncidentFormOpen.value = false
            _editingIncident.value = null
            _incidentFormDraft.value = null
            _requestedEvidenceTab.value = 0
            _pendingPdfExport.value = false
            _showPostSaveSupportDialog.value = false
            _snackbarMessage.value = locStr(R.string.msg_all_data_erased)
            onComplete()
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun isKeystoreActive(): Boolean = _isKeystoreActive.value

    companion object {
        const val SAMPLE_TEST_ALERT_ID = -999L
    }

    class Factory(
        private val context: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SafeHerViewModel(context.applicationContext, container) as T
        }
    }
}
