/**
 * David Kohorn
 */
package wpics.fuelstop.model.sensors

import kotlinx.coroutines.flow.Flow
import wpics.fuelstop.model.location.Coordinate

/**
 * The direction the phone is pointing, in degrees clockwise from
 * north (0..360).
 *
 * When the phone lies flat this is where the top edge points. When it is upright (for
 * example in a car mount) it is where the back of the phone points, which is the direction
 * the driver is facing.
 *
 * [trueAzimuthDegrees] is null until the repository has been given a location to correct
 * for magnetic declination
 */
data class OrientationFix(
    val magneticAzimuthDegrees: Float,
    val trueAzimuthDegrees: Float?,
    /** False while the sensor reports low or unreliable accuracy (needs calibrating). */
    val isReliable: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Retrieves the phone's compass direction.
 */
interface OrientationRepository {
    /**
     * Continuous readings while collected. Cancelling the collection stops the sensor.
     * Completes right away if the device has no rotation sensor.
     */
    fun orientationUpdates(): Flow<OrientationFix>

    /**
     * Tells the repository roughly where the user is so compass readings can be corrected
     * from magnetic north to true north (GPS bearings use true north)
     */
    fun updateReferenceLocation(coordinate: Coordinate)
}
