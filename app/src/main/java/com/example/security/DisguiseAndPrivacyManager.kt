package com.example.security

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.annotation.StringRes
import com.example.R
import com.example.ui.navigation.SafeHerRoute

enum class AppDisguisePreset(
    val storageKey: String,
    @StringRes val labelRes: Int,
    @StringRes val appNameRes: Int,
    val aliasClassName: String
) {
    DEFAULT(
        storageKey = "DEFAULT",
        labelRes = R.string.disguise_preset_default,
        appNameRes = R.string.app_name,
        aliasClassName = "com.example.MainAliasDefault"
    ),
    NOTES(
        storageKey = "NOTES",
        labelRes = R.string.disguise_preset_notes,
        appNameRes = R.string.disguise_label_notes,
        aliasClassName = "com.example.MainAliasNotes"
    ),
    CALCULATOR(
        storageKey = "CALCULATOR",
        labelRes = R.string.disguise_preset_calculator,
        appNameRes = R.string.disguise_label_calculator,
        aliasClassName = "com.example.MainAliasCalculator"
    ),
    STREAKS(
        storageKey = "STREAKS",
        labelRes = R.string.disguise_preset_streaks,
        appNameRes = CamouflageConfig.NEUTRAL_APP_NAME_RES,
        aliasClassName = CamouflageConfig.NEUTRAL_ALIAS_CLASS
    );

    companion object {
        fun fromStorageKey(key: String?): AppDisguisePreset =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: DEFAULT
    }
}

object DisguiseModeManager {
    fun applyPreset(context: Context, preset: AppDisguisePreset) {
        val pm = context.packageManager
        // Enable selected alias BEFORE disabling others so Android always sees an active launcher component.
        runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(context, preset.aliasClassName),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        AppDisguisePreset.entries
            .filter { it != preset }
            .forEach { other ->
                runCatching {
                    pm.setComponentEnabledSetting(
                        ComponentName(context, other.aliasClassName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
    }

    fun getComponentState(context: Context, preset: AppDisguisePreset): Int =
        context.packageManager.getComponentEnabledSetting(ComponentName(context, preset.aliasClassName))
}

object WindowPrivacyController {
    fun isSensitiveRoute(route: SafeHerRoute?): Boolean = when (route) {
        SafeHerRoute.Vault,
        SafeHerRoute.EvidenceAssistant,
        SafeHerRoute.PrivateContentProtection,
        SafeHerRoute.BackupRestore -> true
        else -> false
    }

    fun syncFlagSecure(activity: Activity?, sensitiveActive: Boolean) {
        val window = activity?.window ?: return
        if (sensitiveActive) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    fun applyTaskDescription(
        activity: Activity?,
        streakModeActive: Boolean,
        neutralLabel: String,
        defaultLabel: String
    ) {
        val act = activity ?: return
        runCatching {
            val label = if (streakModeActive) neutralLabel else defaultLabel
            val iconRes = if (streakModeActive) CamouflageConfig.NEUTRAL_ICON_RES else R.mipmap.ic_launcher
            val td = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    ActivityManager.TaskDescription.Builder()
                        .setLabel(label)
                        .setIcon(iconRes)
                        .build()
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                    @Suppress("DEPRECATION")
                    ActivityManager.TaskDescription(label, iconRes)
                }
                else -> {
                    @Suppress("DEPRECATION")
                    ActivityManager.TaskDescription(label)
                }
            }
            act.setTaskDescription(td)
        }
    }
}

object QuickExitHelper {
    fun buildHomeIntent(): Intent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_HOME)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

    fun executeQuickExit(
        context: Context,
        activity: Activity?,
        onClearSensitiveUiState: () -> Unit
    ) {
        onClearSensitiveUiState()
        runCatching { context.startActivity(buildHomeIntent()) }
        runCatching {
            activity?.finishAndRemoveTask() ?: activity?.finish()
        }
    }
}
