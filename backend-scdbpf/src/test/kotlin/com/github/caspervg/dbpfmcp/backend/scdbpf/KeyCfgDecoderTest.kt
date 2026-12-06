package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.KeyCfgModel
import com.github.caspervg.dbpfmcp.core.Tgi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeyCfgDecoderTest {
    private fun decode(text: String): KeyCfgModel = decodeKeyCfgPayload(
        bytes = text.toByteArray(Charsets.ISO_8859_1),
        compressed = false,
        tgi = Tgi(0xA2E3D533, 0x6A231EAA, 0x6A9362EF),
    )

    @Test
    fun `reads one binding per line with line numbers, command names and descriptions`() {
        val model = decode(
            "; SimCity 4 keyboard accelerators\r\n" +
                "\r\n" +
                "F1                      = 0x6a935c34   \"God Mode\"\r\n" +
                "Control Shift R         = 0x6a935dc9   \"Build Bus Stop\"\r\n" +
                "Control M               = 0xec3e82f8   0x8bd88057 \"Build Passenger Ferry Terminal\"\r\n" +
                "Alt ?                   = 0x12345678\r\n",
        )

        assertEquals(listOf(3, 4, 5, 6), model.bindings.map { it.line })
        assertTrue(model.ignoredLines.isEmpty())

        val f1 = model.bindings[0]
        assertEquals("F1", f1.keys)
        assertEquals(0x70, f1.virtualKey)
        assertEquals("F1", f1.keyName)
        assertEquals("00000070", f1.keyCode)
        assertEquals("6A935C34", f1.commandId)
        assertEquals("ToggleGodPanel", f1.commandName)
        assertEquals("God Mode", f1.description)
        assertTrue(f1.data.isEmpty())

        val busStop = model.bindings[1]
        assertTrue(busStop.control && busStop.shift && !busStop.alt)
        assertEquals("00030052", busStop.keyCode)
        assertEquals("PlaceBusStopTool", busStop.commandName)

        val ferry = model.bindings[2]
        assertEquals("EC3E82F8", ferry.commandId)
        assertEquals(listOf("8BD88057"), ferry.data)
        assertEquals("PlaceLotTool", ferry.commandName)

        val unknown = model.bindings[3]
        assertEquals("000400BF", unknown.keyCode)
        assertEquals("/", unknown.keyName)
        assertNull(unknown.commandName)
        assertNull(unknown.description)
    }

    @Test
    fun `follows the game's key quirks`() {
        val model = decode(
            listOf(
                "Left up = 0x2a948275",
                "X down = 0x1",
                "numpadenter = 0x2",
                "Control = 0x3",
                "Numpad+ = 0x4",
                "0x4B = 0x5",
                "76 = 0x6",
                "Semicolon = 0x7",
            ).joinToString("\n"),
        )
        val byLine = model.bindings.associateBy { it.line }

        assertTrue(byLine.getValue(1).keyUp)
        assertEquals("10000025", byLine.getValue(1).keyCode)
        // `down` after a key also makes the key the Down arrow.
        assertEquals(0x28, byLine.getValue(2).virtualKey)
        assertFalse(byLine.getValue(2).keyUp)
        // Key names match by "contains", so numpadenter is Enter.
        assertEquals("Enter", byLine.getValue(3).keyName)
        // A lone modifier is the key, without the modifier flag.
        assertEquals(0x11, byLine.getValue(4).virtualKey)
        assertFalse(byLine.getValue(4).control)
        assertEquals("Numpad+", byLine.getValue(5).keyName)
        assertEquals("K", byLine.getValue(6).keyName)
        assertEquals("L", byLine.getValue(7).keyName)
        assertEquals(";", byLine.getValue(8).keyName)
    }

    @Test
    fun `marks shadowed bindings and lists rejected lines`() {
        val model = decode(
            "F12 = 0x6a935e3c \"Quit SimCity\"\n" +
                "// a comment\n" +
                "F12 = 0x11111111 \"Second binding of F12\"\n" +
                "Q = 12\n" +
                "Nothing here\n" +
                "Wibble = 0x5\n",
        )

        assertEquals(2, model.bindings.size)
        assertNull(model.bindings[0].shadowedByLine)
        assertEquals(1, model.bindings[1].shadowedByLine)
        assertEquals(listOf(4, 5, 6), model.ignoredLines.map { it.line })
        assertEquals("Q = 12", model.ignoredLines[0].text)
    }
}
