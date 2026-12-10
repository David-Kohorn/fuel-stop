/**
 * David Kohorn
 */
package wpics.fuelstop.model.sensors

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import wpics.fuelstop.model.location.Coordinate
import wpics.fuelstop.model.location.GeoMath

/**
 * Reads the compass heading from Android's fused rotation vector sensor.
 */
class SensorOrientationRepository(
    context: Context
) : OrientationRepository {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val rotationSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    // Written from the location callbacks, read from the sensor callbacks.
    @Volatile private var declinationDegrees: Float? = null
    @Volatile private var declinationReference: Coordinate? = null

    override fun updateReferenceLocation(coordinate: Coordinate) {
        val previous = declinationReference
        // Declination changes slowly, so only recompute after moving a long way.
        if (previous != null && declinationDegrees != null &&
            GeoMath.distanceMeters(previous, coordinate) < DECLINATION_REFRESH_METERS
        ) return

        val field = GeomagneticField(
            coordinate.latitude.toFloat(),
            coordinate.longitude.toFloat(),
            0f,
            System.currentTimeMillis()
        )
        declinationDegrees = field.declination // degrees east of true north
        declinationReference = coordinate
    }

    override fun orientationUpdates(): Flow<OrientationFix> = callbackFlow {
        val sensor = rotationSensor
        if (sensor == null) {
            close() // no compass on this device; the caller falls back to GPS bearing
            return@callbackFlow
        }

        val rotationMatrix = FloatArray(9)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                val magnetic = OrientationMath.headingDegrees(rotationMatrix)
                val declination = declinationDegrees
                trySend(
                    OrientationFix(
                        magneticAzimuthDegrees = magnetic,
                        trueAzimuthDegrees = declination?.let {
                            OrientationMath.normalizeDegrees(magnetic + it)
                        },
                        isReliable = event.accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }

        val registered = sensorManager.registerListener(
            listener,
            sensor,
            SensorManager.SENSOR_DELAY_UI
        )
        if (!registered) {
            close(IllegalStateException("Couldn't start the rotation sensor."))
            return@callbackFlow
        }

        awaitClose { sensorManager.unregisterListener(listener) }
    }.conflate() // slow collectors only ever see the latest heading

    private companion object {
        const val DECLINATION_REFRESH_METERS = 20_000.0
    }
}
