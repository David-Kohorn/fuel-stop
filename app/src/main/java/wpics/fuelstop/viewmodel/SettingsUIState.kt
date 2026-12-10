/**
 * David Kohorn
 */
package wpics.fuelstop.viewmodel

import wpics.fuelstop.model.settings.SettingsRepository

data class SettingsUiState(
    val darkTheme: Boolean = false,
    val evMode: Boolean = false,
    val lookAheadMiles: Float = SettingsRepository.DEFAULT_LOOK_AHEAD_MILES,
    val radiusMiles: Float = SettingsRepository.DEFAULT_RADIUS_MILES,
    val backgroundTracking: Boolean = SettingsRepository.DEFAULT_BACKGROUND_TRACKING
)
