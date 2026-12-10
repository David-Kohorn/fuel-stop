/**
 * David Kohorn
 */
package wpics.fuelstop.model.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.settingsStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val store: DataStore<Preferences>) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val EV_MODE = booleanPreferencesKey("ev_mode")
        val LOOK_AHEAD_MILES = floatPreferencesKey("look_ahead_miles")
        val RADIUS_MILES = floatPreferencesKey("radius_miles")
        val BACKGROUND_TRACKING = booleanPreferencesKey("background_tracking")
    }

    val darkTheme: Flow<Boolean> = store.data.map { it[Keys.DARK_THEME] ?: false }
    val evMode: Flow<Boolean> = store.data.map { it[Keys.EV_MODE] ?: false }

    /** How far in front of the user the recommendation zone is centered, in miles. */
    val lookAheadMiles: Flow<Float> = store.data.map {
        (it[Keys.LOOK_AHEAD_MILES] ?: DEFAULT_LOOK_AHEAD_MILES)
            .coerceIn(MIN_LOOK_AHEAD_MILES, MAX_LOOK_AHEAD_MILES)
    }

    /** Radius of the recommendation zone around its center, in miles. */
    val radiusMiles: Flow<Float> = store.data.map {
        (it[Keys.RADIUS_MILES] ?: DEFAULT_RADIUS_MILES)
            .coerceIn(MIN_RADIUS_MILES, MAX_RADIUS_MILES)
    }

    /**
     * Whether the heading keeps being tracked (by the foreground service) while the app is
     * not on screen. On by default.
     */
    val backgroundTracking: Flow<Boolean> =
        store.data.map { it[Keys.BACKGROUND_TRACKING] ?: DEFAULT_BACKGROUND_TRACKING }

    suspend fun setDarkTheme(enabled: Boolean) {
        store.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setEvMode(enabled: Boolean) {
        store.edit { it[Keys.EV_MODE] = enabled }
    }

    suspend fun setBackgroundTracking(enabled: Boolean) {
        store.edit { it[Keys.BACKGROUND_TRACKING] = enabled }
    }

    suspend fun setLookAheadMiles(miles: Float) {
        store.edit {
            it[Keys.LOOK_AHEAD_MILES] = miles.coerceIn(MIN_LOOK_AHEAD_MILES, MAX_LOOK_AHEAD_MILES)
        }
    }

    suspend fun setRadiusMiles(miles: Float) {
        store.edit {
            it[Keys.RADIUS_MILES] = miles.coerceIn(MIN_RADIUS_MILES, MAX_RADIUS_MILES)
        }
    }

    companion object {
        const val MIN_LOOK_AHEAD_MILES = 0.5f
        const val MAX_LOOK_AHEAD_MILES = 10f
        const val DEFAULT_LOOK_AHEAD_MILES = 2.5f

        const val MIN_RADIUS_MILES = 1f
        const val MAX_RADIUS_MILES = 5f
        const val DEFAULT_RADIUS_MILES = 2f

        const val DEFAULT_BACKGROUND_TRACKING = true
    }
}
