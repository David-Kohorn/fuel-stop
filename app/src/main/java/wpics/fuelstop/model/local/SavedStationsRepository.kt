/**
 * David Kohorn
 */
package wpics.fuelstop.model.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import wpics.fuelstop.model.station.Station

class SavedStationsRepository(private val dao: SavedStationDao) {
    val stations: Flow<List<Station>> =
        dao.observeAll().map { list -> list.map { it.toStation() } }

    suspend fun save(station: Station) = dao.insert(station.toEntity())

    suspend fun remove(id: String) = dao.deleteById(id)
}
