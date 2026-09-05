package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.*
import io.github.memo33.scdbpf.RawEntry
import io.github.memo33.scdbpf.`DbpfFile$`
import org.junit.jupiter.api.io.TempDir
import scala.Option
import scala.jdk.javaapi.CollectionConverters
import java.nio.file.Path
import kotlin.test.*

class ScdbpfAdapterTest {
    @TempDir lateinit var tempDir: Path

    private fun corruptExemplars(count: Int): Path {
        val path = tempDir.resolve("corrupt.dat")
        val entries = (1..count).map {
            RawEntry(io.github.memo33.scdbpf.Tgi.apply(0x6534284A, 0, it), byteArrayOf(0))
        }
        `DbpfFile$`.`MODULE$`.write(CollectionConverters.asScala(entries), path.toFile(),
            Option.empty(), Option.empty(), io.github.memo33.scdbpf.`package`.strategy().throwExceptions())
        return path
    }

    @Test
    fun `explanation decode errors include the package and TGI`() {
        val path = corruptExemplars(1)
        val error = assertFailsWith<DecodeError> {
            ScdbpfAdapter().explainEntry(ExplainEntryRequest(path.toString(), Tgi(0x6534284AL, 0, 1)))
        }
        assertTrue(error.message.orEmpty().contains(path.toString()))
        assertTrue(error.message.orEmpty().contains("6534284A-00000000-00000001"))
        assertNotNull(error.cause)
    }

    @Test
    fun `inspection caps corrupt entry warnings and reports omissions`() {
        val path = corruptExemplars(2000)
        val result = ScdbpfAdapter().inspectPackage(InspectPackageRequest(path.toString()))
        assertTrue(result.sc4ObjectHints.isEmpty())
        assertTrue(result.warnings.size <= 53)
        assertEquals(50, result.warnings.count { it.startsWith("Could not decode") })
        assertTrue(result.warnings.contains("1950 additional inspection warnings omitted."))
    }
}
