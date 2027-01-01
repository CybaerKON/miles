package com.tripbook.app.data.db

import android.content.Context
import androidx.room.*
import com.tripbook.app.data.model.Coord
import com.tripbook.app.data.model.EntryKind
import com.tripbook.app.data.model.Item
import com.tripbook.app.data.model.NoteBlock
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.builtins.ListSerializer

/** Room 存储层。R6：旅程以 tripId 分区，删除 trip 级联清空其条目。 */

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
    val cost: Double,
    val transportMode: String?,
    val noteJson: String,          // noteBlocks JSON
    val updatedAt: String
)

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY dateStart DESC")
    fun observeTrips(): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips WHERE id = :id")
    fun observeTrip(id: String): Flow<TripEntity?>

    @Query("SELECT * FROM items WHERE tripId = :tripId ORDER BY date, timeStart")
    fun observeItems(tripId: String): Flow<List<ItemEntity>>

    @Query("SELECT * FROM trips WHERE id = :id")
    suspend fun getTripRow(id: String): TripEntity?

    @Query("SELECT * FROM items WHERE tripId = :tripId ORDER BY date, timeStart")
    suspend fun getItems(tripId: String): List<ItemEntity>

    @Query("SELECT * FROM items ORDER BY date, timeStart")
    suspend fun allItems(): List<ItemEntity>

    @Query("SELECT * FROM items ORDER BY date, timeStart")
    fun observeAllItems(): Flow<List<ItemEntity>>

    @Upsert suspend fun upsertTrip(trip: TripEntity)
    @Upsert suspend fun upsertItems(items: List<ItemEntity>)

    @Query("DELETE FROM trips WHERE id = :tripId")
    suspend fun deleteTrip(tripId: String)

    @Query("DELETE FROM items WHERE tripId = :tripId")
    suspend fun deleteItemsOfTrip(tripId: String)
}

@Database(entities = [TripEntity::class, ItemEntity::class], version = 2, exportSchema = false)
abstract class TripDb : RoomDatabase() {
    abstract fun dao(): TripDao

    companion object {
        @Volatile private var inst: TripDb? = null

        /** v1→v2：cost 由整数元改实数元（保留两位小数），数据原样迁移不丢 */
        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `items_new` (`id` TEXT NOT NULL, `tripId` TEXT NOT NULL, " +
                        "`date` TEXT NOT NULL, `timeStart` TEXT NOT NULL, `timeEnd` TEXT, `kind` TEXT NOT NULL, " +
                        "`place` TEXT NOT NULL, `lat` REAL, `lng` REAL, `coordSource` TEXT, `cost` REAL NOT NULL, " +
                        "`transportMode` TEXT, `noteJson` TEXT NOT NULL, `updatedAt` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`), FOREIGN KEY(`tripId`) REFERENCES `trips`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "INSERT INTO `items_new` (`id`,`tripId`,`date`,`timeStart`,`timeEnd`,`kind`,`place`,`lat`,`lng`," +
                        "`coordSource`,`cost`,`transportMode`,`noteJson`,`updatedAt`) SELECT `id`,`tripId`,`date`," +
                        "`timeStart`,`timeEnd`,`kind`,`place`,`lat`,`lng`,`coordSource`, CAST(`cost` AS REAL), " +
                        "`transportMode`,`noteJson`,`updatedAt` FROM `items`"
                )
                db.execSQL("DROP TABLE `items`")
                db.execSQL("ALTER TABLE `items_new` RENAME TO `items`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_items_tripId` ON `items` (`tripId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_items_date` ON `items` (`date`)")
            }
        }

        fun get(ctx: Context): TripDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx, TripDb::class.java, "tripbook.db")
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration()
                .build().also { inst = it }
        }
    }
}

fun Item.toEntity(tripId: String, date: String): ItemEntity = ItemEntity(
    id = id, tripId = tripId, date = date, timeStart = timeStart, timeEnd = timeEnd,
    kind = kind, place = place, lat = coord?.lat, lng = coord?.lng,
    coordSource = coord?.source, cost = cost, transportMode = transportMode,
    noteJson = com.tripbook.app.data.model.AppJson.encodeToString(
        ListSerializer(NoteBlock.serializer()), noteBlocks),
    updatedAt = updatedAt
)

fun ItemEntity.toItem(): Item = Item(
    id = id, kind = kind, timeStart = timeStart, timeEnd = timeEnd, place = place,
    coord = if (lat != null && lng != null) Coord(lat, lng, coordSource ?: "amap") else null,
    cost = cost, transportMode = transportMode,
    noteBlocks = runCatching {
        com.tripbook.app.data.model.AppJson.decodeFromString(
            ListSerializer(NoteBlock.serializer()), noteJson)
    }.getOrDefault(emptyList()),
    updatedAt = updatedAt
)
