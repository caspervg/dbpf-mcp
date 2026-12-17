package com.github.caspervg.dbpfmcp.server

import com.github.caspervg.dbpfmcp.backend.scdbpf.ScdbpfAdapter
import io.modelcontextprotocol.kotlin.sdk.CallToolResult
import kotlinx.serialization.json.*
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.exists
import kotlin.test.*

class CodeModeTest {
    private val codeMode = CodeMode(dbpfTools(ScdbpfAdapter()), timeLimitNanos = TimeUnit.SECONDS.toNanos(1))

    private val CallToolResult.json get() = assertNotNull(structuredContent)

    @Test
    fun `search lists the tool names and gives TypeScript types`() {
        val names = codeMode.search("").lines()
        assertContains(names, "read_exemplar")
        assertContains(names, "write_ltext (writes: execute_write only)")
        val signature = codeMode.search("describe_property")
        assertContains(signature, "function describe_property(args: {\n  id: string; // Property ID")
        assertContains(signature, "): PropertyDescription;")
        assertContains(signature, "type PropertyDescription = { id: Hex32; name: string; type?: string; description?: string; group?: string };")
        assertContains(signature, "type Hex32 = string; // 8 hex digits")
    }

    @Test
    fun `execute calls a tool and returns only what the script returns`() {
        val result = codeMode.execute(
            """
            const property = dbpf.describe_property({id: "0x00000020"});
            console.log("id", property.id);
            return property.name;
            """.trimIndent(),
            allowWrites = false,
        )
        assertEquals(false, result.isError)
        assertEquals(
            buildJsonObject {
                put("result", "Exemplar Name")
                putJsonArray("logs") { add("id 00000020") }
            },
            result.json,
        )
    }

    @Test
    fun `execute rejects a write and gives the line of the call`(@TempDir dir: Path) {
        val output = dir.resolve("out.dat")
        val result = codeMode.execute(
            """
            const tgi = "2026960B-00000000-00000001";
            dbpf.write_ltext({outputPath: ${JsonPrimitive(output.toString())}, entries: [{tgi, text: "x"}]});
            """.trimIndent(),
            allowWrites = false,
        )
        assertEquals(true, result.isError)
        assertEquals("write_ltext: This tool writes files. Use execute_write instead of execute.", result.json["error"]?.jsonPrimitive?.content)
        assertEquals(2, result.json["line"]?.jsonPrimitive?.int)
        assertFalse(output.exists())
    }

    @Test
    fun `execute stops an endless loop`() {
        val result = codeMode.execute("while (true) {}", allowWrites = false)
        assertEquals(true, result.isError)
        assertContains(assertNotNull(result.json["error"]).jsonPrimitive.content, "was stopped")
    }
}
