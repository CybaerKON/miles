package com.tripbook.app.data.model

import kotlinx.serialization.Serializable

/** 领域模型——与 specs/data-schema-v1.md 一一对应，各端同构。 */

@Serializable
enum class EntryKind { ACTIVITY, TRANSPORT, MEAL, OTHER }

@Serializable
data class Coord(val lat: Double, val lng: Double, val source: String = "amap")

@Serializable
data class NoteBlock(
    val type: String,          // "text" | "image"
    val content: String? = null,   // type=text
    val media: String? = null      // type=image，sha256 引用
)

@Serializable
data class Item(
    val id: String,
    val kind: EntryKind = EntryKind.ACTIVITY,
    val timeStart: String,                 // "HH:mm"，排序键
    val timeEnd: String? = null,
    val place: String,
    val coord: Coord? = null,
    val cost: Long = 0,                    // 元，0..∞
    val transportMode: String? = null,     // 仅 TRANSPORT：bus/taxi/train/flight/walk…
    val noteBlocks: List<NoteBlock> = emptyList(),
    val updatedAt: String
)

@Serializable
data class Day(val date: String, val items: List<Item>)

@Serializable
data class Trip(
    val id: String,
    val title: String,
    val dateStart: String,
    val dateEnd: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val days: List<Day> = emptyList()
) {
    /** R11：所有条目按 date+timeStart 自动排序的扁平视图 */
    val sortedItems: List<Pair<String, Item>>
        get() = days.sortedBy { it.date }.flatMap { d -> d.items.sortedBy { it.timeStart }.map { d.date to it } }

    /** R12：预算自动加和（实时） */
    val totalCost: Long get() = days.sumOf { d -> d.items.sumOf { it.cost } }
}
