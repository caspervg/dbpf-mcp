package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.KeyCfgBinding
import com.github.caspervg.dbpfmcp.core.KeyCfgIgnoredLine
import com.github.caspervg.dbpfmcp.core.KeyCfgModel
import com.github.caspervg.dbpfmcp.core.Tgi
import com.github.caspervg.dbpfmcp.semantics.formatHex32
import java.nio.charset.StandardCharsets

/*
 * KEYCFG (type 0xA2E3D533) is a text table of keyboard accelerators. This parser follows the game's
 * cRZWinKeyAcceleratorRes::SerialRead (PC 0x00984587), as Open City Builder ports it in
 * native/src/gz/WinKeyAcceleratorRes.cpp, quirks included.
 * Line format: `<keys> = <command id> [<data1> [<data2> [<data3>]]] ["description"]`.
 */
internal fun decodeKeyCfgPayload(
    bytes: ByteArray,
    compressed: Boolean,
    tgi: Tgi,
): KeyCfgModel {
    val bindings = mutableListOf<KeyCfgBinding>()
    val ignored = mutableListOf<KeyCfgIgnoredLine>()
    val firstLineByCode = mutableMapOf<Long, Int>()

    splitLines(String(bytes, StandardCharsets.ISO_8859_1)).forEach { (lineNumber, line) ->
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith(";") || trimmed.startsWith("//")) {
            return@forEach
        }
        val binding = parseBinding(lineNumber, trimmed)
        if (binding == null) {
            ignored += KeyCfgIgnoredLine(lineNumber, trimmed)
            return@forEach
        }
        val code = binding.keyCode.toLong(16)
        val first = firstLineByCode.putIfAbsent(code, lineNumber)
        bindings += if (first == null) binding else binding.copy(shadowedByLine = first)
    }

    return KeyCfgModel(
        tgi = tgi,
        compressed = compressed,
        size = bytes.size,
        bindings = bindings,
        ignoredLines = ignored,
    )
}

/** Lines with their 1-based numbers. The game splits at every CR and LF, so CR LF counts as one break here. */
private fun splitLines(text: String): List<Pair<Int, String>> {
    val lines = mutableListOf<Pair<Int, String>>()
    var lineNumber = 1
    val current = StringBuilder()
    var index = 0
    while (index <= text.length) {
        val char = if (index < text.length) text[index] else '\n'
        if (char == '\r' || char == '\n') {
            if (current.isNotEmpty()) lines += lineNumber to current.toString()
            current.setLength(0)
            if (char == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
            lineNumber++
        } else {
            current.append(char)
        }
        index++
    }
    return lines
}

private fun parseBinding(lineNumber: Int, line: String): KeyCfgBinding? {
    val hex = line.indexOf("0x")
    val equals = line.indexOf('=')
    if (hex < 0 || equals < 0) return null

    // A second '=' before the first "0x" makes the first one a key name (`control = = 0x...`).
    val second = line.indexOf('=', equals + 1)
    val (keys, message) = if (second in 0 until hex) {
        line.substring(0, second - 1) to line.substring(second + 1)
    } else {
        line.substring(0, equals) to line.substring(equals + 1)
    }

    var vk = 0L
    var up = false
    var shift = false
    var control = false
    var alt = false
    for (raw in splitAtSpaces(keys)) {
        val token = raw.map { if (it in 'A'..'Z') it + 32 else it }.joinToString("")
        if (vk != 0L && token == "up") {
            up = true
            continue
        }
        // The game also turns the key into the Down arrow here.
        if (vk != 0L && token == "down") up = false
        when (token) {
            "control" -> control = true
            "shift" -> shift = true
            "alt" -> alt = true
            else -> vk = keyFromName(token)
        }
    }
    if (vk == 0L) {
        // A line with only modifiers binds the first modifier as the key.
        when {
            control -> { vk = 0x11; control = false }
            shift -> { vk = 0x10; shift = false }
            alt -> { vk = 0x12; alt = false }
            else -> return null
        }
    }

    val quote = message.indexOf('"')
    val values = splitAtSpaces(if (quote >= 0) message.substring(0, quote) else message)
        .filter { it.startsWith("0x") || it.startsWith("0X") }
        .take(4)
        .map { parseUnsignedPrefix(it.substring(2), 16) }
    val description = if (quote >= 0) {
        message.substring(quote + 1).substringBefore('"').trim().takeIf(String::isNotEmpty)
    } else {
        null
    }

    val code = (vk or (if (up) 0x1000_0000L else 0L) or (if (shift) 0x10000L else 0L) or
        (if (control) 0x20000L else 0L) or (if (alt) 0x40000L else 0L)) and 0xFFFF_FFFFL
    val commandId = values.getOrElse(0) { 0L }
    return KeyCfgBinding(
        line = lineNumber,
        keys = keys.trim(),
        virtualKey = vk.toInt(),
        keyName = virtualKeyName(vk),
        keyUp = up,
        shift = shift,
        control = control,
        alt = alt,
        keyCode = formatHex32(code),
        commandId = formatHex32(commandId),
        data = values.drop(1).map(::formatHex32),
        commandName = KeyCommandNames.byId[commandId],
        description = description,
    )
}

private fun splitAtSpaces(text: String): List<String> =
    text.split(' ').map(String::trim).filter(String::isNotEmpty)

/** Like the 32-bit C strtoul: reads the leading digits, stops at the first other character, saturates on overflow. */
private fun parseUnsignedPrefix(text: String, radix: Int): Long {
    var value = 0L
    for (char in text) {
        val digit = Character.digit(char, radix)
        if (digit < 0) break
        value = minOf(value * radix + digit, 0x1_0000_0000L)
    }
    return minOf(value, 0xFFFF_FFFFL)
}

/** The virtual key of one lower-case key-name token, or 0. The game matches names by "contains", in this order. */
internal fun keyFromName(token: String): Long {
    if (token.isEmpty()) return 0
    if (token.length == 1 && token[0].isAsciiLetterOrDigit()) return token[0].uppercaseChar().code.toLong()
    if (token.startsWith("0x")) return parseUnsignedPrefix(token.substring(2), 16)
    if (token.all { it in '0'..'9' }) return parseUnsignedPrefix(token, 10)

    namedKeys.firstOrNull { (name, _) -> token.contains(name) }?.let { return it.second }
    punctuationKeys[token[0]]?.let { return it }
    if (token.startsWith("semicolon")) return 0xBA
    if (token[0] == 'f' && token.length > 1 && token[1] in '0'..'9') {
        return 0x6F + parseUnsignedPrefix(token.substring(1), 10)
    }
    val pad = token.indexOf("numpad")
    if (pad >= 0 && pad + 6 < token.length) {
        val char = token[pad + 6]
        if (char in '0'..'9') return 0x60L + (char - '0')
        numpadKeys[char]?.let { return it }
    }
    return 0
}

private fun Char.isAsciiLetterOrDigit(): Boolean = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

private val namedKeys = listOf(
    "numlock" to 0x90L, "capslock" to 0x14L, "scrolllock" to 0x91L, "back" to 0x08L, "tab" to 0x09L,
    "return" to 0x0DL, "enter" to 0x0DL, "pause" to 0x13L, "break" to 0x03L, "cancel" to 0x03L, "esc" to 0x1BL,
    "space" to 0x20L, "pageup" to 0x21L, "pagedown" to 0x22L, "end" to 0x23L, "home" to 0x24L, "left" to 0x25L,
    "up" to 0x26L, "right" to 0x27L, "down" to 0x28L, "printscreen" to 0x2CL, "insert" to 0x2DL,
    "delete" to 0x2EL, "help" to 0x2FL,
)

private val punctuationKeys = mapOf(
    '`' to 0xC0L, '~' to 0xC0L, '-' to 0xBDL, '_' to 0xBDL, '=' to 0xBBL, '+' to 0xBBL, '[' to 0xDBL, '{' to 0xDBL,
    ']' to 0xDDL, '}' to 0xDDL, '\\' to 0xDCL, '|' to 0xDCL, ';' to 0xBAL, ':' to 0xBAL, '\'' to 0xDEL, '"' to 0xDEL,
    ',' to 0xBCL, '<' to 0xBCL, '.' to 0xBEL, '>' to 0xBEL, '/' to 0xBFL, '?' to 0xBFL,
)

private val numpadKeys = mapOf('*' to 0x6AL, '+' to 0x6BL, '-' to 0x6DL, '.' to 0x6EL, '/' to 0x6FL)

/** Windows virtual-key names, so that the reader sees which key the game binds after its name quirks. */
private fun virtualKeyName(vk: Long): String? = when (vk) {
    in 0x30L..0x39L, in 0x41L..0x5AL -> vk.toInt().toChar().toString()
    in 0x60L..0x69L -> "Numpad${vk - 0x60}"
    in 0x70L..0x87L -> "F${vk - 0x6F}"
    else -> virtualKeyNames[vk]
}

private val virtualKeyNames = mapOf(
    0x03L to "Break", 0x08L to "Backspace", 0x09L to "Tab", 0x0DL to "Enter", 0x10L to "Shift", 0x11L to "Control",
    0x12L to "Alt", 0x13L to "Pause", 0x14L to "CapsLock", 0x1BL to "Escape", 0x20L to "Space", 0x21L to "PageUp",
    0x22L to "PageDown", 0x23L to "End", 0x24L to "Home", 0x25L to "Left", 0x26L to "Up", 0x27L to "Right",
    0x28L to "Down", 0x2CL to "PrintScreen", 0x2DL to "Insert", 0x2EL to "Delete", 0x2FL to "Help",
    0x6AL to "Numpad*", 0x6BL to "Numpad+", 0x6DL to "Numpad-", 0x6EL to "Numpad.", 0x6FL to "Numpad/",
    0x90L to "NumLock", 0x91L to "ScrollLock", 0xBAL to ";", 0xBBL to "=", 0xBCL to ",", 0xBDL to "-", 0xBEL to ".",
    0xBFL to "/", 0xC0L to "`", 0xDBL to "[", 0xDCL to "\\", 0xDDL to "]", 0xDEL to "'",
)
