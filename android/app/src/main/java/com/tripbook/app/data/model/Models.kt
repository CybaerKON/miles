package com.tripbook.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 领域模型——与 specs/data-schema-v1.md 一一对应（snake_case JSON，各端同构）。 */

@Serializable
enum class EntryKind {
    @SerialName("activity") ACTIVITY,
    @SerialName("transport") TRANSPORT,
    @SerialName("meal") MEAL,
    @SerialName("other") OTHER;

    val key: String get() = name.lowercase()

    companion object {
        fun fromKey(k: String) = entries.firstOrNull { it.name.equals(k, true) } ?: OTHER
    }
}

@Serializable
data class Coord(val lat: Double, val lng: Double, val source: String = "amap")

@Serializable
data class NoteBlock(
    val type: String,            // "text" | "image" | "video"
    val content: String? = null, // type=text（保留换行）
    val media: String? = null    // type=image/video：media 目录内文件名（带扩展名，保留 gif/webp/mp4/mov）
)

@Serializable
data class Item(
    val id: String,
    val kind: EntryKind = EntryKind.ACTIVITY,
    @SerialName("time_start") val timeStart: String,
    @SerialName("time_end") val timeEnd: String? = null,
    val place: String,
    val coord: Coord? = null,
    val cost: Double = 0.0,
    @SerialName("transport_mode") val transportMode: String? = null,
    @SerialName("note_blocks") val noteBlocks: List<NoteBlock> = emptyList(),
    @SerialName("updated_at") val updatedAt: String
)

@Serializable
data class Day(val date: String, val items: List<Item>)

@Serializable
data class Trip(
    val id: String,
    val title: String,
    @SerialName("date_start") val dateStart: String,
    @SerialName("date_end") val dateEnd: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    val days: List<Day> = emptyList()
) {
    val totalCost: Double get() = days.sumOf { d -> d.items.sumOf { it.cost } }
    val itemCount: Int get() = days.sumOf { it.items.size }
    val photoCount: Int get() = days.sumOf { d -> d.items.sumOf { i -> i.noteBlocks.count { it.type == "image" } } }

    /** R11：date + time_start 自动排序的扁平视图 */
    fun sortedItems(): List<Pair<String, Item>> =
        days.sortedBy { it.date }.flatMap { d -> d.items.sortedBy { it.timeStart }.map { d.date to it } }
}

val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
