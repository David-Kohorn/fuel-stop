/**
 * David Kohorn
 */
package wpics.fuelstop.model.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedStationDao {
    @Query("SELECT * FROM saved_stations ORDER BY name")
    fun observeAll(): Flow<List<SavedStationEntity>>

    // REPLACE doubles as "update" when a saved station is refreshed.
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(station: SavedStationEntity)

    @Query("DELETE FROM saved_stations WHERE id = :id")
    suspend fun deleteById(id: String)
}
