package com.example

import android.app.Application
import android.content.Context
import com.example.agent.ProtectionAgentController
import com.example.ai.EthiopianTextThreatEngine
import com.example.ai.litert.MultilingualThreatEngine
import com.example.backup.EncryptedBackupManager
import com.example.backup.PassphraseKdfManager
import com.example.data.local.SafetyDatabase
import com.example.data.preferences.PrivacyPreferencesRepository
import com.example.evidence.EvidenceVaultRepository
import com.example.media.AudioSafetyAnalyzer
import com.example.media.ImageSafetyAnalyzer
import com.example.media.VideoSafetyAnalyzer
import com.example.safetyhub.IncidentAssistantRepository
import com.example.safetyhub.StalkingTrackerRepository
import com.example.safetyhub.SuspectIdentityRepository
import com.example.security.CrashGuardHandler
import com.example.security.DekMigrationManager
import com.example.security.HabitStreakRepository
import com.example.security.KeystoreCryptoManager
import com.example.security.VaultKeyManager
import com.example.service.AlertNotificationHelper
import com.example.work.VaultRetentionWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext ?: context

    val database: SafetyDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SafetyDatabase.getInstance(appContext)
    }
    val privacyPreferencesRepository: PrivacyPreferencesRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        PrivacyPreferencesRepository(appContext)
    }
    val multilingualThreatEngine: MultilingualThreatEngine? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        runCatching {
            MultilingualThreatEngine.fromContext(appContext)
        }.getOrNull()
    }
    val textThreatEngine: EthiopianTextThreatEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        EthiopianTextThreatEngine(
            context = appContext,
            liteRtEngine = if (BuildConfig.ENABLE_NEURAL_CLASSIFIER) multilingualThreatEngine else null
        )
    }
    val visualSafetyClassifier by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        runCatching {
            com.example.ai.litert.LiteRtVisualSafetyClassifier.fromContext(appContext)
        }.getOrNull()
    }
    val imageSafetyAnalyzer: ImageSafetyAnalyzer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ImageSafetyAnalyzer(
            textEngine = textThreatEngine,
            ocrEngineProvider = { com.example.media.MlKitLatinOcrEngine() },
            visualClassifierProvider = { visualSafetyClassifier }
        )
    }
    val videoSafetyAnalyzer: VideoSafetyAnalyzer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        VideoSafetyAnalyzer(imageSafetyAnalyzer, textEngine = textThreatEngine)
    }
    val audioSafetyAnalyzer: AudioSafetyAnalyzer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AudioSafetyAnalyzer(textThreatEngine)
    }

    val cryptoManager: KeystoreCryptoManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        KeystoreCryptoManager()
    }
    val vaultKeyManager: VaultKeyManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        VaultKeyManager(
            context = appContext,
            kekCryptoManager = cryptoManager
        )
    }
    val passphraseKdfManager: PassphraseKdfManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        PassphraseKdfManager(
            context = appContext,
            vaultKeyManager = vaultKeyManager
        )
    }

    val evidenceVaultRepository: EvidenceVaultRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        EvidenceVaultRepository(
            context = appContext,
            evidenceDao = database.evidenceDao(),
            alertDao = database.securityAlertDao(),
            preferencesRepository = privacyPreferencesRepository,
            cryptoManager = cryptoManager,
            vaultKeyManager = vaultKeyManager
        )
    }

    val suspectIdentityRepository: SuspectIdentityRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SuspectIdentityRepository(
            context = appContext,
            suspectDao = database.suspectIdentityDao(),
            cryptoManager = cryptoManager,
            vaultKeyManager = vaultKeyManager
        )
    }

    val incidentAssistantRepository: IncidentAssistantRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        IncidentAssistantRepository(
            context = appContext,
            incidentDao = database.incidentRecordDao(),
            cryptoManager = cryptoManager,
            imageSafetyAnalyzer = imageSafetyAnalyzer,
            vaultKeyManager = vaultKeyManager,
            suspectIdentityRepository = suspectIdentityRepository,
            incidentAttachmentDao = database.incidentAttachmentDao(),
            videoSafetyAnalyzer = videoSafetyAnalyzer
        )
    }

    val stalkingTrackerRepository: StalkingTrackerRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        StalkingTrackerRepository(
            trackerDao = database.stalkingTrackerDao(),
            cryptoManager = cryptoManager,
            vaultKeyManager = vaultKeyManager
        )
    }

    val habitStreakRepository: HabitStreakRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        HabitStreakRepository(dao = database.habitTrackerDao())
    }

    val dekMigrationManager: DekMigrationManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        DekMigrationManager(
            context = appContext,
            database = database,
            vaultKeyManager = vaultKeyManager
        )
    }

    val encryptedBackupManager: EncryptedBackupManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        EncryptedBackupManager(
            context = appContext,
            database = database,
            preferencesRepository = privacyPreferencesRepository,
            vaultKeyManager = vaultKeyManager,
            passphraseKdfManager = passphraseKdfManager,
            evidenceVaultRepository = evidenceVaultRepository,
            incidentAssistantRepository = incidentAssistantRepository,
            suspectIdentityRepository = suspectIdentityRepository,
            stalkingTrackerRepository = stalkingTrackerRepository
        )
    }

    val protectionAgentController: ProtectionAgentController by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ProtectionAgentController(
            context = appContext,
            alertDao = database.securityAlertDao(),
            integrationDao = database.appIntegrationDao(),
            preferencesRepository = privacyPreferencesRepository,
            textEngine = textThreatEngine,
            allowListDao = database.allowListDao(),
            protectionHealthDao = database.protectionHealthDao(),
            imageSafetyAnalyzer = imageSafetyAnalyzer,
            videoSafetyAnalyzer = videoSafetyAnalyzer,
            suppressedRuleDao = database.suppressedRuleDao()
        )
    }
}

class SafeHerApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        CrashGuardHandler.install(this)
        container = AppContainer(this)
        applicationScope.launch {
            runCatching { container.protectionAgentController.ensureDefaultIntegrationsSeeded() }
            runCatching { AlertNotificationHelper.ensureChannels(this@SafeHerApplication) }
            runCatching { VaultRetentionWorker.schedule(this@SafeHerApplication) }
            runCatching { container.dekMigrationManager.migrateLegacyRecordsIfNeeded() }
            runCatching {
                container.incidentAssistantRepository.migrateStalkingEntriesToIncidentsIfNeeded(
                    stalkingTrackerRepository = container.stalkingTrackerRepository,
                    stalkingDao = container.database.stalkingTrackerDao(),
                    database = container.database
                )
            }
            runCatching {
                val savedRules = container.database.suppressedRuleDao().getAllOnce()
                container.textThreatEngine.loadPersistedSuppressions(savedRules)
            }
            runCatching { container.protectionAgentController.syncBackgroundServiceState() }
        }
    }
}
