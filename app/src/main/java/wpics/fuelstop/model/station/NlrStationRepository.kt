/**
 * David Kohorn
 */
package wpics.fuelstop.model.station

import kotlinx.coroutines.CancellationException
import wpics.fuelstop.BuildConfig
import wpics.fuelstop.model.local.toStation
import wpics.fuelstop.model.location.Coordinate

/**
 * Finds alternative-fuel stations with the NLR (formerly NREL) API.
 *
 * The app only uses this for EV mode (fuel type ELEC). It has no regular gasoline stations,
 * so Gas mode uses Google Places instead (see [FuelStationRepository]).
 */
class NlrStationRepository(
    private val api: NlrStationApi = NlrRetrofitProvider.api
) : StationRepository {

    override suspend fun searchNearby(
        center: Coordinate,
        radiusMeters: Double,
        evCharging: Boolean
    ): Result<List<Station>> {
        if (BuildConfig.STATIONS_API_KEY.isBlank()) {
            return Result.failure(
                IllegalStateException("STATIONS_API_KEY is missing from local.properties")
            )
        }

        return try {
            val response = api.nearest(
                latitude = center.latitude,
                longitude = center.longitude,
                radiusMiles = radiusMeters / METERS_PER_MILE,
                fuelType = if (evCharging) FUEL_ELECTRIC else FUELS_NON_ELECTRIC
            )
            Result.success(response.fuelStations.mapNotNull { it.toStation() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun NlrStation.toStation(): Station? {
        val lat = latitude ?: return null
        val lng = longitude ?: return null

        val stateZip = listOfNotNull(state, zip).joinToString(" ")
        val address = listOfNotNull(streetAddress, city, stateZip.ifBlank { null })
            .filter { it.isNotBlank() }
            .joinToString(", ")
            .ifBlank { "Not Available" }

        return Station(
            id = "nlr-$id", // prefix keeps ids unique across data sources
            name = stationName ?: "Not Available",
            address = address,
            isEv = fuelTypeCode == FUEL_ELECTRIC,
            latitude = lat,
            longitude = lng,
            phone = stationPhone.cleaned(),
            hours = accessDaysTime.cleaned(),
            pricing = evPricing.cleaned()
        )
    }

    private fun String?.cleaned(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    private companion object {
        const val METERS_PER_MILE = 1609.344
        const val FUEL_ELECTRIC = "ELEC"
        // Everything the API offers except ELEC, comma separated.
        const val FUELS_NON_ELECTRIC = "BD,CNG,E85,HY,LNG,LPG,RD"
    }
}
