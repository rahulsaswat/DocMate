package com.example.ui.screens

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.history.FileHistoryRepository
import com.example.history.HistoryEntry
import com.example.settings.LocaleHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
  val entries: List<HistoryEntry> = emptyList(),
  val isResolvingAction: Boolean = false,
  val errorMessage: String? = null,
)

class HistoryViewModel(application: Application) : AndroidViewModel(application) {
  private val historyRepository = FileHistoryRepository.getInstance(application)

  private val _uiState = MutableStateFlow(HistoryUiState())
  val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      historyRepository.entriesFlow.collect { entries ->
        _uiState.update { it.copy(entries = entries) }
      }
    }
  }

  fun onOpenWithRequested(
    entry: HistoryEntry,
    onResolved: (Uri, String) -> Unit,
  ) {
    if (_uiState.value.isResolvingAction) return
    _uiState.update { it.copy(isResolvingAction = true, errorMessage = null) }

    viewModelScope.launch {
      val resolvedUri = historyRepository.resolveShareOrOpenUri(entry)
      _uiState.update { it.copy(isResolvingAction = false) }
      if (resolvedUri == null) {
        _uiState.update {
          it.copy(
            errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.history_error_file_unavailable),
          )
        }
      } else {
        onResolved(resolvedUri, entry.mimeType)
      }
    }
  }

  fun onShareRequested(
    entry: HistoryEntry,
    onResolved: (Uri, String) -> Boolean,
  ) {
    if (_uiState.value.isResolvingAction) return
    _uiState.update { it.copy(isResolvingAction = true, errorMessage = null) }

    viewModelScope.launch {
      val resolvedUri = historyRepository.resolveShareOrOpenUri(entry)
      _uiState.update { it.copy(isResolvingAction = false) }
      if (resolvedUri == null) {
        _uiState.update {
          it.copy(
            errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.history_error_file_unavailable),
          )
        }
      } else if (onResolved(resolvedUri, entry.mimeType)) {
        historyRepository.markEntryShared(entry.id)
      } else {
        _uiState.update {
          it.copy(
            errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.history_error_share_failed),
          )
        }
      }
    }
  }

  fun reportOpenError() {
    _uiState.update {
      it.copy(errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.history_error_open_failed))
    }
  }

  fun dismissError() {
    _uiState.update { it.copy(errorMessage = null) }
  }

  fun clearHistory() {
    historyRepository.clearHistory()
    _uiState.update { it.copy(errorMessage = null) }
  }
}
