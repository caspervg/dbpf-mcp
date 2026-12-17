package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.BuildS3dRequest
import com.github.caspervg.dbpfmcp.core.EditS3dRequest
import com.github.caspervg.dbpfmcp.core.RenderS3dRequest
import com.github.caspervg.dbpfmcp.core.RenderS3dResult
import com.github.caspervg.dbpfmcp.core.ExportS3dObjRequest
import com.github.caspervg.dbpfmcp.core.ExportS3dObjResult
import com.github.caspervg.dbpfmcp.core.WriteS3dResult
import com.github.caspervg.dbpfmcp.core.S3dWrittenEntry
import com.github.caspervg.dbpfmcp.core.S3dVariants
import com.github.caspervg.dbpfmcp.core.S3dOutputOptions
import com.github.caspervg.dbpfmcp.core.S3dPropExemplarSpec
import kotlin.math.ceil
import com.github.caspervg.dbpfmcp.core.CohortModel
import com.github.caspervg.dbpfmcp.core.DecodeQfsRequest
import com.github.caspervg.dbpfmcp.core.DecodePropertyValueRequest
import com.github.caspervg.dbpfmcp.core.DecodedPropertyModel
import com.github.caspervg.dbpfmcp.core.DescribePropertyRequest
import com.github.caspervg.dbpfmcp.core.DbpfService
import com.github.caspervg.dbpfmcp.core.DecodeError
import com.github.caspervg.dbpfmcp.core.EntrySummary
import com.github.caspervg.dbpfmcp.core.ExportedFileModel
import com.github.caspervg.dbpfmcp.core.ExemplarModel
import com.github.caspervg.dbpfmcp.core.ExemplarProperty
import com.github.caspervg.dbpfmcp.core.ExportCohortTextRequest
import com.github.caspervg.dbpfmcp.core.ExportExemplarTextRequest
import com.github.caspervg.dbpfmcp.core.ExportFshPngRequest
import com.github.caspervg.dbpfmcp.core.ExportLuaTextRequest
import com.github.caspervg.dbpfmcp.core.ExportSC4PathsJsonRequest
import com.github.caspervg.dbpfmcp.core.ExportSC4PathsTextRequest
import com.github.caspervg.dbpfmcp.core.ExplainEntryRequest
import com.github.caspervg.dbpfmcp.core.ExplainEntryResult
import com.github.caspervg.dbpfmcp.core.FshElementSummary
import com.github.caspervg.dbpfmcp.core.FshImageSummary
import com.github.caspervg.dbpfmcp.core.FindPropertiesRequest
import com.github.caspervg.dbpfmcp.core.FindPropertiesResult
import com.github.caspervg.dbpfmcp.core.FshModel
import com.github.caspervg.dbpfmcp.core.ImageEntryModel
import com.github.caspervg.dbpfmcp.core.IndexPluginsRequest
import com.github.caspervg.dbpfmcp.core.IndexPluginsResult
import com.github.caspervg.dbpfmcp.core.IndexStatusRequest
import com.github.caspervg.dbpfmcp.core.IndexStatusResult
import com.github.caspervg.dbpfmcp.core.InspectPackageRequest
import com.github.caspervg.dbpfmcp.core.InspectPackageResult
import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.CursorModel
import com.github.caspervg.dbpfmcp.core.KeyCfgModel
import com.github.caspervg.dbpfmcp.core.KnownEntryKind
import com.github.caspervg.dbpfmcp.core.LTextModel
import com.github.caspervg.dbpfmcp.core.LuaModel
import com.github.caspervg.dbpfmcp.core.ListEntriesRequest
import com.github.caspervg.dbpfmcp.core.ListEntriesResult
import com.github.caspervg.dbpfmcp.core.NotableEntry
import com.github.caspervg.dbpfmcp.core.PackageKindSummary
import com.github.caspervg.dbpfmcp.core.PackageSummary
import com.github.caspervg.dbpfmcp.core.PackageError
import com.github.caspervg.dbpfmcp.core.ParentChainItem
import com.github.caspervg.dbpfmcp.core.PropertyDescription
import com.github.caspervg.dbpfmcp.core.QfsDecodedModel
import com.github.caspervg.dbpfmcp.core.ReadCohortRequest
import com.github.caspervg.dbpfmcp.core.ReadCohortTextRequest
import com.github.caspervg.dbpfmcp.core.ReadExemplarRequest
import com.github.caspervg.dbpfmcp.core.ReadExemplarTextRequest
import com.github.caspervg.dbpfmcp.core.ReadFshRequest
import com.github.caspervg.dbpfmcp.core.ReadImageEntryRequest
import com.github.caspervg.dbpfmcp.core.ReadCursorRequest
import com.github.caspervg.dbpfmcp.core.ReadKeyCfgRequest
import com.github.caspervg.dbpfmcp.core.ReadLTextRequest
import com.github.caspervg.dbpfmcp.core.ReadLuaRequest
import com.github.caspervg.dbpfmcp.core.ReadS3dRequest
import com.github.caspervg.dbpfmcp.core.ReadSC4PathsRequest
import com.github.caspervg.dbpfmcp.core.RawEntryModel
import com.github.caspervg.dbpfmcp.core.ReadRawEntryRequest
import com.github.caspervg.dbpfmcp.core.SC4PathCoordinate
import com.github.caspervg.dbpfmcp.core.SC4PathRecord
import com.github.caspervg.dbpfmcp.core.SC4PathsModel
import com.github.caspervg.dbpfmcp.core.SC4StopPathRecord
import com.github.caspervg.dbpfmcp.core.Sc4ObjectHint
import com.github.caspervg.dbpfmcp.core.ResolveTgiRequest
import com.github.caspervg.dbpfmcp.core.ResolveTgiResult
import com.github.caspervg.dbpfmcp.core.SearchIndexRequest
import com.github.caspervg.dbpfmcp.core.SearchIndexResult
import com.github.caspervg.dbpfmcp.core.S3dAnimGroupSummary
import com.github.caspervg.dbpfmcp.core.S3dIndxGroupSummary
import com.github.caspervg.dbpfmcp.core.S3dMatsGroupSummary
import com.github.caspervg.dbpfmcp.core.S3dMaterialSummary
import com.github.caspervg.dbpfmcp.core.S3dModel
import com.github.caspervg.dbpfmcp.core.TransformS3dRequest
import com.github.caspervg.dbpfmcp.core.TransformS3dResult
import com.github.caspervg.dbpfmcp.core.S3dPrimGroupSummary
import com.github.caspervg.dbpfmcp.core.S3dPrimSummary
import com.github.caspervg.dbpfmcp.core.S3dPropSummary
import com.github.caspervg.dbpfmcp.core.S3dRegpSummary
import com.github.caspervg.dbpfmcp.core.S3dVertGroupSummary
import com.github.caspervg.dbpfmcp.core.SummarizePackageRequest
import com.github.caspervg.dbpfmcp.core.Tgi
import com.github.caspervg.dbpfmcp.core.TextEntryModel
import com.github.caspervg.dbpfmcp.core.WriteLuaEntryRequest
import com.github.caspervg.dbpfmcp.core.WriteLuaEntryResult
import com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput
import com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry
import com.github.caspervg.dbpfmcp.core.PatchExemplarRequest
import com.github.caspervg.dbpfmcp.core.PatchExemplarResult
import com.github.caspervg.dbpfmcp.core.PropertyChange
import com.github.caspervg.dbpfmcp.core.CheckRul2Request
import com.github.caspervg.dbpfmcp.core.CheckRul2Result
import com.github.caspervg.dbpfmcp.core.ReadRul0Request
import com.github.caspervg.dbpfmcp.core.ReadRul0Result
import com.github.caspervg.dbpfmcp.core.ReadRulLinesRequest
import com.github.caspervg.dbpfmcp.core.ReadRulLinesResult
import com.github.caspervg.dbpfmcp.core.SearchRulRequest
import com.github.caspervg.dbpfmcp.core.SearchRulResult
import com.github.caspervg.dbpfmcp.core.WriteExemplarsRequest
import com.github.caspervg.dbpfmcp.core.WriteExemplarsResult
import com.github.caspervg.dbpfmcp.core.LTextWriteEntry
import com.github.caspervg.dbpfmcp.core.WriteLTextRequest
import com.github.caspervg.dbpfmcp.core.WriteLTextResult
import com.github.caspervg.dbpfmcp.core.FshElementInput
import com.github.caspervg.dbpfmcp.core.FshWriteEntry
import com.github.caspervg.dbpfmcp.core.WriteFshRequest
import com.github.caspervg.dbpfmcp.core.WriteFshResult
import com.github.caspervg.dbpfmcp.core.ReadIniRequest
import com.github.caspervg.dbpfmcp.core.ReadIniResult
import com.github.caspervg.dbpfmcp.core.WriteIniRequest
import com.github.caspervg.dbpfmcp.core.WriteIniResult
import com.github.caspervg.dbpfmcp.core.RawWriteEntry
import com.github.caspervg.dbpfmcp.core.WriteRawEntriesRequest
import com.github.caspervg.dbpfmcp.core.WriteRawEntriesResult
import com.github.caspervg.dbpfmcp.core.ExportPackageToFolderRequest
import com.github.caspervg.dbpfmcp.core.ExportPackageToFolderResult
import com.github.caspervg.dbpfmcp.core.BuildPackageFromFolderRequest
import com.github.caspervg.dbpfmcp.core.BuildPackageFromFolderResult
import com.github.caspervg.dbpfmcp.semantics.formatHex32
import com.github.caspervg.dbpfmcp.semantics.SC4TypeIds
import com.github.caspervg.dbpfmcp.semantics.canonicalPropertyType
import com.github.caspervg.dbpfmcp.semantics.decodePropertyValue
import com.github.caspervg.dbpfmcp.semantics.describeProperty
import com.github.caspervg.dbpfmcp.semantics.findProperties
import com.github.caspervg.dbpfmcp.semantics.kindForType
import com.github.caspervg.dbpfmcp.semantics.maybeExemplarName
import com.github.caspervg.dbpfmcp.semantics.propertyName
import com.github.caspervg.dbpfmcp.semantics.resourceKeys
import com.github.caspervg.dbpfmcp.semantics.resourceKeyWarnings
import com.github.caspervg.dbpfmcp.semantics.typesAreCompatible
import io.github.memo33.passera.unsigned.UByte
import io.github.memo33.passera.unsigned.UInt
import io.github.memo33.passera.unsigned.UShort
import io.github.memo33.scdbpf.BufferedEntry
import io.github.memo33.scdbpf.DbpfEntry
import io.github.memo33.scdbpf.DbpfType
import io.github.memo33.scdbpf.DbpfFile
import io.github.memo33.scdbpf.DbpfProperty
import io.github.memo33.scdbpf.Exemplar
import io.github.memo33.scdbpf.Fsh
import io.github.memo33.scdbpf.LText
import io.github.memo33.scdbpf.RawEntry
import io.github.memo33.scdbpf.RawType
import io.github.memo33.scdbpf.S3d
import io.github.memo33.scdbpf.Sc4Path
import io.github.memo33.scdbpf.StreamedEntry
import io.github.memo33.scdbpf.Tgi as ScTgi
import io.github.memo33.scdbpf.`DbpfFile$` as ScDbpfFileObject
import io.github.memo33.scdbpf.`Exemplar$` as ScExemplarObject
import io.github.memo33.scdbpf.DbpfProperty.`ValueType$` as ScValueTypeObject
import io.github.memo33.scdbpf.`DbpfProperty$ValueType$ValueType` as ScValueType
import io.github.memo33.scdbpf.Fsh.`FshFormat$` as ScFshFormatObject
import io.github.memo33.scdbpf.Fsh.`FshDirectoryId$` as ScFshDirIdObject
import io.github.memo33.scdbpf.LText.`Format$` as ScLTextFormatObject
import io.github.memo33.scdbpf.`Fsh$FshFormat$FshFmtVal` as ScFshFmtVal
import io.github.memo33.scdbpf.`Fsh$FshDirectoryId$FshDirVal` as ScFshDirVal
import io.github.memo33.scdbpf.compat.Input
import io.github.memo33.scdbpf.compat.ExceptionHandler
import io.github.memo33.scdbpf.compat.Image
import io.github.memo33.scdbpf.compat.RGBA
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import scala.Tuple2
import scala.Option as ScalaOption
import scala.collection.IterableOnce
import scala.collection.immutable.Map
import scala.jdk.javaapi.CollectionConverters
import java.io.File
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.util.Base64
import javax.imageio.ImageIO
import java.awt.image.BufferedImage

private const val DBPF_DIRECTORY_TYPE = 0xE86B1EEFL
private const val MAX_LISTED_FILES = 20

class ScdbpfAdapter : DbpfService {
    override val backendName: String = "scdbpf"

    private val handler: ExceptionHandler = io.github.memo33.scdbpf.`package`.strategy().throwExceptions()
    private val pluginIndexer = ScdbpfPluginIndexer()
    private val tgiResolver = TgiResolver()
    private val entryExplainer = ScdbpfEntryExplainer(pluginIndexer)
    private val rulTools = RulTools(pluginIndexer, ::readTextEntry)
    private val json = Json { prettyPrint = true }

    override fun listEntries(request: ListEntriesRequest): ListEntriesResult {
        validatePaging(request)
        val dbpf = readPackage(request.path)
        val entries = CollectionConverters.asJava(dbpf.entries()).map { entry ->
            entry as StreamedEntry
        }
        val limit = request.limit
        val offset = request.offset ?: 0
        val labelContains = request.labelContains

        val filtered = entries.asSequence()
            .filter { request.typeFilter == null || tgiToDomain(it.tgi()).type == request.typeFilter }
            .filter { request.groupFilter == null || tgiToDomain(it.tgi()).group == request.groupFilter }
            .filter { request.kindFilter == null || kindForType(tgiToDomain(it.tgi()).type) == request.kindFilter }
            .filter { labelContains == null || it.tgi().label().contains(labelContains, ignoreCase = true) }
            .drop(offset)
            .let { sequence -> if (limit != null) sequence.take(limit) else sequence }
            .map(::entrySummary)
            .toList()

        return ListEntriesResult(
            packagePath = File(request.path).absolutePath,
            entryCount = entries.size,
            entries = filtered,
        )
    }

    override fun summarizePackage(request: SummarizePackageRequest): PackageSummary {
        val dbpf = readPackage(request.path)
        val summaries = packageEntrySummaries(dbpf)
        val countsByKind = summaries.groupingBy { it.kind }.eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { PackageKindSummary(it.key, it.value) }
        val compressedCount = summaries.count { it.compressed == true }
        val topLabels = summaries.asSequence()
            .mapNotNull { it.label }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(10)
            .map { "${it.key} (${it.value})" }

        return PackageSummary(
            packagePath = File(request.path).absolutePath,
            entryCount = summaries.size,
            compressedCount = compressedCount,
            uncompressedCount = summaries.size - compressedCount,
            countsByKind = countsByKind,
            topLabels = topLabels,
        )
    }

    override fun inspectPackage(request: InspectPackageRequest): InspectPackageResult {
        validateInspectLimits(request)
        val dbpf = readPackage(request.path)
        val summaries = packageEntrySummaries(dbpf)
        val countsByKind = summaries.groupingBy { it.kind }.eachCount()
            .entries
            .sortedWith(compareByDescending<kotlin.collections.Map.Entry<KnownEntryKind, Int>> { it.value }.thenBy { it.key.name })
            .map { PackageKindSummary(it.key, it.value) }
        val compressedCount = summaries.count { it.compressed == true }
        val topLabels = summaries.asSequence()
            .mapNotNull { it.label }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(10)
            .map { "${it.key} (${it.value})" }
        val maxNotableEntries = request.maxNotableEntries ?: 20
        val maxObjectHints = request.maxObjectHints ?: 25
        val warnings = mutableListOf<String>()
        var omittedWarnings = 0
        fun warn(message: String) {
            if (warnings.size < 50) warnings += message else omittedWarnings++
        }
        val notableEntries = summaries.asSequence()
            .filter { it.kind != KnownEntryKind.UNKNOWN || it.label != null }
            .sortedWith(compareBy<EntrySummary> { notablePriority(it.kind) }.thenBy { it.tgi.type }.thenBy { it.tgi.instance })
            .take(maxNotableEntries)
            .map {
                NotableEntry(
                    tgi = it.tgi,
                    kind = it.kind,
                    label = it.label,
                    size = it.size,
                    reason = notableReason(it),
                )
            }
            .toList()
        val objectHints = CollectionConverters.asJava(dbpf.entries())
            .asSequence()
            .map { it as StreamedEntry }
            .filter { tgiToDomain(it.tgi()).type in setOf(SC4TypeIds.EXEMPLAR, SC4TypeIds.COHORT) }
            .mapNotNull { entry -> inspectExemplarLikeEntry(entry, ::warn) }
            .take(maxObjectHints)
            .toList()

        if (notableEntries.size == maxNotableEntries) {
            warnings += "notableEntries truncated at $maxNotableEntries; use list_entries with filters for full results."
        }
        if (objectHints.size == maxObjectHints) {
            warnings += "sc4ObjectHints truncated at $maxObjectHints; use read_exemplar/read_cohort for specific entries."
        }
        if (omittedWarnings > 0) warnings += "$omittedWarnings additional inspection warnings omitted."

        return InspectPackageResult(
            packagePath = File(request.path).absolutePath,
            entryCount = summaries.size,
            compressedCount = compressedCount,
            uncompressedCount = summaries.size - compressedCount,
            countsByKind = countsByKind,
            topLabels = topLabels,
            notableEntries = notableEntries,
            sc4ObjectHints = objectHints,
            warnings = warnings.distinct(),
            recommendedNextTools = listOf(
                "list_entries",
                "read_exemplar",
                "read_cohort",
                "read_image_entry",
                "read_raw_entry",
            ),
        )
    }

    override fun indexPlugins(request: IndexPluginsRequest): IndexPluginsResult =
        pluginIndexer.indexPlugins(request)

    override fun indexStatus(request: IndexStatusRequest): IndexStatusResult =
        pluginIndexer.indexStatus(request)

    override fun searchIndex(request: SearchIndexRequest): SearchIndexResult =
        pluginIndexer.searchIndex(request)

    override fun resolveTgi(request: ResolveTgiRequest): ResolveTgiResult =
        tgiResolver.resolve(request)

    override fun explainEntry(request: ExplainEntryRequest): ExplainEntryResult =
        entryExplainer.explainEntry(request)

    override fun readExemplar(request: ReadExemplarRequest): ExemplarModel {
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)

        if (tgiToDomain(entry.tgi()).type != SC4TypeIds.EXEMPLAR) {
            throw InputError("Requested entry is not an exemplar")
        }

        val exemplarEntry = try {
            decodeExemplarEntry(entry)
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode exemplar ${request.tgi}", exception)
        }

        val exemplar = exemplarEntry.content()
        val properties = decodeProperties(exemplar)
        val exemplarName = properties.firstOrNull { maybeExemplarName(it.id) }
            ?.values
            ?.firstOrNull()
            ?.jsonPrimitive
            ?.contentOrNull

        val parent = exemplar.parent()
        return ExemplarModel(
            tgi = request.tgi,
            parentCohort = if (isBlankTgi(parent)) null else tgiToDomain(parent),
            exemplarName = exemplarName,
            properties = properties,
            warnings = resourceKeyWarnings(properties.associate { it.id to it.values }),
            parentChain = if (request.resolveParent) {
                resolveParentChain(dbpf, parent, request.path, request.rootPath)
            } else {
                emptyList()
            },
        )
    }

    override fun readCohort(request: ReadCohortRequest): CohortModel {
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)

        if (tgiToDomain(entry.tgi()).type != SC4TypeIds.COHORT) {
            throw InputError("Requested entry is not a cohort")
        }

        val cohortEntry = try {
            decodeExemplarEntry(entry)
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode cohort ${request.tgi}", exception)
        }

        val cohort = cohortEntry.content()
        if (!cohort.isCohort()) {
            throw DecodeError("Requested entry was decoded but not marked as a cohort")
        }
        val properties = decodeProperties(cohort)
        val cohortName = properties.firstOrNull { maybeExemplarName(it.id) }
            ?.values
            ?.firstOrNull()
            ?.jsonPrimitive
            ?.contentOrNull
        val parent = cohort.parent()
        return CohortModel(
            tgi = request.tgi,
            parentCohort = if (isBlankTgi(parent)) null else tgiToDomain(parent),
            cohortName = cohortName,
            properties = properties,
            warnings = resourceKeyWarnings(properties.associate { it.id to it.values }),
            parentChain = if (request.resolveParent) {
                resolveParentChain(dbpf, parent, request.path, request.rootPath)
            } else {
                emptyList()
            },
        )
    }

    override fun readExemplarText(request: ReadExemplarTextRequest): TextEntryModel {
        val exemplar = decodeExemplarForText(request.path, request.tgi, expectedType = SC4TypeIds.EXEMPLAR)
        return TextEntryModel(
            tgi = request.tgi,
            kind = KnownEntryKind.EXEMPLAR,
            format = TextExemplarRenderer.FORMAT,
            propertyCount = CollectionConverters.asJava(exemplar.properties()).size,
            text = TextExemplarRenderer.render(exemplar),
        )
    }

    override fun readCohortText(request: ReadCohortTextRequest): TextEntryModel {
        val cohort = decodeExemplarForText(request.path, request.tgi, expectedType = SC4TypeIds.COHORT)
        if (!cohort.isCohort()) {
            throw DecodeError("Requested entry was decoded but not marked as a cohort")
        }
        return TextEntryModel(
            tgi = request.tgi,
            kind = KnownEntryKind.COHORT,
            format = TextExemplarRenderer.FORMAT,
            propertyCount = CollectionConverters.asJava(cohort.properties()).size,
            text = TextExemplarRenderer.render(cohort),
        )
    }

    override fun exportExemplarText(request: ExportExemplarTextRequest): ExportedFileModel {
        val model = readExemplarText(ReadExemplarTextRequest(path = request.path, tgi = request.tgi))
        return writeTextExport(model, request.outputPath)
    }

    override fun exportCohortText(request: ExportCohortTextRequest): ExportedFileModel {
        val model = readCohortText(ReadCohortTextRequest(path = request.path, tgi = request.tgi))
        return writeTextExport(model, request.outputPath)
    }

    override fun readLText(request: ReadLTextRequest): LTextModel {
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)

        if (tgiToDomain(entry.tgi()).type != SC4TypeIds.LTEXT) {
            throw InputError("Requested entry is not an LTEXT entry")
        }

        val ltextEntry = try {
            decodeLTextEntry(entry)
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode LTEXT ${request.tgi}", exception)
        }

        val text = ltextEntry.content().text()
        return LTextModel(
            tgi = request.tgi,
            text = text,
            length = text.length,
        )
    }

    override fun readLua(request: ReadLuaRequest): LuaModel {
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)

        if (tgiToDomain(entry.tgi()).type != SC4TypeIds.LUA) {
            throw InputError("Requested entry is not a LUA entry")
        }

        val text = try {
            rawText(entry, request.tgi, "LUA")
        } catch (exception: DecodeError) {
            throw exception
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode LUA ${request.tgi}", exception)
        }
        return LuaModel(
            tgi = request.tgi,
            text = text,
            length = text.length,
            lineCount = text.reader().buffered().use { it.lineSequence().count() },
        )
    }

    override fun exportLuaText(request: ExportLuaTextRequest): ExportedFileModel {
        val model = readLua(ReadLuaRequest(path = request.path, tgi = request.tgi))
        val path = writeBytes(request.outputPath, model.text.toByteArray(StandardCharsets.UTF_8))
        return ExportedFileModel(
            tgi = request.tgi,
            kind = KnownEntryKind.LUA,
            format = "lua",
            outputPath = path.toAbsolutePath().toString(),
            bytesWritten = Files.size(path),
        )
    }

    override fun writeLuaEntry(request: WriteLuaEntryRequest): WriteLuaEntryResult {
        if (request.tgi.type != SC4TypeIds.LUA) {
            throw InputError("write_lua_entry requires a LUA type TGI (${formatHex32(SC4TypeIds.LUA)})")
        }
        val payload = request.text.toByteArray(StandardCharsets.UTF_8)
        val entry = BufferedEntry.apply(
            domainToScTgi(request.tgi),
            RawType.apply(payload),
            request.compressed,
        )
        val (outputFile, entryCount) = writeDbpfPackage(
            outputPath = request.outputPath,
            overwrite = request.overwrite,
            merge = request.merge,
            newEntries = listOf(entry),
        )
        return WriteLuaEntryResult(
            outputPath = outputFile.absolutePath,
            tgi = request.tgi,
            entryCount = entryCount,
            bytesWritten = outputFile.length(),
        )
    }

    override fun readSC4Paths(request: ReadSC4PathsRequest): SC4PathsModel {
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)

        if (tgiToDomain(entry.tgi()).type != SC4TypeIds.SC4PATHS) {
            throw InputError("Requested entry is not an SC4PATHS entry")
        }

        val pathEntry = try {
            decodeSc4PathEntry(entry)
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode SC4PATHS ${request.tgi}", exception)
        }

        val sc4Path = pathEntry.content()
        val paths = CollectionConverters.asJava(sc4Path.paths()).map { path ->
            SC4PathRecord(
                comment = scalaOptionToNullable(path.comment()),
                transportType = path.transportType().toString(),
                classNumber = path.classNumber(),
                entry = path.entry().toString(),
                exit = path.exit().toString(),
                junction = path.junction(),
                coords = CollectionConverters.asJava(path.coords()).map(::tupleToCoordinate),
            )
        }
        val stopPaths = CollectionConverters.asJava(sc4Path.stopPaths()).map { path ->
            SC4StopPathRecord(
                comment = scalaOptionToNullable(path.comment()),
                uk = path.uk(),
                transportType = path.transportType().toString(),
                classNumber = path.classNumber(),
                entry = path.entry().toString(),
                exit = path.exit().toString(),
                coord = tupleToCoordinate(path.coord()),
            )
        }

        return SC4PathsModel(
            tgi = request.tgi,
            terrainVariance = sc4Path.terrainVariance(),
            pathCount = paths.size,
            stopPathCount = stopPaths.size,
            textPreview = sc4Path.toString().lineSequence().take(12).joinToString("\n"),
            paths = paths,
            stopPaths = stopPaths,
        )
    }

    override fun readSC4PathsText(request: ReadSC4PathsRequest): TextEntryModel {
        val sc4Path = decodeSC4PathForExport(request.path, request.tgi)
        return TextEntryModel(
            tgi = request.tgi,
            kind = KnownEntryKind.SC4PATHS,
            format = "sc4paths-text",
            text = sc4Path.toString(),
        )
    }

    override fun exportSC4PathsText(request: ExportSC4PathsTextRequest): ExportedFileModel {
        val model = readSC4PathsText(ReadSC4PathsRequest(path = request.path, tgi = request.tgi))
        return writeTextExport(model, request.outputPath)
    }

    override fun exportSC4PathsJson(request: ExportSC4PathsJsonRequest): ExportedFileModel {
        val model = readSC4Paths(ReadSC4PathsRequest(path = request.path, tgi = request.tgi))
        val text = json.encodeToString(model)
        val outputPath = writeBytes(request.outputPath, text.toByteArray(StandardCharsets.UTF_8))
        return ExportedFileModel(
            tgi = request.tgi,
            kind = KnownEntryKind.SC4PATHS,
            format = "sc4paths-json",
            outputPath = outputPath.toAbsolutePath().toString(),
            bytesWritten = Files.size(outputPath),
        )
    }

    override fun transformS3d(request: TransformS3dRequest): TransformS3dResult {
        val outputTgi = request.outputTgi ?: request.tgi
        listOf(request.tgi, outputTgi).forEach { tgi ->
            if (tgi.type != SC4TypeIds.S3D || listOf(tgi.type, tgi.group, tgi.instance).any { it !in 0..0xFFFFFFFFL }) {
                throw InputError("Source and output TGIs must be S3D keys with unsigned 32-bit components")
            }
        }
        val output = Path.of(request.outputPath).toAbsolutePath().normalize()
        if (Files.exists(output, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw InputError("transform_s3d requires a new output file; existing files are never replaced")
        }
        val source = decodeS3dEntry(findEntry(readPackage(request.path), request.tgi)).content()
        val transformed = S3dTransformer.transform(source, request)
        val before = S3dTransformer.bounds(source)
        val after = S3dTransformer.bounds(transformed)
        // Serialize away from the destination and source, then publish without replacement.
        Files.createDirectories(output.parent)
        val temporary = Files.createTempFile(output.parent, ".s3d-", ".dat")
        try {
            writeDbpfPackage(
                temporary.toString(), overwrite = true, merge = false,
                newEntries = listOf(BufferedEntry.apply(domainToScTgi(outputTgi), transformed, request.compressed)),
            )
            // Reopen the serialized entry before publishing the new package.
            val roundTrip = decodeS3dEntry(findEntry(readPackage(temporary.toString()), outputTgi)).content()
            if (S3dTransformer.bounds(roundTrip) != after) {
                throw PackageError("S3D bounds changed during serialization")
            }
            Files.move(temporary, output)
        } finally {
            Files.deleteIfExists(temporary)
        }
        return TransformS3dResult(
            outputPath = output.toString(), tgi = outputTgi,
            vertexCount = CollectionConverters.asJava(transformed.vert()).sumOf { it.size() },
            before = before, after = after, pivot = S3dTransformer.pivot(source, request.pivot), bytesWritten = Files.size(output),
            warnings = buildList {
                add("Vertex-only transform: UVs, materials, topology, animation and registration points are unchanged.")
                if (request.rotationDegrees % 360f != 0f) {
                    add("Rotation is only valid for True3D models. Pre-rendered (BAT/view-based) models have textures baked per camera view and will look wrong when rotated.")
                }
                add("Only the S3D entry is written; referenced textures, exemplars and other zoom/rotation models are not copied or updated.")
                if (source.regp().nonEmpty()) add("Registration points were not transformed; review attachment alignment.")
                if ((source.anim().numFrames().toInt() and 0xFFFF) > 1) add("All vertex groups were transformed; animation timing and displacement are unchanged.")
            },
        )
    }

    override fun buildS3d(request: BuildS3dRequest): WriteS3dResult {
        val output = request.output
        requireS3dTgi(output.tgi)
        val warnings = mutableListOf<String>()
        val base = request.baseDirectory?.let { Path.of(it) } ?: Path.of("").toAbsolutePath()
        val builder = S3dBuilder(request.model, base, request.atlasTexture, warnings)
        val models = s3dSlots(output.variants).map { (zoom, rotation) ->
            S3dSlot(slotTgi(output.tgi, zoom, rotation), zoom, rotation, builder.model(zoom, rotation))
        }
        val textureGroup = request.textureGroup ?: output.tgi.group
        val extra = mutableListOf<BufferedEntry<out DbpfType>>()
        val written = mutableListOf<S3dWrittenEntry>()
        builder.textures().forEach { texture ->
            val tgi = Tgi(SC4TypeIds.FSH, textureGroup, texture.instance)
            val element = FshElementInput(texture.format, null, listOf(Base64.getEncoder().encodeToString(texture.png)))
            extra += buildBufferedFshEntry(FshWriteEntry(tgi, "G264", listOf(element)), output.compressed, warnings)
            written += S3dWrittenEntry(tgi, KnownEntryKind.FSH)
        }
        request.exemplar?.let { spec ->
            val entry = propExemplar(spec, output, models.first { it.rotation == 0 && (it.zoom ?: 5) == (models.maxOf { m -> m.zoom ?: 5 }) }.model)
            extra += buildBufferedExemplarEntry(entry, output.compressed, validate = false, warnings = warnings)
            written += S3dWrittenEntry(entry.tgi, KnownEntryKind.EXEMPLAR)
        }
        return writeS3dPackage(output, models, extra, written, warnings)
    }

    override fun editS3d(request: EditS3dRequest): WriteS3dResult {
        val output = request.output
        requireS3dTgi(request.tgi)
        requireS3dTgi(output.tgi)
        val warnings = mutableListOf<String>()
        val sourcePackage = readPackage(request.path)
        fun load(path: String?, tgi: Tgi): MModel {
            val dbpf = if (path == null) sourcePackage else readPackage(path)
            return S3dMeshModel.fromS3d(decodeS3d(dbpf, tgi))
        }
        val sourceSlots = s3dSlots(request.sourceVariants)
        val outputSlots = s3dSlots(output.variants)
        when {
            request.sourceVariants == S3dVariants.RKT1 && output.variants != S3dVariants.RKT1 ->
                throw InputError("sourceVariants rkt1 needs variants rkt1")
            request.sourceVariants == S3dVariants.ZOOMS && output.variants == S3dVariants.SINGLE ->
                throw InputError("variants single needs sourceVariants single")
        }
        // The slot being edited, for merge ops that take the same slot of another family.
        var slot: Pair<Int?, Int> = null to 0
        val editor = S3dEditor({ path, tgiText, variants ->
            val tgi = parseTgiText(tgiText)
            val (zoom, rotation) = slot
            when (variants) {
                "single" -> load(path, tgi)
                "zooms" -> load(path, slotTgi(tgi, zoom ?: throw InputError("merge variants zooms needs sourceVariants zooms or rkt1"), 0))
                "rkt1" -> {
                    if (request.sourceVariants != S3dVariants.RKT1) throw InputError("merge variants rkt1 needs sourceVariants rkt1")
                    turnModel(load(path, slotTgi(tgi, zoom, rotation)), -rotation)
                }
                else -> throw InputError("merge variants must be single, zooms or rkt1")
            }
        }, warnings)
        // Each source entry is edited in the frame of rotation 0, then turned back, so the ops mean the same in every view.
        val edited = sourceSlots.associateWith { (zoom, rotation) ->
            slot = zoom to rotation
            val source = load(null, if (zoom == null) request.tgi else slotTgi(request.tgi, zoom, rotation))
            try {
                turnModel(editor.apply(turnModel(source, -rotation), request.ops), rotation)
            } catch (error: InputError) {
                throw InputError(if (zoom == null) error.message!! else "zoom $zoom, rotation $rotation: ${error.message}")
            }
        }
        editor.finish()
        val models = outputSlots.map { (zoom, rotation) ->
            val tgi = if (zoom == null) output.tgi else slotTgi(output.tgi, zoom, rotation)
            val model = edited[zoom to rotation]
                ?: turnModel((edited[zoom to 0] ?: edited.values.single()), rotation)
            S3dSlot(tgi, zoom, rotation, model)
        }
        if (output.variants == S3dVariants.RKT1 && request.sourceVariants != S3dVariants.RKT1) {
            warnings += "Rotations 1-3 are rotation 0 turned. That is right for True3D models only; " +
                "for a BAT family, which has textures drawn for each view, use sourceVariants rkt1."
        }
        return writeS3dPackage(output, models, emptyList(), mutableListOf(), warnings)
    }

    override fun renderS3dPng(request: RenderS3dRequest): RenderS3dResult {
        if (request.models.isEmpty()) throw InputError("Give at least one model")
        if (request.zoom !in 1..5) throw InputError("zoom must be between 1 and 5")
        if (request.rotation !in 0..3) throw InputError("rotation must be between 0 and 3")
        if (request.mode !in setOf("textured", "shaded", "wireframe")) throw InputError("mode must be textured, shaded or wireframe")
        if (request.supersample !in 1..4) throw InputError("supersample must be between 1 and 4")
        if (request.frame < 0) throw InputError("frame must be >= 0")
        request.size?.let { if (it !in 16..4096) throw InputError("size must be between 16 and 4096") }
        request.pitch?.let { if (it !in -90.0..90.0) throw InputError("pitch must be between -90 and 90") }
        val tiles: List<List<Pair<Int, Int>>> = when (request.sheet) {
            "none" -> listOf(listOf(request.zoom to request.rotation))
            "rotations" -> listOf((0..3).map { request.zoom to it })
            "zooms" -> listOf((1..5).map { it to request.rotation })
            "all" -> (1..5).map { zoom -> (0..3).map { zoom to it } }
            else -> throw InputError("sheet must be none, rotations, zooms or all")
        }
        val warnings = mutableListOf<String>()
        val library = S3dTextureLibrary(handler, request.texturePaths, warnings)
        val options = RenderOptions(
            request.mode, request.edges, request.background?.let { S3dBuilder.parseColor(it, "background") }, request.supersample,
            night = request.night,
        )
        val packages = HashMap<String, io.github.memo33.scdbpf.DbpfFile>()
        val models = HashMap<Pair<String, Tgi>, MModel>()
        val found = sortedSetOf<String>()
        val missing = sortedSetOf<String>()
        var clamped = false

        fun scene(zoom: Int, rotation: Int): List<RenderMesh> = request.models.flatMap { m ->
            val tgi = if (m.variants == S3dVariants.RKT1) slotTgi(m.tgi, zoom, Math.floorMod(m.rotation + rotation, 4)) else m.tgi
            requireS3dTgi(tgi)
            val pkg = packages.getOrPut(m.path) { readPackage(m.path) }
            // Not every Maxis family has all 20 slots. The game draws nothing for a missing one.
            if (m.variants == S3dVariants.RKT1 && (m.path to tgi) !in models && findEntryOrNull(pkg, tgi) == null) {
                warnings += "Zoom $zoom, rotation $rotation: ${formatTgi(tgi)} is not in ${m.path}; nothing drawn for it"
                return@flatMap emptyList()
            }
            val model = models.getOrPut(m.path to tgi) { S3dMeshModel.fromS3d(decodeS3d(pkg, tgi)) }
            if (m.offset.size != 3) throw InputError("models[].offset must be [x, y, z]")
            val view = Affine.quarterTurns(rotation)
            val offset = view.point(m.offset[0], m.offset[1], m.offset[2])
            val turn = if (m.variants == S3dVariants.RKT1) Affine.IDENTITY else Affine.quarterTurns(m.rotation + rotation)
            val place = turn.then(Affine.translation(offset[0], offset[1], offset[2]))
            val frameIndex = request.frame.coerceAtMost(model.frameCount - 1).also { if (it != request.frame) clamped = true }
            model.meshes.mapNotNull { mesh ->
                val frame = mesh.frames[frameIndex].takeIf { it.indices.isNotEmpty() } ?: return@mapNotNull null
                val texture = S3dMeshModel.texture(frame.material)?.let { id ->
                    library.find(Path.of(m.path), tgi.group, id).also {
                        if (it == null) missing += formatHex32(id) else found += formatTgi(it.tgi)
                    }
                }
                val night = if (!request.night || texture == null) null else library.findNight(Path.of(m.path), texture)
                    ?.also { found += formatTgi(it.tgi) }?.image
                RenderMesh(S3dGeometry.transform(frame, place), texture?.image, night)
            }
        }

        val stats = RenderStats()
        val images = tiles.map { row ->
            row.map { (zoom, rotation) ->
                val meshes = scene(zoom, rotation)
                val camera = if (request.yaw == null && request.pitch == null) Camera.game(zoom)
                else Camera.of(request.yaw ?: 0.0, request.pitch ?: Camera.GAME_PITCH[zoom - 1], Camera.GAME_PIXELS_PER_METRE[zoom - 1])
                Triple(meshes, camera, S3dRenderer.bounds(meshes, camera, options))
            }
        }
        // With a fixed size, every tile of one zoom gets the same scale, so rotations compare 1:1.
        val fitScale = HashMap<Int, Double>()
        request.size?.let { size ->
            tiles.flatten().zip(images.flatten()).forEach { (key, tile) ->
                val b = tile.third ?: return@forEach
                val extent = maxOf(b[2] - b[0], b[3] - b[1], 1e-6)
                val scale = (size - 2.0 * S3dRenderer.MARGIN) / extent
                fitScale[key.first] = minOf(fitScale[key.first] ?: scale, scale)
            }
        }
        var pixelsPerMetre = 0.0
        val rendered = tiles.zip(images).map { (keys, row) ->
            keys.zip(row).map { (key, tile) ->
                val (meshes, camera, b) = tile
                val scale = fitScale[key.first] ?: camera.scale
                if (pixelsPerMetre == 0.0) pixelsPerMetre = scale
                val scaled = Camera(camera.right, camera.down, camera.toward, scale)
                if (b == null) {
                    warnings += "Zoom ${key.first}, rotation ${key.second}: nothing to draw"
                    return@map BufferedImage(request.size ?: 16, request.size ?: 16, BufferedImage.TYPE_INT_ARGB)
                }
                val (w, h) = if (request.size != null) request.size!! to request.size!! else
                    (ceil((b[2] - b[0]) * scale).toInt() + 2 * S3dRenderer.MARGIN) to (ceil((b[3] - b[1]) * scale).toInt() + 2 * S3dRenderer.MARGIN)
                val ox = w / 2.0 - (b[0] + b[2]) / 2 * scale
                val oy = h / 2.0 - (b[1] + b[3]) / 2 * scale
                S3dRenderer.render(meshes, scaled, options, w, h, ox, oy, stats)
            }
        }
        val cellW = rendered.flatten().maxOf { it.width }
        val cellH = rendered.flatten().maxOf { it.height }
        val columns = rendered.maxOf { it.size }
        val sheet = BufferedImage(cellW * columns, cellH * rendered.size, BufferedImage.TYPE_INT_ARGB)
        val g = sheet.createGraphics()
        options.background?.let { g.color = java.awt.Color(it); g.fillRect(0, 0, sheet.width, sheet.height) }
        rendered.forEachIndexed { r, row ->
            row.forEachIndexed { c, image -> g.drawImage(image, c * cellW + (cellW - image.width) / 2, r * cellH + (cellH - image.height) / 2, null) }
        }
        g.dispose()
        if (clamped) warnings += "A model has fewer frames than frame ${request.frame}; its last frame was drawn"
        if (missing.isNotEmpty()) warnings += "Textures not found (drawn grey): ${missing.joinToString()}. Add packages or folders to texturePaths."
        val outputPath = writeBytes(request.outputPath, S3dBuilder.png(sheet))
        return RenderS3dResult(
            outputPath = outputPath.toString(), width = sheet.width, height = sheet.height, tiles = rendered.sumOf { it.size },
            trianglesDrawn = stats.triangles, pixelsPerMetre = pixelsPerMetre,
            texturesFound = found.toList(), texturesMissing = missing.toList(), warnings = warnings,
        )
    }

    override fun exportS3dObj(request: ExportS3dObjRequest): ExportS3dObjResult {
        requireS3dTgi(request.tgi)
        val warnings = mutableListOf<String>()
        val model = S3dMeshModel.fromS3d(decodeS3d(readPackage(request.path), request.tgi))
        if (request.frame !in 0 until model.frameCount) throw InputError("frame must be between 0 and ${model.frameCount - 1}")
        val objPath = Path.of(request.outputPath).toAbsolutePath().normalize()
        val directory = objPath.parent ?: Path.of("").toAbsolutePath()
        val stem = objPath.fileName.toString().substringBeforeLast('.')
        val mtlName = "$stem.mtl"
        val library = S3dTextureLibrary(handler, request.texturePaths, warnings)
        val names = HashSet<String>()
        val meshes = model.meshes.mapIndexedNotNull { i, mesh ->
            val frame = mesh.frames[request.frame].takeIf { it.indices.isNotEmpty() } ?: return@mapIndexedNotNull null
            var name = (mesh.name ?: "mesh_$i").replace(Regex("\\s+"), "_")
            if (!names.add(name)) name = "${name}_$i".also { names.add(it) }
            name to frame
        }
        fun materialName(frame: MFrame) = S3dMeshModel.texture(frame.material)?.let { "tex_%08X".format(it) } ?: "untextured"
        val mtl = StringBuilder("# Written by dbpf-mcp export_s3d_obj\n")
        val pngs = mutableListOf<String>()
        val missing = sortedSetOf<String>()
        meshes.map { it.second }.distinctBy(::materialName).forEach { frame ->
            val name = materialName(frame)
            mtl.append("newmtl ").append(name).append("\nKd 1.000 1.000 1.000\n")
            val id = S3dMeshModel.texture(frame.material) ?: return@forEach
            val texture = library.find(Path.of(request.path), request.tgi.group, id)
            if (texture == null) {
                missing += formatHex32(id)
                return@forEach
            }
            val png = writeBytes(directory.resolve("$name.png").toString(), S3dBuilder.png(texture.image.toBufferedImage()))
            pngs += png.toString()
            mtl.append("map_Kd ").append(png.fileName).append('\n')
            if (S3dMeshModel.hasFlag(frame.material, 0) || S3dMeshModel.hasFlag(frame.material, 4)) mtl.append("map_d ").append(png.fileName).append('\n')
        }
        writeBytes(objPath.toString(), ObjFormat.write(meshes, mtlName, ::materialName).toByteArray(StandardCharsets.UTF_8))
        val mtlPath = writeBytes(directory.resolve(mtlName).toString(), mtl.toString().toByteArray(StandardCharsets.UTF_8))
        if (missing.isNotEmpty()) warnings += "Textures not found: ${missing.joinToString()}. Add packages or folders to texturePaths."
        if (model.frameCount > 1) warnings += "The model has ${model.frameCount} frames; frame ${request.frame} was exported"
        return ExportS3dObjResult(
            objPath = objPath.toString(), mtlPath = mtlPath.toString(), texturePngs = pngs, meshCount = meshes.size,
            vertexCount = meshes.sumOf { it.second.vertices.size }, triangleCount = meshes.sumOf { it.second.indices.size / 3 },
            texturesMissing = missing.toList(), warnings = warnings,
        )
    }

    private class S3dSlot(val tgi: Tgi, val zoom: Int?, val rotation: Int, val model: MModel)

    private fun s3dSlots(variants: S3dVariants): List<Pair<Int?, Int>> = when (variants) {
        S3dVariants.SINGLE -> listOf(null to 0)
        S3dVariants.ZOOMS -> (1..5).map { it to 0 }
        S3dVariants.RKT1 -> (1..5).flatMap { zoom -> (0..3).map { zoom to it } }
    }

    /** Maxis' model families: +0x100 per zoom (zoom 1 first), +0x10 per rotation. */
    private fun slotTgi(base: Tgi, zoom: Int?, rotation: Int): Tgi {
        val instance = base.instance + ((zoom ?: 1) - 1) * 0x100L + rotation * 0x10L
        if (instance > 0xFFFF_FFFFL) throw InputError("The model family of ${formatTgi(base)} runs past instance FFFFFFFF")
        return base.copy(instance = instance)
    }

    private fun requireS3dTgi(tgi: Tgi) {
        if (tgi.type != SC4TypeIds.S3D || listOf(tgi.group, tgi.instance).any { it !in 0..0xFFFF_FFFFL }) {
            throw InputError("${formatTgi(tgi)} is not an S3D key (type 5AD0E817)")
        }
    }

    private fun parseTgiText(text: String): Tgi {
        val parts = text.trim().split('-', ':', ' ').filter { it.isNotEmpty() }
        if (parts.size != 3) throw InputError("TGI must be type-group-instance in hexadecimal: $text")
        val ids = parts.mapIndexed { i, p -> S3dBuilder.parseId(p, listOf("type", "group", "instance")[i]) }
        return Tgi(ids[0], ids[1], ids[2])
    }

    private fun decodeS3d(dbpf: io.github.memo33.scdbpf.DbpfFile, tgi: Tgi): S3d = try {
        decodeS3dEntry(findEntry(dbpf, tgi)).content()
    } catch (error: com.github.caspervg.dbpfmcp.core.DbpfException) {
        throw error
    } catch (exception: Exception) {
        throw DecodeError("Failed to decode S3D ${formatTgi(tgi)}", exception)
    }

    /** Prop exemplar after Maxis' Street4x1x2_Bench (0x2A8C0000), plus Previewable and families as NAM's own props. */
    private fun propExemplar(spec: S3dPropExemplarSpec, output: S3dOutputOptions, model: MModel): ExemplarWriteEntry {
        val key = when (output.variants) {
            S3dVariants.SINGLE -> 0x27812820L       // ResourceKeyType0: one model for all zooms and rotations
            S3dVariants.RKT1 -> 0x27812821L         // ResourceKeyType1: the 5 x 4 model family
            S3dVariants.ZOOMS -> throw InputError("A prop exemplar needs variants single or rkt1")
        }
        val size = spec.occupantSize?.also { if (it.size != 3) throw InputError("exemplar.occupantSize must be [x, y, z]") }
            ?: S3dMeshModel.bounds(model).let { b ->
                if (b == null) listOf(0.1, 0.1, 0.1) else listOf(
                    (b.max.x - b.min.x).toDouble(), (b.max.y - minOf(b.min.y, 0f)).toDouble(), (b.max.z - b.min.z).toDouble(),
                ).map { maxOf(0.1, it) }
            }
        val zooms = spec.appearanceZooms.also { z -> if (z.isEmpty() || z.any { it !in 1..5 }) throw InputError("exemplar.appearanceZooms must be zooms 1-5") }
        fun p(id: Long, type: String, vararg values: JsonElement) = ExemplarPropertyInput(id, type, values.toList())
        fun u(v: Long) = JsonPrimitive(v)
        val properties = listOfNotNull(
            p(0x10, "Uint32", u(0x1E)),
            p(0x20, "String", JsonPrimitive(spec.name)),
            p(0x0ABFC024, "Uint32", u(zooms.sumOf { 1L shl (it - 1) })),         // AppearanceZoomsFlag
            p(0x27812810, "Float32", *size.map { JsonPrimitive(it) }.toTypedArray()),   // Occupant Size
            p(key, "Uint32", u(SC4TypeIds.S3D), u(output.tgi.group), u(output.tgi.instance)),
            spec.families.takeIf { it.isNotEmpty() }?.let { f ->
                p(0x27812870, "Uint32", *f.map { u(S3dBuilder.parseId(it, "exemplar.families")) }.toTypedArray())
            },
            p(0x49A1E05A, "Uint32", u(0x49A1E995)),                             // Requester Satisfaction, as the bench
            p(0x4A89FCF3, "Bool", JsonPrimitive(spec.previewable)),             // Previewable
            p(0x69F14D33, "Bool", JsonPrimitive(spec.orientToSlope)),           // Orient To Slope
            p(0x8A5E5DB8, "Bool", JsonPrimitive(true)),                         // Is Ground Model
        )
        val tgi = Tgi(SC4TypeIds.EXEMPLAR, S3dBuilder.parseId(spec.group, "exemplar.group"), S3dBuilder.parseId(spec.instance, "exemplar.instance"))
        return ExemplarWriteEntry(tgi = tgi, properties = properties)
    }

    /** Encode, write and read back every S3D entry; the readback is what scdbpf and read_s3d see. */
    private fun writeS3dPackage(
        output: S3dOutputOptions,
        models: List<S3dSlot>,
        extra: List<BufferedEntry<out DbpfType>>,
        written: MutableList<S3dWrittenEntry>,
        warnings: MutableList<String>,
    ): WriteS3dResult {
        val all = models.map { it.tgi } + extra.map { tgiToDomain(it.tgi()) }
        all.groupBy { it }.filterValues { it.size > 1 }.keys.firstOrNull()?.let {
            throw InputError("Two written entries share TGI ${formatTgi(it)}")
        }
        val s3dEntries = models.map { BufferedEntry.apply(domainToScTgi(it.tgi), S3dMeshModel.toS3d(it.model), output.compressed) }
        val (file, count) = writeDbpfPackage(output.outputPath, output.overwrite, output.merge, s3dEntries + extra)
        val readBack = readPackage(file.absolutePath)
        val entries = models.map { slot ->
            val model = try {
                S3dMeshModel.fromS3d(decodeS3d(readBack, slot.tgi))
            } catch (exception: Exception) {
                throw PackageError("The written S3D ${formatTgi(slot.tgi)} does not read back: ${exception.message}", exception)
            }
            S3dWrittenEntry(
                tgi = slot.tgi, kind = KnownEntryKind.S3D, zoom = slot.zoom, rotation = slot.zoom?.let { slot.rotation },
                meshCount = model.meshes.size,
                vertexCount = model.meshes.sumOf { m -> m.frames.sumOf { it.vertices.size } },
                triangleCount = model.meshes.sumOf { m -> m.frames.sumOf { it.indices.size / 3 } },
                bounds = S3dMeshModel.bounds(model),
            )
        }
        return WriteS3dResult(file.absolutePath, entries + written, count, file.length(), warnings.distinct())
    }

    override fun readS3d(request: ReadS3dRequest): S3dModel {
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)

        if (tgiToDomain(entry.tgi()).type != SC4TypeIds.S3D) {
            throw InputError("Requested entry is not an S3D entry")
        }

        val s3dEntry = try {
            decodeS3dEntry(entry)
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode S3D ${request.tgi}", exception)
        }

        val s3d = s3dEntry.content()
        val vertGroups = CollectionConverters.asJava(s3d.vert()).mapIndexed { index, group ->
            S3dVertGroupSummary(index = index, vertexCount = CollectionConverters.asJava(group).size)
        }
        val indxGroups = CollectionConverters.asJava(s3d.indx()).mapIndexed { index, group ->
            S3dIndxGroupSummary(index = index, indexCount = CollectionConverters.asJava(group).size)
        }
        val primGroups = CollectionConverters.asJava(s3d.prim()).mapIndexed { index, group ->
            val primitives = CollectionConverters.asJava(group).map { prim ->
                S3dPrimSummary(
                    type = prim.primType().toString(),
                    firstIndex = prim.firstIndx(),
                    indexCount = prim.numIndxs(),
                )
            }
            S3dPrimGroupSummary(
                index = index,
                primitiveCount = primitives.size,
                primitives = primitives,
            )
        }
        val matsGroups = CollectionConverters.asJava(s3d.mats()).mapIndexed { index, group ->
            val materials = CollectionConverters.asJava(group.materials()).map { material ->
                S3dMaterialSummary(
                    id = formatHex32(unsignedInt(material.id())),
                    wrapU = material.wrapU().toString(),
                    wrapV = material.wrapV().toString(),
                    magFilter = material.magFilter().toString(),
                    minFilter = material.minFilter().toString(),
                    animRate = material.animRate().toInt(),
                    animMode = material.animMode().toInt(),
                    name = scalaOptionToNullable(material.name()),
                )
            }
            S3dMatsGroupSummary(
                index = index,
                flags = CollectionConverters.asJava(group.flags()).map { it.toString() }.sorted(),
                alphaFunc = group.alphaFunc().toString(),
                depthFunc = group.depthFunc().toString(),
                sourceBlend = group.sourceBlend().toString(),
                destBlend = group.destBlend().toString(),
                alphaThreshold = group.alphaThreshold().toInt(),
                materialCount = materials.size,
                materials = materials,
            )
        }
        val animGroups = CollectionConverters.asJava(s3d.anim().groups()).mapIndexed { index, group ->
            S3dAnimGroupSummary(
                index = index,
                name = scalaOptionToNullable(group.name()),
                flags = group.flags(),
                frameBlockCount = CollectionConverters.asJava(group.vertBlock()).size,
            )
        }
        val props = CollectionConverters.asJava(s3d.prop()).map { prop ->
            S3dPropSummary(
                meshIndex = prop.meshIndex().toInt(),
                frameIndex = prop.frameIndex().toInt(),
                assignmentType = prop.assignmentType(),
                assignedValue = prop.assignedValue(),
            )
        }
        val regpGroups = CollectionConverters.asJava(s3d.regp()).map { group ->
            S3dRegpSummary(
                name = group.name(),
                transformCount = CollectionConverters.asJava(group.translations()).size,
            )
        }

        return S3dModel(
            tgi = request.tgi,
            vertGroupCount = vertGroups.size,
            indxGroupCount = indxGroups.size,
            primGroupCount = primGroups.size,
            matsGroupCount = matsGroups.size,
            propCount = props.size,
            regpCount = regpGroups.size,
            totalVertices = vertGroups.sumOf { it.vertexCount },
            totalIndices = indxGroups.sumOf { it.indexCount },
            totalPrimitives = primGroups.sumOf { it.primitiveCount },
            animFrameCount = s3d.anim().numFrames().toInt(),
            animFrameRate = s3d.anim().frameRate().toInt(),
            animPlayMode = s3d.anim().playMode().toString(),
            animDisplacement = s3d.anim().displacement(),
            vertGroups = vertGroups,
            indxGroups = indxGroups,
            primGroups = primGroups,
            matsGroups = matsGroups,
            animGroups = animGroups,
            props = props,
            regpGroups = regpGroups,
        )
    }

    override fun readFsh(request: ReadFshRequest): FshModel {
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)

        if (tgiToDomain(entry.tgi()).type != SC4TypeIds.FSH) {
            throw InputError("Requested entry is not an FSH entry")
        }

        val fshEntry = try {
            decodeFshEntry(entry)
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode FSH ${request.tgi}", exception)
        }

        val fsh = fshEntry.content()
        val elements = CollectionConverters.asJava(fsh.elements()).mapIndexed { index, element ->
            val images = CollectionConverters.asJava(element.images()).mapIndexed { imageIndex, image ->
                FshImageSummary(
                    index = imageIndex,
                    width = image.width(),
                    height = image.height(),
                    mipLevel = imageIndex,
                )
            }
            FshElementSummary(
                index = index,
                format = element.format().toString(),
                label = scalaOptionToNullable(element.label()),
                imageCount = images.size,
                images = images,
            )
        }
        val preview = if (request.previewElementIndex != null || request.previewImageIndex != null) {
            renderFshImage(
                tgi = request.tgi,
                fsh = fsh,
                elementIndex = request.previewElementIndex ?: 0,
                imageIndex = request.previewImageIndex ?: 0,
            )
        } else {
            null
        }

        return FshModel(
            tgi = request.tgi,
            dirId = fsh.dirId().toString(),
            elementCount = elements.size,
            imageCount = elements.sumOf { it.imageCount },
            elements = elements,
            preview = preview,
        )
    }

    override fun readImageEntry(request: ReadImageEntryRequest): ImageEntryModel {
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)
        val kind = kindForType(request.tgi.type)
        return when (request.tgi.type) {
            SC4TypeIds.PNG -> readNativePngEntry(entry, request.tgi)
            SC4TypeIds.FSH -> {
                val fshEntry = try {
                    decodeFshEntry(entry)
                } catch (exception: Exception) {
                    throw DecodeError("Failed to decode FSH ${request.tgi}", exception)
                }
                renderFshImage(
                    tgi = request.tgi,
                    fsh = fshEntry.content(),
                    elementIndex = request.elementIndex ?: 0,
                    imageIndex = request.imageIndex ?: 0,
                )
            }
            else -> throw InputError("Requested entry is not an image entry: ${kind.name}")
        }
    }

    override fun exportFshPng(request: ExportFshPngRequest): ExportedFileModel {
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)
        if (request.tgi.type != SC4TypeIds.FSH) {
            throw InputError("Requested entry is not an FSH entry")
        }
        val fshEntry = try {
            decodeFshEntry(entry)
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode FSH ${request.tgi}", exception)
        }
        val image = renderFshImage(
            tgi = request.tgi,
            fsh = fshEntry.content(),
            elementIndex = request.elementIndex ?: 0,
            imageIndex = request.imageIndex ?: 0,
        )
        val outputPath = writeBytes(request.outputPath, Base64.getDecoder().decode(image.payloadBase64))
        return ExportedFileModel(
            tgi = request.tgi,
            kind = KnownEntryKind.FSH,
            format = "png",
            outputPath = outputPath.toAbsolutePath().toString(),
            bytesWritten = Files.size(outputPath),
        )
    }

    override fun describeProperty(request: DescribePropertyRequest): PropertyDescription =
        describeProperty(request.id)
            ?: throw InputError("Unknown property ID: ${request.id.toULong().toString(16).uppercase()}")

    override fun findProperties(request: FindPropertiesRequest): FindPropertiesResult {
        val matches = findProperties(request.query)
        return FindPropertiesResult(total = matches.size, properties = matches.take(request.limit ?: 50))
    }

    override fun decodePropertyValue(request: DecodePropertyValueRequest): DecodedPropertyModel =
        decodePropertyValue(request.id, request.values)
            ?: throw InputError("Unknown property ID: ${request.id.toULong().toString(16).uppercase()}")

    override fun decodeQfs(request: DecodeQfsRequest): QfsDecodedModel {
        val maxBytes = request.maxBytes
        if (maxBytes != null && maxBytes <= 0) {
            throw InputError("maxBytes must be > 0")
        }
        val input = try {
            Base64.getDecoder().decode(request.payloadBase64)
        } catch (_: IllegalArgumentException) {
            throw InputError("payloadBase64 is not valid base64")
        }
        val offset = when (request.hasDbpfSizePrefix) {
            true -> 4
            false -> 0
            null -> when {
                QfsDecoder.isQfsCompressed(input, 0) -> 0
                input.size >= 6 && QfsDecoder.isQfsCompressed(input, 4) -> 4
                else -> 0
            }
        }
        if (offset == 4 && input.size < 6) {
            throw DecodeError("QFS payload is too short for a DBPF compressed-size prefix")
        }
        val decoded = QfsDecoder.decode(input, offset)
            ?: throw DecodeError("Input is not a valid QFS stream")
        val slice = if (maxBytes != null && decoded.bytes.size > maxBytes) decoded.bytes.copyOf(maxBytes) else decoded.bytes
        return QfsDecodedModel(
            compressedSize = input.size,
            decodedSize = decoded.bytes.size,
            declaredDecodedSize = decoded.declaredSize,
            hasDbpfSizePrefix = offset == 4,
            extendedHeader = decoded.extendedHeader,
            payloadBase64 = Base64.getEncoder().encodeToString(slice),
            payloadHexPreview = slice.joinToString("") { byte -> "%02X".format(byte) },
            utf8Preview = utf8Preview(slice),
        )
    }

    override fun readKeyCfg(request: ReadKeyCfgRequest): KeyCfgModel {
        val (bytes, compressed) = readDecompressedEntry(request.path, request.tgi, "KEYCFG")
        return decodeKeyCfgPayload(bytes = bytes, compressed = compressed, tgi = request.tgi)
    }

    override fun readCursor(request: ReadCursorRequest): CursorModel {
        val (bytes, compressed) = readDecompressedEntry(request.path, request.tgi, "cursor")
        return decodeCursorPayload(bytes = bytes, compressed = compressed, tgi = request.tgi)
    }

    private fun readDecompressedEntry(path: String, tgi: Tgi, kind: String): Pair<ByteArray, Boolean> {
        val dbpf = readPackage(path)
        val entry = findEntry(dbpf, tgi)
        val rawEntry = try {
            entry.toRawEntry(handler) as RawEntry
        } catch (exception: Exception) {
            throw DecodeError("Failed to read $kind resource ${formatTgi(tgi)}", exception)
        }
        val storedBytes = Input.slurpBytes(rawEntry.input(), handler) as ByteArray
        return decodeTextEntryPayload(storedBytes, tgi) to rawEntry.compressed()
    }

    override fun readRawEntry(request: ReadRawEntryRequest): RawEntryModel {
        val maxBytes = request.maxBytes
        if (maxBytes != null && maxBytes <= 0) {
            throw InputError("maxBytes must be > 0")
        }
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)
        val rawEntry = try {
            entry.toRawEntry(handler) as RawEntry
        } catch (exception: Exception) {
            throw DecodeError("Failed to read raw entry ${request.tgi}", exception)
        }
        val bytes = Input.slurpBytes(rawEntry.input(), handler) as ByteArray
        val slice = if (maxBytes != null && bytes.size > maxBytes) bytes.copyOf(maxBytes) else bytes
        return RawEntryModel(
            tgi = request.tgi,
            kind = kindForType(request.tgi.type),
            compressed = rawEntry.compressed(),
            size = bytes.size,
            payloadBase64 = Base64.getEncoder().encodeToString(slice),
            payloadHexPreview = slice.joinToString("") { byte -> "%02X".format(byte) },
            utf8Preview = utf8Preview(slice),
        )
    }

    override fun writeExemplars(request: WriteExemplarsRequest): WriteExemplarsResult {
        if (request.entries.isEmpty()) {
            throw InputError("entries must not be empty")
        }
        val seenEntryTgis = mutableSetOf<Tgi>()
        request.entries.forEach { entry ->
            if (!seenEntryTgis.add(entry.tgi)) {
                throw InputError("Duplicate TGI ${formatTgi(entry.tgi)} in entries")
            }
        }
        val warnings = mutableListOf<String>()
        val newEntries = request.entries.map { entry ->
            buildBufferedExemplarEntry(entry, request.compressed, request.validateAgainstRegistry, warnings)
        }
        val (outputFile, entryCount) = writeDbpfPackage(
            outputPath = request.outputPath,
            overwrite = request.overwrite,
            merge = request.merge,
            newEntries = newEntries,
        )
        return WriteExemplarsResult(
            outputPath = outputFile.absolutePath,
            entryCount = entryCount,
            bytesWritten = outputFile.length(),
            warnings = warnings,
        )
    }

    override fun readRul0(request: ReadRul0Request): ReadRul0Result = rulTools.readRul0(request)

    override fun readRul1(request: ReadRulLinesRequest): ReadRulLinesResult = rulTools.readRul1(request)

    override fun readRul2(request: ReadRulLinesRequest): ReadRulLinesResult = rulTools.readRul2(request)

    override fun checkRul2(request: CheckRul2Request): CheckRul2Result = rulTools.checkRul2(request)

    override fun searchRul(request: SearchRulRequest): SearchRulResult = rulTools.searchRul(request)

    /** The bytes of a text entry, with QFS removed. */
    private fun readTextEntry(path: String, tgi: Tgi): ByteArray {
        val entry = findEntry(readPackage(path), tgi)
        val rawEntry = try {
            entry.toRawEntry(handler) as RawEntry
        } catch (exception: Exception) {
            throw DecodeError("Failed to read entry $tgi", exception)
        }
        return decodeTextEntryPayload(Input.slurpBytes(rawEntry.input(), handler) as ByteArray, tgi)
    }

    override fun patchExemplar(request: PatchExemplarRequest): PatchExemplarResult {
        if (request.set.isEmpty() && request.remove.isEmpty()) {
            throw InputError("Give at least one property in set or remove")
        }
        val setIds = request.set.map { it.id }
        setIds.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.firstOrNull()?.let {
            throw InputError("Property ${formatHex32(it)} is in set more than once")
        }
        request.remove.firstOrNull { it in setIds }?.let {
            throw InputError("Property ${formatHex32(it)} is in both set and remove")
        }

        val source = findEntry(readPackage(request.sourcePath), request.tgi)
        val type = tgiToDomain(source.tgi()).type
        if (type != SC4TypeIds.EXEMPLAR && type != SC4TypeIds.COHORT) {
            throw InputError("Entry ${request.tgi} is not an exemplar or a cohort")
        }
        val exemplar = try {
            decodeExemplarEntry(source).content()
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode exemplar ${request.tgi}", exception)
        }

        val outputTgi = request.outputTgi ?: request.tgi
        val warnings = mutableListOf<String>()
        val changes = mutableListOf<PropertyChange>()
        val existing = scalaMapEntries(exemplar.properties()).associate { (id, list) -> id.toLong() to list }
        val removeIds = request.remove.toSet()
        removeIds.filter { it !in existing }.forEach {
            warnings += "Property ${formatHex32(it)} is not in the source exemplar, so there is nothing to remove."
        }
        val newProperties = existing.filterKeys { it !in removeIds }.toMutableMap()
        existing.filterKeys { it in removeIds }.forEach { (id, list) ->
            changes += PropertyChange(id, propertyName(id), "removed", before = propertyValues(list))
        }
        request.set.forEach { property ->
            val old = existing[property.id]
            // Keep the type of the property being replaced, unless the caller gives one.
            val input = if (property.type == null && old != null) {
                property.copy(type = canonicalPropertyType(old.valueType().toString()))
            } else {
                property
            }
            val list = buildPropertyList(outputTgi, input, request.validateAgainstRegistry, warnings)
            newProperties[property.id] = list
            changes += PropertyChange(
                id = property.id,
                name = propertyName(property.id),
                change = if (old == null) "added" else "changed",
                before = old?.let(::propertyValues),
                after = propertyValues(list),
            )
        }

        val scalaProps = CollectionConverters.asScala(
            newProperties.map { (id, list) -> Tuple2(UInt(id.toInt()), list) },
        ) as IterableOnce<Tuple2<UInt, DbpfProperty.PropertyList<*>>>
        val patched = ScExemplarObject.`MODULE$`.apply(exemplar.parent(), exemplar.isCohort(), scalaProps)
        val (outputFile, entryCount) = writeDbpfPackage(
            outputPath = request.outputPath,
            overwrite = request.overwrite,
            merge = request.merge,
            newEntries = listOf(BufferedEntry.apply(domainToScTgi(outputTgi), patched, request.compressed)),
        )
        return PatchExemplarResult(
            outputPath = outputFile.absolutePath,
            outputTgi = outputTgi,
            entryCount = entryCount,
            bytesWritten = outputFile.length(),
            changes = changes.sortedBy { it.id },
            unchangedPropertyCount = newProperties.size - changes.count { it.change != "removed" },
            warnings = warnings,
        )
    }

    override fun writeLText(request: WriteLTextRequest): WriteLTextResult {
        if (request.entries.isEmpty()) {
            throw InputError("entries must not be empty")
        }
        val seenEntryTgis = mutableSetOf<Tgi>()
        request.entries.forEach { entry ->
            if (!seenEntryTgis.add(entry.tgi)) {
                throw InputError("Duplicate TGI ${formatTgi(entry.tgi)} in entries")
            }
        }
        val newEntries = request.entries.map { entry ->
            BufferedEntry.apply(domainToScTgi(entry.tgi), LText.apply(entry.text, ScLTextFormatObject.`MODULE$`.Utf16()), request.compressed)
        }
        val (outputFile, entryCount) = writeDbpfPackage(
            outputPath = request.outputPath,
            overwrite = request.overwrite,
            merge = request.merge,
            newEntries = newEntries,
        )
        return WriteLTextResult(
            outputPath = outputFile.absolutePath,
            entryCount = entryCount,
            bytesWritten = outputFile.length(),
        )
    }

    override fun writeFsh(request: WriteFshRequest): WriteFshResult {
        if (request.entries.isEmpty()) {
            throw InputError("entries must not be empty")
        }
        val seenEntryTgis = mutableSetOf<Tgi>()
        request.entries.forEach { entry ->
            if (!seenEntryTgis.add(entry.tgi)) {
                throw InputError("Duplicate TGI ${formatTgi(entry.tgi)} in entries")
            }
        }
        val warnings = mutableListOf<String>()
        val newEntries = request.entries.map { entry -> buildBufferedFshEntry(entry, request.compressed, warnings) }
        val (outputFile, entryCount) = writeDbpfPackage(
            outputPath = request.outputPath,
            overwrite = request.overwrite,
            merge = request.merge,
            newEntries = newEntries,
        )
        return WriteFshResult(
            outputPath = outputFile.absolutePath,
            entryCount = entryCount,
            bytesWritten = outputFile.length(),
            warnings = warnings,
        )
    }

    private fun writeDbpfPackage(
        outputPath: String,
        overwrite: Boolean,
        merge: Boolean,
        newEntries: List<BufferedEntry<out DbpfType>>,
        fixedDate: UInt? = null,
    ): Pair<File, Int> {
        val outputFile = Path.of(outputPath).toAbsolutePath().normalize().toFile()
        if (!merge && outputFile.exists() && !overwrite) {
            throw InputError(
                "Output file already exists: ${outputFile.absolutePath}. " +
                    "Set overwrite=true to replace it entirely, or merge=true to patch/append entries into it.",
            )
        }
        outputFile.parentFile?.let { it.mkdirs() }

        val newTgis = newEntries.map { tgiToDomain(it.tgi()) }.toSet()
        val entriesToWrite: List<io.github.memo33.scdbpf.DbpfEntry> = if (merge && outputFile.exists()) {
            val existing = readPackage(outputFile.absolutePath)
            val kept = CollectionConverters.asJava(existing.entries())
                .map { it as StreamedEntry }
                .filter { entry ->
                    val tgi = tgiToDomain(entry.tgi())
                    tgi.type != DBPF_DIRECTORY_TYPE && tgi !in newTgis
                }
            (kept as List<io.github.memo33.scdbpf.DbpfEntry>) + (newEntries as List<io.github.memo33.scdbpf.DbpfEntry>)
        } else {
            newEntries
        }

        try {
            ScDbpfFileObject.`MODULE$`.write(
                CollectionConverters.asScala(entriesToWrite),
                outputFile,
                ScalaOption.apply(fixedDate),
                ScalaOption.apply(fixedDate),
                handler,
            )
        } catch (exception: Exception) {
            throw PackageError(
                "Failed to write DBPF package to ${outputFile.absolutePath}: ${exception.message}",
                exception,
            )
        }

        return outputFile to entriesToWrite.size
    }

    private fun buildBufferedFshEntry(
        entry: FshWriteEntry,
        compressed: Boolean,
        warnings: MutableList<String>,
    ): BufferedEntry<Fsh> {
        if (entry.elements.isEmpty()) {
            throw InputError("FSH entry ${formatTgi(entry.tgi)} must declare at least one element")
        }
        val dirId = buildFshDirId(entry.dirId, entry.tgi)
        val elements = entry.elements.map { buildFshElement(entry.tgi, it, warnings) }
        val fsh = Fsh.apply(CollectionConverters.asScala(elements).toIndexedSeq(), dirId)
        return BufferedEntry.apply(domainToScTgi(entry.tgi), fsh, compressed)
    }

    private fun buildFshElement(
        tgi: Tgi,
        elementInput: FshElementInput,
        warnings: MutableList<String>,
    ): Fsh.FshElement {
        if (elementInput.imagesPngBase64.isEmpty()) {
            throw InputError(
                "FSH element on entry ${formatTgi(tgi)} must declare at least one PNG image (mip level 0 = full resolution)",
            )
        }
        val formatName = elementInput.format.trim()
        val fmt = buildFshFmtVal(formatName, tgi)
        val isDxt = formatName == "Dxt1" || formatName == "Dxt3" || formatName == "Dxt5"
        val decoded = elementInput.imagesPngBase64.mapIndexed { index, base64 ->
            val bytes = try {
                Base64.getDecoder().decode(base64)
            } catch (exception: IllegalArgumentException) {
                throw InputError("FSH element image at mip $index on entry ${formatTgi(tgi)} is not valid base64")
            }
            ImageIO.read(ByteArrayInputStream(bytes))
                ?: throw InputError("FSH element image at mip $index on entry ${formatTgi(tgi)} could not be decoded as PNG")
        }
        val baseWidth = decoded[0].width
        val baseHeight = decoded[0].height
        decoded.forEachIndexed { index, image ->
            val expectedWidth = maxOf(1, baseWidth shr index)
            val expectedHeight = maxOf(1, baseHeight shr index)
            if (image.width != expectedWidth || image.height != expectedHeight) {
                throw InputError(
                    "FSH element image at mip $index on entry ${formatTgi(tgi)} is ${image.width}x${image.height}, " +
                        "expected ${expectedWidth}x${expectedHeight} for a mip chain halving down from " +
                        "${baseWidth}x${baseHeight} at mip 0",
                )
            }
            if (isDxt && (image.width % 4 != 0 || image.height % 4 != 0)) {
                throw InputError(
                    "FSH element image at mip $index on entry ${formatTgi(tgi)} is ${image.width}x${image.height}, " +
                        "but $formatName requires both dimensions to be multiples of 4",
                )
            }
        }
        if (decoded.size == 1) {
            warnings += "FSH element on entry ${formatTgi(tgi)}: only 1 mip level (full resolution) provided; " +
                "the game will generate no additional mip levels for this element."
        }
        val images = decoded.map(::toScalaRgbaImage)
        val labelOption: ScalaOption<String> = elementInput.label?.let { ScalaOption.apply(it) } ?: ScalaOption.empty()
        return Fsh.FshElement(CollectionConverters.asScala(images), fmt, labelOption, ScalaOption.empty(), ScalaOption.empty())
    }

    private fun toScalaRgbaImage(bufferedImage: BufferedImage): Image<RGBA> {
        val w = bufferedImage.width
        val h = bufferedImage.height
        return object : Image<RGBA> {
            override fun width(): Int = w
            override fun height(): Int = h
            override fun apply(x: Int, y: Int): RGBA {
                val argb = bufferedImage.getRGB(x, y)
                val a = (argb ushr 24) and 0xFF
                val r = (argb ushr 16) and 0xFF
                val g = (argb ushr 8) and 0xFF
                val b = argb and 0xFF
                return RGBA((a shl 24) or (b shl 16) or (g shl 8) or r)
            }
        }
    }

    private fun buildFshFmtVal(name: String, tgi: Tgi): ScFshFmtVal = when (name) {
        "Dxt1" -> ScFshFormatObject.`MODULE$`.Dxt1()
        "Dxt3" -> ScFshFormatObject.`MODULE$`.Dxt3()
        "Dxt5" -> ScFshFormatObject.`MODULE$`.Dxt5()
        "A8R8G8B8" -> ScFshFormatObject.`MODULE$`.A8R8G8B8()
        "A0R8G8B8" -> ScFshFormatObject.`MODULE$`.A0R8G8B8()
        "A1R5G5B5" -> ScFshFormatObject.`MODULE$`.A1R5G5B5()
        "A0R5G6B5" -> ScFshFormatObject.`MODULE$`.A0R5G6B5()
        "A4R4G4B4" -> ScFshFormatObject.`MODULE$`.A4R4G4B4()
        else -> throw InputError(
            "Unsupported FSH format '$name' on entry ${formatTgi(tgi)}. Supported: Dxt1, Dxt3, Dxt5, A8R8G8B8, " +
                "A0R8G8B8, A1R5G5B5, A0R5G6B5, A4R4G4B4.",
        )
    }

    private fun buildFshDirId(name: String, tgi: Tgi): ScFshDirVal = when (name.trim().uppercase()) {
        "G354" -> ScFshDirIdObject.`MODULE$`.G354()
        "G264" -> ScFshDirIdObject.`MODULE$`.G264()
        "G266" -> ScFshDirIdObject.`MODULE$`.G266()
        "G290" -> ScFshDirIdObject.`MODULE$`.G290()
        "G315" -> ScFshDirIdObject.`MODULE$`.G315()
        "GIMX" -> ScFshDirIdObject.`MODULE$`.GIMX()
        "G344" -> ScFshDirIdObject.`MODULE$`.G344()
        "G231" -> ScFshDirIdObject.`MODULE$`.G231()
        "G341" -> ScFshDirIdObject.`MODULE$`.G341()
        "G349" -> ScFshDirIdObject.`MODULE$`.G349()
        "G352" -> ScFshDirIdObject.`MODULE$`.G352()
        "G357" -> ScFshDirIdObject.`MODULE$`.G357()
        else -> throw InputError(
            "Unsupported FSH directory id '$name' on entry ${formatTgi(tgi)}. Supported: G354, G264, G266, G290, " +
                "G315, GIMX, G344, G231, G341, G349, G352, G357.",
        )
    }

    override fun readIni(request: ReadIniRequest): ReadIniResult {
        val dbpf = readPackage(request.path)
        val entry = findEntry(dbpf, request.tgi)
        val rawEntry = try {
            entry.toRawEntry(handler) as RawEntry
        } catch (exception: Exception) {
            throw DecodeError("Failed to read Network INI resource ${formatTgi(request.tgi)}", exception)
        }
        val storedBytes = Input.slurpBytes(rawEntry.input(), handler) as ByteArray
        val textBytes = decodeTextEntryPayload(storedBytes, request.tgi)
        return ReadIniResult(
            path = File(request.path).absolutePath,
            tgi = request.tgi,
            compressed = rawEntry.compressed(),
            size = textBytes.size,
            text = String(textBytes, StandardCharsets.UTF_8),
        )
    }

    override fun writeIni(request: WriteIniRequest): WriteIniResult {
        if (request.text.isEmpty()) {
            throw InputError("text must not be empty")
        }
        val entry = BufferedEntry.apply(
            domainToScTgi(request.tgi),
            RawType.apply(request.text.toByteArray(StandardCharsets.UTF_8)),
            request.compressed,
        )
        val (outputFile, entryCount) = writeDbpfPackage(
            outputPath = request.outputPath,
            overwrite = request.overwrite,
            merge = request.merge,
            newEntries = listOf(entry),
        )
        return WriteIniResult(
            outputPath = outputFile.absolutePath,
            tgi = request.tgi,
            entryCount = entryCount,
            bytesWritten = outputFile.length(),
        )
    }

    override fun writeRawEntries(request: WriteRawEntriesRequest): WriteRawEntriesResult {
        if (request.entries.isEmpty()) {
            throw InputError("entries must not be empty")
        }
        val seenEntryTgis = mutableSetOf<Tgi>()
        request.entries.forEach { entry ->
            if (!seenEntryTgis.add(entry.tgi)) {
                throw InputError("Duplicate TGI ${formatTgi(entry.tgi)} in entries")
            }
        }
        val newEntries = request.entries.map { entry -> buildBufferedRawEntry(entry, request.compressed) }
        val (outputFile, entryCount) = writeDbpfPackage(
            outputPath = request.outputPath,
            overwrite = request.overwrite,
            merge = request.merge,
            newEntries = newEntries,
        )
        return WriteRawEntriesResult(
            outputPath = outputFile.absolutePath,
            entryCount = entryCount,
            bytesWritten = outputFile.length(),
        )
    }

    private fun buildBufferedRawEntry(entry: RawWriteEntry, compressed: Boolean): BufferedEntry<DbpfType> {
        val bytes = try {
            Base64.getDecoder().decode(entry.payloadBase64)
        } catch (exception: IllegalArgumentException) {
            throw InputError("Entry ${formatTgi(entry.tgi)} payloadBase64 is not valid base64")
        }
        return BufferedEntry.apply(domainToScTgi(entry.tgi), RawType.apply(bytes), compressed)
    }

    override fun exportPackageToFolder(request: ExportPackageToFolderRequest): ExportPackageToFolderResult {
        val dbpf = readPackage(request.path)
        val outputDir = Path.of(request.outputDir).toAbsolutePath().normalize()
        if (Files.exists(outputDir) && !Files.isDirectory(outputDir)) {
            throw InputError("outputDir is a file, not a folder: $outputDir")
        }
        val filesBefore = if (Files.isDirectory(outputDir)) listFilesSorted(outputDir) else emptyList()
        if (filesBefore.isNotEmpty() && !request.overwrite) {
            throw InputError(
                "Output folder is not empty: $outputDir. Set overwrite=true to write into it. " +
                    "Files of entries that are not in the package stay, and build_package_from_folder includes them.",
            )
        }

        val warnings = mutableListOf<String>()
        // A package can hold a TGI more than once. The folder can hold each TGI only once.
        val entriesByTgi = linkedMapOf<Tgi, StreamedEntry>()
        CollectionConverters.asJava(dbpf.entries()).map { it as StreamedEntry }.forEach { entry ->
            val tgi = tgiToDomain(entry.tgi())
            if (tgi.type == DBPF_DIRECTORY_TYPE) {
                return@forEach
            }
            if (entriesByTgi.put(tgi, entry) != null) {
                warnings += "The package holds ${formatTgi(tgi)} more than once. The folder holds only the last copy."
            }
        }

        var textExemplarCount = 0
        var ltextCount = 0
        var rawCount = 0
        val folders = sortedMapOf<String, Int>()
        val writtenTgiFiles = mutableSetOf<Path>()
        val notAsText = mutableListOf<NotAsText>()
        entriesByTgi.forEach { (tgi, entry) ->
            val bytes = try {
                uncompressedBytes(entry)
            } catch (exception: Exception) {
                throw DecodeError("Failed to read entry ${formatTgi(tgi)}: ${exception.message}", exception)
            }
            val exported = exemplarFolderFile(tgi, bytes, notAsText)?.also { textExemplarCount++ }
                ?: ltextFolderFile(tgi, bytes, notAsText)?.also { ltextCount++ }
                ?: FolderFile(
                    label = PackageFolderLayout.folderName(tgi.type),
                    extension = PackageFolderLayout.rawExtension(tgi.type, bytes),
                    bytes = bytes,
                ).also { rawCount++ }
            val folderName = PackageFolderLayout.folderName(tgi.type)
            val dataFile = outputDir.resolve(folderName)
                .resolve(PackageFolderLayout.fileName(exported.label, tgi, exported.extension))
            val tgiFile = dataFile.resolveSibling(dataFile.fileName.toString() + PackageFolderLayout.TGI_SUFFIX)
            writeBytes(dataFile.toString(), exported.bytes)
            writeBytes(tgiFile.toString(), PackageFolderLayout.tgiFileText(tgi).toByteArray(StandardCharsets.US_ASCII))
            writtenTgiFiles.add(tgiFile)
            folders.merge(folderName, 1, Int::plus)
        }

        notAsText.groupBy { it.kind }.forEach { (kind, items) ->
            val reasons = items.map { it.problem }.distinct()
            warnings += "${items.size} $kind entries are not converted. Their bytes are written unchanged " +
                "(with a text extension if they are text), and the build copies them unchanged. Reasons: " +
                reasons.take(5).joinToString("; ") + (if (reasons.size > 5) "; ..." else "") +
                ". TGIs: " + items.take(MAX_LISTED_FILES).joinToString(", ") { formatTgi(it.tgi) } +
                if (items.size > MAX_LISTED_FILES) ", ..." else ""
        }

        val staleTgiFiles = filesBefore.filter { isTgiFile(it) && it !in writtenTgiFiles }
        if (staleTgiFiles.isNotEmpty()) {
            warnings += "${staleTgiFiles.size} .TGI files were in the folder before and were not written now. " +
                "Their entry is not in the package, or its file name changed (for example a new Exemplar Name). " +
                "build_package_from_folder includes them, and stops if a TGI is in two files. Delete them with " +
                "their data files: " +
                staleTgiFiles.take(MAX_LISTED_FILES).joinToString(", ") { outputDir.relativize(it).toString() } +
                if (staleTgiFiles.size > MAX_LISTED_FILES) ", ..." else ""
        }

        return ExportPackageToFolderResult(
            outputDir = outputDir.toString(),
            entryCount = entriesByTgi.size,
            textExemplarCount = textExemplarCount,
            ltextCount = ltextCount,
            rawCount = rawCount,
            folders = folders,
            warnings = warnings,
        )
    }

    override fun buildPackageFromFolder(request: BuildPackageFromFolderRequest): BuildPackageFromFolderResult {
        val root = Path.of(request.folder).toAbsolutePath().normalize()
        if (!Files.isDirectory(root)) {
            throw InputError("Folder not found: $root")
        }
        val files = listFilesSorted(root)
        val tgiFiles = files.filter(::isTgiFile)
        if (tgiFiles.isEmpty()) {
            throw InputError(
                "No .TGI files in $root. Each entry needs a data file, and next to it a <data file>.TGI file " +
                    "with three hex lines: type, group, instance.",
            )
        }

        val warnings = mutableListOf<String>()
        val sources = mutableMapOf<Tgi, Path>()
        var exemplarCount = 0
        var ltextCount = 0
        var rawCount = 0
        val newEntries = tgiFiles.mapNotNull { tgiFile ->
            val tgiName = tgiFile.fileName.toString()
            val dataFile = tgiFile.resolveSibling(tgiName.dropLast(PackageFolderLayout.TGI_SUFFIX.length))
            if (!Files.isRegularFile(dataFile)) {
                throw InputError("$tgiFile has no data file. Expected $dataFile")
            }
            val tgi = PackageFolderLayout.parseTgiFile(
                Files.readString(tgiFile, StandardCharsets.ISO_8859_1),
                tgiFile.toString(),
            )
            if (tgi.type == DBPF_DIRECTORY_TYPE) {
                warnings += "Skipped $dataFile: the DBPF directory entry is made again when the package is written."
                return@mapNotNull null
            }
            sources.put(tgi, dataFile)?.let { other ->
                throw InputError("TGI ${formatTgi(tgi)} is in two files: $other and $dataFile")
            }
            val bytes = Files.readAllBytes(dataFile)
            val content: DbpfType = when {
                isTextExemplar(bytes) -> textExemplarToBinary(bytes, tgi, dataFile, warnings).also { exemplarCount++ }
                tgi.type == SC4TypeIds.LTEXT && dataFile.fileName.toString().endsWith(".txt", ignoreCase = true) ->
                    ltextFromFile(bytes, dataFile).also { ltextCount++ }
                else -> RawType.apply(bytes).also { rawCount++ }
            }
            tgi to content
        }

        val dataFiles = sources.values.toSet()
        val orphans = files.filter { !isTgiFile(it) && it !in dataFiles }
        if (orphans.isNotEmpty()) {
            warnings += "${orphans.size} files have no .TGI file and are not in the package: " +
                orphans.take(MAX_LISTED_FILES).joinToString(", ") { root.relativize(it).toString() } +
                if (orphans.size > MAX_LISTED_FILES) ", ..." else ""
        }

        // Sorted entries and a fixed date: the same sources give the same bytes.
        val sortedEntries = newEntries
            .sortedWith(compareBy({ it.first.type }, { it.first.group }, { it.first.instance }))
            .map { (tgi, content) -> BufferedEntry.apply(domainToScTgi(tgi), content, request.compressed) }
        val (outputFile, entryCount) = writeDbpfPackage(
            outputPath = request.outputPath,
            overwrite = request.overwrite,
            merge = false,
            newEntries = sortedEntries,
            fixedDate = UInt(0),
        )
        return BuildPackageFromFolderResult(
            outputPath = outputFile.absolutePath,
            entryCount = entryCount,
            bytesWritten = outputFile.length(),
            exemplarCount = exemplarCount,
            ltextCount = ltextCount,
            rawCount = rawCount,
            warnings = warnings,
        )
    }

    private class FolderFile(val label: String, val extension: String, val bytes: ByteArray)

    /** Exemplar or cohort as text, only if the text parses back to the same exemplar. Else null: the entry goes out raw. */
    private class NotAsText(val kind: String, val tgi: Tgi, val problem: String)

    private fun exemplarFolderFile(tgi: Tgi, bytes: ByteArray, notAsText: MutableList<NotAsText>): FolderFile? {
        if (tgi.type != SC4TypeIds.EXEMPLAR && tgi.type != SC4TypeIds.COHORT) {
            return null
        }
        val problem = try {
            val exemplar = parseExemplarData(bytes, isCohort = tgi.type == SC4TypeIds.COHORT)
            val text = TextExemplarRenderer.render(exemplar).toByteArray(StandardCharsets.US_ASCII)
            val reparsed = parseExemplarData(text, exemplar.isCohort())
            if (reparsed.parent() == exemplar.parent() && reparsed.properties() == exemplar.properties()) {
                val name = CollectionConverters.asJava(exemplar.properties())[UInt(0x20)]
                val label = ((name as? DbpfProperty.Single<*>)?.value() as? String)
                    ?.takeIf(String::isNotBlank)
                    ?: PackageFolderLayout.folderName(tgi.type)
                return FolderFile(label, ".txt", text)
            }
            "its text does not parse back to the same values"
        } catch (exception: Exception) {
            exception.message ?: exception.javaClass.simpleName
        }
        notAsText += NotAsText(PackageFolderLayout.folderName(tgi.type), tgi, problem)
        return null
    }

    /** LTEXT as UTF-8 text plus one line break, as CAM does. Only if the text encodes back to the same bytes. */
    private fun ltextFolderFile(tgi: Tgi, bytes: ByteArray, notAsText: MutableList<NotAsText>): FolderFile? {
        if (tgi.type != SC4TypeIds.LTEXT) {
            return null
        }
        val problem = try {
            val scTgi = domainToScTgi(tgi)
            val text = decodeLTextEntry(BufferedEntry.apply(scTgi, RawType.apply(bytes), false)).content().text()
            if (uncompressedBytes(BufferedEntry.apply(scTgi, LText.apply(text, ScLTextFormatObject.`MODULE$`.Utf16()), false)).contentEquals(bytes)) {
                return FolderFile("LTEXT", ".txt", (text + "\n").toByteArray(StandardCharsets.UTF_8))
            }
            "its text does not encode back to the same bytes"
        } catch (exception: Exception) {
            exception.message ?: exception.javaClass.simpleName
        }
        notAsText += NotAsText("LTEXT", tgi, problem)
        return null
    }

    private fun textExemplarToBinary(bytes: ByteArray, tgi: Tgi, dataFile: Path, warnings: MutableList<String>): Exemplar {
        val isCohort = bytes[0] == 'C'.code.toByte()
        val parsed = try {
            parseExemplarData(bytes, isCohort)
        } catch (exception: Exception) {
            throw InputError("$dataFile is not a valid text exemplar: ${exception.cause?.message ?: exception.message}")
        }
        val expectedType = if (isCohort) SC4TypeIds.COHORT else SC4TypeIds.EXEMPLAR
        if (tgi.type != expectedType) {
            val kind = if (isCohort) "cohort (CQZT)" else "exemplar (EQZT)"
            warnings += "$dataFile is a $kind, but its TGI type is ${formatHex32(tgi.type)}. This is allowed but unusual."
        }
        val propertyCount = CollectionConverters.asJava(parsed.properties()).size
        val declaredCount = Regex("PropCount\\s*=\\s*(\\S+)").find(String(bytes, StandardCharsets.ISO_8859_1))
            ?.groupValues?.get(1)?.let { java.lang.Long.decode(it) }
        if (declaredCount != null && declaredCount != propertyCount.toLong()) {
            warnings += "$dataFile says PropCount=$declaredCount, but it has $propertyCount different properties. " +
                "The package gets $propertyCount. Look for a duplicate property ID."
        }
        @Suppress("UNCHECKED_CAST")
        val properties = parsed.properties() as IterableOnce<Tuple2<UInt, DbpfProperty.PropertyList<*>>>
        return ScExemplarObject.`MODULE$`.apply(parsed.parent(), isCohort, properties)
    }

    private fun ltextFromFile(bytes: ByteArray, dataFile: Path): LText {
        val text = try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (exception: java.nio.charset.CharacterCodingException) {
            throw InputError("$dataFile is an LTEXT file, but it is not valid UTF-8")
        }
        // The file ends with one line break that is not part of the text.
        val trimmed = text.removeSuffix("\r\n").let { if (it.length == text.length) text.removeSuffix("\n") else it }
        if (trimmed.length > Short.MAX_VALUE) {
            throw InputError("$dataFile has ${trimmed.length} characters. An LTEXT entry holds at most ${Short.MAX_VALUE}.")
        }
        return LText.apply(trimmed, ScLTextFormatObject.`MODULE$`.Utf16())
    }

    /** The scdbpf converter takes exemplar or cohort from the TGI type, so parse with a TGI of the right type. */
    @Suppress("UNCHECKED_CAST")
    private fun parseExemplarData(bytes: ByteArray, isCohort: Boolean): Exemplar {
        val type = if (isCohort) SC4TypeIds.COHORT else SC4TypeIds.EXEMPLAR
        val entry = BufferedEntry.apply(ScTgi.apply(type.toInt(), 0, 0), RawType.apply(bytes), false) as BufferedEntry<DbpfType>
        return (entry.convert(handler, Exemplar.converter()) as BufferedEntry<Exemplar>).content()
    }

    // Only version 1### can be parsed. Other versions (for example EQZT####, seen in a real plugin) are copied unchanged.
    private fun isTextExemplar(bytes: ByteArray): Boolean =
        bytes.size >= 8 && String(bytes, 0, 8, StandardCharsets.ISO_8859_1).let { it == "EQZT1###" || it == "CQZT1###" }

    private fun isTgiFile(path: Path): Boolean =
        path.fileName.toString().endsWith(PackageFolderLayout.TGI_SUFFIX, ignoreCase = true)

    /** Files below root, without hidden files and folders such as .git and .gitattributes. */
    private fun listFilesSorted(root: Path): List<Path> =
        Files.walk(root).use { stream ->
            stream.filter(Files::isRegularFile).toList()
        }
            .filter { file -> root.relativize(file).none { it.toString().startsWith(".") } }
            .sortedBy { root.relativize(it).toString().replace('\\', '/') }

    @Suppress("UNCHECKED_CAST")
    private fun uncompressedBytes(entry: io.github.memo33.scdbpf.DbpfEntry): ByteArray {
        val buffered = entry.toBufferedEntry(handler) as BufferedEntry<DbpfType>
        val plain = BufferedEntry.apply(buffered.tgi(), buffered.content(), false)
        return Input.slurpBytes(plain.input(), handler) as ByteArray
    }

    private fun buildBufferedExemplarEntry(
        entry: ExemplarWriteEntry,
        compressed: Boolean,
        validate: Boolean,
        warnings: MutableList<String>,
    ): BufferedEntry<Exemplar> {
        if (entry.properties.isEmpty()) {
            throw InputError("Exemplar ${formatTgi(entry.tgi)} must declare at least one property")
        }
        if (validate) {
            if (entry.isCohort && entry.tgi.type != SC4TypeIds.COHORT) {
                warnings += "Exemplar ${formatTgi(entry.tgi)}: isCohort=true but TGI type is not the standard " +
                    "Cohort type (${formatHex32(SC4TypeIds.COHORT)}). This is allowed but unusual."
            }
            if (!entry.isCohort && entry.tgi.type != SC4TypeIds.EXEMPLAR) {
                warnings += "Exemplar ${formatTgi(entry.tgi)}: isCohort=false but TGI type is not the standard " +
                    "Exemplar type (${formatHex32(SC4TypeIds.EXEMPLAR)}). This is allowed but unusual."
            }
        }
        val seenIds = mutableSetOf<Long>()
        val propTuples = entry.properties.map { property ->
            if (!seenIds.add(property.id)) {
                throw InputError("Duplicate property id ${formatHex32(property.id)} for exemplar ${formatTgi(entry.tgi)}")
            }
            Tuple2(UInt(property.id.toInt()), buildPropertyList(entry.tgi, property, validate, warnings))
        }
        @Suppress("UNCHECKED_CAST")
        val scalaProps = CollectionConverters.asScala(propTuples) as
            IterableOnce<Tuple2<UInt, DbpfProperty.PropertyList<*>>>
        val parentTgi = entry.parentCohort?.let(::domainToScTgi) ?: ScTgi.Blank()
        val exemplar = ScExemplarObject.`MODULE$`.apply(parentTgi, entry.isCohort, scalaProps)
        return BufferedEntry.apply(domainToScTgi(entry.tgi), exemplar, compressed)
    }

    private fun domainToScTgi(tgi: Tgi): ScTgi =
        ScTgi.apply(tgi.type.toInt(), tgi.group.toInt(), tgi.instance.toInt())

    private fun buildPropertyList(
        tgi: Tgi,
        property: ExemplarPropertyInput,
        validate: Boolean,
        warnings: MutableList<String>,
    ): DbpfProperty.PropertyList<*> {
        if (property.values.isEmpty()) {
            throw InputError("Property ${formatHex32(property.id)} on exemplar ${formatTgi(tgi)} must declare at least one value")
        }
        val declaredType = property.type?.trim()?.takeIf { it.isNotEmpty() }
        val registryType = canonicalPropertyType(describeProperty(property.id)?.type)
        val resolvedType = declaredType ?: registryType
            ?: throw InputError(
                "Property ${formatHex32(property.id)} on exemplar ${formatTgi(tgi)} has no type and is not in the " +
                    "bundled property registry; specify type explicitly (Uint8, Uint16, Uint32, Sint32, Sint64, " +
                    "Float32, Bool, String, or Tgi).",
            )
        if (validate) {
            if (declaredType == null) {
                warnings += "Property ${formatHex32(property.id)} on exemplar ${formatTgi(tgi)}: type inferred as " +
                    "$resolvedType from the bundled property registry."
            } else if (registryType == null) {
                warnings += "Property ${formatHex32(property.id)} on exemplar ${formatTgi(tgi)}: not found in the " +
                    "bundled property registry; writing as declared type $declaredType without cross-check."
            } else if (canonicalPropertyType(declaredType) != registryType) {
                warnings += "Property ${formatHex32(property.id)} on exemplar ${formatTgi(tgi)}: declared type " +
                    "$declaredType does not match registry type $registryType. Using declared type as specified."
            }
        }
        return when (resolvedType) {
            "Uint8" -> wrapProperty(
                property.values.map { UByte(requireRangedLong(it, property.id, tgi, 0, 0xFF, "Uint8").toInt().toByte()) },
                ScValueTypeObject.`MODULE$`.Uint8(),
            )
            "Uint16" -> wrapProperty(
                property.values.map { UShort(requireRangedLong(it, property.id, tgi, 0, 0xFFFF, "Uint16").toInt().toShort()) },
                ScValueTypeObject.`MODULE$`.Uint16(),
            )
            "Uint32" -> wrapProperty(
                property.values.map { UInt(requireRangedLong(it, property.id, tgi, 0, 0xFFFFFFFFL, "Uint32").toInt()) },
                ScValueTypeObject.`MODULE$`.Uint32(),
            )
            "Sint32" -> wrapProperty(
                property.values.map {
                    requireRangedLong(it, property.id, tgi, Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong(), "Sint32").toInt()
                },
                ScValueTypeObject.`MODULE$`.Sint32(),
            )
            "Sint64" -> wrapProperty(
                property.values.map { requireLong(it, property.id, tgi) },
                ScValueTypeObject.`MODULE$`.Sint64(),
            )
            "Float32" -> wrapProperty(
                property.values.map { requireDouble(it, property.id, tgi).toFloat() },
                ScValueTypeObject.`MODULE$`.Float32(),
            )
            "Bool" -> wrapProperty(
                property.values.map { requireBoolean(it, property.id, tgi) },
                ScValueTypeObject.`MODULE$`.Bool(),
            )
            "String" -> {
                if (property.values.size != 1) {
                    throw InputError(
                        "String property ${formatHex32(property.id)} on exemplar ${formatTgi(tgi)} must have exactly one value",
                    )
                }
                DbpfProperty.Single(requireString(property.values[0], property.id, tgi), ScValueTypeObject.`MODULE$`.String())
            }
            "Tgi" -> {
                val words = property.values.flatMap { requireTgiTriplet(it, property.id, tgi) }
                DbpfProperty.Multi(CollectionConverters.asScala(words).toIndexedSeq(), ScValueTypeObject.`MODULE$`.Uint32())
            }
            else -> throw InputError(
                "Unsupported property type '${property.type}' for property ${formatHex32(property.id)} on exemplar " +
                    "${formatTgi(tgi)}. Supported types: Uint8, Uint16, Uint32, Sint32, Sint64, Float32, Bool, String, Tgi.",
            )
        }
    }

    private fun <A> wrapProperty(values: List<A>, valueType: ScValueType<A>): DbpfProperty.PropertyList<*> =
        if (values.size == 1) {
            DbpfProperty.Single(values[0], valueType)
        } else {
            DbpfProperty.Multi(CollectionConverters.asScala(values).toIndexedSeq(), valueType)
        }

    private fun requireTgiTriplet(value: JsonElement, id: Long, tgi: Tgi): List<UInt> {
        val array = value as? JsonArray
            ?: throw InputError(
                "Property ${formatHex32(id)} on exemplar ${formatTgi(tgi)} has type Tgi and expects each value to " +
                    "be a [type, group, instance] array, got $value",
            )
        if (array.size != 3) {
            throw InputError(
                "Property ${formatHex32(id)} on exemplar ${formatTgi(tgi)} has type Tgi and expects exactly 3 " +
                    "elements (type, group, instance) per value, got ${array.size}",
            )
        }
        return array.map { UInt(requireLong(it, id, tgi).toInt()) }
    }

    private fun requireRangedLong(value: JsonElement, id: Long, tgi: Tgi, min: Long, max: Long, typeName: String): Long {
        val parsed = requireLong(value, id, tgi)
        if (parsed < min || parsed > max) {
            throw InputError(
                "Property ${formatHex32(id)} on exemplar ${formatTgi(tgi)}: value $parsed is out of range for " +
                    "$typeName ($min..$max)",
            )
        }
        return parsed
    }

    private fun requireLong(value: JsonElement, id: Long, tgi: Tgi): Long {
        val primitive = value as? JsonPrimitive
            ?: throw InputError("Property ${formatHex32(id)} on exemplar ${formatTgi(tgi)} expects an integer value, got $value")
        primitive.longOrNull?.let { return it }
        val content = primitive.contentOrNull?.trim()
        if (content != null && content.startsWith("0x", ignoreCase = true)) {
            return content.drop(2).toULongOrNull(16)?.toLong()
                ?: throw InputError("Property ${formatHex32(id)} on exemplar ${formatTgi(tgi)} has an invalid hex integer: $content")
        }
        throw InputError("Property ${formatHex32(id)} on exemplar ${formatTgi(tgi)} expects an integer value, got $value")
    }

    private fun requireDouble(value: JsonElement, id: Long, tgi: Tgi): Double =
        (value as? JsonPrimitive)?.doubleOrNull
            ?: throw InputError("Property ${formatHex32(id)} on exemplar ${formatTgi(tgi)} expects a numeric value, got $value")

    private fun requireBoolean(value: JsonElement, id: Long, tgi: Tgi): Boolean =
        (value as? JsonPrimitive)?.let { it.booleanOrNull ?: it.longOrNull?.let { n -> n != 0L } }
            ?: throw InputError("Property ${formatHex32(id)} on exemplar ${formatTgi(tgi)} expects a boolean value, got $value")

    private fun requireString(value: JsonElement, id: Long, tgi: Tgi): String =
        (value as? JsonPrimitive)?.contentOrNull
            ?: throw InputError("Property ${formatHex32(id)} on exemplar ${formatTgi(tgi)} expects a string value, got $value")

    private fun validatePaging(request: ListEntriesRequest) {
        val limit = request.limit
        if (limit != null && limit < 0) {
            throw InputError("limit must be >= 0")
        }
        val offset = request.offset
        if (offset != null && offset < 0) {
            throw InputError("offset must be >= 0")
        }
    }

    private fun validateInspectLimits(request: InspectPackageRequest) {
        val maxNotableEntries = request.maxNotableEntries
        if (maxNotableEntries != null && maxNotableEntries !in 1..200) {
            throw InputError("maxNotableEntries must be between 1 and 200")
        }
        val maxObjectHints = request.maxObjectHints
        if (maxObjectHints != null && maxObjectHints !in 1..200) {
            throw InputError("maxObjectHints must be between 1 and 200")
        }
    }

    private fun packageEntrySummaries(dbpf: io.github.memo33.scdbpf.DbpfFile): List<EntrySummary> =
        CollectionConverters.asJava(dbpf.entries()).map { entrySummary(it as StreamedEntry) }

    private fun entrySummary(entry: StreamedEntry): EntrySummary {
        val tgi = tgiToDomain(entry.tgi())
        return EntrySummary(
            tgi = tgi,
            kind = kindForType(tgi.type),
            size = entry.size().toLong(),
            compressed = entry.isCompressed(),
            label = entry.tgi().label().takeIf(String::isNotBlank),
        )
    }

    private fun notablePriority(kind: KnownEntryKind): Int = when (kind) {
        KnownEntryKind.EXEMPLAR -> 0
        KnownEntryKind.COHORT -> 1
        KnownEntryKind.LTEXT -> 2
        KnownEntryKind.LUA -> 3
        KnownEntryKind.PNG, KnownEntryKind.FSH -> 4
        KnownEntryKind.S3D -> 5
        KnownEntryKind.SC4PATHS -> 6
        KnownEntryKind.KEYCFG, KnownEntryKind.CURSOR -> 7
        KnownEntryKind.RUL, KnownEntryKind.EFFDIR -> 8
        KnownEntryKind.UNKNOWN -> 9
    }

    private fun notableReason(entry: EntrySummary): String = when (entry.kind) {
        KnownEntryKind.EXEMPLAR -> "SC4 exemplar; use read_exemplar for properties and semantic hints."
        KnownEntryKind.COHORT -> "SC4 cohort; use read_cohort for inherited/shared properties."
        KnownEntryKind.LTEXT -> "Localized text resource; use read_ltext for contents."
        KnownEntryKind.LUA -> "Lua script resource; use read_lua for source text."
        KnownEntryKind.PNG, KnownEntryKind.FSH -> "Image or texture resource; use read_image_entry/read_fsh for preview metadata."
        KnownEntryKind.S3D -> "3D model resource; use read_s3d for model metadata."
        KnownEntryKind.SC4PATHS -> "Network path resource; use read_sc4paths for path records."
        KnownEntryKind.KEYCFG -> "Keyboard shortcut table; use read_keycfg for its bindings."
        KnownEntryKind.CURSOR -> "Windows .cur mouse cursor; use read_cursor for its images and hotspot."
        KnownEntryKind.RUL, KnownEntryKind.EFFDIR -> "Known SC4 resource type that is not semantically decoded yet."
        KnownEntryKind.UNKNOWN -> "Unknown type with a label; use read_raw_entry for previews."
    }

    private fun inspectExemplarLikeEntry(
        entry: StreamedEntry,
        warn: (String) -> Unit,
    ): Sc4ObjectHint? {
        val tgi = tgiToDomain(entry.tgi())
        val exemplar = try {
            decodeExemplarEntry(entry).content()
        } catch (exception: Exception) {
            warn("Could not decode ${formatTgi(tgi)} for SC4 object hints: ${exception.message}")
            return null
        }
        val properties = decodeProperties(exemplar)
        val exemplarType = properties.firstOrNull { it.id == 0x00000010L }
            ?.decodedValues
            ?.firstOrNull()
            ?.label
        val parent = exemplar.parent()
        val propertyValues = properties.associate { it.id to it.values }
        val resourceKeys = resourceKeys(propertyValues)
        properties.mapNotNull { it.decodeWarning }.forEach { warn("${formatTgi(tgi)}: $it") }
        resourceKeyWarnings(propertyValues).forEach { warn("${formatTgi(tgi)}: $it") }
        return Sc4ObjectHint(
            tgi = tgi,
            objectClass = objectClassFor(exemplarType, properties),
            name = exemplarName(properties),
            exemplarType = exemplarType,
            propertyCount = properties.size,
            parentCohort = if (isBlankTgi(parent)) null else tgiToDomain(parent),
            transitEnabled = properties.any { it.id in setOf(0xE90E25A1L, 0xE90E25A2L, 0xE90E25A3L) },
            resourceKeys = resourceKeys.distinct(),
        )
    }

    private fun objectClassFor(exemplarType: String?, properties: List<ExemplarProperty>): String {
        if (properties.any { it.id in 0x88EDC900L..0x88EDCDFFL }) {
            return "Lot"
        }
        if (properties.any { it.id in setOf(0xE90E25A1L, 0xE90E25A2L, 0xE90E25A3L) }) {
            return "Transit-enabled Building"
        }
        return when (exemplarType) {
            "Lot Configuration" -> "Lot"
            "Prop" -> "Prop"
            "Flora" -> "Flora"
            "Building", "Exemplar" -> "Building or exemplar"
            "Network" -> "Network"
            null -> "Exemplar"
            else -> exemplarType
        }
    }

    private fun exemplarName(properties: List<ExemplarProperty>): String? =
        properties.firstOrNull { maybeExemplarName(it.id) }
            ?.values
            ?.firstOrNull()
            ?.jsonPrimitive
            ?.contentOrNull

    private fun resolveParentChain(
        dbpf: io.github.memo33.scdbpf.DbpfFile,
        firstParent: ScTgi,
        packagePath: String,
        rootPath: String?,
    ): List<ParentChainItem> {
        if (isBlankTgi(firstParent)) return emptyList()

        val chain = mutableListOf<ParentChainItem>()
        val seen = mutableSetOf<Tgi>()
        var current = tgiToDomain(firstParent)
        var currentDbpf = dbpf
        var currentPackagePath = File(packagePath).absolutePath
        while (true) {
            if (!seen.add(current)) {
                chain += ParentChainItem(
                    tgi = current,
                    resolved = false,
                    warning = "Cycle detected while resolving parent cohorts.",
                )
                return chain
            }
            var entry = findEntryOrNull(currentDbpf, current)
            if (entry == null && rootPath != null) {
                when (val lookup = pluginIndexer.findIndexedEntry(rootPath, current, setOf(KnownEntryKind.COHORT))) {
                    is IndexedEntryLookup.Found -> {
                        currentPackagePath = lookup.packagePath
                        currentDbpf = readPackage(lookup.packagePath)
                        entry = findEntryOrNull(currentDbpf, current)
                    }
                    is IndexedEntryLookup.Unavailable -> {
                        chain += ParentChainItem(
                            tgi = current,
                            resolved = false,
                            warning = lookup.warning,
                        )
                        return chain
                    }
                    IndexedEntryLookup.NotFound -> Unit
                }
            }
            if (entry == null) {
                chain += ParentChainItem(
                    tgi = current,
                    resolved = false,
                    warning = if (rootPath == null) {
                        "Parent cohort not found in this package."
                    } else {
                        "Parent cohort not found in this package or indexed Plugins root."
                    },
                )
                return chain
            }
            val cohort = try {
                decodeExemplarEntry(entry).content()
            } catch (exception: Exception) {
                chain += ParentChainItem(
                    tgi = current,
                    resolved = false,
                    warning = "Failed to decode parent cohort: ${exception.message}",
                )
                return chain
            }
            val properties = decodeProperties(cohort)
            chain += ParentChainItem(
                tgi = current,
                name = exemplarName(properties),
                propertyCount = properties.size,
                resolved = true,
                sourcePackagePath = currentPackagePath,
            )
            val next = cohort.parent()
            if (isBlankTgi(next)) return chain
            current = tgiToDomain(next)
        }
    }

    private fun readPackage(path: String): io.github.memo33.scdbpf.DbpfFile {
        val file = requireDbpfPackageFile(path)
        return try {
            DbpfFile.read(file, handler) as io.github.memo33.scdbpf.DbpfFile
        } catch (exception: Exception) {
            throw PackageError("Failed to read DBPF package: ${file.absolutePath}", exception)
        }
    }

    private fun decodeExemplarForText(path: String, tgi: Tgi, expectedType: Long): Exemplar {
        val dbpf = readPackage(path)
        val entry = findEntry(dbpf, tgi)
        if (tgiToDomain(entry.tgi()).type != expectedType) {
            val kind = if (expectedType == SC4TypeIds.EXEMPLAR) "exemplar" else "cohort"
            throw InputError("Requested entry is not a $kind")
        }
        return try {
            decodeExemplarEntry(entry).content()
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode exemplar-like entry $tgi", exception)
        }
    }

    private fun decodeSC4PathForExport(path: String, tgi: Tgi): Sc4Path {
        val dbpf = readPackage(path)
        val entry = findEntry(dbpf, tgi)
        if (tgiToDomain(entry.tgi()).type != SC4TypeIds.SC4PATHS) {
            throw InputError("Requested entry is not an SC4PATHS entry")
        }
        return try {
            decodeSc4PathEntry(entry).content()
        } catch (exception: Exception) {
            throw DecodeError("Failed to decode SC4PATHS $tgi", exception)
        }
    }

    private fun writeTextExport(model: TextEntryModel, outputPath: String): ExportedFileModel {
        val path = writeBytes(outputPath, model.text.toByteArray(StandardCharsets.UTF_8))
        return ExportedFileModel(
            tgi = model.tgi,
            kind = model.kind,
            format = model.format,
            outputPath = path.toAbsolutePath().toString(),
            bytesWritten = Files.size(path),
        )
    }

    private fun writeBytes(outputPath: String, bytes: ByteArray): Path {
        val path = Path.of(outputPath).toAbsolutePath().normalize()
        path.parent?.let(Files::createDirectories)
        Files.write(path, bytes, CREATE_NEW, WRITE)
        return path
    }

    private fun findEntry(dbpf: io.github.memo33.scdbpf.DbpfFile, tgi: Tgi): StreamedEntry =
        findEntryOrNull(dbpf, tgi)
            ?: throw PackageError(entryNotFoundMessage(pluginIndexer, dbpf.file(), tgi))

    private fun findEntryOrNull(dbpf: io.github.memo33.scdbpf.DbpfFile, tgi: Tgi): StreamedEntry? =
        CollectionConverters.asJava(dbpf.entries())
            .map { it as StreamedEntry }
            .firstOrNull { tgiToDomain(it.tgi()) == tgi }

    private fun tgiToDomain(tgi: ScTgi): Tgi = Tgi(
        type = unsignedInt(tgi.tid()),
        group = unsignedInt(tgi.gid()),
        instance = unsignedInt(tgi.iid()),
    )

    private fun formatTgi(tgi: Tgi): String =
        "${formatHex32(tgi.type)}-${formatHex32(tgi.group)}-${formatHex32(tgi.instance)}"

    private fun unsignedInt(value: Any): Long = (value as Number).toLong() and 0xFFFF_FFFFL

    private fun utf8Preview(bytes: ByteArray): String? =
        bytes.toString(StandardCharsets.UTF_8)
            .takeIf { text -> text.isNotEmpty() && text.all { it == '\n' || it == '\r' || it == '\t' || !it.isISOControl() } }

    private fun isBlankTgi(tgi: ScTgi): Boolean =
        unsignedInt(tgi.tid()) == 0L && unsignedInt(tgi.gid()) == 0L && unsignedInt(tgi.iid()) == 0L

    @Suppress("UNCHECKED_CAST")
    private fun scalaMapEntries(
        properties: Map<UInt, DbpfProperty.PropertyList<*>>
    ): List<Pair<UInt, DbpfProperty.PropertyList<*>>> =
        CollectionConverters.asJava(properties).entries.map { entry ->
            entry.key to entry.value
        }

    @Suppress("UNCHECKED_CAST")
    private fun decodeExemplarEntry(entry: StreamedEntry): BufferedEntry<Exemplar> {
        val buffered = entry.toBufferedEntry(handler) as BufferedEntry<DbpfType>
        return buffered.convert(handler, Exemplar.converter()) as BufferedEntry<Exemplar>
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodeLTextEntry(entry: DbpfEntry): BufferedEntry<LText> {
        val buffered = entry.toBufferedEntry(handler) as BufferedEntry<DbpfType>
        return buffered.convert(handler, LText.contentConverter()) as BufferedEntry<LText>
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodeSc4PathEntry(entry: StreamedEntry): BufferedEntry<Sc4Path> {
        val buffered = entry.toBufferedEntry(handler) as BufferedEntry<DbpfType>
        return buffered.convert(handler, Sc4Path.contentConverter()) as BufferedEntry<Sc4Path>
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodeS3dEntry(entry: StreamedEntry): BufferedEntry<S3d> {
        val buffered = entry.toBufferedEntry(handler) as BufferedEntry<DbpfType>
        return buffered.convert(handler, S3d.contentConverter()) as BufferedEntry<S3d>
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodeFshEntry(entry: StreamedEntry): BufferedEntry<Fsh> {
        val buffered = entry.toBufferedEntry(handler) as BufferedEntry<DbpfType>
        return buffered.convert(handler, Fsh.contentConverter()) as BufferedEntry<Fsh>
    }

    private fun rawText(entry: StreamedEntry, tgi: Tgi, kind: String): String {
        val rawEntry = entry.toRawEntry(handler) as RawEntry
        val bytes = decodeTextEntryPayload(Input.slurpBytes(rawEntry.input(), handler) as ByteArray, tgi)
        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        return try {
            decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (exception: java.nio.charset.CharacterCodingException) {
            throw DecodeError("$kind entry $tgi is not valid UTF-8 text", exception)
        }
    }

    private fun readNativePngEntry(entry: StreamedEntry, tgi: Tgi): ImageEntryModel {
        val rawEntry = try {
            entry.toRawEntry(handler) as RawEntry
        } catch (exception: Exception) {
            throw DecodeError("Failed to read PNG ${tgi}", exception)
        }
        val bytes = io.github.memo33.scdbpf.DbpfPackager.decompress(Input.slurpBytes(rawEntry.input(), handler) as ByteArray)
        val image: BufferedImage = ImageIO.read(ByteArrayInputStream(bytes))
            ?: throw DecodeError("Failed to decode PNG ${tgi}: unsupported image data")
        return ImageEntryModel(
            tgi = tgi,
            kind = kindForType(tgi.type),
            format = "PNG",
            mimeType = "image/png",
            width = image.getWidth(),
            height = image.getHeight(),
            payloadBase64 = Base64.getEncoder().encodeToString(bytes),
        )
    }

    private fun renderFshImage(
        tgi: Tgi,
        fsh: Fsh,
        elementIndex: Int,
        imageIndex: Int,
    ): ImageEntryModel {
        if (elementIndex < 0 || imageIndex < 0) {
            throw InputError("elementIndex and imageIndex must be >= 0")
        }
        val elements = CollectionConverters.asJava(fsh.elements())
        if (elementIndex >= elements.size) {
            throw InputError("FSH elementIndex out of range: $elementIndex")
        }
        val element = elements[elementIndex]
        val images = CollectionConverters.asJava(element.images()).toList()
        if (imageIndex >= images.size) {
            throw InputError("FSH imageIndex out of range: $imageIndex")
        }
        val image = images[imageIndex]
        val pngBytes = encodeImageAsPng(image)
        return ImageEntryModel(
            tgi = tgi,
            kind = kindForType(tgi.type),
            format = element.format().toString(),
            mimeType = "image/png",
            width = image.width(),
            height = image.height(),
            elementIndex = elementIndex,
            imageIndex = imageIndex,
            payloadBase64 = Base64.getEncoder().encodeToString(pngBytes),
        )
    }

    private fun decodeProperties(exemplar: Exemplar): List<ExemplarProperty> =
        scalaMapEntries(exemplar.properties()).map { (id, propertyList) ->
            val propertyId = id.toLong()
            val expectedType = canonicalPropertyType(describeProperty(propertyId)?.type)
            val values = propertyValues(propertyList)
            val actualType = propertyList.valueType().toString()
            val typeMatchesExpected = typesAreCompatible(actualType, expectedType)
            var warning = if (typeMatchesExpected == false) "Stored type $actualType differs from registry type $expectedType; registry semantics omitted." else null
            val decoded = try {
                decodePropertyValue(propertyId, values, actualType)
            } catch (exception: Exception) {
                warning = "Could not interpret property ${formatHex32(propertyId)}: ${exception.message}; raw values preserved."
                null
            }
            ExemplarProperty(
                id = propertyId,
                name = propertyName(propertyId),
                valueType = actualType,
                expectedType = expectedType,
                typeMatchesExpected = typeMatchesExpected,
                values = values,
                decodedValues = decoded?.values,
                semanticType = decoded?.semanticType,
                interpretation = decoded?.interpretation,
                decodeWarning = warning,
            )
        }

    private fun propertyValues(propertyList: DbpfProperty.PropertyList<*>): List<JsonElement> = when (propertyList) {
        is DbpfProperty.Single<*> -> listOf(valueToJson(propertyList.value()))
        is DbpfProperty.Multi<*> -> CollectionConverters.asJava(propertyList.values()).map(::valueToJson)
        else -> listOf(JsonPrimitive(propertyList.toString()))
    }

    private fun valueToJson(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is String -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Int -> JsonPrimitive(value.toLong())
        is Long -> JsonPrimitive(value)
        is Float -> if (value.isFinite()) JsonPrimitive(value.toDouble()) else JsonPrimitive(value.toString())
        is Double -> if (value.isFinite()) JsonPrimitive(value) else JsonPrimitive(value.toString())
        is UInt -> JsonPrimitive(value.toLong())
        is UShort -> JsonPrimitive(value.toInt())
        is UByte -> JsonPrimitive(value.toLong())
        is ScTgi -> JsonArray(
            listOf(
                JsonPrimitive(unsignedInt(value.tid())),
                JsonPrimitive(unsignedInt(value.gid())),
                JsonPrimitive(unsignedInt(value.iid())),
            )
        )
        else -> JsonPrimitive(value.toString())
    }

    private fun scalaOptionToNullable(value: scala.Option<String>): String? =
        if (value.isDefined) value.get() else null

    private fun tupleToCoordinate(value: scala.Tuple3<Any, Any, Any>): SC4PathCoordinate =
        SC4PathCoordinate(
            x = (value._1() as Number).toFloat(),
            y = (value._2() as Number).toFloat(),
            z = (value._3() as Number).toFloat(),
        )

    private fun encodeImageAsPng(image: Image<RGBA>): ByteArray {
        val bufferedImage = BufferedImage(image.width(), image.height(), BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until image.height()) {
            for (x in 0 until image.width()) {
                val rgba = image.apply(x, y)
                val argb = ((rgba.alpha().toInt() and 0xFF) shl 24) or
                    ((rgba.red().toInt() and 0xFF) shl 16) or
                    ((rgba.green().toInt() and 0xFF) shl 8) or
                    (rgba.blue().toInt() and 0xFF)
                bufferedImage.setRGB(x, y, argb)
            }
        }
        val output = ByteArrayOutputStream()
        ImageIO.write(bufferedImage, "png", output)
        return output.toByteArray()
    }
}

internal fun decodeTextEntryPayload(storedBytes: ByteArray, tgi: Tgi): ByteArray {
    val qfsOffset = when {
        QfsDecoder.isQfsCompressed(storedBytes, 0) -> 0
        storedBytes.size >= 6 && QfsDecoder.isQfsCompressed(storedBytes, 4) -> 4
        else -> return storedBytes
    }
    return QfsDecoder.decode(storedBytes, qfsOffset)?.bytes
        ?: throw DecodeError("Text entry $tgi contains an invalid QFS stream")
}
