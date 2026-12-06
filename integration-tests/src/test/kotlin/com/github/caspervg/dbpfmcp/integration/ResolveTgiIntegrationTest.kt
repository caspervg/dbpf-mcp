package com.github.caspervg.dbpfmcp.integration

import com.github.caspervg.dbpfmcp.backend.scdbpf.ScdbpfAdapter
import com.github.caspervg.dbpfmcp.core.ExemplarPropertyInput
import com.github.caspervg.dbpfmcp.core.ExemplarWriteEntry
import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.ResolveTgiRequest
import com.github.caspervg.dbpfmcp.core.Tgi
import com.github.caspervg.dbpfmcp.core.WriteExemplarsRequest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ResolveTgiIntegrationTest {
    @TempDir
    lateinit var tempDir: Path

    private val adapter = ScdbpfAdapter()
    private val target = Tgi(0x6534284AL, 0x12345678L, 0x0000ABCDL)

    @Test
    fun `finds every copy in load order, the winner, and the patches that target it`() {
        // Load order: z-loose.SC4Desc (non-.dat pass), then mm.dat, _patch.dat, Sub/aa.dat.
        exemplar("z-loose.SC4Desc", target, "Loose copy")
        exemplar("mm.dat", target, "Root dat copy")
        exemplar("Sub/aa.dat", target, "Subfolder copy")
        Files.write(tempDir.resolve("readme.txt"), "not a DBPF file".toByteArray())
        Files.write(tempDir.resolve("SC4ResourceLoadingHooks.dll"), byteArrayOf(0x4D, 0x5A))

        val activePatch = Tgi(0x05342861L, 0xB03697D1L, 1L)
        val shadowedPatch = Tgi(0x05342861L, 0xB03697D1L, 2L)
        val otherTargetPatch = Tgi(0x05342861L, 0xB03697D1L, 3L)
        val badPatch = Tgi(0x05342861L, 0xB03697D1L, 4L)
        val unrelatedBadPatch = Tgi(0x05342861L, 0xB03697D1L, 5L)
        write(
            "_patch.dat",
            patch(activePatch, listOf(target.group, target.instance), "Active patch"),
            patch(shadowedPatch, listOf(target.group, target.instance), "Old patch"),
            patch(otherTargetPatch, listOf(0x1L, 0x2L), "Other target"),
            patch(badPatch, listOf(target.group, target.instance, 0x3L), "Odd count"),
            patch(unrelatedBadPatch, listOf(0x1L, 0x2L, 0x3L), "Odd count, other target"),
        )
        // A later copy of patch 2 drops the target, so the game ignores the old copy.
        write("Sub/zz-patch-fix.dat", patch(shadowedPatch, listOf(0x1L, 0x2L), "Fixed patch"))

        val result = adapter.resolveTgi(ResolveTgiRequest(rootPath = tempDir.toString(), tgi = target))

        assertEquals(5, result.loadedFileCount)
        assertEquals(listOf("z-loose.SC4Desc", "mm.dat", "aa.dat"), result.copies.map { Path.of(it.relativePath).fileName.toString() })
        assertEquals(listOf(1, 2, 4), result.copies.map { it.loadPosition })
        assertEquals(listOf(false, false, true), result.copies.map { it.wins })
        assertEquals(result.copies.last(), result.winner)

        assertEquals(listOf(activePatch), result.patches.map { it.tgi })
        assertEquals("Active patch", result.patches.single().name)
        assertEquals(listOf(0x2A499F85L), result.patches.single().patchedProperties.map { it.id })
        assertTrue(result.warnings.any { "00000004" in it && "even count" in it }, result.warnings.toString())
        assertTrue(result.warnings.none { "00000005" in it }, result.warnings.toString())
        assertTrue(result.warnings.none { "SC4ResourceLoadingHooks.dll" in it }, result.warnings.toString())
    }

    @Test
    fun `reports a missing TGI, a missing patch DLL and conflicting patches`() {
        val first = Tgi(0x05342861L, 0xB03697D1L, 1L)
        val second = Tgi(0x05342861L, 0xB03697D1L, 2L)
        write(
            "patches.dat",
            patch(first, listOf(target.group, target.instance), "First"),
            patch(second, listOf(target.group, target.instance), "Second"),
        )

        val result = adapter.resolveTgi(ResolveTgiRequest(rootPath = tempDir.toString(), tgi = target))

        assertTrue(result.copies.isEmpty())
        assertNull(result.winner)
        assertEquals(listOf(first, second), result.patches.map { it.tgi })
        assertTrue(result.warnings.any { "SC4ResourceLoadingHooks.dll" in it }, result.warnings.toString())
        assertTrue(result.warnings.any { "0x2A499F85" in it && "not known" in it }, result.warnings.toString())
    }

    @Test
    fun `rejects a package file as root`() {
        exemplar("one.dat", target, "Only copy")
        assertFailsWith<InputError> {
            adapter.resolveTgi(ResolveTgiRequest(rootPath = tempDir.resolve("one.dat").toString(), tgi = target))
        }
    }

    private fun exemplar(relativePath: String, tgi: Tgi, name: String) =
        write(relativePath, ExemplarWriteEntry(tgi = tgi, properties = listOf(nameProperty(name))))

    private fun patch(tgi: Tgi, targets: List<Long>, name: String) = ExemplarWriteEntry(
        tgi = tgi,
        isCohort = true,
        properties = listOf(
            nameProperty(name),
            ExemplarPropertyInput(id = 0x0062E78AL, type = "Uint32", values = targets.map(::JsonPrimitive)),
            // Any property for the patch to set.
            ExemplarPropertyInput(id = 0x2A499F85L, type = "Uint32", values = listOf(JsonPrimitive(1000))),
        ),
    )

    private fun nameProperty(name: String) = ExemplarPropertyInput(id = 0x20L, type = "String", values = listOf(JsonPrimitive(name)))

    private fun write(relativePath: String, vararg entries: ExemplarWriteEntry) {
        val file = tempDir.resolve(relativePath)
        Files.createDirectories(file.parent)
        adapter.writeExemplars(
            WriteExemplarsRequest(outputPath = file.toString(), entries = entries.toList(), validateAgainstRegistry = false),
        )
    }
}
