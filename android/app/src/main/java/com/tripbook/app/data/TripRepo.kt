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

    data class TripSummary(val entity: TripEntity, val dayCount: Int, val itemCount: Int, val totalCost: Double)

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

    /** 把用户选的照片/动图/视频复制进该旅程独立 media 目录，保留原扩展名（gif/webp/mp4/mov 等），返回文件名 */
    suspend fun copyMedia(tripId: String, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val dir = mediaDir(tripId); dir.mkdirs()
            val mime = runCatching { ctx.contentResolver.getType(uri) }.getOrNull() ?: ""
            val ext = when {
                mime.contains("gif") -> ".gif"
                mime.contains("webp") -> ".webp"
                mime.contains("png") -> ".png"
                mime.contains("heic") || mime.contains("heif") -> ".heic"
                mime.startsWith("video/") -> if (mime.contains("quicktime")) ".mov" else ".mp4"
                else -> ".jpg"
            }
            val name = UUID.randomUUID().toString().replace("-", "") + ext
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                File(dir, name).outputStream().use { out -> input.copyTo(out) }
            } ?: return@withContext null
            name
        } catch (e: Exception) { null }
    }

    suspend fun copyPhoto(tripId: String, uri: Uri): String? = copyMedia(tripId, uri)

    // ── 导入导出（R5）──
    suspend fun exportTripText(trip: Trip): String = withContext(Dispatchers.IO) {
        AppJson.encodeToString(Trip.serializer(), trip)
    }

    /**
     * 导出 1..n 个计划为 .tripbook（zip：manifest.json + trips/<id>.json + media/<file>）。
     * 单个导出、所选导出、全部导出共用本格式（specs/data-schema-v1.md）。
     */
    suspend fun exportTripsBundle(ids: List<String>): ByteArray = withContext(Dispatchers.IO) {
        val trips = ids.mapNotNull { id -> dao.getTripRow(id)?.let { buildTrip(it, dao.getItems(id)) } }
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            val manifest = StringBuilder()
            manifest.append("{\n  \"format_version\": 1,\n  \"app_version\": \"0.2.0\",\n  \"trips\": [\n")
            val mediaRefs = LinkedHashMap<String, String>() // 文件名 -> 所属 tripId
            trips.forEachIndexed { i, trip ->
                val json = AppJson.encodeToString(Trip.serializer(), trip)
                zip.putNextEntry(ZipEntry("trips/${trip.id}.json"))
                zip.write(json.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                trip.days.forEach { d -> d.items.forEach { it.noteBlocks.forEach { nb -> nb.media?.let { m -> mediaRefs.putIfAbsent(m, trip.id) } } } }
                val safeTitle = trip.title.replace("\\", "\\\\").replace("\"", "\\\"")
                manifest.append("""    {"id": "${trip.id}", "title": "$safeTitle", "date_start": "${trip.dateStart}", "date_end": "${trip.dateEnd ?: ""}", "updated_at": "${trip.updatedAt}"}${if (i < trips.size - 1) "," else ""}""" + "\n")
            }
            manifest.append("  ]\n}")
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            mediaRefs.forEach { (name, tid) ->
                if (name.contains('/') || name.contains("..")) return@forEach
                val f = File(mediaDir(tid), name)
                if (f.exists()) {
                    zip.putNextEntry(ZipEntry("media/$name"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        baos.toByteArray()
    }

    suspend fun exportAllZip(): ByteArray {
        val ids = (dao.observeTrips().firstOrNull() ?: emptyList()).map { it.id }
        return exportTripsBundle(ids)
    }

    /** 导入 .tripbook（zip，含照片）或旧版裸 .json（单本）。返回导入的本数 */
    suspend fun importBytes(fileName: String, bytes: ByteArray): Int = withContext(Dispatchers.IO) {
        val text = runCatching { String(bytes, Charsets.UTF_8) }.getOrDefault("")
        if (text.trimStart().startsWith("{")) {
            return@withContext if (importJsonText(text, emptyMap()) != null) 1 else 0
        }
        var count = 0
        val jsonEntries = mutableListOf<String>()
        val mediaEntries = mutableMapOf<String, ByteArray>()
        runCatching {
            ZipInputStream(bytes.inputStream()).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    if (!e.isDirectory) {
                        if (e.name.startsWith("trips/") && e.name.endsWith(".json")) {
                            jsonEntries.add(zis.readBytes().toString(Charsets.UTF_8))
                        } else if (e.name.startsWith("media/")) {
                            val n = e.name.removePrefix("media/")
                            if (n.isNotEmpty() && !n.contains('/') && !n.contains("..")) mediaEntries[n] = zis.readBytes()
                        }
                    }
                    e = zis.nextEntry
                }
            }
        }
        jsonEntries.forEach { js ->
            if (importJsonText(js, mediaEntries) != null) count++
        }
        count
    }

    private suspend fun importJsonText(text: String, media: Map<String, ByteArray> = emptyMap()): Trip? {
        val t = runCatching { AppJson.decodeFromString(Trip.serializer(), text) }.getOrNull() ?: return null
        var trip = t
        if (dao.getTripRow(t.id) != null) {
            trip = trip.copy(id = UUID.randomUUID().toString().replace("-", ""), title = trip.title + "（导入副本）")
        }
        saveTrip(trip)
        if (media.isNotEmpty()) {
            val dir = mediaDir(trip.id); dir.mkdirs()
            trip.days.forEach { d ->
                d.items.forEach { it ->
                    it.noteBlocks.forEach { nb ->
                        val name = nb.media
                        if (name != null && name.isNotEmpty() && !name.contains('/') && !name.contains("..")) {
                            media[name]?.let { data -> runCatching { File(dir, name).writeBytes(data) } }
                        }
                    }
                }
            }
        }
        return trip
    }

    suspend fun totalTrips(): Int = dao.observeTrips().firstOrNull()?.size ?: 0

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
