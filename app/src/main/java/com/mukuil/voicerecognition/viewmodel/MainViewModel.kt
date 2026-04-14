package com.mukuil.voicerecognition.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mukuil.voicerecognition.model.UiMode
import com.mukuil.voicerecognition.model.UiState
import com.mukuil.voicerecognition.speech.AndroidSpeechRecognizerEngine
import com.mukuil.voicerecognition.speech.SpeechRecognitionController
import com.mukuil.voicerecognition.speech.SpeechRecognitionEvent
import com.mukuil.voicerecognition.speech.SpeechRecognitionLogWriter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val speechLogWriter = SpeechRecognitionLogWriter(application.applicationContext)

    private val speechController = SpeechRecognitionController(
        engine = AndroidSpeechRecognizerEngine(
            context = application.applicationContext,
            logWriter = speechLogWriter
        )
    )

    private val _uiState = MutableStateFlow(
        UiState(
            logFilePath = speechLogWriter.filePath,
            logPullCommand = "adb shell run-as ${application.packageName} cat files/logs/speech_recognition.log > speech_recognition.log"
        )
    )
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var preparationJob: Job? = null

    init {
        observeSpeechEvents()
    }

    fun onAudioPermissionChanged(granted: Boolean) {
        if (!granted) {
            preparationJob?.cancel()
            preparationJob = null
        }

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
                preparingMessage = if (granted) it.preparingMessage else null,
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

        if (
            currentState.mode == UiMode.Listening ||
            currentState.mode == UiMode.PreparingEngine ||
            currentState.mode == UiMode.PreparingTranslation
        ) {
            return
        }

        preparationJob?.cancel()
        _uiState.update {
            it.copy(
                mode = UiMode.PreparingEngine,
                preparingMessage = ENGINE_PREPARING_MESSAGE,
                errorMessage = null,
                partialResult = "",
                finalResult = ""
            )
        }

        preparationJob = viewModelScope.launch {
            delay(PREPARING_ENGINE_MS)
            _uiState.update {
                it.copy(
                    mode = UiMode.PreparingTranslation,
                    preparingMessage = TRANSLATION_PREPARING_MESSAGE
                )
            }

            delay(PREPARING_TRANSLATION_MS)
            speechController.start(languageTag = "ja-JP")
        }
    }

    fun stopRecognition() {
        preparationJob?.cancel()
        preparationJob = null
        speechController.stop()
        _uiState.update {
            it.copy(
                mode = UiMode.Idle,
                preparingMessage = null,
                partialResult = "",
                errorMessage = null
            )
        }
    }

    fun cancelRecognition() {
        preparationJob?.cancel()
        preparationJob = null
        speechController.cancel()
        _uiState.update {
            it.copy(mode = UiMode.Idle, preparingMessage = null, partialResult = "")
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
                            it.copy(
                                mode = UiMode.Listening,
                                preparingMessage = null,
                                errorMessage = null
                            )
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
                                it.copy(mode = mode, preparingMessage = null, partialResult = "")
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    mode = UiMode.Result,
                                    preparingMessage = null,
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
                            val message = when (event.code) {
                                -13 -> {
                                    "端末がコマンド認識モードです。\n" +
                                        "音声認識設定でディクテーション(自由文入力)を有効化してから再試行してください"
                                }

                                -12 -> {
                                    "音声認識サービスから応答がありません。\n" +
                                        "音声認識設定を開いて、サービス状態を確認してから再試行してください"
                                }

                                else -> "${event.message} (code=${event.code})"
                            }

                            it.copy(
                                mode = UiMode.Error,
                                preparingMessage = null,
                                partialResult = "",
                                errorMessage = message
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val AUDIO_PERMISSION_ERROR = "マイク権限が必要です"
        private const val ENGINE_PREPARING_MESSAGE = "音声認識のエンジンが準備中"
        private const val TRANSLATION_PREPARING_MESSAGE = "翻訳が準備中"
        private const val PREPARING_ENGINE_MS = 1_200L
        private const val PREPARING_TRANSLATION_MS = 1_200L
    }
}
