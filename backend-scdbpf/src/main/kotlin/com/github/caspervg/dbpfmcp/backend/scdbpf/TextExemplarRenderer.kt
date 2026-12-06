package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.semantics.propertyName
import io.github.memo33.passera.unsigned.UByte
import io.github.memo33.passera.unsigned.UInt
import io.github.memo33.passera.unsigned.UShort
import io.github.memo33.scdbpf.DbpfProperty
import io.github.memo33.scdbpf.Exemplar
import io.github.memo33.scdbpf.Tgi
import scala.jdk.javaapi.CollectionConverters
import java.math.BigDecimal
import java.nio.charset.StandardCharsets

internal object TextExemplarRenderer {
    const val FORMAT = "canonical-text-exemplar"

    fun render(exemplar: Exemplar): String = buildString {
        append(if (exemplar.isCohort()) "CQZT1###" else "EQZT1###")
        append(CRLF)
        // The text form is group, instance, type, as in the game and scdbpf 0.2.2+. Binary is type, group, instance.
        append("ParentCohort=Key:{")
        append(formatHex32(exemplar.parent().gid()))
        append(',')
        append(formatHex32(exemplar.parent().iid()))
        append(',')
        append(formatHex32(exemplar.parent().tid()))
        append('}')
        append(CRLF)
        append("PropCount=")
        append(CollectionConverters.asJava(exemplar.properties()).size)
        append(CRLF)
        append(CRLF)

        CollectionConverters.asJava(exemplar.properties()).entries.forEach { entry ->
            append(formatProperty(entry.key, entry.value))
            append(CRLF)
        }
    }

    private fun formatProperty(id: UInt, property: DbpfProperty.PropertyList<*>): String {
        val values = propertyValues(property)
        val propertyId = id.toLong() and 0xFFFF_FFFFL
        val description = textLiteral(propertyName(propertyId) ?: formatHex32(propertyId))
        val type = property.valueType().toString()
        val repetitions = if (property is DbpfProperty.Single<*> && type != "String") {
            0
        } else {
            values.size
        }

        return if (type == "String") {
            val value = values.firstOrNull() as? String ?: ""
            val byteLength = value.toByteArray(StandardCharsets.US_ASCII).size
            "${formatHex32(propertyId)}:$description=String:$byteLength:${textLiteral(value)}"
        } else {
            "${formatHex32(propertyId)}:$description=$type:$repetitions:{${values.joinToString(",") { formatValue(it) }}}"
        }
    }

    private fun propertyValues(property: DbpfProperty.PropertyList<*>): List<Any?> = when (property) {
        is DbpfProperty.Single<*> -> listOf(property.value())
        is DbpfProperty.Multi<*> -> CollectionConverters.asJava(property.values()).toList()
        else -> listOf(property.toString())
    }

    private fun textLiteral(value: String): String {
        if (value.contains("\"}")) {
            throw IllegalArgumentException("Text exemplar syntax cannot represent strings containing the sequence \"}")
        }
        return "{\"$value\"}"
    }

    private fun formatValue(value: Any?): String = when (value) {
        null -> "0"
        is Boolean -> value.toString()
        is Float -> formatDecimal(value.toString())
        is Double -> formatDecimal(value.toString())
        is UByte -> value.toLong().toString()
        is UShort -> value.toLong().toString()
        is UInt -> formatHex32(value.toLong())
        is Int -> formatHex32(value.toLong())
        is Long -> "0x%016X".format(value)
        is Number -> value.toLong().toString()
        else -> value.toString()
    }

    // The scdbpf text parser has no minus sign for integers. Negative values go out as two's complement hex.
    private fun formatHex32(value: Long): String = "0x%08X".format(value and 0xFFFF_FFFFL)

    private fun formatHex32(value: Any): String = when (value) {
        is UInt -> formatHex32(value.toLong())
        is Number -> formatHex32(value.toLong())
        else -> formatHex32(value.toString().toLong())
    }

    // The scdbpf text parser does not read exponents such as 5.0E-4.
    private fun formatDecimal(text: String): String =
        if ('E' in text) BigDecimal(text).stripTrailingZeros().toPlainString() else text

    private const val CRLF = "\r\n"
}
