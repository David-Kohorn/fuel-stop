/**
 * David Kohorn
 */
package wpics.fuelstop.model.station

data class Station(
    val id: String,
    val name: String,
    val address: String,
    val isEv: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val phone: String? = null,
    /** Free text such as "24 hours daily" or "Mon-Fri 8am-5pm". See [OpeningHours]. */
    val hours: String? = null,
    /** Free-text pricing. The NLR data only has this for EV chargers. */
    val pricing: String? = null
)
