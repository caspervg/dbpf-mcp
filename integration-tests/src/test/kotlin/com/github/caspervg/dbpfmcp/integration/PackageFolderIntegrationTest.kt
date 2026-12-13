package com.github.caspervg.dbpfmcp.integration

import com.github.caspervg.dbpfmcp.backend.scdbpf.ScdbpfAdapter
import com.github.caspervg.dbpfmcp.core.BuildPackageFromFolderRequest
import com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput
import com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry
import com.github.caspervg.dbpfmcp.core.ExportPackageToFolderRequest
import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.LTextWriteEntry
import com.github.caspervg.dbpfmcp.core.ListEntriesRequest
import com.github.caspervg.dbpfmcp.core.RawWriteEntry
import com.github.caspervg.dbpfmcp.core.ReadCohortRequest
import com.github.caspervg.dbpfmcp.core.ReadExemplarRequest
import com.github.caspervg.dbpfmcp.core.ReadLTextRequest
import com.github.caspervg.dbpfmcp.core.ReadLuaRequest
import com.github.caspervg.dbpfmcp.core.ReadRawEntryRequest
import com.github.caspervg.dbpfmcp.core.Tgi
import com.github.caspervg.dbpfmcp.core.WriteExemplarsRequest
import com.github.caspervg.dbpfmcp.core.WriteLTextRequest
import com.github.caspervg.dbpfmcp.core.WriteRawEntriesRequest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.io.TempDir
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PackageFolderIntegrationTest {
    @TempDir
    lateinit var tempDir: Path

    private val adapter = ScdbpfAdapter()

    private val exemplarTgi = Tgi(0x6534284AL, 0xA9C2C209L, 0x97D76F6EL)
    private val rawExemplarTgi = Tgi(0x6534284AL, 0xA9C2C209L, 0x00000001L)
    private val cohortTgi = Tgi(0x05342861L, 0xB03697D1L, 0x6AB26737L)
    private val ltextTgi = Tgi(0x2026960BL, 0x6A231EAAL, 0x119E3854L)
    private val luaTgi = Tgi(0xCA63E2A3L, 0x4A5E8EF6L, 0x00000001L)
    private val pathTgi = Tgi(0x296678F7L, 0x69668828L, 0x00000002L)
    private val binaryTgi = Tgi(0x12345678L, 0L, 0x00000003L)
    private val binaryBytes = byteArrayOf(0, 1, 2, 0xFF.toByte())

    // Seen in real plugins: LTEXT as UTF-8 with a BOM and no LTEXT header, and a text exemplar of version ####.
    private val utf8LTextTgi = Tgi(0x2026960BL, 0x2A592FE0L, 0x0705EA62L)
    private val utf8LTextBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Plain text".toByteArray()
    private val oddExemplarTgi = Tgi(0x6534284AL, 0xC977C536L, 0x0C074618L)
    private val oddExemplarBytes =
        "EQZT####\nParentCohort=Key:{0x00000000,0x00000000,0x00000000}\nPropCount=0x00000000\n".toByteArray()

    @Test
    fun `exemplars with non-ASCII strings or NaN go out raw`() {
        // Binary exemplar with one property: id, value type, key type, one unused byte, then the value.
        fun binaryExemplar(valueType: Int, keyType: Int, value: ByteArray): ByteArray {
            val buffer = java.nio.ByteBuffer.allocate(8 + 16 + 9 + value.size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            buffer.put("EQZB1###".toByteArray()).putInt(0).putInt(0).putInt(0).putInt(1)
            buffer.putInt(0x20).putShort(valueType.toShort()).putShort(keyType.toShort()).put(0).put(value)
            return buffer.array()
        }
        val name = byteArrayOf(4, 0, 0, 0) + byteArrayOf('C'.code.toByte(), 'a'.code.toByte(), 'f'.code.toByte(), 0xE9.toByte())
        val nonAscii = Tgi(0x6534284AL, 0xA9C2C209L, 0x00000010L) to binaryExemplar(0x0C00, 0x80, name)
        val nan = Tgi(0x6534284AL, 0xA9C2C209L, 0x00000011L) to binaryExemplar(
            0x0900, 0x00, java.nio.ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putFloat(Float.NaN).array(),
        )
        val source = tempDir.resolve("odd.dat")
        adapter.writeRawEntries(
            WriteRawEntriesRequest(
                source.toString(),
                listOf(nonAscii, nan).map { (tgi, bytes) -> RawWriteEntry(tgi, Base64.getEncoder().encodeToString(bytes)) },
            ),
        )

        // Both decode as exemplars. Only the text form cannot hold them.
        listOf(nonAscii, nan).forEach { (tgi, _) ->
            val read = adapter.readExemplar(ReadExemplarRequest(source.toString(), tgi))
            assertEquals(listOf(0x20L), read.properties.map { it.id })
        }

        val folder = tempDir.resolve("odd")
        val export = adapter.exportPackageToFolder(ExportPackageToFolderRequest(source.toString(), folder.toString()))
        assertEquals(0, export.textExemplarCount, export.warnings.toString())
        assertEquals(2, export.rawCount)
        assertTrue(export.warnings.any { it.contains("6534284A-A9C2C209-00000010") && it.contains("6534284A-A9C2C209-00000011") })
        assertContentEquals(nonAscii.second, Files.readAllBytes(folder.resolve("Exemplar/Exemplar (0xA9C2C209-0x00000010).bin")))
        assertContentEquals(nan.second, Files.readAllBytes(folder.resolve("Exemplar/Exemplar (0xA9C2C209-0x00000011).bin")))
    }

    @Test
    fun `export then build gives the same entries`() {
        val source = writeFixturePackage()
        val folder = tempDir.resolve("src")

        val export = adapter.exportPackageToFolder(ExportPackageToFolderRequest(source.toString(), folder.toString()))
        assertEquals(9, export.entryCount)
        assertEquals(2, export.textExemplarCount)
        assertEquals(1, export.ltextCount)
        assertEquals(6, export.rawCount)
        assertTrue(export.warnings.any { it.contains("6534284A-A9C2C209-00000001") && it.contains("not converted") }, export.warnings.toString())

        val exemplarFile = folder.resolve("Exemplar/A_B_ C_ (0xA9C2C209-0x97D76F6E).txt")
        val exemplarText = Files.readString(exemplarFile)
        assertTrue(exemplarText.startsWith("EQZT1###"), exemplarText)
        assertTrue(exemplarText.contains("ParentCohort=Key:{0xF0000000,0x00000001,0x05342861}"), exemplarText)
        assertTrue(exemplarText.contains("=Sint32:0:{0xFFFFFFF6}"), exemplarText)
        val exemplarTgiFile = exemplarFile.resolveSibling(exemplarFile.fileName.toString() + ".TGI")
        assertEquals("6534284A\nA9C2C209\n97D76F6E\n", Files.readString(exemplarTgiFile))
        assertEquals("Line 1\r\nLine 2\n\n", Files.readString(folder.resolve("LTEXT/LTEXT (0x6A231EAA-0x119E3854).txt")))
        assertTrue(Files.isRegularFile(folder.resolve("Lua/Lua (0x4A5E8EF6-0x00000001).lua")))
        assertTrue(Files.isRegularFile(folder.resolve("SC4Path/SC4Path (0x69668828-0x00000002).txt")))
        assertTrue(Files.isRegularFile(folder.resolve("Type 0x12345678/Type 0x12345678 (0x00000000-0x00000003).bin")))
        assertTrue(Files.isRegularFile(folder.resolve("Exemplar/Exemplar (0xA9C2C209-0x00000001).bin")))
        assertTrue(Files.isRegularFile(folder.resolve("LTEXT/LTEXT (0x2A592FE0-0x0705EA62).utf8")))
        assertTrue(Files.isRegularFile(folder.resolve("Exemplar/Exemplar (0xC977C536-0x0C074618).txt")))

        val built = tempDir.resolve("built.dat")
        val build = adapter.buildPackageFromFolder(BuildPackageFromFolderRequest(folder.toString(), built.toString()))
        assertEquals(9, build.entryCount)
        assertEquals(2, build.exemplarCount)
        assertEquals(1, build.ltextCount)
        assertEquals(6, build.rawCount)
        assertEquals(emptyList(), build.warnings)

        assertEquals(tgis(source), tgis(built))
        listOf(exemplarTgi, rawExemplarTgi).forEach { tgi ->
            val before = adapter.readExemplar(ReadExemplarRequest(source.toString(), tgi))
            val after = adapter.readExemplar(ReadExemplarRequest(built.toString(), tgi))
            assertEquals(before.parentCohort, after.parentCohort)
            assertEquals(before.properties.map { it.id to it.values }, after.properties.map { it.id to it.values })
        }
        val cohortBefore = adapter.readCohort(ReadCohortRequest(source.toString(), cohortTgi))
        val cohortAfter = adapter.readCohort(ReadCohortRequest(built.toString(), cohortTgi))
        assertEquals(cohortBefore.properties.map { it.id to it.values }, cohortAfter.properties.map { it.id to it.values })
        assertEquals("Line 1\r\nLine 2\n", adapter.readLText(ReadLTextRequest(built.toString(), ltextTgi)).text)
        assertEquals("print('x')\n", adapter.readLua(ReadLuaRequest(built.toString(), luaTgi)).text)
        // read_raw_entry gives the stored bytes, so compare raw entries in a build without compression.
        val plain = tempDir.resolve("plain.dat")
        adapter.buildPackageFromFolder(BuildPackageFromFolderRequest(folder.toString(), plain.toString(), compressed = false))
        mapOf(binaryTgi to binaryBytes, utf8LTextTgi to utf8LTextBytes, oddExemplarTgi to oddExemplarBytes).forEach { (tgi, bytes) ->
            assertContentEquals(
                bytes,
                Base64.getDecoder().decode(adapter.readRawEntry(ReadRawEntryRequest(plain.toString(), tgi)).payloadBase64),
            )
        }

        val again = tempDir.resolve("again.dat")
        adapter.buildPackageFromFolder(BuildPackageFromFolderRequest(folder.toString(), again.toString()))
        assertContentEquals(Files.readAllBytes(built), Files.readAllBytes(again))
    }

    @Test
    fun `export into a folder that is not empty needs overwrite and reports stale entries`() {
        val source = writeFixturePackage()
        val folder = tempDir.resolve("src")
        val stale = folder.resolve("Exemplar/Old (0x00000000-0x00000009).txt")
        Files.createDirectories(stale.parent)
        Files.writeString(stale, "EQZT1###\nParentCohort=Key:{0x00000000,0x00000000,0x00000000}\nPropCount=0x00000000\n")
        Files.writeString(stale.resolveSibling(stale.fileName.toString() + ".TGI"), "6534284A\n00000000\n00000009\n")

        assertFailsWith<InputError> {
            adapter.exportPackageToFolder(ExportPackageToFolderRequest(source.toString(), folder.toString()))
        }
        val export = adapter.exportPackageToFolder(ExportPackageToFolderRequest(source.toString(), folder.toString(), overwrite = true))
        assertTrue(export.warnings.any { it.contains("Old (0x00000000-0x00000009).txt.TGI") }, export.warnings.toString())
    }

    @Test
    fun `builds a CAM style folder`() {
        val folder = tempDir.resolve("CAM_Ordinance")
        writeEntry(
            folder.resolve("Cohort/Patch - CPR Training (0xB03697D1-0x6AB26737).txt"),
            "05342861\nB03697D1\n6AB26737\n",
            """
            CQZT1###
            ParentCohort=Key:{0x00000000,0x00000000,0x00000000}
            PropCount=0x00000003
            0x0062E78A:{"Exemplar Patch Targets"}=Uint32:2:{0xA9C2C209,0x00D0723D}
            0x28EBBC36:{"Monthly Chance"}=Float32:0:{0.005}
            0x28EBBC37:{"Enactment Income"}=Sint32:0:{0xFFFFFFF6}
            """.trimIndent() + "\n",
        )
        writeEntry(
            folder.resolve("Exemplar/Ordinance - Paying Parking (0xA9C2C209-0x97D76F6E).txt"),
            "6534284A\nA9C2C209\n97D76F6E\n",
            """
            EQZT1###
            ParentCohort=Key:{0x00000000,0x00000000,0x00000000}
            PropCount=0x00000004
            0x00000010:{"Exemplar Type"}=Uint32:0:{0x0000000E}
            0x00000020:{"Exemplar Name"}=String:1:{"Ordinance - Paying Parking"}
            0x28EBBC37:{"Enactment Income"}=Sint32:0:{0xFFFFFF6A}
            0x28EBBC3C:{"Income Ordinance"}=Bool:0:{True}
            """.trimIndent() + "\n",
        )
        writeEntry(
            folder.resolve("LTEXT/LTEXT (0x6A231EAA-0x119E3854).txt"),
            "2026960B\n6A231EAA\n119E3854\n",
            "Effects :\r\n1.02 (+ 2%)\n",
        )

        Files.createDirectories(folder.resolve(".git"))
        Files.writeString(folder.resolve(".git/HEAD"), "ref: refs/heads/main\n")

        val built = tempDir.resolve("CAM_Ordinance.dat")
        val result = adapter.buildPackageFromFolder(BuildPackageFromFolderRequest(folder.toString(), built.toString()))
        assertEquals(3, result.entryCount)
        assertEquals(emptyList(), result.warnings)

        val exemplar = adapter.readExemplar(ReadExemplarRequest(built.toString(), exemplarTgi))
        assertEquals("Ordinance - Paying Parking", exemplar.exemplarName)
        assertEquals(listOf(JsonPrimitive(-150L)), exemplar.properties.first { it.id == 0x28EBBC37L }.values)
        val cohort = adapter.readCohort(ReadCohortRequest(built.toString(), cohortTgi))
        assertEquals(
            listOf(JsonPrimitive(0xA9C2C209L), JsonPrimitive(0x00D0723DL)),
            cohort.properties.first { it.id == 0x0062E78AL }.values,
        )
        assertEquals("Effects :\r\n1.02 (+ 2%)", adapter.readLText(ReadLTextRequest(built.toString(), ltextTgi)).text)
    }

    @Test
    fun `build reports bad folders`() {
        val folder = tempDir.resolve("bad")
        writeEntry(folder.resolve("Exemplar/A (0x00000000-0x00000001).txt"), "6534284A\n0\n1\n", "EQZT1###\nParentCohort=Key:{0,0,0}\nPropCount=1\nnonsense\n")
        val output = tempDir.resolve("bad.dat").toString()
        val parseError = assertFailsWith<InputError> {
            adapter.buildPackageFromFolder(BuildPackageFromFolderRequest(folder.toString(), output))
        }
        assertTrue(parseError.message!!.contains("A (0x00000000-0x00000001).txt"), parseError.message)

        Files.writeString(folder.resolve("Exemplar/A (0x00000000-0x00000001).txt"), "raw")
        writeEntry(folder.resolve("Exemplar/B (0x00000000-0x00000001).txt"), "6534284A\n0\n1\n", "raw")
        val duplicate = assertFailsWith<InputError> {
            adapter.buildPackageFromFolder(BuildPackageFromFolderRequest(folder.toString(), output))
        }
        assertTrue(duplicate.message!!.contains("is in two files"), duplicate.message)
    }

    private fun writeEntry(dataFile: Path, tgiText: String, content: String) {
        Files.createDirectories(dataFile.parent)
        Files.write(dataFile, content.toByteArray(StandardCharsets.UTF_8))
        Files.write(dataFile.resolveSibling(dataFile.fileName.toString() + ".TGI"), tgiText.toByteArray(StandardCharsets.US_ASCII))
    }

    private fun tgis(path: Path): Set<Tgi> =
        adapter.listEntries(ListEntriesRequest(path = path.toString())).entries.map { it.tgi }
            .filter { it.type != 0xE86B1EEFL }.toSet()

    private fun writeFixturePackage(): Path {
        val output = tempDir.resolve("source.dat")
        fun prop(id: Long, type: String, vararg values: Any) =
            ExemplarPropertyInput(id, type, values.map { value ->
                when (value) {
                    is String -> JsonPrimitive(value)
                    is Number -> JsonPrimitive(value)
                    else -> error("unsupported $value")
                }
            })
        adapter.writeExemplars(
            WriteExemplarsRequest(
                outputPath = output.toString(),
                entries = listOf(
                    ExemplarWriteEntry(
                        tgi = exemplarTgi,
                        parentCohort = Tgi(0x05342861L, 0xF0000000L, 1L),
                        properties = listOf(
                            prop(0x20, "String", "A/B: C?"),
                            prop(0xA92D9D7AL, "Uint32", 1),
                            prop(0x28EBBC37L, "Sint32", -10),
                            prop(0x28EBBC36L, "Float32", 0.0005),
                            prop(0x8A612FEEL, "Sint32", 5, -5, 0),
                        ),
                    ),
                    // The text format cannot hold "} in a string, so this one goes out raw.
                    ExemplarWriteEntry(tgi = rawExemplarTgi, properties = listOf(prop(0x20, "String", "Bad \"} name"))),
                    ExemplarWriteEntry(
                        tgi = cohortTgi,
                        isCohort = true,
                        properties = listOf(prop(0x0062E78AL, "Uint32", 0xA9C2C209L, 0x00D0723DL)),
                    ),
                ),
            ),
        )
        adapter.writeLText(
            WriteLTextRequest(output.toString(), listOf(LTextWriteEntry(ltextTgi, "Line 1\r\nLine 2\n")), merge = true),
        )
        fun raw(tgi: Tgi, bytes: ByteArray) = RawWriteEntry(tgi, Base64.getEncoder().encodeToString(bytes))
        adapter.writeRawEntries(
            WriteRawEntriesRequest(
                output.toString(),
                listOf(
                    raw(luaTgi, "print('x')\n".toByteArray()),
                    raw(pathTgi, "SC4PATHS\r\n1.1\r\n0\r\n0\r\n0\r\n".toByteArray()),
                    raw(binaryTgi, binaryBytes),
                    raw(utf8LTextTgi, utf8LTextBytes),
                    raw(oddExemplarTgi, oddExemplarBytes),
                ),
                merge = true,
            ),
        )
        return output
    }
}
