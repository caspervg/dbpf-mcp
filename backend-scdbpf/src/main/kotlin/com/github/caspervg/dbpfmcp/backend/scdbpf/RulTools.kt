package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.CheckRul2Request
import com.github.caspervg.dbpfmcp.core.CheckRul2Result
import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.PackageError
import com.github.caspervg.dbpfmcp.core.ReadRul0Request
import com.github.caspervg.dbpfmcp.core.ReadRul0Result
import com.github.caspervg.dbpfmcp.core.ReadRulLinesRequest
import com.github.caspervg.dbpfmcp.core.ReadRulLinesResult
import com.github.caspervg.dbpfmcp.core.RulSearchHits
import com.github.caspervg.dbpfmcp.core.SearchRulRequest
import com.github.caspervg.dbpfmcp.core.SearchRulResult
import com.github.caspervg.dbpfmcp.core.Tgi
import java.io.File

/**
 * The RUL tools. [readEntryText] reads one entry of a DBPF package as bytes, with QFS removed.
 * RUL files are Latin-1 text.
 */
internal class RulTools(
    private val pluginIndexer: ScdbpfPluginIndexer,
    private val readEntryText: (path: String, tgi: Tgi) -> ByteArray,
) {
    private class Source(val path: String, val tgi: Tgi?, val text: String)

    private fun load(path: String, tgi: Tgi?, defaultInstance: Long): Source {
        val file = File(path).absoluteFile
        if (!file.isFile) throw PackageError("File not found: ${file.path}")
        val magic = file.inputStream().use { it.readNBytes(4) }
        if (!magic.contentEquals("DBPF".toByteArray())) {
            return Source(file.path, null, file.readText(Charsets.ISO_8859_1))
        }
        val entryTgi = tgi ?: Tgi(RulIds.TYPE, RulIds.GROUP, defaultInstance)
        return Source(file.path, entryTgi, String(readEntryText(file.path, entryTgi), Charsets.ISO_8859_1))
    }

    fun readRul0(request: ReadRul0Request): ReadRul0Result {
        if (request.ids.isEmpty() || request.ids.size > 20) {
            throw InputError("Give 1 to 20 piece IDs. Use search_rul to find the IDs.")
        }
        val source = load(request.path, request.tgi, RulIds.RUL0)
        val rul0 = parseRul0(source.text)
        return ReadRul0Result(
            path = source.path,
            tgi = source.tgi?.toString(),
            pieceCount = rul0.pieceCount,
            pieces = request.ids.mapNotNull(rul0::render),
            notFound = request.ids.filterNot(rul0::has).map(::hex),
            duplicateSectionCount = rul0.duplicates.size,
            duplicateSections = rul0.duplicates.take(10).map { (id, lines) -> "${hex(id)} at lines ${lines.joinToString(", ")}" },
        )
    }

    fun readRul1(request: ReadRulLinesRequest): ReadRulLinesResult {
        val source = load(request.path, request.tgi, RulIds.RUL1)
        return readLines(source, parseRul1(source.text), request) { line ->
            request.section == null || line.context.orEmpty().contains(request.section!!, ignoreCase = true)
        }
    }

    fun readRul2(request: ReadRulLinesRequest): ReadRulLinesResult {
        val source = load(request.path, request.tgi, RulIds.RUL2)
        return readLines(source, parseRul2(source.text), request) { true }
    }

    private fun readLines(
        source: Source,
        lines: Sequence<RulRuleLine>,
        request: ReadRulLinesRequest,
        accept: (RulRuleLine) -> Boolean,
    ): ReadRulLinesResult {
        checkPage(request.offset, request.limit, 1000)
        var ruleCount = 0
        var matches = 0
        val page = mutableListOf<String>()
        val malformed = mutableListOf<String>()
        var malformedCount = 0
        for (line in lines) {
            if (line.tiles.isEmpty()) {
                malformedCount++
                if (malformed.size < 10) malformed += line.render()
                continue
            }
            ruleCount++
            if (!accept(line) || (request.tileId != null && line.tiles.none { it.id == request.tileId })) continue
            if (matches >= request.offset && page.size < request.limit) page += line.render()
            matches++
        }
        return ReadRulLinesResult(
            path = source.path,
            tgi = source.tgi?.toString(),
            ruleCount = ruleCount,
            totalMatches = matches,
            offset = request.offset,
            limit = request.limit,
            lines = page,
            malformedLineCount = malformedCount,
            malformedLines = malformed,
        )
    }

    private class Group(val newLeft: Long, val newRight: Long, val firstLine: Int) {
        val lines = mutableListOf(firstLine)
        var sameResult = true
    }

    fun checkRul2(request: CheckRul2Request): CheckRul2Result {
        checkPage(request.offset, request.limit, 200)
        val source = load(request.path, request.tgi, RulIds.RUL2)
        // Tiles packed in Longs: the full file has close to a million lines.
        val groups = HashMap<Pair<Long, Long>, Group>()
        var ruleCount = 0
        var malformedCount = 0
        val malformed = mutableListOf<String>()
        for (line in parseRul2(source.text)) {
            if (line.tiles.isEmpty()) {
                malformedCount++
                if (malformed.size < 10) malformed += line.render()
                continue
            }
            ruleCount++
            val (pair, result) = rul2Normalized(line.tiles)
            val key = pair.first.sortKey() to pair.second.sortKey()
            val group = groups[key]
            if (group == null) {
                groups[key] = Group(result.first.sortKey(), result.second.sortKey(), line.line)
            } else {
                group.lines += line.line
                if (group.newLeft != result.first.sortKey() || group.newRight != result.second.sortKey()) {
                    group.sameResult = false
                }
            }
        }
        val repeated = groups.values.filter { it.lines.size > 1 }
        val listed = repeated.filter { !it.sameResult || request.includeSameResult }
            .sortedBy { it.firstLine }
            .drop(request.offset)
            .take(request.limit)
        val wanted = listed.flatMap { it.lines }.toHashSet()
        val text = parseRul2(source.text).filter { it.line in wanted }.associate { it.line to it.render() }
        return CheckRul2Result(
            path = source.path,
            tgi = source.tgi?.toString(),
            ruleCount = ruleCount,
            conflictCount = repeated.count { !it.sameResult },
            sameResultCount = repeated.count { it.sameResult },
            offset = request.offset,
            limit = request.limit,
            groups = listed.map { group ->
                listOf("${group.lines.size} lines, " + if (group.sameResult) "same result" else "different results") +
                    group.lines.mapNotNull { text[it] }
            },
            malformedLineCount = malformedCount,
            malformedLines = malformed,
            note = "Lines for the same tile pair are grouped, also when one is written as the 180-degree turn of " +
                "the other. Which line the game uses is not checked here.",
        )
    }

    fun searchRul(request: SearchRulRequest): SearchRulResult {
        if ((request.path == null) == (request.rootPath == null)) throw InputError("Give either path or rootPath")
        checkPage(0, request.limitPerSource, 200)
        val warnings = mutableListOf<String>()
        val targets: List<Triple<String, Tgi?, String>> = if (request.path != null) {
            val file = File(request.path!!).absoluteFile
            if (!file.isFile) throw PackageError("File not found: ${file.path}")
            val isDbpf = file.inputStream().use { it.readNBytes(4) }.contentEquals("DBPF".toByteArray())
            if (isDbpf) {
                STANDARD.map { (instance, kind) -> Triple(file.path, Tgi(RulIds.TYPE, RulIds.GROUP, instance), kind) }
            } else {
                val kind = guessKind(file.readText(Charsets.ISO_8859_1))
                    ?: throw InputError("${file.path} is not a DBPF package and does not look like RUL0, RUL1 or RUL2 text")
                listOf(Triple(file.path, null, kind))
            }
        } else {
            val (entries, warning) = pluginIndexer.indexedEntries(request.rootPath!!) { tgi ->
                tgi.type == RulIds.TYPE && tgi.group == RulIds.GROUP && STANDARD.containsKey(tgi.instance)
            }
            warning?.let { warnings += it }
            entries.map { (path, tgi) -> Triple(path, tgi, STANDARD.getValue(tgi.instance)) }
        }
        val sources = targets.mapNotNull { (path, tgi, kind) ->
            val text = try {
                if (tgi == null) File(path).readText(Charsets.ISO_8859_1) else String(readEntryText(path, tgi), Charsets.ISO_8859_1)
            } catch (exception: PackageError) {
                if (request.path == null) warnings += exception.message.orEmpty()
                return@mapNotNull null
            }
            val hits = when (kind) {
                "RUL0" -> parseRul0(text).search(request.id)
                "RUL1" -> parseRul1(text).filter { l -> l.tiles.any { it.id == request.id } }.map { it.render() }.toList()
                else -> parseRul2(text).filter { l -> l.tiles.any { it.id == request.id } }.map { it.render() }.toList()
            }
            if (hits.isEmpty()) null else RulSearchHits(path, tgi?.toString(), kind, hits.size, hits.take(request.limitPerSource))
        }
        return SearchRulResult(hex(request.id), sources, warnings)
    }

    private fun guessKind(text: String): String? = when {
        text.contains("[HighwayIntersectionInfo", ignoreCase = true) -> "RUL0"
        text.contains("IntersectionSolutions]", ignoreCase = true) -> "RUL1"
        text.contains("[RuleOverrides]", ignoreCase = true) -> "RUL2"
        else -> null
    }

    private fun checkPage(offset: Int, limit: Int, max: Int) {
        if (offset < 0) throw InputError("offset must be >= 0")
        if (limit !in 1..max) throw InputError("limit must be between 1 and $max")
    }

    private companion object {
        val STANDARD = mapOf(RulIds.RUL0 to "RUL0", RulIds.RUL1 to "RUL1", RulIds.RUL2 to "RUL2")
    }
}
