/**
 * David Kohorn
 */
package wpics.fuelstop.model.location

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wpics.fuelstop.model.sensors.OrientationRepository
import wpics.fuelstop.model.sensors.TurnRepository

/**
 * The latest location and heading, version tracks each new state
 */
data class TrackingState(
    val fix: LocationFix? = null,
    val heading: HeadingEstimate? = null,
    /** True when the location updates stopped because of an error (for example Location is off). */
    val locationFailed: Boolean = false,
    val isRunning: Boolean = false,
    val version: Long = 0L
)

/**
 * Keeps the user's location and heading up to date using GPS, compass, and turn sensors.
 */
class HeadingTracker(
    private val locationRepository: LocationRepository,
    private val orientationRepository: OrientationRepository,
    private val turnRepository: TurnRepository,
    private val scope: CoroutineScope
) {
    private val estimator = HeadingEstimator()

    private val _state = MutableStateFlow(TrackingState())
    val state: StateFlow<TrackingState> = _state.asStateFlow()

    private val owners = mutableSetOf<Any>()
    private var job: Job? = null

    /** Starts the sensors if they aren't running */
    fun acquire(owner: Any) {
        owners.add(owner)
        if (job == null) start()
    }

    /** Stops the sensors once not needed */
    fun release(owner: Any) {
        owners.remove(owner)
        if (owners.isEmpty()) stop()
    }

    /**
     * The fresh heading right now
     */
    fun currentHeading(): HeadingEstimate? = estimator.estimate()

    private fun start() {
        _state.update { it.copy(isRunning = true, locationFailed = false) }
        job = scope.launch {
            // Quick first fix so we don't wait for the first location update.
            if (_state.value.fix == null) {
                launch {
                    val seed = locationRepository.getCurrentLocation()
                    if (seed != null && _state.value.fix == null) onFix(LocationFix(seed))
                }
            }

            // If the phone lacks the compass or turn sensors (or they fail), those flows just
            // end and the heading falls back to GPS bearing alone.
            launch {
                locationRepository.locationUpdates()
                    .catch { _state.update { it.copy(locationFailed = true) } }
                    .collect { onFix(it) }
            }
            launch {
                orientationRepository.orientationUpdates()
                    .catch { }
                    .collect {
                        estimator.onOrientation(it)
                        publish()
                    }
            }
            launch {
                turnRepository.turnUpdates()
                    .catch { }
                    .collect { estimator.onTurn(it) }
            }
        }
    }

    private fun stop() {
        job?.cancel()
        job = null
        // The last location and heading stay in [state] so they are ready when we start again.
        _state.update { it.copy(isRunning = false) }
    }

    private fun onFix(fix: LocationFix) {
        // Lets the compass be corrected from magnetic north to true north.
        orientationRepository.updateReferenceLocation(fix.coordinate)
        estimator.onLocation(fix)
        publish(fix)
    }

    private fun publish(newFix: LocationFix? = null) {
        val heading = estimator.estimate()
        _state.update {
            it.copy(
                fix = newFix ?: it.fix,
                heading = heading,
                locationFailed = if (newFix != null) false else it.locationFailed,
                version = it.version + 1
            )
        }
    }
}
