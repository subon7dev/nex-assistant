package com.nex.assistant.core

import android.content.Context
import com.nex.assistant.BuildConfig
import com.nex.assistant.ai.gemini.GeminiLiveClient
import com.nex.assistant.security.SecureKeyStore
import com.nex.assistant.tools.ToolRegistry
import com.nex.assistant.voice.VoiceSessionManager
import com.nex.assistant.voice.audio.AudioPlayer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Manual dependency container. Intentionally small; swapping in Hilt is
 * mechanical because everything is constructed here.
 */
class AppContainer(private val appContext: Context) {

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // streaming socket
        .writeTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val secureKeyStore: SecureKeyStore = SecureKeyStore(appContext)

    val connectivityObserver: ConnectivityObserver = ConnectivityObserver(appContext)

    /** No tools are registered in Phase 1; the registry is real and empty. */
    val toolRegistry: ToolRegistry = ToolRegistry()

    fun createVoiceSessionManager(): VoiceSessionManager {
        val liveClient = GeminiLiveClient(
            okHttp = okHttpClient,
            wsBaseUrl = BuildConfig.GEMINI_LIVE_WS_BASE,
            model = BuildConfig.GEMINI_LIVE_MODEL,
        )
        return VoiceSessionManager(
            appContext = appContext,
            liveClient = liveClient,
            audioPlayer = AudioPlayer(),
            toolRegistry = toolRegistry,
            apiKeyProvider = { secureKeyStore.getGeminiApiKey() },
        )
    }
}
