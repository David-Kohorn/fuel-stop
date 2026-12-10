/**
 * David Kohorn
 */
package wpics.fuelstop.model.location

import kotlin.math.exp
import wpics.fuelstop.model.sensors.OrientationFix
import wpics.fuelstop.model.sensors.OrientationMath
import wpics.fuelstop.model.sensors.TurnFix

/** Which sensors the current heading came from */
enum class HeadingSource {
    GPS,
    COMPASS,
    /** Both GPS and Compass */
    FUSED,

    /** Buffered data if no new reading */
    HELD
}

/** The direction the user is heading, in degrees clockwise from true north */
data class HeadingEstimate(val degrees: Float, val source: HeadingSource)

/**
 * Combines GPS bearing, compass, and turn detection into one heading
 */
class HeadingEstimator(
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private var fix: LocationFix? = null
    private var fixAt = 0L
    private var orientation: OrientationFix? = null
    private var orientationAt = 0L
    private var turn: TurnFix? = null
    private var turnAt = 0L

    private var compassOffset: Float? = null
    private var heading: Float? = null
    private var lastTargetAt = 0L
    private var lastEstimateAt: Long? = null

    /** Learned compass correction in degrees (GPS minus compass), or null if not learned yet. */
    val compassOffsetDegrees: Float? get() = compassOffset

    fun onLocation(newFix: LocationFix) {
        val now = clock()
        fix = newFix
        fixAt = now
        learnCompassOffset(newFix, now)
    }

    fun onOrientation(newOrientation: OrientationFix) {
        orientation = newOrientation
        orientationAt = clock()
    }

    fun onTurn(newTurn: TurnFix) {
        turn = newTurn
        turnAt = clock()
    }

    /** Forget everything, for example when the app resumes after a long pause */
    fun reset() {
        fix = null
        orientation = null
        turn = null
        compassOffset = null
        heading = null
        lastEstimateAt = null
    }

    /** The current best heading, or null if we can't tell where the user is going */
    fun estimate(): HeadingEstimate? {
        val now = clock()
        val turning = isTurning(now)
        val gps = freshFix(now)?.let { gpsBearing(it, MIN_GPS_SPEED_MPS) }
        val offset = compassOffset
        val compass = freshCompassTrue(now)?.let {
            OrientationMath.normalizeDegrees(it + (offset ?: 0f))
        }

        val target: Float?
        val source: HeadingSource
        when {
            gps != null && compass != null -> {
                val compassWeight = when {
                    !turning -> COMPASS_WEIGHT_STEADY
                    offset != null -> COMPASS_WEIGHT_TURNING
                    else -> COMPASS_WEIGHT_TURNING_UNCALIBRATED
                }
                target = OrientationMath.normalizeDegrees(
                    gps + compassWeight * signedDifference(compass, gps)
                )
                source = HeadingSource.FUSED
            }
            gps != null -> {
                target = gps
                source = HeadingSource.GPS
            }
            compass != null -> {
                target = compass
                source = HeadingSource.COMPASS
            }
            else -> {
                target = null
                source = HeadingSource.HELD
            }
        }

        val previousAt = lastEstimateAt
        lastEstimateAt = now
        val current = heading

        if (target == null) {
            if (current != null && now - lastTargetAt <= HOLD_MILLIS) {
                return HeadingEstimate(current, HeadingSource.HELD)
            }
            heading = null
            return null
        }
        lastTargetAt = now

        // Smooth over time so the heading doesn't jitter, but follow quickly through a turn.
        val smoothed = if (current == null) {
            target
        } else {
            val dtSeconds = previousAt?.let { (now - it).coerceIn(0L, 1_000L) / 1_000f } ?: 0f
            val tau = if (turning) TAU_TURNING_SECONDS else TAU_STEADY_SECONDS
            val k = 1f - exp(-dtSeconds / tau)
            OrientationMath.normalizeDegrees(current + k * signedDifference(target, current))
        }
        heading = smoothed
        return HeadingEstimate(smoothed, source)
    }

    /**
     * While moving steadily and not turning, nudge the stored compass correction toward
     * (GPS bearing - compass)
     */
    private fun learnCompassOffset(newFix: LocationFix, now: Long) {
        val bearing = gpsBearing(newFix, OFFSET_LEARN_MIN_SPEED_MPS) ?: return
        val compass = freshCompassTrue(now) ?: return
        if (isTurning(now)) return

        val sample = signedDifference(bearing, compass)
        val current = compassOffset
        compassOffset = if (current == null) {
            sample
        } else {
            signedDifference(current + OFFSET_LEARN_RATE * signedDifference(sample, current), 0f)
        }
    }

    private fun freshFix(now: Long): LocationFix? =
        fix?.takeIf { now - fixAt <= GPS_STALE_MILLIS }

    /** True-north compass heading if the sensor is trustworthy */
    private fun freshCompassTrue(now: Long): Float? {
        val o = orientation ?: return null
        if (now - orientationAt > ORIENTATION_STALE_MILLIS || !o.isReliable) return null
        return o.trueAzimuthDegrees
    }

    private fun isTurning(now: Long): Boolean {
        val t = turn ?: return false
        return now - turnAt <= TURN_STALE_MILLIS && t.isTurning
    }

    /** GPS bearing, only if the device reports one and it is moving fast enough */
    private fun gpsBearing(f: LocationFix, minSpeed: Float): Float? {
        val bearing = f.bearingDegrees ?: return null
        val speed = f.speedMetersPerSecond ?: return null
        return if (speed >= minSpeed) bearing else null
    }

    /** Shortest signed angle between 2 angles */
    private fun signedDifference(a: Float, b: Float): Float =
        (((a - b) % 360f) + 540f) % 360f - 180f

    companion object {
        // GPS bearing is noise below this speed (same value RoutePredictor uses today).
        const val MIN_GPS_SPEED_MPS = 2f

        // Learning the compass correction needs a cleaner bearing than steering does.
        const val OFFSET_LEARN_MIN_SPEED_MPS = 4f
        const val OFFSET_LEARN_RATE = 0.15f

        // How much of the compass goes into the heading while GPS is also available.
        const val COMPASS_WEIGHT_STEADY = 0.2f
        const val COMPASS_WEIGHT_TURNING = 0.7f
        const val COMPASS_WEIGHT_TURNING_UNCALIBRATED = 0.4f

        // How quickly the output heading catches up with its target.
        const val TAU_STEADY_SECONDS = 1.0f
        const val TAU_TURNING_SECONDS = 0.25f

        // How long a reading counts as fresh.
        const val GPS_STALE_MILLIS = 6_000L
        const val ORIENTATION_STALE_MILLIS = 2_000L
        const val TURN_STALE_MILLIS = 1_000L

        // How long to keep the last heading with no fresh sensor data (a red light, a tunnel).
        const val HOLD_MILLIS = 120_000L
    }
}
