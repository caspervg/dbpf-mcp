package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.semantics.formatHex32

/*
 * NAM network rules: RUL0 puzzle pieces, RUL1 intersection solutions and RUL2 overrides.
 *
 * RUL0 is resolved the way the game loads it, as ported in SC4PIM-X (SC4NetworkRules.py, after
 * nam-dll Rul0Parser.h). Sections sort by lower-case name and the first section of a name wins.
 * Keys apply in file order. CopyFrom only copies a piece that is already built, so the source must
 * sort earlier. CellLayout and CheckType apply at the end of the section, after the transforms.
 * Piece and OneWayDir follow the transforms as in DBPFKit.
 *
 * The output is text close to the RUL files themselves. A RUL2 line as JSON fields is about five
 * times its text size, and the NAM controller has close to a million of them.
 */
internal object RulIds {
    const val TYPE = 0x0A5BCF4BL
    const val GROUP = 0xAA5BCF57L
    const val RUL0 = 0x10000000L
    const val RUL1 = 0x10000001L
    const val RUL2 = 0x10000002L
}

private val RUL_NETWORKS = listOf(
    "road", "rail", "highway", "street", "pipe", "powerline", "avenue",
    "subway", "lightrail", "monorail", "onewayroad", "dirtroad", "groundhighway",
)
private val ONE_WAY_DIRS = listOf("W", "NW", "N", "NE", "E", "SE", "S", "SW")
private const val FLIP = 0x80
private const val RUL0_PREFIX = "highwayintersectioninfo_"

/** Game number parsing: 0x-prefixed hex, otherwise the leading decimal digits. */
internal fun rulNum(text: String): Long {
    val t = text.trim()
    if (t.startsWith("0x", ignoreCase = true)) return hexDigits(t.drop(2))
    return Regex("^-?\\d+").find(t)?.value?.toLongOrNull() ?: 0
}

private fun hexDigits(text: String): Long {
    val digits = text.trim().takeWhile { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.take(8)
    return if (digits.isEmpty()) 0 else digits.toLong(16)
}

private fun rulHex(text: String): Long = hexDigits(text.trim().removePrefix("0x").removePrefix("0X"))

internal fun hex(value: Long): String = "0x" + formatHex32(value)

private data class RulLine(val number: Int, val text: String)

private fun rulLines(text: String): Sequence<RulLine> =
    text.lineSequence().mapIndexed { i, line -> RulLine(i + 1, line.trimEnd('\r')) }

private fun stripComment(value: String): String = value.substringBefore(';').trim()

// Orientation of a tile or model: rotation 0-3, plus FLIP when mirrored. A flipped tile turns the other way.
private fun turn(rotflip: Int, quarterTurns: Int): Int {
    val step = if (rotflip and FLIP != 0) -1 else 1
    return ((rotflip + step * quarterTurns) and 3) or (rotflip and FLIP)
}

private fun transposeRotflip(rotflip: Int): Int =
    if (rotflip and FLIP != 0) (rotflip - 1) and 3 else ((rotflip + 1) and 3) or FLIP

// Edge flags hold one byte per side: W in the low byte, then N, E, S. A clockwise turn moves W to N.
private fun rotateEdges(edges: Long, quarterTurns: Int): Long {
    val n = (quarterTurns and 3) * 8
    return if (n == 0) edges else ((edges shl n) or (edges ushr (32 - n))) and 0xFFFFFFFFL
}

private fun transposeEdges(edges: Long): Long {
    val b = (0 until 4).map { (edges shr (8 * it)) and 0xFF }
    return b[1] or (b[0] shl 8) or (b[3] shl 16) or (b[2] shl 24)
}

// Transpose mirrors over the NW-SE diagonal: W and N swap, E and S swap, NW and SE stay.
private fun transposeOneWayDir(dir: Int): Int = when (dir) {
    0 -> 2
    2 -> 0
    3 -> 7
    7 -> 3
    4 -> 6
    6 -> 4
    else -> dir
}

internal class CheckNet(val name: String, var edges: Long, var mask: Long = 0xFFFFFFFFL)

internal class CheckType(val nets: List<CheckNet>, val check: Boolean, val optional: Boolean) {
    val occupied: Boolean get() = !(check || optional)
    fun copy() = CheckType(nets.map { CheckNet(it.name, it.edges, it.mask) }, check, optional)
}

private fun parseCheckType(value: String): Pair<Char, CheckType>? {
    val symbol = value.firstOrNull() ?: return null
    val rest = if ('-' in value) value.substringAfter('-') else ""
    val tokens = rest.replace(",", " , ").replace(":", " : ").split(Regex("\\s+")).filter { it.isNotEmpty() }
    val nets = mutableListOf<CheckNet>()
    var check = false
    var optional = false
    var i = 0
    while (i < tokens.size) {
        val tok = tokens[i].lowercase()
        if (tok == "check") {
            check = true
        } else if (tok == "optional") {
            optional = true
        } else if (i + 2 < tokens.size && tokens[i + 1] == ":") {
            val net = CheckNet(RUL_NETWORKS.firstOrNull { it == tok } ?: tokens[i], rulHex(tokens[i + 2]))
            i += 2
            if (i + 2 < tokens.size && tokens[i + 1] == ",") {
                net.mask = rulHex(tokens[i + 2])
                i += 2
            }
            nets += net
        }
        i += 1
    }
    return symbol to CheckType(nets, check, optional)
}

internal data class PieceModel(val x: Double, val y: Double, val rotflip: Int, val model: Long)

internal class Rul0Rule(val id: Long, val line: Int) {
    var cells = mapOf<Pair<Int, Int>, Pair<Int, Int>>() // (x, z) -> (tile offset, rotflip)
    var symbols = mapOf<Pair<Int, Int>, Char>()
    var checkTypes = linkedMapOf<Char, CheckType>()
    val values = linkedMapOf<String, String>() // other keys, as written
    var piece: PieceModel? = null
    var oneWayDir: Int? = null
    val transforms = mutableListOf<String>()

    fun cloneAs(id: Long, line: Int): Rul0Rule = Rul0Rule(id, line).also { r ->
        r.cells = cells
        r.symbols = symbols
        r.checkTypes = LinkedHashMap(checkTypes.mapValues { it.value.copy() })
        r.values.putAll(values)
        r.piece = piece
        r.oneWayDir = oneWayDir
    }

    fun rotate(quarterTurns: Int) {
        repeat(quarterTurns and 3) {
            cells = cells.entries.associate { (k, v) -> (-k.second to k.first) to (v.first to turn(v.second, 1)) }
            symbols = symbols.entries.associate { (k, v) -> (-k.second to k.first) to v }
            piece = piece?.let { PieceModel(0.0 - it.y, it.x, turn(it.rotflip, 1), it.model) }
        }
        oneWayDir = oneWayDir?.let { if (it < 8) (it + 2 * (quarterTurns and 3)) % 8 else it }
        checkTypes.values.flatMap { it.nets }.forEach {
            it.edges = rotateEdges(it.edges, quarterTurns)
            it.mask = rotateEdges(it.mask, quarterTurns)
        }
    }

    fun transpose() {
        cells = cells.entries.associate { (k, v) -> (k.second to k.first) to (v.first to transposeRotflip(v.second)) }
        symbols = symbols.entries.associate { (k, v) -> (k.second to k.first) to v }
        piece = piece?.let { PieceModel(it.y, it.x, transposeRotflip(it.rotflip), it.model) }
        oneWayDir = oneWayDir?.let(::transposeOneWayDir)
        checkTypes.values.flatMap { it.nets }.forEach {
            it.edges = transposeEdges(it.edges)
            it.mask = transposeEdges(it.mask)
        }
    }

    fun translate(dx: Int, dz: Int) {
        cells = cells.entries.associate { (k, v) -> (k.first + dx to k.second + dz) to v }
        symbols = symbols.entries.associate { (k, v) -> (k.first + dx to k.second + dz) to v }
    }

    fun setLayout(lines: List<String>) {
        val occupied = mutableListOf<Pair<Int, Int>>()
        val found = mutableMapOf<Pair<Int, Int>, Char>()
        var cx = 0
        var cz = 0
        lines.forEachIndexed { z, line ->
            line.forEachIndexed { x, ch ->
                when {
                    ch == '<' -> cz = z
                    ch == '^' -> cx = x
                    ch == '+' -> occupied += x to z
                    ch.isLetterOrDigit() && ch in checkTypes -> {
                        found[x to z] = ch
                        if (checkTypes.getValue(ch).occupied) occupied += x to z
                    }
                }
            }
        }
        val minX = occupied.minOfOrNull { it.first } ?: 0
        val minZ = occupied.minOfOrNull { it.second } ?: 0
        cells = occupied.associate { (x, z) -> (x - cx to z - cz) to ((0x100 * (x - minX) + 0x10 * (z - minZ)) to 0) }
        symbols = found.entries.associate { (k, v) -> (k.first - cx to k.second - cz) to v }
    }

    fun tileId(offset: Int): Long? = values["autotilebase"]?.let { rulNum(it) + offset }

    /** IDs this piece refers to, with what they are, for search. */
    fun ids(): List<Pair<Long, String>> = buildList {
        add(id to "piece ID")
        piece?.let { add(it.model to "Piece model") }
        for (key in listOf("autotilebase", "autopathbase", "placequeryid", "convertqueryid")) {
            values[key]?.let { add(rulNum(it) to key) }
        }
        cells.forEach { (pos, cell) -> tileId(cell.first)?.let { add(it to "tile at ${pos.first},${pos.second}") } }
    }
}

private class Section(val line: Int, val items: MutableList<Pair<String, String>>)

/** INI sections by lower-case name. The first section of a name wins, as in the game. */
private fun iniSections(text: String): Pair<Map<String, Section>, Map<String, List<Int>>> {
    val sections = linkedMapOf<String, Section>()
    val duplicates = linkedMapOf<String, MutableList<Int>>()
    // Keys before the first header: NAM source files put Ordering keys there.
    var current: Section? = Section(0, mutableListOf()).also { sections[""] = it }
    for ((number, raw) in rulLines(text)) {
        val line = raw.trimStart()
        if (line.isEmpty() || line[0] == ';') continue
        if (line[0] == '[') {
            val close = line.indexOf(']', 1)
            current = null
            if (close >= 2) {
                val name = line.substring(1, close).lowercase()
                if (name in sections) {
                    duplicates.getOrPut(name) { mutableListOf(sections.getValue(name).line) } += number
                } else {
                    current = Section(number, mutableListOf()).also { sections[name] = it }
                }
            }
            continue
        }
        if (current == null || '=' !in line) continue
        val key = line.substringBefore('=').trim().lowercase()
        val value = line.substringAfter('=').trim()
        if (key.isNotEmpty() && value.isNotEmpty()) current.items += key to value
    }
    return sections to duplicates
}

private fun idList(value: String): List<Long> =
    stripComment(value).split(',').mapNotNull { token ->
        token.trim().removePrefix("0x").removePrefix("0X")
            .takeIf { it.matches(Regex("[0-9a-fA-F]{1,8}")) }?.toLong(16)
    }

private fun sectionId(name: String): Long = rulNum("0x" + name.removePrefix(RUL0_PREFIX).removePrefix("0x"))

private val KEY_NAMES = mapOf(
    "autotilebase" to "AutoTileBase", "autopathbase" to "AutoPathBase", "placequeryid" to "PlaceQueryID",
    "convertqueryid" to "ConvertQueryID", "costs" to "Costs", "autoplace" to "AutoPlace",
    "previeweffect" to "PreviewEffect", "replacementintersection" to "ReplacementIntersection",
    "handleoffset" to "HandleOffset", "stepoffsets" to "StepOffsets",
)

internal class Rul0(
    private val rules: Map<Long, Rul0Rule>,
    /** Section IDs that occur more than once, with the line of each. The first one is used. */
    val duplicates: List<Pair<Long, List<Int>>>,
    private val groups: List<Pair<List<Long>, List<List<Long>>>>,
) {
    val pieceCount: Int get() = rules.size

    fun has(id: Long): Boolean = id in rules

    /** The resolved piece as text in RUL0 notation, or null when there is no piece with this ID. */
    fun render(id: Long): List<String>? {
        val rule = rules[id] ?: return null
        val out = mutableListOf("[HighwayIntersectionInfo_${hex(id)}] line ${rule.line}")
        if (rule.transforms.isNotEmpty()) out += "Resolved from: " + rule.transforms.joinToString(", ")
        rule.piece?.let {
            out += "Piece = ${it.x}, ${it.y}, ${it.rotflip and 3}, ${if (it.rotflip and FLIP != 0) 1 else 0}, ${hex(it.model)}"
        }
        rule.values["previeweffect"]?.let { out += "PreviewEffect = $it" }
        out += renderGrid(rule)
        rule.checkTypes.forEach { (symbol, ct) ->
            val nets = ct.nets.joinToString(" ") { n ->
                "${n.name}: ${hex(n.edges)}" + if (n.mask != 0xFFFFFFFFL) ",${hex(n.mask)}" else ""
            }
            out += "CheckType = $symbol - $nets" + (if (ct.check) " check" else "") + (if (ct.optional) " optional" else "")
        }
        val tiles = rule.cells.entries.sortedWith(compareBy({ it.key.second }, { it.key.first })).map { (pos, cell) ->
            val id = rule.tileId(cell.first)?.let(::hex) ?: "+${hex(cell.first.toLong())}"
            "(${pos.first},${pos.second}) $id rot ${cell.second and 3}" + if (cell.second and FLIP != 0) " flip" else ""
        }
        if (tiles.isNotEmpty()) out += "Tiles: " + tiles.joinToString("; ")
        val keys = rule.values.filterKeys { it != "previeweffect" }.map { (k, v) -> "${KEY_NAMES[k] ?: k} = $v" } +
            listOfNotNull(rule.oneWayDir?.let { "OneWayDir = $it (${ONE_WAY_DIRS.getOrNull(it) ?: "?"})" })
        if (keys.isNotEmpty()) out += keys.joinToString("; ")
        groups.firstOrNull { (ring, adds) -> id in ring || adds.any { id in it } }?.let { (ring, adds) ->
            if (ring.isNotEmpty()) out += "RotationRing: " + capped(ring)
            // A piece in a ring shows the group's first AddTypes lines. A piece in an AddTypes line shows that line.
            val shown = if (id in ring) adds else adds.filter { id in it }
            shown.take(4).forEach { out += "AddTypes: " + capped(it) }
            if (shown.size > 4) out += "(${shown.size - 4} more AddTypes lines in this group)"
        }
        return out
    }

    /** Pieces that refer to [id], one line each. */
    fun search(id: Long): List<String> = rules.values.mapNotNull { rule ->
        val what = rule.ids().filter { it.first == id }.map { it.second }.distinct()
        if (what.isEmpty()) null else "L${rule.line} [HighwayIntersectionInfo_${hex(rule.id)}] " + what.joinToString(", ")
    }

    private fun capped(ids: List<Long>, max: Int = 16): String =
        ids.take(max).joinToString(", ") { hex(it) } + if (ids.size > max) " (${ids.size - max} more)" else ""

    // The resolved layout in CellLayout notation: '<' marks the row and '^' the column of cell 0,0.
    private fun renderGrid(rule: Rul0Rule): List<String> {
        val positions = rule.cells.keys + rule.symbols.keys + (0 to 0)
        val xs = positions.minOf { it.first }..positions.maxOf { it.first }
        val zs = positions.minOf { it.second }..positions.maxOf { it.second }
        val rows = zs.map { z ->
            val row = xs.joinToString("") { x ->
                (rule.symbols[x to z] ?: if ((x to z) in rule.cells) '+' else '.').toString()
            }
            "CellLayout = $row" + if (z == 0) "<" else ""
        }
        return rows + ("CellLayout = " + xs.joinToString("") { if (it == 0) "^" else "." })
    }
}

internal fun parseRul0(text: String): Rul0 {
    val (sections, duplicateNames) = iniSections(text)
    val rules = linkedMapOf<Long, Rul0Rule>()
    for (name in sections.keys.sorted()) {
        if (!name.startsWith(RUL0_PREFIX)) continue
        val section = sections.getValue(name)
        val id = sectionId(name)
        var rule = Rul0Rule(id, section.line)
        val layout = mutableListOf<String>()
        val checks = mutableListOf<String>()
        for ((key, rawValue) in section.items) {
            val value = if (key == "celllayout") rawValue.substringBefore(';').trim() else stripComment(rawValue)
            when {
                key == "copyfrom" -> {
                    val source = rules[rulNum(value)]
                    if (source != null) {
                        rule = source.cloneAs(id, section.line)
                        rule.transforms += "CopyFrom ${hex(source.id)}"
                    } else {
                        rule.transforms += "CopyFrom ${hex(rulNum(value))} ignored (no piece with that ID sorts earlier)"
                    }
                }
                key == "rotate" -> rulNum(value).toInt().let { rule.rotate(it); rule.transforms += "Rotate $it" }
                key == "transpose" -> if (rulNum(value) != 0L) {
                    rule.transpose()
                    rule.transforms += "Transpose"
                }
                key == "translate" -> value.split(',').takeIf { it.size >= 2 }?.let {
                    rule.translate(rulNum(it[0]).toInt(), rulNum(it[1]).toInt())
                    rule.transforms += "Translate ${rulNum(it[0])}, ${rulNum(it[1])}"
                }
                key == "celllayout" -> layout += value
                key == "conslayout" -> Unit
                key == "checktype" -> checks += value
                key == "piece" -> value.split(',').takeIf { it.size >= 5 }?.let { p ->
                    val flip = if (rulNum(p[3]) != 0L) FLIP else 0
                    rule.piece = PieceModel(
                        p[0].trim().toDoubleOrNull() ?: 0.0,
                        p[1].trim().toDoubleOrNull() ?: 0.0,
                        (rulNum(p[2]).toInt() and 3) or flip,
                        rulNum(p[4]),
                    )
                }
                key == "onewaydir" -> rule.oneWayDir = rulNum(value).toInt()
                key.startsWith("replacementintersection") -> rule.values["replacementintersection"] = value
                else -> rule.values[key] = value
            }
        }
        if (checks.isNotEmpty()) {
            val parsed = checks.mapNotNull(::parseCheckType).toMap(LinkedHashMap())
            if (layout.isNotEmpty()) rule.checkTypes = parsed else rule.checkTypes.putAll(parsed)
        }
        if (layout.isNotEmpty()) rule.setLayout(layout)
        rules[id] = rule
    }

    // Each RotationRing starts a group (Home/End in game). The AddTypes after it (Tab) belong to it.
    val groups = mutableListOf<Pair<MutableList<Long>, MutableList<List<Long>>>>()
    for ((key, value) in sections[""]?.items.orEmpty() + sections["ordering"]?.items.orEmpty()) {
        when (key) {
            "rotationring" -> groups += idList(value).toMutableList() to mutableListOf()
            "addtypes" -> {
                if (groups.isEmpty()) groups += mutableListOf<Long>() to mutableListOf()
                groups.last().second += idList(value)
            }
        }
    }
    val duplicates = duplicateNames.filterKeys { it.startsWith(RUL0_PREFIX) }.map { (name, lines) -> sectionId(name) to lines }
    return Rul0(rules, duplicates, groups)
}

internal data class RulTile(val id: Long, val rotation: Int, val flipped: Boolean) {
    /** The same tile after a 180-degree turn. Tile 0 (no tile) has no orientation. */
    fun turned() = if (id == 0L) this else copy(rotation = (rotation + 2) and 3)

    fun sortKey(): Long = (id shl 3) or (rotation.toLong() shl 1) or (if (flipped) 1L else 0L)
}

/** One line of RUL1 or RUL2. [text] is the line as written in the file. */
internal class RulRuleLine(
    val line: Int,
    /** RUL1: the section. RUL2: the NAM source file, from the `;### next file:` markers. */
    val context: String?,
    val text: String,
    val tiles: List<RulTile>,
) {
    fun render(): String = "L$line " + (context?.let { "[$it] " } ?: "") + text
}

/** RUL1: `[<Net1><Net2>IntersectionSolutions]` sections of `key=edges1,edges2,tile,rot,flip` lines. */
internal fun parseRul1(text: String): Sequence<RulRuleLine> = sequence {
    var section: String? = null
    for ((number, raw) in rulLines(text)) {
        val line = raw.trim()
        if (line.isEmpty() || line[0] == ';') continue
        if (line[0] == '[') {
            section = line.substring(1).substringBefore(']')
            continue
        }
        val current = section ?: continue
        if ('=' !in line || !current.endsWith("IntersectionSolutions", ignoreCase = true)) continue
        val f = stripComment(line.substringAfter('=')).split(',')
        if (f.size < 5) continue
        val tile = RulTile(rulNum(f[2]), rulNum(f[3]).toInt() and 3, rulNum(f[4]) != 0L)
        yield(RulRuleLine(number, current, line, listOf(tile)))
    }
}

/**
 * RUL2: `[RuleOverrides]` lines `ID1,rot,flip,ID2,rot,flip=ID3,rot,flip,ID4,rot,flip`. Tile 2 is east of
 * tile 1, and a line holds in all four orientations. A right side of only zeros forbids the pair.
 * A line with fewer than six fields on a side comes back with no tiles.
 */
internal fun parseRul2(text: String): Sequence<RulRuleLine> = sequence {
    var sourceFile: String? = null
    for ((number, raw) in rulLines(text)) {
        val line = raw.trim()
        if (line.isEmpty() || line[0] == '[') continue
        if (line[0] == ';') {
            if (line.startsWith(";### next file:")) {
                sourceFile = line.removePrefix(";### next file:").trim().removeSuffix("###").trim()
            }
            continue
        }
        if ('=' !in line) continue
        val match = line.substringBefore('=').split(',')
        val replace = stripComment(line.substringAfter('=')).split(',')
        if (match.size < 6 || replace.size < 6) {
            yield(RulRuleLine(number, sourceFile, line, emptyList()))
            continue
        }
        fun tile(f: List<String>, at: Int) = RulTile(rulNum(f[at]), rulNum(f[at + 1]).toInt() and 3, rulNum(f[at + 2]) != 0L)
        yield(RulRuleLine(number, sourceFile, line, listOf(tile(match, 0), tile(match, 3), tile(replace, 0), tile(replace, 3))))
    }
}

/**
 * A RUL2 pair and its 180-degree turn are one rule. This returns one spelling for both, and the
 * right side in the same spelling, so two lines for the same pair can be compared.
 */
internal fun rul2Normalized(tiles: List<RulTile>): Pair<Pair<RulTile, RulTile>, Pair<RulTile, RulTile>> {
    val (left, right, newLeft, newRight) = tiles
    val turned = right.turned() to left.turned()
    val keepAsIs = left.sortKey() < turned.first.sortKey() ||
        (left.sortKey() == turned.first.sortKey() && right.sortKey() <= turned.second.sortKey())
    return if (keepAsIs) (left to right) to (newLeft to newRight)
    else turned to (newRight.turned() to newLeft.turned())
}
