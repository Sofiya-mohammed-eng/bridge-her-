package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.security.CamouflageConfig
import com.example.security.QuickExitHelper
import com.example.security.WindowPrivacyController
import com.example.service.GalleryMediaWatcher
import com.example.service.SafeHerMediaProjectionService
import com.example.ui.components.BlockGuideDialog
import com.example.ui.components.ProtectiveWarningDialog
import com.example.ui.components.SafeHerTopLanguageBar
import com.example.ui.i18n.LocalLocalizedContext
import com.example.ui.i18n.appStr
import com.example.ui.i18n.createLocalizedContext
import com.example.ui.navigation.SafeHerRoute
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EvidenceAssistantScreen
import com.example.ui.screens.EvidenceVaultScreen
import com.example.ui.screens.FindHelpEthiopiaScreen
import com.example.ui.screens.HabitStreakFrontScreen
import com.example.ui.screens.HelperModeScreen
import com.example.ui.screens.OnboardingChecklistScreen
import com.example.ui.screens.PrivateContentProtectionScreen
import com.example.ui.screens.ProtectionAgentScreen
import com.example.ui.screens.ProtectionHealthScreen
import com.example.ui.screens.SafetyCenterScreen
import com.example.ui.screens.SafetyHubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SafeHerTheme
import com.example.ui.viewmodel.SafeHerViewModel

private data class NavTabItem(
    val route: SafeHerRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : FragmentActivity() {

    private var pendingIntentHandler: ((Intent?) -> Unit)? = null
    private var initialIntentConsumed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as SafeHerApplication

        setContent {
            val viewModel: SafeHerViewModel = viewModel(
                factory = SafeHerViewModel.Factory(applicationContext, app.container)
            )

            SafeHerTheme {
                SafeHerRootApp(
                    viewModel = viewModel,
                    initialIntent = if (!initialIntentConsumed) intent.also { initialIntentConsumed = true } else null,
                    registerNewIntentHandler = { handler -> pendingIntentHandler = handler }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIntentHandler?.invoke(intent)
    }
}

@Composable
fun SafeHerRootApp(
    viewModel: SafeHerViewModel,
    initialIntent: Intent? = null,
    registerNewIntentHandler: ((Intent?) -> Unit) -> Unit = {}
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val isSettingsLoaded by viewModel.isSettingsLoaded.collectAsStateWithLifecycle()
    val privacySettings by viewModel.privacySettings.collectAsStateWithLifecycle()
    val habitsWithStreaks by viewModel.habitsWithStreaks.collectAsStateWithLifecycle()
    val isCamouflageUnlocked by viewModel.isCamouflageUnlocked.collectAsStateWithLifecycle()
    val isKeystoreActive by viewModel.isKeystoreActiveState.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val evidenceList by viewModel.filteredEvidence.collectAsStateWithLifecycle()
    val allEvidence by viewModel.evidenceRecords.collectAsStateWithLifecycle()
    val integrations by viewModel.integrations.collectAsStateWithLifecycle()
    val allowListEntries by viewModel.allowListEntries.collectAsStateWithLifecycle()
    val healthEvents by viewModel.healthEvents.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionSnapshot.collectAsStateWithLifecycle()
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val activeWarningAlert by viewModel.activeWarningAlert.collectAsStateWithLifecycle()
    val activeWarningMediaUri by viewModel.activeWarningMediaUri.collectAsStateWithLifecycle()
    val blockGuidePkg by viewModel.blockGuideAppPackage.collectAsStateWithLifecycle()
    val blockGuidePlan by viewModel.blockGuidePlan.collectAsStateWithLifecycle()
    val pendingCrashReport by viewModel.pendingCrashReport.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val screenCheckResult by viewModel.latestScreenCheckResult.collectAsStateWithLifecycle()

    val incidentsUiState by viewModel.incidentsUiState.collectAsStateWithLifecycle()
    val incidents = incidentsUiState.items
    val incidentTimelineGroups by viewModel.incidentTimelineGroups.collectAsStateWithLifecycle()
    val timelinePatternSummary by viewModel.timelinePatternSummary.collectAsStateWithLifecycle()
    val requestedEvidenceTab by viewModel.requestedEvidenceTab.collectAsStateWithLifecycle()
    val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
    val diagnosticsLoading by viewModel.diagnosticsLoading.collectAsStateWithLifecycle()
    val stalkingEntries by viewModel.stalkingEntries.collectAsStateWithLifecycle()
    val stalkingPatternSummary by viewModel.stalkingPatternSummary.collectAsStateWithLifecycle()
    val isIncidentFormOpen by viewModel.isIncidentFormOpen.collectAsStateWithLifecycle()
    val incidentFormDraft by viewModel.incidentFormDraft.collectAsStateWithLifecycle()
    val editingIncident by viewModel.editingIncident.collectAsStateWithLifecycle()
    val screenshotBlockReason by viewModel.screenshotBlockReason.collectAsStateWithLifecycle()
    val pendingPdfExport by viewModel.pendingPdfExport.collectAsStateWithLifecycle()
    val showPostSaveSupportDialog by viewModel.showPostSaveSupportDialog.collectAsStateWithLifecycle()
    val backupState by viewModel.backupState.collectAsStateWithLifecycle()

    val localizedContext = remember(context, privacySettings.selectedLanguage) {
        createLocalizedContext(context, privacySettings.selectedLanguage)
    }

    fun navigateTo(route: SafeHerRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openSubScreen(route: SafeHerRoute) {
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    LaunchedEffect(Unit) {
        val intentCallback: (Intent?) -> Unit = { incoming ->
            viewModel.handleIncomingShareIntent(
                intent = incoming,
                onNavigateToEvidenceAssistant = { openSubScreen(SafeHerRoute.EvidenceAssistant) }
            )
        }
        registerNewIntentHandler(intentCallback)
        if (initialIntent != null) {
            intentCallback(initialIntent)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val postNotificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions()
        if (GalleryMediaWatcher.hasMediaReadPermission(context)) {
            viewModel.setGalleryWatcherEnabled(true)
        }
    }

    fun launchMediaPermissionPrompt() {
        val perms = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        runCatching {
            mediaPermissionLauncher.launch(perms)
        }.onFailure {
            viewModel.showUserMessage("Media permission prompt unavailable on this device.")
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            runCatching {
                viewModel.setScreenCaptureConsent(true)
                val serviceIntent = SafeHerMediaProjectionService.createStartIntent(
                    context = context,
                    resultCode = result.resultCode,
                    data = result.data!!
                )
                ContextCompat.startForegroundService(context, serviceIntent)
            }.onFailure {
                viewModel.showUserMessage("Screen safety check could not start on this device.")
            }
        }
    }

    fun requestOneShotScreenCheck() {
        runCatching {
            val pm = context.getSystemService(MediaProjectionManager::class.java)
            if (pm != null) {
                mediaProjectionLauncher.launch(pm.createScreenCaptureIntent())
            } else {
                viewModel.showUserMessage("Screen capture service unavailable on this device.")
            }
        }.onFailure {
            viewModel.showUserMessage("Unable to request screen capture permission.")
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val hostActivity = context as? Activity
    val isSensitiveScreenActive = currentDestination != null && (
        currentDestination.hasRoute(SafeHerRoute.Vault::class) ||
            currentDestination.hasRoute(SafeHerRoute.EvidenceAssistant::class) ||
            currentDestination.hasRoute(SafeHerRoute.PrivateContentProtection::class) ||
            currentDestination.hasRoute(SafeHerRoute.BackupRestore::class)
        )

    val showStreakPublicFront = isSettingsLoaded && privacySettings.streakModeEnabled && !isCamouflageUnlocked

    LaunchedEffect(hostActivity, isSensitiveScreenActive, showStreakPublicFront) {
        WindowPrivacyController.syncFlagSecure(hostActivity, isSensitiveScreenActive && !showStreakPublicFront)
    }

    LaunchedEffect(hostActivity, showStreakPublicFront, localizedContext) {
        WindowPrivacyController.applyTaskDescription(
            activity = hostActivity,
            streakModeActive = showStreakPublicFront,
            neutralLabel = localizedContext.getString(CamouflageConfig.NEUTRAL_APP_NAME_RES),
            defaultLabel = localizedContext.getString(R.string.app_name)
        )
    }

    fun triggerQuickExit() {
        QuickExitHelper.executeQuickExit(
            context = context,
            activity = hostActivity,
            onClearSensitiveUiState = viewModel::lockAllSensitiveScreensForQuickExit
        )
    }

    CompositionLocalProvider(LocalLocalizedContext provides localizedContext) {
        if (showStreakPublicFront) {
            HabitStreakFrontScreen(
                habits = habitsWithStreaks,
                biometricEnabled = privacySettings.biometricLockEnabled,
                hasVaultPinConfigured = privacySettings.hasVaultPinConfigured,
                onToggleHabitToday = viewModel::toggleHabitToday,
                onAddHabit = viewModel::addHabit,
                onDeleteHabit = viewModel::deleteHabit,
                onVerifySecretPin = viewModel::verifyStreakPinAndUnlock,
                onUnlockViaBiometric = viewModel::unlockCamouflageViaBiometric
            )
            return@CompositionLocalProvider
        }
        // Bottom Nav swapped: Scanner -> Safety Hub (Home, Agent, Alerts, Vault, Safety Hub, Privacy)
        val navItems = listOf(
            NavTabItem(SafeHerRoute.Dashboard, appStr(R.string.nav_home), Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
            NavTabItem(SafeHerRoute.ProtectionAgent, appStr(R.string.nav_agent), Icons.Filled.Shield, Icons.Outlined.Shield, "nav_agent"),
            NavTabItem(SafeHerRoute.Alerts, appStr(R.string.nav_alerts), Icons.Filled.NotificationsActive, Icons.Outlined.NotificationsActive, "nav_alerts"),
            NavTabItem(SafeHerRoute.Vault, appStr(R.string.nav_vault), Icons.Filled.Lock, Icons.Outlined.Lock, "nav_vault"),
            NavTabItem(SafeHerRoute.SafetyHub, appStr(R.string.nav_safety_hub), Icons.Filled.HealthAndSafety, Icons.Outlined.HealthAndSafety, "nav_safety_hub"),
            NavTabItem(SafeHerRoute.Settings, appStr(R.string.nav_settings), Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    SafeHerTopLanguageBar(
                        selectedLanguage = privacySettings.selectedLanguage,
                        onSelectLanguage = viewModel::selectTopLanguageTab
                    )
                },
                bottomBar = {
                    if (!isWideScreen) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            navItems.forEach { item ->
                                val selected = currentDestination?.hasRoute(item.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = item.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            navItems.forEach { item ->
                                val selected = currentDestination?.hasRoute(item.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = SafeHerRoute.Dashboard
                        ) {
                            composable<SafeHerRoute.Dashboard> {
                                DashboardScreen(
                                    privacySettings = privacySettings,
                                    alerts = alerts,
                                    evidenceCount = allEvidence.size,
                                    integrations = integrations,
                                    permissions = permissions,
                                    onToggleProtection = viewModel::toggleProtectionAgent,
                                    onOpenAlert = { viewModel.openAlertWarning(it) },
                                    onNavigateToAgent = { navigateTo(SafeHerRoute.ProtectionAgent) },
                                    onNavigateToVault = { navigateTo(SafeHerRoute.Vault) },
                                    onNavigateToSafetyHub = { navigateTo(SafeHerRoute.SafetyHub) },
                                    onNavigateToHealth = { openSubScreen(SafeHerRoute.ProtectionHealth) },
                                    onNavigateToOnboarding = { openSubScreen(SafeHerRoute.OnboardingChecklist) },
                                    onPauseOneHour = viewModel::pauseProtectionOneHour,
                                    onResumeFromPause = viewModel::resumeProtectionFromPause
                                )
                            }

                            composable<SafeHerRoute.ProtectionAgent> {
                                ProtectionAgentScreen(
                                    privacySettings = privacySettings,
                                    permissions = permissions,
                                    integrations = integrations,
                                    latestScreenCheckResult = screenCheckResult,
                                    onToggleProtection = viewModel::toggleProtectionAgent,
                                    onToggleAppIntegration = viewModel::toggleAppIntegration,
                                    onRequestNotificationAccess = viewModel::openNotificationSettings,
                                    onRequestAccessibilityAccess = viewModel::openAccessibilitySettings,
                                    onRequestPostNotifications = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            runCatching {
                                                postNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }.onFailure {
                                                viewModel.showUserMessage("Please enable notifications in Android Settings.")
                                            }
                                        }
                                    },
                                    onRequestMediaAccessWithConsent = ::launchMediaPermissionPrompt,
                                    onRequestOverlayAccess = viewModel::openOverlaySettings,
                                    onRequestOneShotScreenCheck = ::requestOneShotScreenCheck,
                                    onNavigateToSafetyHub = { navigateTo(SafeHerRoute.SafetyHub) },
                                    onNavigateToOnboarding = { openSubScreen(SafeHerRoute.OnboardingChecklist) },
                                    onNavigateToHealth = { openSubScreen(SafeHerRoute.ProtectionHealth) },
                                    onTestProtection = viewModel::triggerSampleProtectionTest,
                                    onOpenHelperMode = { openSubScreen(SafeHerRoute.HelperMode) },
                                    onAcceptOwnerConsent = viewModel::acceptCamouflageConsent
                                )
                            }

                            composable<SafeHerRoute.Alerts> {
                                AlertsScreen(
                                    alerts = alerts,
                                    onOpenAlert = { viewModel.openAlertWarning(it) },
                                    onDocumentIncident = { alert ->
                                        viewModel.openEvidenceAssistantFromAlert(alert)
                                        openSubScreen(SafeHerRoute.EvidenceAssistant)
                                    }
                                )
                            }

                            composable<SafeHerRoute.Vault> {
                                EvidenceVaultScreen(
                                    privacySettings = privacySettings,
                                    vaultState = vaultState,
                                    evidenceList = evidenceList,
                                    isKeystoreActive = isKeystoreActive,
                                    onSetupPin = viewModel::setupOrChangeVaultPin,
                                    onUnlockWithPin = viewModel::unlockVaultWithPin,
                                    onUnlockViaBiometric = viewModel::unlockVaultViaBiometric,
                                    onLockVault = viewModel::lockVault,
                                    onSearchChange = viewModel::updateVaultSearch,
                                    onCategoryFilterChange = viewModel::updateVaultCategoryFilter,
                                    onOpenDetail = viewModel::openEvidenceDetail,
                                    onCloseDetail = viewModel::closeEvidenceDetail,
                                    onAttachScreenshot = viewModel::attachManualScreenshotToEvidence,
                                    onPrepareExport = viewModel::prepareExportReport,
                                    onConfirmExportUri = viewModel::writeExportToUri,
                                    onCancelExport = viewModel::clearPendingExport,
                                    onDeleteEvidence = viewModel::deleteEvidence,
                                    onOpenBackupRestore = { openSubScreen(SafeHerRoute.BackupRestore) },
                                    onQuickExit = ::triggerQuickExit,
                                    isSettingsLoaded = isSettingsLoaded,
                                    onAddManualEvidence = viewModel::createManualVaultEvidence,
                                    onRetryKeystoreCheck = viewModel::retryVaultKeystoreCheck
                                )
                            }

                            composable<SafeHerRoute.Settings> {
                                SettingsScreen(
                                    privacySettings = privacySettings,
                                    permissions = permissions,
                                    integrations = integrations,
                                    allowListEntries = allowListEntries,
                                    isKeystoreActive = isKeystoreActive,
                                    incidentCount = incidents.size,
                                    stalkingCount = stalkingEntries.size,
                                    onToggleProtection = viewModel::toggleProtectionAgent,
                                    onPauseOneHour = viewModel::pauseProtectionOneHour,
                                    onResumeFromPause = viewModel::resumeProtectionFromPause,
                                    onToggleHideHighRiskNotifications = viewModel::setHideHighRiskNotifications,
                                    onToggleFloatingOverlay = viewModel::setFloatingOverlayEnabled,
                                    onToggleFallbackNotifications = viewModel::setFallbackNotificationsEnabled,
                                    onToggleGalleryWatcher = viewModel::setGalleryWatcherEnabled,
                                    onRequestMediaAccessWithConsent = ::launchMediaPermissionPrompt,
                                    onRequestOverlayAccess = viewModel::openOverlaySettings,
                                    onAddAllowListEntry = viewModel::addAllowListEntry,
                                    onRemoveAllowListEntry = viewModel::removeAllowListEntry,
                                    onToggleBiometric = viewModel::setBiometricLockEnabled,
                                    onSelectLanguage = viewModel::setLanguagePreference,
                                    onToggleAutoLanguageDetection = viewModel::setAutoLanguageDetection,
                                    onSelectManualEngineLanguage = viewModel::setManualEngineLanguage,
                                    onClearSuppressedRules = viewModel::clearSuppressedRules,
                                    onSetRetentionDays = viewModel::setRetentionDays,
                                    onChangeVaultPin = viewModel::setupOrChangeVaultPin,
                                    onDeleteAllLocalData = viewModel::deleteAllLocalData,
                                    onNavigateToAgent = { navigateTo(SafeHerRoute.ProtectionAgent) },
                                    onNavigateToOnboarding = { openSubScreen(SafeHerRoute.OnboardingChecklist) },
                                    onNavigateToHealth = { openSubScreen(SafeHerRoute.ProtectionHealth) },
                                    onOpenHelperMode = { openSubScreen(SafeHerRoute.HelperMode) },
                                    onSelectDisguisePreset = viewModel::setDisguisePreset,
                                    onToggleDiscreetNotifications = viewModel::setDiscreetNotificationsEnabled,
                                    onEnableStreakModeWithConsent = viewModel::enableStreakModeWithConsent,
                                    onDisableStreakMode = viewModel::disableStreakMode,
                                    onLockToStreakFront = viewModel::lockToStreakFront,
                                    onNavigateToBackup = { openSubScreen(SafeHerRoute.BackupRestore) },
                                    diagnosticLogs = diagnosticLogs,
                                    diagnosticsLoading = diagnosticsLoading,
                                    onRefreshDiagnostics = viewModel::refreshDiagnostics,
                                    onCopyDiagnosticsLogs = viewModel::onDiagnosticsLogsCopied,
                                    onClearDiagnostics = viewModel::clearDiagnostics
                                )
                            }

                            composable<SafeHerRoute.SafetyHub> {
                                SafetyHubScreen(
                                    incidentCount = incidents.size,
                                    stalkingEntryCount = stalkingEntries.count { it.convertedIncidentId == null },
                                    stalkingPatternDetected = timelinePatternSummary.patternDetected || stalkingPatternSummary.patternDetected,
                                    onOpenEvidenceAssistant = {
                                        viewModel.selectEvidenceTab(0)
                                        openSubScreen(SafeHerRoute.EvidenceAssistant)
                                    },
                                    onOpenStalkingTracker = {
                                        viewModel.selectEvidenceTab(1)
                                        openSubScreen(SafeHerRoute.EvidenceAssistant)
                                    },
                                    onOpenPrivateContentProtection = { openSubScreen(SafeHerRoute.PrivateContentProtection) },
                                    onOpenSafetyCenter = { openSubScreen(SafeHerRoute.SafetyCenter) },
                                    onOpenFindHelpEthiopia = { openSubScreen(SafeHerRoute.FindHelpEthiopia) },
                                    onBack = {
                                        if (!navController.popBackStack()) {
                                            navigateTo(SafeHerRoute.Dashboard)
                                        }
                                    }
                                )
                            }

                            composable<SafeHerRoute.EvidenceAssistant> {
                                EvidenceAssistantScreen(
                                    incidents = incidents,
                                    isFormOpen = isIncidentFormOpen,
                                    editingIncident = editingIncident,
                                    prefillDraft = incidentFormDraft,
                                    screenshotBlockReason = screenshotBlockReason,
                                    pendingPdfExport = pendingPdfExport,
                                    showPostSaveSupportDialog = showPostSaveSupportDialog,
                                    onOpenNewForm = viewModel::openNewIncidentForm,
                                    onOpenEditForm = viewModel::openEditIncidentForm,
                                    onCloseForm = viewModel::closeIncidentForm,
                                    onSaveIncident = viewModel::saveIncident,
                                    onDeleteIncident = viewModel::deleteIncident,
                                    onScreenScreenshot = viewModel::screenAndAttachScreenshot,
                                    onDismissScreenshotBlocked = viewModel::dismissScreenshotBlockedDialog,
                                    onRequestPdfExport = viewModel::requestPdfExport,
                                    onCancelPdfExport = viewModel::cancelPdfExport,
                                    onConfirmPdfUri = viewModel::exportIncidentsPdfToUri,
                                    onDismissPostSaveSupport = viewModel::dismissPostSaveSupportDialog,
                                    onNavigateToFindHelp = { openSubScreen(SafeHerRoute.FindHelpEthiopia) },
                                    onNavigateToSafetyCenter = { openSubScreen(SafeHerRoute.SafetyCenter) },
                                    onQuickExit = ::triggerQuickExit,
                                    onBack = { navController.popBackStack() },
                                    isLoading = incidentsUiState.isLoading,
                                    errorMessage = incidentsUiState.errorMessage,
                                    failedDecryptCount = incidentsUiState.failedDecryptCount,
                                    onRetry = viewModel::retryLoadIncidents,
                                    timelineGroups = incidentTimelineGroups,
                                    timelinePatternSummary = timelinePatternSummary,
                                    selectedTab = requestedEvidenceTab,
                                    onSelectTab = viewModel::selectEvidenceTab,
                                    onScreenMultipleImages = viewModel::screenAndPrepareAttachmentImages,
                                    onScreenVideo = viewModel::screenAndPrepareAttachmentVideo,
                                    onInspectChatExport = viewModel::prepareChatExportAttachment,
                                    onShowMessage = viewModel::showUserMessage
                                )
                            }

                            composable<SafeHerRoute.StalkingTracker> {
                                EvidenceAssistantScreen(
                                    incidents = incidents,
                                    isFormOpen = isIncidentFormOpen,
                                    editingIncident = editingIncident,
                                    prefillDraft = incidentFormDraft,
                                    screenshotBlockReason = screenshotBlockReason,
                                    pendingPdfExport = pendingPdfExport,
                                    showPostSaveSupportDialog = showPostSaveSupportDialog,
                                    onOpenNewForm = viewModel::openNewIncidentForm,
                                    onOpenEditForm = viewModel::openEditIncidentForm,
                                    onCloseForm = viewModel::closeIncidentForm,
                                    onSaveIncident = viewModel::saveIncident,
                                    onDeleteIncident = viewModel::deleteIncident,
                                    onScreenScreenshot = viewModel::screenAndAttachScreenshot,
                                    onDismissScreenshotBlocked = viewModel::dismissScreenshotBlockedDialog,
                                    onRequestPdfExport = viewModel::requestPdfExport,
                                    onCancelPdfExport = viewModel::cancelPdfExport,
                                    onConfirmPdfUri = viewModel::exportIncidentsPdfToUri,
                                    onDismissPostSaveSupport = viewModel::dismissPostSaveSupportDialog,
                                    onNavigateToFindHelp = { openSubScreen(SafeHerRoute.FindHelpEthiopia) },
                                    onNavigateToSafetyCenter = { openSubScreen(SafeHerRoute.SafetyCenter) },
                                    onQuickExit = ::triggerQuickExit,
                                    onBack = { navController.popBackStack() },
                                    isLoading = incidentsUiState.isLoading,
                                    errorMessage = incidentsUiState.errorMessage,
                                    failedDecryptCount = incidentsUiState.failedDecryptCount,
                                    onRetry = viewModel::retryLoadIncidents,
                                    timelineGroups = incidentTimelineGroups,
                                    timelinePatternSummary = timelinePatternSummary,
                                    selectedTab = 1,
                                    onSelectTab = viewModel::selectEvidenceTab,
                                    onScreenMultipleImages = viewModel::screenAndPrepareAttachmentImages,
                                    onScreenVideo = viewModel::screenAndPrepareAttachmentVideo,
                                    onInspectChatExport = viewModel::prepareChatExportAttachment,
                                    onShowMessage = viewModel::showUserMessage
                                )
                            }

                            composable<SafeHerRoute.PrivateContentProtection> {
                                PrivateContentProtectionScreen(
                                    onOpenFindHelp = { openSubScreen(SafeHerRoute.FindHelpEthiopia) },
                                    onOpenEvidenceAssistant = { openSubScreen(SafeHerRoute.EvidenceAssistant) },
                                    onDocumentNciiIncident = {
                                        viewModel.openPrivateContentNciiIncident()
                                        openSubScreen(SafeHerRoute.EvidenceAssistant)
                                    },
                                    onUserMessage = viewModel::showUserMessage,
                                    onQuickExit = ::triggerQuickExit,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable<SafeHerRoute.BackupRestore> {
                                BackupRestoreScreen(
                                    privacySettings = privacySettings,
                                    backupState = backupState,
                                    onRegenerateSuggestion = viewModel::regenerateSuggestedPassphrase,
                                    onSetOrChangePassphrase = viewModel::setOrChangeRecoveryPassphrase,
                                    onPrepareRecoveryCard = viewModel::prepareRecoveryCardExport,
                                    onWriteRecoveryCardUri = viewModel::writeRecoveryCardToUri,
                                    onClearPendingRecoveryCard = viewModel::clearPendingRecoveryCard,
                                    onWriteBackupUri = viewModel::createAndWriteBackupToUri,
                                    onShareBackupFile = viewModel::createAndShareBackupFile,
                                    onInspectBackupUri = viewModel::inspectBackupUri,
                                    onApplyRestore = viewModel::applyBackupRestore,
                                    onClearRestorePreview = viewModel::clearRestorePreview,
                                    onToggleBackupReminder = viewModel::setBackupReminderEnabled,
                                    onSelectBackupReminderThreshold = viewModel::setBackupReminderThreshold,
                                    onQuickExit = ::triggerQuickExit,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable<SafeHerRoute.SafetyCenter> {
                                SafetyCenterScreen(
                                    onOpenTracker = {
                                        viewModel.selectEvidenceTab(1)
                                        openSubScreen(SafeHerRoute.EvidenceAssistant)
                                    },
                                    onOpenEvidenceAssistant = {
                                        viewModel.selectEvidenceTab(0)
                                        openSubScreen(SafeHerRoute.EvidenceAssistant)
                                    },
                                    onOpenPrivateContentProtection = { openSubScreen(SafeHerRoute.PrivateContentProtection) },
                                    onOpenFindHelp = { openSubScreen(SafeHerRoute.FindHelpEthiopia) },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable<SafeHerRoute.FindHelpEthiopia> {
                                FindHelpEthiopiaScreen(
                                    onUserMessage = viewModel::showUserMessage,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable<SafeHerRoute.OnboardingChecklist> {
                                OnboardingChecklistScreen(
                                    permissions = permissions,
                                    onRequestNotificationAccess = viewModel::openNotificationSettings,
                                    onRequestPostNotifications = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            runCatching {
                                                postNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        }
                                    },
                                    onRequestAccessibilityAccess = viewModel::openAccessibilitySettings,
                                    onRequestMediaAccessWithConsent = ::launchMediaPermissionPrompt,
                                    onRequestBatteryOptimizationExemption = viewModel::openBatteryOptimizationSettings,
                                    onTestProtection = viewModel::triggerSampleProtectionTest,
                                    onOpenHelperMode = { openSubScreen(SafeHerRoute.HelperMode) },
                                    onFinishOnboarding = viewModel::markOnboardingCompleted,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable<SafeHerRoute.HelperMode> {
                                HelperModeScreen(
                                    onOpenGuidedSetup = { openSubScreen(SafeHerRoute.OnboardingChecklist) },
                                    onTestProtection = viewModel::triggerSampleProtectionTest,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable<SafeHerRoute.ProtectionHealth> {
                                ProtectionHealthScreen(
                                    privacySettings = privacySettings,
                                    permissions = permissions,
                                    healthEvents = healthEvents,
                                    onRequestNotificationAccess = viewModel::openNotificationSettings,
                                    onRequestAccessibilityAccess = viewModel::openAccessibilitySettings,
                                    onRebindListener = viewModel::requestNotificationListenerRebind,
                                    onRequestBatteryOptimizationExemption = viewModel::openBatteryOptimizationSettings,
                                    onResumeFromPause = viewModel::resumeProtectionFromPause,
                                    onOpenOnboarding = { openSubScreen(SafeHerRoute.OnboardingChecklist) },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }

        // CrashGuard local recovery dialog if a previous run terminated unexpectedly
        if (!pendingCrashReport.isNullOrBlank()) {
            AlertDialog(
                onDismissRequest = viewModel::dismissCrashRecovery,
                title = { Text(appStr(R.string.crash_recovery_title)) },
                text = {
                    Column {
                        Text(appStr(R.string.crash_recovery_body), style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    Button(onClick = viewModel::dismissCrashRecovery) {
                        Text(appStr(R.string.btn_understood))
                    }
                }
            )
        }

        // Protective Warning Window Overlay
        val warningAlert = activeWarningAlert
        if (warningAlert != null) {
            ProtectiveWarningDialog(
                alert = warningAlert,
                attachedMediaUri = activeWarningMediaUri,
                selectedLanguage = privacySettings.selectedLanguage,
                onReport = { _ ->
                    viewModel.openEvidenceAssistantFromAlert(warningAlert)
                    openSubScreen(SafeHerRoute.EvidenceAssistant)
                },
                onBlock = { viewModel.chooseBlockForAlert(warningAlert) },
                onSaveEvidence = { notes -> viewModel.captureEvidenceFromAlert(warningAlert, notes) },
                onDocumentIncident = {
                    viewModel.openEvidenceAssistantFromAlert(warningAlert)
                    openSubScreen(SafeHerRoute.EvidenceAssistant)
                },
                onIgnore = { viewModel.ignoreAlert(warningAlert) },
                onProceed = { viewModel.proceedAlert(warningAlert) },
                onMarkFalsePositive = { viewModel.markFalsePositive(warningAlert) },
                onDismiss = viewModel::dismissWarningWindow
            )
        }

        // Honest Block Guidance Dialog (SMS system settings vs 3P app guidance)
        val blockPkg = blockGuidePkg
        if (blockPkg != null) {
            BlockGuideDialog(
                packageName = blockPkg,
                blockPlan = blockGuidePlan,
                onOpenApp = { viewModel.openSourceAppForBlocking(blockPkg) },
                onDismiss = viewModel::dismissBlockGuide
            )
        }
    }
}
