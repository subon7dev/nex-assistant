package com.nex.assistant.tools

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolRegistryTest {

    private class FakeTool(override val name: String) : NexTool {
        override val description: String = "test tool"
        override fun declaration(): JsonObject = buildJsonObject { put("name", name) }
        override suspend fun execute(args: JsonObject): ToolResult =
            ToolResult.Success(buildJsonObject { put("ok", true) })
    }

    @Test
    fun `empty registry reports empty and has no declarations`() {
        val registry = ToolRegistry()
        assertTrue(registry.isEmpty())
        assertTrue(registry.functionDeclarations().isEmpty())
        assertNull(registry.get("nope"))
    }

    @Test
    fun `registered tool is retrievable and emits declaration`() {
        val registry = ToolRegistry()
        registry.register(FakeTool("flashlight"))
        assertFalse(registry.isEmpty())
        assertEquals("flashlight", registry.get("flashlight")?.name)
        assertEquals(1, registry.functionDeclarations().size)
        assertEquals("flashlight", registry.functionDeclarations().first()["name"].toString().trim('"'))
    }

    @Test
    fun `unregister removes tool`() {
        val registry = ToolRegistry()
        registry.register(FakeTool("x"))
        registry.unregister("x")
        assertTrue(registry.isEmpty())
    }
}
