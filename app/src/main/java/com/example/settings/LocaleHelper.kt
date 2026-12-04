package com.example.settings

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import java.util.Locale

object LocaleHelper {

  fun AppLanguage.toLocale(): Locale =
    when (this) {
      AppLanguage.ENGLISH -> Locale.ENGLISH
      else -> Locale.Builder().setLanguage(storageKey).build()
    }

  fun wrapContext(base: Context, language: AppLanguage): Context {
    val locale = language.toLocale()
    Locale.setDefault(locale)
    val config = Configuration(base.resources.configuration).apply {
      setLocale(locale)
      setLayoutDirection(locale)
    }
    return base.createConfigurationContext(config)
  }

  fun getLocalizedString(
    context: Context,
    @StringRes resId: Int,
    vararg formatArgs: Any,
  ): String {
    val language = DocuMatePreferencesRepository.readLanguageSync(context)
    val localizedContext = wrapContext(context, language)
    return if (formatArgs.isEmpty()) {
      localizedContext.getString(resId)
    } else {
      localizedContext.getString(resId, *formatArgs)
    }
  }
}
