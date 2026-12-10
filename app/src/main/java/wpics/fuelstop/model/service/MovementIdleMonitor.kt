/**
 * David Kohorn
 */
package wpics.fuelstop.model.service

import wpics.fuelstop.model.location.Coordinate
import wpics.fuelstop.model.location.GeoMath

/**
 * Decides when the user has stopped moving, so background tracking can switch itself off.
 *
 * It remembers an "anchor" position. Moving at least [minMoveMeters] away from it counts as
 * significant movement: the anchor moves to the new spot and the timer restarts. If that
 * doesn't happen for [idleAfterMillis], [isIdle] turns true. GPS jitter while parked is far
 * smaller than the default 100 m, and walking a short distance does count.
 *
 * Pure Kotlin: times are passed in (use a monotonic clock such as SystemClock.elapsedRealtime)
 * so it is easy to test. Not thread safe; call from one thread.
 */
class MovementIdleMonitor(
    private val minMoveMeters: Double = DEFAULT_MIN_MOVE_METERS,
    private val idleAfterMillis: Long = DEFAULT_IDLE_AFTER_MILLIS
) {
    private var anchor: Coordinate? = null
    private var anchorAtMillis = 0L

    /**
     * Restarts the timer at [nowMillis]. The next location fix becomes the new anchor.
     * Call it when tracking starts, and keep calling it while the app is on screen.
     */
    fun reset(nowMillis: Long) {
        anchor = null
        anchorAtMillis = nowMillis
    }

    fun onFix(coordinate: Coordinate, nowMillis: Long) {
        val current = anchor
        if (current == null || GeoMath.distanceMeters(current, coordinate) >= minMoveMeters) {
            anchor = coordinate
            anchorAtMillis = nowMillis
        }
    }

    fun isIdle(nowMillis: Long): Boolean = nowMillis - anchorAtMillis >= idleAfterMillis

    companion object {
        const val DEFAULT_MIN_MOVE_METERS = 100.0
        const val DEFAULT_IDLE_AFTER_MILLIS = 60_000L
    }
}