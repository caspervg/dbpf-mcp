package com.github.caspervg.dbpfmcp.backend.scdbpf

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PluginLoadOrderTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `sorts names like the wiki table`() {
        // Pairs from the "Plugin Loading Order" page: the first name loads first.
        listOf(
            "Aa.dat" to "aa.dat",
            "f10.dat" to "f2.dat",
            "a-z.dat" to "aa.dat",
            "ab-.dat" to "ab.dat",
            "d.dat" to "d.x.dat",
            "zzz.dat" to "_zz.dat",
            "!first.dat" to "a.dat",
        ).forEach { (first, second) ->
            assertTrue(PluginLoadOrder.nameOrder.compare(first, second) < 0, "$first must load before $second")
        }
    }

    @Test
    fun `loads non-dat files of the whole tree before dat files and files before subfolders`() {
        touch("b.dat", "a.SC4Lot", "readme.txt", "sub/a.dat", "sub/z.SC4Desc", "sub/deeper/0.dat", "C.dat", "_last.dat")

        val order = PluginLoadOrder.files(tempDir, mutableListOf()).map { tempDir.relativize(it).toString().replace('\\', '/') }

        assertEquals(
            listOf("a.SC4Lot", "readme.txt", "sub/z.SC4Desc", "b.dat", "C.dat", "_last.dat", "sub/a.dat", "sub/deeper/0.dat"),
            order,
        )
    }

    @Test
    fun `loader dll keeps only SC4 and extension-less files in the first pass`() {
        touch("SC4DBPFLoading.dll", "a.SC4Lot", "noext", "readme.txt", "b.dat")

        val order = PluginLoadOrder.files(tempDir, mutableListOf()).map { it.fileName.toString() }

        assertEquals(listOf("a.SC4Lot", "noext", "b.dat"), order)
        assertTrue(PluginLoadOrder.loadsWithLoaderDll("x.sc4model"))
        assertFalse(PluginLoadOrder.loadsWithLoaderDll("x.SC4Lot.bak"))
    }

    private fun touch(vararg paths: String) {
        paths.forEach { relative ->
            val file = tempDir.resolve(relative)
            Files.createDirectories(file.parent)
            Files.write(file, byteArrayOf(0))
        }
    }
}
