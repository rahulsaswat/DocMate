package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.BuildConfig
import com.example.R
import com.example.settings.AppLanguage
import com.example.settings.AppThemeMode
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.components.DocuMateHeaderMark
import com.example.ui.theme.DocuMateTokens
import com.example.ui.workspace.ErrorBannerCard

private enum class SettingsDialogType {
  PRIVACY_POLICY,
  TERMS_CONDITIONS,
  ABOUT_APP,
}

@Composable
fun SettingsScreen(
  modifier: Modifier = Modifier,
  viewModel: SettingsViewModel = viewModel(),
) {
  val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var activeDialog by rememberSaveable { mutableStateOf<SettingsDialogType?>(null) }
  var showLanguagePicker by rememberSaveable { mutableStateOf(false) }
  var feedbackMessage by rememberSaveable { mutableStateOf<String?>(null) }

  val currentLanguageDisplay =
    if (settingsState.language == AppLanguage.ENGLISH) {
      settingsState.language.nativeName
    } else {
      "${settingsState.language.nativeName} (${settingsState.language.englishName})"
    }

  Box(
    modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("settings_screen"),
      contentPadding = PaddingValues(DocuMateTokens.ScreenPadding),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Text(
          text = stringResource(R.string.settings_screen_title),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      if (feedbackMessage != null) {
        item {
          ErrorBannerCard(
            message = feedbackMessage.orEmpty(),
            modifier = Modifier.testTag("settings_feedback_banner"),
          )
        }
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = stringResource(R.string.settings_section_preferences),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          // 1. Language: compact row opening selection modal sheet
          DocuMateHairlineCard(containerColor = MaterialTheme.colorScheme.surface) {
            SettingsActionRow(
              icon = Icons.Outlined.Language,
              label = stringResource(R.string.settings_language_label),
              subtitle = currentLanguageDisplay,
              onClick = {
                feedbackMessage = null
                showLanguagePicker = true
              },
              testTag = "settings_language_item",
            )
          }

          // 2. Theme: Light / Dark / System Default
          DocuMateHairlineCard(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("settings_theme_item"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                SettingsIconBadge(icon = Icons.Outlined.Palette)
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  Text(
                    text = stringResource(R.string.settings_theme_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = stringResource(R.string.settings_theme_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                SettingsSelectorPill(
                  label = stringResource(R.string.settings_theme_light),
                  selected = settingsState.themeMode == AppThemeMode.LIGHT,
                  onClick = {
                    feedbackMessage = null
                    viewModel.onThemeModeSelected(AppThemeMode.LIGHT)
                  },
                  modifier = Modifier.weight(1f).testTag("settings_theme_light"),
                )
                SettingsSelectorPill(
                  label = stringResource(R.string.settings_theme_dark),
                  selected = settingsState.themeMode == AppThemeMode.DARK,
                  onClick = {
                    feedbackMessage = null
                    viewModel.onThemeModeSelected(AppThemeMode.DARK)
                  },
                  modifier = Modifier.weight(1f).testTag("settings_theme_dark"),
                )
                SettingsSelectorPill(
                  label = stringResource(R.string.settings_theme_system),
                  selected = settingsState.themeMode == AppThemeMode.SYSTEM,
                  onClick = {
                    feedbackMessage = null
                    viewModel.onThemeModeSelected(AppThemeMode.SYSTEM)
                  },
                  modifier = Modifier.weight(1f).testTag("settings_theme_system"),
                )
              }
            }
          }
        }
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = stringResource(R.string.settings_section_legal_support),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          DocuMateHairlineCard(containerColor = MaterialTheme.colorScheme.surface) {
            // 3. Privacy Policy
            SettingsActionRow(
              icon = Icons.Outlined.Shield,
              label = stringResource(R.string.settings_privacy_policy_label),
              subtitle = stringResource(R.string.settings_privacy_policy_subtitle),
              onClick = {
                feedbackMessage = null
                activeDialog = SettingsDialogType.PRIVACY_POLICY
              },
              testTag = "settings_privacy_policy_item",
            )
            HorizontalDivider(
              thickness = DocuMateTokens.BorderWidth,
              color = MaterialTheme.colorScheme.outlineVariant,
            )

            // 4. Terms and Conditions
            SettingsActionRow(
              icon = Icons.Outlined.Description,
              label = stringResource(R.string.settings_terms_label),
              subtitle = stringResource(R.string.settings_terms_subtitle),
              onClick = {
                feedbackMessage = null
                activeDialog = SettingsDialogType.TERMS_CONDITIONS
              },
              testTag = "settings_terms_item",
            )
            HorizontalDivider(
              thickness = DocuMateTokens.BorderWidth,
              color = MaterialTheme.colorScheme.outlineVariant,
            )

            // 5. Share App
            SettingsActionRow(
              icon = Icons.Outlined.Share,
              label = stringResource(R.string.settings_share_app_label),
              subtitle = stringResource(R.string.settings_share_app_subtitle),
              onClick = {
                feedbackMessage =
                  if (SettingsViewModel.launchShareAppIntent(context)) {
                    null
                  } else {
                    context.getString(R.string.share_app_unavailable_message)
                  }
              },
              testTag = "settings_share_app_item",
            )
            HorizontalDivider(
              thickness = DocuMateTokens.BorderWidth,
              color = MaterialTheme.colorScheme.outlineVariant,
            )

            // 6. Rate App
            SettingsActionRow(
              icon = Icons.Outlined.StarOutline,
              label = stringResource(R.string.settings_rate_app_label),
              subtitle = stringResource(R.string.settings_rate_app_subtitle),
              onClick = {
                feedbackMessage =
                  if (SettingsViewModel.launchRateAppIntent(context)) {
                    null
                  } else {
                    context.getString(R.string.rate_app_unavailable_message)
                  }
              },
              testTag = "settings_rate_app_item",
            )
            HorizontalDivider(
              thickness = DocuMateTokens.BorderWidth,
              color = MaterialTheme.colorScheme.outlineVariant,
            )

            // 7. About App
            SettingsActionRow(
              icon = Icons.Outlined.Info,
              label = stringResource(R.string.settings_about_app_label),
              subtitle = stringResource(R.string.settings_about_app_subtitle, BuildConfig.VERSION_NAME),
              onClick = {
                feedbackMessage = null
                activeDialog = SettingsDialogType.ABOUT_APP
              },
              testTag = "settings_about_app_item",
            )
          }
        }
      }
    }
  }

  if (showLanguagePicker) {
    LanguageSelectionSheet(
      selectedLanguage = settingsState.language,
      onLanguageSelected = { language ->
        showLanguagePicker = false
        viewModel.onLanguageSelected(language)
      },
      onDismiss = { showLanguagePicker = false },
    )
  }

  when (activeDialog) {
    SettingsDialogType.PRIVACY_POLICY -> {
      SettingsContentDialog(
        title = stringResource(R.string.settings_privacy_policy_label),
        body = stringResource(R.string.privacy_policy_body),
        onDismiss = { activeDialog = null },
        testTag = "privacy_policy_dialog",
      )
    }
    SettingsDialogType.TERMS_CONDITIONS -> {
      SettingsContentDialog(
        title = stringResource(R.string.settings_terms_label),
        body = stringResource(R.string.terms_conditions_body),
        onDismiss = { activeDialog = null },
        testTag = "terms_conditions_dialog",
      )
    }
    SettingsDialogType.ABOUT_APP -> {
      AboutAppDialog(
        onDismiss = { activeDialog = null },
      )
    }
    null -> Unit
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageSelectionSheet(
  selectedLanguage: AppLanguage,
  onLanguageSelected: (AppLanguage) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    modifier = Modifier.testTag("language_picker_sheet"),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(bottom = 16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = stringResource(R.string.settings_language_dialog_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.settings_language_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        IconButton(
          onClick = onDismiss,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("language_picker_close"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.action_close),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(
        thickness = DocuMateTokens.BorderWidth,
        color = MaterialTheme.colorScheme.outlineVariant,
      )

      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(items = AppLanguage.entries, key = { it.storageKey }) { language ->
          val isSelected = language == selectedLanguage
          Surface(
            onClick = { onLanguageSelected(language) },
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            color =
              if (isSelected) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.surfaceVariant,
            border =
              BorderStroke(
                DocuMateTokens.BorderWidth,
                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
              ),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("language_option_${language.storageKey}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = language.nativeName,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                  color =
                    if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
                if (language != AppLanguage.ENGLISH) {
                  Text(
                    text = language.englishName,
                    style = MaterialTheme.typography.bodySmall,
                    color =
                      if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              if (isSelected) {
                Icon(
                  imageVector = Icons.Filled.CheckCircle,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsIconBadge(icon: ImageVector) {
  Box(
    modifier =
      Modifier.size(38.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(MaterialTheme.colorScheme.primaryContainer),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
private fun SettingsSelectorPill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val containerColor =
    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
  val borderColor =
    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
  val contentColor =
    if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

  Surface(
    onClick = onClick,
    modifier = modifier.minimumInteractiveComponentSize(),
    shape = RoundedCornerShape(999.dp),
    color = containerColor,
    border = BorderStroke(DocuMateTokens.BorderWidth, borderColor),
    shadowElevation = 0.dp,
    tonalElevation = 0.dp,
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        color = contentColor,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SettingsActionRow(
  icon: ImageVector,
  label: String,
  subtitle: String,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 13.dp)
        .testTag(testTag),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SettingsIconBadge(icon = icon)
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Icon(
      imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
private fun SettingsContentDialog(
  title: String,
  body: String,
  onDismiss: () -> Unit,
  testTag: String,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
    containerColor = MaterialTheme.colorScheme.surface,
    titleContentColor = MaterialTheme.colorScheme.onSurface,
    textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.testTag(testTag),
    title = {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )
    },
    text = {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(max = 360.dp)
            .verticalScroll(rememberScrollState()),
      ) {
        Text(
          text = body,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("${testTag}_close"),
      ) {
        Text(
          text = stringResource(R.string.action_close),
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
      }
    },
  )
}

@Composable
private fun AboutAppDialog(onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
    containerColor = MaterialTheme.colorScheme.surface,
    titleContentColor = MaterialTheme.colorScheme.onSurface,
    textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.testTag("about_app_dialog"),
    title = {
      DocuMateHeaderMark()
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = stringResource(R.string.about_version_format, BuildConfig.VERSION_NAME),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(R.string.about_app_overview),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("about_app_dialog_close"),
      ) {
        Text(
          text = stringResource(R.string.action_close),
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
      }
    },
  )
}
