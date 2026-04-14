package com.mukuil.voicerecognition.speech

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SpeechRecognitionLogWriter(context: Context) {

    private val appContext = context.applicationContext
    private val logDirectory: File = File(appContext.filesDir, "logs")
    private val currentLogFile = File(logDirectory, CURRENT_LOG_FILE_NAME)

    val filePath: String
        get() = currentLogFile.absolutePath

    init {
        ensureFilePrepared()
        logInfo(
            "logger initialized: sdk=${Build.VERSION.SDK_INT}, device=${Build.MANUFACTURER}/${Build.MODEL}, package=${appContext.packageName}"
        )
        Log.i(TAG, "speech log path: $filePath")
    }

    fun logInfo(message: String) {
        append("INFO", message)
    }

    fun logWarn(message: String) {
        append("WARN", message)
    }

    fun logSpeechError(code: Int, message: String, details: String? = null) {
        val suffix = if (details.isNullOrBlank()) {
            ""
        } else {
            ", details=${normalize(details)}"
        }
        append("ERROR", "speech_error code=$code, message=${normalize(message)}$suffix")
    }

    @Synchronized
    private fun append(level: String, message: String) {
        try {
            ensureFilePrepared()
            rotateIfNeeded()
            val line = "${timestamp()} [$level] ${normalize(message)}\n"
            currentLogFile.appendText(line, StandardCharsets.UTF_8)
        } catch (_: Throwable) {
            // Ignore file IO errors to avoid impacting recognition flow.
        }
    }

    private fun ensureFilePrepared() {
        if (!logDirectory.exists()) {
            logDirectory.mkdirs()
        }
        if (!currentLogFile.exists()) {
            currentLogFile.createNewFile()
        }
    }

    private fun rotateIfNeeded() {
        if (currentLogFile.length() < MAX_FILE_SIZE_BYTES) {
            return
        }

        val previousLogFile = File(logDirectory, PREVIOUS_LOG_FILE_NAME)
        if (previousLogFile.exists()) {
            previousLogFile.delete()
        }
        currentLogFile.copyTo(target = previousLogFile, overwrite = true)
        currentLogFile.writeText("", StandardCharsets.UTF_8)
    }

    private fun timestamp(): String = DATE_FORMAT.format(Date())

    private fun normalize(text: String): String {
        return text
            .replace("\n", " ")
            .replace("\r", " ")
            .trim()
    }

    companion object {
        private const val TAG = "SpeechLogWriter"
        private const val CURRENT_LOG_FILE_NAME = "speech_recognition.log"
        private const val PREVIOUS_LOG_FILE_NAME = "speech_recognition.previous.log"
        private const val MAX_FILE_SIZE_BYTES = 512 * 1024L
        private val DATE_FORMAT = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }
}