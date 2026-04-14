package com.mukuil.voicerecognition.speech

import android.util.Log

class SherpaOnnxSpeechRecognizerEngine : SpeechRecognizerEngine {

    private var callback: SpeechRecognizerEngine.Callback? = null

    override fun setCallback(callback: SpeechRecognizerEngine.Callback?) {
        this.callback = callback
    }

    override fun start(languageTag: String) {
        Log.w(TAG, "SherpaOnnx engine is not wired yet. languageTag=$languageTag")
        callback?.onError(-100, "SherpaOnnxSpeechRecognizerEngine は未実装です")
    }

    override fun stop() = Unit

    override fun cancel() = Unit

    override fun release() = Unit

    companion object {
        private const val TAG = "SherpaOnnxEngine"
    }
}
