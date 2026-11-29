package com.appautomation.presentation.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.appautomation.presentation.ui.screens.ManualScreen
import com.appautomation.presentation.ui.screens.HistoryScreen
import com.appautomation.presentation.ui.screens.PermissionsScreen
import com.appautomation.presentation.ui.screens.RunScreen
import com.appautomation.presentation.ui.screens.WarningScreen
import com.appautomation.presentation.viewmodel.WarningViewModel
import com.appautomation.presentation.ui.screens.TodayScreen
import com.appautomation.presentation.ui.theme.AppAutomationTheme
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AppAutomationTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MainNavigation()
                }
            }
        }
    }
}

private object Routes {
    const val PERMISSIONS = "permissions"
    const val TODAY = "today"
    const val TEST = "test"
    const val HISTORY = "history"
    const val WARNING = "warning"
    const val RUN = "run"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.TODAY, "Hari ini", Icons.Default.Today),
    Tab(Routes.TEST, "Manual", Icons.Default.TouchApp),
    Tab(Routes.WARNING, "App gagal", Icons.Default.Warning),
    Tab(Routes.HISTORY, "Riwayat", Icons.Default.History)
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MainNavigation() {
    val navController = rememberNavController()
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    // Shared with the Warning tab so the bottom bar can show the count without a second listener.
    val warningViewModel: WarningViewModel = hiltViewModel()
    val warningState by warningViewModel.uiState.collectAsStateWithLifecycle()
    val permissionsState by settingsViewModel.permissionsState.collectAsStateWithLifecycle()
    val t = AppTheme.tokens

    val allPermissionsGranted = permissionsState.accessibilityEnabled &&
        permissionsState.usageStatsGranted &&
        permissionsState.overlayPermissionGranted
    // Decided once: a permission flip while on another screen must not rebuild the graph.
    val startDestination = remember { if (allPermissionsGranted) Routes.TODAY else Routes.PERMISSIONS }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) settingsViewModel.checkPermissions() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBar = tabs.any { tab -> backStack?.destination?.hierarchy?.any { it.route == tab.route } == true }

    Scaffold(
        containerColor = t.background,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = t.surface, tonalElevation = 0.dp) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                val count = if (tab.route == Routes.WARNING) warningState.apps.size else 0
                                if (count > 0) {
                                    BadgedBox(badge = { Badge { Text(count.toString()) } }) {
                                        Icon(tab.icon, contentDescription = null)
                                    }
                                } else Icon(tab.icon, contentDescription = null)
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = t.onCta,
                                selectedTextColor = t.ink,
                                indicatorColor = t.cta,
                                unselectedIconColor = t.muted,
                                unselectedTextColor = t.muted
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize().then(if (showBar) Modifier.padding(bottom = padding.calculateBottomPadding()) else Modifier)
        ) {
            composable(Routes.PERMISSIONS) {
                PermissionsScreen(
                    viewModel = settingsViewModel,
                    onBack = if (navController.previousBackStackEntry != null) ({ navController.popBackStack() }) else null,
                    onNavigateToRun = { navController.navigate(Routes.RUN) },
                    onPermissionsGranted = {
                        navController.navigate(Routes.TODAY) { popUpTo(Routes.PERMISSIONS) { inclusive = true } }
                    }
                )
            }
            composable(Routes.TODAY) {
                TodayScreen(
                    onNavigateToRun = { navController.navigate(Routes.RUN) },
                    onNavigateToPermissions = { navController.navigate(Routes.PERMISSIONS) }
                )
            }
            composable(Routes.TEST) {
                ManualScreen(onNavigateToRun = { navController.navigate(Routes.RUN) })
            }
            composable(Routes.HISTORY) { HistoryScreen() }
            composable(Routes.WARNING) { WarningScreen(viewModel = warningViewModel) }
            composable(Routes.RUN) { RunScreen(onNavigateBack = { navController.popBackStack() }) }
        }
    }
}
