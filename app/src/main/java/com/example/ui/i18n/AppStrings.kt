package com.example.ui.i18n

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.example.ai.LanguagePreference
import java.util.Locale

val LocalLocalizedContext = staticCompositionLocalOf<Context?> { null }

fun localizedLocaleFor(preference: LanguagePreference): Locale = when (preference) {
    LanguagePreference.ENGLISH -> Locale.ENGLISH
    LanguagePreference.AMHARIC -> Locale.forLanguageTag("am")
    LanguagePreference.AFAAN_OROMO -> Locale.forLanguageTag("om")
    LanguagePreference.AUTO -> Locale.getDefault()
}

fun createLocalizedContext(baseContext: Context, preference: LanguagePreference): Context {
    if (preference == LanguagePreference.AUTO) return baseContext
    val locale = localizedLocaleFor(preference)
    val config = Configuration(baseContext.resources.configuration)
    config.setLocale(locale)
    return baseContext.createConfigurationContext(config)
}

@Composable
fun appStr(@StringRes id: Int, vararg args: Any): String {
    val ctx = LocalLocalizedContext.current ?: LocalContext.current
    return if (args.isEmpty()) ctx.getString(id) else ctx.getString(id, *args)
}
