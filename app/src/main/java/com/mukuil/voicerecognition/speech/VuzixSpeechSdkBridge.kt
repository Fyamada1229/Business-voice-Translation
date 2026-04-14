package com.mukuil.voicerecognition.speech

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat

class VuzixSpeechSdkBridge(
    context: Context,
    private val logWriter: SpeechRecognitionLogWriter
) {
    interface Callback {
        fun onSessionReady()
        fun onPhraseRecognized(text: String)
        fun onError(code: Int, message: String)
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var callback: Callback? = null
    private var receiverRegistered: Boolean = false
    private var listening: Boolean = false
    private var watchdogToken: Long = 0L
    private var hasActivated: Boolean = false
    private var lastCommandList: List<String> = emptyList()

    private val voiceCommandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action != ACTION_VOICE_COMMAND && action != ACTION_SPEECH_STATUS) {
                return
            }

            val phrase = extractPhrase(intent)
            val isActive = intent.getBooleanExtra(EXTRA_ACTIVE, false)

            if (action == ACTION_SPEECH_STATUS) {
                lastCommandList = extractCommandList(intent)
            }

            logWriter.logInfo(
                "Vuzix broadcast: action=$action, active=$isActive, phrase='${sanitizeForLog(phrase)}', extras=${describeExtras(intent)}"
            )

            if (isActive && listening) {
                if (!hasActivated) {
                    hasActivated = true
                    callback?.onSessionReady()
                }
                scheduleWatchdog(PHRASE_WATCHDOG_TIMEOUT_MS)
            }

            if (phrase.isNotBlank()) {
                listening = false
                hasActivated = false
                cancelWatchdog()
                callback?.onPhraseRecognized(phrase)
                return
            }

            if (!isActive && listening && hasActivated) {
                listening = false
                hasActivated = false
                cancelWatchdog()
                if (lastCommandList.isNotEmpty()) {
                    callback?.onError(
                        -13,
                        "Vuzix はコマンド認識モードです。日本語の自由文は返せません。音声認識設定でディクテーションを有効化してください"
                    )
                } else {
                    callback?.onError(-11, "Vuzix 音声認識で結果が取得できませんでした")
                }
            }
        }
    }

    fun setCallback(callback: Callback?) {
        this.callback = callback
    }

    fun isAvailable(): Boolean {
        return findClientClass() != null
    }

    fun startSession(): Boolean {
        if (!isAvailable()) {
            return false
        }

        ensureReceiver()

        return try {
            invokeEnableRecognizer(true)
            invokeTriggerVoiceAudio(true)
            listening = true
            hasActivated = false
            lastCommandList = emptyList()
            scheduleWatchdog(SESSION_READY_WATCHDOG_TIMEOUT_MS)
            logWriter.logInfo("VuzixSpeechClient trigger requested")
            true
        } catch (throwable: Throwable) {
            logWriter.logWarn("VuzixSpeechClient start failed: ${throwable.message ?: "unknown"}")
            callback?.onError(
                -10,
                "Vuzix 音声認識の開始に失敗しました: ${throwable.message ?: "unknown"}"
            )
            false
        }
    }

    fun stopSession() {
        if (!listening) {
            return
        }

        cancelWatchdog()
        listening = false
        hasActivated = false
        lastCommandList = emptyList()

        try {
            invokeTriggerVoiceAudio(false)
            logWriter.logInfo("VuzixSpeechClient stop trigger requested")
        } catch (throwable: Throwable) {
            logWriter.logWarn("VuzixSpeechClient stop failed: ${throwable.message ?: "unknown"}")
        }
    }

    fun release() {
        cancelWatchdog()
        listening = false
        hasActivated = false
        lastCommandList = emptyList()

        if (receiverRegistered) {
            try {
                appContext.unregisterReceiver(voiceCommandReceiver)
            } catch (_: Throwable) {
                // Keep release best-effort.
            }
            receiverRegistered = false
        }
    }

    private fun ensureReceiver() {
        if (receiverRegistered) {
            return
        }

        val filter = IntentFilter().apply {
            addAction(ACTION_VOICE_COMMAND)
            addAction(ACTION_SPEECH_STATUS)
        }
        ContextCompat.registerReceiver(
            appContext,
            voiceCommandReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        receiverRegistered = true
        logWriter.logInfo("Vuzix voice receiver registered")
    }

    fun openSpeechSettingsIfAvailable(): Boolean {
        return try {
            invokeStatic(
                methodName = METHOD_START_GLOBAL_SPEECH_SETTINGS,
                parameterTypes = arrayOf(Context::class.java),
                args = arrayOf(appContext)
            )
            logWriter.logInfo("Vuzix speech settings launched")
            true
        } catch (throwable: Throwable) {
            logWriter.logWarn("Failed to launch Vuzix speech settings: ${throwable.message ?: "unknown"}")
            false
        }
    }

    private fun scheduleWatchdog(timeoutMs: Long) {
        val token = SystemClock.elapsedRealtime()
        watchdogToken = token
        mainHandler.postDelayed({
            if (watchdogToken != token || !listening) {
                return@postDelayed
            }

            listening = false
            hasActivated = false
            callback?.onError(
                -12,
                "Vuzix 音声認識の応答がありません。Speech サービス設定を確認してください"
            )
        }, timeoutMs)
    }

    private fun cancelWatchdog() {
        watchdogToken = 0L
    }

    private fun extractPhrase(intent: Intent): String {
        val direct = intent.getStringExtra(EXTRA_PHRASE).orEmpty().trim()
        if (direct.isNotBlank()) {
            return direct
        }

        val extras = intent.extras ?: return ""
        val bundleKey = extras.keySet().firstOrNull { key ->
            key.equals(EXTRA_PHRASE, ignoreCase = true) || key.contains("phrase", ignoreCase = true)
        } ?: return ""

        return extras.getString(bundleKey).orEmpty().trim()
    }

    private fun extractCommandList(intent: Intent): List<String> {
        val extras = intent.extras ?: return emptyList()
        val array = extras.getStringArray(EXTRA_COMMAND_LIST)
        if (array != null && array.isNotEmpty()) {
            return array.filter { it.isNotBlank() }
        }

        @Suppress("UNCHECKED_CAST")
        val list = extras.get(EXTRA_COMMAND_LIST) as? ArrayList<String>
        return list?.filter { it.isNotBlank() } ?: emptyList()
    }

    private fun describeExtras(intent: Intent): String {
        val extras = intent.extras ?: return "{}"
        if (extras.isEmpty) {
            return "{}"
        }

        return extras.keySet()
            .sorted()
            .joinToString(prefix = "{", postfix = "}") { key ->
                val value = extras.get(key)
                val normalized = when (value) {
                    is IntArray -> value.joinToString(prefix = "[", postfix = "]")
                    is LongArray -> value.joinToString(prefix = "[", postfix = "]")
                    is FloatArray -> value.joinToString(prefix = "[", postfix = "]")
                    is DoubleArray -> value.joinToString(prefix = "[", postfix = "]")
                    is BooleanArray -> value.joinToString(prefix = "[", postfix = "]")
                    is Array<*> -> value.joinToString(prefix = "[", postfix = "]") { item -> item?.toString().orEmpty() }
                    else -> value?.toString().orEmpty()
                }
                "$key=${sanitizeForLog(normalized)}"
            }
    }

    private fun invokeEnableRecognizer(enabled: Boolean) {
        runCatching {
            invokeStatic(
                methodName = METHOD_ENABLE_RECOGNIZER,
                parameterTypes = arrayOf(Context::class.java, Boolean::class.javaPrimitiveType!!),
                args = arrayOf(appContext, enabled)
            )
        }.onFailure {
            invokeStatic(
                methodName = METHOD_ENABLE_RECOGNIZER,
                parameterTypes = arrayOf(Boolean::class.javaPrimitiveType!!),
                args = arrayOf(enabled)
            )
        }
    }

    private fun invokeTriggerVoiceAudio(triggered: Boolean) {
        runCatching {
            invokeStatic(
                methodName = METHOD_TRIGGER_VOICE_AUDIO,
                parameterTypes = arrayOf(Context::class.java, Boolean::class.javaPrimitiveType!!),
                args = arrayOf(appContext, triggered)
            )
        }.onFailure {
            invokeStatic(
                methodName = METHOD_TRIGGER_VOICE_AUDIO,
                parameterTypes = arrayOf(Context::class.java),
                args = arrayOf(appContext)
            )
        }
    }

    private fun findClientClass(): Class<*>? {
        return try {
            Class.forName(VUZIX_SDK_CLIENT_CLASS)
        } catch (_: Throwable) {
            null
        }
    }

    private fun invokeStatic(methodName: String, parameterTypes: Array<Class<*>>, args: Array<Any?>): Any? {
        val clazz = findClientClass()
            ?: throw IllegalStateException("VuzixSpeechClient class is not available")

        val method = clazz.getMethod(methodName, *parameterTypes)
        return method.invoke(null, *args)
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
        private const val VUZIX_SDK_CLIENT_CLASS =
            "com.vuzix.sdk.speechrecognitionservice.VuzixSpeechClient"
        private const val METHOD_ENABLE_RECOGNIZER = "EnableRecognizer"
        private const val METHOD_TRIGGER_VOICE_AUDIO = "TriggerVoiceAudio"
        private const val METHOD_START_GLOBAL_SPEECH_SETTINGS = "startGlobalSpeechSettingsActivity"

        private const val ACTION_VOICE_COMMAND = "com.vuzix.action.VOICE_COMMAND"
        private const val ACTION_SPEECH_STATUS = "com.vuzix.action.SPEECH_STATUS"
        private const val EXTRA_PHRASE = "phrase"
        private const val EXTRA_ACTIVE = "active"
        private const val EXTRA_COMMAND_LIST = "command_list"

        private const val SESSION_READY_WATCHDOG_TIMEOUT_MS = 8_000L
        private const val PHRASE_WATCHDOG_TIMEOUT_MS = 30_000L
    }
}
