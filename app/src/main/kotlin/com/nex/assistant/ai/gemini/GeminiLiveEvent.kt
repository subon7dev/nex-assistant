package com.nex.assistant.ai.gemini

import kotlinx.serialization.json.JsonObject

/** Events surfaced from a Gemini Live session. */
sealed interface GeminiLiveEvent {
    data object Connecting : GeminiLiveEvent
    data object Connected : GeminiLiveEvent
    data object SessionReady : GeminiLiveEvent

    /** Raw PCM16 24kHz mono audio from the model. */
    data class AudioChunk(val pcm: ByteArray, val mimeType: String) : GeminiLiveEvent

    /** Server signalled barge-in / interruption; stop playback immediately. */
    data object Interrupted : GeminiLiveEvent

    data object TurnComplete : GeminiLiveEvent
    data object GenerationComplete : GeminiLiveEvent

    data class InputTranscription(val text: String) : GeminiLiveEvent
    data class OutputTranscription(val text: String) : GeminiLiveEvent

    data class ToolCall(
        val functionCalls: List<FunctionCall>,
    ) : GeminiLiveEvent

    data class FunctionCall(
        val id: String?,
        val name: String,
        val args: JsonObject,
    )

    data class Error(val message: String, val cause: Throwable? = null) : GeminiLiveEvent
    data class Closed(val code: Int, val reason: String) : GeminiLiveEvent
}
