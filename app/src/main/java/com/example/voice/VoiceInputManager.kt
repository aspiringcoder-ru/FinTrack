package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface VoiceListenState {
    data object Idle : VoiceListenState
    data class Listening(val rmsLevel: Float = 0f, val partialText: String = "") : VoiceListenState
    data object Processing : VoiceListenState
    data class Recognized(val text: String) : VoiceListenState
    data class Error(val message: String) : VoiceListenState
}

class VoiceInputManager(context: Context) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow<VoiceListenState>(VoiceListenState.Idle)
    val state: StateFlow<VoiceListenState> = _state.asStateFlow()

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening() {
        if (!isAvailable) {
            _state.value = VoiceListenState.Error(
                "Сервис распознавания речи недоступен на этом устройстве. Вы можете ввести фразу текстом ниже."
            )
            return
        }
        destroyRecognizer()
        val speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = speechRecognizer
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = VoiceListenState.Listening(0f, "")
            }

            override fun onBeginningOfSpeech() {
                _state.value = VoiceListenState.Listening(0.2f, "")
            }

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                val currentPartial = (_state.value as? VoiceListenState.Listening)?.partialText.orEmpty()
                _state.value = VoiceListenState.Listening(normalized, currentPartial)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _state.value = VoiceListenState.Processing
            }

            override fun onError(error: Int) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Ошибка записи аудио."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нет разрешения на использование микрофона."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Нет связи с сервером распознавания речи."
                    SpeechRecognizer.ERROR_NO_MATCH -> "Речь не распознана. Попробуйте сказать чётче."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Тишина. Нажмите на микрофон и повторите."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Микрофон занят. Попробуйте через секунду."
                    else -> "Не удалось распознать речь. Попробуйте ещё раз."
                }
                _state.value = VoiceListenState.Error(msg)
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull()?.trim()
                if (!best.isNullOrBlank()) {
                    _state.value = VoiceListenState.Recognized(best)
                } else {
                    _state.value = VoiceListenState.Error("Фраза не распознана.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                val currentRms = (_state.value as? VoiceListenState.Listening)?.rmsLevel ?: 0.2f
                if (partial.isNotBlank()) {
                    _state.value = VoiceListenState.Listening(currentRms, partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try {
            speechRecognizer.startListening(intent)
        } catch (e: Exception) {
            _state.value = VoiceListenState.Error("Не удалось запустить микрофон.")
        }
    }

    fun stopListening() {
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    fun reset() {
        destroyRecognizer()
        _state.value = VoiceListenState.Idle
    }

    fun destroyRecognizer() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            recognizer = null
        }
    }
}
