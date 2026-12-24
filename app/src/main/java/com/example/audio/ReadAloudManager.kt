package com.example.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class ReadAloudUiState(
    val activeKey: String? = null,
    val isSpeaking: Boolean = false,
    val isReady: Boolean = false
)

class ReadAloudManager(context: Context) {

    private val appContext = context.applicationContext
    private val lock = Any()
    private var tts: TextToSpeech? = null
    private var initialized = false
    private var isShutdown = false
    private var pendingSpeak: Pair<String, String>? = null

    private val _state = MutableStateFlow(ReadAloudUiState())
    val state: StateFlow<ReadAloudUiState> = _state.asStateFlow()

    init {
        initEngine()
    }

    private fun initEngine() {
        synchronized(lock) {
            if (isShutdown) return
        }
        try {
            lateinit var engineInstance: TextToSpeech
            engineInstance = TextToSpeech(appContext) { status ->
                val pendingToRun: Pair<String, String>?
                synchronized(lock) {
                    if (isShutdown) {
                        try {
                            engineInstance.shutdown()
                        } catch (_: Exception) {
                        }
                        return@TextToSpeech
                    }
                    if (status == TextToSpeech.SUCCESS) {
                        initialized = true
                        engineInstance.language = Locale.getDefault()
                        engineInstance.setSpeechRate(1.02f)
                        engineInstance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                val key = utteranceId?.substringBefore("::")
                                _state.value = _state.value.copy(
                                    activeKey = key,
                                    isSpeaking = true,
                                    isReady = true
                                )
                            }

                            override fun onDone(utteranceId: String?) {
                                val isFinal = utteranceId?.endsWith("::final") == true
                                val key = utteranceId?.substringBefore("::")
                                if (isFinal && _state.value.activeKey == key) {
                                    _state.value = _state.value.copy(
                                        activeKey = null,
                                        isSpeaking = false
                                    )
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                val key = utteranceId?.substringBefore("::")
                                if (key == null || _state.value.activeKey == key) {
                                    _state.value = _state.value.copy(
                                        activeKey = null,
                                        isSpeaking = false
                                    )
                                }
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                val key = utteranceId?.substringBefore("::")
                                if (key == null || _state.value.activeKey == key) {
                                    _state.value = _state.value.copy(
                                        activeKey = null,
                                        isSpeaking = false
                                    )
                                }
                            }
                        })
                        _state.value = _state.value.copy(isReady = true)
                        pendingToRun = pendingSpeak
                        pendingSpeak = null
                    } else {
                        initialized = false
                        pendingSpeak = null
                        _state.value = ReadAloudUiState(isReady = false)
                        pendingToRun = null
                    }
                }
                pendingToRun?.let { (key, text) ->
                    speakNow(key, text)
                }
            }
            synchronized(lock) {
                if (isShutdown) {
                    try {
                        engineInstance.shutdown()
                    } catch (_: Exception) {
                    }
                } else {
                    tts = engineInstance
                }
            }
        } catch (_: Exception) {
            synchronized(lock) {
                initialized = false
            }
            _state.value = ReadAloudUiState(isReady = false)
        }
    }

    /**
     * Toggles read aloud for the specified [key].
     * Returns true if playback started or queued, false if stopped or empty text.
     */
    fun toggleSpeak(key: String, text: String): Boolean {
        val cleaned = text.trim()
        if (cleaned.isBlank()) return false

        val current = _state.value
        if (current.isSpeaking && current.activeKey == key) {
            stop()
            return false
        }

        val needsInit: Boolean
        synchronized(lock) {
            if (isShutdown) return false
            if (!initialized || tts == null) {
                pendingSpeak = key to cleaned
                needsInit = tts == null
                _state.value = _state.value.copy(activeKey = key, isSpeaking = true)
            } else {
                needsInit = false
                return speakNowLocked(key, cleaned)
            }
        }
        if (needsInit) initEngine()
        return true
    }

    private fun speakNow(key: String, text: String): Boolean = synchronized(lock) {
        if (isShutdown) return false
        speakNowLocked(key, text)
    }

    private fun speakNowLocked(key: String, text: String): Boolean {
        val engine = tts ?: return false
        return try {
            engine.stop()
            val chunks = chunkText(text, maxChars = 3500)
            if (chunks.isEmpty()) return false
            _state.value = _state.value.copy(activeKey = key, isSpeaking = true, isReady = true)
            chunks.forEachIndexed { index, chunk ->
                val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val isLast = index == chunks.lastIndex
                val utteranceId = if (isLast) "$key::final" else "$key::part$index"
                engine.speak(chunk, queueMode, null, utteranceId)
            }
            true
        } catch (_: Exception) {
            _state.value = _state.value.copy(activeKey = null, isSpeaking = false)
            false
        }
    }

    fun stop() {
        val engine = synchronized(lock) {
            pendingSpeak = null
            tts
        }
        try {
            engine?.stop()
        } catch (_: Exception) {
        }
        _state.value = _state.value.copy(activeKey = null, isSpeaking = false)
    }

    fun shutdown() {
        val engine = synchronized(lock) {
            isShutdown = true
            pendingSpeak = null
            val current = tts
            tts = null
            initialized = false
            current
        }
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (_: Exception) {
        }
        _state.value = ReadAloudUiState(isReady = false)
    }

    private fun chunkText(input: String, maxChars: Int): List<String> {
        if (input.length <= maxChars) return listOf(input)
        val result = mutableListOf<String>()
        var remaining = input
        while (remaining.length > maxChars) {
            val splitAt = remaining.lastIndexOfAny(charArrayOf('.', '!', '?', '\n'), startIndex = maxChars)
                .takeIf { it > maxChars / 3 }
                ?: remaining.lastIndexOf(' ', startIndex = maxChars).takeIf { it > 0 }
                ?: maxChars
            result.add(remaining.substring(0, splitAt + 1).trim())
            remaining = remaining.substring(splitAt + 1).trim()
        }
        if (remaining.isNotBlank()) result.add(remaining)
        return result
    }
}
