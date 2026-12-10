/**
 * David Kohorn
 */
package wpics.fuelstop.model.station

import wpics.fuelstop.model.location.Coordinate

interface StationRepository {
    /** Gas stations (or EV chargers when [evCharging] is true) inside the given circle. */
    suspend fun searchNearby(
        center: Coordinate,
        radiusMeters: Double,
        evCharging: Boolean
    ): Result<List<Station>>
}

/**
 * Picks the data source for the Gas/EV setting:
 *  - Gas: Google Places (regular gas stations; NLR doesn't list them)
 *  - EV:  NLR Alternative Fuel Stations API
 */
class FuelStationRepository(
    private val gas: StationRepository,
    private val ev: StationRepository
) : StationRepository {

    override suspend fun searchNearby(
        center: Coordinate,
        radiusMeters: Double,
        evCharging: Boolean
    ): Result<List<Station>> =
        if (evCharging) ev.searchNearby(center, radiusMeters, true)
        else gas.searchNearby(center, radiusMeters, false)
}
