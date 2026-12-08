package uz.mirjalol.app.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import uz.mirjalol.app.feature.chat.ChatScreen
import uz.mirjalol.app.feature.chat.ChatViewModel
import uz.mirjalol.app.feature.finance.FinanceScreen
import uz.mirjalol.app.feature.home.HomeScreen
import uz.mirjalol.app.feature.modules.ModulesScreen
import uz.mirjalol.app.feature.settings.SettingsScreen
import uz.mirjalol.app.feature.tasks.TasksScreen
import uz.mirjalol.app.ui.theme.MColors

@Composable
fun MirjalolApp() {
    val nav = rememberNavController()
    val chatVm: ChatViewModel = viewModel()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    // Planshet va katta ekranlarda yon panel, telefonda pastki panel.
    val wide = LocalConfiguration.current.screenWidthDp >= 600

    val go: (String) -> Unit = { route ->
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // "Mirjalol, ..." fonda aytilganda: kerakli sahifani ochib, savolni yuboradi.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        uz.mirjalol.app.AppRequests.pending.collect { r ->
            if (r == null) return@collect
            go(r.route)
            r.ask?.let { chatVm.send(it, speak = true) }
            uz.mirjalol.app.AppRequests.pending.value = null
        }
    }

    Box(Modifier.fillMaxSize().background(MColors.Background)) {
        if (wide) {
            Row(Modifier.fillMaxSize().safeDrawingPadding()) {
                NavigationRail(containerColor = Color.Transparent) {
                    topDestinations.forEach { d ->
                        NavigationRailItem(
                            selected = current == d.route, onClick = { go(d.route) },
                            icon = { Icon(d.icon, null) }, label = { Text(d.label) },
                            colors = NavigationRailItemDefaults.colors(indicatorColor = MColors.Violet.copy(alpha = 0.3f)),
                        )
                    }
                }
                Graph(nav, chatVm, go, Modifier.weight(1f))
            }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    NavigationBar(containerColor = MColors.Black.copy(alpha = 0.85f)) {
                        topDestinations.forEach { d ->
                            NavigationBarItem(
                                selected = current == d.route, onClick = { go(d.route) },
                                icon = { Icon(d.icon, null) }, label = { Text(d.label) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = MColors.Violet.copy(alpha = 0.3f)),
                            )
                        }
                    }
                },
            ) { pad -> Graph(nav, chatVm, go, Modifier.padding(pad)) }
        }
    }
}

@Composable
private fun Graph(nav: NavHostController, chatVm: ChatViewModel, go: (String) -> Unit, modifier: Modifier) {
    NavHost(
        nav, startDestination = Routes.HOME, modifier = modifier,
        enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
    ) {
        composable(Routes.HOME) { HomeScreen(chatVm, onNavigate = go) }
        composable(Routes.CHAT) { ChatScreen(chatVm) }
        composable(Routes.MODULES) { ModulesScreen() }
        composable(Routes.SETTINGS) { SettingsScreen(chatVm) }
        composable(Routes.FINANCE) { FinanceScreen() }
        composable(Routes.TASKS) { TasksScreen() }
        composable(Routes.EYE) { uz.mirjalol.app.feature.eye.EyeScreen(chatVm) }
    }
}
