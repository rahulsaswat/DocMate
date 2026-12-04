package com.example.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.model.DocuToolsCatalog
import com.example.domain.model.ToolId
import com.example.ui.navigation.DocuMateRoutes
import com.example.ui.navigation.TopLevelDestination
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsViewModel
import com.example.ui.screens.ToolWorkspaceScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.DocuMateTokens

@Composable
fun DocuMateApp(
  modifier: Modifier = Modifier,
  settingsViewModel: SettingsViewModel = viewModel(),
) {
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination
  val currentRoute = currentDestination?.route

  val isTopLevelDestination =
    TopLevelDestination.entries.any { destination ->
      currentDestination?.hierarchy?.any { it.route == destination.route } == true
    } || currentRoute == null

  val navigateToTopLevel: (TopLevelDestination) -> Unit = { destination ->
    navController.navigate(destination.route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  val navigateToToolWorkspace: (ToolId) -> Unit = { toolId ->
    navController.navigate(DocuMateRoutes.toolWorkspace(toolId)) {
      launchSingleTop = true
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets =
      if (isTopLevelDestination) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
    bottomBar = {
      if (isTopLevelDestination) {
        DocuMateBottomBar(
          currentRoute = currentRoute,
          onNavigate = navigateToTopLevel,
        )
      }
    },
  ) { innerPadding ->
    NavHost(
      navController = navController,
      startDestination = DocuMateRoutes.ROUTE_HOME,
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      enterTransition = { EnterTransition.None },
      exitTransition = { ExitTransition.None },
    ) {
      composable(DocuMateRoutes.ROUTE_HOME) {
        HomeScreen(onToolClick = navigateToToolWorkspace)
      }

      composable(DocuMateRoutes.ROUTE_TOOLS) {
        ToolsScreen(onToolClick = navigateToToolWorkspace)
      }

      composable(DocuMateRoutes.ROUTE_HISTORY) {
        HistoryScreen()
      }

      composable(DocuMateRoutes.ROUTE_SETTINGS) {
        SettingsScreen(viewModel = settingsViewModel)
      }

      composable(
        route = DocuMateRoutes.ROUTE_TOOL_WORKSPACE,
        arguments =
          listOf(
            navArgument(DocuMateRoutes.ARG_TOOL_ID) {
              type = NavType.StringType
            }
          ),
      ) { backStackEntry ->
        val rawToolId = backStackEntry.arguments?.getString(DocuMateRoutes.ARG_TOOL_ID)
        val toolId = DocuMateRoutes.parseToolId(rawToolId) ?: ToolId.IMAGE_TO_PDF
        val tool = DocuToolsCatalog.findById(toolId)

        ToolWorkspaceScreen(
          tool = tool,
          onNavigateBack = { navController.popBackStack() },
        )
      }
    }
  }
}

@Composable
private fun DocuMateBottomBar(
  currentRoute: String?,
  onNavigate: (TopLevelDestination) -> Unit,
) {
  Column {
    HorizontalDivider(
      thickness = DocuMateTokens.BorderWidth,
      color = MaterialTheme.colorScheme.outlineVariant,
    )
    NavigationBar(
      modifier = Modifier.testTag("documate_bottom_bar"),
      containerColor = MaterialTheme.colorScheme.background,
      tonalElevation = 0.dp,
    ) {
      val activeTint = DocuMateTokens.activeNavTint()
      TopLevelDestination.entries.forEach { destination ->
        val selected = currentRoute == destination.route
        NavigationBarItem(
          selected = selected,
          onClick = { onNavigate(destination) },
          alwaysShowLabel = true,
          icon = {
            Icon(
              imageVector = if (selected) destination.selectedIcon else destination.icon,
              contentDescription = stringResource(destination.labelRes),
            )
          },
          label = {
            Text(
              text = stringResource(destination.labelRes),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          colors =
            NavigationBarItemDefaults.colors(
              selectedIconColor = activeTint,
              selectedTextColor = activeTint,
              indicatorColor = MaterialTheme.colorScheme.primaryContainer,
              unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
              unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
          modifier = Modifier.testTag(destination.testTag),
        )
      }
    }
  }
}
