package uz.mirjalol.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val HOME = "home"
    const val CHAT = "chat"
    const val MODULES = "modules"
    const val SETTINGS = "settings"
    const val FINANCE = "finance"
    const val TASKS = "tasks"
    const val EYE = "eye"
}

data class TopDestination(val route: String, val label: String, val icon: ImageVector)

val topDestinations = listOf(
    TopDestination(Routes.HOME, "Bosh", Icons.Filled.Home),
    TopDestination(Routes.CHAT, "Chat", Icons.AutoMirrored.Filled.Chat),
    TopDestination(Routes.MODULES, "Modullar", Icons.Filled.Apps),
    TopDestination(Routes.SETTINGS, "Sozlamalar", Icons.Filled.Settings),
)
