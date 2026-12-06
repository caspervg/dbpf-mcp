package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.DecodeError
import com.github.caspervg.dbpfmcp.core.Tgi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CursorDecoderTest {
    private val tgi = Tgi(0xAA5C3144, 0x00000020, 0xD9B4FFAA)

    /** A .cur file with one 32x32 32-bit image and its 40-byte BITMAPINFOHEADER, without pixel data. */
    private fun cursorBytes(fileType: Int = 2, bytesInRes: Int = 40): ByteArray =
        ByteBuffer.allocate(6 + 16 + 40).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0).putShort(fileType.toShort()).putShort(1)
            put(32).put(32).put(0).put(0)
            putShort(3).putShort(5)
            putInt(bytesInRes).putInt(22)
            putInt(40).putInt(32).putInt(64).putShort(1).putShort(32).putInt(0).putInt(0x1000)
            putInt(0).putInt(0).putInt(0).putInt(0)
        }.array()

    @Test
    fun `reads the directory entry and bitmap header of a cursor`() {
        val model = decodeCursorPayload(cursorBytes(), compressed = true, tgi = tgi)

        assertEquals(2, model.fileType)
        assertTrue(model.warnings.isEmpty())
        val image = model.images.single()
        assertEquals(32, image.width)
        assertEquals(32, image.height)
        assertEquals(0, image.colorCount)
        assertEquals(3, image.hotspotX)
        assertEquals(5, image.hotspotY)
        assertNull(image.planes)
        assertEquals(22L, image.imageOffset)
        assertEquals("bmp", image.imageFormat)
        val bitmap = assertNotNull(image.bitmap)
        assertEquals(64, bitmap.height)
        assertEquals(32, bitmap.bitCount)
        assertEquals(0x1000L, bitmap.imageSize)
    }

    @Test
    fun `reads planes and bit count instead of the hotspot in an icon`() {
        val image = decodeCursorPayload(cursorBytes(fileType = 1), compressed = false, tgi = tgi).images.single()

        assertNull(image.hotspotX)
        assertEquals(3, image.planes)
        assertEquals(5, image.bitCount)
    }

    @Test
    fun `warns when an image runs past the end of the data`() {
        val model = decodeCursorPayload(cursorBytes(bytesInRes = 4096), compressed = false, tgi = tgi)

        assertTrue(model.warnings.single().contains("runs past the end"))
    }

    @Test
    fun `rejects data shorter than the header`() {
        assertFailsWith<DecodeError> { decodeCursorPayload(byteArrayOf(0, 0, 2), compressed = false, tgi = tgi) }
    }
}
