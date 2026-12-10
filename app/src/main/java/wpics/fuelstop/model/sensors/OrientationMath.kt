/**
 * David Kohorn
 */
package wpics.fuelstop.model.sensors

import kotlin.math.abs
import kotlin.math.atan2

object OrientationMath {
    // |R[8]| is how vertical the screen's normal is: 1 when the phone lies flat, 0 when upright.
    // 0.7 is roughly 45 degrees of tilt.
    private const val FLAT_THRESHOLD = 0.7f

    /**
     * Direction the phone points, from the 3x3 row-major rotation matrix produced by
     * SensorManager.getRotationMatrixFromVector (world axes: east, north, up).
     */
    fun headingDegrees(rotationMatrix: FloatArray): Float {
        val flat = abs(rotationMatrix[8]) > FLAT_THRESHOLD
        val east = if (flat) rotationMatrix[1] else -rotationMatrix[2]
        val north = if (flat) rotationMatrix[4] else -rotationMatrix[5]
        return normalizeDegrees(Math.toDegrees(atan2(east.toDouble(), north.toDouble())).toFloat())
    }

    /** Wraps any angle into 0..360. */
    fun normalizeDegrees(degrees: Float): Float = ((degrees % 360f) + 360f) % 360f
}
