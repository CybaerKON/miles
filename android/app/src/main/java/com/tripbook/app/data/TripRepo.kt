package com.tripbook.app.data

import android.content.Context
import android.net.Uri
import com.tripbook.app.data.db.ItemEntity
import com.tripbook.app.data.db.TripDb
import com.tripbook.app.data.db.TripEntity
import com.tripbook.app.data.db.toEntity
import com.tripbook.app.data.db.toItem
import com.tripbook.app.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** 旅程仓库：Room 存取 + .tripbook 导入导出 + 媒体文件（每趟旅程独立目录 R6）。 */
class TripRepo(private val ctx: Context) {
    private val dao = TripDb.get(ctx).dao()

    fun observeTrips(): Flow<List<TripEntity>> = dao.observeTrips()

    data class TripSummary(val entity: TripEntity, val dayCount: Int, val itemCount: Int, val totalCost: Long)

    fun observeSummaries(): Flow<List<TripSummary>> =
        combine(dao.observeTrips(), dao.observeAllItems()) { trips, items ->
            val by = items.groupBy { it.tripId }
            trips.map { t ->
                val its = by[t.id] ?: emptyList()
                TripSummary(t, its.map { it.date }.distinct().size, its.size, its.sumOf { it.cost })
            }
        }

    fun observeAllItems(): Flow<List<ItemEntity>> = dao.observeAllItems()

    fun observeTrip(id: String): Flow<Trip?> =
        combine(dao.observeTrip(id), dao.observeItems(id)) { t, items ->
            t?.let { buildTrip(it, items) }
        }

    suspend fun allItems(): List<ItemEntity> = dao.allItems()

    suspend fun createTrip(title: String, start: String, end: String?): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        val now = nowIso()
        dao.upsertTrip(TripEntity(id, title, start, end, now, now))
        return id
    }

    suspend fun deleteTrips(ids: List<String>) = withContext(Dispatchers.IO) {
        ids.forEach { id ->
            dao.deleteTrip(id)
            tripsDir(id).deleteRecursively()
        }
    }

    suspend fun saveTrip(trip: Trip) = withContext(Dispatchers.IO) {
        dao.upsertTrip(TripEntity(trip.id, trip.title, trip.dateStart, trip.dateEnd, trip.createdAt, trip.updatedAt))
        dao.deleteItemsOfTrip(trip.id)
        val rows = trip.days.flatMap { d -> d.items.map { it.toEntity(trip.id, d.date) } }
        if (rows.isNotEmpty()) dao.upsertItems(rows)
    }

    suspend fun getTrip(id: String): Trip? =
        dao.getTripRow(id)?.let { buildTrip(it, dao.getItems(id)) }

    /** 条目 upsert：自动归位日期 + 排序（R11），并刷新 updatedAt */
    suspend fun upsertItem(trip: Trip, date: String, item: Item) {
        val now = nowIso()
        val newItem = item.copy(updatedAt = now)
        val days = trip.days.filter { it.date != date }
            .map { d -> if (d.items.any { it.id == newItem.id }) d.copy(items = d.items.filter { it.id != newItem.id }) else d }
            .filter { it.items.isNotEmpty() }
        val target = trip.days.firstOrNull { it.date == date }?.copy() ?: Day(date, emptyList())
        val merged = (target.items.filter { it.id != newItem.id } + newItem).sortedBy { it.timeStart }
        saveTrip(trip.copy(days = (days + Day(date, merged)).sortedBy { it.date }, updatedAt = now))
    }

    suspend fun deleteItem(trip: Trip, itemId: String) {
        val days = trip.days.map { d -> d.copy(items = d.items.filter { it.id != itemId }) }
            .filter { it.items.isNotEmpty() }
        saveTrip(trip.copy(days = days, updatedAt = nowIso()))
    }

    // ── 媒体 ──
    fun tripsDir(id: String) = File(ctx.filesDir, "trips/$id")
    fun mediaDir(id: String) = File(tripsDir(id), "media")

    /** 把用户选的照片复制进该旅程独立 media 目录，返回文件名 */
    suspend fun copyPhoto(tripId: String, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val dir = mediaDir(tripId); dir.mkdirs()
            val name = UUID.randomUUID().toString().replace("-", "") + ".jpg"
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                File(dir, name).outputStream().use { out -> input.copyTo(out) }
            } ?: return@withContext null
            name
        } catch (e: Exception) { null }
    }

    // ── 导入导出（R5）──
    suspend fun exportTripText(trip: Trip): String = withContext(Dispatchers.IO) {
        AppJson.encodeToString(Trip.serializer(), trip)
    }

    /** 全部计划打包为 .tripbook（zip：manifest.json + trips/<id>.json） */
    suspend fun exportAllZip(): ByteArray = withContext(Dispatchers.IO) {
        val tripRows = dao.observeTrips().firstOrNull() ?: emptyList()
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            val manifest = StringBuilder()
            manifest.append("{\n  \"format_version\": 1,\n  \"trips\": [\n")
            tripRows.forEachIndexed { i, t ->
                val trip = buildTrip(t, dao.getItems(t.id)) ?: return@forEachIndexed
                val json = AppJson.encodeToString(Trip.serializer(), trip)
                zip.putNextEntry(ZipEntry("trips/${t.id}.json"))
                zip.write(json.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                manifest.append("""    {"id": "${t.id}", "title": "${t.title.replace("\"", "\\\"")}", "date_start": "${t.dateStart}", "date_end": "${t.dateEnd ?: ""}", "updated_at": "${t.updatedAt}"}${if (i < tripRows.size - 1) "," else ""}""" + "\n")
            }
            manifest.append("  ]\n}")
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        baos.toByteArray()
    }

    /** 导入 .json（单本）或 .tripbook（zip 整包）。返回导入的本数 */
    suspend fun importBytes(fileName: String, bytes: ByteArray): Int = withContext(Dispatchers.IO) {
        var count = 0
        val text = runCatching { String(bytes, Charsets.UTF_8) }.getOrDefault("")
        if (text.trimStart().startsWith("{")) {
            if (importJsonText(text) != null) count++
        } else {
            // 尝试当 zip 解
            runCatching {
                ZipInputStream(bytes.inputStream()).use { zis ->
                    var e = zis.nextEntry
                    while (e != null) {
                        if (e.name.startsWith("trips/") && e.name.endsWith(".json")) {
                            val content = zis.readBytes().toString(Charsets.UTF_8)
                            if (importJsonText(content) != null) count++
                        }
                        e = zis.nextEntry
                    }
                }
            }
        }
        count
    }

    private suspend fun importJsonText(text: String): Trip? {
        val t = runCatching { AppJson.decodeFromString(Trip.serializer(), text) }.getOrNull() ?: return null
        var trip = t
        if (dao.getTripRow(t.id) != null) {
            trip = trip.copy(id = UUID.randomUUID().toString().replace("-", ""), title = trip.title + "（导入副本）")
        }
        saveTrip(trip)
        return trip
    }

    suspend fun totalTrips(): Int = kotlinx.coroutines.flow.firstOrNull(dao.observeTrips())?.size ?: 0

    private fun buildTrip(t: TripEntity, items: List<ItemEntity>): Trip {
        val days = items.groupBy { it.date }.toSortedMap()
            .map { (date, rows) -> Day(date, rows.map { it.toItem() }.sortedBy { it.timeStart }) }
        return Trip(t.id, t.title, t.dateStart, t.dateEnd, t.createdAt, t.updatedAt, days)
    }

    companion object {
        fun nowIso(): String = java.time.OffsetDateTime.now()
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX"))
    }
}
