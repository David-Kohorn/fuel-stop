/**
 * David Kohorn
 */
package wpics.fuelstop.model.station

import com.squareup.moshi.Json
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * NLR Alternative Fuel Stations API.
 * https://developer.nlr.gov/docs/transportation/alt-fuel-stations-v1/nearest/
 *
 * The api_key query parameter is added for every request in [NlrRetrofitProvider].
 */
interface NlrStationApi {
    @GET("api/alt-fuel-stations/v1/nearest.json")
    suspend fun nearest(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        /** Miles. */
        @Query("radius") radiusMiles: Double,
        /** ELEC, E85, ... (comma separated for several). */
        @Query("fuel_type") fuelType: String,
        /** E = available (not planned or temporarily unavailable). */
        @Query("status") status: String = "E",
        @Query("access") access: String = "public",
        @Query("limit") limit: Int = 50
    ): NlrStationResponse
}

/**
 * The parts of the NLR Alternative Fuel Stations "nearest" response we use so far.
 * Moshi ignores every field not listed here; add fields as we start using them.
 */
data class NlrStationResponse(
    @Json(name = "total_results") val totalResults: Int? = null,
    @Json(name = "fuel_stations") val fuelStations: List<NlrStation> = emptyList()
)

data class NlrStation(
    val id: Long,
    @Json(name = "station_name") val stationName: String? = null,
    @Json(name = "street_address") val streetAddress: String? = null,
    val city: String? = null,
    val state: String? = null,
    val zip: String? = null,
    @Json(name = "station_phone") val stationPhone: String? = null,
    @Json(name = "access_days_time") val accessDaysTime: String? = null,
    @Json(name = "ev_pricing") val evPricing: String? = null,
    @Json(name = "fuel_type_code") val fuelTypeCode: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** Miles from the search point. */
    val distance: Double? = null
)
