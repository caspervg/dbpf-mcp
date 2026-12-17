package com.github.caspervg.dbpfmcp.integration

import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.JsonPrimitive
import com.github.caspervg.dbpfmcp.backend.scdbpf.ScdbpfAdapter
import com.github.caspervg.dbpfmcp.core.DecodeQfsRequest
import com.github.caspervg.dbpfmcp.core.DecodePropertyValueRequest
import com.github.caspervg.dbpfmcp.core.ExportCohortTextRequest
import com.github.caspervg.dbpfmcp.core.ExportExemplarTextRequest
import com.github.caspervg.dbpfmcp.core.ExportFshPngRequest
import com.github.caspervg.dbpfmcp.core.ExportLuaTextRequest
import com.github.caspervg.dbpfmcp.core.ExportSC4PathsJsonRequest
import com.github.caspervg.dbpfmcp.core.ExportSC4PathsTextRequest
import com.github.caspervg.dbpfmcp.core.ExplainEntryRequest
import com.github.caspervg.dbpfmcp.core.IndexPluginsRequest
import com.github.caspervg.dbpfmcp.core.IndexStatusRequest
import com.github.caspervg.dbpfmcp.core.InspectPackageRequest
import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.KnownEntryKind
import com.github.caspervg.dbpfmcp.core.ReadCohortRequest
import com.github.caspervg.dbpfmcp.core.ReadCohortTextRequest
import com.github.caspervg.dbpfmcp.core.ListEntriesRequest
import com.github.caspervg.dbpfmcp.core.PackageError
import com.github.caspervg.dbpfmcp.core.ReadExemplarRequest
import com.github.caspervg.dbpfmcp.core.ReadExemplarTextRequest
import com.github.caspervg.dbpfmcp.core.ReadFshRequest
import com.github.caspervg.dbpfmcp.core.ReadImageEntryRequest
import com.github.caspervg.dbpfmcp.core.SummarizePackageRequest
import com.github.caspervg.dbpfmcp.core.ReadLTextRequest
import com.github.caspervg.dbpfmcp.core.ReadLuaRequest
import com.github.caspervg.dbpfmcp.core.ReadRawEntryRequest
import com.github.caspervg.dbpfmcp.core.SearchIndexRequest
import com.github.caspervg.dbpfmcp.core.Tgi
import com.github.caspervg.dbpfmcp.core.WriteLuaEntryRequest
import io.github.memo33.passera.unsigned.UInt
import io.github.memo33.scdbpf.BufferedEntry
import io.github.memo33.scdbpf.`DbpfFile$` as ScDbpfFileObject
import io.github.memo33.scdbpf.`DbpfProperty$` as ScDbpfPropertyObject
import io.github.memo33.scdbpf.`Exemplar$` as ScExemplarObject
import io.github.memo33.scdbpf.DbpfType
import io.github.memo33.scdbpf.Exemplar
import io.github.memo33.scdbpf.DbpfProperty
import io.github.memo33.scdbpf.LText
import io.github.memo33.scdbpf.LText.`Format$` as ScLTextFormatObject
import io.github.memo33.scdbpf.RawEntry
import io.github.memo33.scdbpf.RawType
import io.github.memo33.scdbpf.Tgi as ScTgi
import scala.Tuple2
import scala.Option
import scala.collection.IterableOnce
import scala.jdk.javaapi.CollectionConverters
import java.nio.file.Path
import java.nio.charset.StandardCharsets
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ScdbpfAdapterIntegrationTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `lists entries and decodes exemplar`() {
        val packagePath = tempDir.resolve("fixture.dat")
        val exemplarTgi = ScTgi.apply(0x6534284A, 0x00000000, 0x12345678)
        val cohortTgi = ScTgi.apply(0x05342861, 0x00000000, 0x12345679)
        val ltextTgi = ScTgi.apply(0x2026960B, 0x00000000, 0x1234567A)
        val luaTgi = ScTgi.apply(0xCA63E2A3.toInt(), 0x4A5E8EF6, 0x1234567B)
        val props = CollectionConverters.asScala(
            listOf<Tuple2<UInt, DbpfProperty.PropertyList<*>>>(
                Tuple2(
                    UInt(0x20),
                    createProperty("Spike Exemplar"),
                ),
                Tuple2(
                    UInt(0x10),
                    createProperty(UInt(0x0B)),
                ),
                Tuple2(
                    UInt(0x27812850),
                    createProperty(UInt(3)),
                ),
            ),
        ) as IterableOnce<Tuple2<UInt, DbpfProperty.PropertyList<*>>>
        val exemplar = ScExemplarObject.`MODULE$`.apply(
            cohortTgi,
            false,
            props,
        )
        val cohort = ScExemplarObject.`MODULE$`.apply(
            ScTgi.Blank(),
            true,
            props,
        )
        val entries = listOf(
            BufferedEntry.apply(exemplarTgi, exemplar, true),
            BufferedEntry.apply(cohortTgi, cohort, true),
            BufferedEntry.apply(ltextTgi, LText.apply("Hello LTEXT", ScLTextFormatObject.`MODULE$`.Utf16()), true),
            RawEntry(luaTgi, "function main()\n    return 42\nend\n".toByteArray(StandardCharsets.UTF_8)),
        )
        ScDbpfFileObject.`MODULE$`.write(
            CollectionConverters.asScala(entries),
            packagePath.toFile(),
            Option.empty(),
            Option.empty(),
            io.github.memo33.scdbpf.`package`.strategy().throwExceptions(),
        )

        val adapter = ScdbpfAdapter()
        val listResult = adapter.listEntries(ListEntriesRequest(path = packagePath.toString()))
        assertEquals(4, listResult.entryCount)
        assertEquals(4, listResult.entries.size)
        assertTrue(listResult.entries.first().compressed != null)

        val originalBytes = java.nio.file.Files.readAllBytes(packagePath)
        assertFailsWith<java.nio.file.FileAlreadyExistsException> {
            adapter.exportExemplarText(ExportExemplarTextRequest(
                packagePath.toString(), Tgi(0x6534284AL, 0L, 0x12345678L), packagePath.toString(),
            ))
        }
        kotlin.test.assertContentEquals(originalBytes, java.nio.file.Files.readAllBytes(packagePath))

        val filteredListResult = adapter.listEntries(
            ListEntriesRequest(
                path = packagePath.toString(),
                kindFilter = com.github.caspervg.dbpfmcp.core.KnownEntryKind.EXEMPLAR,
                labelContains = "Exemplar",
            )
        )
        assertEquals(1, filteredListResult.entries.size)

        val exemplarResult = adapter.readExemplar(
            ReadExemplarRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x6534284AL, 0L, 0x12345678L),
            )
        )
        assertEquals("Spike Exemplar", exemplarResult.exemplarName)
        assertEquals(3, exemplarResult.properties.size)
        assertFalse(exemplarResult.properties.none { it.name == "Exemplar Name" })
        assertTrue(exemplarResult.properties.all { it.expectedType != null })
        assertEquals("exemplarType", exemplarResult.properties.first { it.id == 0x10L }.semanticType)

        val resolvedExemplarResult = adapter.readExemplar(
            ReadExemplarRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x6534284AL, 0L, 0x12345678L),
                resolveParent = true,
            )
        )
        assertEquals(Tgi(0x05342861L, 0L, 0x12345679L), resolvedExemplarResult.parentCohort)
        assertEquals(1, resolvedExemplarResult.parentChain.size)
        assertEquals("Spike Exemplar", resolvedExemplarResult.parentChain.first().name)
        assertTrue(resolvedExemplarResult.parentChain.first().resolved)

        val rawResult = adapter.readRawEntry(
            ReadRawEntryRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x6534284AL, 0L, 0x12345678L),
                maxBytes = 32,
            )
        )
        assertEquals(64, rawResult.payloadHexPreview.length)
        assertTrue(rawResult.payloadBase64.isNotBlank())
        assertTrue(rawResult.size > 0)

        val cohortResult = adapter.readCohort(
            ReadCohortRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x05342861L, 0L, 0x12345679L),
            )
        )
        assertEquals("Spike Exemplar", cohortResult.cohortName)
        assertEquals(3, cohortResult.properties.size)

        val ltextResult = adapter.readLText(
            ReadLTextRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x2026960BL, 0L, 0x1234567AL),
            )
        )
        assertEquals("Hello LTEXT", ltextResult.text)
        assertEquals(11, ltextResult.length)

        val luaResult = adapter.readLua(
            ReadLuaRequest(
                path = packagePath.toString(),
                tgi = Tgi(0xCA63E2A3L, 0x4A5E8EF6L, 0x1234567BL),
            )
        )
        assertTrue(luaResult.text.contains("return 42"))
        assertEquals(3, luaResult.lineCount)

        val exemplarExplanation = adapter.explainEntry(
            ExplainEntryRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x6534284AL, 0L, 0x12345678L),
            )
        )
        assertEquals(com.github.caspervg.dbpfmcp.core.KnownEntryKind.EXEMPLAR, exemplarExplanation.kind)
        assertTrue(exemplarExplanation.summary.contains("Spike Exemplar"))
        assertTrue(exemplarExplanation.importantFields.any { it.name == "objectClass" && it.value == "Network" })
        assertTrue(exemplarExplanation.relationships.any { it.kind == "parentCohort" })

        val ltextExplanation = adapter.explainEntry(
            ExplainEntryRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x2026960BL, 0L, 0x1234567AL),
            )
        )
        assertEquals(com.github.caspervg.dbpfmcp.core.KnownEntryKind.LTEXT, ltextExplanation.kind)
        assertTrue(ltextExplanation.importantFields.any { it.name == "preview" && it.value == "Hello LTEXT" })

        val luaExplanation = adapter.explainEntry(
            ExplainEntryRequest(
                path = packagePath.toString(),
                tgi = Tgi(0xCA63E2A3L, 0x4A5E8EF6L, 0x1234567BL),
            )
        )
        assertEquals(KnownEntryKind.LUA, luaExplanation.kind)
        assertTrue(luaExplanation.suggestedNextTools.contains("write_lua_entry"))

        val propertyDescription = adapter.describeProperty(
            com.github.caspervg.dbpfmcp.core.DescribePropertyRequest(0x20)
        )
        assertEquals("Exemplar Name", propertyDescription.name)

        val lotSize = adapter.findProperties(com.github.caspervg.dbpfmcp.core.FindPropertiesRequest("lotconfig SIZE"))
        assertEquals(listOf(0x88EDC790L), lotSize.properties.filter { it.name == "LotConfigPropertySize" }.map { it.id })
        assertEquals(lotSize.total, lotSize.properties.size)
        assertEquals(2, adapter.findProperties(com.github.caspervg.dbpfmcp.core.FindPropertiesRequest("", limit = 2)).properties.size)

        val packageSummary = adapter.summarizePackage(SummarizePackageRequest(path = packagePath.toString()))
        assertEquals(4, packageSummary.entryCount)
        assertEquals(true, packageSummary.countsByKind.any { it.kind == com.github.caspervg.dbpfmcp.core.KnownEntryKind.EXEMPLAR && it.count == 1 })
        assertEquals(true, packageSummary.countsByKind.any { it.kind == KnownEntryKind.LUA && it.count == 1 })

        val packageInspection = adapter.inspectPackage(
            InspectPackageRequest(
                path = packagePath.toString(),
                maxNotableEntries = 10,
                maxObjectHints = 10,
            )
        )
        assertEquals(4, packageInspection.entryCount)
        assertTrue(packageInspection.notableEntries.any { it.kind == com.github.caspervg.dbpfmcp.core.KnownEntryKind.EXEMPLAR })
        assertTrue(packageInspection.notableEntries.any { it.kind == KnownEntryKind.LUA })
        assertTrue(packageInspection.sc4ObjectHints.any { it.name == "Spike Exemplar" && it.exemplarType == "Network" })
        assertTrue(packageInspection.recommendedNextTools.contains("read_exemplar"))

        val decodedProperty = adapter.decodePropertyValue(
            DecodePropertyValueRequest(
                id = 0x00000010L,
                values = listOf(kotlinx.serialization.json.JsonPrimitive("0x0000000B")),
            )
        )
        assertEquals("Exemplar Type", decodedProperty.property.name)
        assertEquals("Network", decodedProperty.values.first().label)

        val qfsStream = byteArrayOf(9, 0, 0, 0, 0x10, 0xFB.toByte(), 0, 0, 3, 0xFF.toByte()) +
            "SC4".encodeToByteArray()
        val qfsDecoded = adapter.decodeQfs(
            DecodeQfsRequest(
                payloadBase64 = Base64.getEncoder().encodeToString(qfsStream),
                maxBytes = 16,
            )
        )
        assertEquals(3, qfsDecoded.decodedSize)
        assertTrue(qfsDecoded.hasDbpfSizePrefix)
        assertEquals("SC4", qfsDecoded.utf8Preview)

        val exemplarText = adapter.readExemplarText(
            ReadExemplarTextRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x6534284AL, 0L, 0x12345678L),
            )
        )
        assertTrue(exemplarText.text.startsWith("EQZT1###"))
        assertTrue(exemplarText.text.contains("0x00000010:{\"Exemplar Type\"}=Uint32:0:{0x0000000B}"))
        val reparsedExemplar = parseTextExemplar(exemplarText.text, exemplarTgi)
        assertFalse(reparsedExemplar.isCohort())
        assertEquals(3, CollectionConverters.asJava(reparsedExemplar.properties()).size)

        val cohortText = adapter.readCohortText(
            ReadCohortTextRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x05342861L, 0L, 0x12345679L),
            )
        )
        assertTrue(cohortText.text.startsWith("CQZT1###"))
        val reparsedCohort = parseTextExemplar(cohortText.text, cohortTgi)
        assertTrue(reparsedCohort.isCohort())

        val exemplarTextPath = tempDir.resolve("exports/spike.exemplar.txt")
        val exemplarExport = adapter.exportExemplarText(
            ExportExemplarTextRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x6534284AL, 0L, 0x12345678L),
                outputPath = exemplarTextPath.toString(),
            )
        )
        assertTrue(exemplarExport.bytesWritten > 0)
        assertTrue(java.nio.file.Files.readString(exemplarTextPath).startsWith("EQZT1###"))

        val cohortTextPath = tempDir.resolve("exports/spike.cohort.txt")
        val cohortExport = adapter.exportCohortText(
            ExportCohortTextRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x05342861L, 0L, 0x12345679L),
                outputPath = cohortTextPath.toString(),
            )
        )
        assertTrue(cohortExport.bytesWritten > 0)
        assertTrue(java.nio.file.Files.readString(cohortTextPath).startsWith("CQZT1###"))

        val luaTextPath = tempDir.resolve("exports/script.lua")
        val luaExport = adapter.exportLuaText(
            ExportLuaTextRequest(
                path = packagePath.toString(),
                tgi = Tgi(0xCA63E2A3L, 0x4A5E8EF6L, 0x1234567BL),
                outputPath = luaTextPath.toString(),
            )
        )
        assertTrue(luaExport.bytesWritten > 0)
        assertTrue(java.nio.file.Files.readString(luaTextPath).contains("return 42"))

        val writtenPackagePath = tempDir.resolve("fixture-written.dat")
        val writeResult = adapter.writeLuaEntry(
            WriteLuaEntryRequest(
                outputPath = writtenPackagePath.toString(),
                tgi = Tgi(0xCA63E2A3L, 0x4A5E8EF6L, 0x1234567BL),
                text = "function main()\n    return 99\nend\n",
            )
        )
        assertEquals(1, writeResult.entryCount)
        val updatedLua = adapter.readLua(
            ReadLuaRequest(
                path = writtenPackagePath.toString(),
                tgi = Tgi(0xCA63E2A3L, 0x4A5E8EF6L, 0x1234567BL),
            )
        )
        assertTrue(updatedLua.text.contains("return 99"))
    }

    @Test
    fun `exports sc4paths text json and fsh png`() {
        val packagePath = tempDir.resolve("assets.dat")
        val sc4PathsTgi = ScTgi.apply(0x296678F7, 0x69668828, 0x03001A00)
        val fshTgi = ScTgi.apply(0x7AB50E44, 0x1ABE787D, 0x00000001)
        val sc4PathsText = """
            SC4PATHS
            1.1
            1
            1
            0
            -- Car_3_1
            1
            0
            3
            1
            2
            0.0,-8.0,0.0
            0.0,8.0,0.0
            -- Stop_Car_3_255
            1
            1
            0
            3
            255
            0.0,-7.0,0.0
        """.trimIndent().replace("\n", "\r\n")
        val entries = listOf(
            RawEntry(sc4PathsTgi, sc4PathsText.toByteArray(StandardCharsets.US_ASCII)),
            RawEntry(fshTgi, tinyFshA8R8G8B8()),
        )
        ScDbpfFileObject.`MODULE$`.write(
            CollectionConverters.asScala(entries),
            packagePath.toFile(),
            Option.empty(),
            Option.empty(),
            io.github.memo33.scdbpf.`package`.strategy().throwExceptions(),
        )

        val adapter = ScdbpfAdapter()
        val sc4Paths = adapter.readSC4Paths(
            com.github.caspervg.dbpfmcp.core.ReadSC4PathsRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x296678F7L, 0x69668828L, 0x03001A00L),
            )
        )
        assertEquals(1, sc4Paths.pathCount)
        assertEquals(1, sc4Paths.stopPathCount)

        val textModel = adapter.readSC4PathsText(
            com.github.caspervg.dbpfmcp.core.ReadSC4PathsRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x296678F7L, 0x69668828L, 0x03001A00L),
            )
        )
        assertTrue(textModel.text.startsWith("SC4PATHS"))

        val sc4PathsTextPath = tempDir.resolve("exports/path.sc4paths.txt")
        val textExport = adapter.exportSC4PathsText(
            ExportSC4PathsTextRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x296678F7L, 0x69668828L, 0x03001A00L),
                outputPath = sc4PathsTextPath.toString(),
            )
        )
        assertTrue(textExport.bytesWritten > 0)
        assertTrue(java.nio.file.Files.readString(sc4PathsTextPath).startsWith("SC4PATHS"))

        val sc4PathsJsonPath = tempDir.resolve("exports/path.sc4paths.json")
        val jsonExport = adapter.exportSC4PathsJson(
            ExportSC4PathsJsonRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x296678F7L, 0x69668828L, 0x03001A00L),
                outputPath = sc4PathsJsonPath.toString(),
            )
        )
        assertTrue(jsonExport.bytesWritten > 0)
        assertTrue(java.nio.file.Files.readString(sc4PathsJsonPath).contains("\"pathCount\""))

        val pngPath = tempDir.resolve("exports/texture.png")
        val pngExport = adapter.exportFshPng(
            ExportFshPngRequest(
                path = packagePath.toString(),
                tgi = Tgi(0x7AB50E44L, 0x1ABE787DL, 0x00000001L),
                outputPath = pngPath.toString(),
            )
        )
        assertTrue(pngExport.bytesWritten > 0)
        val pngBytes = java.nio.file.Files.readAllBytes(pngPath)
        assertEquals(0x89.toByte(), pngBytes[0])
        assertEquals('P'.code.toByte(), pngBytes[1])
        assertEquals('N'.code.toByte(), pngBytes[2])
        assertEquals('G'.code.toByte(), pngBytes[3])
    }

    @Test
    fun `indexes plugin folder and searches without reparsing caller path`() {
        val pluginsRoot = tempDir.resolve("Plugins")
        java.nio.file.Files.createDirectories(pluginsRoot)
        val packagePath = pluginsRoot.resolve("network-piece.dat")
        val exemplarTgi = ScTgi.apply(0x6534284A, 0x00000000, 0x87654321.toInt())
        val props = CollectionConverters.asScala(
            listOf<Tuple2<UInt, DbpfProperty.PropertyList<*>>>(
                Tuple2(UInt(0x20), createProperty("Indexed Network Piece")),
                Tuple2(UInt(0x10), createProperty(UInt(0x0B))),
            ),
        ) as IterableOnce<Tuple2<UInt, DbpfProperty.PropertyList<*>>>
        val exemplar = ScExemplarObject.`MODULE$`.apply(ScTgi.Blank(), false, props)
        ScDbpfFileObject.`MODULE$`.write(
            CollectionConverters.asScala(listOf(BufferedEntry.apply(exemplarTgi, exemplar, true))),
            packagePath.toFile(),
            Option.empty(),
            Option.empty(),
            io.github.memo33.scdbpf.`package`.strategy().throwExceptions(),
        )

        val adapter = ScdbpfAdapter()
        val index = adapter.indexPlugins(IndexPluginsRequest(rootPath = pluginsRoot.toString()))
        assertEquals(1, index.fileCount)
        assertEquals(1, index.entryCount)
        assertEquals(0, index.skippedFileCount)

        val status = adapter.indexStatus(IndexStatusRequest(rootPath = pluginsRoot.toString()))
        assertTrue(status.exists)
        assertEquals(1, status.fileCount)
        assertEquals(1, status.entryCount)
        assertEquals(0, status.staleIndexedFileCount)

        val nameSearch = adapter.searchIndex(
            SearchIndexRequest(
                rootPath = pluginsRoot.toString(),
                query = "indexed network",
            )
        )
        assertEquals(1, nameSearch.totalMatches)
        assertEquals("Indexed Network Piece", nameSearch.matches.first().exemplarName)

        val filteredSearch = adapter.searchIndex(
            SearchIndexRequest(
                rootPath = pluginsRoot.toString(),
                kindFilter = KnownEntryKind.EXEMPLAR,
                objectClass = "Network",
                propertyId = 0x20L,
            )
        )
        assertEquals(1, filteredSearch.totalMatches)
        assertEquals(Tgi(0x6534284AL, 0L, 0x87654321L), filteredSearch.matches.first().tgi)
    }

    @Test
    fun `entry not found names the TGI in hex and the indexed packages that have it`() {
        val pluginsRoot = tempDir.resolve("Plugins")
        java.nio.file.Files.createDirectories(pluginsRoot)
        fun writePackage(name: String, instance: Int): Path {
            val path = pluginsRoot.resolve(name)
            val props = CollectionConverters.asScala(
                listOf<Tuple2<UInt, DbpfProperty.PropertyList<*>>>(Tuple2(UInt(0x20), createProperty(name))),
            ) as IterableOnce<Tuple2<UInt, DbpfProperty.PropertyList<*>>>
            val exemplar = ScExemplarObject.`MODULE$`.apply(ScTgi.Blank(), false, props)
            ScDbpfFileObject.`MODULE$`.write(
                CollectionConverters.asScala(listOf(BufferedEntry.apply(ScTgi.apply(0x6534284A, 0x0843A0E0, instance), exemplar, true))),
                path.toFile(),
                Option.empty(),
                Option.empty(),
                io.github.memo33.scdbpf.`package`.strategy().throwExceptions(),
            )
            return path
        }
        val holder = writePackage("holder.dat", 0x00000001)
        val other = writePackage("other.dat", 0x00000002)
        val adapter = ScdbpfAdapter()
        val wanted = Tgi(0x6534284AL, 0x0843A0E0L, 0x00000001L)

        val withoutIndex = assertFailsWith<PackageError> {
            adapter.readExemplar(ReadExemplarRequest(path = other.toString(), tgi = wanted))
        }
        assertTrue(withoutIndex.message!!.startsWith("Entry 6534284A-0843A0E0-00000001 is not in "), withoutIndex.message)

        adapter.indexPlugins(IndexPluginsRequest(rootPath = pluginsRoot.toString()))
        val withIndex = assertFailsWith<PackageError> {
            adapter.readExemplar(ReadExemplarRequest(path = other.toString(), tgi = wanted))
        }
        assertTrue(withIndex.message!!.contains("has it in: ${holder.toAbsolutePath()}"), withIndex.message)
    }

    @Test
    fun `patches one exemplar property and keeps the rest`() {
        val sourcePath = tempDir.resolve("source.dat")
        val outputPath = tempDir.resolve("override.dat")
        val adapter = ScdbpfAdapter()
        val cohortTgi = Tgi(0x05342861L, 0L, 0x22222222L)
        val exemplarTgi = Tgi(0x6534284AL, 0L, 0x11111111L)
        fun prop(id: Long, type: String, vararg values: kotlinx.serialization.json.JsonElement) =
            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(id = id, type = type, values = values.toList())
        adapter.writeExemplars(
            com.github.caspervg.dbpfmcp.core.WriteExemplarsRequest(
                outputPath = sourcePath.toString(),
                entries = listOf(
                    com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                        tgi = exemplarTgi,
                        parentCohort = cohortTgi,
                        properties = listOf(
                            prop(0x20L, "String", JsonPrimitive("Original")),
                            prop(0x10L, "Uint32", JsonPrimitive(2)),
                            prop(0x27812820L, "Uint32", JsonPrimitive(1), JsonPrimitive(2), JsonPrimitive(3)),
                            prop(0x8A2602B8L, "Uint32", JsonPrimitive(7)),
                        ),
                    ),
                ),
            ),
        )

        val result = adapter.patchExemplar(
            com.github.caspervg.dbpfmcp.core.PatchExemplarRequest(
                sourcePath = sourcePath.toString(),
                tgi = exemplarTgi,
                outputPath = outputPath.toString(),
                set = listOf(
                    com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(id = 0x20L, values = listOf(JsonPrimitive("Patched"))),
                    prop(0xAA1DD396L, "Uint32", JsonPrimitive(5)),
                ),
                remove = listOf(0x8A2602B8L),
            ),
        )
        assertEquals(exemplarTgi, result.outputTgi)
        assertEquals(listOf(0x20L to "changed", 0x8A2602B8L to "removed", 0xAA1DD396L to "added"), result.changes.map { it.id to it.change })
        assertEquals(2, result.unchangedPropertyCount)

        val before = adapter.readExemplar(ReadExemplarRequest(path = sourcePath.toString(), tgi = exemplarTgi))
        val after = adapter.readExemplar(ReadExemplarRequest(path = outputPath.toString(), tgi = exemplarTgi))
        assertEquals(cohortTgi, after.parentCohort)
        val byId = after.properties.associateBy { it.id }
        assertEquals("Patched", byId.getValue(0x20L).values.single().jsonPrimitive.content)
        assertEquals("String", byId.getValue(0x20L).valueType)
        assertFalse(0x8A2602B8L in byId)
        for (id in listOf(0x10L, 0x27812820L)) {
            val old = before.properties.single { it.id == id }
            assertEquals(old.valueType, byId.getValue(id).valueType)
            assertEquals(old.values, byId.getValue(id).values)
        }

        assertFailsWith<InputError> {
            adapter.patchExemplar(
                com.github.caspervg.dbpfmcp.core.PatchExemplarRequest(
                    sourcePath = sourcePath.toString(),
                    tgi = exemplarTgi,
                    outputPath = outputPath.toString(),
                    set = listOf(prop(0x10L, "Uint32", JsonPrimitive(1))),
                    remove = listOf(0x10L),
                    overwrite = true,
                ),
            )
        }
    }

    @Test
    fun `writes new exemplars and cohort to a fresh dat file`() {
        val outputPath = tempDir.resolve("written.dat")
        val adapter = ScdbpfAdapter()

        val cohortTgi = Tgi(0x05342861L, 0L, 0x22222222L)
        val exemplarTgi = Tgi(0x6534284AL, 0L, 0x11111111L)

        val result = adapter.writeExemplars(
            com.github.caspervg.dbpfmcp.core.WriteExemplarsRequest(
                outputPath = outputPath.toString(),
                entries = listOf(
                    com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                        tgi = cohortTgi,
                        isCohort = true,
                        properties = listOf(
                            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                id = 0x20L,
                                type = "String",
                                values = listOf(kotlinx.serialization.json.JsonPrimitive("Written Cohort")),
                            ),
                        ),
                    ),
                    com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                        tgi = exemplarTgi,
                        isCohort = false,
                        parentCohort = cohortTgi,
                        properties = listOf(
                            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                id = 0x20L,
                                type = "String",
                                values = listOf(kotlinx.serialization.json.JsonPrimitive("Written Exemplar")),
                            ),
                            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                id = 0x27812820L,
                                type = "Uint32",
                                values = listOf(
                                    kotlinx.serialization.json.JsonPrimitive(1),
                                    kotlinx.serialization.json.JsonPrimitive(2),
                                    kotlinx.serialization.json.JsonPrimitive(3),
                                ),
                            ),
                            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                id = 0x10L,
                                type = "Uint8",
                                values = listOf(kotlinx.serialization.json.JsonPrimitive(0x0B)),
                            ),
                        ),
                    ),
                ),
            ),
        )

        assertEquals(2, result.entryCount)
        assertTrue(java.nio.file.Files.exists(outputPath))

        val listResult = adapter.listEntries(ListEntriesRequest(path = outputPath.toString()))
        assertEquals(2, listResult.entryCount)

        val exemplarResult = adapter.readExemplar(ReadExemplarRequest(path = outputPath.toString(), tgi = exemplarTgi))
        assertEquals(cohortTgi, exemplarResult.parentCohort)
        assertEquals("Written Exemplar", exemplarResult.exemplarName)
        val multiProp = exemplarResult.properties.first { it.id == 0x27812820L }
        assertEquals(3, multiProp.values.size)
        assertEquals(listOf(kotlinx.serialization.json.JsonPrimitive(11L)), exemplarResult.properties.first { it.id == 0x10L }.values)

        val cohortResult = adapter.readCohort(ReadCohortRequest(path = outputPath.toString(), tgi = cohortTgi))
        assertEquals("Written Cohort", cohortResult.cohortName)

        assertFailsWith<InputError> {
            adapter.writeExemplars(
                com.github.caspervg.dbpfmcp.core.WriteExemplarsRequest(
                    outputPath = outputPath.toString(),
                    entries = listOf(
                        com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                            tgi = exemplarTgi,
                            properties = listOf(
                                com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                    id = 0x20L,
                                    type = "String",
                                    values = listOf(kotlinx.serialization.json.JsonPrimitive("x")),
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }
    }

    @Test
    fun `merges patched entries into an existing dat and infers or flags property types`() {
        val outputPath = tempDir.resolve("merged.dat")
        val adapter = ScdbpfAdapter()

        val cohortTgi = Tgi(0x05342861L, 0L, 0x33333333L)
        val exemplarATgi = Tgi(0x6534284AL, 0L, 0xAAAAAAAAL.toLong())
        val exemplarBTgi = Tgi(0x6534284AL, 0L, 0xBBBBBBBBL.toLong())

        adapter.writeExemplars(
            com.github.caspervg.dbpfmcp.core.WriteExemplarsRequest(
                outputPath = outputPath.toString(),
                entries = listOf(
                    com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                        tgi = cohortTgi,
                        isCohort = true,
                        properties = listOf(
                            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                id = 0x20L,
                                type = "String",
                                values = listOf(kotlinx.serialization.json.JsonPrimitive("Base Cohort")),
                            ),
                        ),
                    ),
                    com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                        tgi = exemplarATgi,
                        properties = listOf(
                            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                id = 0x20L,
                                type = "String",
                                values = listOf(kotlinx.serialization.json.JsonPrimitive("Original A")),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val mergeResult = adapter.writeExemplars(
            com.github.caspervg.dbpfmcp.core.WriteExemplarsRequest(
                outputPath = outputPath.toString(),
                merge = true,
                entries = listOf(
                    com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                        tgi = exemplarATgi,
                        properties = listOf(
                            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                id = 0x20L,
                                type = "String",
                                values = listOf(kotlinx.serialization.json.JsonPrimitive("Replaced A")),
                            ),
                        ),
                    ),
                    com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                        tgi = exemplarBTgi,
                        parentCohort = cohortTgi,
                        properties = listOf(
                            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                id = 0x20L,
                                type = "String",
                                values = listOf(kotlinx.serialization.json.JsonPrimitive("New B")),
                            ),
                            // type omitted: 0x10 (Exemplar Type) is Uint32 in the bundled registry
                            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                id = 0x10L,
                                values = listOf(kotlinx.serialization.json.JsonPrimitive(0x0B)),
                            ),
                            // declared type deliberately mismatches the registry's Uint32 to prove the override works
                            com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                id = 0x27812820L,
                                type = "Tgi",
                                values = listOf(
                                    kotlinx.serialization.json.JsonArray(
                                        listOf(
                                            kotlinx.serialization.json.JsonPrimitive("0x6534284A"),
                                            kotlinx.serialization.json.JsonPrimitive(0),
                                            kotlinx.serialization.json.JsonPrimitive(0x99999999L),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        assertEquals(3, mergeResult.entryCount)
        assertTrue(mergeResult.warnings.any { it.contains("inferred as Uint32") })
        assertTrue(mergeResult.warnings.any { it.contains("does not match registry type") })

        val listResult = adapter.listEntries(ListEntriesRequest(path = outputPath.toString()))
        assertEquals(3, listResult.entryCount)

        val exemplarA = adapter.readExemplar(ReadExemplarRequest(path = outputPath.toString(), tgi = exemplarATgi))
        assertEquals("Replaced A", exemplarA.exemplarName)

        val exemplarB = adapter.readExemplar(ReadExemplarRequest(path = outputPath.toString(), tgi = exemplarBTgi))
        assertEquals(cohortTgi, exemplarB.parentCohort)
        assertEquals("New B", exemplarB.exemplarName)
        val tgiProp = exemplarB.properties.first { it.id == 0x27812820L }
        assertEquals(3, tgiProp.values.size)

        val cohort = adapter.readCohort(ReadCohortRequest(path = outputPath.toString(), tgi = cohortTgi))
        assertEquals("Base Cohort", cohort.cohortName)

        assertFailsWith<InputError> {
            adapter.writeExemplars(
                com.github.caspervg.dbpfmcp.core.WriteExemplarsRequest(
                    outputPath = tempDir.resolve("rejected.dat").toString(),
                    entries = listOf(
                        com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                            tgi = exemplarBTgi,
                            properties = listOf(
                                com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                    id = 0x27812821L,
                                    type = "Uint8",
                                    values = listOf(kotlinx.serialization.json.JsonPrimitive(300)),
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        assertFailsWith<InputError> {
            adapter.writeExemplars(
                com.github.caspervg.dbpfmcp.core.WriteExemplarsRequest(
                    outputPath = tempDir.resolve("rejected2.dat").toString(),
                    entries = listOf(
                        com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                            tgi = exemplarATgi,
                            properties = listOf(
                                com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                    id = 0x20L,
                                    type = "String",
                                    values = listOf(kotlinx.serialization.json.JsonPrimitive("dup")),
                                ),
                            ),
                        ),
                        com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry(
                            tgi = exemplarATgi,
                            properties = listOf(
                                com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput(
                                    id = 0x20L,
                                    type = "String",
                                    values = listOf(kotlinx.serialization.json.JsonPrimitive("dup2")),
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }
    }

    @Test
    fun `writes and merges LTEXT entries`() {
        val outputPath = tempDir.resolve("ltext.dat")
        val adapter = ScdbpfAdapter()
        val tgi = Tgi(0x2026960BL, 0L, 0x44444444L)

        val createResult = adapter.writeLText(
            com.github.caspervg.dbpfmcp.core.WriteLTextRequest(
                outputPath = outputPath.toString(),
                entries = listOf(
                    com.github.caspervg.dbpfmcp.core.LTextWriteEntry(tgi = tgi, text = "Original tooltip"),
                ),
            ),
        )
        assertEquals(1, createResult.entryCount)

        val readBack = adapter.readLText(ReadLTextRequest(path = outputPath.toString(), tgi = tgi))
        assertEquals("Original tooltip", readBack.text)

        val secondTgi = Tgi(0x2026960BL, 0L, 0x55555555L)
        val mergeResult = adapter.writeLText(
            com.github.caspervg.dbpfmcp.core.WriteLTextRequest(
                outputPath = outputPath.toString(),
                merge = true,
                entries = listOf(
                    com.github.caspervg.dbpfmcp.core.LTextWriteEntry(tgi = tgi, text = "Replaced tooltip"),
                    com.github.caspervg.dbpfmcp.core.LTextWriteEntry(tgi = secondTgi, text = "New tooltip"),
                ),
            ),
        )
        assertEquals(2, mergeResult.entryCount)
        assertEquals(
            "Replaced tooltip",
            adapter.readLText(ReadLTextRequest(path = outputPath.toString(), tgi = tgi)).text,
        )
        assertEquals(
            "New tooltip",
            adapter.readLText(ReadLTextRequest(path = outputPath.toString(), tgi = secondTgi)).text,
        )
    }

    @Test
    fun `writes FSH entries from PNG and reads them back as images`() {
        val outputPath = tempDir.resolve("fsh.dat")
        val adapter = ScdbpfAdapter()
        val tgi = Tgi(0x7AB50E44L, 0x1ABE787DL, 0x00000042L)

        val basePng = solidColorPngBase64(8, 8, 0xFFAA5533.toInt())
        val mipPng = solidColorPngBase64(4, 4, 0xFFAA5533.toInt())

        val result = adapter.writeFsh(
            com.github.caspervg.dbpfmcp.core.WriteFshRequest(
                outputPath = outputPath.toString(),
                entries = listOf(
                    com.github.caspervg.dbpfmcp.core.FshWriteEntry(
                        tgi = tgi,
                        elements = listOf(
                            com.github.caspervg.dbpfmcp.core.FshElementInput(
                                format = "A8R8G8B8",
                                label = "TestSwatch",
                                imagesPngBase64 = listOf(basePng, mipPng),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(1, result.entryCount)

        val fshModel = adapter.readFsh(ReadFshRequest(path = outputPath.toString(), tgi = tgi))
        assertEquals(1, fshModel.elementCount)
        assertEquals(2, fshModel.elements.first().imageCount)
        assertEquals(8, fshModel.elements.first().images[0].width)
        assertEquals(4, fshModel.elements.first().images[1].width)

        val image = adapter.readImageEntry(
            ReadImageEntryRequest(path = outputPath.toString(), tgi = tgi, elementIndex = 0, imageIndex = 0),
        )
        assertEquals(8, image.width)
        assertEquals(8, image.height)

        assertFailsWith<InputError> {
            adapter.writeFsh(
                com.github.caspervg.dbpfmcp.core.WriteFshRequest(
                    outputPath = tempDir.resolve("fsh-bad-mip.dat").toString(),
                    entries = listOf(
                        com.github.caspervg.dbpfmcp.core.FshWriteEntry(
                            tgi = tgi,
                            elements = listOf(
                                com.github.caspervg.dbpfmcp.core.FshElementInput(
                                    format = "A8R8G8B8",
                                    imagesPngBase64 = listOf(basePng, solidColorPngBase64(3, 3, 0xFFAA5533.toInt())),
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }

        assertFailsWith<InputError> {
            adapter.writeFsh(
                com.github.caspervg.dbpfmcp.core.WriteFshRequest(
                    outputPath = tempDir.resolve("fsh-bad-dxt.dat").toString(),
                    entries = listOf(
                        com.github.caspervg.dbpfmcp.core.FshWriteEntry(
                            tgi = tgi,
                            elements = listOf(
                                com.github.caspervg.dbpfmcp.core.FshElementInput(
                                    format = "Dxt1",
                                    imagesPngBase64 = listOf(solidColorPngBase64(5, 5, 0xFFAA5533.toInt())),
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }
    }

    @Test
    fun `writes a Dxt5 FSH with smooth alpha and reads the same alpha back`() {
        val outputPath = tempDir.resolve("fsh-dxt5.dat")
        val adapter = ScdbpfAdapter()
        val tgi = Tgi(0x7AB50E44L, 0x1ABE787DL, 0x00000043L)
        val ramp = java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until 16) for (x in 0 until 16) ramp.setRGB(x, y, ((x * 16 + 8) shl 24) or 0x336699)
        val bytes = java.io.ByteArrayOutputStream()
        javax.imageio.ImageIO.write(ramp, "png", bytes)

        adapter.writeFsh(
            com.github.caspervg.dbpfmcp.core.WriteFshRequest(
                outputPath = outputPath.toString(),
                entries = listOf(
                    com.github.caspervg.dbpfmcp.core.FshWriteEntry(
                        tgi = tgi,
                        elements = listOf(
                            com.github.caspervg.dbpfmcp.core.FshElementInput(
                                format = "Dxt5",
                                imagesPngBase64 = listOf(Base64.getEncoder().encodeToString(bytes.toByteArray())),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val image = adapter.readImageEntry(
            ReadImageEntryRequest(path = outputPath.toString(), tgi = tgi, elementIndex = 0, imageIndex = 0),
        )
        assertTrue(image.format.contains("DXT5", ignoreCase = true), image.format)
        val back = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(Base64.getDecoder().decode(image.payloadBase64)))
        for (y in 0 until 16) for (x in 0 until 16) {
            val alpha = back.getRGB(x, y) ushr 24
            // Dxt5 keeps 8 alpha levels per 4x4 block. Dxt3 rounds to steps of 17 and would be off by 7 or more here.
            assertTrue(kotlin.math.abs(alpha - (x * 16 + 8)) <= 4, "alpha at ($x,$y) is $alpha, expected ${x * 16 + 8}")
        }
    }

    @Test
    fun `writes and merges raw entries`() {
        val outputPath = tempDir.resolve("raw.dat")
        val adapter = ScdbpfAdapter()
        val tgi = Tgi(0xAA5C3144L, 0L, 0x77777777L)
        val payload = Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3, 4, 5))

        val result = adapter.writeRawEntries(
            com.github.caspervg.dbpfmcp.core.WriteRawEntriesRequest(
                outputPath = outputPath.toString(),
                entries = listOf(
                    com.github.caspervg.dbpfmcp.core.RawWriteEntry(tgi = tgi, payloadBase64 = payload),
                ),
            ),
        )
        assertEquals(1, result.entryCount)

        val raw = adapter.readRawEntry(ReadRawEntryRequest(path = outputPath.toString(), tgi = tgi))
        assertEquals(5, raw.size)
        assertEquals(payload, raw.payloadBase64)
    }

    private fun solidColorPngBase64(width: Int, height: Int, argb: Int): String {
        val image = java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) {
            for (x in 0 until width) {
                image.setRGB(x, y, argb)
            }
        }
        val bytes = java.io.ByteArrayOutputStream()
        javax.imageio.ImageIO.write(image, "png", bytes)
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    @Test
    fun `rejects package file and plugin folder path misuse`() {
        val adapter = ScdbpfAdapter()
        val pluginsRoot = tempDir.resolve("Plugins")
        java.nio.file.Files.createDirectories(pluginsRoot)

        val folderError = assertFailsWith<InputError> {
            adapter.inspectPackage(InspectPackageRequest(path = pluginsRoot.toString()))
        }
        assertTrue(folderError.message.orEmpty().contains("Use index_plugins"))

        val packagePath = tempDir.resolve("not-a-folder.dat")
        java.nio.file.Files.writeString(packagePath, "DBPF")
        val fileError = assertFailsWith<InputError> {
            adapter.indexPlugins(IndexPluginsRequest(rootPath = packagePath.toString()))
        }
        assertTrue(fileError.message.orEmpty().contains("directory"))
    }

    @Test
    fun `reads QFS compressed native PNG`() {
        val output = java.io.ByteArrayOutputStream()
        javax.imageio.ImageIO.write(java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_ARGB), "png", output)
        // Trailing bytes are legal to ignore when reading PNG and make QFS compression deterministic.
        val png = output.toByteArray() + ByteArray(4096)
        val path = tempDir.resolve("compressed-png.dat")
        val tgi = ScTgi.apply(0x856DDBAC.toInt(), 0, 1)
        ScDbpfFileObject.`MODULE$`.write(
            CollectionConverters.asScala(listOf(BufferedEntry.apply(tgi, RawType.apply(png), true))),
            path.toFile(), Option.empty(), Option.empty(),
            io.github.memo33.scdbpf.`package`.strategy().throwExceptions(),
        )
        val adapter = ScdbpfAdapter()
        assertEquals(true, adapter.listEntries(ListEntriesRequest(path.toString(), kindFilter = KnownEntryKind.PNG)).entries.single().compressed)
        val image = adapter.readImageEntry(com.github.caspervg.dbpfmcp.core.ReadImageEntryRequest(
            path.toString(), Tgi(0x856DDBACL, 0, 1),
        ))
        assertEquals(2, image.width)
        assertEquals(2, image.height)
        kotlin.test.assertContentEquals(png, java.util.Base64.getDecoder().decode(image.payloadBase64))
    }

    @Test
    fun `resource interpretation agrees across exemplar inspection and explanation`() {
        val path = tempDir.resolve("resource-keys.dat")
        val tgi = ScTgi.apply(0x6534284A, 0, 1)
        val exemplar = parseTextExemplar("""
            EQZT1###
            ParentCohort=Key:{0,0,0}
            PropCount=3
            0x27812820:{"RKT0"}=Uint32:3:{0x5AD0E817,0xBADB57F1,0x12340000}
            0x27812821:{"RKT1"}=Uint32:3:{0x5AD0E817,0xBADB57F1,0x98760000}
            0x27812840:{"Demand"}=Uint32:6:{0x1010,1,0x1020,2,0x1030,3}
        """.trimIndent(), tgi)
        ScDbpfFileObject.`MODULE$`.write(
            CollectionConverters.asScala(listOf(BufferedEntry.apply(tgi, exemplar, false))),
            path.toFile(), Option.empty(), Option.empty(),
            io.github.memo33.scdbpf.`package`.strategy().throwExceptions(),
        )
        val adapter = ScdbpfAdapter()
        val expected = listOf(Tgi(0x5AD0E817L, 0xBADB57F1L, 0x12340000L))
        val read = adapter.readExemplar(ReadExemplarRequest(path.toString(), Tgi(0x6534284AL, 0, 1)))
        assertEquals(null, read.properties.single { it.id == 0x27812840L }.semanticType)
        assertTrue(read.warnings.single().contains("takes precedence"))
        val inspected = adapter.inspectPackage(InspectPackageRequest(path.toString()))
        assertEquals(expected, inspected.sc4ObjectHints.single().resourceKeys)
        assertTrue(inspected.warnings.any { it.contains("takes precedence") })
        val explained = adapter.explainEntry(ExplainEntryRequest(path.toString(), Tgi(0x6534284AL, 0, 1)))
        assertEquals(expected, explained.relationships.filter { it.kind == "resourceKey" }.map { it.tgi })
    }

    @Test
    fun `bad property interpretation preserves exemplar and cohort raw values`() {
        val adapter = ScdbpfAdapter()
        for (isCohort in listOf(false, true)) {
            val type = if (isCohort) 0x05342861 else 0x6534284A
            val path = tempDir.resolve("mismatch-$isCohort.dat")
            val props = CollectionConverters.asScala(listOf(
                Tuple2(UInt(0x20), createProperty("Still readable")),
                Tuple2(UInt(0x27812844), createProperty(UInt(7))),
                Tuple2(UInt(0x27812810), createProperty(Float.NaN)),
            ))
            val exemplar = ScExemplarObject.`MODULE$`.apply(ScTgi.Blank(), isCohort, props)
            ScDbpfFileObject.`MODULE$`.write(
                CollectionConverters.asScala(listOf(BufferedEntry.apply(ScTgi.apply(type, 0, 1), exemplar, false))),
                path.toFile(), Option.empty(), Option.empty(),
                io.github.memo33.scdbpf.`package`.strategy().throwExceptions(),
            )
            val tgi = Tgi(type.toLong(), 0, 1)
            val properties = if (isCohort) adapter.readCohort(ReadCohortRequest(path.toString(), tgi)).properties
                else adapter.readExemplar(ReadExemplarRequest(path.toString(), tgi)).properties
            assertEquals(3, properties.size)
            val mismatched = properties.single { it.id == 0x27812844L }
            assertEquals(false, mismatched.typeMatchesExpected)
            assertEquals(7L, mismatched.decodedValues!!.single().decimal)
            assertNotNull(mismatched.decodeWarning)
            val nonfinite = properties.single { it.id == 0x27812810L }
            assertEquals(kotlinx.serialization.json.JsonPrimitive("NaN"), nonfinite.values.single())
            assertNotNull(nonfinite.decodeWarning)
            assertEquals("Still readable", adapter.inspectPackage(InspectPackageRequest(path.toString())).sc4ObjectHints.single().name)
        }
    }

    private fun createProperty(value: Any): DbpfProperty.PropertyList<*> {
        val valueTypeModule = Class.forName("io.github.memo33.scdbpf.DbpfProperty\$ValueType\$")
            .getField("MODULE$")
            .get(null)
        val methodName = when (value) {
            is String -> "String"
            is UInt -> "Uint32"
            is Float -> "Float32"
            else -> error("Unsupported fixture property value: ${value::class.qualifiedName}")
        }
        val valueType = valueTypeModule.javaClass.getMethod(methodName).invoke(valueTypeModule)
        val applyMethod = ScDbpfPropertyObject.`MODULE$`.javaClass.methods
            .first { method -> method.name == "apply" && method.parameterTypes.size == 2 && method.parameterTypes[0] == Any::class.java }
        return applyMethod.invoke(ScDbpfPropertyObject.`MODULE$`, value, valueType) as DbpfProperty.PropertyList<*>
    }

    private fun parseTextExemplar(text: String, tgi: ScTgi): Exemplar {
        val rawType = RawType.apply(text.toByteArray(StandardCharsets.US_ASCII))
        val entry = BufferedEntry.apply(tgi, rawType, false) as BufferedEntry<DbpfType>
        return (entry.convert(
            io.github.memo33.scdbpf.`package`.strategy().throwExceptions(),
            ScExemplarObject.`MODULE$`.converter(),
        ) as BufferedEntry<Exemplar>).content()
    }

    private fun tinyFshA8R8G8B8(): ByteArray {
        val bytes = ByteArray(0x2C)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(magic("SHPI"))
        buffer.putInt(bytes.size)
        buffer.putInt(1)
        buffer.putInt(magic("G264"))
        buffer.putInt(magic("BMP1"))
        buffer.putInt(0x18)
        buffer.put(0x7D.toByte())
        buffer.put(0x14)
        buffer.put(0)
        buffer.put(0)
        buffer.putShort(1)
        buffer.putShort(1)
        buffer.putShort(0)
        buffer.putShort(0)
        buffer.putShort(0)
        buffer.putShort(0)
        buffer.putInt(0xFFFF0000.toInt())
        return bytes
    }

    private fun magic(value: String): Int =
        value.encodeToByteArray().foldRight(0) { byte, acc -> (byte.toInt() and 0xFF) + 0x100 * acc }
}
