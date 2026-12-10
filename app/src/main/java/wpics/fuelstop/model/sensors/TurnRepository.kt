/**
 * David Kohorn
 */
package wpics.fuelstop.model.sensors

import kotlinx.coroutines.flow.Flow

/**
 * How fast the user is turning right now, measured around the vertical axis (so it works
 * the same whether the phone is flat, mounted upright, in portrait or landscape).
 */
data class TurnFix(
    /** Smoothed turn speed in degrees per second. Positive = turning right, negative = left. */
    val turnRateDegreesPerSecond: Float,
    /** True during a real turn (a corner or curve), not on bumps or small lane drifts. */
    val isTurning: Boolean,
    val timestampMillis: Long
)

/**
 * Detects when the user is turning, using the gyroscope and accelerometer.
 */
interface TurnRepository {
    /**
     * Continuous readings while collected. Cancelling the collection stops the sensors.
     * Completes right away if the device lacks a gyroscope or accelerometer.
     */
    fun turnUpdates(): Flow<TurnFix>
}
