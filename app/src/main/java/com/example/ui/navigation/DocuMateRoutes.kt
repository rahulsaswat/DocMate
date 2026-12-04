package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.domain.model.ToolId

object DocuMateRoutes {
  const val ROUTE_HOME = "home"
  const val ROUTE_TOOLS = "tools"
  const val ROUTE_HISTORY = "history"
  const val ROUTE_SETTINGS = "settings"

  const val ARG_TOOL_ID = "toolId"
  const val ROUTE_TOOL_WORKSPACE = "workspace/{$ARG_TOOL_ID}"

  fun toolWorkspace(toolId: ToolId): String = "workspace/${toolId.name}"

  fun parseToolId(raw: String?): ToolId? {
    if (raw.isNullOrBlank()) return null
    return ToolId.entries.firstOrNull { it.name == raw }
  }
}

enum class TopLevelDestination(
  val route: String,
  @StringRes val labelRes: Int,
  val icon: ImageVector,
  val selectedIcon: ImageVector,
  val testTag: String,
) {
  HOME(
    route = DocuMateRoutes.ROUTE_HOME,
    labelRes = R.string.nav_home,
    icon = Icons.Outlined.Home,
    selectedIcon = Icons.Filled.Home,
    testTag = "nav_tab_home",
  ),
  TOOLS(
    route = DocuMateRoutes.ROUTE_TOOLS,
    labelRes = R.string.nav_tools,
    icon = Icons.Outlined.GridView,
    selectedIcon = Icons.Filled.GridView,
    testTag = "nav_tab_tools",
  ),
  HISTORY(
    route = DocuMateRoutes.ROUTE_HISTORY,
    labelRes = R.string.nav_history,
    icon = Icons.Outlined.History,
    selectedIcon = Icons.Filled.History,
    testTag = "nav_tab_history",
  ),
  SETTINGS(
    route = DocuMateRoutes.ROUTE_SETTINGS,
    labelRes = R.string.nav_settings,
    icon = Icons.Outlined.Settings,
    selectedIcon = Icons.Filled.Settings,
    testTag = "nav_tab_settings",
  ),
}
