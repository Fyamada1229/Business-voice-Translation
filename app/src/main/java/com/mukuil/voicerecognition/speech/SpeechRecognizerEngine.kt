package com.mukuil.voicerecognition.speech

interface SpeechRecognizerEngine {
    fun setCallback(callback: Callback?)
    fun start(languageTag: String)
    fun stop()
    fun cancel()
    fun release()

    interface Callback {
        fun onReadyForSpeech()
        fun onBeginningOfSpeech()
        fun onEndOfSpeech()
        fun onPartialResult(text: String)
        fun onFinalResult(text: String)
        fun onError(code: Int, message: String)
    }
}
