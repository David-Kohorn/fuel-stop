package wpics.fuelstop.model.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import wpics.fuelstop.model.sensors.OrientationFix
import wpics.fuelstop.model.sensors.TurnFix

class HeadingEstimatorTest {

    private var now = 0L
    private val estimator = HeadingEstimator(clock = { now })

    private fun fix(bearing: Float?, speed: Float?) =
        LocationFix(Coordinate(42.0, -71.0), bearing, speed)

    private fun compass(trueAzimuth: Float, reliable: Boolean = true) =
        OrientationFix(trueAzimuth, trueAzimuth, reliable)

    private fun turn(turning: Boolean) = TurnFix(if (turning) 30f else 0f, turning, 0L)

    @Test
    fun noData_givesNoHeading() {
        assertNull(estimator.estimate())
    }

    @Test
    fun movingWithGps_usesGpsBearing() {
        estimator.onLocation(fix(90f, 10f))
        val result = estimator.estimate()!!
        assertEquals(90f, result.degrees, 0.01f)
        assertEquals(HeadingSource.GPS, result.source)
    }

    @Test
    fun slowGpsWithoutCompass_givesNoHeading() {
        estimator.onLocation(fix(90f, 0.5f))
        assertNull(estimator.estimate())
    }

    @Test
    fun gpsWithoutBearing_givesNoHeading() {
        estimator.onLocation(fix(null, 10f))
        assertNull(estimator.estimate())
    }

    @Test
    fun stopped_usesCompass() {
        estimator.onOrientation(compass(200f))
        val result = estimator.estimate()!!
        assertEquals(200f, result.degrees, 0.01f)
        assertEquals(HeadingSource.COMPASS, result.source)
    }

    @Test
    fun unreliableCompass_isIgnored() {
        estimator.onOrientation(compass(200f, reliable = false))
        assertNull(estimator.estimate())
    }

    @Test
    fun compassWithoutTrueNorth_isIgnored() {
        estimator.onOrientation(OrientationFix(200f, null, true))
        assertNull(estimator.estimate())
    }

    @Test
    fun movingWithBothSensors_isFused() {
        estimator.onOrientation(compass(100f))
        estimator.onLocation(fix(100f, 10f))
        val result = estimator.estimate()!!
        assertEquals(100f, result.degrees, 0.5f)
        assertEquals(HeadingSource.FUSED, result.source)
    }

    @Test
    fun learnsCompassOffset_andUsesItWhenStopped() {
        // The compass reads 80 while the GPS says 90: the compass is 10 degrees off.
        estimator.onOrientation(compass(80f))
        estimator.onLocation(fix(90f, 10f))
        assertEquals(10f, estimator.compassOffsetDegrees!!, 0.01f)

        // Later the car stops: GPS goes stale, the compass keeps reading 80.
        now += 7_000L
        estimator.onOrientation(compass(80f))
        val result = estimator.estimate()!!
        assertEquals(90f, result.degrees, 0.01f)
        assertEquals(HeadingSource.COMPASS, result.source)
    }

    @Test
    fun doesNotLearnOffsetWhileTurning() {
        estimator.onOrientation(compass(80f))
        estimator.onTurn(turn(true))
        estimator.onLocation(fix(90f, 10f))
        assertNull(estimator.compassOffsetDegrees)
    }

    @Test
    fun doesNotLearnOffsetAtLowSpeed() {
        estimator.onOrientation(compass(80f))
        estimator.onLocation(fix(90f, 3f))
        assertNull(estimator.compassOffsetDegrees)
    }

    @Test
    fun duringATurn_followsCompassMoreThanGps() {
        // Heading 90 on both sensors, then a turn: the compass swings to 150 right away
        // while the GPS bearing is still 90.
        estimator.onOrientation(compass(90f))
        estimator.onLocation(fix(90f, 10f))
        estimator.estimate()

        now += 1_000L
        estimator.onTurn(turn(true))
        estimator.onOrientation(compass(150f))
        val result = estimator.estimate()!!
        assertTrue("was ${result.degrees}", result.degrees > 125f)
    }

    @Test
    fun notTurning_staysCloseToGps() {
        // The same disagreement without a turn: the GPS bearing wins.
        estimator.onOrientation(compass(90f))
        estimator.onLocation(fix(90f, 10f))
        estimator.estimate()

        now += 1_000L
        estimator.onOrientation(compass(150f))
        val result = estimator.estimate()!!
        assertTrue("was ${result.degrees}", result.degrees < 105f)
    }

    @Test
    fun withNoFreshData_holdsLastHeadingThenGivesUp() {
        estimator.onLocation(fix(90f, 10f))
        assertEquals(90f, estimator.estimate()!!.degrees, 0.01f)

        now += 10_000L // GPS has gone stale
        val held = estimator.estimate()!!
        assertEquals(90f, held.degrees, 0.01f)
        assertEquals(HeadingSource.HELD, held.source)

        now += 120_000L
        assertNull(estimator.estimate())
    }

    @Test
    fun smoothing_takesTheShortWayAroundNorth() {
        estimator.onLocation(fix(350f, 10f))
        assertEquals(350f, estimator.estimate()!!.degrees, 0.01f)

        now += 1_000L
        estimator.onLocation(fix(10f, 10f))
        val result = estimator.estimate()!!
        // It should have moved up through 0, not back down through 180.
        assertTrue("was ${result.degrees}", GeoMath.angleDifference(result.degrees.toDouble(), 0.0) < 10.0)
    }

    @Test
    fun reset_forgetsEverything() {
        estimator.onOrientation(compass(80f))
        estimator.onLocation(fix(90f, 10f))
        assertNotNull(estimator.estimate())

        estimator.reset()
        assertNull(estimator.estimate())
        assertNull(estimator.compassOffsetDegrees)
    }
}
