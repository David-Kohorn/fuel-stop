/**
 * David Kohorn
 */
package wpics.fuelstop.model.location

import kotlin.math.asin
import kotlin.math.max
import wpics.fuelstop.model.settings.SettingsRepository

/** A circular area to search for stations. */
data class SearchArea(val center: Coordinate, val radiusMeters: Double)

/**
 * The user's recommendation-zone settings, in meters.
 *
 * @property lookAheadMeters how far in front of the user the zone is centered.
 * @property radiusMeters how far around that center to look for stations.
 */
data class ZoneSettings(val lookAheadMeters: Double, val radiusMeters: Double) {
    companion object {
        const val METERS_PER_MILE = 1_609.344

        fun fromMiles(lookAheadMiles: Float, radiusMiles: Float) = ZoneSettings(
            lookAheadMeters = lookAheadMiles * METERS_PER_MILE,
            radiusMeters = radiusMiles * METERS_PER_MILE
        )

        val DEFAULT = fromMiles(
            SettingsRepository.DEFAULT_LOOK_AHEAD_MILES,
            SettingsRepository.DEFAULT_RADIUS_MILES
        )
    }
}

/**
 * Decides where to look for stations, given where the user is, which way they are heading
 * (from [HeadingEstimator]) and their zone settings
 */
object RoutePredictor {
    // Stations this close are always kept, to allow for GPS error and stations right beside the road.
    private const val ALWAYS_NEARBY_METERS = 100.0

    // The cone is the zone circle as seen from the user, plus some slack for heading error and
    // curving roads, kept between these limits. Never above 90 so nothing behind the user shows
    private const val CONE_SLACK_DEGREES = 15.0
    private const val MIN_CONE_HALF_ANGLE_DEGREES = 30.0
    private const val MAX_CONE_HALF_ANGLE_DEGREES = 75.0

    // Re-search rules: the user moved far enough, or turned enough to shift the zone noticeably.
    private const val MOVE_FRACTION_OF_RADIUS = 0.15
    private const val MIN_MOVE_METERS = 200.0
    private const val TURN_SHIFT_FRACTION_OF_RADIUS = 0.5
    private const val MIN_TURN_DEGREES = 10.0
    private const val MAX_TURN_DEGREES = 30.0

    /**
     * With a [heading]: a circle of the zone radius centered the look-ahead distance in
     * front of [origin]. Without one: the same circle around the user.
     */
    fun searchArea(origin: Coordinate, heading: Float?, zone: ZoneSettings): SearchArea {
        if (heading == null) return SearchArea(origin, zone.radiusMeters)
        return SearchArea(
            center = GeoMath.destination(origin, heading.toDouble(), zone.lookAheadMeters),
            radiusMeters = zone.radiusMeters
        )
    }

    /** The line drawn on the map from the user to the far edge of the zone. */
    fun projectedPath(origin: Coordinate, heading: Float?, zone: ZoneSettings): List<Coordinate> {
        if (heading == null) return emptyList()
        return listOf(
            origin,
            GeoMath.destination(
                origin,
                heading.toDouble(),
                zone.lookAheadMeters + zone.radiusMeters
            )
        )
    }

    /**
     * True if [target] is inside the cone in front of the user (or there is no heading to
     * judge by). Stations behind or beside the user are filtered out.
     */
    fun isAhead(origin: Coordinate, heading: Float?, target: Coordinate, zone: ZoneSettings): Boolean {
        if (heading == null) return true
        if (GeoMath.distanceMeters(origin, target) < ALWAYS_NEARBY_METERS) return true
        val toTarget = GeoMath.bearingDegrees(origin, target)
        return GeoMath.angleDifference(heading.toDouble(), toTarget) <= coneHalfAngleDegrees(zone)
    }

    /**
     * Half the width of the cone, in degrees. Wide for a short look-ahead (the zone circle
     * surrounds the user), narrow for a long one, between 30 and 75 degrees.
     */
    fun coneHalfAngleDegrees(zone: ZoneSettings): Double {
        val ratio = (zone.radiusMeters / zone.lookAheadMeters.coerceAtLeast(1.0)).coerceAtMost(1.0)
        val circleHalfAngle = Math.toDegrees(asin(ratio))
        return (circleHalfAngle + CONE_SLACK_DEGREES)
            .coerceIn(MIN_CONE_HALF_ANGLE_DEGREES, MAX_CONE_HALF_ANGLE_DEGREES)
    }

    /** How far the user must move before the previous results count as stale. */
    fun minMoveBeforeSearchMeters(zone: ZoneSettings): Double =
        max(MIN_MOVE_METERS, zone.radiusMeters * MOVE_FRACTION_OF_RADIUS)

    /**
     * How far the heading must change before the previous results count as stale: enough
     * to move the zone center by half a radius, kept between 10 and 30 degrees.
     */
    fun minTurnBeforeSearchDegrees(zone: ZoneSettings): Double {
        val ratio = (zone.radiusMeters * TURN_SHIFT_FRACTION_OF_RADIUS /
                zone.lookAheadMeters.coerceAtLeast(1.0)).coerceAtMost(1.0)
        return Math.toDegrees(asin(ratio)).coerceIn(MIN_TURN_DEGREES, MAX_TURN_DEGREES)
    }
}
