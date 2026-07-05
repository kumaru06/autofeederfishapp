package com.autofishfeeder.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.autofishfeeder.app.data.repository.FeederRepository
import com.autofishfeeder.app.ui.components.DeviceClockHeader
import com.autofishfeeder.app.ui.screens.connect.ConnectScreen
import com.autofishfeeder.app.ui.screens.home.HomeScreen
import com.autofishfeeder.app.ui.screens.monitor.MonitorScreen
import com.autofishfeeder.app.ui.screens.schedule.ScheduleScreen
import com.autofishfeeder.app.ui.screens.settings.SettingsScreen
import com.autofishfeeder.app.ui.shared.DeviceClockViewModel
import com.autofishfeeder.app.ui.theme.DeepBlue
import com.autofishfeeder.app.ui.theme.OceanBlue
import com.autofishfeeder.app.ui.theme.WaveLight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavHost(repository: FeederRepository) {
    val navController = rememberNavController()
    val isConfigured by repository.isConfigured.collectAsStateWithLifecycle(initialValue = false)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val deviceClock: DeviceClockViewModel = viewModel(factory = DeviceClockViewModel.Factory(repository))
    val clockState by deviceClock.state.collectAsStateWithLifecycle()

    val mainRoutes = AppDestination.entries.map { it.route }
    val showBottomBar = currentRoute in mainRoutes

    Scaffold(
        topBar = {
            if (showBottomBar) {
                DeviceClockHeader(clockState = clockState)
            }
        },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = WaveLight,
                    contentColor = DeepBlue,
                    tonalElevation = NavigationBarDefaults.Elevation
                ) {
                    AppDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = destination.label
                                )
                            },
                            label = { Text(destination.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = OceanBlue,
                                selectedTextColor = OceanBlue,
                                indicatorColor = OceanBlue.copy(alpha = 0.15f),
                                unselectedIconColor = DeepBlue.copy(alpha = 0.55f),
                                unselectedTextColor = DeepBlue.copy(alpha = 0.55f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = if (isConfigured) AppDestination.Home.route else AppDestination.CONNECT_ROUTE,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(AppDestination.CONNECT_ROUTE) {
                ConnectScreen(
                    repository = repository,
                    onConnected = {
                        navController.navigate(AppDestination.Home.route) {
                            popUpTo(AppDestination.CONNECT_ROUTE) { inclusive = true }
                        }
                    }
                )
            }
            composable(AppDestination.Home.route) {
                HomeScreen(repository = repository)
            }
            composable(AppDestination.Schedule.route) {
                ScheduleScreen(repository = repository, deviceClock = deviceClock)
            }
            composable(AppDestination.Monitor.route) {
                MonitorScreen(repository = repository)
            }
            composable(AppDestination.Settings.route) {
                SettingsScreen(
                    repository = repository,
                    onChangeDevice = {
                        navController.navigate(AppDestination.CONNECT_ROUTE)
                    }
                )
            }
        }
    }
}
