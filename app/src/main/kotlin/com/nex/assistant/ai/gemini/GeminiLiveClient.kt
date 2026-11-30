package com.nex.assistant.ai.gemini

import android.util.Base64
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

/**
 * Real-time Gemini Live API client over WebSocket.
 *
 * Verified against official Gemini Live "WebSockets" docs:
 *  - Endpoint: wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent
 *  - Auth: API key as `key` query parameter (production should use ephemeral tokens)
 *  - First client message: {"setup": {...}}
 *  - Audio in:  raw PCM16 16kHz little-endian, base64, mimeType "audio/pcm;rate=16000"
 *  - Audio out: raw PCM16 24kHz little-endian in serverContent.modelTurn.parts[].inlineData
 *  - Server: serverContent.{modelTurn,interrupted,turnComplete,...}, toolCall, setupComplete
 *  - Tool replies: {"toolResponse": {"functionResponses": [...]}}
 *
 * No fake responses. If not connected, sending is a no-op returning false.
 */
class GeminiLiveClient(
    private val okHttp: OkHttpClient,
    private val wsBaseUrl: String,
    private val model: String,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    private val _events = MutableSharedFlow<GeminiLiveEvent>(extraBufferCapacity = 256)
    val events: SharedFlow<GeminiLiveEvent> = _events.asSharedFlow()

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    var isConnected: Boolean = false
        private set

    @Volatile
    var isSessionReady: Boolean = false
        private set

    /**
     * Connect and send setup. [apiKey] is user-provided; never hardcoded.
     * Production: replace with a short-lived ephemeral token from a secure backend.
     */
    fun connect(
        apiKey: String,
        systemInstruction: String,
        tools: List<JsonObject> = emptyList(),
        voiceName: String? = null,
        responseModalities: List<String> = listOf("AUDIO"),
    ) {
        disconnect()

        val url = buildString {
            append(wsBaseUrl)
            append(if (wsBaseUrl.contains('?')) '&' else '?')
            append("key=").append(apiKey)
        }

        _events.tryEmit(GeminiLiveEvent.Connecting)

        val request = Request.Builder().url(url).build()
        webSocket = okHttp.newWebSocket(request, object : WebSocketListener() {

            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true
                _events.tryEmit(GeminiLiveEvent.Connected)
                val setup = buildSetupMessage(
                    model = model,
                    systemInstruction = systemInstruction,
                    tools = tools,
                    voiceName = voiceName,
                    responseModalities = responseModalities,
                )
                webSocket.send(setup)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleServerMessage(bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                isSessionReady = false
                _events.tryEmit(GeminiLiveEvent.Closed(code, reason))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                isSessionReady = false
                _events.tryEmit(
                    GeminiLiveEvent.Error(
                        message = t.message ?: "WebSocket failure" +
                            (response?.let { " (HTTP ${it.code})" } ?: ""),
                        cause = t,
                    )
                )
            }
        })
    }

    fun disconnect() {
        isConnected = false
        isSessionReady = false
        try {
            webSocket?.close(1000, "client disconnect")
        } catch (_: Throwable) {
        } finally {
            webSocket = null
        }
    }

    /** Stream a PCM16 16kHz little-endian audio chunk. Returns false if not ready. */
    fun sendAudioPcm16(pcm: ByteArray, length: Int = pcm.size): Boolean {
        if (pcm.isEmpty()) return false
        val slice = if (length == pcm.size) pcm else pcm.copyOf(length)
        val b64 = Base64.encodeToString(slice, Base64.NO_WRAP)
        val message = buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonObject("audio") {
                    put("data", b64)
                    put("mimeType", "audio/pcm;rate=16000")
                }
            }
        }.toString()
        return sendRaw(message)
    }

    fun sendText(text: String): Boolean {
        if (text.isBlank()) return false
        val message = buildJsonObject {
            putJsonObject("realtimeInput") {
                put("text", text)
            }
        }.toString()
        return sendRaw(message)
    }

    fun sendToolResponse(functionResponses: List<JsonObject>): Boolean {
        val message = buildJsonObject {
            putJsonObject("toolResponse") {
                put("functionResponses", JsonArray(functionResponses))
            }
        }.toString()
        return sendRaw(message)
    }

    private fun sendRaw(message: String): Boolean {
        val ws = webSocket ?: return false
        if (!isConnected) return false
        return ws.send(message)
    }

    private fun buildSetupMessage(
        model: String,
        systemInstruction: String,
        tools: List<JsonObject>,
        voiceName: String?,
        responseModalities: List<String>,
    ): String {
        val modelId = if (model.startsWith("models/")) model else "models/$model"
        return buildJsonObject {
            putJsonObject("setup") {
                put("model", modelId)
                putJsonArray("responseModalities") { responseModalities.forEach { add(it) } }
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", systemInstruction) })
                    }
                }
                if (voiceName != null) {
                    putJsonObject("speechConfig") {
                        putJsonObject("voiceConfig") {
                            putJsonObject("prebuiltVoiceConfig") {
                                put("voiceName", voiceName)
                            }
                        }
                    }
                }
                if (tools.isNotEmpty()) {
                    putJsonArray("tools") {
                        add(buildJsonObject {
                            put("functionDeclarations", JsonArray(tools))
                        })
                    }
                }
                // Ask for transcriptions so UI can show context; harmless if unused.
                putJsonObject("inputAudioTranscription") {}
                putJsonObject("outputAudioTranscription") {}
            }
        }.toString()
    }

    private fun handleServerMessage(text: String) {
        val root = try {
            json.parseToJsonElement(text).jsonObject
        } catch (_: Throwable) {
            return
        }

        if (root.containsKey("setupComplete")) {
            isSessionReady = true
            _events.tryEmit(GeminiLiveEvent.SessionReady)
        }

        root["serverContent"]?.jsonObject?.let { handleServerContent(it) }
        root["toolCall"]?.jsonObject?.let { handleToolCall(it) }

        root["error"]?.let { err ->
            val msg = (err as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
                ?: err.toString()
            _events.tryEmit(GeminiLiveEvent.Error(msg))
        }
    }

    private fun handleServerContent(content: JsonObject) {
        content["modelTurn"]?.jsonObject?.let { modelTurn ->
            val parts = modelTurn["parts"]?.jsonArray ?: JsonArray(emptyList())
            for (part in parts) {
                val obj = part.jsonObject
                obj["inlineData"]?.jsonObject?.let { inline ->
                    val data = inline["data"]?.jsonPrimitive?.contentOrNull
                    val mime = inline["mimeType"]?.jsonPrimitive?.contentOrNull
                        ?: "audio/pcm;rate=24000"
                    if (data != null) {
                        val pcm = try {
                            Base64.decode(data, Base64.NO_WRAP)
                        } catch (_: Throwable) {
                            null
                        }
                        if (pcm != null) {
                            _events.tryEmit(GeminiLiveEvent.AudioChunk(pcm, mime))
                        }
                    }
                }
            }
        }

        if (isTrue(content["interrupted"])) {
            _events.tryEmit(GeminiLiveEvent.Interrupted)
        }

        content["inputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull?.let {
            _events.tryEmit(GeminiLiveEvent.InputTranscription(it))
        }
        content["outputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull?.let {
            _events.tryEmit(GeminiLiveEvent.OutputTranscription(it))
        }

        if (isTrue(content["turnComplete"])) _events.tryEmit(GeminiLiveEvent.TurnComplete)
        if (isTrue(content["generationComplete"])) _events.tryEmit(GeminiLiveEvent.GenerationComplete)
    }

    private fun handleToolCall(toolCall: JsonObject) {
        val calls = toolCall["functionCalls"]?.jsonArray ?: return
        val parsed = calls.mapNotNull { element ->
            val obj = element.jsonObject
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            GeminiLiveEvent.FunctionCall(
                id = obj["id"]?.jsonPrimitive?.contentOrNull,
                name = name,
                args = obj["args"]?.jsonObject ?: JsonObject(emptyMap()),
            )
        }
        if (parsed.isNotEmpty()) _events.tryEmit(GeminiLiveEvent.ToolCall(parsed))
    }

    private fun isTrue(element: kotlinx.serialization.json.JsonElement?): Boolean =
        (element as? JsonPrimitive)?.contentOrNull == "true"
}
