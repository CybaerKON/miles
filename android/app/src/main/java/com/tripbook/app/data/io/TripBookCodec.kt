package com.tripbook.app.data.io

import com.tripbook.app.data.model.Trip
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * `.tripbook` 编解码（R5 导入导出）。
 * 单本行程 = trips/<uuid>.json（见 specs/data-schema-v1.md）；
 * 完整包 = zip(manifest + trips/ + media/)，媒体打包在 M1 后实现。
 */
object TripBookCodec {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    const val FORMAT_VERSION = 1

    fun encodeTrip(trip: Trip): String = json.encodeToString(trip)

    fun decodeTrip(text: String): Trip = json.decodeFromString<Trip>(text)
}
