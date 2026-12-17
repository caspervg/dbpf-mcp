package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.IndexPluginsRequest
import com.github.caspervg.dbpfmcp.core.IndexPluginsResult
import com.github.caspervg.dbpfmcp.core.IndexStatusRequest
import com.github.caspervg.dbpfmcp.core.IndexStatusResult
import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.KnownEntryKind
import com.github.caspervg.dbpfmcp.core.PackageError
import com.github.caspervg.dbpfmcp.core.SearchIndexMatch
import com.github.caspervg.dbpfmcp.core.SearchIndexRequest
import com.github.caspervg.dbpfmcp.core.SearchIndexResult
import com.github.caspervg.dbpfmcp.core.Tgi
import com.github.caspervg.dbpfmcp.semantics.SC4TypeIds
import com.github.caspervg.dbpfmcp.semantics.formatHex32
import com.github.caspervg.dbpfmcp.semantics.kindForType
import io.github.memo33.scdbpf.BufferedEntry
import io.github.memo33.scdbpf.DbpfFile
import io.github.memo33.scdbpf.DbpfType
import io.github.memo33.scdbpf.DbpfProperty
import io.github.memo33.scdbpf.Exemplar
import io.github.memo33.scdbpf.RawEntry
import io.github.memo33.scdbpf.StreamedEntry
import io.github.memo33.scdbpf.Tgi as ScTgi
import io.github.memo33.scdbpf.compat.ExceptionHandler
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import scala.jdk.javaapi.CollectionConverters
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import kotlin.io.path.absolutePathString
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.name
import kotlin.io.path.readLines
import kotlin.io.path.writeLines

internal class ScdbpfPluginIndexer(
    private val cacheRoot: Path = System.getenv("DBPF_MCP_INDEX_DIR")
        ?.takeIf(String::isNotBlank)?.let(Path::of)
        ?: Path.of(System.getProperty("user.home"), ".cache", "dbpf-mcp", "indexes"),
) {
    private val handler: ExceptionHandler = io.github.memo33.scdbpf.`package`.strategy().throwExceptions()
    private val json = Json { ignoreUnknownKeys = true }

    fun indexPlugins(request: IndexPluginsRequest): IndexPluginsResult {
        val root = validateRoot(request.rootPath)
        val maxFiles = request.maxFiles
        if (maxFiles != null && maxFiles <= 0) {
            throw InputError("maxFiles must be > 0")
        }

        val allFiles = containerFiles(root)
        val files = allFiles.let { found ->
            if (maxFiles == null) found else found.take(maxFiles)
        }
        val cachePath = indexPath(root)
        val warnings = mutableListOf<String>()
        val records = mutableListOf<JsonObject>()
        val indexedFiles = mutableListOf<JsonObject>()
        val builtAt = System.currentTimeMillis()
        var skippedFiles = 0
        var entryCount = 0

        files.forEach { file ->
            try {
                val stat = Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes::class.java)
                val dbpf = DbpfFile.read(file.toFile(), handler) as DbpfFile
                val entries = CollectionConverters.asJava(dbpf.entries()).map { it as StreamedEntry }
                val fileRecords = entries.map { entry ->
                    indexRecord(root, file, stat.lastModifiedTime().toMillis(), stat.size(), entry)
                }
                records += fileRecords
                entryCount += fileRecords.size
                indexedFiles += buildJsonObject {
                    put("packagePath", file.absolutePathString())
                    put("packageMtimeMillis", stat.lastModifiedTime().toMillis())
                    put("packageSize", stat.size())
                }
            } catch (exception: Exception) {
                skippedFiles += 1
                warnings += "Skipped ${file.absolutePathString()}: ${exception.message ?: exception::class.simpleName}"
            }
        }

        cachePath.parent.createDirectories()
        val lines = buildList {
                add(
                    json.encodeToString(
                        JsonObject.serializer(),
                        buildJsonObject {
                            put("recordType", "metadata")
                            put("formatVersion", 2)
                            put("complete", files.size == allFiles.size && skippedFiles == 0)
                            putJsonArray("files") { indexedFiles.forEach(::add) }
                            put("rootPath", root.absolutePathString())
                            put("builtAtEpochMillis", builtAt)
                            put("fileCount", allFiles.size)
                            put("entryCount", entryCount)
                        },
                    )
                )
                records.forEach { add(json.encodeToString(JsonObject.serializer(), it)) }
        }
        val temporary = Files.createTempFile(cachePath.parent, cachePath.fileName.toString(), ".tmp")
        try {
            temporary.writeLines(lines)
            withIndexLock(cachePath) { Files.move(temporary, cachePath, ATOMIC_MOVE, REPLACE_EXISTING) }
        } finally {
            Files.deleteIfExists(temporary)
        }

        return IndexPluginsResult(
            rootPath = root.absolutePathString(),
            cachePath = cachePath.absolutePathString(),
            fileCount = allFiles.size,
            indexedFileCount = files.size - skippedFiles,
            entryCount = entryCount,
            skippedFileCount = skippedFiles,
            warningCount = warnings.size,
            warnings = warnings.take(50),
            builtAtEpochMillis = builtAt,
            complete = files.size == allFiles.size && skippedFiles == 0,
        )
    }

    fun indexStatus(request: IndexStatusRequest): IndexStatusResult {
        val root = validateRoot(request.rootPath)
        val cachePath = indexPath(root)
        if (!indexExists(cachePath)) {
            return IndexStatusResult(
                rootPath = root.absolutePathString(),
                cachePath = cachePath.absolutePathString(),
                exists = false,
                fileCount = 0,
                entryCount = 0,
                staleIndexedFileCount = 0,
                missingIndexedFileCount = 0,
            )
        }

        val parsed = readIndex(cachePath)
        val fileStats = parsed.files.associateBy { it.packagePath }
        val unindexed = containerFiles(root).count { it.absolutePathString() !in fileStats }
        var stale = 0
        var missing = 0
        fileStats.values.forEach { entry ->
            val file = Path.of(entry.packagePath)
            if (!Files.exists(file)) {
                missing += 1
            } else {
                val stat = Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes::class.java)
                if (stat.lastModifiedTime().toMillis() != entry.packageMtimeMillis || stat.size() != entry.packageSize) {
                    stale += 1
                }
            }
        }

        return IndexStatusResult(
            rootPath = root.absolutePathString(),
            cachePath = cachePath.absolutePathString(),
            exists = true,
            fileCount = fileStats.size,
            entryCount = parsed.entries.size,
            staleIndexedFileCount = stale,
            missingIndexedFileCount = missing,
            builtAtEpochMillis = parsed.builtAtEpochMillis,
            unindexedFileCount = unindexed,
            complete = parsed.complete && unindexed == 0 && stale == 0 && missing == 0,
        )
    }

    fun searchIndex(request: SearchIndexRequest): SearchIndexResult {
        val root = validateRoot(request.rootPath)
        val cachePath = indexPath(root)
        if (!indexExists(cachePath)) {
            throw InputError("Index not found for ${root.absolutePathString()}; call index_plugins first.")
        }
        val limit = request.limit ?: 50
        val offset = request.offset ?: 0
        if (limit !in 1..500) {
            throw InputError("limit must be between 1 and 500")
        }
        if (offset < 0) {
            throw InputError("offset must be >= 0")
        }

        val query = request.query?.trim()?.takeIf(String::isNotEmpty)?.lowercase()
        val objectClass = request.objectClass?.trim()?.takeIf(String::isNotEmpty)?.lowercase()
        val matches = readIndex(cachePath).entries.mapNotNull { entry ->
            matchEntry(entry, query, request.kindFilter, objectClass, request.propertyId)
        }

        return SearchIndexResult(
            rootPath = root.absolutePathString(),
            cachePath = cachePath.absolutePathString(),
            totalMatches = matches.size,
            offset = offset,
            limit = limit,
            matches = matches.drop(offset).take(limit),
        )
    }

    /** Indexed entries that [matches] accepts, as (package path, TGI), plus a warning when the index is stale. */
    fun indexedEntries(rootPath: String, matches: (Tgi) -> Boolean): Pair<List<Pair<String, Tgi>>, String?> {
        val root = validateRoot(rootPath)
        val cachePath = indexPath(root)
        if (!cachePath.exists()) {
            throw InputError("Index not found for ${root.absolutePathString()}; call index_plugins first.")
        }
        val status = indexStatus(IndexStatusRequest(root.absolutePathString()))
        val warning = if (status.staleIndexedFileCount > 0 || status.missingIndexedFileCount > 0) {
            "Index is stale for ${root.absolutePathString()}; call index_plugins for current results."
        } else {
            null
        }
        val entries = readIndex(cachePath).entries.filter { matches(it.tgi) }.map { it.packagePath to it.tgi }
        return entries to warning
    }

    fun findIndexedEntry(
        rootPath: String,
        tgi: Tgi,
        allowedKinds: Set<KnownEntryKind> = emptySet(),
    ): IndexedEntryLookup {
        val root = validateRoot(rootPath)
        val cachePath = indexPath(root)
        if (!indexExists(cachePath)) {
            return IndexedEntryLookup.Unavailable("Index not found for ${root.absolutePathString()}; call index_plugins first.")
        }
        val status = indexStatus(IndexStatusRequest(root.absolutePathString()))
        if (!status.complete) {
            return IndexedEntryLookup.Unavailable(
                "Index is stale or incomplete for ${root.absolutePathString()}; call index_plugins without maxFiles before resolving cross-package parents.",
            )
        }
        val entry = readIndex(cachePath).entries.firstOrNull { indexed ->
            indexed.tgi == tgi && (allowedKinds.isEmpty() || indexed.kind in allowedKinds)
        } ?: return IndexedEntryLookup.NotFound
        return IndexedEntryLookup.Found(packagePath = entry.packagePath)
    }

    private fun indexRecord(
        root: Path,
        file: Path,
        mtimeMillis: Long,
        size: Long,
        entry: StreamedEntry,
    ): JsonObject {
        val tgi = tgiToDomain(entry.tgi())
        val kind = kindForType(tgi.type)
        val hint = if (kind == KnownEntryKind.EXEMPLAR || kind == KnownEntryKind.COHORT) {
            exemplarHint(entry)
        } else {
            null
        }
        return buildJsonObject {
            put("recordType", "entry")
            put("rootPath", root.absolutePathString())
            put("packagePath", file.absolutePathString())
            put("relativePath", root.relativize(file).toString())
            put("packageMtimeMillis", mtimeMillis)
            put("packageSize", size)
            put("type", formatHex32(tgi.type))
            put("group", formatHex32(tgi.group))
            put("instance", formatHex32(tgi.instance))
            put("kind", kind.name)
            put("label", entry.tgi().label().takeIf(String::isNotBlank)?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
            put("size", entry.size().toLong())
            put("compressed", entry.isCompressed())
            if (hint != null) {
                put("exemplarName", hint.name?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
                put("exemplarType", hint.exemplarType?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
                put("objectClass", hint.objectClass)
                putJsonArray("propertyIds") {
                    hint.propertyIds.forEach { add(JsonPrimitive(formatHex32(it))) }
                }
            }
        }
    }

    private fun exemplarHint(entry: StreamedEntry): IndexedExemplarHint? = runCatching {
        val exemplar = decodeExemplarEntry(entry).content()
        val properties = CollectionConverters.asJava(exemplar.properties()).entries.associate { (id, prop) ->
            id.toLong() to prop
        }
        val name = properties[0x20L]?.let(::propertyValues)?.firstOrNull()?.jsonPrimitive?.contentOrNull
        val exemplarType = properties[0x10L]
            ?.let(::propertyValues)
            ?.firstOrNull()
            ?.jsonPrimitive
            ?.longOrNull
            ?.let(::exemplarTypeLabel)
        val propertyIds = properties.keys.sorted()
        IndexedExemplarHint(
            name = name,
            exemplarType = exemplarType,
            objectClass = objectClassFor(exemplarType, propertyIds),
            propertyIds = propertyIds,
        )
    }.getOrNull()

    @Suppress("UNCHECKED_CAST")
    private fun decodeExemplarEntry(entry: StreamedEntry): BufferedEntry<Exemplar> {
        val buffered = entry.toBufferedEntry(handler) as BufferedEntry<DbpfType>
        return buffered.convert(handler, Exemplar.converter()) as BufferedEntry<Exemplar>
    }

    private fun propertyValues(propertyList: DbpfProperty.PropertyList<*>): List<kotlinx.serialization.json.JsonElement> = when (propertyList) {
        is DbpfProperty.Single<*> -> listOf(valueToJson(propertyList.value()))
        is DbpfProperty.Multi<*> -> CollectionConverters.asJava(propertyList.values()).map(::valueToJson)
        else -> listOf(JsonPrimitive(propertyList.toString()))
    }

    private fun valueToJson(value: Any?): kotlinx.serialization.json.JsonElement = when (value) {
        null -> kotlinx.serialization.json.JsonNull
        is String -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Int -> JsonPrimitive(value.toLong())
        is Long -> JsonPrimitive(value)
        is Float -> JsonPrimitive(value.toDouble())
        is Double -> JsonPrimitive(value)
        is io.github.memo33.passera.unsigned.UInt -> JsonPrimitive(value.toLong())
        is io.github.memo33.passera.unsigned.UShort -> JsonPrimitive(value.toInt())
        is io.github.memo33.passera.unsigned.UByte -> JsonPrimitive(value.toLong())
        else -> JsonPrimitive(value.toString())
    }

    private fun matchEntry(
        entry: IndexedEntry,
        query: String?,
        kindFilter: KnownEntryKind?,
        objectClass: String?,
        propertyId: Long?,
    ): SearchIndexMatch? {
        if (kindFilter != null && entry.kind != kindFilter) return null
        if (objectClass != null && entry.objectClass?.lowercase() != objectClass) return null
        if (propertyId != null && formatHex32(propertyId) !in entry.propertyIds) return null
        val fields = buildList {
            add("packagePath" to entry.packagePath)
            add("relativePath" to entry.relativePath)
            entry.label?.let { add("label" to it) }
            entry.exemplarName?.let { add("exemplarName" to it) }
            entry.exemplarType?.let { add("exemplarType" to it) }
            entry.objectClass?.let { add("objectClass" to it) }
            add("kind" to entry.kind.name)
            add("tgi" to formatTgi(entry.tgi))
        }
        val matched = if (query == null) {
            "filter" to "Matched filters"
        } else {
            fields.firstOrNull { (_, value) -> value.lowercase().contains(query) } ?: return null
        }
        return SearchIndexMatch(
            packagePath = entry.packagePath,
            tgi = entry.tgi,
            kind = entry.kind,
            label = entry.label,
            exemplarName = entry.exemplarName,
            exemplarType = entry.exemplarType,
            objectClass = entry.objectClass,
            matchedField = matched.first,
            context = matched.second,
        )
    }

    private fun readIndex(cachePath: Path): ParsedIndex = try {
        var builtAt: Long? = null
        var complete = false
        var version: Long? = null
        val files = mutableListOf<IndexedFile>()
        val entries = mutableListOf<IndexedEntry>()
        withIndexLock(cachePath) { cachePath.readLines() }.forEach { line ->
            if (line.isBlank()) return@forEach
            val obj = json.parseToJsonElement(line).jsonObject
            when (obj.string("recordType")) {
                "metadata" -> {
                    builtAt = obj.long("builtAtEpochMillis")
                    version = obj.long("formatVersion")
                    complete = obj["complete"]?.jsonPrimitive?.booleanOrNull ?: false
                    obj["files"]?.jsonArray?.forEach { value ->
                        val file = value.jsonObject
                        files += IndexedFile(file.requiredString("packagePath"),
                            file.long("packageMtimeMillis") ?: 0L, file.long("packageSize") ?: 0L)
                    }
                }
                "entry" -> entries += IndexedEntry(
                    packagePath = obj.requiredString("packagePath"),
                    relativePath = obj.requiredString("relativePath"),
                    packageMtimeMillis = obj.long("packageMtimeMillis") ?: 0L,
                    packageSize = obj.long("packageSize") ?: 0L,
                    tgi = Tgi(
                        type = parseHex(obj.requiredString("type")),
                        group = parseHex(obj.requiredString("group")),
                        instance = parseHex(obj.requiredString("instance")),
                    ),
                    // From the type, so that an index written before a kind was renamed still loads.
                    kind = kindForType(parseHex(obj.requiredString("type"))),
                    label = obj.string("label"),
                    exemplarName = obj.string("exemplarName"),
                    exemplarType = obj.string("exemplarType"),
                    objectClass = obj.string("objectClass"),
                    propertyIds = obj["propertyIds"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                )
            }
        }
        if (version != 2L) throw PackageError("Index format is outdated; call index_plugins to rebuild it.")
        ParsedIndex(builtAt, entries, files, complete)
    } catch (exception: Exception) {
        throw PackageError("Cannot read index ${cachePath.absolutePathString()}; call index_plugins to rebuild it. ${exception.message}", exception)
    }

    private fun containerFiles(root: Path): List<Path> =
        Files.walk(root).use { stream ->
            stream
                .filter { Files.isRegularFile(it) }
                .filter { isContainerFile(it) }
                .sorted(compareBy<Path> { root.relativize(it).toString().lowercase() })
                .toList()
        }

    private fun <T> withIndexLock(cachePath: Path, action: () -> T): T = synchronized(indexIoLock) {
        FileChannel.open(cachePath.resolveSibling("${cachePath.fileName}.lock"), CREATE, WRITE).use { channel ->
            channel.lock().use { action() }
        }
    }

    private fun indexExists(cachePath: Path): Boolean =
        cachePath.parent.exists() && withIndexLock(cachePath) { cachePath.exists() }

    companion object {
        // ponytail: serialize cache IO in this JVM; use per-index monitors if contention matters.
        private val indexIoLock = Any()
    }

    private fun isContainerFile(path: Path): Boolean =
        path.name.lowercase().let {
            it.endsWith(".dat") ||
                it.endsWith(".sc4lot") ||
                it.endsWith(".sc4model") ||
                it.endsWith(".sc4desc")
        }

    private fun validateRoot(rootPath: String): Path {
        val root = Path.of(rootPath).toAbsolutePath().normalize()
        if (!root.exists()) {
            throw PackageError("Plugins root not found: ${root.absolutePathString()}")
        }
        if (!root.isDirectory()) {
            throw InputError("rootPath must be a directory; use inspect_package for single DBPF files.")
        }
        return root
    }

    private fun indexPath(root: Path): Path {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(root.absolutePathString().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return cacheRoot.resolve("$digest.jsonl")
    }

    private fun tgiToDomain(tgi: ScTgi): Tgi = Tgi(
        type = unsignedInt(tgi.tid()),
        group = unsignedInt(tgi.gid()),
        instance = unsignedInt(tgi.iid()),
    )

    private fun unsignedInt(value: Any): Long = (value as Number).toLong() and 0xFFFF_FFFFL

    private fun formatTgi(tgi: Tgi): String =
        "${formatHex32(tgi.type)}-${formatHex32(tgi.group)}-${formatHex32(tgi.instance)}"

    private fun parseHex(value: String): Long = value.toULong(16).toLong()

    private fun exemplarTypeLabel(value: Long): String? = when (value) {
        0x0000000AL -> "Lot Configuration"
        0x0000000BL -> "Network"
        0x0000001EL -> "Prop"
        0x00000021L -> "Network Lot (T21)"
        else -> null
    }

    private fun objectClassFor(exemplarType: String?, propertyIds: List<Long>): String {
        if (propertyIds.any { it in 0x88EDC900L..0x88EDCDFFL }) return "Lot"
        if (propertyIds.any { it in setOf(0xE90E25A1L, 0xE90E25A2L, 0xE90E25A3L) }) return "Transit-enabled Building"
        return exemplarType ?: "Exemplar"
    }

    private fun JsonObject.string(name: String): String? =
        this[name]?.jsonPrimitive?.contentOrNull

    /**
     * Packages that contain [tgi], from the widest existing index whose root folder contains [packageFile].
     * Returns null when no index covers the package.
     */
    fun locateInIndexes(packageFile: Path, tgi: Tgi, limit: Int = 10): EntryLocations? {
        val file = packageFile.toAbsolutePath().normalize()
        val cacheDir = indexPath(file).parent
        if (!cacheDir.isDirectory()) return null
        val index = Files.list(cacheDir).use { stream -> stream.filter { it.name.endsWith(".jsonl") }.toList() }
            .mapNotNull { index ->
                val root = runCatching {
                    index.toFile().bufferedReader().use { it.readLine() }
                        ?.let { json.parseToJsonElement(it).jsonObject.string("rootPath") }
                        ?.let { Path.of(it).normalize() }
                }.getOrNull()
                root?.takeIf { file.startsWith(it) }?.let { index to it }
            }
            .minByOrNull { (_, root) -> root.nameCount }
            ?: return null
        // A plain text match first, so only the matching lines of a large index are parsed.
        val keys = listOf(
            "\"type\":\"${formatHex32(tgi.type)}\"",
            "\"group\":\"${formatHex32(tgi.group)}\"",
            "\"instance\":\"${formatHex32(tgi.instance)}\"",
        )
        val packages = index.first.toFile().bufferedReader().useLines { lines ->
            lines.filter { line -> keys.all { it in line } }
                .mapNotNull { json.parseToJsonElement(it).jsonObject.string("packagePath") }
                .filter { Path.of(it).normalize() != file }
                .distinct()
                .toList()
        }
        return EntryLocations(index.second.absolutePathString(), packages.take(limit), packages.size)
    }

    private fun JsonObject.requiredString(name: String): String =
        string(name) ?: throw PackageError("Corrupt index entry missing $name")

    private fun JsonObject.long(name: String): Long? =
        this[name]?.jsonPrimitive?.longOrNull
}

private data class IndexedExemplarHint(
    val name: String?,
    val exemplarType: String?,
    val objectClass: String,
    val propertyIds: List<Long>,
)

internal data class EntryLocations(
    val rootPath: String,
    val packagePaths: List<String>,
    val totalPackages: Int,
)

/** "Entry not found" message. When an index covers the package, it names the packages that do have the entry. */
internal fun entryNotFoundMessage(indexer: ScdbpfPluginIndexer, packageFile: File, tgi: Tgi): String {
    val base = "Entry $tgi is not in ${packageFile.absolutePath}."
    val found = runCatching { indexer.locateInIndexes(packageFile.toPath(), tgi) }.getOrNull() ?: return base
    if (found.packagePaths.isEmpty()) {
        return "$base The index of ${found.rootPath} has no other package with this entry."
    }
    val more = if (found.totalPackages > found.packagePaths.size) " (${found.totalPackages} in total)" else ""
    return "$base The index of ${found.rootPath} has it in$more: ${found.packagePaths.joinToString(", ")}"
}

internal sealed interface IndexedEntryLookup {
    data class Found(val packagePath: String) : IndexedEntryLookup
    data class Unavailable(val warning: String) : IndexedEntryLookup
    data object NotFound : IndexedEntryLookup
}

private data class IndexedEntry(
    val packagePath: String,
    val relativePath: String,
    val packageMtimeMillis: Long,
    val packageSize: Long,
    val tgi: Tgi,
    val kind: KnownEntryKind,
    val label: String?,
    val exemplarName: String?,
    val exemplarType: String?,
    val objectClass: String?,
    val propertyIds: List<String>,
)

private data class ParsedIndex(
    val builtAtEpochMillis: Long?,
    val entries: List<IndexedEntry>,
    val files: List<IndexedFile>,
    val complete: Boolean,
)

private data class IndexedFile(val packagePath: String, val packageMtimeMillis: Long, val packageSize: Long)
