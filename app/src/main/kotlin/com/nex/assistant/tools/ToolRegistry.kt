package com.nex.assistant.tools

import kotlinx.serialization.json.JsonObject

/**
 * Modular tool registry for Gemini Live function calling.
 *
 * A tool declares its name, description, input schema, permission requirements,
 * confirmation requirement, and a REAL execution handler. Phase 1 ships an
 * empty registry (no fake/decorative tools). Android control tools arrive in
 * Phase 3+; every registered tool must have a working handler.
 */
class ToolRegistry {

    private val tools = mutableMapOf<String, NexTool>()

    fun register(tool: NexTool) {
        tools[tool.name] = tool
    }

    fun unregister(name: String) {
        tools.remove(name)
    }

    fun get(name: String): NexTool? = tools[name]

    fun all(): List<NexTool> = tools.values.toList()

    fun isEmpty(): Boolean = tools.isEmpty()

    /** Function declarations to send to Gemini Live in `setup.tools`. */
    fun functionDeclarations(): List<JsonObject> = tools.values.map { it.declaration() }
}

interface NexTool {
    val name: String
    val description: String

    /** JSON Schema object describing parameters. */
    fun declaration(): JsonObject

    /** Real handler. Returns a result object sent back as a tool response. */
    suspend fun execute(args: JsonObject): ToolResult
}

sealed interface ToolResult {
    val ok: Boolean

    data class Success(val data: JsonObject) : ToolResult { override val ok = true }
    data class Failure(val error: String) : ToolResult { override val ok = false }
    /** User must explicitly approve before execution. */
    data class RequiresConfirmation(val prompt: String) : ToolResult { override val ok = false }
}
