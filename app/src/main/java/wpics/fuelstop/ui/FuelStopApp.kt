/**
 * David Kohorn
 */
package wpics.fuelstop.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import wpics.fuelstop.ui.navigation.NavigationItem
import wpics.fuelstop.ui.navigation.bottomNavItems
import wpics.fuelstop.viewmodel.InfoViewModel
import wpics.fuelstop.viewmodel.MapViewModel
import wpics.fuelstop.viewmodel.SavedViewModel
import wpics.fuelstop.viewmodel.SettingsViewModel

@Composable
fun FuelStopApp(
    mapViewModel: MapViewModel,
    infoViewModel: InfoViewModel,
    savedViewModel: SavedViewModel,
    settingsViewModel: SettingsViewModel
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                bottomNavItems.forEach { screen ->
                    NavigationBarItem(
                        selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true,
                        onClick = { navigateToTab(screen.route) },
                        icon = { Icon(screen.icon, contentDescription = screen.label) },
                        label = { Text(screen.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = NavigationItem.Map.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(NavigationItem.Map.route) {
                MapScreen(
                    viewModel = mapViewModel,
                    onViewDetails = { recommended ->
                        infoViewModel.select(recommended.station, recommended.distanceMeters)
                        navigateToTab(NavigationItem.Info.route)
                    }
                )
            }
            composable(NavigationItem.Info.route) { InfoScreen(viewModel = infoViewModel) }
            composable(NavigationItem.Saved.route) { SavedScreen(viewModel = savedViewModel) }
            composable(NavigationItem.Settings.route) { SettingsScreen(viewModel = settingsViewModel) }
        }
    }
}
