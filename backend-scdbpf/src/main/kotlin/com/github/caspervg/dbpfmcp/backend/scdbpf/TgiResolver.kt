package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.ExemplarPatchRef
import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.PackageError
import com.github.caspervg.dbpfmcp.core.PatchedProperty
import com.github.caspervg.dbpfmcp.core.ResolveTgiRequest
import com.github.caspervg.dbpfmcp.core.ResolveTgiResult
import com.github.caspervg.dbpfmcp.core.Tgi
import com.github.caspervg.dbpfmcp.core.TgiCopy
import com.github.caspervg.dbpfmcp.semantics.SC4TypeIds
import com.github.caspervg.dbpfmcp.semantics.formatHex32
import com.github.caspervg.dbpfmcp.semantics.propertyName
import io.github.memo33.scdbpf.BufferedEntry
import io.github.memo33.scdbpf.DbpfFile
import io.github.memo33.scdbpf.DbpfProperty
import io.github.memo33.scdbpf.DbpfType
import io.github.memo33.scdbpf.Exemplar
import io.github.memo33.scdbpf.StreamedEntry
import io.github.memo33.scdbpf.Tgi as ScTgi
import io.github.memo33.scdbpf.DbpfProperty.`ValueType$` as ScValueTypeObject
import io.github.memo33.scdbpf.compat.ExceptionHandler
import scala.jdk.javaapi.CollectionConverters
import java.io.RandomAccessFile
import java.nio.file.Path
import kotlin.io.path.absolutePathString
import kotlin.io.path.exists
import kotlin.io.path.isDirectory

// Exemplar patches as sc4-resource-loading-hooks reads them (src/exemplar-patching/ExemplarPatchingServer.cpp).
private const val PATCH_GROUP = 0xB03697D1L
private const val PATCH_TARGETS_PROPERTY = 0x0062E78AL
private const val EXEMPLAR_NAME_PROPERTY = 0x20L
private const val PATCH_DLL = "SC4ResourceLoadingHooks.dll"

internal class TgiResolver {
    private val handler: ExceptionHandler = io.github.memo33.scdbpf.`package`.strategy().throwExceptions()

    fun resolve(request: ResolveTgiRequest): ResolveTgiResult {
        val root = Path.of(request.rootPath).toAbsolutePath().normalize()
        if (!root.exists()) {
            throw PackageError("Plugins folder not found: ${root.absolutePathString()}")
        }
        if (!root.isDirectory()) {
            throw InputError("rootPath must be a folder. To look in one package, use list_entries.")
        }

        val warnings = mutableListOf<String>()
        val copies = mutableListOf<FoundCopy>()
        val patchSources = mutableMapOf<Tgi, FoundCopy>()
        var loadPosition = 0

        PluginLoadOrder.files(root, warnings).forEach { file ->
            // The game skips files that are not DBPF, for example DLLs and readmes.
            if (!hasDbpfSignature(file)) return@forEach
            val dbpf = try {
                DbpfFile.read(file.toFile(), handler) as DbpfFile
            } catch (exception: Exception) {
                warnings += "Cannot read ${root.relativize(file)}: ${exception.message ?: exception::class.simpleName}. It is not in the result."
                return@forEach
            }
            loadPosition += 1
            val seenPatches = mutableSetOf<Tgi>()
            CollectionConverters.asJava(dbpf.entries()).forEachIndexed { index, entry ->
                val streamed = entry as StreamedEntry
                val tgi = tgiToDomain(streamed.tgi())
                if (tgi == request.tgi) {
                    copies += FoundCopy(root, file, loadPosition, index, streamed)
                }
                // Inside one file the first copy of a TGI counts (scdbpf DbpfFile.tgiMap). A later file replaces it.
                if (tgi.type == SC4TypeIds.COHORT && tgi.group == PATCH_GROUP && seenPatches.add(tgi)) {
                    patchSources[tgi] = FoundCopy(root, file, loadPosition, index, streamed)
                }
            }
        }

        val winner = copies.lastOrNull()?.let { last -> copies.first { it.file == last.file } }
        copies.groupBy { it.file }.filterValues { it.size > 1 }.forEach { (file, inFile) ->
            warnings += "${root.relativize(file)} has ${inFile.size} copies of the TGI. " +
                "Only the first copy in a file counts (scdbpf rule, not checked in game)."
        }

        val patches = if (request.tgi.type == SC4TypeIds.EXEMPLAR) {
            findPatches(request.tgi, patchSources.values.sortedBy { it.loadPosition }, warnings)
        } else {
            emptyList()
        }
        if (patches.isNotEmpty() && !PluginLoadOrder.hasRootFile(root, PATCH_DLL)) {
            warnings += "$PATCH_DLL is not in the root of rootPath. Without it, the game does not apply exemplar patches."
        }
        addPatchConflictWarning(patches, warnings)

        return ResolveTgiResult(
            rootPath = root.absolutePathString(),
            tgi = request.tgi,
            loadedFileCount = loadPosition,
            copies = copies.map { it.toModel(wins = it === winner) },
            winner = winner?.toModel(wins = true),
            patches = patches,
            warnings = warnings,
        )
    }

    private fun findPatches(target: Tgi, sources: List<FoundCopy>, warnings: MutableList<String>): List<ExemplarPatchRef> =
        sources.mapNotNull { source ->
            val properties = try {
                decodeCohort(source.entry)
            } catch (exception: Exception) {
                warnings += "Cannot decode the patch cohort ${formatTgi(source.tgi)} in ${source.relativePath}: " +
                    "${exception.message ?: exception::class.simpleName}. It is not checked."
                return@mapNotNull null
            }
            val targets = properties[PATCH_TARGETS_PROPERTY] ?: return@mapNotNull null
            if (!isValidTargetList(targets)) {
                // Warn only when the invalid list seems to name the requested TGI. Other broken patches are not relevant here.
                if (numericValues(targets).windowed(2).any { (group, instance) -> group == target.group && instance == target.instance }) {
                    warnings += "The patch cohort ${formatTgi(source.tgi)} in ${source.relativePath} names this TGI, but the game ignores it: " +
                        "its target list must be a Uint32 list with an even count."
                }
                return@mapNotNull null
            }
            val hit = numericValues(targets).chunked(2).any { (group, instance) -> group == target.group && instance == target.instance }
            if (!hit) return@mapNotNull null
            ExemplarPatchRef(
                tgi = source.tgi,
                packagePath = source.file.absolutePathString(),
                relativePath = source.relativePath,
                loadPosition = source.loadPosition,
                name = (properties[EXEMPLAR_NAME_PROPERTY] as? DbpfProperty.Single<*>)?.value() as? String,
                patchedProperties = properties.keys
                    .filter { it != PATCH_TARGETS_PROPERTY && it != EXEMPLAR_NAME_PROPERTY }
                    .sorted()
                    .map { PatchedProperty(id = it, name = propertyName(it)) },
            )
        }

    // Same checks as ExemplarPatchScanCallback: Uint32 array with an even count. An empty list is skipped without an error.
    private fun isValidTargetList(property: DbpfProperty.PropertyList<*>): Boolean =
        property is DbpfProperty.Multi<*> &&
            property.valueType() == ScValueTypeObject.`MODULE$`.Uint32() &&
            property.values().size() % 2 == 0

    private fun numericValues(property: DbpfProperty.PropertyList<*>): List<Long> {
        val values = when (property) {
            is DbpfProperty.Single<*> -> listOf(property.value())
            is DbpfProperty.Multi<*> -> CollectionConverters.asJava(property.values())
            else -> emptyList()
        }
        return values.mapNotNull { value ->
            when (value) {
                is io.github.memo33.passera.unsigned.UInt -> value.toLong()
                is Number -> value.toLong() and 0xFFFF_FFFFL
                else -> null
            }
        }
    }

    private fun addPatchConflictWarning(patches: List<ExemplarPatchRef>, warnings: MutableList<String>) {
        if (patches.size < 2) return
        val shared = patches.flatMap { patch -> patch.patchedProperties.map { it.id } }
            .groupingBy { it }.eachCount()
            .filterValues { it > 1 }.keys.sorted()
        if (shared.isEmpty()) return
        warnings += "More than one patch sets the properties ${shared.joinToString { "0x" + formatHex32(it) }}. " +
            "The game applies patches in the order of its resource list, so the final value of these properties is not known."
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodeCohort(entry: StreamedEntry): Map<Long, DbpfProperty.PropertyList<*>> {
        val buffered = entry.toBufferedEntry(handler) as BufferedEntry<DbpfType>
        val exemplar = (buffered.convert(handler, Exemplar.converter()) as BufferedEntry<Exemplar>).content()
        return CollectionConverters.asJava(exemplar.properties()).entries.associate { (id, property) ->
            id.toLong() to property as DbpfProperty.PropertyList<*>
        }
    }

    private fun hasDbpfSignature(file: Path): Boolean = try {
        RandomAccessFile(file.toFile(), "r").use { raf ->
            val bytes = ByteArray(4)
            raf.length() >= 4 && raf.read(bytes) == 4 && bytes.contentEquals(DBPF_SIGNATURE)
        }
    } catch (exception: Exception) {
        false
    }

    private class FoundCopy(
        root: Path,
        val file: Path,
        val loadPosition: Int,
        val entryIndex: Int,
        val entry: StreamedEntry,
    ) {
        val relativePath: String = root.relativize(file).toString()
        val tgi: Tgi = tgiToDomain(entry.tgi())

        fun toModel(wins: Boolean) = TgiCopy(
            packagePath = file.absolutePathString(),
            relativePath = relativePath,
            loadPosition = loadPosition,
            entryIndex = entryIndex,
            size = entry.size().toLong(),
            wins = wins,
        )
    }

    private companion object {
        val DBPF_SIGNATURE = "DBPF".toByteArray(Charsets.US_ASCII)

        fun tgiToDomain(tgi: ScTgi): Tgi = Tgi(
            type = (tgi.tid() as Number).toLong() and 0xFFFF_FFFFL,
            group = (tgi.gid() as Number).toLong() and 0xFFFF_FFFFL,
            instance = (tgi.iid() as Number).toLong() and 0xFFFF_FFFFL,
        )

        fun formatTgi(tgi: Tgi): String = "${formatHex32(tgi.type)}-${formatHex32(tgi.group)}-${formatHex32(tgi.instance)}"
    }
}
