package com.github.caspervg.dbpfmcp.backend.scdbpf

import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * The order in which SimCity 4 loads the files of one Plugins folder. A file that loads later wins.
 * Sources: the SC4 Encyclopaedia page "Plugin Loading Order" (measured in game) and the loader
 * code of 0xC0000054/sc4-dbpf-loading.
 */
internal object PluginLoadOrder {
    const val LOADER_DLL = "SC4DBPFLoading.dll"

    // Windows lists NTFS names in upper-case order. A name that differs only in case loads its lower-case form last.
    val nameOrder: Comparator<String> = compareBy<String> { upperCase(it) }.thenBy { it }

    /**
     * All candidate files in load order. The game loads every non-.dat file of the whole tree first,
     * then every .dat file. In each pass, a folder's own files come before its subfolders.
     */
    fun files(root: Path, warnings: MutableList<String>): List<Path> {
        val all = mutableListOf<Path>()
        collect(root, root, all, warnings)
        val (datFiles, otherFiles) = all.partition { isDat(it.name) }
        val looseFiles = if (hasRootFile(root, LOADER_DLL)) {
            otherFiles.filter { loadsWithLoaderDll(it.name) }
        } else {
            otherFiles
        }
        return looseFiles + datFiles
    }

    fun hasRootFile(root: Path, fileName: String): Boolean =
        Files.list(root).use { stream ->
            stream.anyMatch { it.isRegularFile() && it.name.equals(fileName, ignoreCase = true) }
        }

    private val DBPF_SIGNATURE = "DBPF".toByteArray(Charsets.US_ASCII)

    /** The game skips files that are not DBPF, for example DLLs and readmes. */
    fun hasDbpfSignature(file: Path): Boolean = try {
        RandomAccessFile(file.toFile(), "r").use { raf ->
            val bytes = ByteArray(4)
            raf.length() >= 4 && raf.read(bytes) == 4 && bytes.contentEquals(DBPF_SIGNATURE)
        }
    } catch (exception: Exception) {
        false
    }

    fun isDat(fileName: String): Boolean = fileName.endsWith(".dat", ignoreCase = true)

    // With SC4DBPFLoading.dll, the non-.dat pass takes only .SC4* files and files without an extension.
    fun loadsWithLoaderDll(fileName: String): Boolean {
        val dot = fileName.lastIndexOf('.')
        return dot < 0 || fileName.startsWith(".SC4", startIndex = dot, ignoreCase = true)
    }

    private fun collect(root: Path, folder: Path, out: MutableList<Path>, warnings: MutableList<String>) {
        val children = try {
            Files.list(folder).use { it.toList() }
        } catch (exception: Exception) {
            warnings += "Cannot list the folder ${root.relativize(folder)}: ${exception.message}. Its files are not in the result."
            return
        }
        val sorted = children.sortedWith(compareBy(nameOrder) { it.name })
        sorted.filter { it.isRegularFile() }.forEach { out.add(it) }
        sorted.filter { it.isDirectory() }.forEach { collect(root, it, out, warnings) }
    }

    private fun upperCase(name: String): String =
        buildString(name.length) { name.forEach { append(it.uppercaseChar()) } }
}
