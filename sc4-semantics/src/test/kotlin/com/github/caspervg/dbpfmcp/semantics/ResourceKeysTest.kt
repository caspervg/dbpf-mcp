package com.github.caspervg.dbpfmcp.semantics

import com.github.caspervg.dbpfmcp.core.Tgi
import kotlinx.serialization.json.*
import kotlin.test.*

class ResourceKeysTest {
    private val key = listOf(0x5AD0E817L, 0xBADB57F1L, 0x12340000L)
    private fun decode(variant: Int, values: List<Long>, mirrored: Boolean = false) =
        assertNotNull(decodeResourceKey(0x27812820L + variant + if (mirrored) 0x100 else 0, values.map(::JsonPrimitive)))

    @Test
    fun `primary and mirrored layouts preserve keys and selection rules`() {
        for (mirrored in listOf(false, true)) {
            for (variant in listOf(0, 1, 5)) {
                val result = decode(variant, key, mirrored)
                val model = result.interpretation["models"]!!.jsonArray.single().jsonObject
                assertEquals(listOf(Tgi(key[0], key[1], key[2])), result.keys)
                assertEquals(JsonPrimitive(mirrored), result.interpretation["mirrored"])
                assertEquals(JsonPrimitive(if (variant == 0) "model" else "familyBase"), model["referenceKind"])
                if (variant == 0) assertNull(model["iidResolution"])
                else {
                    val resolution = model["iidResolution"]!!.jsonObject
                    assertEquals(JsonPrimitive(5), resolution["zoomSlots"])
                    assertEquals(JsonPrimitive(4), resolution["rotationSlots"])
                    assertEquals(JsonPrimitive("00000100"), resolution["zoomStride"])
                    assertEquals(JsonPrimitive("00000010"), resolution["rotationStride"])
                    if (variant == 5) {
                        assertEquals(JsonPrimitive("00010000"), resolution["stateStride"])
                        assertEquals(JsonNull, resolution["stateCount"])
                    } else assertNull(resolution["stateStride"])
                }
            }
            for ((variant, count) in listOf(2 to 20, 3 to 5)) {
                val iids = (1L..count.toLong()).map { 0x56780000L + it }
                val result = decode(variant, key.take(2) + iids, mirrored)
                assertEquals(iids.map { Tgi(key[0], key[1], it) }, result.keys)
                result.interpretation["models"]!!.jsonArray.forEachIndexed { index, value ->
                    val model = value.jsonObject
                    assertEquals(JsonPrimitive(if (variant == 2) index / 4 else index), model["zoomSlot"])
                    assertEquals(if (variant == 2) JsonPrimitive(index % 4) else null, model["rotationSlot"])
                }
            }
            val record = listOf(7L, 0xFFFF0000L, 0x8000L, -65536L, 0x27812821L) + key
            val invisible = listOf(0L, 0L, 0L, 0L, 0x27812820L, 0L, 0L, 0L)
            val result = decode(4, record + invisible, mirrored)
            val models = result.interpretation["models"]!!.jsonArray
            assertEquals(2, models.size)
            assertEquals(1, result.keys.size)
            assertEquals(JsonPrimitive(7), models[0].jsonObject["state"])
            val offset = models[0].jsonObject["offsetMetres"]!!.jsonObject
            assertEquals(-1.0, offset["x"]!!.jsonPrimitive.double)
            assertEquals(0.5, offset["y"]!!.jsonPrimitive.double)
            assertEquals(-1.0, offset["z"]!!.jsonPrimitive.double)
            assertEquals(JsonPrimitive(true), models[1].jsonObject["invisible"])
            assertEquals("resourceKey", decodePropertyValue(0x27812824L + if (mirrored) 0x100 else 0, record.map(::JsonPrimitive))?.semanticType)
        }
    }

    @Test
    fun `invalid layouts and unrelated properties never fabricate keys`() {
        for (variant in 0..5) {
            val result = decode(variant, key + key)
            assertTrue(result.keys.isEmpty())
            assertTrue(result.warnings.isNotEmpty())
        }
        for (id in listOf(0x27812832L, 0x27812840L, 0x27812841L, 0x27812843L, 0x27812844L, 0x27812845L)) {
            assertNull(decodeResourceKey(id, (key + key).map(::JsonPrimitive)))
        }
        for (bad in listOf(JsonPrimitive("bad"), JsonPrimitive(-1), JsonPrimitive(0x100000000L), JsonNull)) {
            assertTrue(decodeResourceKey(0x27812820L, key.take(2).map(::JsonPrimitive) + bad)!!.keys.isEmpty())
        }
        val unsupported = decode(4, listOf(0L, 0L, 0L, 0L, 0x27812822L) + key)
        assertTrue(unsupported.keys.isEmpty())
        assertTrue(unsupported.warnings.single().contains("Unsupported RKT4 inner type"))
    }

    @Test
    fun `first primary and mirrored properties take precedence`() {
        val properties = mapOf(
            0x27812821L to key.map(::JsonPrimitive),
            0x27812820L to (key.take(2) + 42L).map(::JsonPrimitive),
            0x27812920L to (key.take(2) + 43L).map(::JsonPrimitive),
            0x27812840L to (key + key).map(::JsonPrimitive),
        )
        assertEquals(listOf(Tgi(key[0], key[1], 42), Tgi(key[0], key[1], 43)), resourceKeys(properties))
        assertTrue(resourceKeyWarnings(properties).single().contains("27812820 takes precedence"))
        assertEquals(listOf(Tgi(key[0], key[1], 43)), resourceKeys(properties + (0x27812820L to emptyList())))
    }
}
