package com.mukuil.voicerecognition.speech

import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class SpeechRecognitionController(
    private val engine: SpeechRecognizerEngine
) : SpeechRecognizerEngine.Callback {

    private val _events = MutableSharedFlow<SpeechRecognitionEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<SpeechRecognitionEvent> = _events.asSharedFlow()

    init {
        engine.setCallback(this)
    }

    fun start(languageTag: String = "ja-JP") {
        Log.d(TAG, "start recognition: $languageTag")
        engine.start(languageTag)
    }

    fun stop() {
        Log.d(TAG, "stop recognition")
        engine.stop()
    }

    fun cancel() {
        Log.d(TAG, "cancel recognition")
        engine.cancel()
    }

    fun release() {
        Log.d(TAG, "release controller")
        engine.release()
        engine.setCallback(null)
    }

    override fun onReadyForSpeech() {
        _events.tryEmit(SpeechRecognitionEvent.Ready)
    }

    override fun onBeginningOfSpeech() {
        _events.tryEmit(SpeechRecognitionEvent.SpeechStarted)
    }

    override fun onEndOfSpeech() {
        _events.tryEmit(SpeechRecognitionEvent.SpeechEnded)
    }

    override fun onPartialResult(text: String) {
        _events.tryEmit(SpeechRecognitionEvent.PartialResult(text))
    }

    override fun onFinalResult(text: String) {
        _events.tryEmit(SpeechRecognitionEvent.FinalResult(text))
    }

    override fun onError(code: Int, message: String) {
        Log.e(TAG, "error($code): $message")
        _events.tryEmit(SpeechRecognitionEvent.Error(code = code, message = message))
    }

    companion object {
        private const val TAG = "SpeechController"
    }
}
