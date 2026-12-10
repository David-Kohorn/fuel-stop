/**
 * David Kohorn
 */
package wpics.fuelstop.viewmodel

import wpics.fuelstop.model.station.Station

data class SavedUiState(
    val stations: List<Station> = emptyList()
)
