/**
 * David Kohorn
 */
package wpics.fuelstop.viewmodel

import wpics.fuelstop.model.station.Station

data class InfoUiState(
    val selectedStation: Station? = null,
    /** From the user's location when the station was selected on the map. */
    val distanceMeters: Double? = null,
    val isSaved: Boolean = false
)
