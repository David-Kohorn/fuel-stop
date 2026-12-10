/**
 * David Kohorn
 */
package wpics.fuelstop.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The screens in the bottom navigation bar.
 *
 * @property route The navigation path used by the NavHost (see [Routes]).
 * @property label The text shown in the bottom navigation bar.
 * @property icon The icon shown in the bottom navigation bar.
 */
sealed class NavigationItem(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    data object Map : NavigationItem(Routes.MAP, "Map", Icons.Filled.Place)
    data object Info : NavigationItem(Routes.INFO, "Info", Icons.Filled.Info)
    data object Saved : NavigationItem(Routes.SAVED, "Saved", Icons.Filled.Favorite)
    data object Settings : NavigationItem(Routes.SETTINGS, "Settings", Icons.Filled.Settings)
}

/** The bottom bar's items, in order. */
val bottomNavItems = listOf(
    NavigationItem.Map,
    NavigationItem.Info,
    NavigationItem.Saved,
    NavigationItem.Settings
)
