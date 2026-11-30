package com.nex.assistant.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nex.assistant.NexApplication
import com.nex.assistant.domain.OrbState
import com.nex.assistant.voice.VoiceSessionManager
import com.nex.assistant.voice.audio.AudioCapture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NexViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as NexApplication).container

    private val voiceSession: VoiceSessionManager = container.createVoiceSessionManager()

    val online: StateFlow<Boolean> = container.connectivityObserver.onlineFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), container.connectivityObserver.isOnline())

    val voiceState: StateFlow<OrbState> = voiceSession.state
    val lastError: StateFlow<String?> = voiceSession.lastError
    val inputTranscription: StateFlow<String> = voiceSession.inputTranscription
    val outputTranscription: StateFlow<String> = voiceSession.outputTranscription

    /** Effective orb state combining session state with connectivity. */
    val orbState: StateFlow<OrbState> = kotlinx.coroutines.flow.combine(
        voiceSession.state, online,
    ) { session, isOnline ->
        if (!isOnline) OrbState.OFFLINE else session
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OrbState.IDLE)

    private val _micPermissionGranted =
        MutableStateFlow(AudioCapture.hasPermission(app))
    val micPermissionGranted: StateFlow<Boolean> = _micPermissionGranted.asStateFlow()

    private val _hasApiKey = MutableStateFlow(container.secureKeyStore.hasGeminiApiKey())
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    private val _sessionActive = MutableStateFlow(false)
    val sessionActive: StateFlow<Boolean> = _sessionActive.asStateFlow()

    fun refreshMicPermission(context: android.content.Context) {
        _micPermissionGranted.value = AudioCapture.hasPermission(context)
    }

    fun onMicPermissionResult(granted: Boolean) {
        _micPermissionGranted.value = granted
    }

    fun setApiKey(key: String) {
        container.secureKeyStore.setGeminiApiKey(key)
        _hasApiKey.value = container.secureKeyStore.hasGeminiApiKey()
    }

    fun clearApiKey() {
        container.secureKeyStore.clearGeminiApiKey()
        _hasApiKey.value = false
    }

    fun toggleSession() {
        if (_sessionActive.value) stopSession() else startSession()
    }

    fun startSession() {
        if (!_micPermissionGranted.value) return
        if (!online.value) return
        if (!_hasApiKey.value) return
        if (voiceSession.start()) {
            _sessionActive.value = true
        }
    }

    fun stopSession() {
        voiceSession.stop()
        _sessionActive.value = false
    }

    /** Emergency stop: immediately terminate active operations. */
    fun emergencyStop() {
        voiceSession.emergencyStop()
        _sessionActive.value = false
    }

    override fun onCleared() {
        voiceSession.release()
        super.onCleared()
    }

    @Suppress("unused")
    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
