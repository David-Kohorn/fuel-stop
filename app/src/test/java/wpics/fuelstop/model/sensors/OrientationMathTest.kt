package wpics.fuelstop.model.sensors

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Rotation matrices are row-major with world axes (east, north, up); each column is a phone
 * axis (x = right edge, y = top edge, z = out of the screen) written in world coordinates.
 */
class OrientationMathTest {

    @Test
    fun flat_topPointingNorth() {
        val matrix = floatArrayOf(
            1f, 0f, 0f,
            0f, 1f, 0f,
            0f, 0f, 1f
        )
        assertEquals(0f, OrientationMath.headingDegrees(matrix), 0.01f)
    }

    @Test
    fun flat_topPointingEast() {
        val matrix = floatArrayOf(
            0f, 1f, 0f,
            -1f, 0f, 0f,
            0f, 0f, 1f
        )
        assertEquals(90f, OrientationMath.headingDegrees(matrix), 0.01f)
    }

    @Test
    fun flat_screenDown_topPointingSouth() {
        val matrix = floatArrayOf(
            1f, 0f, 0f,
            0f, -1f, 0f,
            0f, 0f, -1f
        )
        assertEquals(180f, OrientationMath.headingDegrees(matrix), 0.01f)
    }

    @Test
    fun upright_backPointingNorth() {
        // Top edge up, screen facing the driver (south), so the back faces north.
        val matrix = floatArrayOf(
            1f, 0f, 0f,
            0f, 0f, -1f,
            0f, 1f, 0f
        )
        assertEquals(0f, OrientationMath.headingDegrees(matrix), 0.01f)
    }

    @Test
    fun upright_backPointingEast() {
        val matrix = floatArrayOf(
            0f, 0f, -1f,
            -1f, 0f, 0f,
            0f, 1f, 0f
        )
        assertEquals(90f, OrientationMath.headingDegrees(matrix), 0.01f)
    }

    @Test
    fun normalize_wrapsIntoZeroTo360() {
        assertEquals(350f, OrientationMath.normalizeDegrees(-10f), 0.001f)
        assertEquals(10f, OrientationMath.normalizeDegrees(370f), 0.001f)
        assertEquals(0f, OrientationMath.normalizeDegrees(360f), 0.001f)
        assertEquals(0f, OrientationMath.normalizeDegrees(-360f), 0.001f)
        assertEquals(45f, OrientationMath.normalizeDegrees(45f), 0.001f)
    }
}
