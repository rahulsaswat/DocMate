package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.domain.model.DocuToolsCatalog
import com.example.history.HistoryEntry
import com.example.history.HistoryStatus
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.components.toolIconFor
import com.example.ui.theme.DocuMateTokens
import com.example.ui.workspace.launchFileOpenOrPushChooser
import com.example.ui.workspace.launchSingleOrMultipleShareChooser
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(
  modifier: Modifier = Modifier,
  viewModel: HistoryViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val currentLocale = LocalConfiguration.current.locales[0]
  var showClearConfirmation by rememberSaveable { mutableStateOf(false) }

  val openChooserTitle = stringResource(R.string.chooser_open_push_title)
  val shareChooserTitle = stringResource(R.string.chooser_share_file_title)

  val dateFormatter = remember(currentLocale) {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, currentLocale)
  }

  Box(
    modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("history_screen"),
      contentPadding = PaddingValues(DocuMateTokens.ScreenPadding),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.history_screen_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
          )
          if (uiState.entries.isNotEmpty()) {
            TextButton(
              onClick = { showClearConfirmation = true },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("history_clear_button"),
              colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
            ) {
              Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = stringResource(R.string.history_action_clear),
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }
      }

      if (uiState.errorMessage != null) {
        item {
          HistoryErrorBanner(
            message = uiState.errorMessage.orEmpty(),
            onDismiss = { viewModel.dismissError() },
          )
        }
      }

      if (uiState.entries.isEmpty()) {
        item {
          HistoryEmptyStateCard()
        }
      } else {
        itemsIndexed(
          items = uiState.entries,
          key = { _, entry -> entry.id },
        ) { index, entry ->
          val formattedTime = remember(entry.timestampMillis, dateFormatter) {
            dateFormatter.format(Date(entry.timestampMillis))
          }
          HistoryEntryCard(
            index = index,
            entry = entry,
            formattedTimestamp = formattedTime,
            isActionBusy = uiState.isResolvingAction,
            onOpenWithClick = {
              viewModel.onOpenWithRequested(entry) { uri, mimeType ->
                if (!launchFileOpenOrPushChooser(context, uri, mimeType, openChooserTitle)) {
                  viewModel.reportOpenError()
                }
              }
            },
            onShareClick = {
              viewModel.onShareRequested(entry) { uri, mimeType ->
                launchSingleOrMultipleShareChooser(context, listOf(uri), mimeType, shareChooserTitle)
              }
            },
          )
        }
      }
    }
  }

  if (showClearConfirmation) {
    AlertDialog(
      onDismissRequest = { showClearConfirmation = false },
      containerColor = MaterialTheme.colorScheme.surface,
      title = {
        Text(
          text = stringResource(R.string.history_clear_confirm_title),
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
      },
      text = {
        Text(
          text = stringResource(R.string.history_clear_confirm_message),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showClearConfirmation = false
            viewModel.clearHistory()
          },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("history_clear_confirm_button"),
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
        ) {
          Text(stringResource(R.string.history_clear_confirm_action))
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showClearConfirmation = false },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("history_clear_cancel_button"),
        ) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}

@Composable
private fun HistoryErrorBanner(
  message: String,
  onDismiss: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("history_error_banner"),
    shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
    color = MaterialTheme.colorScheme.primaryContainer,
    border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.primary),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.weight(1f).padding(vertical = 6.dp),
      )
      IconButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("history_error_dismiss_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(R.string.action_cancel),
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun HistoryEmptyStateCard() {
  DocuMateHairlineCard(
    containerColor = MaterialTheme.colorScheme.surfaceVariant,
    modifier = Modifier.testTag("history_empty_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.History,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(24.dp),
        )
      }
      Text(
        text = stringResource(R.string.history_empty_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.history_empty_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun HistoryEntryCard(
  index: Int,
  entry: HistoryEntry,
  formattedTimestamp: String,
  isActionBusy: Boolean,
  onOpenWithClick: () -> Unit,
  onShareClick: () -> Unit,
) {
  val tool = remember(entry.toolId) { DocuToolsCatalog.findById(entry.toolId) }

  DocuMateHairlineCard(
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("history_entry_card_$index"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Box(
          modifier =
            Modifier.size(44.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = toolIconFor(entry.toolId),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = entry.displayName,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            HistoryStatusBadge(status = entry.status)
          }

          Text(
            text = stringResource(tool.titleRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          Text(
            text = "${entry.formattedSize}  •  $formattedTimestamp",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      HorizontalDivider(
        thickness = DocuMateTokens.BorderWidth,
        color = MaterialTheme.colorScheme.outlineVariant,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onOpenWithClick,
          enabled = !isActionBusy,
          shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
          border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("history_open_button_$index"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.history_action_open_with),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Button(
          onClick = onShareClick,
          enabled = !isActionBusy,
          shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("history_share_button_$index"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Share,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.action_share),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun HistoryStatusBadge(status: HistoryStatus) {
  val labelRes =
    when (status) {
      HistoryStatus.PROCESSED -> R.string.history_status_processed
      HistoryStatus.SAVED -> R.string.history_status_saved
      HistoryStatus.SHARED -> R.string.history_status_shared
    }
  val containerColor =
    when (status) {
      HistoryStatus.PROCESSED -> MaterialTheme.colorScheme.surfaceVariant
      HistoryStatus.SAVED -> MaterialTheme.colorScheme.primaryContainer
      HistoryStatus.SHARED -> MaterialTheme.colorScheme.primaryContainer
    }
  val textColor =
    when (status) {
      HistoryStatus.PROCESSED -> MaterialTheme.colorScheme.onSurfaceVariant
      HistoryStatus.SAVED -> DocuMateTokens.activeNavTint()
      HistoryStatus.SHARED -> MaterialTheme.colorScheme.onPrimaryContainer
    }
  val borderColor =
    when (status) {
      HistoryStatus.PROCESSED -> MaterialTheme.colorScheme.outlineVariant
      HistoryStatus.SAVED -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
      HistoryStatus.SHARED -> MaterialTheme.colorScheme.outlineVariant
    }

  Surface(
    shape = RoundedCornerShape(999.dp),
    color = containerColor,
    border = BorderStroke(DocuMateTokens.BorderWidth, borderColor),
  ) {
    Text(
      text = stringResource(labelRes),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = textColor,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
    )
  }
}
