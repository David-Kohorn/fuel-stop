/**
 * David Kohorn
 */
package wpics.fuelstop.model.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Retrieves locations through Google Play Services (Fused Location Provider).
 */
class PlayServicesLocationRepository(
    context: Context
) : LocationRepository {

    private val fusedLocationClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext)

    // Callers check the permission before using this class.
    @SuppressLint("MissingPermission")
    override suspend fun getCurrentLocation(): Coordinate? {
        return try {
            val cancellationTokenSource = CancellationTokenSource()
            try {
                val location = fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    cancellationTokenSource.token
                ).await()

                location?.let { Coordinate(it.latitude, it.longitude) }
            } finally {
                // Stop the Play Services request if the coroutine is cancelled.
                cancellationTokenSource.cancel()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    override fun locationUpdates(): Flow<LocationFix> = callbackFlow {
        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            UPDATE_INTERVAL_MS
        )
            .setMinUpdateIntervalMillis(MIN_UPDATE_INTERVAL_MS)
            .setMinUpdateDistanceMeters(MIN_UPDATE_DISTANCE_METERS)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { trySend(it.toFix()) }
            }
        }

        try {
            fusedLocationClient
                .requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener { close(it) } // surfaces in the collector's catch {}
        } catch (e: SecurityException) {
            close(e)
        }

        awaitClose { fusedLocationClient.removeLocationUpdates(callback) }
    }

    private fun Location.toFix() = LocationFix(
        coordinate = Coordinate(latitude, longitude),
        bearingDegrees = if (hasBearing()) bearing else null,
        speedMetersPerSecond = if (hasSpeed()) speed else null,
        timestampMillis = time
    )

    private companion object {
        const val UPDATE_INTERVAL_MS = 3_000L
        const val MIN_UPDATE_INTERVAL_MS = 1_000L
        const val MIN_UPDATE_DISTANCE_METERS = 10f
    }
}
