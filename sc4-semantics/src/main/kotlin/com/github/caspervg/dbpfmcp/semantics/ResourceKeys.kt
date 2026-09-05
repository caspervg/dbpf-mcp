package com.github.caspervg.dbpfmcp.semantics

import com.github.caspervg.dbpfmcp.core.Tgi
import kotlinx.serialization.json.*

data class ResourceKeyLayout(val interpretation: JsonObject, val keys: List<Tgi>, val warnings: List<String>)

private fun resourceKeyVariant(id: Long): Int? = when (id) {
    in 0x27812820L..0x27812825L -> (id - 0x27812820L).toInt()
    in 0x27812920L..0x27812925L -> (id - 0x27812920L).toInt()
    else -> null
}

/** Decode stored keys and family rules; RKT5 has no stored state count to enumerate. */
fun decodeResourceKey(id: Long, values: List<JsonElement>): ResourceKeyLayout? {
    val variant = resourceKeyVariant(id) ?: return null
    val warnings = mutableListOf<String>()
    val models = mutableListOf<JsonObject>()
    val keys = mutableListOf<Tgi>()
    val numbers = values.mapIndexed { index, value ->
        val text = (value as? JsonPrimitive)?.content?.trim().orEmpty()
        val number = if (text.startsWith("0x", true)) text.drop(2).toLongOrNull(16) else text.toLongOrNull()
        val minimum = if (variant == 4 && index % 8 in 1..3) Int.MIN_VALUE.toLong() else 0L
        if (number == null || number !in minimum..0xFFFF_FFFFL) {
            warnings += "Invalid 32-bit value at index $index."
        }
        number ?: 0L
    }
    val validLength = when (variant) {
        0, 1, 5 -> values.size == 3
        2 -> values.size == 22
        3 -> values.size == 7
        else -> values.isNotEmpty() && values.size % 8 == 0
    }
    if (!validLength) warnings += "Invalid RKT$variant length: ${values.size}; expected ${when (variant) {
        0, 1, 5 -> "3"
        2 -> "22"
        3 -> "7"
        else -> "a nonzero multiple of 8"
    }} values."

    fun model(type: Int, key: Tgi, zoom: Int? = null, rotation: Int? = null, record: List<Long>? = null) {
        val invisible = key == Tgi(0, 0, 0)
        if (!invisible) keys += key
        models += buildJsonObject {
            put("referenceKind", if (type == 1 || type == 5) "familyBase" else "model")
            put("invisible", invisible)
            put("kind", kindForType(key.type).name)
            putJsonObject("tgi") {
                put("type", formatHex32(key.type))
                put("group", formatHex32(key.group))
                put("instance", formatHex32(key.instance))
            }
            zoom?.let { put("zoomSlot", it) }
            rotation?.let { put("rotationSlot", it) }
            if (type == 1 || type == 5) {
                putJsonObject("iidResolution") {
                    put("zoomSlots", 5)
                    put("rotationSlots", 4)
                    put("zoomStride", "00000100")
                    put("rotationStride", "00000010")
                    put("formula", if (type == 5) "baseIID + state * 0x10000 + zoomSlot * 0x100 + rotationSlot * 0x10"
                        else "baseIID + zoomSlot * 0x100 + rotationSlot * 0x10")
                    if (type == 5) {
                        put("stateStride", "00010000")
                        put("stateCount", JsonNull)
                    }
                }
            }
            if (record != null) {
                put("state", record[0])
                put("innerResourceKeyType", formatHex32(record[4]))
                putJsonObject("offsetMetres") {
                    put("x", record[1].toInt() / 65536.0)
                    put("y", record[2].toInt() / 65536.0)
                    put("z", record[3].toInt() / 65536.0)
                }
            }
        }
    }

    if (warnings.isEmpty()) {
        when (variant) {
            0, 1, 5 -> model(variant, Tgi(numbers[0], numbers[1], numbers[2]))
            2, 3 -> numbers.drop(2).forEachIndexed { index, iid ->
                model(variant, Tgi(numbers[0], numbers[1], iid),
                    zoom = if (variant == 2) index / 4 else index,
                    rotation = if (variant == 2) index % 4 else null)
            }
            4 -> numbers.chunked(8).forEachIndexed { index, record ->
                when (record[4]) {
                    0x27812820L, 0x27812821L -> model((record[4] - 0x27812820L).toInt(),
                        Tgi(record[5], record[6], record[7]), record = record)
                    else -> warnings += "Unsupported RKT4 inner type ${formatHex32(record[4])} in record $index; model not interpreted."
                }
            }
        }
    }
    return ResourceKeyLayout(buildJsonObject {
        put("variant", "RKT$variant")
        put("mirrored", id >= 0x27812920L)
        put("models", JsonArray(models))
        put("warnings", JsonArray(warnings.map(::JsonPrimitive)))
    }, keys.distinct(), warnings)
}

/** The first primary and first mirrored property win, including when their data is invalid. */
fun resourceKeys(properties: Map<Long, List<JsonElement>>): List<Tgi> =
    listOf(0x27812820L..0x27812825L, 0x27812920L..0x27812925L).flatMap { range ->
        val id = range.firstOrNull { it in properties } ?: return@flatMap emptyList()
        decodeResourceKey(id, properties.getValue(id))?.keys.orEmpty()
    }.distinct()

fun resourceKeyWarnings(properties: Map<Long, List<JsonElement>>): List<String> = buildList {
    for (range in listOf(0x27812820L..0x27812825L, 0x27812920L..0x27812925L)) {
        val ids = range.filter { it in properties }
        if (ids.size > 1) add("Multiple ${if (range.first == 0x27812820L) "primary" else "mirrored"} RKT properties; ${formatHex32(ids.first())} takes precedence.")
    }
    properties.forEach { (id, values) ->
        decodeResourceKey(id, values)?.warnings?.forEach { add("${formatHex32(id)}: $it") }
    }
}
