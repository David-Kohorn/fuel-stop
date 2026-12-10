package wpics.fuelstop.model.sensors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnDetectorTest {

    private val radToDeg = 57.29578f

    // ---- projecting the gyroscope onto "up" ----

    @Test
    fun rate_flatPhone_leftTurnIsNegative() {
        // Counter-clockwise about the vertical axis seen from above is a left turn.
        val rate = TurnDetector.turnRateDegPerSec(floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, 0f, 9.8f))
        assertEquals(-radToDeg, rate, 0.01f)
    }

    @Test
    fun rate_flatPhone_rightTurnIsPositive() {
        val rate = TurnDetector.turnRateDegPerSec(floatArrayOf(0f, 0f, -0.5f), floatArrayOf(0f, 0f, 9.8f))
        assertEquals(0.5f * radToDeg, rate, 0.01f)
    }

    @Test
    fun rate_uprightPhone_usesTheAxisThatPointsUp() {
        // Mounted upright: the phone's y axis points at the sky.
        val rate = TurnDetector.turnRateDegPerSec(floatArrayOf(0f, -0.5f, 0f), floatArrayOf(0f, 9.8f, 0f))
        assertEquals(0.5f * radToDeg, rate, 0.01f)
    }

    @Test
    fun rate_rotationAboutAHorizontalAxis_isIgnored() {
        // Tipping the phone forward or back is not a turn.
        val rate = TurnDetector.turnRateDegPerSec(floatArrayOf(2f, 0f, 0f), floatArrayOf(0f, 0f, 9.8f))
        assertEquals(0f, rate, 0.001f)
    }

    @Test
    fun rate_withNoGravityReading_isZero() {
        val rate = TurnDetector.turnRateDegPerSec(floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f, 0f))
        assertEquals(0f, rate, 0.001f)
    }

    // ---- turn detection over time ----

    /** Feeds [count] samples, 50 ms apart, and returns the last result. */
    private fun feed(detector: TurnDetector, rate: Float, count: Int, startMillis: Long): TurnFix {
        var last = detector.update(rate, startMillis)
        for (i in 1 until count) last = detector.update(rate, startMillis + i * 50L)
        return last
    }

    @Test
    fun noRotation_isNotTurning() {
        val result = feed(TurnDetector(), 0f, 40, 0L)
        assertFalse(result.isTurning)
    }

    @Test
    fun gentleCurve_isNotATurn() {
        // A highway bend is only a few degrees per second.
        val result = feed(TurnDetector(), 3f, 200, 0L)
        assertFalse(result.isTurning)
    }

    @Test
    fun sustainedRightTurn_isDetected() {
        val result = feed(TurnDetector(), 30f, 20, 0L)
        assertTrue(result.isTurning)
        assertTrue(result.turnRateDegreesPerSecond > 25f)
    }

    @Test
    fun sustainedLeftTurn_isDetectedWithNegativeRate() {
        val result = feed(TurnDetector(), -30f, 20, 0L)
        assertTrue(result.isTurning)
        assertTrue(result.turnRateDegreesPerSecond < -25f)
    }

    @Test
    fun turnDoesNotStartImmediately() {
        // Needs to stay above the threshold for 250 ms first.
        val detector = TurnDetector()
        assertFalse(detector.update(30f, 0L).isTurning)
        assertFalse(detector.update(30f, 50L).isTurning)
    }

    @Test
    fun briefJolt_isIgnored() {
        val detector = TurnDetector()
        assertFalse(detector.update(40f, 0L).isTurning)
        for (i in 1..15) {
            assertFalse(detector.update(0f, i * 50L).isTurning)
        }
    }

    @Test
    fun turnEndsOnlyAfterRateStaysLow() {
        val detector = TurnDetector()
        feed(detector, 30f, 20, 0L)

        // Just 5 quiet samples (250 ms): still counted as the same turn.
        var result = feed(detector, 0f, 5, 1_000L)
        assertTrue(result.isTurning)

        // After 1.5 seconds of nothing it is over.
        result = feed(detector, 0f, 30, 1_250L)
        assertFalse(result.isTurning)
    }
}
