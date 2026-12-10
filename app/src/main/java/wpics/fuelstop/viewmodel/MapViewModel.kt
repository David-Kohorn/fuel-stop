/**
 * David Kohorn
 */
package wpics.fuelstop.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wpics.fuelstop.model.local.SavedStationsRepository
import wpics.fuelstop.model.location.Coordinate
import wpics.fuelstop.model.location.GeoMath
import wpics.fuelstop.model.location.HeadingEstimate
import wpics.fuelstop.model.location.HeadingTracker
import wpics.fuelstop.model.location.LocationFix
import wpics.fuelstop.model.location.RoutePredictor
import wpics.fuelstop.model.location.TrackingState
import wpics.fuelstop.model.location.ZoneSettings
import wpics.fuelstop.model.settings.SettingsRepository
import wpics.fuelstop.model.station.OpeningHours
import wpics.fuelstop.model.station.Station
import wpics.fuelstop.model.station.StationRepository

class MapViewModel(
    private val headingTracker: HeadingTracker,
    private val stationRepository: StationRepository,
    private val savedRepository: SavedStationsRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private var trackerJob: Job? = null
    private var searchJob: Job? = null
    private var latestFix: LocationFix? = null
    private var lastHandledFix: LocationFix? = null
    private var latestHeading: Float? = null
    private var lastSearchOrigin: Coordinate? = null
    private var lastSearchHeading: Float? = null
    private var lastSearchTime = 0L
    private var savedIds: Set<String> = emptySet()

    /** The recommendation zone from the Settings sliders. */
    private var zone = ZoneSettings.DEFAULT

    init {
        // Keep the "saved" highlight on map markers in sync with the database.
        viewModelScope.launch {
            savedRepository.stations.collect { saved ->
                savedIds = saved.map { it.id }.toSet()
                _uiState.update { state ->
                    state.copy(stations = state.stations.map {
                        it.copy(isSaved = it.station.id in savedIds)
                    })
                }
            }
        }

        // Gas <-> EV toggle from Settings: clear results and search again.
        viewModelScope.launch {
            settingsRepository.evMode.distinctUntilChanged().collect { ev ->
                _uiState.update {
                    it.copy(evMode = ev, stations = emptyList(), selectedStationId = null)
                }
                lastSearchOrigin = null
                searchStations()
            }
        }

        // Look-ahead / radius sliders from Settings: move the zone and search again.
        viewModelScope.launch {
            combine(
                settingsRepository.lookAheadMiles,
                settingsRepository.radiusMiles
            ) { lookAheadMiles, radiusMiles ->
                ZoneSettings.fromMiles(lookAheadMiles, radiusMiles)
            }.distinctUntilChanged().collect { newZone ->
                zone = newZone
                lastSearchOrigin = null // forces a fresh search below
                refreshHeading(headingTracker.currentHeading(), force = true)
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                locationPermissionGranted = granted,
                locationMessage = if (granted) {
                    "Finding your location..."
                } else {
                    "Location permission denied. Allow location access to see stations."
                }
            )
        }
    }

    /**
     * Call only when a location permission is granted. Safe to call repeatedly. Starts the
     * shared location and heading tracker and follows its updates while the map is showing.
     */
    fun startLocationUpdates() {
        if (trackerJob?.isActive == true) return

        headingTracker.acquire(this)
        _uiState.update { it.copy(isLoadingLocation = latestFix == null) }
        trackerJob = viewModelScope.launch {
            headingTracker.state.collect { onTrackingState(it) }
        }
    }

    /** Called when the map leaves the screen so we don't drain the battery. */
    fun stopLocationUpdates() {
        trackerJob?.cancel()
        trackerJob = null
        headingTracker.release(this)
    }

    fun selectStation(id: String?) {
        _uiState.update { it.copy(selectedStationId = id) }
    }

    fun toggleSaved(station: Station) {
        viewModelScope.launch {
            if (station.id in savedIds) savedRepository.remove(station.id)
            else savedRepository.save(station)
        }
    }

    /** Called for every location fix and every compass reading from the tracker. */
    private fun onTrackingState(state: TrackingState) {
        val fix = state.fix
        if (fix != null && fix !== lastHandledFix) {
            lastHandledFix = fix
            latestFix = fix

            _uiState.update { current ->
                current.copy(
                    currentLocation = fix.coordinate,
                    isLoadingLocation = false,
                    locationMessage = "Location updated.",
                    // Distances change as the user moves.
                    stations = current.stations.map {
                        it.copy(
                            distanceMeters = distanceTo(fix, it.station),
                            openStatus = OpeningHours.statusAt(it.station.hours)
                        )
                    }
                )
            }
            refreshHeading(state.heading, force = true)
        } else {
            refreshHeading(state.heading)
        }

        if (state.locationFailed) {
            _uiState.update {
                it.copy(
                    isLoadingLocation = false,
                    locationMessage = "Location could not be retrieved."
                )
            }
        }
    }

    /**
     * Takes the tracker's latest heading, publishes it (and the zone drawn from it) when it
     * changed enough to matter, and searches if the previous results have gone stale. Called
     * on every compass reading (many times a second) and every location fix.
     */
    private fun refreshHeading(estimate: HeadingEstimate?, force: Boolean = false) {
        val heading = estimate?.degrees
        latestHeading = heading

        val fix = latestFix
        val shown = _uiState.value.headingDegrees
        val changed = force ||
                estimate?.source != _uiState.value.headingSource ||
                (heading == null) != (shown == null) ||
                (heading != null && shown != null &&
                        GeoMath.angleDifference(heading.toDouble(), shown.toDouble()) >=
                        HEADING_PUBLISH_DEGREES)

        if (changed) {
            _uiState.update {
                it.copy(
                    headingDegrees = heading,
                    headingSource = estimate?.source,
                    projectedPath = fix?.let { f ->
                        RoutePredictor.projectedPath(f.coordinate, heading, zone)
                    } ?: emptyList(),
                    // No heading, no zone to draw.
                    searchArea = if (fix != null && heading != null) {
                        RoutePredictor.searchArea(fix.coordinate, heading, zone)
                    } else {
                        null
                    }
                )
            }
        }

        if (fix != null && shouldSearch(fix)) searchStations()
    }

    /**
     * Searching costs money and quota, so only do it when the user has moved or
     * turned enough that the previous results are stale.
     */
    private fun shouldSearch(fix: LocationFix): Boolean {
        val previousOrigin = lastSearchOrigin ?: return true
        if (System.currentTimeMillis() - lastSearchTime < MIN_SEARCH_INTERVAL_MS) return false

        val moved = GeoMath.distanceMeters(previousOrigin, fix.coordinate)
        if (moved > RoutePredictor.minMoveBeforeSearchMeters(zone)) return true

        val before = lastSearchHeading
        val now = latestHeading
        if ((before == null) != (now == null)) return true
        if (before != null && now != null) {
            return GeoMath.angleDifference(before.toDouble(), now.toDouble()) >
                    RoutePredictor.minTurnBeforeSearchDegrees(zone)
        }
        return false
    }

    private fun searchStations() {
        val fix = latestFix ?: return
        // The zone only exists in front of the user, so no heading means no search.
        // Results are requested as soon as the first heading arrives.
        val heading = latestHeading ?: return
        val origin = fix.coordinate
        val searchZone = zone

        searchJob?.cancel()
        lastSearchOrigin = origin
        lastSearchHeading = heading
        lastSearchTime = System.currentTimeMillis()

        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, searchError = null) }

            val area = RoutePredictor.searchArea(origin, heading, searchZone)
            val result = stationRepository.searchNearby(
                center = area.center,
                radiusMeters = area.radiusMeters,
                evCharging = _uiState.value.evMode
            )

            result
                .onSuccess { found ->
                    val user = latestFix ?: fix
                    val recommended = found.mapNotNull { station ->
                        val position = station.coordinateOrNull() ?: return@mapNotNull null
                        if (!RoutePredictor.isAhead(origin, heading, position, searchZone)) {
                            return@mapNotNull null
                        }
                        RecommendedStation(
                            station = station,
                            distanceMeters = GeoMath.distanceMeters(user.coordinate, position),
                            isSaved = station.id in savedIds
                        )
                    }.sortedBy { it.distanceMeters }

                    _uiState.update { state ->
                        state.copy(
                            isSearching = false,
                            stations = recommended,
                            selectedStationId = state.selectedStationId
                                ?.takeIf { id -> recommended.any { it.station.id == id } }
                        )
                    }
                }
                .onFailure { error ->
                    // The full error (API codes and all) goes to Logcat; the map only shows a
                    // short message.  adb logcat -s MapViewModel
                    Log.w(TAG, "Station search failed", error)
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchError = "Couldn't load stations."
                        )
                    }
                }
        }
    }

    private fun distanceTo(fix: LocationFix, station: Station): Double {
        val position = station.coordinateOrNull() ?: return 0.0
        return GeoMath.distanceMeters(fix.coordinate, position)
    }

    private fun Station.coordinateOrNull(): Coordinate? {
        val lat = latitude ?: return null
        val lng = longitude ?: return null
        return Coordinate(lat, lng)
    }

    private companion object {
        const val TAG = "MapViewModel"

        // Shortest gap between searches, once the user has moved or turned enough.
        const val MIN_SEARCH_INTERVAL_MS = 4_000L

        // The compass reports many times a second; only redraw the map for real changes.
        const val HEADING_PUBLISH_DEGREES = 2.0
    }
}