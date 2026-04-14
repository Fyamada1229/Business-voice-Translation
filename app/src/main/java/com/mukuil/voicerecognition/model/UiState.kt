package com.mukuil.voicerecognition.model

enum class UiMode {
    Idle,
    PreparingEngine,
    PreparingTranslation,
    Listening,
    Result,
    Error
}

data class UiState(
    val mode: UiMode = UiMode.Idle,
    val preparingMessage: String? = null,
    val hasAudioPermission: Boolean = false,
    val partialResult: String = "",
    val finalResult: String = "",
    val history: List<String> = emptyList(),
    val errorMessage: String? = null,
    val logFilePath: String = "",
    val logPullCommand: String = ""
)
