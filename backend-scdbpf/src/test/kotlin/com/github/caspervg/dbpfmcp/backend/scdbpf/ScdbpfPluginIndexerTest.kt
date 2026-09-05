package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.*
import io.github.memo33.scdbpf.*
import org.junit.jupiter.api.io.TempDir
import scala.Option
import scala.jdk.javaapi.CollectionConverters
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.*

class ScdbpfPluginIndexerTest {
    @TempDir lateinit var tempDir: Path

    private fun writePackage(path: Path) {
        `DbpfFile$`.`MODULE$`.write(CollectionConverters.asScala(listOf(
            RawEntry(io.github.memo33.scdbpf.Tgi.apply(1, 0, 1), byteArrayOf(1)),
            RawEntry(io.github.memo33.scdbpf.Tgi.apply(1, 0, 2), byteArrayOf(2)),
        )), path.toFile(), Option.empty(), Option.empty(),
            io.github.memo33.scdbpf.`package`.strategy().throwExceptions())
    }

    @Test
    fun `failed package leaves no partial records or counts`() {
        val root = Files.createDirectory(tempDir.resolve("Plugins"))
        val path = root.resolve("broken.dat")
        writePackage(path)
        // Keep the index valid but point its second entry beyond the file.
        RandomAccessFile(path.toFile(), "rw").use { file ->
            file.seek(40)
            val indexOffset = Integer.reverseBytes(file.readInt()).toLong()
            file.seek(indexOffset + 20 + 12)
            file.writeInt(Integer.reverseBytes(1_000_000))
        }
        val indexer = ScdbpfPluginIndexer(tempDir.resolve("cache"))
        val result = indexer.indexPlugins(IndexPluginsRequest(root.toString()))
        assertEquals(1, result.skippedFileCount)
        assertEquals(0, result.indexedFileCount)
        assertEquals(0, result.entryCount)
        assertEquals(0, indexer.searchIndex(SearchIndexRequest(root.toString())).totalMatches)
    }

    @Test
    fun `status detects added missing empty and capped packages`() {
        val root = Files.createDirectory(tempDir.resolve("Plugins"))
        val first = root.resolve("first.dat")
        writePackage(first)
        val indexer = ScdbpfPluginIndexer(tempDir.resolve("cache"))
        assertTrue(indexer.indexPlugins(IndexPluginsRequest(root.toString())).complete)
        assertTrue(indexer.indexStatus(IndexStatusRequest(root.toString())).complete)

        val added = root.resolve("second.dat")
        writePackage(added)
        val status = indexer.indexStatus(IndexStatusRequest(root.toString()))
        assertEquals(1, status.unindexedFileCount)
        assertFalse(status.complete)
        assertIs<IndexedEntryLookup.Unavailable>(indexer.findIndexedEntry(root.toString(), com.github.caspervg.dbpfmcp.core.Tgi(1, 0, 1)))

        val capped = indexer.indexPlugins(IndexPluginsRequest(root.toString(), maxFiles = 1))
        assertEquals(2, capped.fileCount)
        assertFalse(capped.complete)
        assertFalse(indexer.indexStatus(IndexStatusRequest(root.toString())).complete)
        indexer.indexPlugins(IndexPluginsRequest(root.toString()))
        Files.delete(added)
        assertEquals(1, indexer.indexStatus(IndexStatusRequest(root.toString())).missingIndexedFileCount)

        `DbpfFile$`.`MODULE$`.write(CollectionConverters.asScala(emptyList<RawEntry>()), first.toFile(),
            Option.empty(), Option.empty(), io.github.memo33.scdbpf.`package`.strategy().throwExceptions())
        indexer.indexPlugins(IndexPluginsRequest(root.toString()))
        val empty = indexer.indexStatus(IndexStatusRequest(root.toString()))
        assertEquals(1, empty.fileCount)
        assertEquals(0, empty.entryCount)
        assertTrue(empty.complete)
        writePackage(first)
        assertEquals(1, indexer.indexStatus(IndexStatusRequest(root.toString())).staleIndexedFileCount)
    }

    @Test
    fun `concurrent rebuilds leave complete readable snapshots`() {
        val root = Files.createDirectory(tempDir.resolve("Plugins"))
        writePackage(root.resolve("test.dat"))
        val cache = tempDir.resolve("cache")
        val indexer = ScdbpfPluginIndexer(cache)
        val initial = indexer.indexPlugins(IndexPluginsRequest(root.toString()))
        java.util.concurrent.Executors.newFixedThreadPool(3).use { pool ->
            val tasks = (0..2).map { task ->
                pool.submit {
                    val other = ScdbpfPluginIndexer(cache)
                    repeat(10) {
                        if (task < 2) other.indexPlugins(IndexPluginsRequest(root.toString()))
                        assertEquals(2, other.searchIndex(SearchIndexRequest(root.toString())).totalMatches)
                    }
                }
            }
            tasks.forEach { it.get(30, java.util.concurrent.TimeUnit.SECONDS) }
        }
        Files.list(cache).use { paths -> assertFalse(paths.anyMatch { it.toString().endsWith(".tmp") }) }
        Files.writeString(Path.of(initial.cachePath), "{broken")
        val error = assertFailsWith<PackageError> { indexer.searchIndex(SearchIndexRequest(root.toString())) }
        assertTrue(error.message.orEmpty().contains("call index_plugins"))
        assertTrue(indexer.indexPlugins(IndexPluginsRequest(root.toString())).complete)
    }

    @Test
    fun `listing skips payload IO for excluded and paged entries`() {
        val path = tempDir.resolve("metadata.dat")
        writePackage(path)
        RandomAccessFile(path.toFile(), "rw").use { file ->
            file.seek(40)
            val indexOffset = Integer.reverseBytes(file.readInt()).toLong()
            file.seek(indexOffset + 4)
            file.writeInt(Integer.reverseBytes(42))
            file.seek(indexOffset + 12)
            file.writeInt(Integer.reverseBytes(1_000_000))
            file.seek(indexOffset + 20 + 16)
            file.writeInt(Integer.reverseBytes(1_000_000))
        }
        val adapter = ScdbpfAdapter()
        assertEquals(1, adapter.listEntries(ListEntriesRequest(path.toString(), groupFilter = 0)).entries.size)
        assertEquals(1, adapter.listEntries(ListEntriesRequest(path.toString(), offset = 1)).entries.size)
        assertTrue(adapter.listEntries(ListEntriesRequest(path.toString(), limit = 0)).entries.isEmpty())
    }
}
