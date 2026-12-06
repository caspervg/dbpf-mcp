package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.Tgi
import com.github.caspervg.dbpfmcp.semantics.SC4TypeIds
import com.github.caspervg.dbpfmcp.semantics.formatHex32
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * The Reader folder layout, as the CAM repo uses it:
 * `<Folder>/<Label> (0xGGGGGGGG-0xIIIIIIII).<ext>`, plus `<data file>.TGI` with three hex lines.
 */
internal object PackageFolderLayout {
    const val TGI_SUFFIX = ".TGI"
    const val RAW_EXTENSION = ".bin"

    private val folderNames = mapOf(
        SC4TypeIds.EXEMPLAR to "Exemplar",
        SC4TypeIds.COHORT to "Cohort",
        SC4TypeIds.LTEXT to "LTEXT",
        SC4TypeIds.LUA to "Lua",
        SC4TypeIds.PNG to "PNG",
        SC4TypeIds.KEYCFG to "KEYCFG",
        SC4TypeIds.CURSOR to "Cursor",
        SC4TypeIds.RUL to "RUL",
        SC4TypeIds.EFFDIR to "EffDir",
        SC4TypeIds.FSH to "FSH",
        SC4TypeIds.S3D to "S3D",
        SC4TypeIds.SC4PATHS to "SC4Path",
    )

    private val binaryExtensions = mapOf(
        SC4TypeIds.PNG to ".png",
        SC4TypeIds.FSH to ".fsh",
        SC4TypeIds.S3D to ".s3d",
    )

    private const val MAX_LABEL_LENGTH = 80

    fun folderName(type: Long): String = folderNames[type] ?: "Type 0x${formatHex32(type)}"

    /** Text entries (Lua, SC4PATHS, RUL, Network INI, ...) get a text extension, so that git can diff them. */
    fun rawExtension(type: Long, bytes: ByteArray): String = when {
        !isPlainText(bytes) -> binaryExtensions[type] ?: RAW_EXTENSION
        // The build converts LTEXT .txt files, so an LTEXT that must stay unchanged cannot be .txt.
        type == SC4TypeIds.LTEXT -> ".utf8"
        type == SC4TypeIds.LUA -> ".lua"
        else -> ".txt"
    }

    fun isPlainText(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) {
            return false
        }
        val text = try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
        } catch (exception: CharacterCodingException) {
            return false
        }
        return text.all { char -> char == '\n' || char == '\r' || char == '\t' || !char.isISOControl() }
    }

    fun fileName(label: String, tgi: Tgi, extension: String): String =
        "${sanitizeLabel(label)} (0x${formatHex32(tgi.group)}-0x${formatHex32(tgi.instance)})$extension"

    /** Makes a label safe as a Windows file name. Exemplar names can hold any character. */
    fun sanitizeLabel(label: String): String {
        val cleaned = label
            .map { char -> if (char.code < 0x20 || char in "<>:\"/\\|?*") '_' else char }
            .joinToString("")
            .take(MAX_LABEL_LENGTH)
            .trimEnd('.', ' ')
            .trim()
        return cleaned.ifEmpty { "_" }
    }

    fun tgiFileText(tgi: Tgi): String =
        "${formatHex32(tgi.type)}\n${formatHex32(tgi.group)}\n${formatHex32(tgi.instance)}\n"

    fun parseTgiFile(text: String, where: String): Tgi {
        val parts = text.split(Regex("\\s+")).filter(String::isNotEmpty)
        if (parts.size != 3) {
            throw InputError("$where must hold 3 hex values (type, group, instance), but it holds ${parts.size}")
        }
        val values = parts.map { part ->
            part.removePrefix("0x").removePrefix("0X").toULongOrNull(16)?.takeIf { it <= 0xFFFF_FFFFUL }?.toLong()
                ?: throw InputError("$where holds '$part', which is not a 32-bit hex value")
        }
        return Tgi(type = values[0], group = values[1], instance = values[2])
    }
}
