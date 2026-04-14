package com.mukuil.voicerecognition.model

enum class UiMode {
    Idle,
    Listening,
    Result,
    Error
}

data class UiState(
    val mode: UiMode = UiMode.Idle,
    val hasAudioPermission: Boolean = false,
    val partialResult: String = "",
    val finalResult: String = "",
    val history: List<String> = emptyList(),
    val errorMessage: String? = null
)
