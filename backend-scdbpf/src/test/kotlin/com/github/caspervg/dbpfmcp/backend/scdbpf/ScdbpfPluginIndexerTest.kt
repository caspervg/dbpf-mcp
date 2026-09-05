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
}
