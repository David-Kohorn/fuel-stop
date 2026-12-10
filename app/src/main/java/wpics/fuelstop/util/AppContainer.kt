/**
 * David Kohorn
 */
package wpics.fuelstop.util

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import wpics.fuelstop.model.local.AppDatabase
import wpics.fuelstop.model.local.SavedStationsRepository
import wpics.fuelstop.model.location.HeadingTracker
import wpics.fuelstop.model.location.LocationRepository
import wpics.fuelstop.model.location.PlayServicesLocationRepository
import wpics.fuelstop.model.sensors.OrientationRepository
import wpics.fuelstop.model.sensors.SensorOrientationRepository
import wpics.fuelstop.model.sensors.SensorTurnRepository
import wpics.fuelstop.model.sensors.TurnRepository
import wpics.fuelstop.model.settings.SettingsRepository
import wpics.fuelstop.model.settings.settingsStore
import wpics.fuelstop.model.station.FuelStationRepository
import wpics.fuelstop.model.station.NlrStationRepository
import wpics.fuelstop.model.station.PlacesStationRepository
import wpics.fuelstop.model.station.StationRepository

/**
 * The app's Application class (registered in AndroidManifest.xml). It owns the [AppContainer],
 * so the repositories are created once per process and shared by the activity and the service.
 */
class FuelStopApplication : Application() {
    /** The app's shared repositories. Created on first use. */
    val container: AppContainer by lazy { AppContainer(this) }
}

/**
 * Creates the app's repositories once and shares them. Both the activity's view models and
 * the background tracking service (HeadingService) need the same instances, so they can't be built
 * inside the activity. Everything is lazy, so nothing is created until it is first used.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** For work that must outlive any screen. Runs on the main thread. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val savedRepository: SavedStationsRepository by lazy {
        SavedStationsRepository(AppDatabase.get(appContext).savedStationDao())
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext.settingsStore)
    }

    val locationRepository: LocationRepository by lazy {
        PlayServicesLocationRepository(appContext)
    }

    val orientationRepository: OrientationRepository by lazy {
        SensorOrientationRepository(appContext)
    }

    val turnRepository: TurnRepository by lazy {
        SensorTurnRepository(appContext)
    }

    /** The shared location and heading source. */
    val headingTracker: HeadingTracker by lazy {
        HeadingTracker(
            locationRepository,
            orientationRepository,
            turnRepository,
            applicationScope
        )
    }

    // Gas -> Google Places, EV -> NLR
    val stationRepository: StationRepository by lazy {
        FuelStationRepository(
            gas = PlacesStationRepository(appContext),
            ev = NlrStationRepository()
        )
    }
}
