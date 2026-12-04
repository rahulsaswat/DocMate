package com.example.ui.screens

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.settings.AppLanguage
import com.example.settings.AppThemeMode
import com.example.settings.DocuMatePreferencesRepository
import com.example.settings.DocuMateSettingsState
import com.example.settings.LocaleHelper
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
  private val preferencesRepository = DocuMatePreferencesRepository(application)

  val settingsState: StateFlow<DocuMateSettingsState> =
    preferencesRepository.settingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue =
        DocuMateSettingsState(
          language = DocuMatePreferencesRepository.readLanguageSync(application),
          themeMode = DocuMatePreferencesRepository.readThemeModeSync(application),
        ),
    )

  fun onLanguageSelected(language: AppLanguage) {
    viewModelScope.launch {
      preferencesRepository.setLanguage(language)
    }
  }

  fun onThemeModeSelected(themeMode: AppThemeMode) {
    viewModelScope.launch {
      preferencesRepository.setThemeMode(themeMode)
    }
  }

  companion object {
    fun launchShareAppIntent(context: Context): Boolean {
      val message = LocaleHelper.getLocalizedString(context, R.string.share_app_message, context.packageName)
      val shareIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_SUBJECT, LocaleHelper.getLocalizedString(context, R.string.app_name))
          putExtra(Intent.EXTRA_TEXT, message)
        }
      return try {
        context.startActivity(
          Intent.createChooser(
            shareIntent,
            LocaleHelper.getLocalizedString(context, R.string.share_app_chooser_title),
          ),
        )
        true
      } catch (_: Exception) {
        false
      }
    }

    fun launchRateAppIntent(context: Context): Boolean {
      val packageName = context.packageName
      val marketIntent =
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      val webIntent =
        Intent(
          Intent.ACTION_VIEW,
          Uri.parse("https://play.google.com/store/apps/details?id=$packageName"),
        ).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

      return try {
        context.startActivity(marketIntent)
        true
      } catch (_: Exception) {
        try {
          context.startActivity(webIntent)
          true
        } catch (_: Exception) {
          false
        }
      }
    }
  }
}
