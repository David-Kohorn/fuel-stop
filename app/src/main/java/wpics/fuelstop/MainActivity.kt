/**
 * David Kohorn
 */
package wpics.fuelstop

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import wpics.fuelstop.model.service.HeadingService
import wpics.fuelstop.ui.FuelStopApp
import wpics.fuelstop.ui.theme.FuelStopTheme
import wpics.fuelstop.util.AppVisibility
import wpics.fuelstop.util.FuelStopApplication
import wpics.fuelstop.util.hasLocationPermission
import wpics.fuelstop.util.hasNotificationPermission
import wpics.fuelstop.viewmodel.InfoViewModel
import wpics.fuelstop.viewmodel.MapViewModel
import wpics.fuelstop.viewmodel.SavedViewModel
import wpics.fuelstop.viewmodel.SettingsViewModel

class MainActivity : ComponentActivity() {

    private val appFactory by lazy {
        val container = (application as FuelStopApplication).container

        viewModelFactory {
            initializer {
                MapViewModel(
                    container.headingTracker,
                    container.stationRepository,
                    container.savedRepository,
                    container.settingsRepository
                )
            }
            initializer { InfoViewModel(container.savedRepository) }
            initializer { SavedViewModel(container.savedRepository) }
            initializer { SettingsViewModel(container.settingsRepository) }
        }
    }

    private val mapViewModel: MapViewModel by viewModels { appFactory }
    private val infoViewModel: InfoViewModel by viewModels { appFactory }
    private val savedViewModel: SavedViewModel by viewModels { appFactory }
    private val settingsViewModel: SettingsViewModel by viewModels { appFactory }

    // Only used for the "tracking stopped" alert. The answer doesn't matter: tracking works
    // either way, the alert is just skipped without permission.
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** So the question is asked at most once per visit, rotations included. */
    private var askedForNotifications = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        askedForNotifications = savedInstanceState?.getBoolean(KEY_ASKED_NOTIFICATIONS) ?: false

        // Runs while the app is on screen, and again each time it comes back on screen.
        // Android only lets a location foreground service start while the app is visible, so
        // this is where it is started. It re-runs when:
        //  - the app comes on screen (this also covers rotations: the activity is recreated),
        //  - the user flips the "keep tracking in background" setting, or
        //  - the user grants location permission (the map screen asks the first time).
        // Starting a service that is already running changes nothing.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    settingsViewModel.backgroundTracking,
                    mapViewModel.uiState.map { it.locationPermissionGranted }.distinctUntilChanged()
                ) { enabled, _ -> enabled }
                    .collect { enabled ->
                        if (enabled) startBackgroundTracking()
                        else HeadingService.stop(this@MainActivity)
                    }
            }
        }

        setContent {
            val settings by settingsViewModel.uiState.collectAsStateWithLifecycle()
            FuelStopTheme(darkTheme = settings.darkTheme) {
                FuelStopApp(
                    mapViewModel = mapViewModel,
                    infoViewModel = infoViewModel,
                    savedViewModel = savedViewModel,
                    settingsViewModel = settingsViewModel
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_ASKED_NOTIFICATIONS, askedForNotifications)
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.set(true)
    }

    override fun onStop() {
        // Rotating the screen stops and restarts the activity, but the user hasn't left.
        if (!isChangingConfigurations) AppVisibility.set(false)
        super.onStop()
    }

    /**
     * Starts the background heading service so the heading is ready when the user returns.
     * Only called while the setting is on. The service stops itself after 1 minute without
     * significant movement, and starts fresh the next time the app comes on screen. If the user later revokes location
     * permission in system settings, Android ends the app's process, and the service with it.
     */
    private fun startBackgroundTracking() {
        if (!hasLocationPermission()) return
        HeadingService.start(this)
        askForNotificationsIfNeeded()
    }

    /**
     * Asks for the notification permission, which the "tracking stopped" alert needs. Only asked
     * once background tracking is actually running. Android stops showing the dialog by itself
     * after the user has declined twice.
     */
    private fun askForNotificationsIfNeeded() {
        if (askedForNotifications || hasNotificationPermission()) return
        askedForNotifications = true
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private companion object {
        const val KEY_ASKED_NOTIFICATIONS = "asked_for_notifications"
    }
}