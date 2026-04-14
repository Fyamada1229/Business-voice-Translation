package com.mukuil.voicerecognition.speech

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.util.Log

class AndroidSpeechRecognizerEngine(
    private val context: Context,
    private val logWriter: SpeechRecognitionLogWriter = SpeechRecognitionLogWriter(context)
) : SpeechRecognizerEngine {

    private var callback: SpeechRecognizerEngine.Callback? = null
    private val vuzixBridge = VuzixSpeechSdkBridge(context, logWriter)
    private var recognizer: SpeechRecognizer? = null
    private var isUsingVuzixFallback: Boolean = false
    private var isListening: Boolean = false
    private var sessionStartAtMs: Long = 0L
    private var startWatchdogToken: Long = 0L
    private var hasSessionCallback: Boolean = false
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        vuzixBridge.setCallback(
            object : VuzixSpeechSdkBridge.Callback {
                override fun onSessionReady() {
                    isListening = true
                    callback?.onReadyForSpeech()
                    callback?.onBeginningOfSpeech()
                }

                override fun onPhraseRecognized(text: String) {
                    isListening = false
                    callback?.onFinalResult(text)
                    callback?.onEndOfSpeech()
                }

                override fun onError(code: Int, message: String) {
                    isUsingVuzixFallback = false
                    if (code == -11 || code == -12 || code == -13) {
                        vuzixBridge.openSpeechSettingsIfAvailable()
                    }
                    reportError(code, message)
                }
            }
        )
    }

    override fun setCallback(callback: SpeechRecognizerEngine.Callback?) {
        this.callback = callback
        logWriter.logInfo("setCallback: ${callback != null}")
    }

    override fun start(languageTag: String) {
        val isRecognitionAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        if (!isRecognitionAvailable) {
            val warning = "SpeechRecognizer.isRecognitionAvailable=false. Vuzix fallback を試行します"
            Log.w(TAG, warning)
            logWriter.logWarn(warning)

            if (vuzixBridge.startSession()) {
                isUsingVuzixFallback = true
                sessionStartAtMs = SystemClock.elapsedRealtime()
                logWriter.logInfo("VuzixSpeechClient fallback started")
                return
            }
        }

        logWriter.logInfo("start requested: languageTag=$languageTag, listening=$isListening, available=$isRecognitionAvailable")

        if (isUsingVuzixFallback && isListening) {
            logWriter.logInfo("start ignored: Vuzix fallback already listening")
            return
        }

        if (!ensureRecognizer()) {
            return
        }

        isUsingVuzixFallback = false

        if (isListening) {
            val listeningElapsed = SystemClock.elapsedRealtime() - sessionStartAtMs
            if (listeningElapsed >= STUCK_LISTENING_FORCE_RESET_MS) {
                val warning = "listening state appears stuck (${listeningElapsed}ms). force reset"
                Log.w(TAG, warning)
                logWriter.logWarn(warning)
                resetRecognizer("stuck-listening")
                if (!ensureRecognizer()) {
                    return
                }
            } else {
                Log.d(TAG, "start ignored: already listening")
                logWriter.logInfo("start ignored: already listening")
                return
            }
        }

        if (recognizer == null) {
            Log.d(TAG, "start ignored: already listening")
            logWriter.logWarn("start aborted: recognizer is null")
            reportError(-4, "音声認識エンジンの初期化に失敗しました: recognizer is null")
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        try {
            recognizer?.startListening(intent)
            isListening = true
            sessionStartAtMs = SystemClock.elapsedRealtime()
            hasSessionCallback = false
            scheduleStartWatchdog()
            logWriter.logInfo("startListening called")
        } catch (securityException: SecurityException) {
            reportError(-2, "マイク権限がありません", securityException)
        } catch (throwable: Throwable) {
            reportError(-3, "音声認識開始に失敗しました: ${throwable.message ?: "unknown"}", throwable)
        }
    }

    override fun stop() {
        if (isUsingVuzixFallback) {
            vuzixBridge.stopSession()
            isUsingVuzixFallback = false
            isListening = false
            cancelStartWatchdog()
            return
        }

        if (!isListening) {
            logWriter.logInfo("stop ignored: not listening")
            return
        }

        try {
            recognizer?.stopListening()
            logWriter.logInfo("stopListening called")
        } catch (throwable: Throwable) {
            reportError(-5, "音声認識停止に失敗しました: ${throwable.message ?: "unknown"}", throwable)
        } finally {
            cancelStartWatchdog()
            isListening = false
        }
    }

    override fun cancel() {
        if (isUsingVuzixFallback) {
            vuzixBridge.stopSession()
            isUsingVuzixFallback = false
            isListening = false
            cancelStartWatchdog()
            return
        }

        try {
            recognizer?.cancel()
            logWriter.logInfo("cancel called")
        } catch (throwable: Throwable) {
            reportError(-6, "音声認識キャンセルに失敗しました: ${throwable.message ?: "unknown"}", throwable)
        } finally {
            cancelStartWatchdog()
            isListening = false
        }
    }

    override fun release() {
        vuzixBridge.release()

        try {
            recognizer?.destroy()
            logWriter.logInfo("recognizer destroyed")
        } catch (throwable: Throwable) {
            reportError(-7, "音声認識エンジンの破棄に失敗しました: ${throwable.message ?: "unknown"}", throwable)
        } finally {
            cancelStartWatchdog()
            recognizer = null
            isUsingVuzixFallback = false
            isListening = false
        }
    }

    private fun ensureRecognizer(): Boolean {
        if (recognizer != null) {
            return true
        }

        return try {
            val recognitionServiceComponent = findRecognitionServiceComponent()
            if (recognitionServiceComponent == null && !SpeechRecognizer.isRecognitionAvailable(context)) {
                reportError(
                    -9,
                    "この端末は Android 標準の音声認識サービスが利用できません。端末設定で音声認識サービスの有効化を確認してください"
                )
                return false
            }

            recognizer = if (recognitionServiceComponent == null) {
                logWriter.logWarn("RecognitionService not resolved. fallback to default createSpeechRecognizer")
                SpeechRecognizer.createSpeechRecognizer(context)
            } else {
                logWriter.logInfo("RecognitionService resolved: ${recognitionServiceComponent.flattenToShortString()}")
                SpeechRecognizer.createSpeechRecognizer(context, recognitionServiceComponent)
            }.apply {
                setRecognitionListener(
                    object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            markSessionCallback("onReadyForSpeech")
                            logWriter.logInfo("onReadyForSpeech")
                            callback?.onReadyForSpeech()
                        }

                        override fun onBeginningOfSpeech() {
                            markSessionCallback("onBeginningOfSpeech")
                            logWriter.logInfo("onBeginningOfSpeech")
                            callback?.onBeginningOfSpeech()
                        }

                        override fun onRmsChanged(rmsdB: Float) = Unit

                        override fun onBufferReceived(buffer: ByteArray?) = Unit

                        override fun onEndOfSpeech() {
                            markSessionCallback("onEndOfSpeech")
                            logWriter.logInfo("onEndOfSpeech")
                            callback?.onEndOfSpeech()
                            isListening = false
                        }

                        override fun onError(error: Int) {
                            markSessionCallback("onError")
                            isListening = false
                            val errorMessage = mapSpeechError(error)
                            logWriter.logSpeechError(code = error, message = errorMessage)
                            callback?.onError(error, errorMessage)
                        }

                        override fun onResults(results: Bundle?) {
                            markSessionCallback("onResults")
                            isListening = false
                            val finalText = extractBestText(results)
                            logWriter.logInfo("onResults: text='${sanitizeForLog(finalText)}'")
                            callback?.onFinalResult(finalText)
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            markSessionCallback("onPartialResults")
                            val partialText = extractBestText(partialResults)
                            if (partialText.isNotBlank()) {
                                logWriter.logInfo("onPartialResults: text='${sanitizeForLog(partialText)}'")
                            }
                            callback?.onPartialResult(partialText)
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    }
                )
            }
            logWriter.logInfo("SpeechRecognizer instance initialized")
            true
        } catch (securityException: SecurityException) {
            reportError(-2, "マイク権限がありません", securityException)
            false
        } catch (throwable: Throwable) {
            reportError(-4, "音声認識エンジンの初期化に失敗しました: ${throwable.message ?: "unknown"}", throwable)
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

    private fun reportError(code: Int, message: String, throwable: Throwable? = null) {
        cancelStartWatchdog()
        isListening = false
        val details = throwable?.let { "${it::class.simpleName}: ${it.message ?: "unknown"}" }
        logWriter.logSpeechError(code = code, message = message, details = details)
        if (throwable == null) {
            Log.e(TAG, "error($code): $message")
        } else {
            Log.e(TAG, "error($code): $message", throwable)
        }
        callback?.onError(code, message)
    }

    private fun scheduleStartWatchdog() {
        val token = SystemClock.elapsedRealtime()
        startWatchdogToken = token
        mainHandler.postDelayed({
            if (startWatchdogToken != token) {
                return@postDelayed
            }
            if (!isListening || hasSessionCallback) {
                return@postDelayed
            }

            val timeoutMessage = "認識サービスから応答がありません。音声認識サービス設定を確認してください"
            logWriter.logWarn("start watchdog timeout: no callback in ${START_WATCHDOG_TIMEOUT_MS}ms")
            resetRecognizer("start-watchdog-timeout")
            reportError(-8, timeoutMessage)
        }, START_WATCHDOG_TIMEOUT_MS)
    }

    private fun cancelStartWatchdog() {
        startWatchdogToken = 0L
        hasSessionCallback = false
    }

    private fun markSessionCallback(eventName: String) {
        hasSessionCallback = true
        startWatchdogToken = 0L
        logWriter.logInfo("session callback received: $eventName")
    }

    private fun resetRecognizer(reason: String) {
        logWriter.logWarn("resetRecognizer: $reason")
        cancelStartWatchdog()
        try {
            recognizer?.cancel()
        } catch (_: Throwable) {
            // Keep recovery path best-effort.
        }
        try {
            recognizer?.destroy()
        } catch (_: Throwable) {
            // Keep recovery path best-effort.
        }

        recognizer = null
        isUsingVuzixFallback = false
        isListening = false
        sessionStartAtMs = 0L
    }

    private fun findRecognitionServiceComponent(): ComponentName? {
        return try {
            val queryIntent = Intent(RecognitionService.SERVICE_INTERFACE)
            val services = context.packageManager.queryIntentServices(queryIntent, 0)
            if (services.isEmpty()) {
                logWriter.logWarn("RecognitionService candidates: none")
                null
            } else {
                val candidates = services.mapNotNull { resolveInfo ->
                    val serviceInfo = resolveInfo.serviceInfo ?: return@mapNotNull null
                    ComponentName(serviceInfo.packageName, serviceInfo.name)
                }

                logWriter.logInfo("RecognitionService candidates: ${candidates.joinToString { it.flattenToShortString() }}")

                candidates.firstOrNull { component ->
                    component.packageName == VUZIX_RECOGNITION_PACKAGE
                } ?: candidates.firstOrNull()
            }
        } catch (throwable: Throwable) {
            logWriter.logWarn("RecognitionService resolve failed: ${throwable.message ?: "unknown"}")
            null
        }
    }

    private fun sanitizeForLog(text: String, maxLength: Int = 60): String {
        if (text.isBlank()) {
            return ""
        }

        val flattened = text.replace("\n", " ").replace("\r", " ").trim()
        return if (flattened.length <= maxLength) {
            flattened
        } else {
            flattened.take(maxLength) + "..."
        }
    }

    companion object {
        private const val TAG = "AndroidSpeechEngine"
        private const val START_WATCHDOG_TIMEOUT_MS = 6_000L
        private const val STUCK_LISTENING_FORCE_RESET_MS = 8_000L
        private const val VUZIX_RECOGNITION_PACKAGE = "com.vuzix.speechrecognitionservice"
    }
}
