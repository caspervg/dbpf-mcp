package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.CursorBitmapHeader
import com.github.caspervg.dbpfmcp.core.CursorImage
import com.github.caspervg.dbpfmcp.core.CursorModel
import com.github.caspervg.dbpfmcp.core.DecodeError
import com.github.caspervg.dbpfmcp.core.Tgi
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val DIRECTORY_SIZE = 6
private const val DIRECTORY_ENTRY_SIZE = 16
private const val BITMAP_HEADER_SIZE = 40
private val pngSignature = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())

/*
 * Type 0xAA5C3144 holds a Windows .cur file. The game writes it to a temporary .cur file (PC 0x00602d00) and loads
 * it with LoadCursorFromFileA. The group is the bit depth the cursor is for (1, 4, 8 or 32) and the instance is
 * the cursor ID. The layout is the standard ICONDIR, ICONDIRENTRY and BITMAPINFOHEADER of the Windows SDK.
 */
internal fun decodeCursorPayload(
    bytes: ByteArray,
    compressed: Boolean,
    tgi: Tgi,
): CursorModel {
    if (bytes.size < DIRECTORY_SIZE) {
        throw DecodeError("Cursor entry $tgi has ${bytes.size} bytes, which is too short for a .cur header")
    }
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val reserved = buffer.u16(0)
    val fileType = buffer.u16(2)
    val count = buffer.u16(4)
    val warnings = mutableListOf<String>()
    if (reserved != 0) warnings += "Header reserved word is $reserved, not 0."
    if (fileType != 1 && fileType != 2) warnings += "File type is $fileType, not 2 (cursor) or 1 (icon)."
    if (count == 0) warnings += "The directory has no images."

    val images = (0 until count).mapNotNull { index ->
        val at = DIRECTORY_SIZE + index * DIRECTORY_ENTRY_SIZE
        if (at + DIRECTORY_ENTRY_SIZE > bytes.size) {
            warnings += "Directory entry $index is past the end of the data."
            return@mapNotNull null
        }
        val bytesInRes = buffer.u32(at + 8)
        val imageOffset = buffer.u32(at + 12)
        val isCursor = fileType == 2
        CursorImage(
            index = index,
            width = buffer.u8(at),
            height = buffer.u8(at + 1),
            colorCount = buffer.u8(at + 2),
            reserved = buffer.u8(at + 3),
            hotspotX = if (isCursor) buffer.u16(at + 4) else null,
            hotspotY = if (isCursor) buffer.u16(at + 6) else null,
            planes = if (isCursor) null else buffer.u16(at + 4),
            bitCount = if (isCursor) null else buffer.u16(at + 6),
            bytesInRes = bytesInRes,
            imageOffset = imageOffset,
            imageFormat = imageFormat(bytes, imageOffset),
            bitmap = bitmapHeader(buffer, imageOffset),
        ).also { image ->
            if (imageOffset + bytesInRes > bytes.size) {
                warnings += "Image $index runs past the end of the data (offset $imageOffset, $bytesInRes bytes)."
            }
            if (image.imageFormat == "invalid") warnings += "Image $index has no BMP or PNG header at offset $imageOffset."
        }
    }

    return CursorModel(
        tgi = tgi,
        compressed = compressed,
        size = bytes.size,
        fileType = fileType,
        images = images,
        warnings = warnings,
    )
}

private fun imageFormat(bytes: ByteArray, offset: Long): String = when {
    offset + pngSignature.size <= bytes.size &&
        pngSignature.indices.all { bytes[offset.toInt() + it] == pngSignature[it] } -> "png"
    offset + BITMAP_HEADER_SIZE <= bytes.size &&
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).u32(offset.toInt()) == BITMAP_HEADER_SIZE.toLong() -> "bmp"
    else -> "invalid"
}

private fun bitmapHeader(buffer: ByteBuffer, offset: Long): CursorBitmapHeader? {
    if (offset + BITMAP_HEADER_SIZE > buffer.limit()) return null
    val at = offset.toInt()
    if (buffer.u32(at) != BITMAP_HEADER_SIZE.toLong()) return null
    return CursorBitmapHeader(
        headerSize = buffer.u32(at),
        width = buffer.getInt(at + 4),
        height = buffer.getInt(at + 8),
        planes = buffer.u16(at + 12),
        bitCount = buffer.u16(at + 14),
        compression = buffer.u32(at + 16),
        imageSize = buffer.u32(at + 20),
    )
}

private fun ByteBuffer.u8(at: Int): Int = get(at).toInt() and 0xFF
private fun ByteBuffer.u16(at: Int): Int = getShort(at).toInt() and 0xFFFF
private fun ByteBuffer.u32(at: Int): Long = getInt(at).toLong() and 0xFFFF_FFFFL
