package app.lutusplay.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.lutusplay.AppGraph
import app.lutusplay.data.model.MetaPreview
import app.lutusplay.ui.screens.AddonsScreen
import app.lutusplay.ui.screens.DetailsScreen
import app.lutusplay.ui.screens.ExtensionsScreen
import app.lutusplay.ui.screens.HomeScreen
import app.lutusplay.ui.screens.LibraryScreen
import app.lutusplay.ui.screens.PlayerScreen
import app.lutusplay.ui.screens.SearchScreen
import app.lutusplay.ui.screens.SettingsScreen
import app.lutusplay.ui.screens.SimklScreen
import app.lutusplay.ui.theme.LutusPlayTheme

private data class Destination(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Destination("home", "Home", Icons.Rounded.Home),
    Destination("search", "Search", Icons.Rounded.Search),
    Destination("library", "Library", Icons.Rounded.VideoLibrary),
    Destination("settings", "Settings", Icons.Rounded.Settings),
)

@Composable
fun LutusPlayRoot(graph: AppGraph) {
    LutusPlayTheme {
        val navController = rememberNavController()
        val isTablet = LocalConfiguration.current.screenWidthDp >= 600
        val backStackEntry by navController.currentBackStackEntryAsState()
        val route = backStackEntry?.destination?.route ?: "home"
        val showChrome = route != "player" && route != "details/{type}/{id}"

        val openDetails: (MetaPreview) -> Unit = { item ->
            navController.navigate("details/${Uri.encode(item.type)}/${Uri.encode(item.id)}")
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!isTablet && showChrome) {
                    NavigationBar {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = route == tab.route,
                                onClick = { navigateTab(navController, tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (isTablet && showChrome) {
                    NavigationRail(modifier = Modifier.padding(top = innerPadding.calculateTopPadding())) {
                        tabs.forEach { tab ->
                            NavigationRailItem(
                                selected = route == tab.route,
                                onClick = { navigateTab(navController, tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(
                            top = if (isTablet) innerPadding.calculateTopPadding() else innerPadding.calculateTopPadding(),
                            bottom = paddingBottom(innerPadding.calculateBottomPadding(), isTablet, showChrome),
                        ),
                ) {
                    NavHost(navController = navController, startDestination = "home") {
                        composable("home") {
                            HomeScreen(
                                graph = graph,
                                isTablet = isTablet,
                                onOpen = openDetails,
                                onOpenSettings = { navController.navigate("settings/addons") },
                            )
                        }
                        composable("search") {
                            SearchScreen(
                                graph = graph,
                                isTablet = isTablet,
                                onOpen = openDetails,
                                onOpenSettings = { navController.navigate("settings/addons") },
                            )
                        }
                        composable("library") {
                            LibraryScreen(
                                graph = graph,
                                isTablet = isTablet,
                                onOpen = openDetails,
                                onOpenSimkl = { navController.navigate("settings/simkl") },
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                graph = graph,
                                isTablet = isTablet,
                                onOpenAddons = { navController.navigate("settings/addons") },
                                onOpenExtensions = { navController.navigate("settings/extensions") },
                                onOpenSimkl = { navController.navigate("settings/simkl") },
                            )
                        }
                        composable("settings/addons") {
                            AddonsScreen(graph = graph, onBack = { navController.popBackStack() })
                        }
                        composable("settings/extensions") {
                            ExtensionsScreen(graph = graph, onBack = { navController.popBackStack() })
                        }
                        composable("settings/simkl") {
                            SimklScreen(graph = graph, onBack = { navController.popBackStack() })
                        }
                        composable("details/{type}/{id}") { entry ->
                            val type = entry.arguments?.getString("type").orEmpty()
                            val id = entry.arguments?.getString("id").orEmpty()
                            DetailsScreen(
                                graph = graph,
                                isTablet = isTablet,
                                type = type,
                                id = id,
                                onBack = { navController.popBackStack() },
                                onPlay = { navController.navigate("player") },
                                onOpenSettings = { navController.navigate("settings/addons") },
                            )
                        }
                        composable("player") {
                            PlayerScreen(
                                graph = graph,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun paddingBottom(bottom: androidx.compose.ui.unit.Dp, isTablet: Boolean, showChrome: Boolean) =
    if (!isTablet && showChrome) bottom else 0.dp

private fun navigateTab(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
