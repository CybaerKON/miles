package com.tripbook.app.data.db

import android.content.Context
import androidx.room.*
import com.tripbook.app.data.model.Coord
import com.tripbook.app.data.model.EntryKind
import com.tripbook.app.data.model.Item
import kotlinx.coroutines.flow.Flow

/** Room 存储层。R6：旅程以 tripId 分区，删除 trip 即级联清空其条目。 */

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey val id: String,
    val title: String,
    val dateStart: String,
    val dateEnd: String?,
    val createdAt: String,
    val updatedAt: String
)

@Entity(
    tableName = "items",
    foreignKeys = [ForeignKey(
        entity = TripEntity::class, parentColumns = ["id"], childColumns = ["tripId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("tripId"), Index("date")]
)
data class ItemEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val date: String,              // "yyyy-MM-dd"
    val timeStart: String,
    val timeEnd: String?,
    val kind: EntryKind,
    val place: String,
    val lat: Double?,
    val lng: Double?,
    val coordSource: String?,
    val cost: Long,
    val transportMode: String?,
    val noteJson: String,          // noteBlocks 序列化
    val updatedAt: String
)

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY dateStart DESC")
    fun observeTrips(): Flow<List<TripEntity>>

    @Query("SELECT * FROM items WHERE tripId = :tripId ORDER BY date, timeStart")
    fun observeItems(tripId: String): Flow<List<ItemEntity>>

    /** 热力图聚合查询：时间范围内的条目（跨全部旅程） */
    @Query("SELECT * FROM items WHERE date BETWEEN :from AND :to ORDER BY date, timeStart")
    suspend fun itemsInRange(from: String, to: String): List<ItemEntity>

    @Query("SELECT COUNT(*) FROM items WHERE tripId = :tripId")
    suspend fun countItems(tripId: String): Int

    @Upsert suspend fun upsertTrip(trip: TripEntity)
    @Upsert suspend fun upsertItems(items: List<ItemEntity>)

    @Query("DELETE FROM trips WHERE id = :tripId")
    suspend fun deleteTrip(tripId: String)

    @Query("DELETE FROM items WHERE id IN (:ids)")
    suspend fun deleteItems(ids: List<String>)
}

@Database(entities = [TripEntity::class, ItemEntity::class], version = 1, exportSchema = false)
abstract class TripDb : RoomDatabase() {
    abstract fun dao(): TripDao

    companion object {
        @Volatile private var inst: TripDb? = null
        fun get(ctx: Context): TripDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx, TripDb::class.java, "tripbook.db")
                .fallbackToDestructiveMigration().build().also { inst = it }
        }
    }
}

fun Item.toEntity(tripId: String, date: String): ItemEntity = ItemEntity(
    id = id, tripId = tripId, date = date, timeStart = timeStart, timeEnd = timeEnd,
    kind = kind, place = place, lat = coord?.lat, lng = coord?.lng,
    coordSource = coord?.source, cost = cost, transportMode = transportMode,
    noteJson = "", updatedAt = updatedAt
)

val ItemEntity.asCoord: Coord? get() =
    if (lat != null && lng != null) Coord(lat, lng, coordSource ?: "amap") else null
