package com.github.caspervg.dbpfmcp.server

import com.github.caspervg.dbpfmcp.core.InputError
import kotlinx.serialization.json.*
import kotlin.test.*

class InputArgumentsTest {
    @Test
    fun `optional arguments enforce JSON types without silently defaulting`() {
        val empty = JsonObject(emptyMap())
        assertNull(empty.optionalBoolean("value"))
        assertNull(empty.optionalString("value"))
        assertNull(empty.optionalInt("value"))
        assertEquals(true, buildJsonObject { put("value", true) }.optionalBoolean("value"))
        assertEquals(false, buildJsonObject { put("value", false) }.optionalBoolean("value"))
        assertEquals("text", buildJsonObject { put("value", "text") }.optionalString("value"))
        assertEquals(42, buildJsonObject { put("value", 42) }.optionalInt("value"))
        for (invalid in listOf(JsonPrimitive("true"), JsonPrimitive("yes"), JsonPrimitive(1), JsonNull, empty, JsonArray(emptyList()))) {
            assertFailsWith<InputError> { JsonObject(mapOf("value" to invalid)).optionalBoolean("value") }
        }
        for (invalid in listOf(JsonPrimitive(1), JsonPrimitive(true), JsonNull, empty)) {
            assertFailsWith<InputError> { JsonObject(mapOf("value" to invalid)).optionalString("value") }
        }
        for (invalid in listOf(JsonPrimitive("42"), JsonPrimitive(1.5), JsonNull, empty)) {
            assertFailsWith<InputError> { JsonObject(mapOf("value" to invalid)).optionalInt("value") }
        }
        assertFailsWith<InputError> { buildJsonObject { put("value", "array") }.requiredArray("value") }
    }
}
