package com.github.caspervg.dbpfmcp.semantics

import com.fleeksoft.ksoup.Ksoup
import java.io.InputStream
import java.nio.charset.StandardCharsets

data class PropertyDefinition(
    val id: Long,
    val name: String,
    val type: String?,
    val description: String?,
)

class PropertyRegistry internal constructor(
    private val propertiesById: Map<Long, PropertyDefinition>,
) {
    fun propertyById(id: Long): PropertyDefinition? = propertiesById[id]

    val all: Collection<PropertyDefinition> get() = propertiesById.values

    val size: Int get() = propertiesById.size

    companion object {
        private const val RESOURCE_NAME = "/new_properties.xml"

        val instance: PropertyRegistry by lazy {
            val stream = checkNotNull(PropertyRegistry::class.java.getResourceAsStream(RESOURCE_NAME)) {
                "Missing bundled resource $RESOURCE_NAME"
            }
            stream.use(::loadPropertyRegistry)
        }
    }
}

fun loadPropertyRegistry(input: InputStream): PropertyRegistry {
    val text = input.readBytes().toString(StandardCharsets.UTF_8)
    val document = Ksoup.parseXml(text)
    val properties = linkedMapOf<Long, PropertyDefinition>()

    // Only the top-level block defines properties. Other PROPERTY tags (in CATEGORIES, FAMILIES, ...) refer to them.
    for (property in document.select("ExemplarProperties > PROPERTIES > PROPERTY")) {
        val idText = property.attr("ID")
        if (!idText.startsWith("0x", ignoreCase = true)) continue // "ParentCohort" is not a property ID
        val id = parseHexId(idText, "ID")
        properties[id] = PropertyDefinition(
            id = id,
            name = property.attr("Name").ifBlank { "Unnamed Property" },
            type = normalizePropertyType(property.attr("Type").ifBlank { null }),
            description = property.selectFirst("HELP")?.text()?.trim()?.ifBlank { null },
        )
    }

    return PropertyRegistry(properties)
}

private fun normalizePropertyType(type: String?): String? = when (type?.trim()) {
    null, "" -> null
    "UInt32", "Uint32", "Unit 32", "Unit32" -> "Uint32"
    "UInt8", "Uint8", "Unit8" -> "Uint8"
    "Bool" -> "Bool"
    "Float32" -> "Float32"
    "Sint32" -> "Sint32"
    "Sint64" -> "Sint64"
    "String" -> "String"
    else -> type.trim()
}
