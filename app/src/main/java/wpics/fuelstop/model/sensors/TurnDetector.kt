/**
 * David Kohorn
 */
package wpics.fuelstop.model.sensors

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Turns raw turn-rate samples into a steady "are we turning?" signal.
 *
 * Two thresholds (hysteresis) plus minimum durations stop it flickering: a turn only
 * starts after the rate stays above [onThresholdDegPerSec] for [minOnMillis], and only
 * ends after it stays below [offThresholdDegPerSec] for [minOffMillis]. Bumps and
 * single jolts are too short to count, and a gentle highway curve stays below the
 * threshold.
 */
class TurnDetector(
    private val onThresholdDegPerSec: Float = 8f,
    private val offThresholdDegPerSec: Float = 4f,
    private val minOnMillis: Long = 250L,
    private val minOffMillis: Long = 500L,
    /** 0..1. Higher follows the raw signal more closely; lower is smoother. */
    private val smoothing: Float = 0.3f
) {
    private var smoothedRate = 0f
    private var turning = false
    private var conditionSinceMillis: Long? = null

    fun update(rawRateDegPerSec: Float, timestampMillis: Long): TurnFix {
        smoothedRate += smoothing * (rawRateDegPerSec - smoothedRate)
        val magnitude = abs(smoothedRate)

        // The condition that would flip the state, e.g. "fast enough to be turning".
        val wantsFlip = if (turning) magnitude < offThresholdDegPerSec
        else magnitude >= onThresholdDegPerSec

        if (wantsFlip) {
            val since = conditionSinceMillis ?: timestampMillis.also { conditionSinceMillis = it }
            val required = if (turning) minOffMillis else minOnMillis
            if (timestampMillis - since >= required) {
                turning = !turning
                conditionSinceMillis = null
            }
        } else {
            conditionSinceMillis = null
        }

        return TurnFix(smoothedRate, turning, timestampMillis)
    }

    companion object {
        private const val RAD_TO_DEG = 57.29578f

        /**
         * Turn rate around the vertical axis, in degrees per second (positive = turning
         * right, to match compass headings, which grow clockwise).
         *
         * @param gyro angular velocity in rad/s about the phone's x, y, z axes.
         * @param up which way is up in the phone's own axes (from the gravity sensor or the
         *   accelerometer at rest). Doesn't need to be normalized. Projecting the rotation
         *   onto "up" is what makes this independent of how the phone is mounted, and
         *   tilting the phone toward or away from you adds almost nothing.
         */
        fun turnRateDegPerSec(gyro: FloatArray, up: FloatArray): Float {
            val norm = sqrt(up[0] * up[0] + up[1] * up[1] + up[2] * up[2])
            if (norm < 1e-3f) return 0f
            val aroundUp = (gyro[0] * up[0] + gyro[1] * up[1] + gyro[2] * up[2]) / norm
            // Android's positive rotation is counter-clockwise seen from above = left turn.
            return -aroundUp * RAD_TO_DEG
        }
    }
}
