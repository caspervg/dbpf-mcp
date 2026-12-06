package com.github.caspervg.dbpfmcp.server

import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.double
import com.github.caspervg.dbpfmcp.core.BuildS3dRequest
import com.github.caspervg.dbpfmcp.core.EditS3dRequest
import com.github.caspervg.dbpfmcp.core.RenderS3dRequest
import com.github.caspervg.dbpfmcp.core.RenderS3dResult
import com.github.caspervg.dbpfmcp.core.ExportS3dObjRequest
import com.github.caspervg.dbpfmcp.core.ExportS3dObjResult
import com.github.caspervg.dbpfmcp.core.WriteS3dResult
import com.github.caspervg.dbpfmcp.core.S3dVariants
import com.github.caspervg.dbpfmcp.core.S3dOutputOptions
import com.github.caspervg.dbpfmcp.core.S3dModelSpec
import com.github.caspervg.dbpfmcp.core.S3dPropExemplarSpec
import com.github.caspervg.dbpfmcp.core.S3dEditOp
import com.github.caspervg.dbpfmcp.core.S3dSceneModel
import com.github.caspervg.dbpfmcp.backend.scdbpf.ScdbpfAdapter
import com.github.caspervg.dbpfmcp.core.DecodeQfsRequest
import com.github.caspervg.dbpfmcp.core.DecodePropertyValueRequest
import com.github.caspervg.dbpfmcp.core.DbpfException
import com.github.caspervg.dbpfmcp.core.ExemplarProperty
import com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput
import com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry
import com.github.caspervg.dbpfmcp.core.ExportedFileModel
import com.github.caspervg.dbpfmcp.core.ExportCohortTextRequest
import com.github.caspervg.dbpfmcp.core.ExportExemplarTextRequest
import com.github.caspervg.dbpfmcp.core.ExportFshPngRequest
import com.github.caspervg.dbpfmcp.core.ExportLuaTextRequest
import com.github.caspervg.dbpfmcp.core.ExportSC4PathsJsonRequest
import com.github.caspervg.dbpfmcp.core.ExportSC4PathsTextRequest
import com.github.caspervg.dbpfmcp.core.ExplainEntryRequest
import com.github.caspervg.dbpfmcp.core.ExplainEntryResult
import com.github.caspervg.dbpfmcp.core.IndexPluginsRequest
import com.github.caspervg.dbpfmcp.core.IndexStatusRequest
import com.github.caspervg.dbpfmcp.core.InspectPackageRequest
import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.KnownEntryKind
import com.github.caspervg.dbpfmcp.core.ListEntriesRequest
import com.github.caspervg.dbpfmcp.core.ParentChainItem
import com.github.caspervg.dbpfmcp.core.ReadCohortRequest
import com.github.caspervg.dbpfmcp.core.ReadCohortTextRequest
import com.github.caspervg.dbpfmcp.core.ReadExemplarRequest
import com.github.caspervg.dbpfmcp.core.ReadExemplarTextRequest
import com.github.caspervg.dbpfmcp.core.ReadFshRequest
import com.github.caspervg.dbpfmcp.core.ReadImageEntryRequest
import com.github.caspervg.dbpfmcp.core.ReadKeyCfgRequest
import com.github.caspervg.dbpfmcp.core.ReadLTextRequest
import com.github.caspervg.dbpfmcp.core.ReadLuaRequest
import com.github.caspervg.dbpfmcp.core.ReadRawEntryRequest
import com.github.caspervg.dbpfmcp.core.ResolveTgiRequest
import com.github.caspervg.dbpfmcp.core.ResolveTgiResult
import com.github.caspervg.dbpfmcp.core.TgiCopy
import com.github.caspervg.dbpfmcp.core.ReadS3dRequest
import com.github.caspervg.dbpfmcp.core.S3dBounds
import com.github.caspervg.dbpfmcp.core.S3dPivot
import com.github.caspervg.dbpfmcp.core.S3dVector
import com.github.caspervg.dbpfmcp.core.TransformS3dRequest
import com.github.caspervg.dbpfmcp.core.TransformS3dResult
import com.github.caspervg.dbpfmcp.core.ReadSC4PathsRequest
import com.github.caspervg.dbpfmcp.core.ReadTabBinaryRequest
import com.github.caspervg.dbpfmcp.core.SearchIndexRequest
import com.github.caspervg.dbpfmcp.core.SummarizePackageRequest
import com.github.caspervg.dbpfmcp.core.Tgi
import com.github.caspervg.dbpfmcp.core.WriteLuaEntryRequest
import com.github.caspervg.dbpfmcp.core.WriteLuaEntryResult
import com.github.caspervg.dbpfmcp.core.PatchExemplarRequest
import com.github.caspervg.dbpfmcp.core.PatchExemplarResult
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
import com.github.caspervg.dbpfmcp.semantics.parseHexId
import com.github.caspervg.dbpfmcp.semantics.parseTgi
import io.modelcontextprotocol.kotlin.sdk.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.Implementation
import io.modelcontextprotocol.kotlin.sdk.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.TextContent
import io.modelcontextprotocol.kotlin.sdk.Tool
import io.modelcontextprotocol.kotlin.sdk.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.StdioServerTransport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.io.asSink
import kotlinx.io.asSource
import kotlinx.io.buffered
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private const val DEFAULT_LIST_LIMIT = 200
private const val MAX_LIST_LIMIT = 1_000
private const val DEFAULT_RAW_MAX_BYTES = 4_096
private const val DEFAULT_KEYCFG_MAX_BYTES = 65_536
private const val DEFAULT_TAB_MAX_BYTES = 4_096
private const val DEFAULT_TAB_MAX_WORDS = 128
private const val MAX_ENTRY_PREVIEW_BYTES = 262_144
private const val MAX_TAB_WORDS = 4_096

fun main(): Unit = runBlocking {
    val adapter = ScdbpfAdapter()
    val json = Json { prettyPrint = true }
    val closed = CompletableDeferred<Unit>()
    val server = Server(
        serverInfo = Implementation("dbpf-mcp", "0.1.0"),
        options = ServerOptions(
            capabilities = ServerCapabilities(
                tools = ServerCapabilities.Tools(listChanged = false),
            ),
        ),
    ) {
        addTool(
            name = "list_entries",
            description = "List DBPF entries by TGI and basic metadata",
            inputSchema = listEntriesInputSchema(),
            title = "List DBPF Entries",
            toolAnnotations = readOnlyToolAnnotations("List DBPF Entries"),
        ) { request ->
            handleTool(json) {
                val result = adapter.listEntries(parseListEntriesRequest(request))
                buildJsonObject {
                    put("packagePath", result.packagePath)
                    put("entryCount", result.entryCount)
                    putJsonArray("entries") {
                        result.entries.forEach { entry ->
                            add(
                                buildJsonObject {
                                    put("tgi", tgiJson(entry.tgi))
                                    put("kind", entry.kind.name)
                                    put("size", entry.size?.let(::JsonPrimitive) ?: JsonNull)
                                    put("compressed", entry.compressed?.let(::JsonPrimitive) ?: JsonNull)
                                    put("label", entry.label?.let(::JsonPrimitive) ?: JsonNull)
                                }
                            )
                        }
                    }
                }
            }
        }
        addTool(
            name = "summarize_package",
            description = "Summarize a DBPF package by entry kind, compression, and common labels",
            inputSchema = summarizePackageInputSchema(),
            title = "Summarize Package",
            toolAnnotations = readOnlyToolAnnotations("Summarize Package"),
        ) { request ->
            handleTool(json) {
                val result = adapter.summarizePackage(parseSummarizePackageRequest(request))
                buildJsonObject {
                    put("packagePath", result.packagePath)
                    put("entryCount", result.entryCount)
                    put("compressedCount", result.compressedCount)
                    put("uncompressedCount", result.uncompressedCount)
                    putJsonArray("countsByKind") {
                        result.countsByKind.forEach { summary ->
                            add(
                                buildJsonObject {
                                    put("kind", summary.kind.name)
                                    put("count", summary.count)
                                }
                            )
                        }
                    }
                    putJsonArray("topLabels") {
                        result.topLabels.forEach { add(JsonPrimitive(it)) }
                    }
                }
            }
        }
        addTool(
            name = "inspect_package",
            description = "Inspect one DBPF package and return bounded, agent-friendly SC4 hints without scanning folders",
            inputSchema = inspectPackageInputSchema(),
            title = "Inspect Package",
            toolAnnotations = readOnlyToolAnnotations("Inspect Package"),
        ) { request ->
            handleTool(json) {
                val result = adapter.inspectPackage(parseInspectPackageRequest(request))
                buildJsonObject {
                    put("packagePath", result.packagePath)
                    put("entryCount", result.entryCount)
                    put("compressedCount", result.compressedCount)
                    put("uncompressedCount", result.uncompressedCount)
                    putJsonArray("countsByKind") {
                        result.countsByKind.forEach { summary ->
                            add(
                                buildJsonObject {
                                    put("kind", summary.kind.name)
                                    put("count", summary.count)
                                }
                            )
                        }
                    }
                    putJsonArray("topLabels") {
                        result.topLabels.forEach { add(JsonPrimitive(it)) }
                    }
                    putJsonArray("notableEntries") {
                        result.notableEntries.forEach { entry ->
                            add(
                                buildJsonObject {
                                    put("tgi", tgiJson(entry.tgi))
                                    put("kind", entry.kind.name)
                                    put("label", entry.label?.let(::JsonPrimitive) ?: JsonNull)
                                    put("size", entry.size?.let(::JsonPrimitive) ?: JsonNull)
                                    put("reason", entry.reason)
                                }
                            )
                        }
                    }
                    putJsonArray("sc4ObjectHints") {
                        result.sc4ObjectHints.forEach { hint ->
                            add(
                                buildJsonObject {
                                    put("tgi", tgiJson(hint.tgi))
                                    put("objectClass", hint.objectClass)
                                    put("name", hint.name?.let(::JsonPrimitive) ?: JsonNull)
                                    put("exemplarType", hint.exemplarType?.let(::JsonPrimitive) ?: JsonNull)
                                    put("propertyCount", hint.propertyCount)
                                    put("parentCohort", hint.parentCohort?.let(::tgiJson) ?: JsonNull)
                                    put("transitEnabled", hint.transitEnabled)
                                    putJsonArray("resourceKeys") {
                                        hint.resourceKeys.forEach { add(tgiJson(it)) }
                                    }
                                }
                            )
                        }
                    }
                    putJsonArray("warnings") {
                        result.warnings.forEach { add(JsonPrimitive(it)) }
                    }
                    putJsonArray("recommendedNextTools") {
                        result.recommendedNextTools.forEach { add(JsonPrimitive(it)) }
                    }
                }
            }
        }
        addTool(
            name = "index_plugins",
            description = "Build or refresh a persistent metadata index for a Plugins folder; use before folder-wide search",
            inputSchema = indexPluginsInputSchema(),
            title = "Index Plugins",
            toolAnnotations = readOnlyToolAnnotations("Index Plugins"),
        ) { request ->
            handleTool(json) {
                val result = adapter.indexPlugins(parseIndexPluginsRequest(request))
                buildJsonObject {
                    put("rootPath", result.rootPath)
                    put("cachePath", result.cachePath)
                    put("fileCount", result.fileCount)
                    put("indexedFileCount", result.indexedFileCount)
                    put("entryCount", result.entryCount)
                    put("skippedFileCount", result.skippedFileCount)
                    put("warningCount", result.warningCount)
                    put("builtAtEpochMillis", result.builtAtEpochMillis)
                    putJsonArray("warnings") {
                        result.warnings.forEach { add(JsonPrimitive(it)) }
                    }
                }
            }
        }
        addTool(
            name = "index_status",
            description = "Report whether a Plugins folder has a current-ish local metadata index",
            inputSchema = indexStatusInputSchema(),
            title = "Index Status",
            toolAnnotations = readOnlyToolAnnotations("Index Status"),
        ) { request ->
            handleTool(json) {
                val result = adapter.indexStatus(parseIndexStatusRequest(request))
                buildJsonObject {
                    put("rootPath", result.rootPath)
                    put("cachePath", result.cachePath)
                    put("exists", result.exists)
                    put("fileCount", result.fileCount)
                    put("entryCount", result.entryCount)
                    put("staleIndexedFileCount", result.staleIndexedFileCount)
                    put("missingIndexedFileCount", result.missingIndexedFileCount)
                    put("builtAtEpochMillis", result.builtAtEpochMillis?.let(::JsonPrimitive) ?: JsonNull)
                }
            }
        }
        addTool(
            name = "search_index",
            description = "Search a previously built Plugins folder index without recursively scanning the folder",
            inputSchema = searchIndexInputSchema(),
            title = "Search Index",
            toolAnnotations = readOnlyToolAnnotations("Search Index"),
        ) { request ->
            handleTool(json) {
                val result = adapter.searchIndex(parseSearchIndexRequest(request))
                buildJsonObject {
                    put("rootPath", result.rootPath)
                    put("cachePath", result.cachePath)
                    put("totalMatches", result.totalMatches)
                    put("offset", result.offset)
                    put("limit", result.limit)
                    putJsonArray("matches") {
                        result.matches.forEach { match ->
                            add(
                                buildJsonObject {
                                    put("packagePath", match.packagePath)
                                    put("tgi", tgiJson(match.tgi))
                                    put("kind", match.kind.name)
                                    put("label", match.label?.let(::JsonPrimitive) ?: JsonNull)
                                    put("exemplarName", match.exemplarName?.let(::JsonPrimitive) ?: JsonNull)
                                    put("exemplarType", match.exemplarType?.let(::JsonPrimitive) ?: JsonNull)
                                    put("objectClass", match.objectClass?.let(::JsonPrimitive) ?: JsonNull)
                                    put("matchedField", match.matchedField)
                                    put("context", match.context)
                                }
                            )
                        }
                    }
                }
            }
        }
        addTool(
            name = "resolve_tgi",
            description = "Show every copy of a TGI in a Plugins folder in SC4 load order, which copy wins, and which exemplar patch cohorts target it. Scans the folder; no index needed. Covers only this folder, not the install Plugins folder or the base .dat files.",
            inputSchema = resolveTgiInputSchema(),
            title = "Resolve TGI",
            toolAnnotations = readOnlyToolAnnotations("Resolve TGI"),
        ) { request ->
            handleTool(json) {
                resolveTgiResultJson(adapter.resolveTgi(parseResolveTgiRequest(request)))
            }
        }
        addTool(
            name = "explain_entry",
            description = "Explain one DBPF entry in concise, agent-friendly SC4 terms",
            inputSchema = readEntryByTgiInputSchema(),
            title = "Explain Entry",
            toolAnnotations = readOnlyToolAnnotations("Explain Entry"),
        ) { request ->
            handleTool(json) {
                explanationJson(adapter.explainEntry(parseExplainEntryRequest(request)))
            }
        }
        addTool(
            name = "read_exemplar",
            description = "Decode a single exemplar entry into a stable semantic JSON model",
            inputSchema = readEntryByTgiInputSchema(includeResolveParent = true),
            title = "Read Exemplar",
            toolAnnotations = readOnlyToolAnnotations("Read Exemplar"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readExemplar(parseReadExemplarRequest(request))
                buildJsonObject {
                    put("tgi", tgiJson(result.tgi))
                    put("parentCohort", result.parentCohort?.let(::tgiJson) ?: JsonNull)
                    put("exemplarName", result.exemplarName?.let(::JsonPrimitive) ?: JsonNull)
                    putJsonArray("parentChain") {
                        result.parentChain.forEach { add(parentChainItemJson(it)) }
                    }
                    putJsonArray("properties") {
                        result.properties.forEach { property -> add(propertyJson(property)) }
                    }
                }
            }
        }
        addTool(
            name = "read_cohort",
            description = "Decode a single cohort entry into a stable semantic JSON model",
            inputSchema = readEntryByTgiInputSchema(includeResolveParent = true),
            title = "Read Cohort",
            toolAnnotations = readOnlyToolAnnotations("Read Cohort"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readCohort(parseReadCohortRequest(request))
                buildJsonObject {
                    put("tgi", tgiJson(result.tgi))
                    put("parentCohort", result.parentCohort?.let(::tgiJson) ?: JsonNull)
                    put("cohortName", result.cohortName?.let(::JsonPrimitive) ?: JsonNull)
                    putJsonArray("parentChain") {
                        result.parentChain.forEach { add(parentChainItemJson(it)) }
                    }
                    putJsonArray("properties") {
                        result.properties.forEach { property -> add(propertyJson(property)) }
                    }
                }
            }
        }
        addTool(
            name = "read_exemplar_text",
            description = "Render one exemplar as canonical SC4 text-exemplar syntax without writing files",
            inputSchema = readEntryByTgiInputSchema(),
            title = "Read Exemplar Text",
            toolAnnotations = readOnlyToolAnnotations("Read Exemplar Text"),
        ) { request ->
            handleTool(json) {
                textEntryJson(adapter.readExemplarText(parseReadExemplarTextRequest(request)))
            }
        }
        addTool(
            name = "read_cohort_text",
            description = "Render one cohort as canonical SC4 text-exemplar syntax without writing files",
            inputSchema = readEntryByTgiInputSchema(),
            title = "Read Cohort Text",
            toolAnnotations = readOnlyToolAnnotations("Read Cohort Text"),
        ) { request ->
            handleTool(json) {
                textEntryJson(adapter.readCohortText(parseReadCohortTextRequest(request)))
            }
        }
        addTool(
            name = "export_exemplar_text",
            description = "Render one exemplar as canonical SC4 text-exemplar syntax and write it to disk",
            inputSchema = exportEntryByTgiInputSchema(),
            title = "Export Exemplar Text",
            toolAnnotations = writeToolAnnotations("Export Exemplar Text"),
        ) { request ->
            handleTool(json) {
                exportedFileJson(adapter.exportExemplarText(parseExportExemplarTextRequest(request)))
            }
        }
        addTool(
            name = "export_cohort_text",
            description = "Render one cohort as canonical SC4 text-exemplar syntax and write it to disk",
            inputSchema = exportEntryByTgiInputSchema(),
            title = "Export Cohort Text",
            toolAnnotations = writeToolAnnotations("Export Cohort Text"),
        ) { request ->
            handleTool(json) {
                exportedFileJson(adapter.exportCohortText(parseExportCohortTextRequest(request)))
            }
        }
        addTool(
            name = "read_ltext",
            description = "Decode a single LTEXT entry into stable text JSON",
            inputSchema = readEntryByTgiInputSchema(),
            title = "Read LTEXT",
            toolAnnotations = readOnlyToolAnnotations("Read LTEXT"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readLText(parseReadLTextRequest(request))
                buildJsonObject {
                    put("tgi", tgiJson(result.tgi))
                    put("text", result.text)
                    put("length", result.length)
                }
            }
        }
        addTool(
            name = "read_lua",
            description = "Decode a single text LUA entry into stable source JSON",
            inputSchema = readEntryByTgiInputSchema(),
            title = "Read LUA",
            toolAnnotations = readOnlyToolAnnotations("Read LUA"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readLua(parseReadLuaRequest(request))
                buildJsonObject {
                    put("tgi", tgiJson(result.tgi))
                    put("text", result.text)
                    put("length", result.length)
                    put("lineCount", result.lineCount)
                }
            }
        }
        addTool(
            name = "export_lua_text",
            description = "Decode one text LUA entry and write the Lua source to disk",
            inputSchema = exportEntryByTgiInputSchema(),
            title = "Export LUA Text",
            toolAnnotations = writeToolAnnotations("Export LUA Text"),
        ) { request ->
            handleTool(json) {
                exportedFileJson(adapter.exportLuaText(parseExportLuaTextRequest(request)))
            }
        }
        addTool(
            name = "write_lua_entry",
            description = "Create or explicitly patch a DBPF package with one text LUA entry",
            inputSchema = writeLuaEntryInputSchema(),
            title = "Write LUA Entry",
            toolAnnotations = writeToolAnnotations("Write LUA Entry"),
        ) { request ->
            handleTool(json) {
                writeLuaEntryResultJson(adapter.writeLuaEntry(parseWriteLuaEntryRequest(request)))
            }
        }
        addTool(
            name = "read_sc4paths",
            description = "Decode a single SC4PATHS entry into stable path JSON",
            inputSchema = readEntryByTgiInputSchema(),
            title = "Read SC4PATHS",
            toolAnnotations = readOnlyToolAnnotations("Read SC4PATHS"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readSC4Paths(parseReadSC4PathsRequest(request))
                buildJsonObject {
                    put("tgi", tgiJson(result.tgi))
                    put("terrainVariance", result.terrainVariance)
                    put("pathCount", result.pathCount)
                    put("stopPathCount", result.stopPathCount)
                    put("textPreview", result.textPreview)
                    putJsonArray("paths") {
                        result.paths.forEach { path ->
                            add(
                                buildJsonObject {
                                    put("comment", path.comment?.let(::JsonPrimitive) ?: JsonNull)
                                    put("transportType", path.transportType)
                                    put("classNumber", path.classNumber)
                                    put("entry", path.entry)
                                    put("exit", path.exit)
                                    put("junction", path.junction)
                                    putJsonArray("coords") {
                                        path.coords.forEach { coord ->
                                            add(
                                                buildJsonObject {
                                                    put("x", coord.x)
                                                    put("y", coord.y)
                                                    put("z", coord.z)
                                                }
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                    putJsonArray("stopPaths") {
                        result.stopPaths.forEach { path ->
                            add(
                                buildJsonObject {
                                    put("comment", path.comment?.let(::JsonPrimitive) ?: JsonNull)
                                    put("uk", path.uk)
                                    put("transportType", path.transportType)
                                    put("classNumber", path.classNumber)
                                    put("entry", path.entry)
                                    put("exit", path.exit)
                                    putJsonObject("coord") {
                                        put("x", path.coord.x)
                                        put("y", path.coord.y)
                                        put("z", path.coord.z)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
        addTool(
            name = "read_sc4paths_text",
            description = "Render one SC4PATHS entry as canonical SC4PATHS text without writing files",
            inputSchema = readEntryByTgiInputSchema(),
            title = "Read SC4PATHS Text",
            toolAnnotations = readOnlyToolAnnotations("Read SC4PATHS Text"),
        ) { request ->
            handleTool(json) {
                textEntryJson(adapter.readSC4PathsText(parseReadSC4PathsRequest(request)))
            }
        }
        addTool(
            name = "export_sc4paths_text",
            description = "Render one SC4PATHS entry as canonical SC4PATHS text and write it to disk",
            inputSchema = exportEntryByTgiInputSchema(),
            title = "Export SC4PATHS Text",
            toolAnnotations = writeToolAnnotations("Export SC4PATHS Text"),
        ) { request ->
            handleTool(json) {
                exportedFileJson(adapter.exportSC4PathsText(parseExportSC4PathsTextRequest(request)))
            }
        }
        addTool(
            name = "export_sc4paths_json",
            description = "Decode one SC4PATHS entry into stable JSON and write it to disk",
            inputSchema = exportEntryByTgiInputSchema(),
            title = "Export SC4PATHS JSON",
            toolAnnotations = writeToolAnnotations("Export SC4PATHS JSON"),
        ) { request ->
            handleTool(json) {
                exportedFileJson(adapter.exportSC4PathsJson(parseExportSC4PathsJsonRequest(request)))
            }
        }
        addTool(
            name = "transform_s3d",
            description = "Rotate about the vertical Y axis, then scale, then translate the vertices of one S3D entry, and write the result as a single entry in a new DBPF package. Rotation is only valid for True3D models: pre-rendered (BAT/view-based) models bake textures per camera view and will look wrong when rotated. Never overwrites existing files; UVs, materials, topology, animation and registration points are unchanged.",
            inputSchema = transformS3dInputSchema(),
            title = "Transform S3D",
            toolAnnotations = writeToolAnnotations("Transform S3D"),
        ) { request ->
            handleTool(json) {
                transformS3dResultJson(adapter.transformS3d(parseTransformS3dRequest(request)))
            }
        }
        addTool(
            name = "build_s3d",
            description = "Build an S3D model from a mesh spec in one call: parts (box, cylinder, prism, quad, raw triangles, OBJ files), transforms, texture or plain-colour materials, keyframe animation, and optionally the five zooms or the full RKT1 zoom x rotation family, the FSH textures (from PNG files or a generated colour atlas) and a prop exemplar. Written entries are read back to check them.",
            inputSchema = buildS3dInputSchema(),
            title = "Build S3D",
            toolAnnotations = writeToolAnnotations("Build S3D"),
        ) { request ->
            handleTool(json) { writeS3dResultJson(adapter.buildS3d(parseBuildS3dRequest(request))) }
        }
        addTool(
            name = "edit_s3d",
            description = "Edit an existing S3D model with an ordered list of operations (transform with mirroring, align, UV changes, clip at planes, remove/keep meshes, remap textures, change materials, merge other models, flip winding, double-sided) and write one entry, the five zooms or the RKT1 family. Can edit all five zoom models, or all 20 entries of a BAT family, in one call.",
            inputSchema = editS3dInputSchema(),
            title = "Edit S3D",
            toolAnnotations = writeToolAnnotations("Edit S3D"),
        ) { request ->
            handleTool(json) { writeS3dResultJson(adapter.editS3d(parseEditS3dRequest(request))) }
        }
        addTool(
            name = "render_s3d_png",
            description = "Render one or more S3D models with their FSH textures to a PNG with the game camera (zoom 1-5, rotation 0-3) or a free camera. Modes: textured, shaded (untextured, lit by face direction), wireframe; optional edge overlay and night view with night-light textures. Sheets show all rotations, all zooms or both in one image. RKT1 families draw the entry the game uses for each view.",
            inputSchema = renderS3dInputSchema(),
            title = "Render S3D to PNG",
            toolAnnotations = writeToolAnnotations("Render S3D to PNG"),
        ) { request ->
            handleTool(json) { renderS3dResultJson(adapter.renderS3dPng(parseRenderS3dRequest(request))) }
        }
        addTool(
            name = "export_s3d_obj",
            description = "Export one frame of an S3D model as Wavefront OBJ with an MTL file and its textures as PNG files, for Blender and other 3D tools. build_s3d imports OBJ files back.",
            inputSchema = exportS3dObjInputSchema(),
            title = "Export S3D to OBJ",
            toolAnnotations = writeToolAnnotations("Export S3D to OBJ"),
        ) { request ->
            handleTool(json) { exportS3dObjResultJson(adapter.exportS3dObj(parseExportS3dObjRequest(request))) }
        }
        addTool(
            name = "read_s3d",
            description = "Decode a single S3D entry into stable model metadata JSON",
            inputSchema = readEntryByTgiInputSchema(),
            title = "Read S3D",
            toolAnnotations = readOnlyToolAnnotations("Read S3D"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readS3d(parseReadS3dRequest(request))
                buildJsonObject {
                    put("tgi", tgiJson(result.tgi))
                    put("vertGroupCount", result.vertGroupCount)
                    put("indxGroupCount", result.indxGroupCount)
                    put("primGroupCount", result.primGroupCount)
                    put("matsGroupCount", result.matsGroupCount)
                    put("propCount", result.propCount)
                    put("regpCount", result.regpCount)
                    put("totalVertices", result.totalVertices)
                    put("totalIndices", result.totalIndices)
                    put("totalPrimitives", result.totalPrimitives)
                    put("animFrameCount", result.animFrameCount)
                    put("animFrameRate", result.animFrameRate)
                    put("animPlayMode", result.animPlayMode)
                    put("animDisplacement", result.animDisplacement)
                    putJsonArray("vertGroups") {
                        result.vertGroups.forEach { group ->
                            add(buildJsonObject {
                                put("index", group.index)
                                put("vertexCount", group.vertexCount)
                            })
                        }
                    }
                    putJsonArray("indxGroups") {
                        result.indxGroups.forEach { group ->
                            add(buildJsonObject {
                                put("index", group.index)
                                put("indexCount", group.indexCount)
                            })
                        }
                    }
                    putJsonArray("primGroups") {
                        result.primGroups.forEach { group ->
                            add(
                                buildJsonObject {
                                    put("index", group.index)
                                    put("primitiveCount", group.primitiveCount)
                                    putJsonArray("primitives") {
                                        group.primitives.forEach { primitive ->
                                            add(
                                                buildJsonObject {
                                                    put("type", primitive.type)
                                                    put("firstIndex", primitive.firstIndex)
                                                    put("indexCount", primitive.indexCount)
                                                }
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                    putJsonArray("matsGroups") {
                        result.matsGroups.forEach { group ->
                            add(
                                buildJsonObject {
                                    put("index", group.index)
                                    putJsonArray("flags") {
                                        group.flags.forEach { add(JsonPrimitive(it)) }
                                    }
                                    put("alphaFunc", group.alphaFunc)
                                    put("depthFunc", group.depthFunc)
                                    put("sourceBlend", group.sourceBlend)
                                    put("destBlend", group.destBlend)
                                    put("alphaThreshold", group.alphaThreshold)
                                    put("materialCount", group.materialCount)
                                    putJsonArray("materials") {
                                        group.materials.forEach { material ->
                                            add(
                                                buildJsonObject {
                                                    put("id", material.id)
                                                    put("wrapU", material.wrapU)
                                                    put("wrapV", material.wrapV)
                                                    put("magFilter", material.magFilter)
                                                    put("minFilter", material.minFilter)
                                                    put("animRate", material.animRate)
                                                    put("animMode", material.animMode)
                                                    put("name", material.name?.let(::JsonPrimitive) ?: JsonNull)
                                                }
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                    putJsonArray("animGroups") {
                        result.animGroups.forEach { group ->
                            add(
                                buildJsonObject {
                                    put("index", group.index)
                                    put("name", group.name?.let(::JsonPrimitive) ?: JsonNull)
                                    put("flags", group.flags)
                                    put("frameBlockCount", group.frameBlockCount)
                                }
                            )
                        }
                    }
                    putJsonArray("props") {
                        result.props.forEach { prop ->
                            add(
                                buildJsonObject {
                                    put("meshIndex", prop.meshIndex)
                                    put("frameIndex", prop.frameIndex)
                                    put("assignmentType", prop.assignmentType)
                                    put("assignedValue", prop.assignedValue)
                                }
                            )
                        }
                    }
                    putJsonArray("regpGroups") {
                        result.regpGroups.forEach { group ->
                            add(
                                buildJsonObject {
                                    put("name", group.name)
                                    put("transformCount", group.transformCount)
                                }
                            )
                        }
                    }
                }
            }
        }
        addTool(
            name = "read_fsh",
            description = "Decode a single FSH entry into stable texture metadata JSON",
            inputSchema = readFshInputSchema(),
            title = "Read FSH",
            toolAnnotations = readOnlyToolAnnotations("Read FSH"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readFsh(parseReadFshRequest(request))
                buildJsonObject {
                    put("tgi", tgiJson(result.tgi))
                    put("dirId", result.dirId)
                    put("elementCount", result.elementCount)
                    put("imageCount", result.imageCount)
                    putJsonArray("elements") {
                        result.elements.forEach { element ->
                            add(
                                buildJsonObject {
                                    put("index", element.index)
                                    put("format", element.format)
                                    put("label", element.label?.let(::JsonPrimitive) ?: JsonNull)
                                    put("imageCount", element.imageCount)
                                    putJsonArray("images") {
                                        element.images.forEach { image ->
                                            add(
                                                buildJsonObject {
                                                    put("index", image.index)
                                                    put("width", image.width)
                                                    put("height", image.height)
                                                    put("mipLevel", image.mipLevel)
                                                }
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                    put("preview", result.preview?.let(::imageEntryJson) ?: JsonNull)
                }
            }
        }
        addTool(
            name = "read_image_entry",
            description = "Decode one image entry as PNG-ready bytes, supporting native PNG entries and selected FSH bitmaps",
            inputSchema = readImageEntryInputSchema(),
            title = "Read Image Entry",
            toolAnnotations = readOnlyToolAnnotations("Read Image Entry"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readImageEntry(parseReadImageEntryRequest(request))
                imageEntryJson(result)
            }
        }
        addTool(
            name = "export_fsh_png",
            description = "Decode one FSH bitmap and write it to a PNG file",
            inputSchema = exportFshPngInputSchema(),
            title = "Export FSH PNG",
            toolAnnotations = writeToolAnnotations("Export FSH PNG"),
        ) { request ->
            handleTool(json) {
                exportedFileJson(adapter.exportFshPng(parseExportFshPngRequest(request)))
            }
        }
        addTool(
            name = "write_exemplars",
            description = "Create a new DBPF package containing one or more exemplar/cohort entries with caller-specified properties",
            inputSchema = writeExemplarsInputSchema(),
            title = "Write Exemplars",
            toolAnnotations = writeToolAnnotations("Write Exemplars"),
        ) { request ->
            handleTool(json) {
                writeExemplarsResultJson(adapter.writeExemplars(parseWriteExemplarsRequest(request)))
            }
        }
        addTool(
            name = "patch_exemplar",
            description = "Copy an existing exemplar or cohort with some properties set, added or removed. " +
                "All other properties and the parent cohort stay the same. Use it for override packages. " +
                "Returns the changed properties with their old and new values.",
            inputSchema = patchExemplarInputSchema(),
            title = "Patch Exemplar",
            toolAnnotations = writeToolAnnotations("Patch Exemplar"),
        ) { request ->
            handleTool(json) {
                patchExemplarResultJson(adapter.patchExemplar(parsePatchExemplarRequest(request)))
            }
        }
        addTool(
            name = "write_ltext",
            description = "Create a new DBPF package containing one or more LTEXT (localizable text) entries",
            inputSchema = writeLTextInputSchema(),
            title = "Write LTEXT",
            toolAnnotations = writeToolAnnotations("Write LTEXT"),
        ) { request ->
            handleTool(json) {
                writeLTextResultJson(adapter.writeLText(parseWriteLTextRequest(request)))
            }
        }
        addTool(
            name = "write_fsh",
            description = "Create a new DBPF package containing one or more FSH texture entries encoded from PNG images",
            inputSchema = writeFshInputSchema(),
            title = "Write FSH",
            toolAnnotations = writeToolAnnotations("Write FSH"),
        ) { request ->
            handleTool(json) {
                writeFshResultJson(adapter.writeFsh(parseWriteFshRequest(request)))
            }
        }
        addTool(
            name = "write_raw_entries",
            description = "Create a new DBPF package containing one or more raw-byte entries for any TGI, no format decoding required",
            inputSchema = writeRawEntriesInputSchema(),
            title = "Write Raw Entries",
            toolAnnotations = writeToolAnnotations("Write Raw Entries"),
        ) { request ->
            handleTool(json) {
                writeRawEntriesResultJson(adapter.writeRawEntries(parseWriteRawEntriesRequest(request)))
            }
        }
        addTool(
            name = "read_rul0",
            description = "Read NAM RUL0 puzzle pieces by ID, resolved the way the game loads them (CopyFrom, Rotate, " +
                "Transpose, Translate). Each piece comes back as text in RUL0 notation: grid, CheckTypes, tiles and keys. " +
                "Use search_rul to find piece IDs.",
            inputSchema = rulInputSchema(ids = true),
            title = "Read RUL0",
            toolAnnotations = readOnlyToolAnnotations("Read RUL0"),
        ) { request ->
            handleTool(json) { encodeResult(ReadRul0Result.serializer(), adapter.readRul0(parseReadRul0Request(request))) }
        }
        addTool(
            name = "read_rul1",
            description = "Read NAM RUL1 intersection solutions as text lines with line numbers. Filter by tileId or section.",
            inputSchema = rulInputSchema(lines = true, section = true),
            title = "Read RUL1",
            toolAnnotations = readOnlyToolAnnotations("Read RUL1"),
        ) { request ->
            handleTool(json) { encodeResult(ReadRulLinesResult.serializer(), adapter.readRul1(parseReadRulLinesRequest(request))) }
        }
        addTool(
            name = "read_rul2",
            description = "Read NAM RUL2 override lines as text, with line numbers and the NAM source file of each line. " +
                "Filter by tileId; the full file has close to a million lines.",
            inputSchema = rulInputSchema(lines = true),
            title = "Read RUL2",
            toolAnnotations = readOnlyToolAnnotations("Read RUL2"),
        ) { request ->
            handleTool(json) { encodeResult(ReadRulLinesResult.serializer(), adapter.readRul2(parseReadRulLinesRequest(request))) }
        }
        addTool(
            name = "check_rul2",
            description = "Find RUL2 tile pairs that more than one line defines, also when a line is written as the " +
                "180-degree turn of another. Lists pairs with different results first; also counts malformed lines.",
            inputSchema = rulInputSchema(check = true),
            title = "Check RUL2",
            toolAnnotations = readOnlyToolAnnotations("Check RUL2"),
        ) { request ->
            handleTool(json) { encodeResult(CheckRul2Result.serializer(), adapter.checkRul2(parseCheckRul2Request(request))) }
        }
        addTool(
            name = "search_rul",
            description = "Find a tile, piece or model ID in NAM RUL0, RUL1 and RUL2: in one package or RUL text file " +
                "(path), or in every RUL entry of an indexed Plugins folder (rootPath). Returns matching lines as text.",
            inputSchema = searchRulInputSchema(),
            title = "Search RUL",
            toolAnnotations = readOnlyToolAnnotations("Search RUL"),
        ) { request ->
            handleTool(json) { encodeResult(SearchRulResult.serializer(), adapter.searchRul(parseSearchRulRequest(request))) }
        }
        addTool(
            name = "export_package_to_folder",
            description = "Write every entry of a DBPF package to a folder in the Reader layout, for git: " +
                "<Folder>/<Name> (0xGGGGGGGG-0xIIIIIIII).<ext> plus a <file>.TGI file with three hex lines. " +
                "Exemplars and cohorts become text exemplars, LTEXT becomes UTF-8 text, text entries (Lua, SC4PATHS, " +
                "RUL, INI, ...) keep their bytes with a text extension, and binary entries stay raw. " +
                "build_package_from_folder makes the package again.",
            inputSchema = exportPackageToFolderInputSchema(),
            title = "Export Package To Folder",
            toolAnnotations = writeToolAnnotations("Export Package To Folder"),
        ) { request ->
            handleTool(json) {
                exportPackageToFolderResultJson(adapter.exportPackageToFolder(parseExportPackageToFolderRequest(request)))
            }
        }
        addTool(
            name = "build_package_from_folder",
            description = "Build a DBPF package from a folder in the Reader layout (as export_package_to_folder writes " +
                "it, or the CAM repo). Every <file>.TGI gives one entry. Text exemplars (EQZT/CQZT) become binary " +
                "exemplars, LTEXT .txt files become LTEXT entries, other files are copied unchanged. " +
                "Entries are sorted by TGI, so the same folder gives the same bytes.",
            inputSchema = buildPackageFromFolderInputSchema(),
            title = "Build Package From Folder",
            toolAnnotations = writeToolAnnotations("Build Package From Folder"),
        ) { request ->
            handleTool(json) {
                buildPackageFromFolderResultJson(adapter.buildPackageFromFolder(parseBuildPackageFromFolderRequest(request)))
            }
        }
        addTool(
            name = "read_ini",
            description = "Read a Network INI resource from a DBPF package by TGI as exact text",
            inputSchema = readIniInputSchema(),
            title = "Read INI",
            toolAnnotations = readOnlyToolAnnotations("Read INI"),
        ) { request ->
            handleTool(json) {
                readIniResultJson(adapter.readIni(parseReadIniRequest(request)))
            }
        }
        addTool(
            name = "write_ini",
            description = "Install exact Network INI text as an entry in a DBPF package",
            inputSchema = writeIniInputSchema(),
            title = "Write INI",
            toolAnnotations = writeToolAnnotations("Write INI"),
        ) { request ->
            handleTool(json) {
                writeIniResultJson(adapter.writeIni(parseWriteIniRequest(request)))
            }
        }
        addTool(
            name = "describe_property",
            description = "Describe one SC4 property from the bundled property registry",
            inputSchema = describePropertyInputSchema(),
            title = "Describe Property",
            toolAnnotations = readOnlyToolAnnotations("Describe Property"),
        ) { request ->
            handleTool(json) {
                val result = adapter.describeProperty(parseDescribePropertyRequest(request))
                buildJsonObject {
                    put("id", formatHex32(result.id))
                    put("name", result.name)
                    put("type", result.type?.let(::JsonPrimitive) ?: JsonNull)
                    put("description", result.description?.let(::JsonPrimitive) ?: JsonNull)
                    put("group", result.group?.let(::JsonPrimitive) ?: JsonNull)
                }
            }
        }
        addTool(
            name = "decode_property_value",
            description = "Decode one property value list using the bundled SC4 property registry",
            inputSchema = decodePropertyValueInputSchema(),
            title = "Decode Property Value",
            toolAnnotations = readOnlyToolAnnotations("Decode Property Value"),
        ) { request ->
            handleTool(json) {
                val result = adapter.decodePropertyValue(parseDecodePropertyValueRequest(request))
                buildJsonObject {
                    putJsonObject("property") {
                        put("id", formatHex32(result.property.id))
                        put("name", result.property.name)
                        put("type", result.property.type?.let(::JsonPrimitive) ?: JsonNull)
                        put("description", result.property.description?.let(::JsonPrimitive) ?: JsonNull)
                        put("group", result.property.group?.let(::JsonPrimitive) ?: JsonNull)
                    }
                    put("semanticType", result.semanticType?.let(::JsonPrimitive) ?: JsonNull)
                    put("interpretation", result.interpretation ?: JsonNull)
                    putJsonArray("values") {
                        result.values.forEach { value ->
                            add(
                                buildJsonObject {
                                    put("index", value.index)
                                    put("raw", value.raw)
                                    put("normalized", value.normalized)
                                    put("decimal", value.decimal?.let(::JsonPrimitive) ?: JsonNull)
                                    put("hex", value.hex?.let(::JsonPrimitive) ?: JsonNull)
                                    put("text", value.text?.let(::JsonPrimitive) ?: JsonNull)
                                    put("boolean", value.boolean?.let(::JsonPrimitive) ?: JsonNull)
                                    put("label", value.label?.let(::JsonPrimitive) ?: JsonNull)
                                }
                            )
                        }
                    }
                }
            }
        }
        addTool(
            name = "decode_qfs",
            description = "Decode a raw QFS/EA RefPack payload from base64, with optional DBPF compressed-size prefix detection",
            inputSchema = decodeQfsInputSchema(),
            title = "Decode QFS Payload",
            toolAnnotations = readOnlyToolAnnotations("Decode QFS Payload"),
        ) { request ->
            handleTool(json) {
                val result = adapter.decodeQfs(parseDecodeQfsRequest(request))
                buildJsonObject {
                    put("compressedSize", result.compressedSize)
                    put("decodedSize", result.decodedSize)
                    put("declaredDecodedSize", result.declaredDecodedSize)
                    put("hasDbpfSizePrefix", result.hasDbpfSizePrefix)
                    put("extendedHeader", result.extendedHeader)
                    put("payloadBase64", result.payloadBase64)
                    put("payloadHexPreview", result.payloadHexPreview)
                    put("utf8Preview", result.utf8Preview?.let(::JsonPrimitive) ?: JsonNull)
                }
            }
        }
        addTool(
            name = "read_keycfg",
            description = "Heuristically decode a KEYCFG/TAB-like DBPF entry into text fragments and candidate shortcut records",
            inputSchema = readKeyCfgInputSchema(),
            title = "Read KEYCFG",
            toolAnnotations = readOnlyToolAnnotations("Read KEYCFG"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readKeyCfg(parseReadKeyCfgRequest(request))
                buildJsonObject {
                    put("tgi", tgiJson(result.tgi))
                    put("compressed", result.compressed)
                    put("size", result.size)
                    put("formatHint", result.formatHint)
                    putJsonArray("textFragments") {
                        result.textFragments.forEach { fragment ->
                            add(
                                buildJsonObject {
                                    put("offset", fragment.offset)
                                    put("text", fragment.text)
                                }
                            )
                        }
                    }
                    putJsonArray("records") {
                        result.records.forEach { record ->
                            add(
                                buildJsonObject {
                                    put("offset", record.offset)
                                    put("keyCombination", record.keyCombination?.let(::JsonPrimitive) ?: JsonNull)
                                    putJsonArray("messageIds") {
                                        record.messageIds.forEach { add(JsonPrimitive(it)) }
                                    }
                                    put("description", record.description?.let(::JsonPrimitive) ?: JsonNull)
                                    putJsonArray("rawSegments") {
                                        record.rawSegments.forEach { add(JsonPrimitive(it)) }
                                    }
                                }
                            )
                        }
                    }
                    putJsonArray("notes") {
                        result.notes.forEach { add(JsonPrimitive(it)) }
                    }
                }
            }
        }
        addTool(
            name = "read_tab_binary",
            description = "Probe a compiled binary TAB resource as little-endian 32-bit words",
            inputSchema = readTabBinaryInputSchema(),
            title = "Read TAB Binary",
            toolAnnotations = readOnlyToolAnnotations("Read TAB Binary"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readTabBinary(parseReadTabBinaryRequest(request))
                buildJsonObject {
                    put("tgi", tgiJson(result.tgi))
                    put("compressed", result.compressed)
                    put("size", result.size)
                    put("formatHint", result.formatHint)
                    putJsonArray("headerWords") {
                        result.headerWords.forEach { add(JsonPrimitive(it)) }
                    }
                    putJsonArray("words") {
                        result.words.forEach { add(JsonPrimitive(it)) }
                    }
                    putJsonArray("chunks") {
                        result.chunks.forEach { chunk ->
                            add(
                                buildJsonObject {
                                    put("offset", chunk.offset)
                                    putJsonArray("words") {
                                        chunk.words.forEach { add(JsonPrimitive(it)) }
                                    }
                                }
                            )
                        }
                    }
                    putJsonArray("notes") {
                        result.notes.forEach { add(JsonPrimitive(it)) }
                    }
                }
            }
        }
        addTool(
            name = "read_raw_entry",
            description = "Read one DBPF entry as raw bytes with stable metadata and previews",
            inputSchema = readRawEntryInputSchema(),
            title = "Read Raw Entry",
            toolAnnotations = readOnlyToolAnnotations("Read Raw Entry"),
        ) { request ->
            handleTool(json) {
                val result = adapter.readRawEntry(parseReadRawEntryRequest(request))
                buildJsonObject {
                    put("tgi", tgiJson(result.tgi))
                    put("kind", result.kind.name)
                    put("compressed", result.compressed)
                    put("size", result.size)
                    put("payloadBase64", result.payloadBase64)
                    put("payloadHexPreview", result.payloadHexPreview)
                    put("utf8Preview", result.utf8Preview?.let(::JsonPrimitive) ?: JsonNull)
                }
            }
        }
    }

    server.onClose { closed.complete(Unit) }
    val transport = StdioServerTransport(
        System.`in`.asSource().buffered(),
        System.out.asSink().buffered(),
    )
    server.createSession(transport)
    closed.await()
}

private suspend fun handleTool(
    json: Json,
    action: () -> JsonObject,
): CallToolResult = try {
    val payload = action()
    CallToolResult(
        content = listOf(TextContent(json.encodeToString(JsonObject.serializer(), payload))),
        structuredContent = payload,
        isError = false,
    )
} catch (exception: DbpfException) {
    errorResult(json, exception.message ?: exception::class.simpleName.orEmpty())
} catch (exception: Exception) {
    errorResult(json, exception.message ?: "Unexpected error")
}

private fun errorResult(json: Json, message: String): CallToolResult {
    val payload = buildJsonObject { put("error", message) }
    return CallToolResult(
        content = listOf(TextContent(json.encodeToString(JsonObject.serializer(), payload))),
        structuredContent = payload,
        isError = true,
    )
}

private fun parseListEntriesRequest(request: CallToolRequest): ListEntriesRequest {
    val args = request.arguments
    return ListEntriesRequest(
        path = args.requiredString("path"),
        limit = args.optionalIntInRange("limit", min = 0, max = MAX_LIST_LIMIT, default = DEFAULT_LIST_LIMIT),
        offset = args.optionalIntInRange("offset", min = 0, max = Int.MAX_VALUE),
        typeFilter = args.optionalString("typeFilterHex")?.let { parseHexId(it, "typeFilterHex") },
        groupFilter = args.optionalString("groupFilterHex")?.let { parseHexId(it, "groupFilterHex") },
        kindFilter = args.optionalString("kindFilter")?.let(::parseKnownEntryKind),
        labelContains = args.optionalString("labelContains"),
    )
}

private fun parseSummarizePackageRequest(request: CallToolRequest): SummarizePackageRequest =
    SummarizePackageRequest(path = request.arguments.requiredString("path"))

private fun parseInspectPackageRequest(request: CallToolRequest): InspectPackageRequest =
    InspectPackageRequest(
        path = request.arguments.requiredString("path"),
        maxNotableEntries = request.arguments.optionalIntInRange("maxNotableEntries", min = 1, max = 200),
        maxObjectHints = request.arguments.optionalIntInRange("maxObjectHints", min = 1, max = 200),
    )

private fun parseIndexPluginsRequest(request: CallToolRequest): IndexPluginsRequest =
    IndexPluginsRequest(
        rootPath = request.arguments.requiredString("rootPath"),
        forceRefresh = request.arguments.optionalBoolean("forceRefresh") ?: false,
        maxFiles = request.arguments.optionalIntInRange("maxFiles", min = 1, max = Int.MAX_VALUE),
    )

private fun parseIndexStatusRequest(request: CallToolRequest): IndexStatusRequest =
    IndexStatusRequest(rootPath = request.arguments.requiredString("rootPath"))

private fun parseSearchIndexRequest(request: CallToolRequest): SearchIndexRequest {
    val args = request.arguments
    return SearchIndexRequest(
        rootPath = args.requiredString("rootPath"),
        query = args.optionalString("query"),
        kindFilter = args.optionalString("kindFilter")?.let(::parseKnownEntryKind),
        objectClass = args.optionalString("objectClass"),
        propertyId = args.optionalString("propertyIdHex")?.let { parseHexId(it, "propertyIdHex") },
        limit = args.optionalIntInRange("limit", min = 1, max = 500),
        offset = args.optionalIntInRange("offset", min = 0, max = Int.MAX_VALUE),
    )
}

private fun parseExplainEntryRequest(request: CallToolRequest): ExplainEntryRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ExplainEntryRequest(path = path, tgi = tgi)
}

private fun parseReadExemplarRequest(request: CallToolRequest): ReadExemplarRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadExemplarRequest(
        path = path,
        tgi = tgi,
        resolveParent = request.arguments.optionalBoolean("resolveParent") ?: false,
        rootPath = request.arguments.optionalString("rootPath"),
    )
}

private fun parseReadCohortRequest(request: CallToolRequest): ReadCohortRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadCohortRequest(
        path = path,
        tgi = tgi,
        resolveParent = request.arguments.optionalBoolean("resolveParent") ?: false,
        rootPath = request.arguments.optionalString("rootPath"),
    )
}

private fun parseReadExemplarTextRequest(request: CallToolRequest): ReadExemplarTextRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadExemplarTextRequest(path = path, tgi = tgi)
}

private fun parseReadCohortTextRequest(request: CallToolRequest): ReadCohortTextRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadCohortTextRequest(path = path, tgi = tgi)
}

private fun parseExportExemplarTextRequest(request: CallToolRequest): ExportExemplarTextRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ExportExemplarTextRequest(
        path = path,
        tgi = tgi,
        outputPath = request.arguments.requiredString("outputPath"),
    )
}

private fun parseExportCohortTextRequest(request: CallToolRequest): ExportCohortTextRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ExportCohortTextRequest(
        path = path,
        tgi = tgi,
        outputPath = request.arguments.requiredString("outputPath"),
    )
}

private fun parseReadLTextRequest(request: CallToolRequest): ReadLTextRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadLTextRequest(path = path, tgi = tgi)
}

private fun parseReadLuaRequest(request: CallToolRequest): ReadLuaRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadLuaRequest(path = path, tgi = tgi)
}

private fun parseExportLuaTextRequest(request: CallToolRequest): ExportLuaTextRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ExportLuaTextRequest(
        path = path,
        tgi = tgi,
        outputPath = request.arguments.requiredString("outputPath"),
    )
}

private fun parseWriteLuaEntryRequest(request: CallToolRequest): WriteLuaEntryRequest {
    val args = request.arguments
    return WriteLuaEntryRequest(
        outputPath = args.requiredString("outputPath"),
        tgi = parseTgi(args.requiredString("tgi")),
        text = args.requiredString("text"),
        compressed = args.optionalBoolean("compressed") ?: true,
        overwrite = args.optionalBoolean("overwrite") ?: false,
        merge = args.optionalBoolean("merge") ?: false,
    )
}

private fun parseReadSC4PathsRequest(request: CallToolRequest): ReadSC4PathsRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadSC4PathsRequest(path = path, tgi = tgi)
}

private fun parseExportSC4PathsTextRequest(request: CallToolRequest): ExportSC4PathsTextRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ExportSC4PathsTextRequest(
        path = path,
        tgi = tgi,
        outputPath = request.arguments.requiredString("outputPath"),
    )
}

private fun parseExportSC4PathsJsonRequest(request: CallToolRequest): ExportSC4PathsJsonRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ExportSC4PathsJsonRequest(
        path = path,
        tgi = tgi,
        outputPath = request.arguments.requiredString("outputPath"),
    )
}

private fun parseTransformS3dRequest(request: CallToolRequest): TransformS3dRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    val args = request.arguments
    return TransformS3dRequest(
        path = path,
        tgi = tgi,
        outputPath = args.requiredString("outputPath"),
        outputTgi = args.optionalString("outputTgi")?.let(::parseTgi),
        scale = args.optionalVector("scale", default = 1f),
        translation = args.optionalVector("translation", default = 0f),
        rotationDegrees = args["rotationDegrees"]?.let {
            it.jsonPrimitive.floatOrNull ?: throw InputError("rotationDegrees must be a number")
        } ?: 0f,
        pivot = parseS3dPivot(args["pivot"]),
        compressed = args.optionalBoolean("compressed") ?: true,
    )
}

private fun parseS3dPivot(element: JsonElement?): S3dPivot = when {
    element == null || element is JsonNull -> S3dPivot.Origin
    element is JsonPrimitive -> when (element.contentOrNull) {
        "origin" -> S3dPivot.Origin
        "center" -> S3dPivot.Center
        else -> throw InputError("pivot must be \"origin\", \"center\" or an {x, z} object")
    }
    element is JsonObject -> {
        fun component(axis: String): Float =
            element[axis]?.jsonPrimitive?.floatOrNull ?: throw InputError("pivot.$axis must be a number")
        S3dPivot.Point(component("x"), component("z"))
    }
    else -> throw InputError("pivot must be \"origin\", \"center\" or an {x, z} object")
}

private fun JsonObject.optionalVector(name: String, default: Float): S3dVector {
    val obj = this[name]?.jsonObject ?: return S3dVector(default, default, default)
    fun component(axis: String): Float {
        val element = obj[axis] ?: return default
        return element.jsonPrimitive.floatOrNull ?: throw InputError("$name.$axis must be a number")
    }
    return S3dVector(component("x"), component("y"), component("z"))
}

private fun s3dVectorJson(vector: S3dVector): JsonObject = buildJsonObject {
    put("x", vector.x)
    put("y", vector.y)
    put("z", vector.z)
}

private fun s3dBoundsJson(bounds: S3dBounds): JsonObject = buildJsonObject {
    put("min", s3dVectorJson(bounds.min))
    put("max", s3dVectorJson(bounds.max))
}

private fun transformS3dResultJson(result: TransformS3dResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    put("tgi", tgiJson(result.tgi))
    put("vertexCount", result.vertexCount)
    put("before", s3dBoundsJson(result.before))
    put("after", s3dBoundsJson(result.after))
    put("pivot", buildJsonObject { put("x", result.pivot.x); put("z", result.pivot.z) })
    put("bytesWritten", result.bytesWritten)
    putJsonArray("warnings") { result.warnings.forEach { add(JsonPrimitive(it)) } }
}

private fun transformS3dInputSchema(): Tool.Input {
    val base = readEntryByTgiInputSchema()
    fun vectorSchema(description: String) = buildJsonObject {
        put("type", "object")
        put("description", description)
        putJsonObject("properties") {
            listOf("x", "y", "z").forEach { axis -> putJsonObject(axis) { put("type", "number") } }
        }
    }
    return Tool.Input(
        properties = buildJsonObject {
            base.properties.forEach { (key, value) -> put(key, value) }
            putJsonObject("outputPath") {
                put("type", "string")
                put("description", "Path for the new DBPF package. Must not already exist.")
            }
            putJsonObject("outputTgi") {
                put("type", "string")
                put("description", "Optional S3D TGI for the written entry as hexadecimal type-group-instance. Defaults to the source TGI.")
            }
            putJsonObject("rotationDegrees") {
                put("type", "number")
                put("description", "Rotation about the vertical +Y axis in degrees (right-hand rule), applied first. Only valid for True3D models; pre-rendered view-based models will look wrong. Defaults to 0.")
            }
            putJsonObject("pivot") {
                put("description", "Rotation pivot in source model coordinates: \"origin\" (default, the game's placement anchor), \"center\" (XZ centre of the source bounding box), or an {x, z} object.")
                putJsonArray("oneOf") {
                    add(buildJsonObject {
                        put("type", "string")
                        putJsonArray("enum") { add(JsonPrimitive("origin")); add(JsonPrimitive("center")) }
                    })
                    add(buildJsonObject {
                        put("type", "object")
                        putJsonObject("properties") {
                            putJsonObject("x") { put("type", "number") }
                            putJsonObject("z") { put("type", "number") }
                        }
                        putJsonArray("required") { add(JsonPrimitive("x")); add(JsonPrimitive("z")) }
                    })
                }
            }
            put("scale", vectorSchema("Per-axis scale factors applied about the model origin after rotation, each finite and > 0. Omitted axes default to 1."))
            put("translation", vectorSchema("Per-axis offset applied after scaling, in model units. Omitted axes default to 0."))
            putJsonObject("compressed") {
                put("type", "boolean")
                put("description", "QFS-compress the written entry. Defaults to true.")
            }
        },
        required = listOf("path", "outputPath"),
    )
}

private fun parseReadS3dRequest(request: CallToolRequest): ReadS3dRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadS3dRequest(path = path, tgi = tgi)
}

private fun parseReadFshRequest(request: CallToolRequest): ReadFshRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadFshRequest(
        path = path,
        tgi = tgi,
        previewElementIndex = request.arguments.optionalIntInRange("previewElementIndex", min = 0, max = Int.MAX_VALUE),
        previewImageIndex = request.arguments.optionalIntInRange("previewImageIndex", min = 0, max = Int.MAX_VALUE),
    )
}

private fun parseReadImageEntryRequest(request: CallToolRequest): ReadImageEntryRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadImageEntryRequest(
        path = path,
        tgi = tgi,
        elementIndex = request.arguments.optionalIntInRange("elementIndex", min = 0, max = Int.MAX_VALUE),
        imageIndex = request.arguments.optionalIntInRange("imageIndex", min = 0, max = Int.MAX_VALUE),
    )
}

private fun parseExportFshPngRequest(request: CallToolRequest): ExportFshPngRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ExportFshPngRequest(
        path = path,
        tgi = tgi,
        outputPath = request.arguments.requiredString("outputPath"),
        elementIndex = request.arguments.optionalIntInRange("elementIndex", min = 0, max = Int.MAX_VALUE),
        imageIndex = request.arguments.optionalIntInRange("imageIndex", min = 0, max = Int.MAX_VALUE),
    )
}

private fun parseDescribePropertyRequest(request: CallToolRequest) =
    com.github.caspervg.dbpfmcp.core.DescribePropertyRequest(
        id = parseHexId(request.arguments.requiredString("id"), "id"),
    )

private fun parseDecodePropertyValueRequest(request: CallToolRequest): DecodePropertyValueRequest {
    val args = request.arguments
    return DecodePropertyValueRequest(
        id = parseHexId(args.requiredString("id"), "id"),
        values = args.requiredArray("values"),
    )
}

private fun parseDecodeQfsRequest(request: CallToolRequest): DecodeQfsRequest =
    DecodeQfsRequest(
        payloadBase64 = request.arguments.requiredString("payloadBase64"),
        maxBytes = request.arguments.optionalIntInRange(
            "maxBytes",
            min = 1,
            max = MAX_ENTRY_PREVIEW_BYTES,
            default = DEFAULT_RAW_MAX_BYTES,
        ),
        hasDbpfSizePrefix = request.arguments.optionalBoolean("hasDbpfSizePrefix"),
    )

private fun parseReadRawEntryRequest(request: CallToolRequest): ReadRawEntryRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadRawEntryRequest(
        path = path,
        tgi = tgi,
        maxBytes = request.arguments.optionalIntInRange(
            "maxBytes",
            min = 1,
            max = MAX_ENTRY_PREVIEW_BYTES,
            default = DEFAULT_RAW_MAX_BYTES,
        ),
    )
}

private fun parseReadKeyCfgRequest(request: CallToolRequest): ReadKeyCfgRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadKeyCfgRequest(
        path = path,
        tgi = tgi,
        maxBytes = request.arguments.optionalIntInRange(
            "maxBytes",
            min = 1,
            max = MAX_ENTRY_PREVIEW_BYTES,
            default = DEFAULT_KEYCFG_MAX_BYTES,
        ),
    )
}

private fun parseReadTabBinaryRequest(request: CallToolRequest): ReadTabBinaryRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadTabBinaryRequest(
        path = path,
        tgi = tgi,
        maxBytes = request.arguments.optionalIntInRange(
            "maxBytes",
            min = 1,
            max = MAX_ENTRY_PREVIEW_BYTES,
            default = DEFAULT_TAB_MAX_BYTES,
        ),
        maxWords = request.arguments.optionalIntInRange(
            "maxWords",
            min = 1,
            max = MAX_TAB_WORDS,
            default = DEFAULT_TAB_MAX_WORDS,
        ),
    )
}

private fun parseWriteExemplarsRequest(request: CallToolRequest): WriteExemplarsRequest {
    val args = request.arguments
    val entries = args.requiredArray("entries").map { element -> parseExemplarWriteEntry(element.jsonObject) }
    return WriteExemplarsRequest(
        outputPath = args.requiredString("outputPath"),
        entries = entries,
        compressed = args.optionalBoolean("compressed") ?: true,
        overwrite = args.optionalBoolean("overwrite") ?: false,
        merge = args.optionalBoolean("merge") ?: false,
        validateAgainstRegistry = args.optionalBoolean("validateAgainstRegistry") ?: true,
    )
}

private fun parsePatchExemplarRequest(request: CallToolRequest): PatchExemplarRequest {
    val args = request.arguments
    return PatchExemplarRequest(
        sourcePath = args.requiredString("sourcePath"),
        tgi = parseTgi(args.requiredString("tgi")),
        outputPath = args.requiredString("outputPath"),
        outputTgi = args.optionalString("outputTgi")?.let(::parseTgi),
        set = args["set"]?.jsonArray?.map { parseExemplarPropertyInput(it.jsonObject) } ?: emptyList(),
        remove = args["remove"]?.jsonArray?.map { parseHexId(it.jsonPrimitive.content, "remove") } ?: emptyList(),
        compressed = args.optionalBoolean("compressed") ?: true,
        overwrite = args.optionalBoolean("overwrite") ?: false,
        merge = args.optionalBoolean("merge") ?: false,
        validateAgainstRegistry = args.optionalBoolean("validateAgainstRegistry") ?: true,
    )
}

private fun parseExemplarWriteEntry(obj: JsonObject): ExemplarWriteEntry =
    ExemplarWriteEntry(
        tgi = parseTgi(obj.requiredString("tgi")),
        isCohort = obj.optionalBoolean("isCohort") ?: false,
        parentCohort = obj.optionalString("parentCohortTgi")?.let(::parseTgi),
        properties = obj.requiredArray("properties").map { element -> parseExemplarPropertyInput(element.jsonObject) },
    )

private fun parseExemplarPropertyInput(obj: JsonObject): ExemplarPropertyInput =
    ExemplarPropertyInput(
        id = parseHexId(obj.requiredString("id"), "id"),
        type = obj.optionalString("type"),
        values = obj.requiredArray("values"),
    )

private fun parseWriteLTextRequest(request: CallToolRequest): WriteLTextRequest {
    val args = request.arguments
    val entries = args.requiredArray("entries").map { element -> parseLTextWriteEntry(element.jsonObject) }
    return WriteLTextRequest(
        outputPath = args.requiredString("outputPath"),
        entries = entries,
        compressed = args.optionalBoolean("compressed") ?: true,
        overwrite = args.optionalBoolean("overwrite") ?: false,
        merge = args.optionalBoolean("merge") ?: false,
    )
}

private fun parseLTextWriteEntry(obj: JsonObject): LTextWriteEntry =
    LTextWriteEntry(
        tgi = parseTgi(obj.requiredString("tgi")),
        text = obj.requiredString("text"),
    )

private fun parseWriteFshRequest(request: CallToolRequest): WriteFshRequest {
    val args = request.arguments
    val entries = args.requiredArray("entries").map { element -> parseFshWriteEntry(element.jsonObject) }
    return WriteFshRequest(
        outputPath = args.requiredString("outputPath"),
        entries = entries,
        compressed = args.optionalBoolean("compressed") ?: true,
        overwrite = args.optionalBoolean("overwrite") ?: false,
        merge = args.optionalBoolean("merge") ?: false,
    )
}

private fun parseFshWriteEntry(obj: JsonObject): FshWriteEntry =
    FshWriteEntry(
        tgi = parseTgi(obj.requiredString("tgi")),
        dirId = obj.optionalString("dirId") ?: "G264",
        elements = obj.requiredArray("elements").map { element -> parseFshElementInput(element.jsonObject) },
    )

private fun parseFshElementInput(obj: JsonObject): FshElementInput =
    FshElementInput(
        format = obj.requiredString("format"),
        label = obj.optionalString("label"),
        imagesPngBase64 = obj.requiredArray("imagesPngBase64").map { it.jsonPrimitive.content },
    )

private fun parseWriteRawEntriesRequest(request: CallToolRequest): WriteRawEntriesRequest {
    val args = request.arguments
    val entries = args.requiredArray("entries").map { element -> parseRawWriteEntry(element.jsonObject) }
    return WriteRawEntriesRequest(
        outputPath = args.requiredString("outputPath"),
        entries = entries,
        compressed = args.optionalBoolean("compressed") ?: true,
        overwrite = args.optionalBoolean("overwrite") ?: false,
        merge = args.optionalBoolean("merge") ?: false,
    )
}

private fun parseRawWriteEntry(obj: JsonObject): RawWriteEntry =
    RawWriteEntry(
        tgi = parseTgi(obj.requiredString("tgi")),
        payloadBase64 = obj.requiredString("payloadBase64"),
    )

private val rulJson = Json { encodeDefaults = false }

private fun <T> encodeResult(serializer: kotlinx.serialization.KSerializer<T>, value: T): JsonObject =
    rulJson.encodeToJsonElement(serializer, value).jsonObject

private fun JsonObject.optionalTgiArg(): Tgi? = optionalString("tgi")?.let(::parseTgi)

private fun JsonObject.optionalHexId(name: String): Long? = optionalString(name)?.let { parseHexId(it, name) }

private fun parseReadRul0Request(request: CallToolRequest): ReadRul0Request {
    val args = request.arguments
    return ReadRul0Request(
        path = args.requiredString("path"),
        tgi = args.optionalTgiArg(),
        ids = args.requiredArray("ids").map { parseHexId(it.jsonPrimitive.content, "ids") },
    )
}

private fun parseReadRulLinesRequest(request: CallToolRequest): ReadRulLinesRequest {
    val args = request.arguments
    return ReadRulLinesRequest(
        path = args.requiredString("path"),
        tgi = args.optionalTgiArg(),
        tileId = args.optionalHexId("tileId"),
        section = args.optionalString("section"),
        offset = args.optionalInt("offset") ?: 0,
        limit = args.optionalInt("limit") ?: 50,
    )
}

private fun parseCheckRul2Request(request: CallToolRequest): CheckRul2Request {
    val args = request.arguments
    return CheckRul2Request(
        path = args.requiredString("path"),
        tgi = args.optionalTgiArg(),
        includeSameResult = args.optionalBoolean("includeSameResult") ?: false,
        offset = args.optionalInt("offset") ?: 0,
        limit = args.optionalInt("limit") ?: 20,
    )
}

private fun parseSearchRulRequest(request: CallToolRequest): SearchRulRequest {
    val args = request.arguments
    return SearchRulRequest(
        id = args.optionalHexId("id") ?: throw InputError("Missing required argument: id"),
        path = args.optionalString("path"),
        rootPath = args.optionalString("rootPath"),
        limitPerSource = args.optionalInt("limitPerSource") ?: 20,
    )
}

private fun rulInputSchema(ids: Boolean = false, lines: Boolean = false, section: Boolean = false, check: Boolean = false) =
    Tool.Input(
        properties = buildJsonObject {
            putJsonObject("path") {
                put("type", "string")
                put("description", "A DBPF package (for example the NAM controller) or a loose RUL text file.")
            }
            putJsonObject("tgi") {
                put("type", "string")
                put("description", "Entry TGI in a package. Default: the standard entry, 0A5BCF4B-AA5BCF57-1000000X.")
            }
            if (ids) {
                putJsonObject("ids") {
                    put("type", "array")
                    put("description", "1 to 20 piece IDs as hexadecimal, for example 0x00004A00.")
                    putJsonObject("items") { put("type", "string") }
                }
            }
            if (lines) {
                putJsonObject("tileId") {
                    put("type", "string")
                    put("description", "Only lines that use this tile ID (hexadecimal).")
                }
            }
            if (section) {
                putJsonObject("section") {
                    put("type", "string")
                    put("description", "Only sections whose name contains this text, for example RoadRail.")
                }
            }
            if (check) {
                putJsonObject("includeSameResult") {
                    put("type", "boolean")
                    put("description", "Also list pairs whose lines give the same result. Default: false.")
                }
            }
            if (lines || check) {
                putJsonObject("offset") {
                    put("type", "integer")
                    put("description", "Skip this many matches. Default: 0.")
                }
                putJsonObject("limit") {
                    put("type", "integer")
                    put("description", if (check) "Groups to return, 1-200. Default: 20." else "Lines to return, 1-1000. Default: 50.")
                }
            }
        },
        required = listOf("path") + if (ids) listOf("ids") else emptyList(),
    )

private fun searchRulInputSchema() = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("id") {
            put("type", "string")
            put("description", "Tile, piece, model or query ID as hexadecimal, for example 0x5F500200.")
        }
        putJsonObject("path") {
            put("type", "string")
            put("description", "One DBPF package or RUL text file. Give this or rootPath.")
        }
        putJsonObject("rootPath") {
            put("type", "string")
            put("description", "An indexed Plugins folder (see index_plugins). Every RUL0, RUL1 and RUL2 entry in it is searched.")
        }
        putJsonObject("limitPerSource") {
            put("type", "integer")
            put("description", "Matches to return per entry, 1-200. Default: 20.")
        }
    },
    required = listOf("id"),
)

private fun parseReadIniRequest(request: CallToolRequest): ReadIniRequest {
    val (path, tgi) = parseReadEntryRequest(request)
    return ReadIniRequest(path = path, tgi = tgi)
}

private fun parseWriteIniRequest(request: CallToolRequest): WriteIniRequest {
    val args = request.arguments
    return WriteIniRequest(
        outputPath = args.requiredString("outputPath"),
        tgi = parseTgi(args.requiredString("tgi")),
        text = args.requiredString("text"),
        compressed = args.optionalBoolean("compressed") ?: true,
        overwrite = args.optionalBoolean("overwrite") ?: false,
        merge = args.optionalBoolean("merge") ?: false,
    )
}

private fun parseReadEntryRequest(request: CallToolRequest): Pair<String, Tgi> {
    val args = request.arguments
    val tgi = parseTgiArguments(args)
    return args.requiredString("path") to tgi
}

private fun parseResolveTgiRequest(request: CallToolRequest): ResolveTgiRequest {
    val args = request.arguments
    return ResolveTgiRequest(rootPath = args.requiredString("rootPath"), tgi = parseTgiArguments(args))
}

private fun parseTgiArguments(args: JsonObject): Tgi {
    val tgiText = args.optionalString("tgi")
    val type = args.optionalString("type")
    val group = args.optionalString("group")
    val instance = args.optionalString("instance")
    return if (tgiText != null) {
        parseTgi(tgiText)
    } else {
        val missing = listOf(
            "type" to type,
            "group" to group,
            "instance" to instance,
        ).filter { it.second == null }.map { it.first }
        if (missing.isNotEmpty()) {
            throw InputError("Missing TGI arguments: provide either tgi or all of type, group, and instance; missing ${missing.joinToString(", ")}")
        }
        Tgi(
            type = parseHexId(type!!, "type"),
            group = parseHexId(group!!, "group"),
            instance = parseHexId(instance!!, "instance"),
        )
    }
}

private fun JsonObject.requiredString(name: String): String =
    optionalString(name) ?: throw InputError("Missing required argument: $name")

private fun JsonObject.optionalString(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull

private fun JsonObject.requiredArray(name: String): List<JsonElement> =
    this[name]?.jsonArray?.toList() ?: throw InputError("Missing required argument: $name")

private fun JsonObject.optionalInt(name: String): Int? {
    val element = this[name] ?: return null
    return element.jsonPrimitive.intOrNull ?: throw InputError("$name must be an integer")
}

private fun JsonObject.optionalIntInRange(
    name: String,
    min: Int,
    max: Int,
    default: Int? = null,
): Int? {
    val value = optionalInt(name) ?: return default
    if (value < min || value > max) {
        throw InputError("$name must be between $min and $max")
    }
    return value
}

private fun JsonObject.optionalBoolean(name: String): Boolean? = this[name]?.jsonPrimitive?.booleanOrNull

private fun tgiJson(tgi: Tgi): JsonObject = buildJsonObject {
    put("type", formatHex32(tgi.type))
    put("group", formatHex32(tgi.group))
    put("instance", formatHex32(tgi.instance))
}

private fun tgiCopyJson(copy: TgiCopy): JsonObject = buildJsonObject {
    put("packagePath", copy.packagePath)
    put("relativePath", copy.relativePath)
    put("loadPosition", copy.loadPosition)
    put("entryIndex", copy.entryIndex)
    put("size", copy.size)
    put("wins", copy.wins)
}

private fun resolveTgiResultJson(result: ResolveTgiResult): JsonObject = buildJsonObject {
    put("rootPath", result.rootPath)
    put("tgi", tgiJson(result.tgi))
    put("loadedFileCount", result.loadedFileCount)
    put("copyCount", result.copies.size)
    putJsonArray("copies") {
        result.copies.forEach { add(tgiCopyJson(it)) }
    }
    put("winner", result.winner?.let(::tgiCopyJson) ?: JsonNull)
    putJsonArray("patches") {
        result.patches.forEach { patch ->
            add(
                buildJsonObject {
                    put("tgi", tgiJson(patch.tgi))
                    put("packagePath", patch.packagePath)
                    put("relativePath", patch.relativePath)
                    put("loadPosition", patch.loadPosition)
                    put("name", patch.name?.let(::JsonPrimitive) ?: JsonNull)
                    putJsonArray("patchedProperties") {
                        patch.patchedProperties.forEach { property ->
                            add(
                                buildJsonObject {
                                    put("id", formatHex32(property.id))
                                    put("name", property.name?.let(::JsonPrimitive) ?: JsonNull)
                                }
                            )
                        }
                    }
                }
            )
        }
    }
    putJsonArray("warnings") {
        result.warnings.forEach { add(JsonPrimitive(it)) }
    }
}

private fun parentChainItemJson(item: ParentChainItem): JsonObject = buildJsonObject {
    put("tgi", tgiJson(item.tgi))
    put("name", item.name?.let(::JsonPrimitive) ?: JsonNull)
    put("propertyCount", item.propertyCount?.let(::JsonPrimitive) ?: JsonNull)
    put("resolved", item.resolved)
    put("sourcePackagePath", item.sourcePackagePath?.let(::JsonPrimitive) ?: JsonNull)
    put("warning", item.warning?.let(::JsonPrimitive) ?: JsonNull)
}

private fun explanationJson(result: ExplainEntryResult): JsonObject = buildJsonObject {
    put("packagePath", result.packagePath)
    put("tgi", tgiJson(result.tgi))
    put("kind", result.kind.name)
    put("summary", result.summary)
    putJsonArray("importantFields") {
        result.importantFields.forEach { field ->
            add(
                buildJsonObject {
                    put("name", field.name)
                    put("value", field.value)
                }
            )
        }
    }
    putJsonArray("relationships") {
        result.relationships.forEach { relationship ->
            add(
                buildJsonObject {
                    put("kind", relationship.kind)
                    put("tgi", relationship.tgi?.let(::tgiJson) ?: JsonNull)
                    put("label", relationship.label?.let(::JsonPrimitive) ?: JsonNull)
                    put("resolved", relationship.resolved?.let(::JsonPrimitive) ?: JsonNull)
                }
            )
        }
    }
    putJsonArray("warnings") {
        result.warnings.forEach { add(JsonPrimitive(it)) }
    }
    putJsonArray("suggestedNextTools") {
        result.suggestedNextTools.forEach { add(JsonPrimitive(it)) }
    }
}

private fun propertyJson(property: ExemplarProperty): JsonObject = buildJsonObject {
    put("id", formatHex32(property.id))
    put("name", property.name?.let(::JsonPrimitive) ?: JsonNull)
    put("valueType", property.valueType)
    put("expectedType", property.expectedType?.let(::JsonPrimitive) ?: JsonNull)
    put("typeMatchesExpected", property.typeMatchesExpected?.let(::JsonPrimitive) ?: JsonNull)
    putJsonArray("values") {
        property.values.forEach(::add)
    }
    putJsonArray("decodedValues") {
        property.decodedValues?.forEach { value ->
            add(
                buildJsonObject {
                    put("index", value.index)
                    put("raw", value.raw)
                    put("normalized", value.normalized)
                    put("decimal", value.decimal?.let(::JsonPrimitive) ?: JsonNull)
                    put("hex", value.hex?.let(::JsonPrimitive) ?: JsonNull)
                    put("text", value.text?.let(::JsonPrimitive) ?: JsonNull)
                    put("boolean", value.boolean?.let(::JsonPrimitive) ?: JsonNull)
                    put("label", value.label?.let(::JsonPrimitive) ?: JsonNull)
                }
            )
        }
    }
    put("semanticType", property.semanticType?.let(::JsonPrimitive) ?: JsonNull)
    put("interpretation", property.interpretation ?: JsonNull)
    put("rawHex", property.rawHex?.let(::JsonPrimitive) ?: JsonNull)
}

private fun imageEntryJson(image: com.github.caspervg.dbpfmcp.core.ImageEntryModel): JsonObject = buildJsonObject {
    put("tgi", tgiJson(image.tgi))
    put("kind", image.kind.name)
    put("format", image.format)
    put("mimeType", image.mimeType)
    put("width", image.width)
    put("height", image.height)
    put("elementIndex", image.elementIndex?.let(::JsonPrimitive) ?: JsonNull)
    put("imageIndex", image.imageIndex?.let(::JsonPrimitive) ?: JsonNull)
    put("payloadBase64", image.payloadBase64)
}

private fun textEntryJson(text: com.github.caspervg.dbpfmcp.core.TextEntryModel): JsonObject = buildJsonObject {
    put("tgi", tgiJson(text.tgi))
    put("kind", text.kind.name)
    put("format", text.format)
    put("propertyCount", text.propertyCount?.let(::JsonPrimitive) ?: JsonNull)
    put("text", text.text)
}

private fun patchExemplarResultJson(result: PatchExemplarResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    put("outputTgi", tgiJson(result.outputTgi))
    put("entryCount", result.entryCount)
    put("bytesWritten", result.bytesWritten)
    putJsonArray("changes") {
        result.changes.forEach { change ->
            addJsonObject {
                put("id", formatHex32(change.id))
                change.name?.let { put("name", it) }
                put("change", change.change)
                change.before?.let { values -> putJsonArray("before") { values.forEach(::add) } }
                change.after?.let { values -> putJsonArray("after") { values.forEach(::add) } }
            }
        }
    }
    put("unchangedPropertyCount", result.unchangedPropertyCount)
    putJsonArray("warnings") {
        result.warnings.forEach { add(JsonPrimitive(it)) }
    }
}

private fun writeExemplarsResultJson(result: WriteExemplarsResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    put("entryCount", result.entryCount)
    put("bytesWritten", result.bytesWritten)
    putJsonArray("warnings") {
        result.warnings.forEach { add(JsonPrimitive(it)) }
    }
}

private fun writeLTextResultJson(result: WriteLTextResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    put("entryCount", result.entryCount)
    put("bytesWritten", result.bytesWritten)
}

private fun writeFshResultJson(result: WriteFshResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    put("entryCount", result.entryCount)
    put("bytesWritten", result.bytesWritten)
    putJsonArray("warnings") {
        result.warnings.forEach { add(JsonPrimitive(it)) }
    }
}

private fun writeRawEntriesResultJson(result: WriteRawEntriesResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    put("entryCount", result.entryCount)
    put("bytesWritten", result.bytesWritten)
}

private fun parseExportPackageToFolderRequest(request: CallToolRequest): ExportPackageToFolderRequest {
    val args = request.arguments
    return ExportPackageToFolderRequest(
        path = args.requiredString("path"),
        outputDir = args.requiredString("outputDir"),
        overwrite = args.optionalBoolean("overwrite") ?: false,
    )
}

private fun parseBuildPackageFromFolderRequest(request: CallToolRequest): BuildPackageFromFolderRequest {
    val args = request.arguments
    return BuildPackageFromFolderRequest(
        folder = args.requiredString("folder"),
        outputPath = args.requiredString("outputPath"),
        compressed = args.optionalBoolean("compressed") ?: true,
        overwrite = args.optionalBoolean("overwrite") ?: false,
    )
}

private fun exportPackageToFolderResultJson(result: ExportPackageToFolderResult): JsonObject = buildJsonObject {
    put("outputDir", result.outputDir)
    put("entryCount", result.entryCount)
    put("textExemplarCount", result.textExemplarCount)
    put("ltextCount", result.ltextCount)
    put("rawCount", result.rawCount)
    putJsonObject("folders") {
        result.folders.forEach { (folder, count) -> put(folder, count) }
    }
    putJsonArray("warnings") {
        result.warnings.forEach { add(JsonPrimitive(it)) }
    }
}

private fun buildPackageFromFolderResultJson(result: BuildPackageFromFolderResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    put("entryCount", result.entryCount)
    put("bytesWritten", result.bytesWritten)
    put("exemplarCount", result.exemplarCount)
    put("ltextCount", result.ltextCount)
    put("rawCount", result.rawCount)
    putJsonArray("warnings") {
        result.warnings.forEach { add(JsonPrimitive(it)) }
    }
}

private fun readIniResultJson(result: ReadIniResult): JsonObject = buildJsonObject {
    put("path", result.path)
    put("tgi", tgiJson(result.tgi))
    put("compressed", result.compressed)
    put("size", result.size)
    put("text", result.text)
}

private fun writeIniResultJson(result: WriteIniResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    put("tgi", tgiJson(result.tgi))
    put("entryCount", result.entryCount)
    put("bytesWritten", result.bytesWritten)
}

private fun exportedFileJson(file: ExportedFileModel): JsonObject = buildJsonObject {
    put("tgi", tgiJson(file.tgi))
    put("kind", file.kind.name)
    put("format", file.format)
    put("outputPath", file.outputPath)
    put("bytesWritten", file.bytesWritten)
}

private fun writeLuaEntryResultJson(result: WriteLuaEntryResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    put("tgi", tgiJson(result.tgi))
    put("entryCount", result.entryCount)
    put("bytesWritten", result.bytesWritten)
}

private fun parseKnownEntryKind(value: String): KnownEntryKind = try {
    KnownEntryKind.valueOf(value.trim().uppercase())
} catch (_: IllegalArgumentException) {
    throw InputError("Unknown kindFilter: $value. Expected one of: ${knownEntryKindValues()}")
}

private fun knownEntryKindValues(): String = KnownEntryKind.entries.joinToString(", ") { it.name }

private fun readOnlyToolAnnotations(title: String) = ToolAnnotations(
    title = title,
    readOnlyHint = true,
    destructiveHint = false,
    idempotentHint = true,
    openWorldHint = false,
)

private fun writeToolAnnotations(title: String) = ToolAnnotations(
    title = title,
    readOnlyHint = false,
    destructiveHint = true,
    idempotentHint = true,
    openWorldHint = false,
)

private fun listEntriesInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file, not a Plugins folder.")
        }
        putJsonObject("limit") {
            put("type", "integer")
            put("description", "Maximum entries to return, 0-$MAX_LIST_LIMIT. Default: $DEFAULT_LIST_LIMIT. Use offset for paging large packages.")
        }
        putJsonObject("offset") {
            put("type", "integer")
            put("description", "Number of matching entries to skip. Default: 0.")
        }
        putJsonObject("typeFilterHex") {
            put("type", "string")
        }
        putJsonObject("groupFilterHex") {
            put("type", "string")
        }
        putJsonObject("kindFilter") {
            put("type", "string")
            put("description", "Optional KnownEntryKind enum. Expected one of: ${knownEntryKindValues()}.")
        }
        putJsonObject("labelContains") {
            put("type", "string")
        }
    },
    required = listOf("path"),
)

private fun summarizePackageInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file, not a Plugins folder")
        }
    },
    required = listOf("path"),
)

private fun inspectPackageInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file. This tool never recursively scans folders.")
        }
        putJsonObject("maxNotableEntries") {
            put("type", "integer")
            put("description", "Maximum notable entries to return, 1-200. Default: 20.")
        }
        putJsonObject("maxObjectHints") {
            put("type", "integer")
            put("description", "Maximum exemplar/cohort SC4 object hints to return, 1-200. Default: 25.")
        }
    },
    required = listOf("path"),
)

private fun indexPluginsInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("rootPath") {
            put("type", "string")
            put("description", "Filesystem path to a Plugins directory. This is the only tool that recursively scans plugin folders.")
        }
        putJsonObject("forceRefresh") {
            put("type", "boolean")
            put("description", "Accepted for forward compatibility; current v1 rebuilds the index when called.")
        }
        putJsonObject("maxFiles") {
            put("type", "integer")
            put("description", "Optional safety cap for the number of container files to index; must be >= 1.")
        }
    },
    required = listOf("rootPath"),
)

private fun indexStatusInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("rootPath") {
            put("type", "string")
            put("description", "Filesystem path to a Plugins directory previously passed to index_plugins.")
        }
    },
    required = listOf("rootPath"),
)

private fun searchIndexInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("rootPath") {
            put("type", "string")
            put("description", "Filesystem path to an indexed Plugins directory. This tool never recursively scans; call index_plugins first.")
        }
        putJsonObject("query") {
            put("type", "string")
            put("description", "Case-insensitive substring matched against path, label, exemplar name/type, object class, kind, and TGI.")
        }
        putJsonObject("kindFilter") {
            put("type", "string")
            put("description", "Optional KnownEntryKind enum. Expected one of: ${knownEntryKindValues()}.")
        }
        putJsonObject("objectClass") {
            put("type", "string")
            put("description", "Optional exact object-class hint, for example Lot, Prop, Network, or Transit-enabled Building.")
        }
        putJsonObject("propertyIdHex") {
            put("type", "string")
            put("description", "Optional exemplar property ID as hex; returns indexed exemplars/cohorts containing that property.")
        }
        putJsonObject("limit") {
            put("type", "integer")
            put("description", "Maximum matches to return, 1-500. Default: 50.")
        }
        putJsonObject("offset") {
            put("type", "integer")
            put("description", "Number of matches to skip. Default: 0.")
        }
    },
    required = listOf("rootPath"),
)

private fun resolveTgiInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("rootPath") {
            put("type", "string")
            put("description", "Filesystem path to a Plugins folder. The tool scans it in SC4 load order: all non-.dat files first, then all .dat files; in each folder its own files before its subfolders.")
        }
        putJsonObject("tgi") {
            put("type", "string")
            put("description", "Full TGI as hexadecimal type-group-instance, for example 6534284A-00000000-12345678. Provide this or all of type, group, and instance.")
        }
        putJsonObject("type") {
            put("type", "string")
            put("description", "TGI type as hexadecimal. Required with group and instance when tgi is omitted.")
        }
        putJsonObject("group") {
            put("type", "string")
            put("description", "TGI group as hexadecimal. Required with type and instance when tgi is omitted.")
        }
        putJsonObject("instance") {
            put("type", "string")
            put("description", "TGI instance as hexadecimal. Required with type and group when tgi is omitted.")
        }
    },
    required = listOf("rootPath"),
)

private fun readEntryByTgiInputSchema(includeResolveParent: Boolean = false): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file, not a Plugins folder.")
        }
        putJsonObject("tgi") {
            put("type", "string")
            put("description", "Full TGI as hexadecimal type-group-instance, for example 6534284A-00000000-12345678. Provide this or all of type, group, and instance.")
        }
        putJsonObject("type") {
            put("type", "string")
            put("description", "TGI type as hexadecimal, for example 6534284A. Required with group and instance when tgi is omitted.")
        }
        putJsonObject("group") {
            put("type", "string")
            put("description", "TGI group as hexadecimal. Required with type and instance when tgi is omitted.")
        }
        putJsonObject("instance") {
            put("type", "string")
            put("description", "TGI instance as hexadecimal. Required with type and group when tgi is omitted.")
        }
        if (includeResolveParent) {
            putJsonObject("resolveParent") {
                put("type", "boolean")
                put("description", "Resolve parent cohort chain when true. Same-package resolution is always attempted first.")
            }
            putJsonObject("rootPath") {
                put("type", "string")
                put("description", "Optional indexed Plugins directory for cross-package parent lookup. This never scans folders; call index_plugins first.")
            }
        }
    },
    required = listOf("path"),
)

private fun exportEntryByTgiInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file, not a Plugins folder.")
        }
        putJsonObject("tgi") {
            put("type", "string")
            put("description", "Full TGI as hexadecimal type-group-instance, for example 6534284A-00000000-12345678. Provide this or all of type, group, and instance.")
        }
        putJsonObject("type") {
            put("type", "string")
            put("description", "TGI type as hexadecimal, for example 6534284A. Required with group and instance when tgi is omitted.")
        }
        putJsonObject("group") {
            put("type", "string")
            put("description", "TGI group as hexadecimal. Required with type and instance when tgi is omitted.")
        }
        putJsonObject("instance") {
            put("type", "string")
            put("description", "TGI instance as hexadecimal. Required with type and group when tgi is omitted.")
        }
        putJsonObject("outputPath") {
            put("type", "string")
            put("description", "Filesystem path where the exported file will be written.")
        }
    },
    required = listOf("path", "outputPath"),
)

private fun readRawEntryInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file, not a Plugins folder.")
        }
        putJsonObject("tgi") {
            put("type", "string")
        }
        putJsonObject("type") {
            put("type", "string")
        }
        putJsonObject("group") {
            put("type", "string")
        }
        putJsonObject("instance") {
            put("type", "string")
        }
        putJsonObject("maxBytes") {
            put("type", "integer")
            put("description", "Maximum raw bytes to return as base64/hex preview, 1-$MAX_ENTRY_PREVIEW_BYTES. Default: $DEFAULT_RAW_MAX_BYTES.")
        }
    },
    required = listOf("path"),
)

private fun writeLuaEntryInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("outputPath") {
            put("type", "string")
            put("description", "Filesystem path where the DBPF package will be written.")
        }
        putJsonObject("overwrite") {
            put("type", "boolean")
            put("description", "Allow fully replacing an existing file at outputPath. Ignored if merge=true. Default: false.")
        }
        putJsonObject("merge") {
            put("type", "boolean")
            put(
                "description",
                "Patch package mode: if outputPath exists, preserve all other DBPF entries and replace or append " +
                    "this entry by TGI. Default: false.",
            )
        }
        putJsonObject("compressed") {
            put("type", "boolean")
            put("description", "Store the LUA entry QFS-compressed. Default: true.")
        }
        putJsonObject("tgi") {
            put("type", "string")
            put("description", "Full LUA TGI as hexadecimal type-group-instance. Type must be CA63E2A3.")
        }
        putJsonObject("text") {
            put("type", "string")
            put("description", "Lua source text to store as the DBPF entry payload.")
        }
    },
    required = listOf("outputPath", "tgi", "text"),
)

private fun decodeQfsInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("payloadBase64") {
            put("type", "string")
            put("description", "Base64 raw QFS stream. DBPF entry bodies may include a 4-byte compressed-size prefix before the QFS header.")
        }
        putJsonObject("maxBytes") {
            put("type", "integer")
            put("description", "Maximum decoded bytes to return as base64/hex preview, 1-$MAX_ENTRY_PREVIEW_BYTES. Default: $DEFAULT_RAW_MAX_BYTES.")
        }
        putJsonObject("hasDbpfSizePrefix") {
            put("type", "boolean")
            put("description", "Set true when payloadBase64 includes the DBPF 4-byte compressed-size prefix. Omit to auto-detect.")
        }
    },
    required = listOf("payloadBase64"),
)

private fun readKeyCfgInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file, not a Plugins folder.")
        }
        putJsonObject("tgi") {
            put("type", "string")
        }
        putJsonObject("type") {
            put("type", "string")
        }
        putJsonObject("group") {
            put("type", "string")
        }
        putJsonObject("instance") {
            put("type", "string")
        }
        putJsonObject("maxBytes") {
            put("type", "integer")
            put("description", "Maximum bytes to inspect, 1-$MAX_ENTRY_PREVIEW_BYTES. Default: $DEFAULT_KEYCFG_MAX_BYTES.")
        }
    },
    required = listOf("path"),
)

private fun readTabBinaryInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file, not a Plugins folder.")
        }
        putJsonObject("tgi") {
            put("type", "string")
        }
        putJsonObject("type") {
            put("type", "string")
        }
        putJsonObject("group") {
            put("type", "string")
        }
        putJsonObject("instance") {
            put("type", "string")
        }
        putJsonObject("maxBytes") {
            put("type", "integer")
            put("description", "Maximum bytes to inspect, 1-$MAX_ENTRY_PREVIEW_BYTES. Default: $DEFAULT_TAB_MAX_BYTES.")
        }
        putJsonObject("maxWords") {
            put("type", "integer")
            put("description", "Maximum decoded 32-bit words to return, 1-$MAX_TAB_WORDS. Default: $DEFAULT_TAB_MAX_WORDS.")
        }
    },
    required = listOf("path"),
)

private fun readFshInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file, not a Plugins folder.")
        }
        putJsonObject("tgi") { put("type", "string") }
        putJsonObject("type") { put("type", "string") }
        putJsonObject("group") { put("type", "string") }
        putJsonObject("instance") { put("type", "string") }
        putJsonObject("previewElementIndex") {
            put("type", "integer")
            put("description", "Optional zero-based FSH element index.")
        }
        putJsonObject("previewImageIndex") {
            put("type", "integer")
            put("description", "Optional zero-based mip/image index inside the selected FSH element.")
        }
    },
    required = listOf("path"),
)

private fun readImageEntryInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file, not a Plugins folder.")
        }
        putJsonObject("tgi") { put("type", "string") }
        putJsonObject("type") { put("type", "string") }
        putJsonObject("group") { put("type", "string") }
        putJsonObject("instance") { put("type", "string") }
        putJsonObject("elementIndex") {
            put("type", "integer")
            put("description", "Optional zero-based FSH element index.")
        }
        putJsonObject("imageIndex") {
            put("type", "integer")
            put("description", "Optional zero-based mip/image index inside the selected FSH element.")
        }
    },
    required = listOf("path"),
)

private fun exportFshPngInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package file, not a Plugins folder.")
        }
        putJsonObject("tgi") { put("type", "string") }
        putJsonObject("type") { put("type", "string") }
        putJsonObject("group") { put("type", "string") }
        putJsonObject("instance") { put("type", "string") }
        putJsonObject("outputPath") {
            put("type", "string")
            put("description", "Filesystem path where the PNG will be written.")
        }
        putJsonObject("elementIndex") {
            put("type", "integer")
            put("description", "Optional zero-based FSH element index.")
        }
        putJsonObject("imageIndex") {
            put("type", "integer")
            put("description", "Optional zero-based mip/image index inside the selected FSH element.")
        }
    },
    required = listOf("path", "outputPath"),
)

private fun writeExemplarsInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("outputPath") {
            put("type", "string")
            put("description", "Filesystem path where the new DBPF package will be written.")
        }
        putJsonObject("overwrite") {
            put("type", "boolean")
            put("description", "Allow fully replacing an existing file at outputPath. Ignored if merge=true. Default: false.")
        }
        putJsonObject("merge") {
            put("type", "boolean")
            put(
                "description",
                "Patch mode: if outputPath already exists, keep its other entries and replace/append only the " +
                    "entries listed here (matched by TGI). If outputPath does not exist yet, behaves like a fresh create. Default: false.",
            )
        }
        putJsonObject("compressed") {
            put("type", "boolean")
            put("description", "Store entries QFS-compressed. Default: true.")
        }
        putJsonObject("validateAgainstRegistry") {
            put("type", "boolean")
            put(
                "description",
                "Cross-check property ids/types and TGI-type-vs-isCohort against the bundled SC4 property " +
                    "registry, returning non-fatal warnings in the response. Declaring a property's type explicitly " +
                    "always overrides the registry (no error), so unknown/custom properties and non-standard TGI " +
                    "types can still be written; this only adds warnings, never blocks the write. Default: true.",
            )
        }
        putJsonObject("entries") {
            put("type", "array")
            put("description", "One or more exemplar/cohort entries to write.")
            putJsonObject("items") {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("tgi") {
                        put("type", "string")
                        put("description", "Full TGI as hexadecimal type-group-instance, for example 6534284A-00000000-12345678.")
                    }
                    putJsonObject("isCohort") {
                        put("type", "boolean")
                        put("description", "True to write a cohort (CQZB) instead of an exemplar (EQZB). Default: false.")
                    }
                    putJsonObject("parentCohortTgi") {
                        put("type", "string")
                        put("description", "Optional parent cohort TGI as hexadecimal type-group-instance. Defaults to blank (00000000-00000000-00000000).")
                    }
                    putJsonObject("properties") {
                        put("type", "array")
                        put("description", "Exemplar properties to write.")
                        putJsonObject("items") {
                            put("type", "object")
                            putJsonObject("properties") {
                                putJsonObject("id") {
                                    put("type", "string")
                                    put("description", "Property ID as hexadecimal, for example 0x00000020.")
                                }
                                putJsonObject("type") {
                                    put("type", "string")
                                    put(
                                        "description",
                                        "One of Uint8, Uint16, Uint32, Sint32, Sint64, Float32, Bool, String, Tgi. " +
                                            "Optional: if omitted, the type is inferred from the bundled SC4 property " +
                                            "registry by id; if the id is unknown to the registry, type is required. " +
                                            "Declaring type explicitly always overrides the registry, so custom/modded " +
                                            "properties are supported. Tgi values are 3-element [type, group, instance] " +
                                            "arrays (integer or 0x-prefixed hex), one array per resource key; encoded as " +
                                            "repeating Uint32 triplets, matching resource-key properties like 0x27812820.",
                                    )
                                }
                                putJsonObject("values") {
                                    put("type", "array")
                                    put(
                                        "description",
                                        "One value for a Single property, or 2+ values for a repeating (Multi) " +
                                            "property. String type must have exactly one value. Integers accept " +
                                            "plain numbers or 0x-prefixed hex strings. Tgi type expects an array of " +
                                            "[type, group, instance] arrays.",
                                    )
                                }
                            }
                            putJsonArray("required") {
                                add(JsonPrimitive("id"))
                                add(JsonPrimitive("values"))
                            }
                        }
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("tgi"))
                    add(JsonPrimitive("properties"))
                }
            }
        }
    },
    required = listOf("outputPath", "entries"),
)

private fun patchExemplarInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("sourcePath") {
            put("type", "string")
            put("description", "DBPF package that holds the exemplar to copy.")
        }
        putJsonObject("tgi") {
            put("type", "string")
            put("description", "TGI of the source exemplar or cohort, for example 6534284A-00000000-12345678.")
        }
        putJsonObject("outputPath") {
            put("type", "string")
            put("description", "DBPF package to write. Use merge=true to add the entry to an existing package.")
        }
        putJsonObject("outputTgi") {
            put("type", "string")
            put("description", "TGI of the written entry. Default: the source TGI, so the result overrides the source when it loads later.")
        }
        putJsonObject("set") {
            put("type", "array")
            put(
                "description",
                "Properties to change or add: {id, type?, values}, as in write_exemplars. When type is omitted, " +
                    "a changed property keeps its current type, and a new one takes the type from the property registry.",
            )
            putJsonObject("items") {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("id") { put("type", "string") }
                    putJsonObject("type") { put("type", "string") }
                    putJsonObject("values") { put("type", "array") }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("id"))
                    add(JsonPrimitive("values"))
                }
            }
        }
        putJsonObject("remove") {
            put("type", "array")
            put("description", "Property IDs to remove, as hexadecimal strings, for example 0x8A2602B8.")
            putJsonObject("items") { put("type", "string") }
        }
        putJsonObject("overwrite") {
            put("type", "boolean")
            put("description", "Replace an existing file at outputPath. Ignored if merge=true. Default: false.")
        }
        putJsonObject("merge") {
            put("type", "boolean")
            put("description", "Keep the other entries of an existing outputPath and replace or add only this entry. Default: false.")
        }
        putJsonObject("compressed") {
            put("type", "boolean")
            put("description", "Store the entry QFS-compressed. Default: true.")
        }
        putJsonObject("validateAgainstRegistry") {
            put("type", "boolean")
            put("description", "Add warnings when a set property's type differs from the property registry. Default: true.")
        }
    },
    required = listOf("sourcePath", "tgi", "outputPath"),
)

private fun writeLTextInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("outputPath") {
            put("type", "string")
            put("description", "Filesystem path where the new DBPF package will be written.")
        }
        putJsonObject("overwrite") {
            put("type", "boolean")
            put("description", "Allow fully replacing an existing file at outputPath. Ignored if merge=true. Default: false.")
        }
        putJsonObject("merge") {
            put("type", "boolean")
            put(
                "description",
                "Patch mode: if outputPath already exists, keep its other entries and replace/append only the " +
                    "entries listed here (matched by TGI). Default: false.",
            )
        }
        putJsonObject("compressed") {
            put("type", "boolean")
            put("description", "Store entries QFS-compressed. Default: true.")
        }
        putJsonObject("entries") {
            put("type", "array")
            put("description", "One or more LTEXT entries to write. Always encoded as UTF-16 LTEXT (the standard SC4 localizable-text format).")
            putJsonObject("items") {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("tgi") {
                        put("type", "string")
                        put("description", "Full TGI as hexadecimal type-group-instance, for example 2026960B-00000000-12345678.")
                    }
                    putJsonObject("text") {
                        put("type", "string")
                        put("description", "The text content to encode.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("tgi"))
                    add(JsonPrimitive("text"))
                }
            }
        }
    },
    required = listOf("outputPath", "entries"),
)

private fun writeFshInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("outputPath") {
            put("type", "string")
            put("description", "Filesystem path where the new DBPF package will be written.")
        }
        putJsonObject("overwrite") {
            put("type", "boolean")
            put("description", "Allow fully replacing an existing file at outputPath. Ignored if merge=true. Default: false.")
        }
        putJsonObject("merge") {
            put("type", "boolean")
            put(
                "description",
                "Patch mode: if outputPath already exists, keep its other entries and replace/append only the " +
                    "entries listed here (matched by TGI). Default: false.",
            )
        }
        putJsonObject("compressed") {
            put("type", "boolean")
            put("description", "Store entries QFS-compressed. Default: true.")
        }
        putJsonObject("entries") {
            put("type", "array")
            put("description", "One or more FSH texture entries to write.")
            putJsonObject("items") {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("tgi") {
                        put("type", "string")
                        put("description", "Full TGI as hexadecimal type-group-instance, for example 7AB50E44-1ABE787D-00000001.")
                    }
                    putJsonObject("dirId") {
                        put("type", "string")
                        put(
                            "description",
                            "FSH directory id: G354 (building textures), G264 (network/sim/prop/base textures, most " +
                                "common), G266 (3D animation textures), G290 (dispatch markers), G315 (small sim / " +
                                "transport model textures), GIMX (UI editor), G344 (BAT gen texture maps), or " +
                                "G231/G341/G349/G352/G357 (rare/unknown). Default: G264.",
                        )
                    }
                    putJsonObject("elements") {
                        put("type", "array")
                        put("description", "One or more FSH elements (mip chains) in this entry.")
                        putJsonObject("items") {
                            put("type", "object")
                            putJsonObject("properties") {
                                putJsonObject("format") {
                                    put("type", "string")
                                    put(
                                        "description",
                                        "One of Dxt1, Dxt3, Dxt5, A8R8G8B8, A0R8G8B8, A1R5G5B5, A0R5G6B5, A4R4G4B4. " +
                                            "Dxt1/Dxt3/Dxt5 require image width and height to be multiples of 4. " +
                                            "Use Dxt5 for smooth alpha (overlays, decals), Dxt3 for sharp alpha.",
                                    )
                                }
                                putJsonObject("label") {
                                    put("type", "string")
                                    put("description", "Optional element label attachment.")
                                }
                                putJsonObject("imagesPngBase64") {
                                    put("type", "array")
                                    put(
                                        "description",
                                        "One or more base64-encoded PNG images forming the mip chain, ordered from " +
                                            "mip 0 (full resolution) downward. Each subsequent image must be exactly " +
                                            "half the width and height (rounded down, minimum 1) of the previous one. " +
                                            "A single image (mip 0 only) is valid and means no additional mip levels.",
                                    )
                                    putJsonObject("items") {
                                        put("type", "string")
                                    }
                                }
                            }
                            putJsonArray("required") {
                                add(JsonPrimitive("format"))
                                add(JsonPrimitive("imagesPngBase64"))
                            }
                        }
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("tgi"))
                    add(JsonPrimitive("elements"))
                }
            }
        }
    },
    required = listOf("outputPath", "entries"),
)

private fun exportPackageToFolderInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to the DBPF package to export.")
        }
        putJsonObject("outputDir") {
            put("type", "string")
            put("description", "Folder to write the entries to. It must be empty or not exist, unless overwrite=true.")
        }
        putJsonObject("overwrite") {
            put("type", "boolean")
            put(
                "description",
                "Write into a folder that is not empty. Files with the same names are replaced. Other files stay, " +
                    "and the result warns about entries that are in the folder but not in the package. Default: false.",
            )
        }
    },
    required = listOf("path", "outputDir"),
)

private fun buildPackageFromFolderInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("folder") {
            put("type", "string")
            put("description", "Folder to read. All subfolders are searched for <file>.TGI files.")
        }
        putJsonObject("outputPath") {
            put("type", "string")
            put("description", "Filesystem path where the new DBPF package will be written.")
        }
        putJsonObject("compressed") {
            put("type", "boolean")
            put("description", "Store entries QFS-compressed. Default: true.")
        }
        putJsonObject("overwrite") {
            put("type", "boolean")
            put("description", "Allow replacing an existing file at outputPath. Default: false.")
        }
    },
    required = listOf("folder", "outputPath"),
)

private fun writeRawEntriesInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("outputPath") {
            put("type", "string")
            put("description", "Filesystem path where the new DBPF package will be written.")
        }
        putJsonObject("overwrite") {
            put("type", "boolean")
            put("description", "Allow fully replacing an existing file at outputPath. Ignored if merge=true. Default: false.")
        }
        putJsonObject("merge") {
            put("type", "boolean")
            put(
                "description",
                "Patch mode: if outputPath already exists, keep its other entries and replace/append only the " +
                    "entries listed here (matched by TGI). Default: false.",
            )
        }
        putJsonObject("compressed") {
            put("type", "boolean")
            put("description", "Store entries QFS-compressed. Default: true.")
        }
        putJsonObject("entries") {
            put("type", "array")
            put(
                "description",
                "One or more entries to write verbatim, for any TGI. No format decoding/validation is applied; " +
                    "use this for KEYCFG, TAB, RUL, EFFDIR, PNG, or any entry without a dedicated write tool.",
            )
            putJsonObject("items") {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("tgi") {
                        put("type", "string")
                        put("description", "Full TGI as hexadecimal type-group-instance.")
                    }
                    putJsonObject("payloadBase64") {
                        put("type", "string")
                        put("description", "Base64-encoded raw (uncompressed) entry bytes.")
                    }
                }
                putJsonArray("required") {
                    add(JsonPrimitive("tgi"))
                    add(JsonPrimitive("payloadBase64"))
                }
            }
        }
    },
    required = listOf("outputPath", "entries"),
)

private fun readIniInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("path") {
            put("type", "string")
            put("description", "Filesystem path to one DBPF package containing the Network INI resource.")
        }
        putJsonObject("tgi") {
            put("type", "string")
            put("description", "Full Network INI TGI as hexadecimal type-group-instance.")
        }
    },
    required = listOf("path", "tgi"),
)

private fun writeIniInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("outputPath") {
            put("type", "string")
            put("description", "Filesystem path where the DBPF package will be written.")
        }
        putJsonObject("overwrite") {
            put("type", "boolean")
            put("description", "Allow fully replacing an existing file at outputPath. Ignored if merge=true. Default: false.")
        }
        putJsonObject("merge") {
            put("type", "boolean")
            put(
                "description",
                "Patch package mode: if outputPath exists, preserve all other DBPF entries and replace or append " +
                    "this entry by TGI. Default: false.",
            )
        }
        putJsonObject("compressed") {
            put("type", "boolean")
            put("description", "Store the Network INI entry QFS-compressed. Default: true.")
        }
        putJsonObject("tgi") {
            put("type", "string")
            put("description", "Full Network INI TGI as hexadecimal type-group-instance.")
        }
        putJsonObject("text") {
            put("type", "string")
            put("description", "Exact Network INI text; ordering, duplicate keys, comments, and line content are preserved.")
        }
    },
    required = listOf("outputPath", "tgi", "text"),
)

private fun describePropertyInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("id") {
            put("type", "string")
            put("description", "Property ID as hexadecimal, for example 0x00000020")
        }
    },
    required = listOf("id"),
)

private fun decodePropertyValueInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("id") {
            put("type", "string")
            put("description", "Property ID as hexadecimal, for example 0x00000020")
        }
        putJsonObject("values") {
            put("type", "array")
            putJsonObject("items") {
                put("type", "string")
            }
        }
    },
    required = listOf("id", "values"),
)

// ---------------------------------------------------------------- S3D tools

/** Nested S3D specs are decoded with kotlinx serialization; unknown keys are errors, so typos do not pass silently. */
private val s3dSpecJson = Json { ignoreUnknownKeys = false }

private fun <T> decodeS3dSpec(serializer: kotlinx.serialization.KSerializer<T>, element: JsonElement, name: String): T = try {
    s3dSpecJson.decodeFromJsonElement(serializer, element)
} catch (exception: kotlinx.serialization.SerializationException) {
    throw InputError("$name: ${exception.message}")
} catch (exception: IllegalArgumentException) {
    throw InputError("$name: ${exception.message}")
}

/** An inline JSON value, or the JSON file named by [pathName] (whose directory is returned for relative paths). */
private fun JsonObject.inlineOrFile(name: String, pathName: String): Pair<JsonElement, String?> {
    val inline = this[name]?.takeIf { it !is JsonNull }
    val path = optionalString(pathName)
    if ((inline == null) == (path == null)) throw InputError("Give exactly one of $name and $pathName")
    if (inline != null) return inline to null
    val file = java.nio.file.Path.of(path!!).toAbsolutePath().normalize()
    if (!java.nio.file.Files.isRegularFile(file)) throw InputError("$pathName does not exist: $file")
    val element = try {
        Json.parseToJsonElement(java.nio.file.Files.readString(file))
    } catch (exception: kotlinx.serialization.SerializationException) {
        throw InputError("$pathName is not valid JSON: ${exception.message}")
    }
    return element to file.parent?.toString()
}

private fun parseS3dVariants(text: String?, name: String = "variants"): S3dVariants = when (text ?: "single") {
    "single" -> S3dVariants.SINGLE
    "zooms" -> S3dVariants.ZOOMS
    "rkt1" -> S3dVariants.RKT1
    else -> throw InputError("$name must be single, zooms or rkt1")
}

private fun JsonObject.optionalNumber(name: String): Double? = this[name]?.let {
    it.jsonPrimitive.doubleOrNull ?: throw InputError("$name must be a number")
}

private fun JsonObject.optionalStringList(name: String): List<String> =
    this[name]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()

private fun parseS3dOutput(args: JsonObject, tgi: Tgi): S3dOutputOptions = S3dOutputOptions(
    outputPath = args.requiredString("outputPath"),
    tgi = tgi,
    variants = parseS3dVariants(args.optionalString("variants")),
    compressed = args.optionalBoolean("compressed") ?: true,
    overwrite = args.optionalBoolean("overwrite") ?: false,
    merge = args.optionalBoolean("merge") ?: false,
)

private fun parseBuildS3dRequest(request: CallToolRequest): BuildS3dRequest {
    val args = request.arguments
    val (model, baseDirectory) = args.inlineOrFile("model", "modelPath")
    return BuildS3dRequest(
        output = parseS3dOutput(args, parseTgi(args.requiredString("tgi"))),
        model = decodeS3dSpec(S3dModelSpec.serializer(), model, "model"),
        baseDirectory = baseDirectory,
        atlasTexture = args.optionalString("atlasTexture")?.let { parseHexId(it, "atlasTexture") },
        textureGroup = args.optionalString("textureGroup")?.let { parseHexId(it, "textureGroup") },
        exemplar = args["exemplar"]?.takeIf { it !is JsonNull }?.let { decodeS3dSpec(S3dPropExemplarSpec.serializer(), it, "exemplar") },
    )
}

private fun parseEditS3dRequest(request: CallToolRequest): EditS3dRequest {
    val args = request.arguments
    val (path, tgi) = parseReadEntryRequest(request)
    val (ops, _) = args.inlineOrFile("ops", "opsPath")
    return EditS3dRequest(
        path = path,
        tgi = tgi,
        sourceVariants = parseS3dVariants(args.optionalString("sourceVariants"), "sourceVariants"),
        ops = decodeS3dSpec(kotlinx.serialization.builtins.ListSerializer(S3dEditOp.serializer()), ops, "ops"),
        output = parseS3dOutput(args, args.optionalString("outputTgi")?.let(::parseTgi) ?: tgi),
    )
}

private fun parseRenderS3dRequest(request: CallToolRequest): RenderS3dRequest {
    val args = request.arguments
    val defaultPath = args.optionalString("path")
    val models = args["models"]?.takeIf { it !is JsonNull }?.jsonArray?.mapIndexed { i, element ->
        val m = element.jsonObject
        S3dSceneModel(
            path = m.optionalString("path") ?: defaultPath ?: throw InputError("models[$i].path is missing and there is no top-level path"),
            tgi = parseTgi(m.optionalString("tgi") ?: throw InputError("models[$i].tgi is missing")),
            variants = parseS3dVariants(m.optionalString("variants"), "models[$i].variants"),
            offset = m["offset"]?.jsonArray?.map { it.jsonPrimitive.double } ?: listOf(0.0, 0.0, 0.0),
            rotation = m.optionalInt("rotation") ?: 0,
        )
    } ?: run {
        val (path, tgi) = parseReadEntryRequest(request)
        listOf(S3dSceneModel(path = path, tgi = tgi, variants = parseS3dVariants(args.optionalString("variants"))))
    }
    return RenderS3dRequest(
        models = models,
        outputPath = args.requiredString("outputPath"),
        zoom = args.optionalInt("zoom") ?: 5,
        rotation = args.optionalInt("rotation") ?: 0,
        yaw = args.optionalNumber("yaw"),
        pitch = args.optionalNumber("pitch"),
        mode = args.optionalString("mode") ?: "textured",
        night = args.optionalBoolean("night") ?: false,
        edges = args.optionalBoolean("edges") ?: false,
        size = args.optionalInt("size"),
        background = args.optionalString("background"),
        sheet = args.optionalString("sheet") ?: "none",
        frame = args.optionalInt("frame") ?: 0,
        supersample = args.optionalInt("supersample") ?: 2,
        texturePaths = args.optionalStringList("texturePaths"),
    )
}

private fun parseExportS3dObjRequest(request: CallToolRequest): ExportS3dObjRequest {
    val args = request.arguments
    val (path, tgi) = parseReadEntryRequest(request)
    return ExportS3dObjRequest(
        path = path,
        tgi = tgi,
        outputPath = args.requiredString("outputPath"),
        frame = args.optionalInt("frame") ?: 0,
        texturePaths = args.optionalStringList("texturePaths"),
    )
}

private fun writeS3dResultJson(result: WriteS3dResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    putJsonArray("entries") {
        result.entries.forEach { e ->
            add(buildJsonObject {
                put("tgi", tgiJson(e.tgi))
                put("kind", e.kind.name)
                e.zoom?.let { put("zoom", it) }
                e.rotation?.let { put("rotation", it) }
                if (e.kind == KnownEntryKind.S3D) {
                    put("meshCount", e.meshCount)
                    put("vertexCount", e.vertexCount)
                    put("triangleCount", e.triangleCount)
                    e.bounds?.let { put("bounds", s3dBoundsJson(it)) }
                }
            })
        }
    }
    put("packageEntryCount", result.packageEntryCount)
    put("bytesWritten", result.bytesWritten)
    putJsonArray("warnings") { result.warnings.forEach { add(JsonPrimitive(it)) } }
}

private fun renderS3dResultJson(result: RenderS3dResult): JsonObject = buildJsonObject {
    put("outputPath", result.outputPath)
    put("width", result.width)
    put("height", result.height)
    put("tiles", result.tiles)
    put("trianglesDrawn", result.trianglesDrawn)
    put("pixelsPerMetre", result.pixelsPerMetre)
    putJsonArray("texturesFound") { result.texturesFound.forEach { add(JsonPrimitive(it)) } }
    putJsonArray("texturesMissing") { result.texturesMissing.forEach { add(JsonPrimitive(it)) } }
    putJsonArray("warnings") { result.warnings.forEach { add(JsonPrimitive(it)) } }
}

private fun exportS3dObjResultJson(result: ExportS3dObjResult): JsonObject = buildJsonObject {
    put("objPath", result.objPath)
    put("mtlPath", result.mtlPath)
    putJsonArray("texturePngs") { result.texturePngs.forEach { add(JsonPrimitive(it)) } }
    put("meshCount", result.meshCount)
    put("vertexCount", result.vertexCount)
    put("triangleCount", result.triangleCount)
    putJsonArray("texturesMissing") { result.texturesMissing.forEach { add(JsonPrimitive(it)) } }
    putJsonArray("warnings") { result.warnings.forEach { add(JsonPrimitive(it)) } }
}

private fun s3dOutputSchema(properties: kotlinx.serialization.json.JsonObjectBuilder) = with(properties) {
    putJsonObject("outputPath") {
        put("type", "string")
        put("description", "DBPF package to write.")
    }
    putJsonObject("variants") {
        put("type", "string")
        putJsonArray("enum") { listOf("single", "zooms", "rkt1").forEach { add(JsonPrimitive(it)) } }
        put("description", "single (default): one entry at the TGI. zooms: 5 entries, instance + 0x100 per zoom (zoom 1 first). rkt1: 20 entries, + 0x100 per zoom and + 0x10 per rotation; rotation r is rotation 0 turned r quarter turns ((x, z) -> (-z, x) per turn), which is right for True3D models only.")
    }
    putJsonObject("compressed") { put("type", "boolean"); put("description", "QFS-compress new entries. Default true.") }
    putJsonObject("overwrite") { put("type", "boolean"); put("description", "Replace an existing output file entirely. Default false.") }
    putJsonObject("merge") { put("type", "boolean"); put("description", "Keep the other entries of an existing output file and replace entries with the same TGI. Default false.") }
}

private const val S3D_COORDINATES = "Coordinates are metres: x east, y up, z south; a tile is 16 x 16 with (0, 0, 0) at its centre. Vectors are [x, y, z]. IDs are hexadecimal strings. Transforms: {scale: n or [x,y,z] (negative mirrors, winding is fixed), rotate: [x,y,z] degrees (right-hand rule, applied x then y then z), translate: [x,y,z], pivot: [x,y,z]}; scale, then rotate about the pivot, then translate."

private fun buildS3dInputSchema(): Tool.Input = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("tgi") {
            put("type", "string")
            put("description", "S3D TGI (type 5AD0E817) of the model, or the base of its zoom/rotation family.")
        }
        s3dOutputSchema(this)
        putJsonObject("model") {
            put("type", "object")
            put("description", "Model spec (or give modelPath). $S3D_COORDINATES " +
                "Fields: materials: {key: {texture: FSH instance | color: \"#RRGGBB\" (plain colour shaded by face direction through a generated brightness atlas, as NAM's true-3D props), png: file to encode as that texture, pngFormat: Dxt1|Dxt3|A8R8G8B8|A0R8G8B8 (default Dxt1 for opaque, Dxt3 for cutout, A8R8G8B8 for blend), alpha: opaque|cutout|blend, wrap: repeat|clamp, filter: bilinear|nearest, backfaceCulling: true, name}}; " +
                "meshes: [{name, material: key, parts: [...], transform, keyframes: [{frame, transform (interpolated), uvOffset: [u,v] (held), material (held)}], minZoom: 1-5}]; " +
                "parts (kind): box {min, max, skip: [top|bottom|north|south|west|east]}, cylinder {radius, radiusTop, from, to, segments: 12, caps: true, smooth: true}, prism {outline: [[x,z],...] (concave allowed), bottom, top, caps}, quad {corners: 4 points counter-clockwise seen from the front, uvs, doubleSided}, triangles {vertices: [[x,y,z,u,v],...], indices: triangle list}, obj {path, objects, objMaterial}; every part also takes transform and uv: {mode: unit|planar, size: metres per texture repeat, rect: [u0,v0,u1,v1] atlas region; v = 0 is the top of the image}; " +
                "obj: {path, transform, minZoom} imports one mesh per OBJ material (named as a materials key); animation: {frames, frameRate: 10, playMode: loop|pingpong|once}.")
        }
        putJsonObject("modelPath") {
            put("type", "string")
            put("description", "JSON file with the model spec, instead of model. Relative png/obj paths in it are relative to this file.")
        }
        putJsonObject("atlasTexture") {
            put("type", "string")
            put("description", "FSH instance for the generated brightness atlas. Required when a material has a color.")
        }
        putJsonObject("textureGroup") {
            put("type", "string")
            put("description", "FSH group of the written textures. Defaults to the S3D group (the game looks there first).")
        }
        putJsonObject("exemplar") {
            put("type", "object")
            put("description", "Optional prop exemplar after Maxis' plain prop (Street4x1x2_Bench) with NAM's additions: {instance, group: C977C536, name, occupantSize: [x,y,z] (default: model bounds), orientToSlope: true, previewable: true, families: [IDs] (Building/prop Family), appearanceZooms: [2,3,4,5]}. Needs variants single (ResourceKeyType0) or rkt1 (ResourceKeyType1).")
        }
    },
    required = listOf("tgi", "outputPath"),
)

private fun editS3dInputSchema(): Tool.Input {
    val base = readEntryByTgiInputSchema()
    return Tool.Input(
        properties = buildJsonObject {
            base.properties.forEach { (key, value) -> put(key, value) }
            putJsonObject("sourceVariants") {
                put("type", "string")
                putJsonArray("enum") { listOf("single", "zooms", "rkt1").forEach { add(JsonPrimitive(it)) } }
                put("description", "single (default): edit the entry at the TGI. zooms: edit the five zoom models (TGI + 0x100 per zoom) with the same ops, each on its own. rkt1: edit all 20 entries of the family (+0x100 per zoom, +0x10 per rotation) and write them with variants rkt1; each rotation is turned back to rotation 0 for the ops, so coordinates mean the same in every view and BAT models keep the textures drawn for each view.")
            }
            putJsonObject("ops") {
                put("type", "array")
                put("description", "Operations applied in order (or give opsPath). $S3D_COORDINATES Most ops take select: {meshes: [indices], names: [...], textures: [IDs]} (a mesh matches if any list matches; no select = all meshes). " +
                    "op: transform {transform}; align {x, y, z: min|center|max|none} moves the bounds to 0; uv {flipU, flipV, quarterTurns, scale: [u,v], offset: [u,v]}; clip {axis: x|y|z, min, max} cuts faces at the planes with interpolated UVs; removeMeshes {select}; keepMeshes {select}; remapTextures {map: {old: new}}; material {set: {texture, alpha: opaque|cutout|blend, wrap, filter, backfaceCulling}}; merge {tgi, path (default this package), transform, variants: single (default, the same entry everywhere) | zooms | rkt1 (tgi is a family base; each edited entry takes the same slot)} appends another model's meshes; flipWinding; doubleSided.")
                putJsonObject("items") { put("type", "object") }
            }
            putJsonObject("opsPath") {
                put("type", "string")
                put("description", "JSON file with the ops array, instead of ops.")
            }
            putJsonObject("outputTgi") {
                put("type", "string")
                put("description", "S3D TGI (or family base) to write. Defaults to the source TGI.")
            }
            s3dOutputSchema(this)
        },
        required = listOf("path", "outputPath"),
    )
}

private fun renderS3dInputSchema(): Tool.Input {
    val base = readEntryByTgiInputSchema()
    return Tool.Input(
        properties = buildJsonObject {
            base.properties.forEach { (key, value) -> put(key, value) }
            putJsonObject("variants") {
                put("type", "string")
                putJsonArray("enum") { listOf("single", "rkt1").forEach { add(JsonPrimitive(it)) } }
                put("description", "rkt1: the TGI is the base of a model family; each view draws its entry (+0x100 per zoom, +0x10 per rotation). single (default): the entry is turned for other rotations.")
            }
            putJsonObject("models") {
                put("type", "array")
                put("description", "A scene instead of path/tgi: [{path (default the top-level path), tgi, variants: single|rkt1, offset: [x,y,z] metres, rotation: quarter turns}].")
                putJsonObject("items") { put("type", "object") }
            }
            putJsonObject("outputPath") { put("type", "string"); put("description", "PNG file to write.") }
            putJsonObject("zoom") { put("type", "integer"); put("description", "Game zoom 1-5. Default 5.") }
            putJsonObject("rotation") { put("type", "integer"); put("description", "Game view rotation 0-3. Default 0.") }
            putJsonObject("yaw") { put("type", "number"); put("description", "Free camera: degrees turned from the game view about the vertical axis.") }
            putJsonObject("pitch") { put("type", "number"); put("description", "Free camera: degrees below the horizon. Default the game pitch of the zoom (45 at zoom 5).") }
            putJsonObject("mode") {
                put("type", "string")
                putJsonArray("enum") { listOf("textured", "shaded", "wireframe").forEach { add(JsonPrimitive(it)) } }
                put("description", "textured (default, as the game draws it), shaded (untextured grey lit by face direction, to show shape), wireframe.")
            }
            putJsonObject("night") { put("type", "boolean"); put("description", "Night view: dimmed light (SC4PIM-X's night light), then each texture's night texture (instance + 0x8000, same group) over it at full brightness, as the game's decal layer does. Glow materials (framebuffer blending) stay at full brightness. Default false.") }
            putJsonObject("edges") { put("type", "boolean"); put("description", "Draw the visible triangle edges on top. Default false.") }
            putJsonObject("size") { put("type", "integer"); put("description", "Fit each tile into size x size pixels (16-4096). Default: the game's pixel scale for the zoom.") }
            putJsonObject("background") { put("type", "string"); put("description", "#RRGGBB. Default transparent.") }
            putJsonObject("sheet") {
                put("type", "string")
                putJsonArray("enum") { listOf("none", "rotations", "zooms", "all").forEach { add(JsonPrimitive(it)) } }
                put("description", "none (default), rotations (4 tiles), zooms (5 tiles) or all (5 rows of zooms x 4 rotations).")
            }
            putJsonObject("frame") { put("type", "integer"); put("description", "Animation frame. Default 0.") }
            putJsonObject("supersample") { put("type", "integer"); put("description", "Anti-aliasing factor 1-4. Default 2.") }
            putJsonObject("texturePaths") {
                put("type", "array")
                putJsonObject("items") { put("type", "string") }
                put("description", "Packages and folders searched for FSH textures after each model's own package, in this order. A folder is searched in game load order, last-loaded file first. Add the game folder for Maxis textures.")
            }
        },
        required = listOf("outputPath"),
    )
}

private fun exportS3dObjInputSchema(): Tool.Input {
    val base = readEntryByTgiInputSchema()
    return Tool.Input(
        properties = buildJsonObject {
            base.properties.forEach { (key, value) -> put(key, value) }
            putJsonObject("outputPath") { put("type", "string"); put("description", "OBJ file to write. The MTL file and texture PNGs go next to it.") }
            putJsonObject("frame") { put("type", "integer"); put("description", "Animation frame to export. Default 0.") }
            putJsonObject("texturePaths") {
                put("type", "array")
                putJsonObject("items") { put("type", "string") }
                put("description", "Packages and folders searched for FSH textures after the model's own package, as in render_s3d_png.")
            }
        },
        required = listOf("path", "outputPath"),
    )
}
