package com.mukuil.voicerecognition.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mukuil.voicerecognition.model.UiMode
import com.mukuil.voicerecognition.model.UiState
import com.mukuil.voicerecognition.speech.AndroidSpeechRecognizerEngine
import com.mukuil.voicerecognition.speech.SpeechRecognitionController
import com.mukuil.voicerecognition.speech.SpeechRecognitionEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val speechController = SpeechRecognitionController(
        engine = AndroidSpeechRecognizerEngine(application.applicationContext)
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        observeSpeechEvents()
    }

    fun onAudioPermissionChanged(granted: Boolean) {
        _uiState.update {
            val message = if (granted) {
                if (it.errorMessage == AUDIO_PERMISSION_ERROR) null else it.errorMessage
            } else {
                AUDIO_PERMISSION_ERROR
            }
            it.copy(
                hasAudioPermission = granted,
                mode = if (granted && it.mode == UiMode.Error && it.errorMessage == AUDIO_PERMISSION_ERROR) {
                    UiMode.Idle
                } else {
                    it.mode
                },
                errorMessage = message
            )
        }
    }

    fun startRecognition() {
        val currentState = _uiState.value
        if (!currentState.hasAudioPermission) {
            _uiState.update {
                it.copy(mode = UiMode.Error, errorMessage = AUDIO_PERMISSION_ERROR)
            }
            return
        }

        if (currentState.mode == UiMode.Listening) {
            return
        }

        _uiState.update {
            it.copy(
                mode = UiMode.Idle,
                errorMessage = null,
                partialResult = ""
            )
        }
        speechController.start(languageTag = "ja-JP")
    }

    fun stopRecognition() {
        speechController.stop()
        _uiState.update {
            it.copy(partialResult = "", errorMessage = null)
        }
    }

    fun cancelRecognition() {
        speechController.cancel()
        _uiState.update {
            it.copy(mode = UiMode.Idle, partialResult = "")
        }
    }

    override fun onCleared() {
        super.onCleared()
        speechController.release()
    }

    private fun observeSpeechEvents() {
        viewModelScope.launch {
            speechController.events.collect { event ->
                when (event) {
                    SpeechRecognitionEvent.Ready,
                    SpeechRecognitionEvent.SpeechStarted -> {
                        _uiState.update {
                            it.copy(mode = UiMode.Listening, errorMessage = null)
                        }
                    }

                    SpeechRecognitionEvent.SpeechEnded -> {
                        _uiState.update {
                            it.copy(partialResult = "")
                        }
                    }

                    is SpeechRecognitionEvent.PartialResult -> {
                        _uiState.update {
                            it.copy(partialResult = event.text)
                        }
                    }

                    is SpeechRecognitionEvent.FinalResult -> {
                        if (event.text.isBlank()) {
                            _uiState.update {
                                val mode = if (it.finalResult.isBlank()) UiMode.Idle else UiMode.Result
                                it.copy(mode = mode, partialResult = "")
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    mode = UiMode.Result,
                                    partialResult = "",
                                    finalResult = event.text,
                                    history = (listOf(event.text) + it.history).take(5),
                                    errorMessage = null
                                )
                            }
                        }
                    }

                    is SpeechRecognitionEvent.Error -> {
                        _uiState.update {
                            it.copy(
                                mode = UiMode.Error,
                                partialResult = "",
                                errorMessage = event.message
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val AUDIO_PERMISSION_ERROR = "マイク権限が必要です"
    }
}
