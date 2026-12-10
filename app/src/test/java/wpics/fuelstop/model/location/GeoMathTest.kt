package wpics.fuelstop.model.location

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoMathTest {

    private val origin = Coordinate(0.0, 0.0)

    // One degree of latitude on the 6,371 km sphere GeoMath uses.
    private val metersPerDegree = 111_194.9

    @Test
    fun distance_toSamePoint_isZero() {
        assertEquals(0.0, GeoMath.distanceMeters(origin, origin), 0.001)
    }

    @Test
    fun distance_oneDegreeOfLatitude() {
        val north = Coordinate(1.0, 0.0)
        assertEquals(metersPerDegree, GeoMath.distanceMeters(origin, north), 1.0)
    }

    @Test
    fun distance_isSymmetric() {
        val a = Coordinate(42.2626, -71.8023)
        val b = Coordinate(42.3601, -71.0589)
        assertEquals(GeoMath.distanceMeters(a, b), GeoMath.distanceMeters(b, a), 0.001)
    }

    @Test
    fun bearing_toEachCompassDirection() {
        assertEquals(0.0, GeoMath.bearingDegrees(origin, Coordinate(1.0, 0.0)), 0.01)
        assertEquals(90.0, GeoMath.bearingDegrees(origin, Coordinate(0.0, 1.0)), 0.01)
        assertEquals(180.0, GeoMath.bearingDegrees(origin, Coordinate(-1.0, 0.0)), 0.01)
        assertEquals(270.0, GeoMath.bearingDegrees(origin, Coordinate(0.0, -1.0)), 0.01)
    }

    @Test
    fun destination_east_reachesNextDegreeOfLongitude() {
        val result = GeoMath.destination(origin, 90.0, metersPerDegree)
        assertEquals(0.0, result.latitude, 0.0001)
        assertEquals(1.0, result.longitude, 0.0001)
    }

    @Test
    fun destination_thenDistance_roundTrips() {
        val start = Coordinate(42.2626, -71.8023)
        val end = GeoMath.destination(start, 37.0, 3_000.0)
        assertEquals(3_000.0, GeoMath.distanceMeters(start, end), 0.5)
        assertEquals(37.0, GeoMath.bearingDegrees(start, end), 0.1)
    }

    @Test
    fun angleDifference_wrapsAroundNorth() {
        assertEquals(20.0, GeoMath.angleDifference(350.0, 10.0), 0.0001)
        assertEquals(20.0, GeoMath.angleDifference(10.0, 350.0), 0.0001)
    }

    @Test
    fun angleDifference_basicCases() {
        assertEquals(0.0, GeoMath.angleDifference(10.0, 10.0), 0.0001)
        assertEquals(0.0, GeoMath.angleDifference(0.0, 360.0), 0.0001)
        assertEquals(180.0, GeoMath.angleDifference(0.0, 180.0), 0.0001)
        assertEquals(180.0, GeoMath.angleDifference(90.0, 270.0), 0.0001)
    }
}
