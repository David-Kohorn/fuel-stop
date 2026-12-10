/**
 * David Kohorn
 */
package wpics.fuelstop.model.station

import android.content.Context
import android.content.pm.PackageManager
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.CircularBounds
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.android.libraries.places.api.net.SearchNearbyRequest
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import wpics.fuelstop.model.local.toStation
import wpics.fuelstop.model.location.Coordinate

/**
 * Finds stations with the Places SDK for Android (New) Nearby Search.
 *
 * It reuses the Maps key from the manifest (com.google.android.geo.API_KEY),
 * so "Places API (New)" must be enabled for that key in Google Cloud.
 */
class PlacesStationRepository(context: Context) : StationRepository {

    private val appContext = context.applicationContext

    private val placesClient: PlacesClient by lazy {
        if (!Places.isInitialized()) {
            Places.initializeWithNewPlacesApiEnabled(appContext, readApiKey())
        }
        Places.createClient(appContext)
    }

    override suspend fun searchNearby(
        center: Coordinate,
        radiusMeters: Double,
        evCharging: Boolean
    ): Result<List<Station>> {
        return try {
            // Phone and hours are billed at the Enterprise tier; FUEL_OPTIONS (prices) at the
            // most expensive one. Set REQUEST_FUEL_PRICES to false to drop prices and the extra cost.
            val fields = buildList<Place.Field> {
                add(Place.Field.ID)
                add(Place.Field.DISPLAY_NAME)
                add(Place.Field.FORMATTED_ADDRESS)
                add(Place.Field.LOCATION)
                add(Place.Field.NATIONAL_PHONE_NUMBER)
                add(Place.Field.OPENING_HOURS)
                if (REQUEST_FUEL_PRICES) add(Place.Field.FUEL_OPTIONS)
            }
            val circle = CircularBounds.newInstance(
                LatLng(center.latitude, center.longitude),
                radiusMeters.coerceIn(1.0, MAX_RADIUS_METERS)
            )
            val request = SearchNearbyRequest.builder(circle, fields)
                .setIncludedTypes(listOf(if (evCharging) TYPE_EV else TYPE_GAS))
                .setMaxResultCount(MAX_RESULTS)
                .setRankPreference(SearchNearbyRequest.RankPreference.DISTANCE)
                .build()

            val response = placesClient.searchNearby(request).await()
            Result.success(response.places.mapNotNull { it.toStation(evCharging) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun Place.toStation(isEv: Boolean): Station? {
        val placeId = id ?: return null
        val position = location ?: return null
        return Station(
            id = placeId,
            name = displayName ?: "Not Available",
            address = formattedAddress ?: "Not Available",
            isEv = isEv,
            latitude = position.latitude,
            longitude = position.longitude,
            phone = nationalPhoneNumber?.takeIf { it.isNotBlank() },
            hours = hoursText(),
            pricing = priceText()
        )
    }

    /** One line per day, e.g. "Monday: 6:00 AM – 10:00 PM". */
    private fun Place.hoursText(): String? =
        openingHours?.weekdayText
            ?.filter { it.isNotBlank() }
            ?.joinToString("\n")
            ?.takeIf { it.isNotEmpty() }

    /** One line per fuel type, e.g. "Regular: $3.459". Null when Google has no prices. */
    private fun Place.priceText(): String? =
        fuelOptions?.fuelPrices
            ?.map { fuelPrice ->
                val money = fuelPrice.price
                val amount = PriceFormat.money(money.currencyCode, money.units ?: 0L, money.nanos ?: 0)
                "${PriceFormat.fuelLabel(fuelPrice.type.name)}: $amount"
            }
            ?.joinToString("\n")
            ?.takeIf { it.isNotEmpty() }

    private fun readApiKey(): String {
        val info = appContext.packageManager.getApplicationInfo(
            appContext.packageName,
            PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
        )
        return info.metaData?.getString("com.google.android.geo.API_KEY")
            ?.takeIf { it.isNotBlank() }
            ?: error("No com.google.android.geo.API_KEY found in AndroidManifest.xml")
    }

    private companion object {
        const val TYPE_GAS = "gas_station"
        const val TYPE_EV = "electric_vehicle_charging_station"
        const val MAX_RESULTS = 20
        const val MAX_RADIUS_METERS = 50_000.0
        const val REQUEST_FUEL_PRICES = true
    }
}

/** Turns Google Places fuel prices into text for the Info screen. */
object PriceFormat {

    /** "$3.459", or "$3.50" when the third decimal isn't needed. */
    fun money(currencyCode: String?, units: Long, nanos: Int): String {
        val amount = units + nanos / 1_000_000_000.0
        val currency = runCatching { Currency.getInstance(currencyCode) }.getOrNull()
            ?: return "%.3f %s".format(Locale.US, amount, currencyCode.orEmpty()).trim()

        val format = NumberFormat.getCurrencyInstance(Locale.US)
        format.currency = currency
        format.minimumFractionDigits = 2
        format.maximumFractionDigits = 3
        return format.format(amount)
    }

    /** REGULAR_UNLEADED -> "Regular", SP95 -> "Sp95", DIESEL_PLUS -> "Diesel Plus". */
    fun fuelLabel(typeName: String): String = when (typeName) {
        "REGULAR_UNLEADED" -> "Regular"
        "MIDGRADE" -> "Midgrade"
        "PREMIUM" -> "Premium"
        "DIESEL" -> "Diesel"
        else -> typeName.split('_')
            .filter { it.isNotEmpty() && it != "UNSPECIFIED" }
            .joinToString(" ") { word -> word.lowercase().replaceFirstChar { it.uppercase() } }
            .ifEmpty { "Fuel" }
    }
}
