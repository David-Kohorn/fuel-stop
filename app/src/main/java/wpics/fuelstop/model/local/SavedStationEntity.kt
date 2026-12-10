/**
 * David Kohorn
 */
package wpics.fuelstop.model.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import wpics.fuelstop.model.station.Station

@Entity(tableName = "saved_stations")
data class SavedStationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val isEv: Boolean,
    val latitude: Double?,
    val longitude: Double?,
    val savedAt: Long = System.currentTimeMillis()
)

fun Station.toEntity() = SavedStationEntity(
    id = id, name = name, address = address, isEv = isEv,
    latitude = latitude, longitude = longitude
)

fun SavedStationEntity.toStation() = Station(
    id = id, name = name, address = address, isEv = isEv,
    latitude = latitude, longitude = longitude
)
