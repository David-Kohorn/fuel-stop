/**
 * David Kohorn
 */
package wpics.fuelstop.model.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/**
 * Measures turning with the gyroscope, using the gravity direction (gravity sensor, or the
 * accelerometer when the phone has none) to work out which way is "up"
 */
class SensorTurnRepository(
    context: Context
) : TurnRepository {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val gyroscope: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    // TYPE_GRAVITY already filters out braking and acceleration; the raw accelerometer doesn't.
    private val gravitySensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    override fun turnUpdates(): Flow<TurnFix> = callbackFlow {
        val gyro = gyroscope
        val gravity = gravitySensor
        if (gyro == null || gravity == null) {
            close() // the caller falls back to compass and GPS only
            return@callbackFlow
        }

        val detector = TurnDetector()
        val up = FloatArray(3)
        var hasUp = false

        val gravityListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val v = event.values
                if (!hasUp) {
                    up[0] = v[0]; up[1] = v[1]; up[2] = v[2]
                    hasUp = true
                } else {
                    // Low-pass filter so bumps and braking barely move the "up" direction.
                    for (i in 0..2) up[i] += GRAVITY_SMOOTHING * (v[i] - up[i])
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }

        val gyroListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (!hasUp) return
                val rate = TurnDetector.turnRateDegPerSec(event.values, up)
                // event.timestamp is in nanoseconds.
                trySend(detector.update(rate, event.timestamp / 1_000_000L))
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }

        val gravityOk = sensorManager.registerListener(
            gravityListener, gravity, SensorManager.SENSOR_DELAY_UI
        )
        val gyroOk = sensorManager.registerListener(
            gyroListener, gyro, SensorManager.SENSOR_DELAY_UI
        )
        if (!gravityOk || !gyroOk) {
            sensorManager.unregisterListener(gravityListener)
            sensorManager.unregisterListener(gyroListener)
            close(IllegalStateException("Couldn't start the turn sensors."))
            return@callbackFlow
        }

        awaitClose {
            sensorManager.unregisterListener(gravityListener)
            sensorManager.unregisterListener(gyroListener)
        }
    }.conflate()

    private companion object {
        const val GRAVITY_SMOOTHING = 0.1f
    }
}
