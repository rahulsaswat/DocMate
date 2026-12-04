package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

enum class AppLanguage(
  val storageKey: String,
  val nativeName: String,
  val englishName: String,
) {
  ENGLISH("en", "English", "English"),
  HINDI("hi", "हिन्दी", "Hindi"),
  SPANISH("es", "Español", "Spanish"),
  FRENCH("fr", "Français", "French"),
  GERMAN("de", "Deutsch", "German"),
  PORTUGUESE("pt", "Português", "Portuguese"),
  ARABIC("ar", "العربية", "Arabic"),
  RUSSIAN("ru", "Русский", "Russian"),
  JAPANESE("ja", "日本語", "Japanese"),
  KOREAN("ko", "한국어", "Korean"),
  CHINESE("zh", "中文", "Chinese"),
  BENGALI("bn", "বাংলা", "Bengali"),
  MARATHI("mr", "मराठी", "Marathi"),
  TAMIL("ta", "தமிழ்", "Tamil"),
  TELUGU("te", "తెలుగు", "Telugu");

  companion object {
    fun fromKey(rawKey: String?): AppLanguage =
      entries.firstOrNull { it.storageKey == rawKey } ?: ENGLISH
  }
}

enum class AppThemeMode(val storageKey: String) {
  LIGHT("light"),
  DARK("dark"),
  SYSTEM("system");

  companion object {
    fun fromKey(rawKey: String?): AppThemeMode =
      entries.firstOrNull { it.storageKey == rawKey } ?: LIGHT
  }
}

data class DocuMateSettingsState(
  val language: AppLanguage = AppLanguage.ENGLISH,
  val themeMode: AppThemeMode = AppThemeMode.LIGHT,
)

private val Context.docuMateDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "documate_preferences")

class DocuMatePreferencesRepository(context: Context) {
  private val appContext: Context = context.applicationContext
  private val dataStore: DataStore<Preferences> = appContext.docuMateDataStore
  private val syncPrefs = appContext.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)

  val settingsFlow: Flow<DocuMateSettingsState> =
    dataStore.data
      .catch { error ->
        if (error is IOException) {
          emit(emptyPreferences())
        } else {
          throw error
        }
      }
      .map { prefs ->
        DocuMateSettingsState(
          language = AppLanguage.fromKey(prefs[KEY_LANGUAGE] ?: readLanguageSync(appContext).storageKey),
          themeMode = AppThemeMode.fromKey(prefs[KEY_THEME_MODE] ?: readThemeModeSync(appContext).storageKey),
        )
      }

  suspend fun setLanguage(language: AppLanguage) {
    syncPrefs.edit().putString(SYNC_KEY_LANGUAGE, language.storageKey).commit()
    dataStore.edit { prefs ->
      prefs[KEY_LANGUAGE] = language.storageKey
    }
  }

  suspend fun setThemeMode(themeMode: AppThemeMode) {
    syncPrefs.edit().putString(SYNC_KEY_THEME_MODE, themeMode.storageKey).apply()
    dataStore.edit { prefs ->
      prefs[KEY_THEME_MODE] = themeMode.storageKey
    }
  }

  companion object {
    private const val SYNC_PREFS_NAME = "documate_sync_prefs"
    private const val SYNC_KEY_LANGUAGE = "app_language"
    private const val SYNC_KEY_THEME_MODE = "app_theme_mode"

    private val KEY_LANGUAGE = stringPreferencesKey("app_language")
    private val KEY_THEME_MODE = stringPreferencesKey("app_theme_mode")

    fun readLanguageSync(context: Context): AppLanguage {
      val safeContext = context.applicationContext ?: context
      val prefs = safeContext.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
      return AppLanguage.fromKey(prefs.getString(SYNC_KEY_LANGUAGE, null))
    }

    fun readThemeModeSync(context: Context): AppThemeMode {
      val safeContext = context.applicationContext ?: context
      val prefs = safeContext.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
      return AppThemeMode.fromKey(prefs.getString(SYNC_KEY_THEME_MODE, null))
    }
  }
}
