package wpics.fuelstop.model.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePredictorTest {

    private val user = Coordinate(42.2626, -71.8023)

    // 2.5 miles ahead, 2 mile radius (the defaults).
    private val zone = ZoneSettings.fromMiles(2.5f, 2f)

    private fun pointAt(bearing: Double, meters: Double) =
        GeoMath.destination(user, bearing, meters)

    // ---- search area ----

    @Test
    fun searchArea_withoutHeading_isCircleAroundUser() {
        val area = RoutePredictor.searchArea(user, null, zone)
        assertEquals(user, area.center)
        assertEquals(zone.radiusMeters, area.radiusMeters, 0.001)
    }

    @Test
    fun searchArea_withHeading_isCenteredLookAheadInFront() {
        val area = RoutePredictor.searchArea(user, 90f, zone)
        assertEquals(zone.lookAheadMeters, GeoMath.distanceMeters(user, area.center), 1.0)
        assertEquals(90.0, GeoMath.bearingDegrees(user, area.center), 0.1)
        assertEquals(zone.radiusMeters, area.radiusMeters, 0.001)
    }

    @Test
    fun searchArea_radiusDoesNotChangeWithLookAhead() {
        val near = ZoneSettings.fromMiles(0.5f, 2f)
        val far = ZoneSettings.fromMiles(10f, 2f)
        assertEquals(
            RoutePredictor.searchArea(user, 0f, near).radiusMeters,
            RoutePredictor.searchArea(user, 0f, far).radiusMeters,
            0.001
        )
    }

    // ---- projected path ----

    @Test
    fun projectedPath_withoutHeading_isEmpty() {
        assertTrue(RoutePredictor.projectedPath(user, null, zone).isEmpty())
    }

    @Test
    fun projectedPath_runsToFarEdgeOfZone() {
        val path = RoutePredictor.projectedPath(user, 0f, zone)
        assertEquals(2, path.size)
        assertEquals(user, path.first())
        assertEquals(
            zone.lookAheadMeters + zone.radiusMeters,
            GeoMath.distanceMeters(user, path.last()),
            1.0
        )
    }

    // ---- cone ----

    @Test
    fun cone_isWideForShortLookAhead() {
        // The zone circle surrounds the user, so the cone is at its widest.
        assertEquals(75.0, RoutePredictor.coneHalfAngleDegrees(ZoneSettings.fromMiles(0.5f, 2f)), 0.01)
    }

    @Test
    fun cone_forDefaults() {
        // asin(2 / 2.5) = 53.1 degrees, plus 15 degrees of slack.
        assertEquals(68.1, RoutePredictor.coneHalfAngleDegrees(zone), 0.1)
    }

    @Test
    fun cone_isNarrowerForLongerLookAhead() {
        val mid = RoutePredictor.coneHalfAngleDegrees(ZoneSettings.fromMiles(5f, 2f))
        val far = RoutePredictor.coneHalfAngleDegrees(ZoneSettings.fromMiles(10f, 2f))
        assertEquals(38.6, mid, 0.1)
        assertEquals(30.0, far, 0.01) // never narrower than 30 degrees
    }

    @Test
    fun cone_neverIncludesWhatIsBesideOrBehind() {
        var lookAhead = 0.5f
        while (lookAhead <= 10f) {
            var radius = 1f
            while (radius <= 5f) {
                val angle = RoutePredictor.coneHalfAngleDegrees(ZoneSettings.fromMiles(lookAhead, radius))
                assertTrue("look-ahead $lookAhead, radius $radius gave $angle", angle in 30.0..75.0)
                radius += 0.5f
            }
            lookAhead += 0.5f
        }
    }

    // ---- isAhead ----

    @Test
    fun isAhead_withoutHeading_acceptsEverything() {
        assertTrue(RoutePredictor.isAhead(user, null, pointAt(180.0, 5_000.0), zone))
    }

    @Test
    fun isAhead_straightAhead_isTrue() {
        assertTrue(RoutePredictor.isAhead(user, 0f, pointAt(0.0, 3_000.0), zone))
    }

    @Test
    fun isAhead_insideCone_isTrue() {
        assertTrue(RoutePredictor.isAhead(user, 0f, pointAt(45.0, 2_000.0), zone))
    }

    @Test
    fun isAhead_besideTheRoad_isFalse() {
        // 90 degrees off the heading is outside even the widest cone (75).
        assertFalse(RoutePredictor.isAhead(user, 0f, pointAt(90.0, 1_000.0), zone))
    }

    @Test
    fun isAhead_behind_isFalse() {
        assertFalse(RoutePredictor.isAhead(user, 0f, pointAt(180.0, 1_000.0), zone))
    }

    @Test
    fun isAhead_justBehind_isFalseEvenWithWidestCone() {
        val widest = ZoneSettings.fromMiles(0.5f, 5f)
        assertFalse(RoutePredictor.isAhead(user, 0f, pointAt(135.0, 500.0), widest))
    }

    @Test
    fun isAhead_veryCloseStation_isAlwaysKept() {
        assertTrue(RoutePredictor.isAhead(user, 0f, pointAt(180.0, 50.0), zone))
    }

    @Test
    fun isAhead_stationJustPastNearbyLimitBehind_isFalse() {
        assertFalse(RoutePredictor.isAhead(user, 0f, pointAt(180.0, 150.0), zone))
    }

    @Test
    fun isAhead_worksAcrossNorth() {
        // Heading 350, station at bearing 20: only 30 degrees apart across north.
        assertTrue(RoutePredictor.isAhead(user, 350f, pointAt(20.0, 2_000.0), zone))
    }

    // ---- re-search thresholds ----

    @Test
    fun minMove_scalesWithRadius() {
        val small = RoutePredictor.minMoveBeforeSearchMeters(ZoneSettings.fromMiles(2.5f, 2f))
        val large = RoutePredictor.minMoveBeforeSearchMeters(ZoneSettings.fromMiles(2.5f, 5f))
        assertEquals(0.15 * 2 * 1609.344, small, 0.5)
        assertTrue(large > small)
    }

    @Test
    fun minMove_hasAFloor() {
        assertEquals(200.0, RoutePredictor.minMoveBeforeSearchMeters(ZoneSettings(1_000.0, 500.0)), 0.001)
    }

    @Test
    fun minTurn_isClampedBetween10And30Degrees() {
        assertEquals(30.0, RoutePredictor.minTurnBeforeSearchDegrees(ZoneSettings.fromMiles(0.5f, 2f)), 0.001)
        assertEquals(23.6, RoutePredictor.minTurnBeforeSearchDegrees(zone), 0.1)
        assertEquals(10.0, RoutePredictor.minTurnBeforeSearchDegrees(ZoneSettings.fromMiles(10f, 2f)), 0.001)
    }
}
