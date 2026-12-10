/**
 * David Kohorn
 */
package wpics.fuelstop.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import wpics.fuelstop.model.settings.SettingsRepository

class SettingsViewModel(
    private val repo: SettingsRepository
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> =
        combine(
            repo.darkTheme,
            repo.evMode,
            repo.lookAheadMiles,
            repo.radiusMiles,
            repo.backgroundTracking
        ) { dark, ev, lookAhead, radius, background ->
            SettingsUiState(
                darkTheme = dark,
                evMode = ev,
                lookAheadMiles = lookAhead,
                radiusMiles = radius,
                backgroundTracking = background
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            SettingsUiState()
        )

    /**
     * The saved "keep tracking in background" setting. MainActivity uses this to start or stop
     * the HeadingService. Unlike [uiState], it never emits a placeholder default before the
     * saved value has loaded, so the service is never started by mistake.
     */
    val backgroundTracking: Flow<Boolean> = repo.backgroundTracking

    fun setDarkTheme(enabled: Boolean) =
        viewModelScope.launch { repo.setDarkTheme(enabled) }

    fun setEvMode(enabled: Boolean) =
        viewModelScope.launch { repo.setEvMode(enabled) }

    fun setBackgroundTracking(enabled: Boolean) =
        viewModelScope.launch { repo.setBackgroundTracking(enabled) }

    fun setLookAheadMiles(miles: Float) =
        viewModelScope.launch { repo.setLookAheadMiles(miles) }

    fun setRadiusMiles(miles: Float) =
        viewModelScope.launch { repo.setRadiusMiles(miles) }

    companion object {
        /** Slider ranges for the Settings screen, so the screen never reads the repository. */
        val LOOK_AHEAD_RANGE_MILES =
            SettingsRepository.MIN_LOOK_AHEAD_MILES..SettingsRepository.MAX_LOOK_AHEAD_MILES
        val RADIUS_RANGE_MILES =
            SettingsRepository.MIN_RADIUS_MILES..SettingsRepository.MAX_RADIUS_MILES
    }
}
