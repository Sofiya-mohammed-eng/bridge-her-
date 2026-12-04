package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface SafeHerRoute {
    @Serializable
    data object Dashboard : SafeHerRoute

    @Serializable
    data object ProtectionAgent : SafeHerRoute

    @Serializable
    data object Alerts : SafeHerRoute

    @Serializable
    data object Vault : SafeHerRoute

    @Serializable
    data object Settings : SafeHerRoute

    @Serializable
    data object SafetyHub : SafeHerRoute

    @Serializable
    data object EvidenceAssistant : SafeHerRoute

    @Serializable
    data object StalkingTracker : SafeHerRoute

    @Serializable
    data object PrivateContentProtection : SafeHerRoute

    @Serializable
    data object SafetyCenter : SafeHerRoute

    @Serializable
    data object FindHelpEthiopia : SafeHerRoute

    @Serializable
    data object OnboardingChecklist : SafeHerRoute

    @Serializable
    data object ProtectionHealth : SafeHerRoute

    @Serializable
    data object BackupRestore : SafeHerRoute

    @Serializable
    data object HelperMode : SafeHerRoute
}
