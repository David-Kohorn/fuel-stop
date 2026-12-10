/**
 * David Kohorn
 */
package wpics.fuelstop.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import wpics.fuelstop.model.local.SavedStationsRepository
import wpics.fuelstop.model.station.Station

class InfoViewModel(
    private val savedRepository: SavedStationsRepository
) : ViewModel() {

    private data class Selection(val station: Station, val distanceMeters: Double?)

    private val selection = MutableStateFlow<Selection?>(null)

    val uiState: StateFlow<InfoUiState> = combine(selection, savedRepository.stations) { selected, saved ->
        InfoUiState(
            selectedStation = selected?.station,
            distanceMeters = selected?.distanceMeters,
            isSaved = selected != null && saved.any { it.id == selected.station.id }
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, InfoUiState())

    fun select(station: Station, distanceMeters: Double?) {
        selection.value = Selection(station, distanceMeters)
    }

    fun toggleSaved() {
        val station = selection.value?.station ?: return
        viewModelScope.launch {
            val alreadySaved = savedRepository.stations.first().any { it.id == station.id }
            if (alreadySaved) savedRepository.remove(station.id) else savedRepository.save(station)
        }
    }
}
