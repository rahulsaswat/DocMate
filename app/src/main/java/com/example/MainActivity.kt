package com.example

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.settings.AppLanguage
import com.example.settings.AppThemeMode
import com.example.settings.DocuMatePreferencesRepository
import com.example.settings.LocaleHelper
import com.example.storage.SafStorageHelper
import com.example.ui.DocuMateApp
import com.example.ui.screens.SettingsViewModel
import com.example.ui.theme.DocuMateTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private val safStorageHelper: SafStorageHelper by lazy { SafStorageHelper(applicationContext) }
  private val settingsViewModel: SettingsViewModel by viewModels()
  private var appliedLanguage: AppLanguage? = null

  override fun attachBaseContext(newBase: Context) {
    val savedLanguage = DocuMatePreferencesRepository.readLanguageSync(newBase)
    super.attachBaseContext(LocaleHelper.wrapContext(newBase, savedLanguage))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    appliedLanguage = DocuMatePreferencesRepository.readLanguageSync(this)
    enableEdgeToEdge()

    if (savedInstanceState == null) {
      lifecycleScope.launch {
        safStorageHelper.cleanupStaleTempFiles()
      }
    }

    setContent {
      val settingsState by settingsViewModel.settingsState.collectAsStateWithLifecycle()
      val isSystemDark = isSystemInDarkTheme()
      val resolvedDarkTheme =
        when (settingsState.themeMode) {
          AppThemeMode.LIGHT -> false
          AppThemeMode.DARK -> true
          AppThemeMode.SYSTEM -> isSystemDark
        }

      LaunchedEffect(settingsState.language) {
        val currentApplied = appliedLanguage
        if (currentApplied != null && settingsState.language != currentApplied) {
          appliedLanguage = settingsState.language
          recreate()
        }
      }

      LaunchedEffect(resolvedDarkTheme) {
        enableEdgeToEdge(
          statusBarStyle =
            if (resolvedDarkTheme) {
              SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
              SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
          navigationBarStyle =
            if (resolvedDarkTheme) {
              SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
              SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
        )
      }

      DocuMateTheme(darkTheme = resolvedDarkTheme) {
        DocuMateApp(settingsViewModel = settingsViewModel)
      }
    }
  }
}
