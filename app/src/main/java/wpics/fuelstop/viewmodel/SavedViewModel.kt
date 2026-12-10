/**
 * David Kohorn
 */
package wpics.fuelstop.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import wpics.fuelstop.model.local.SavedStationsRepository
import wpics.fuelstop.model.station.Station

class SavedViewModel(
    private val repo: SavedStationsRepository
) : ViewModel() {

    val uiState: StateFlow<SavedUiState> = repo.stations
        .map { SavedUiState(stations = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SavedUiState())

    fun save(station: Station) = viewModelScope.launch { repo.save(station) }

    fun remove(id: String) = viewModelScope.launch { repo.remove(id) }
}
