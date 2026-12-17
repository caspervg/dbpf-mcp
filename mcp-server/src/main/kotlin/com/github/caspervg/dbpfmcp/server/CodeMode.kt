package com.github.caspervg.dbpfmcp.server

import io.modelcontextprotocol.kotlin.sdk.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.TextContent
import io.modelcontextprotocol.kotlin.sdk.Tool
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.roastedroot.quickjs4j.core.Builtins
import io.roastedroot.quickjs4j.core.Engine
import io.roastedroot.quickjs4j.core.HostFunction
import io.roastedroot.quickjs4j.core.JsonCodec
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import run.endive.runtime.ByteArrayMemory
import run.endive.wasm.types.MemoryLimits
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.io.path.listDirectoryEntries

private const val MEMORY_PAGES = 4096 // 64 KiB pages: 256 MB
private const val MAX_RESULT_BYTES = 64 * 1024
private const val MAX_SEARCH_MATCHES = 5
private const val MAX_SCRIPT_LOGS = 100
private const val MAX_LOGGED_ARGS = 300 // characters; write_fsh arguments can hold whole PNG files
private val SCRIPT_LOG_DIR: Path = Path.of(System.getProperty("user.home"), ".cache", "dbpf-mcp", "scripts")

private fun executeDescription(access: String) =
    "Run a JavaScript script that calls the dbpf tools, which read and write SimCity 4 DBPF files. $access " +
        "Call a tool as a synchronous function: dbpf.<tool name>(args). It returns the result object, or throws an " +
        "Error with the tool's error text. Get the tool names and their argument and result types from search first.\n" +
        "The script is the body of an async function: end it with return <value>. Only the returned value and " +
        "console.log output come back, so select the fields that you need in the script.\n" +
        "Limits: 50 s in all (tool calls included), 256 MB of memory, 64 KB of returned JSON.\n" +
        "Example:\n" +
        "const path = \"C:/Plugins/x.dat\";\n" +
        "const list = dbpf.list_entries({path, kindFilter: \"EXEMPLAR\"});\n" +
        "return list.entries.map(e => dbpf.read_exemplar({path, ...e.tgi}).exemplarName);"

/** Code mode: search, execute and execute_write instead of one MCP tool per dbpf tool. */
internal fun Server.addCodeModeTools(tools: List<DbpfTool>) {
    val codeMode = CodeMode(tools, logDir = SCRIPT_LOG_DIR)
    addTool(
        name = "search",
        description = "Find dbpf tools by name or by words in their description. Returns their TypeScript " +
            "signatures (argument and result types) for scripts in execute. An empty query lists all tool names.",
        inputSchema = Tool.Input(
            properties = buildJsonObject {
                putJsonObject("query") {
                    put("type", "string")
                    put("description", "Tool names or words, for example \"read_exemplar\" or \"exemplar property\".")
                }
            },
            required = listOf("query"),
        ),
        title = "Search dbpf Tools",
        toolAnnotations = readOnlyToolAnnotations("Search dbpf Tools"),
    ) { request ->
        CallToolResult(content = listOf(TextContent(codeMode.search(request.arguments.optionalString("query").orEmpty()))))
    }
    addTool(
        name = "execute",
        description = executeDescription("This tool is read-only: the tools that write files work only in execute_write."),
        inputSchema = codeInputSchema(),
        title = "Run dbpf Script",
        toolAnnotations = readOnlyToolAnnotations("Run dbpf Script"),
    ) { request -> codeMode.execute(request.arguments.requiredString("code"), allowWrites = false) }
    addTool(
        name = "execute_write",
        description = executeDescription("This tool can also call the tools that write files. Use execute when the script only reads."),
        inputSchema = codeInputSchema(),
        title = "Run dbpf Script With Writes",
        toolAnnotations = writeToolAnnotations("Run dbpf Script With Writes"),
    ) { request -> codeMode.execute(request.arguments.requiredString("code"), allowWrites = true) }
}

private fun codeInputSchema() = Tool.Input(
    properties = buildJsonObject {
        putJsonObject("code") {
            put("type", "string")
            put("description", "JavaScript: the body of an async function. End it with return <value>.")
        }
    },
    required = listOf("code"),
)

internal class CodeMode(
    private val tools: List<DbpfTool>,
    private val timeLimitNanos: Long = TimeUnit.SECONDS.toNanos(50),
    private val logDir: Path? = null, // null: scripts are not logged
) {
    private val byName = tools.associateBy { it.name }

    fun search(query: String): String {
        val words = query.lowercase().split(Regex("[\\s,]+")).filter(String::isNotEmpty)
        val names = tools.joinToString("\n") { it.name + if (it.writes) " (writes: execute_write only)" else "" }
        if (words.isEmpty()) return names
        val ranked = tools
            .map { tool ->
                tool to words.sumOf { word ->
                    when {
                        word in tool.name -> 3
                        word in tool.description.lowercase() -> 1
                        else -> 0
                    }
                }
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
        val shown = tools.filter { it.name in words }.ifEmpty { ranked.take(MAX_SEARCH_MATCHES) }
        if (shown.isEmpty()) return "No tool matches \"$query\". The tools are:\n$names"
        val types = linkedMapOf<String, String>()
        val signatures = shown.joinToString("\n\n") { signature(it, types) }
        val more = (ranked - shown.toSet()).map { it.name }
        return signatures + "\n\n" + types.values.joinToString("\n") +
            if (more.isEmpty()) "" else "\n\nOther matches: " + more.joinToString(", ")
    }

    fun execute(code: String, allowWrites: Boolean): CallToolResult {
        val session = Session(allowWrites)
        val result = runScript(normalizeCode(code), session)
        if (logDir != null) writeLog(logDir, code, session, result)
        return result
    }

    /** One file per script, so that a person can read what the model ran. A log that cannot be written is skipped. */
    private fun writeLog(dir: Path, code: String, session: Session, result: CallToolResult) = runCatching {
        Files.createDirectories(dir)
        val now = LocalDateTime.now()
        val tool = if (session.allowWrites) "execute_write" else "execute"
        val text = buildString {
            appendLine("// $tool at $now, ${session.elapsedMillis()} ms")
            appendLine(code)
            appendLine()
            session.callLog.forEach { appendLine("// call: $it") }
            appendLine("// result: " + (result.content.firstOrNull() as? TextContent)?.text)
        }
        Files.writeString(dir.resolve(now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS")) + ".js"), text)
        dir.listDirectoryEntries("*.js").sorted().dropLast(MAX_SCRIPT_LOGS).forEach(Files::delete)
    }

    private fun runScript(code: String, session: Session): CallToolResult {
        val host = Builtins.builder("host")
            .add(HostFunction("call", listOf<Class<*>>(Any::class.java, Any::class.java), Any::class.java) { args ->
                session.call(args[0] as JsonElement?, args[1] as JsonElement?)
            })
            .add(HostFunction("done", listOf<Class<*>>(Any::class.java), Void::class.java) { args ->
                session.output = args[0] as? JsonObject
                null
            })
            .build()
        val engine = Engine.builder()
            .addBuiltins(host)
            .withJsonCodec(KotlinxJsonCodec)
            .withMemoryFactory { limits -> ByteArrayMemory(MemoryLimits(limits.initialPages(), MEMORY_PAGES)) }
            .build()
        val worker = Executors.newSingleThreadExecutor()
        try {
            val run = worker.submit {
                val program = engine.compile(program(code))
                try {
                    engine.exec(program)
                } finally {
                    engine.free(program)
                }
            }
            while (true) {
                try {
                    run.get(100, TimeUnit.MILLISECONDS)
                    break
                } catch (_: TimeoutException) {
                    if (session.stopIfOverTime()) {
                        run.cancel(true)
                        return errorResult(timeLimitMessage())
                    }
                } catch (exception: ExecutionException) {
                    return errorResult("The script engine failed: ${exception.cause?.message ?: exception.message}")
                }
            }
        } finally {
            worker.shutdownNow()
            worker.awaitTermination(1, TimeUnit.SECONDS)
            engine.close()
        }
        val output = session.output
            ?: return errorResult("The script did not finish: a promise in it never settled.")
        val payload = buildJsonObject {
            val error = output["error"]
            if (error != null) {
                put("error", error)
                output["line"]?.let { put("line", it) }
            } else {
                val result = output["result"]
                if (result != null) put("result", result) else put("note", "The script returned nothing. End it with return <value>.")
            }
            output["logs"]?.jsonArray?.takeIf { it.isNotEmpty() }?.let { put("logs", it) }
        }
        val size = payload.toString().encodeToByteArray().size
        if (size > MAX_RESULT_BYTES) {
            return errorResult(
                "The result is ${size / 1024} KB, more than the ${MAX_RESULT_BYTES / 1024} KB limit. " +
                    "Return fewer fields or fewer items. Start of the result: " + payload.toString().take(1000),
            )
        }
        return toolResult(payload, isError = "error" in payload)
    }

    private fun timeLimitMessage() =
        "The script ran for more than ${TimeUnit.NANOSECONDS.toSeconds(timeLimitNanos)} s (tool calls included) and " +
            "was stopped. Make it do less work, or split the work over more execute calls."

    /** The host side of one script: tool calls, a log of them, and the run time. */
    private inner class Session(val allowWrites: Boolean) {
        private val start = System.nanoTime()
        private var inCall = false
        private var stopped = false
        val callLog = mutableListOf<String>()
        @Volatile var output: JsonObject? = null

        fun elapsedMillis() = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)

        private fun overTime() = System.nanoTime() - start > timeLimitNanos

        fun call(nameElement: JsonElement?, args: JsonElement?): JsonObject {
            val name = (nameElement as? JsonPrimitive)?.contentOrNull
            val tool = byName[name] ?: return hostError("There is no tool $name. Use search to find tool names.")
            if (tool.writes && !allowWrites) {
                return hostError("This tool writes files. Use execute_write instead of execute.")
            }
            if (args !is JsonObject) return hostError("The argument must be an object.")
            synchronized(this) {
                if (stopped || overTime()) {
                    stopped = true
                    return hostError(timeLimitMessage())
                }
                inCall = true
            }
            val callStart = System.nanoTime()
            try {
                val result = handleTool { tool.call(CallToolRequest(name = tool.name, arguments = args)) }
                val payload = result.structuredContent ?: JsonObject(emptyMap())
                val millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - callStart)
                val outcome = if (result.isError == true) "error ${payload["error"]}" else "ok"
                callLog += "${tool.name} ${args.toString().take(MAX_LOGGED_ARGS)} -> $outcome, $millis ms"
                return if (result.isError == true) payload else JsonObject(mapOf("result" to payload))
            } finally {
                synchronized(this) { inCall = false }
            }
        }

        /** Never stops the script during a tool call, so that a write is not cut off half-way. */
        @Synchronized
        fun stopIfOverTime(): Boolean {
            if (!inCall && overTime()) stopped = true
            return stopped
        }
    }

    private fun hostError(message: String) = buildJsonObject { put("error", message) }

    /** The AsyncFunction constructor compiles the code, so a syntax error is catchable and line numbers are the script's own. */
    private fun program(code: String): String {
        val names = JsonArray(tools.map { JsonPrimitive(it.name) })
        return """
            const __logs = [];
            const __text = (v) => typeof v === "string" ? v : JSON.stringify(v) ?? String(v);
            console.log = console.info = console.warn = console.error = console.debug =
              (...a) => { __logs.push(a.map(__text).join(" ")); };
            const dbpf = {};
            for (const name of $names) dbpf[name] = (args) => {
              const r = host.call(name, args === undefined ? {} : args);
              if (r.error !== undefined) throw new Error(name + ": " + r.error);
              return r.result;
            };
            // The AsyncFunction constructor puts 2 lines before the body.
            const __line = (e) => { const m = /<input>:(\d+)/.exec(String(e && e.stack)); return m ? Number(m[1]) - 2 : undefined; };
            const __fail = (e) => host.done({
              error: e instanceof Error ? (e.name === "Error" ? e.message : e.name + ": " + e.message) : "Uncaught " + __text(e),
              line: __line(e),
              logs: __logs,
            });
            try {
              const AsyncFunction = Object.getPrototypeOf(async function () {}).constructor;
              new AsyncFunction("dbpf", ${JsonPrimitive(code)})(dbpf).then(
                (result) => { try { host.done({ result, logs: __logs }); } catch (e) { __fail(e); } },
                __fail,
              );
            } catch (e) {
              __fail(e);
            }
        """.trimIndent()
    }

    private fun signature(tool: DbpfTool, types: MutableMap<String, String>): String {
        val writes = if (tool.writes) " Writes files: execute_write only." else ""
        val args = objectType(tool.inputSchema.properties, tool.inputSchema.required.orEmpty(), "")
        return "// ${tool.description}$writes\nfunction ${tool.name}(args: $args): ${outputType(tool.output, types)};"
    }
}

private val CODE_FENCE = Regex("""^\s*```[\w-]*[ \t]*\n([\s\S]*?)\n\s*```\s*$""")
private val FUNCTION_START = Regex("""^\s*(async\s*)?(\(\s*\)\s*=>|function\s*\()""")

/**
 * Accepts code as models often send it: in a Markdown fence, or as one function such as async () => { ... }.
 * The fence line becomes an empty line, so that error line numbers still match the code as sent.
 */
internal fun normalizeCode(code: String): String {
    val body = CODE_FENCE.matchEntire(code)?.let { "\n" + it.groupValues[1] } ?: code
    return if (FUNCTION_START.containsMatchIn(body)) "return await (" + body.trimEnd().removeSuffix(";") + ")();" else body
}

/** quickjs4j sends host call arguments and results as JSON text. kotlinx reads it, so Jackson is not needed. */
private object KotlinxJsonCodec : JsonCodec {
    override fun toJson(value: Any?, type: Class<*>): String = when (value) {
        null -> "null"
        is JsonElement -> value.toString()
        else -> JsonPrimitive(value.toString()).toString() // quickjs4j's own host functions return strings
    }

    override fun fromJsonArray(json: String, types: List<Class<*>>): List<Any?> {
        val values = Json.parseToJsonElement(json).jsonArray
        return types.indices.map { values.getOrNull(it) }
    }
}

// ---------------------------------------------------------------- TypeScript types for search

private fun objectType(properties: JsonObject, required: Collection<String>, indent: String): String =
    properties.entries.joinToString("", "{\n", "$indent}") { (name, schema) ->
        val property = schema.jsonObject
        val optional = if (name in required) "" else "?"
        val comment = property["description"]?.jsonPrimitive?.contentOrNull?.let { " // $it" }.orEmpty()
        "$indent  $name$optional: ${schemaType(property, "$indent  ")};$comment\n"
    }

private fun schemaType(schema: JsonObject, indent: String): String = when {
    "enum" in schema -> schema.getValue("enum").jsonArray.joinToString(" | ")
    "oneOf" in schema -> schema.getValue("oneOf").jsonArray.joinToString(" | ") { schemaType(it.jsonObject, indent) }
    else -> when (schema["type"]?.jsonPrimitive?.contentOrNull) {
        "string" -> "string"
        "integer", "number" -> "number"
        "boolean" -> "boolean"
        "array" -> arrayType(schema["items"]?.jsonObject?.let { schemaType(it, indent) } ?: "any")
        "object" -> schema["properties"]?.jsonObject?.let { properties ->
            objectType(properties, schema["required"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(), indent)
        } ?: "object"
        else -> "any"
    }
}

private fun arrayType(element: String) = if (' ' in element) "($element)[]" else "$element[]"

/** Declares each class and enum once in [types], so a search result has Tgi only one time. */
private fun outputType(descriptor: SerialDescriptor, types: MutableMap<String, String>): String = when (descriptor.kind) {
    PrimitiveKind.BOOLEAN -> "boolean"
    PrimitiveKind.STRING if descriptor.serialName.removeSuffix("?") == "Hex32" -> {
        types.getOrPut("Hex32") { "type Hex32 = string; // 8 hex digits, upper case, no 0x prefix: \"6534284A\"" }
        "Hex32"
    }
    PrimitiveKind.STRING, PrimitiveKind.CHAR -> "string"
    is PrimitiveKind -> "number"
    StructureKind.LIST -> arrayType(outputType(descriptor.getElementDescriptor(0), types))
    StructureKind.MAP -> "Record<string, ${outputType(descriptor.getElementDescriptor(1), types)}>"
    SerialKind.ENUM, StructureKind.CLASS -> {
        val name = descriptor.serialName.removeSuffix("?").substringAfterLast('.')
        if (name !in types) {
            types[name] = "" // reserves the name before the fields, for recursive types
            types[name] = if (descriptor.kind == SerialKind.ENUM) {
                "type $name = " + descriptor.elementNames.joinToString(" | ") { "\"$it\"" } + ";"
            } else {
                "type $name = { " + (0 until descriptor.elementsCount).joinToString("; ") { i ->
                    val element = descriptor.getElementDescriptor(i)
                    descriptor.getElementName(i) + (if (element.isNullable) "?" else "") + ": " + outputType(element, types)
                } + " };"
            }
        }
        name
    }
    else -> "any" // JsonElement: a property value as stored
}
