/**
 * David Kohorn
 */
package wpics.fuelstop.model.location

import kotlinx.coroutines.flow.Flow

data class LocationFix(
    val coordinate: Coordinate,
    val bearingDegrees: Float? = null, //degrees clockwise from true north
    val speedMetersPerSecond: Float? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Retrieves the device's location.
 */
interface LocationRepository {
    /** null if one cannot be obtained. */
    suspend fun getCurrentLocation(): Coordinate?

    fun locationUpdates(): Flow<LocationFix>
}
