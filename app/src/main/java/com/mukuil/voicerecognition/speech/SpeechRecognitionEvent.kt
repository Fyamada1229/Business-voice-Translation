package com.mukuil.voicerecognition.speech

sealed interface SpeechRecognitionEvent {
    data object Ready : SpeechRecognitionEvent
    data object SpeechStarted : SpeechRecognitionEvent
    data object SpeechEnded : SpeechRecognitionEvent
    data class PartialResult(val text: String) : SpeechRecognitionEvent
    data class FinalResult(val text: String) : SpeechRecognitionEvent
    data class Error(val code: Int, val message: String) : SpeechRecognitionEvent
}
