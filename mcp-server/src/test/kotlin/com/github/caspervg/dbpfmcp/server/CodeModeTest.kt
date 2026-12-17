package com.github.caspervg.dbpfmcp.server

import com.github.caspervg.dbpfmcp.backend.scdbpf.ScdbpfAdapter
import io.modelcontextprotocol.kotlin.sdk.CallToolResult
import kotlinx.serialization.json.*
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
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
        assertContains(signature, "type PropertyDescription = { id: Hex32; name: string; type?: string; description?: string };")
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

    @Test
    fun `execute limits the time with tool calls included, not the number of calls`() {
        val many = codeMode.execute("for (let i = 0; i < 300; i++) dbpf.describe_property({id: \"20\"}); return 300;", allowWrites = false)
        assertEquals(JsonPrimitive(300), many.json["result"])
        val endless = codeMode.execute("for (;;) dbpf.describe_property({id: \"20\"});", allowWrites = false)
        assertContains(assertNotNull(endless.json["error"]).jsonPrimitive.content, "tool calls included")
    }

    @Test
    fun `execute accepts an arrow function in a Markdown fence`() {
        val result = codeMode.execute("```js\nasync () => {\n  return dbpf.describe_property({id: \"20\"}).name;\n};\n```", allowWrites = false)
        assertEquals(JsonPrimitive("Exemplar Name"), result.json["result"])
        val error = codeMode.execute("```js\nasync () => {\n  throw new Error(\"x\");\n}\n```", allowWrites = false)
        assertEquals(3, error.json["line"]?.jsonPrimitive?.int)
    }

    @Test
    fun `execute logs the script, its calls and its result`(@TempDir dir: Path) {
        CodeMode(dbpfTools(ScdbpfAdapter()), logDir = dir).execute("return dbpf.describe_property({id: \"20\"}).name;", allowWrites = false)
        val log = dir.listDirectoryEntries("*.js").single().readText()
        assertContains(log, "return dbpf.describe_property")
        assertContains(log, "// call: describe_property {\"id\":\"20\"} -> ok")
        assertContains(log, "// result: {\"result\":\"Exemplar Name\"}")
    }
}
