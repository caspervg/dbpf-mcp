package com.github.caspervg.dbpfmcp.backend.scdbpf

import io.github.memo33.scdbpf.BufferedEntry
import io.github.memo33.scdbpf.DbpfType
import io.github.memo33.scdbpf.Exemplar
import io.github.memo33.scdbpf.RawType
import io.github.memo33.scdbpf.Tgi
import io.github.memo33.scdbpf.`Exemplar$` as ScExemplarObject
import java.nio.charset.StandardCharsets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TextExemplarRendererTest {
    @Test
    fun `rendered text parses back with scdbpf`() {
        val source = listOf(
            "EQZT1###",
            "ParentCohort=Key:{0xF0000000,0x00000001,0x05342861}",
            "PropCount=0x00000009",
            "0x00000020:{\"Exemplar Name\"}=String:1:{\"X\"}",
            "0xA92D9D7A:{\"School EQ Boost Effect\"}=Uint32:0:{0x00000001}",
            "0x28EBBC37:{\"Enactment Income\"}=Sint32:0:{0xFFFFFFF6}",
            "0x28EBBC36:{\"Monthly Chance\"}=Float32:0:{0.0005}",
            "0x00001000:{\"Floats\"}=Float32:3:{-1.5,10000000000,0}",
            "0x00001001:{\"Sint64\"}=Sint64:0:{0x0000000100000000}",
            "0x00001002:{\"Uint8\"}=Uint8:0:{255}",
            "0x00001003:{\"Uint16\"}=Uint16:0:{65535}",
            "0x00001004:{\"Bool\"}=Bool:0:{true}",
        ).joinToString("\r\n")
        val original = parse(source)
        assertEquals(0x05342861, original.parent().tid())

        val rendered = TextExemplarRenderer.render(original)
        assertTrue(rendered.contains("ParentCohort=Key:{0xF0000000,0x00000001,0x05342861}"), rendered)
        assertTrue(rendered.contains("0xA92D9D7A:"), rendered)
        assertTrue(rendered.contains("=Sint32:0:{0xFFFFFFF6}"), rendered)
        assertTrue(rendered.contains("=Float32:0:{0.0005}"), rendered)
        assertTrue(rendered.contains("=Float32:3:{-1.5,10000000000,0.0}"), rendered)

        val reparsed = parse(rendered)
        assertEquals(original.parent(), reparsed.parent())
        assertEquals(original.properties(), reparsed.properties())
    }

    @Suppress("UNCHECKED_CAST")
    private fun parse(text: String): Exemplar {
        val raw = RawType.apply(text.toByteArray(StandardCharsets.US_ASCII))
        val entry = BufferedEntry.apply(Tgi.apply(0x6534284A, 0, 1), raw, false) as BufferedEntry<DbpfType>
        return (entry.convert(
            io.github.memo33.scdbpf.`package`.strategy().throwExceptions(),
            ScExemplarObject.`MODULE$`.converter(),
        ) as BufferedEntry<Exemplar>).content()
    }
}
