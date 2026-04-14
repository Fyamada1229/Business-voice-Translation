package com.mukuil.voicerecognition.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

class AndroidSpeechRecognizerEngine(
    private val context: Context
) : SpeechRecognizerEngine {

    private var callback: SpeechRecognizerEngine.Callback? = null
    private var recognizer: SpeechRecognizer? = null
    private var isListening: Boolean = false

    override fun setCallback(callback: SpeechRecognizerEngine.Callback?) {
        this.callback = callback
    }

    override fun start(languageTag: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            callback?.onError(-1, "端末で音声認識が利用できません")
            return
        }

        if (!ensureRecognizer()) {
            return
        }
        if (isListening) {
            Log.d(TAG, "start ignored: already listening")
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        try {
            recognizer?.startListening(intent)
            isListening = true
        } catch (securityException: SecurityException) {
            callback?.onError(-2, "マイク権限がありません")
        } catch (throwable: Throwable) {
            callback?.onError(-3, "音声認識開始に失敗しました: ${throwable.message ?: "unknown"}")
        }
    }

    override fun stop() {
        if (!isListening) {
            return
        }

        recognizer?.stopListening()
        isListening = false
    }

    override fun cancel() {
        recognizer?.cancel()
        isListening = false
    }

    override fun release() {
        recognizer?.destroy()
        recognizer = null
        isListening = false
    }

    private fun ensureRecognizer(): Boolean {
        if (recognizer != null) {
            return true
        }

        return try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(
                    object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            callback?.onReadyForSpeech()
                        }

                        override fun onBeginningOfSpeech() {
                            callback?.onBeginningOfSpeech()
                        }

                        override fun onRmsChanged(rmsdB: Float) = Unit

                        override fun onBufferReceived(buffer: ByteArray?) = Unit

                        override fun onEndOfSpeech() {
                            callback?.onEndOfSpeech()
                            isListening = false
                        }

                        override fun onError(error: Int) {
                            isListening = false
                            callback?.onError(error, mapSpeechError(error))
                        }

                        override fun onResults(results: Bundle?) {
                            isListening = false
                            callback?.onFinalResult(extractBestText(results))
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            callback?.onPartialResult(extractBestText(partialResults))
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    }
                )
            }
            true
        } catch (securityException: SecurityException) {
            callback?.onError(-2, "マイク権限がありません")
            false
        } catch (throwable: Throwable) {
            callback?.onError(-4, "音声認識エンジンの初期化に失敗しました: ${throwable.message ?: "unknown"}")
            false
        }
    }

    private fun extractBestText(bundle: Bundle?): String {
        if (bundle == null) {
            return ""
        }

        val candidates = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        return candidates?.firstOrNull().orEmpty()
    }

    private fun mapSpeechError(code: Int): String {
        return when (code) {
            SpeechRecognizer.ERROR_AUDIO -> "音声入力でエラーが発生しました"
            SpeechRecognizer.ERROR_CLIENT -> "クライアントエラーが発生しました"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "マイク権限が不足しています"
            SpeechRecognizer.ERROR_NETWORK -> "ネットワークエラーが発生しました"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ネットワークがタイムアウトしました"
            SpeechRecognizer.ERROR_NO_MATCH -> "音声を認識できませんでした"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "認識エンジンが使用中です"
            SpeechRecognizer.ERROR_SERVER -> "サーバーエラーが発生しました"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "音声入力のタイムアウトです"
            10 -> "端末の音声認識サービスに接続できませんでした"
            11 -> "音声認識サービスがビジー状態です"
            12 -> "言語のサポートがありません"
            13 -> "言語の設定に問題があります"
            else -> "不明なエラーです (code=$code)"
        }
    }

    companion object {
        private const val TAG = "AndroidSpeechEngine"
    }
}
