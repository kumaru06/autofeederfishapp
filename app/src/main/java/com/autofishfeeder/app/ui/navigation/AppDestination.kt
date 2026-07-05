package com.autofishfeeder.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    Home("home", "Dashboard", Icons.Default.Home),
    Schedule("schedule", "Schedule", Icons.Default.Schedule),
    Monitor("monitor", "Monitor", Icons.Default.MonitorHeart),
    Settings("settings", "Settings", Icons.Default.Settings);

    companion object {
        const val CONNECT_ROUTE = "connect"
    }
}
