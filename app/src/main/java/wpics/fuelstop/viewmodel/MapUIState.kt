/**
 * David Kohorn
 */
package wpics.fuelstop.viewmodel

import wpics.fuelstop.model.location.Coordinate
import wpics.fuelstop.model.location.HeadingSource
import wpics.fuelstop.model.location.SearchArea
import wpics.fuelstop.model.station.OpenStatus
import wpics.fuelstop.model.station.OpeningHours
import wpics.fuelstop.model.station.Station

/** A station found ahead of the user, ready to show. */
data class RecommendedStation(
    val station: Station,
    val distanceMeters: Double,
    val isSaved: Boolean,
    /** Open or closed right now, from the station's listed hours. Refreshed on every location fix. */
    val openStatus: OpenStatus = OpeningHours.statusAt(station.hours)
)

data class MapUiState(
    val currentLocation: Coordinate? = null,
    val headingDegrees: Float? = null,
    /** Which sensors the heading came from (GPS, compass, both, or held from earlier). */
    val headingSource: HeadingSource? = null,
    /** The recommendation zone: where we are searching right now. */
    val searchArea: SearchArea? = null,
    val projectedPath: List<Coordinate> = emptyList(),
    val stations: List<RecommendedStation> = emptyList(),
    val selectedStationId: String? = null,
    val evMode: Boolean = false,
    val locationPermissionGranted: Boolean = false,
    val isLoadingLocation: Boolean = false,
    val isSearching: Boolean = false,
    val locationMessage: String = "Location permission is needed to show your position.",
    val searchError: String? = null
) {
    val selectedStation: RecommendedStation?
        get() = stations.firstOrNull { it.station.id == selectedStationId }
}
