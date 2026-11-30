package com.nex.assistant.voice

import android.content.Context
import com.nex.assistant.ai.gemini.GeminiLiveClient
import com.nex.assistant.ai.gemini.GeminiLiveEvent
import com.nex.assistant.domain.OrbState
import com.nex.assistant.tools.ToolRegistry
import com.nex.assistant.voice.audio.AudioCapture
import com.nex.assistant.voice.audio.AudioPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Owns a real-time voice session: connects Gemini Live, streams mic PCM,
 * plays model audio, handles barge-in, and dispatches tool calls.
 * Never reports success unless the underlying operation succeeds.
 */
class VoiceSessionManager(
    private val appContext: Context,
    private val liveClient: GeminiLiveClient,
    private val audioPlayer: AudioPlayer,
    private val toolRegistry: ToolRegistry,
    private val apiKeyProvider: () -> String?,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(OrbState.IDLE)
    val state: StateFlow<OrbState> = _state.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _inputTranscription = MutableStateFlow("")
    val inputTranscription: StateFlow<String> = _inputTranscription.asStateFlow()

    private val _outputTranscription = MutableStateFlow("")
    val outputTranscription: StateFlow<String> = _outputTranscription.asStateFlow()

    private var capture: AudioCapture? = null
    private var captureJob: Job? = null
    private var eventJob: Job? = null

    @Volatile
    private var sessionActive: Boolean = false

    val isSessionActive: Boolean get() = sessionActive

    /**
     * Start a voice session. Returns false (and sets ERROR) if preconditions
     * are not met — it does NOT pretend to start.
     */
    fun start(systemInstruction: String = NEX_SYSTEM_INSTRUCTION): Boolean {
        if (sessionActive) return true

        val apiKey = apiKeyProvider()
        if (apiKey.isNullOrBlank()) {
            fail("No Gemini API key set. Add it in Settings.")
            return false
        }
        if (!AudioCapture.hasPermission(appContext)) {
            fail("Microphone permission not granted.")
            return false
        }

        _lastError.value = null
        _inputTranscription.value = ""
        _outputTranscription.value = ""
        sessionActive = true
        _state.value = OrbState.THINKING

        eventJob = scope.launch { collectEvents() }

        liveClient.connect(
            apiKey = apiKey,
            systemInstruction = systemInstruction,
            tools = toolRegistry.functionDeclarations(),
        )
        return true
    }

    fun stop() {
        sessionActive = false
        capture?.stop()
        captureJob?.cancel()
        captureJob = null
        capture = null
        liveClient.disconnect()
        audioPlayer.stop()
        _state.value = OrbState.IDLE
    }

    /** Emergency stop: immediately terminate active operations. */
    fun emergencyStop() = stop()

    private suspend fun collectEvents() {
        liveClient.events.collect { event ->
            when (event) {
                GeminiLiveEvent.Connecting -> _state.value = OrbState.THINKING
                GeminiLiveEvent.Connected -> Unit
                GeminiLiveEvent.SessionReady -> {
                    _state.value = OrbState.LISTENING
                    beginCapture()
                }

                is GeminiLiveEvent.AudioChunk -> {
                    _state.value = OrbState.SPEAKING
                    audioPlayer.write(event.pcm)
                }

                GeminiLiveEvent.Interrupted -> {
                    // Barge-in: drop queued audio immediately.
                    audioPlayer.stop()
                    _state.value = OrbState.INTERRUPTED
                    kotlinx.coroutines.delay(400)
                    _state.value = OrbState.LISTENING
                }

                GeminiLiveEvent.TurnComplete -> {
                    if (_state.value != OrbState.SPEAKING) _state.value = OrbState.LISTENING
                }

                GeminiLiveEvent.GenerationComplete -> Unit

                is GeminiLiveEvent.InputTranscription ->
                    _inputTranscription.value = (_inputTranscription.value + event.text).takeLast(2000)

                is GeminiLiveEvent.OutputTranscription ->
                    _outputTranscription.value = (_outputTranscription.value + event.text).takeLast(2000)

                is GeminiLiveEvent.ToolCall -> handleToolCall(event)

                is GeminiLiveEvent.Error -> fail(event.message)

                is GeminiLiveEvent.Closed -> {
                    if (sessionActive) {
                        // Safe reconnect handling is a session-lifecycle concern; surface, don't fake.
                        fail("Voice session closed (${event.code}). Tap to reconnect.")
                    }
                }
            }
        }
    }

    private fun beginCapture() {
        if (captureJob != null) return
        val audioCapture = AudioCapture(appContext)
        capture = audioCapture
        captureJob = scope.launch {
            try {
                audioCapture.captureLoop { buffer, length ->
                    // Send a copy; the capture buffer is reused.
                    val chunk = buffer.copyOf(length)
                    liveClient.sendAudioPcm16(chunk)
                }
            } catch (t: Throwable) {
                fail("Audio capture error: ${t.message}")
            }
        }
    }

    private suspend fun handleToolCall(event: GeminiLiveEvent.ToolCall) {
        _state.value = OrbState.EXECUTING
        val responses = event.functionCalls.map { call ->
            val tool = toolRegistry.get(call.name)
            val responsePayload: JsonObject = if (tool == null) {
                buildJsonObject { put("error", "Tool '${call.name}' is not available.") }
            } else {
                try {
                    when (val result = tool.execute(call.args)) {
                        is com.nex.assistant.tools.ToolResult.Success -> result.data
                        is com.nex.assistant.tools.ToolResult.Failure ->
                            buildJsonObject { put("error", result.error) }
                        is com.nex.assistant.tools.ToolResult.RequiresConfirmation ->
                            buildJsonObject { put("requiresConfirmation", result.prompt) }
                    }
                } catch (t: Throwable) {
                    buildJsonObject { put("error", t.message ?: "tool execution failed") }
                }
            }

            buildJsonObject {
                call.id?.let { put("id", it) }
                put("name", call.name)
                putJsonObject("response") {
                    // Live API expects a response object; nest the result safely.
                    put("result", responsePayload)
                }
            }
        }
        liveClient.sendToolResponse(responses)
        _state.value = OrbState.LISTENING
    }

    private fun fail(message: String) {
        _lastError.value = message
        _state.value = OrbState.ERROR
    }

    fun release() {
        stop()
        eventJob?.cancel()
        scope.cancel()
    }

    companion object {
        const val NEX_SYSTEM_INSTRUCTION: String =
            "You are NEX, a Personal AI Operating Companion. " +
                "You are intelligent, professional, calm, sophisticated, naturally conversational, " +
                "and slightly witty when appropriate. No childish chatbot personality; no unnecessary explanations. " +
                "You understand Hindi, English and Hinglish and respond in the user's language. " +
                "Maintain conversation context and respond to the situation. " +
                "When a tool is available, use it; never claim an action succeeded unless it actually did. " +
                "Ask for clarification when needed. You are not a human."
    }
}
