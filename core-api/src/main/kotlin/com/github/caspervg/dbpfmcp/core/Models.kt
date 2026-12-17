package com.github.caspervg.dbpfmcp.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement

/** A 32-bit ID as 8 hex digits, for example "6534284A". Without it, kotlinx writes the Long as a decimal number. */
object Hex32Serializer : KSerializer<Long> {
    override val descriptor = PrimitiveSerialDescriptor("Hex32", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeString("%08X".format(value))

    override fun deserialize(decoder: Decoder): Long =
        decoder.decodeString().removePrefix("0x").removePrefix("0X").toULong(16).toLong()
}

@Serializable
data class Tgi(
    @Serializable(with = Hex32Serializer::class) val type: Long,
    @Serializable(with = Hex32Serializer::class) val group: Long,
    @Serializable(with = Hex32Serializer::class) val instance: Long,
) {
    /** The form the tools accept, so a TGI in an error message can go straight back into a call. */
    override fun toString(): String = "%08X-%08X-%08X".format(type, group, instance)
}

@Serializable
enum class KnownEntryKind {
    EXEMPLAR,
    COHORT,
    LTEXT,
    LUA,
    PNG,
    KEYCFG,
    CURSOR,
    RUL,
    EFFDIR,
    FSH,
    S3D,
    SC4PATHS,
    UNKNOWN,
}

@Serializable
data class EntrySummary(
    val tgi: Tgi,
    val kind: KnownEntryKind,
    val size: Long? = null,
    val compressed: Boolean? = null,
    val label: String? = null,
)

@Serializable
data class ExemplarProperty(
    @Serializable(with = Hex32Serializer::class) val id: Long,
    val name: String? = null,
    val valueType: String,
    val expectedType: String? = null,
    val typeMatchesExpected: Boolean? = null,
    val values: List<JsonElement>,
    val decodedValues: List<DecodedPropertyValue>? = null,
    val semanticType: String? = null,
    val interpretation: JsonElement? = null,
    val rawHex: String? = null,
    val decodeWarning: String? = null,
)

@Serializable
data class ExemplarModel(
    val tgi: Tgi,
    val parentCohort: Tgi? = null,
    val exemplarName: String? = null,
    val properties: List<ExemplarProperty>,
    val parentChain: List<ParentChainItem> = emptyList(),
    val warnings: List<String> = emptyList(),
)

@Serializable
data class CohortModel(
    val tgi: Tgi,
    val parentCohort: Tgi? = null,
    val cohortName: String? = null,
    val properties: List<ExemplarProperty>,
    val parentChain: List<ParentChainItem> = emptyList(),
    val warnings: List<String> = emptyList(),
)

@Serializable
data class ParentChainItem(
    val tgi: Tgi,
    val name: String? = null,
    val propertyCount: Int? = null,
    val resolved: Boolean,
    val sourcePackagePath: String? = null,
    val warning: String? = null,
)

@Serializable
data class LTextModel(
    val tgi: Tgi,
    val text: String,
    val length: Int,
)

@Serializable
data class LuaModel(
    val tgi: Tgi,
    val text: String,
    val length: Int,
    val lineCount: Int,
)

@Serializable
data class SC4PathCoordinate(
    val x: Float,
    val y: Float,
    val z: Float,
)

@Serializable
data class SC4PathRecord(
    val comment: String? = null,
    val transportType: String,
    val classNumber: Int,
    val entry: String,
    val exit: String,
    val junction: Boolean,
    val coords: List<SC4PathCoordinate>,
)

@Serializable
data class SC4StopPathRecord(
    val comment: String? = null,
    val uk: Boolean,
    val transportType: String,
    val classNumber: Int,
    val entry: String,
    val exit: String,
    val coord: SC4PathCoordinate,
)

@Serializable
data class SC4PathsModel(
    val tgi: Tgi,
    val terrainVariance: Boolean,
    val pathCount: Int,
    val stopPathCount: Int,
    val textPreview: String,
    val paths: List<SC4PathRecord>,
    val stopPaths: List<SC4StopPathRecord>,
)

@Serializable
data class ListEntriesRequest(
    val path: String,
    val limit: Int? = null,
    val offset: Int? = null,
    val typeFilter: Long? = null,
    val groupFilter: Long? = null,
    val kindFilter: KnownEntryKind? = null,
    val labelContains: String? = null,
)

@Serializable
data class ListEntriesResult(
    val packagePath: String,
    val entryCount: Int,
    val entries: List<EntrySummary>,
)

@Serializable
data class SummarizePackageRequest(
    val path: String,
)

@Serializable
data class InspectPackageRequest(
    val path: String,
    val maxNotableEntries: Int? = null,
    val maxObjectHints: Int? = null,
)

@Serializable
data class IndexPluginsRequest(
    val rootPath: String,
    val forceRefresh: Boolean = false,
    val maxFiles: Int? = null,
)

@Serializable
data class IndexStatusRequest(
    val rootPath: String,
)

@Serializable
data class SearchIndexRequest(
    val rootPath: String,
    val query: String? = null,
    val kindFilter: KnownEntryKind? = null,
    val objectClass: String? = null,
    val propertyId: Long? = null,
    val limit: Int? = null,
    val offset: Int? = null,
)

@Serializable
data class ExplainEntryRequest(
    val path: String,
    val tgi: Tgi,
)

@Serializable
data class PackageKindSummary(
    val kind: KnownEntryKind,
    val count: Int,
)

@Serializable
data class PackageSummary(
    val packagePath: String,
    val entryCount: Int,
    val compressedCount: Int,
    val uncompressedCount: Int,
    val countsByKind: List<PackageKindSummary>,
    val topLabels: List<String>,
)

@Serializable
data class NotableEntry(
    val tgi: Tgi,
    val kind: KnownEntryKind,
    val label: String? = null,
    val size: Long? = null,
    val reason: String,
)

@Serializable
data class Sc4ObjectHint(
    val tgi: Tgi,
    val objectClass: String,
    val name: String? = null,
    val exemplarType: String? = null,
    val propertyCount: Int,
    val parentCohort: Tgi? = null,
    val transitEnabled: Boolean = false,
    val resourceKeys: List<Tgi> = emptyList(),
)

@Serializable
data class InspectPackageResult(
    val packagePath: String,
    val entryCount: Int,
    val compressedCount: Int,
    val uncompressedCount: Int,
    val countsByKind: List<PackageKindSummary>,
    val topLabels: List<String>,
    val notableEntries: List<NotableEntry>,
    val sc4ObjectHints: List<Sc4ObjectHint>,
    val warnings: List<String>,
    val recommendedNextTools: List<String>,
)

@Serializable
data class IndexPluginsResult(
    val rootPath: String,
    val cachePath: String,
    val fileCount: Int,
    val indexedFileCount: Int,
    val entryCount: Int,
    val skippedFileCount: Int,
    val warningCount: Int,
    val warnings: List<String>,
    val builtAtEpochMillis: Long,
    val complete: Boolean = false,
)

@Serializable
data class IndexStatusResult(
    val rootPath: String,
    val cachePath: String,
    val exists: Boolean,
    val fileCount: Int,
    val entryCount: Int,
    val staleIndexedFileCount: Int,
    val missingIndexedFileCount: Int,
    val builtAtEpochMillis: Long? = null,
    val unindexedFileCount: Int = 0,
    val complete: Boolean = false,
)

@Serializable
data class SearchIndexMatch(
    val packagePath: String,
    val tgi: Tgi,
    val kind: KnownEntryKind,
    val label: String? = null,
    val exemplarName: String? = null,
    val exemplarType: String? = null,
    val objectClass: String? = null,
    val matchedField: String,
    val context: String,
)

@Serializable
data class SearchIndexResult(
    val rootPath: String,
    val cachePath: String,
    val totalMatches: Int,
    val offset: Int,
    val limit: Int,
    val matches: List<SearchIndexMatch>,
)

@Serializable
data class ResolveTgiRequest(
    val rootPath: String,
    val tgi: Tgi,
)

@Serializable
data class TgiCopy(
    val packagePath: String,
    val relativePath: String,
    val loadPosition: Int,
    val entryIndex: Int,
    val size: Long,
    val wins: Boolean,
)

@Serializable
data class PatchedProperty(
    @Serializable(with = Hex32Serializer::class) val id: Long,
    val name: String? = null,
)

@Serializable
data class ExemplarPatchRef(
    val tgi: Tgi,
    val packagePath: String,
    val relativePath: String,
    val loadPosition: Int,
    val name: String? = null,
    val patchedProperties: List<PatchedProperty>,
)

@Serializable
data class ResolveTgiResult(
    val rootPath: String,
    val tgi: Tgi,
    val loadedFileCount: Int,
    val copies: List<TgiCopy>,
    val winner: TgiCopy? = null,
    val patches: List<ExemplarPatchRef>,
    val warnings: List<String>,
    val copyCount: Int = copies.size,
)

@Serializable
data class ExplanationField(
    val name: String,
    val value: String,
)

@Serializable
data class ExplanationRelationship(
    val kind: String,
    val tgi: Tgi? = null,
    val label: String? = null,
    val resolved: Boolean? = null,
)

@Serializable
data class ExplainEntryResult(
    val packagePath: String,
    val tgi: Tgi,
    val kind: KnownEntryKind,
    val summary: String,
    val importantFields: List<ExplanationField>,
    val relationships: List<ExplanationRelationship>,
    val warnings: List<String>,
    val suggestedNextTools: List<String>,
)

@Serializable
data class ReadExemplarRequest(
    val path: String,
    val tgi: Tgi,
    val resolveParent: Boolean = false,
    val rootPath: String? = null,
)

@Serializable
data class ReadCohortRequest(
    val path: String,
    val tgi: Tgi,
    val resolveParent: Boolean = false,
    val rootPath: String? = null,
)

@Serializable
data class ReadExemplarTextRequest(
    val path: String,
    val tgi: Tgi,
)

@Serializable
data class ReadCohortTextRequest(
    val path: String,
    val tgi: Tgi,
)

@Serializable
data class ExportExemplarTextRequest(
    val path: String,
    val tgi: Tgi,
    val outputPath: String,
)

@Serializable
data class ExportCohortTextRequest(
    val path: String,
    val tgi: Tgi,
    val outputPath: String,
)

@Serializable
data class ReadLTextRequest(
    val path: String,
    val tgi: Tgi,
)

@Serializable
data class ReadLuaRequest(
    val path: String,
    val tgi: Tgi,
)

@Serializable
data class ExportLuaTextRequest(
    val path: String,
    val tgi: Tgi,
    val outputPath: String,
)

@Serializable
data class WriteLuaEntryRequest(
    val outputPath: String,
    val tgi: Tgi,
    val text: String,
    val compressed: Boolean = true,
    val overwrite: Boolean = false,
    val merge: Boolean = false,
)

@Serializable
data class WriteLuaEntryResult(
    val outputPath: String,
    val tgi: Tgi,
    val entryCount: Int,
    val bytesWritten: Long,
)

@Serializable
data class ReadSC4PathsRequest(
    val path: String,
    val tgi: Tgi,
)

@Serializable
data class ExportSC4PathsTextRequest(
    val path: String,
    val tgi: Tgi,
    val outputPath: String,
)

@Serializable
data class ExportSC4PathsJsonRequest(
    val path: String,
    val tgi: Tgi,
    val outputPath: String,
)

@Serializable
data class ReadS3dRequest(
    val path: String,
    val tgi: Tgi,
)

@Serializable
data class ReadFshRequest(
    val path: String,
    val tgi: Tgi,
    val previewElementIndex: Int? = null,
    val previewImageIndex: Int? = null,
)

@Serializable
data class ReadImageEntryRequest(
    val path: String,
    val tgi: Tgi,
    val elementIndex: Int? = null,
    val imageIndex: Int? = null,
)

@Serializable
data class ExportFshPngRequest(
    val path: String,
    val tgi: Tgi,
    val outputPath: String,
    val elementIndex: Int? = null,
    val imageIndex: Int? = null,
)

@Serializable
data class DescribePropertyRequest(
    val id: Long,
)

@Serializable
data class FindPropertiesRequest(
    val query: String,
    val limit: Int? = null,
)

@Serializable
data class FindPropertiesResult(
    val total: Int,
    val properties: List<PropertyDescription>,
)

@Serializable
data class DecodePropertyValueRequest(
    val id: Long,
    val values: List<JsonElement>,
)

@Serializable
data class DecodeQfsRequest(
    val payloadBase64: String,
    val maxBytes: Int? = null,
    val hasDbpfSizePrefix: Boolean? = null,
)

@Serializable
data class ReadRawEntryRequest(
    val path: String,
    val tgi: Tgi,
    val maxBytes: Int? = null,
)

@Serializable
data class ExemplarPropertyInput(
    val id: Long,
    val type: String? = null,
    val values: List<JsonElement>,
)

@Serializable
data class ExemplarWriteEntry(
    val tgi: Tgi,
    val isCohort: Boolean = false,
    val parentCohort: Tgi? = null,
    val properties: List<ExemplarPropertyInput>,
)

@Serializable
data class WriteExemplarsRequest(
    val outputPath: String,
    val entries: List<ExemplarWriteEntry>,
    val compressed: Boolean = true,
    val overwrite: Boolean = false,
    val merge: Boolean = false,
    val validateAgainstRegistry: Boolean = true,
)

@Serializable
data class WriteExemplarsResult(
    val outputPath: String,
    val entryCount: Int,
    val bytesWritten: Long,
    val warnings: List<String> = emptyList(),
)

@Serializable
data class PatchExemplarRequest(
    val sourcePath: String,
    val tgi: Tgi,
    val outputPath: String,
    /** TGI of the written entry. Default: the source TGI, which makes an override of the source. */
    val outputTgi: Tgi? = null,
    val set: List<ExemplarPropertyInput> = emptyList(),
    val remove: List<Long> = emptyList(),
    val compressed: Boolean = true,
    val overwrite: Boolean = false,
    val merge: Boolean = false,
    val validateAgainstRegistry: Boolean = true,
)

@Serializable
data class PropertyChange(
    @Serializable(with = Hex32Serializer::class) val id: Long,
    val name: String?,
    /** added, changed or removed */
    val change: String,
    val before: List<JsonElement>? = null,
    val after: List<JsonElement>? = null,
)

@Serializable
data class PatchExemplarResult(
    val outputPath: String,
    val outputTgi: Tgi,
    val entryCount: Int,
    val bytesWritten: Long,
    val changes: List<PropertyChange>,
    val unchangedPropertyCount: Int,
    val warnings: List<String> = emptyList(),
)

// NAM network rules. Results are text in RUL notation, not one JSON field per value, because the
// files are large (the NAM controller's RUL2 has close to a million lines).

/** [path] is a DBPF package (then [tgi], default the standard RUL entry) or a loose RUL text file. */
@Serializable
data class ReadRul0Request(
    val path: String,
    val tgi: Tgi? = null,
    val ids: List<Long>,
)

@Serializable
data class ReadRul0Result(
    val path: String,
    val tgi: String? = null,
    val pieceCount: Int,
    /** Each piece after CopyFrom, Rotate, Transpose and Translate, in RUL0 notation. */
    val pieces: List<List<String>>,
    val notFound: List<String> = emptyList(),
    /** Section IDs that occur more than once ("0x... at lines a, b"). The game uses the first. */
    val duplicateSectionCount: Int,
    val duplicateSections: List<String> = emptyList(),
)

@Serializable
data class ReadRulLinesRequest(
    val path: String,
    val tgi: Tgi? = null,
    /** Only lines that use this tile ID. */
    val tileId: Long? = null,
    /** RUL1 only: only sections whose name contains this text, for example "RoadRail". */
    val section: String? = null,
    val offset: Int = 0,
    val limit: Int = 50,
)

@Serializable
data class ReadRulLinesResult(
    val path: String,
    val tgi: String? = null,
    val ruleCount: Int,
    val totalMatches: Int,
    val offset: Int,
    val limit: Int,
    /** "L<line> [<section or NAM source file>] <line as written>" */
    val lines: List<String>,
    val malformedLineCount: Int = 0,
    val malformedLines: List<String> = emptyList(),
)

@Serializable
data class CheckRul2Request(
    val path: String,
    val tgi: Tgi? = null,
    /** Also list pairs whose lines all give the same result. */
    val includeSameResult: Boolean = false,
    val offset: Int = 0,
    val limit: Int = 20,
)

@Serializable
data class CheckRul2Result(
    val path: String,
    val tgi: String? = null,
    val ruleCount: Int,
    /** Pairs with more than one line and different results. */
    val conflictCount: Int,
    /** Pairs with more than one line and the same result. */
    val sameResultCount: Int,
    val offset: Int,
    val limit: Int,
    /** Each group: a header line, then the lines for that pair. */
    val groups: List<List<String>>,
    val malformedLineCount: Int,
    val malformedLines: List<String> = emptyList(),
    val note: String,
)

@Serializable
data class SearchRulRequest(
    val id: Long,
    /** One DBPF package or RUL text file. Give this or rootPath. */
    val path: String? = null,
    /** An indexed Plugins folder: every RUL0, RUL1 and RUL2 entry in it is searched. */
    val rootPath: String? = null,
    val limitPerSource: Int = 20,
)

@Serializable
data class RulSearchHits(
    val path: String,
    val tgi: String? = null,
    val kind: String,
    val totalMatches: Int,
    val lines: List<String>,
)

@Serializable
data class SearchRulResult(
    val id: String,
    val sources: List<RulSearchHits>,
    val warnings: List<String> = emptyList(),
)

@Serializable
data class LTextWriteEntry(
    val tgi: Tgi,
    val text: String,
)

@Serializable
data class WriteLTextRequest(
    val outputPath: String,
    val entries: List<LTextWriteEntry>,
    val compressed: Boolean = true,
    val overwrite: Boolean = false,
    val merge: Boolean = false,
)

@Serializable
data class WriteLTextResult(
    val outputPath: String,
    val entryCount: Int,
    val bytesWritten: Long,
)

@Serializable
data class FshElementInput(
    val format: String,
    val label: String? = null,
    val imagesPngBase64: List<String>,
)

@Serializable
data class FshWriteEntry(
    val tgi: Tgi,
    val dirId: String = "G264",
    val elements: List<FshElementInput>,
)

@Serializable
data class WriteFshRequest(
    val outputPath: String,
    val entries: List<FshWriteEntry>,
    val compressed: Boolean = true,
    val overwrite: Boolean = false,
    val merge: Boolean = false,
)

@Serializable
data class WriteFshResult(
    val outputPath: String,
    val entryCount: Int,
    val bytesWritten: Long,
    val warnings: List<String> = emptyList(),
)

@Serializable
data class ReadIniRequest(
    val path: String,
    val tgi: Tgi,
)

@Serializable
data class ReadIniResult(
    val path: String,
    val tgi: Tgi,
    val compressed: Boolean,
    val size: Int,
    val text: String,
)

@Serializable
data class WriteIniRequest(
    val outputPath: String,
    val tgi: Tgi,
    val text: String,
    val compressed: Boolean = true,
    val overwrite: Boolean = false,
    val merge: Boolean = false,
)

@Serializable
data class WriteIniResult(
    val outputPath: String,
    val tgi: Tgi,
    val entryCount: Int,
    val bytesWritten: Long,
)

@Serializable
data class RawWriteEntry(
    val tgi: Tgi,
    val payloadBase64: String,
)

@Serializable
data class WriteRawEntriesRequest(
    val outputPath: String,
    val entries: List<RawWriteEntry>,
    val compressed: Boolean = true,
    val overwrite: Boolean = false,
    val merge: Boolean = false,
)

@Serializable
data class WriteRawEntriesResult(
    val outputPath: String,
    val entryCount: Int,
    val bytesWritten: Long,
)

@Serializable
data class ExportPackageToFolderRequest(
    val path: String,
    val outputDir: String,
    val overwrite: Boolean = false,
)

@Serializable
data class ExportPackageToFolderResult(
    val outputDir: String,
    val entryCount: Int,
    val textExemplarCount: Int,
    val ltextCount: Int,
    val rawCount: Int,
    val folders: Map<String, Int>,
    val warnings: List<String> = emptyList(),
)

@Serializable
data class BuildPackageFromFolderRequest(
    val folder: String,
    val outputPath: String,
    val compressed: Boolean = true,
    val overwrite: Boolean = false,
)

@Serializable
data class BuildPackageFromFolderResult(
    val outputPath: String,
    val entryCount: Int,
    val bytesWritten: Long,
    val exemplarCount: Int,
    val ltextCount: Int,
    val rawCount: Int,
    val warnings: List<String> = emptyList(),
)

@Serializable
data class ReadKeyCfgRequest(
    val path: String,
    val tgi: Tgi,
)

@Serializable
data class ReadCursorRequest(
    val path: String,
    val tgi: Tgi,
)

@Serializable
data class RawEntryModel(
    val tgi: Tgi,
    val kind: KnownEntryKind,
    val compressed: Boolean,
    val size: Int,
    val payloadBase64: String,
    val payloadHexPreview: String,
    val utf8Preview: String? = null,
)

@Serializable
data class QfsDecodedModel(
    val compressedSize: Int,
    val decodedSize: Int,
    val declaredDecodedSize: Int,
    val hasDbpfSizePrefix: Boolean,
    val extendedHeader: Boolean,
    val payloadBase64: String,
    val payloadHexPreview: String,
    val utf8Preview: String? = null,
)

@Serializable
data class TextEntryModel(
    val tgi: Tgi,
    val kind: KnownEntryKind,
    val format: String,
    val propertyCount: Int? = null,
    val text: String,
)

@Serializable
data class ExportedFileModel(
    val tgi: Tgi,
    val kind: KnownEntryKind,
    val format: String,
    val outputPath: String,
    val bytesWritten: Long,
)

@Serializable
data class PropertyDescription(
    @Serializable(with = Hex32Serializer::class) val id: Long,
    val name: String,
    val type: String? = null,
    val description: String? = null,
)

@Serializable
data class DecodedPropertyValue(
    val index: Int,
    val raw: JsonElement,
    val normalized: JsonElement,
    val decimal: Long? = null,
    val hex: String? = null,
    val text: String? = null,
    val boolean: Boolean? = null,
    val label: String? = null,
)

@Serializable
data class DecodedPropertyModel(
    val property: PropertyDescription,
    val values: List<DecodedPropertyValue>,
    val semanticType: String? = null,
    val interpretation: JsonElement? = null,
)

/** One binding line of a KEYCFG table, as the game's cRZWinKeyAcceleratorRes parses it. */
@Serializable
data class KeyCfgBinding(
    val line: Int,
    val keys: String,
    val virtualKey: Int,
    val keyName: String? = null,
    val keyUp: Boolean,
    val shift: Boolean,
    val control: Boolean,
    val alt: Boolean,
    /** The accelerator code the game registers: vk | up << 28 | shift 0x10000 | control 0x20000 | alt 0x40000. */
    val keyCode: String,
    val commandId: String,
    val data: List<String> = emptyList(),
    val commandName: String? = null,
    val description: String? = null,
    /** The game keeps the first binding of a key code and drops the others. */
    val shadowedByLine: Int? = null,
)

@Serializable
data class KeyCfgIgnoredLine(
    val line: Int,
    val text: String,
)

@Serializable
data class KeyCfgModel(
    val tgi: Tgi,
    val compressed: Boolean,
    val size: Int,
    val bindings: List<KeyCfgBinding>,
    val ignoredLines: List<KeyCfgIgnoredLine>,
)

@Serializable
data class CursorBitmapHeader(
    val headerSize: Long,
    val width: Int,
    /** BMP height of the XOR and AND masks together: two times the image height. */
    val height: Int,
    val planes: Int,
    val bitCount: Int,
    val compression: Long,
    val imageSize: Long,
)

@Serializable
data class CursorImage(
    val index: Int,
    /** 0 means 256. */
    val width: Int,
    val height: Int,
    val colorCount: Int,
    val reserved: Int,
    /** Only in cursor files (file type 2). Icon files keep planes and bit count in these words. */
    val hotspotX: Int? = null,
    val hotspotY: Int? = null,
    val planes: Int? = null,
    val bitCount: Int? = null,
    val bytesInRes: Long,
    val imageOffset: Long,
    /** "bmp", "png" or "invalid". */
    val imageFormat: String,
    val bitmap: CursorBitmapHeader? = null,
)

@Serializable
data class CursorModel(
    val tgi: Tgi,
    val compressed: Boolean,
    val size: Int,
    /** 1 = icon, 2 = cursor. */
    val fileType: Int,
    val images: List<CursorImage>,
    val warnings: List<String> = emptyList(),
)

@Serializable
data class S3dVertGroupSummary(
    val index: Int,
    val vertexCount: Int,
)

@Serializable
data class S3dIndxGroupSummary(
    val index: Int,
    val indexCount: Int,
)

@Serializable
data class S3dPrimSummary(
    val type: String,
    val firstIndex: Int,
    val indexCount: Int,
)

@Serializable
data class S3dPrimGroupSummary(
    val index: Int,
    val primitiveCount: Int,
    val primitives: List<S3dPrimSummary>,
)

@Serializable
data class S3dMaterialSummary(
    val id: String,
    val wrapU: String,
    val wrapV: String,
    val magFilter: String,
    val minFilter: String,
    val animRate: Int,
    val animMode: Int,
    val name: String? = null,
)

@Serializable
data class S3dMatsGroupSummary(
    val index: Int,
    val flags: List<String>,
    val alphaFunc: String,
    val depthFunc: String,
    val sourceBlend: String,
    val destBlend: String,
    val alphaThreshold: Int,
    val materialCount: Int,
    val materials: List<S3dMaterialSummary>,
)

@Serializable
data class S3dAnimGroupSummary(
    val index: Int,
    val name: String? = null,
    val flags: Int,
    val frameBlockCount: Int,
)

@Serializable
data class S3dPropSummary(
    val meshIndex: Int,
    val frameIndex: Int,
    val assignmentType: String,
    val assignedValue: String,
)

@Serializable
data class S3dRegpSummary(
    val name: String,
    val transformCount: Int,
)

@Serializable
data class S3dModel(
    val tgi: Tgi,
    val vertGroupCount: Int,
    val indxGroupCount: Int,
    val primGroupCount: Int,
    val matsGroupCount: Int,
    val propCount: Int,
    val regpCount: Int,
    val totalVertices: Int,
    val totalIndices: Int,
    val totalPrimitives: Int,
    val animFrameCount: Int,
    val animFrameRate: Int,
    val animPlayMode: String,
    val animDisplacement: Float,
    val vertGroups: List<S3dVertGroupSummary>,
    val indxGroups: List<S3dIndxGroupSummary>,
    val primGroups: List<S3dPrimGroupSummary>,
    val matsGroups: List<S3dMatsGroupSummary>,
    val animGroups: List<S3dAnimGroupSummary>,
    val props: List<S3dPropSummary>,
    val regpGroups: List<S3dRegpSummary>,
)

@Serializable
data class FshImageSummary(
    val index: Int,
    val width: Int,
    val height: Int,
    val mipLevel: Int,
)

@Serializable
data class FshElementSummary(
    val index: Int,
    val format: String,
    val label: String? = null,
    val imageCount: Int,
    val images: List<FshImageSummary>,
)

@Serializable
data class FshModel(
    val tgi: Tgi,
    val dirId: String,
    val elementCount: Int,
    val imageCount: Int,
    val elements: List<FshElementSummary>,
    val preview: ImageEntryModel? = null,
)

@Serializable
data class ImageEntryModel(
    val tgi: Tgi,
    val kind: KnownEntryKind,
    val format: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val elementIndex: Int? = null,
    val imageIndex: Int? = null,
    val payloadBase64: String,
)

interface DbpfService {
    val backendName: String

    fun listEntries(request: ListEntriesRequest): ListEntriesResult

    fun summarizePackage(request: SummarizePackageRequest): PackageSummary

    fun inspectPackage(request: InspectPackageRequest): InspectPackageResult

    fun indexPlugins(request: IndexPluginsRequest): IndexPluginsResult

    fun indexStatus(request: IndexStatusRequest): IndexStatusResult

    fun searchIndex(request: SearchIndexRequest): SearchIndexResult

    fun resolveTgi(request: ResolveTgiRequest): ResolveTgiResult

    fun explainEntry(request: ExplainEntryRequest): ExplainEntryResult

    fun readExemplar(request: ReadExemplarRequest): ExemplarModel

    fun readCohort(request: ReadCohortRequest): CohortModel

    fun readExemplarText(request: ReadExemplarTextRequest): TextEntryModel

    fun readCohortText(request: ReadCohortTextRequest): TextEntryModel

    fun exportExemplarText(request: ExportExemplarTextRequest): ExportedFileModel

    fun exportCohortText(request: ExportCohortTextRequest): ExportedFileModel

    fun readLText(request: ReadLTextRequest): LTextModel

    fun readLua(request: ReadLuaRequest): LuaModel

    fun exportLuaText(request: ExportLuaTextRequest): ExportedFileModel

    fun writeLuaEntry(request: WriteLuaEntryRequest): WriteLuaEntryResult

    fun readSC4Paths(request: ReadSC4PathsRequest): SC4PathsModel

    fun readSC4PathsText(request: ReadSC4PathsRequest): TextEntryModel

    fun exportSC4PathsText(request: ExportSC4PathsTextRequest): ExportedFileModel

    fun exportSC4PathsJson(request: ExportSC4PathsJsonRequest): ExportedFileModel

    fun readS3d(request: ReadS3dRequest): S3dModel

    fun transformS3d(request: TransformS3dRequest): TransformS3dResult

    fun buildS3d(request: BuildS3dRequest): WriteS3dResult

    fun editS3d(request: EditS3dRequest): WriteS3dResult

    fun renderS3dPng(request: RenderS3dRequest): RenderS3dResult

    fun exportS3dObj(request: ExportS3dObjRequest): ExportS3dObjResult

    fun readFsh(request: ReadFshRequest): FshModel

    fun readImageEntry(request: ReadImageEntryRequest): ImageEntryModel

    fun exportFshPng(request: ExportFshPngRequest): ExportedFileModel

    fun describeProperty(request: DescribePropertyRequest): PropertyDescription

    fun findProperties(request: FindPropertiesRequest): FindPropertiesResult

    fun decodePropertyValue(request: DecodePropertyValueRequest): DecodedPropertyModel

    fun decodeQfs(request: DecodeQfsRequest): QfsDecodedModel

    fun readKeyCfg(request: ReadKeyCfgRequest): KeyCfgModel

    fun readCursor(request: ReadCursorRequest): CursorModel

    fun readRawEntry(request: ReadRawEntryRequest): RawEntryModel

    fun writeExemplars(request: WriteExemplarsRequest): WriteExemplarsResult

    fun patchExemplar(request: PatchExemplarRequest): PatchExemplarResult

    fun readRul0(request: ReadRul0Request): ReadRul0Result

    fun readRul1(request: ReadRulLinesRequest): ReadRulLinesResult

    fun readRul2(request: ReadRulLinesRequest): ReadRulLinesResult

    fun checkRul2(request: CheckRul2Request): CheckRul2Result

    fun searchRul(request: SearchRulRequest): SearchRulResult

    fun writeLText(request: WriteLTextRequest): WriteLTextResult

    fun writeFsh(request: WriteFshRequest): WriteFshResult

    fun readIni(request: ReadIniRequest): ReadIniResult

    fun writeIni(request: WriteIniRequest): WriteIniResult

    fun writeRawEntries(request: WriteRawEntriesRequest): WriteRawEntriesResult

    fun exportPackageToFolder(request: ExportPackageToFolderRequest): ExportPackageToFolderResult

    fun buildPackageFromFolder(request: BuildPackageFromFolderRequest): BuildPackageFromFolderResult
}
