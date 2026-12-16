package org.freeroots.app.speech

import java.util.Locale

enum class MicrophoneMode { ASK, AUDIO, TRANSCRIBE, AUDIO_AND_TRANSCRIBE }

sealed interface SpeechAvailability {
    data class Available(val languages: Set<String>, val simultaneousAudio: Boolean) : SpeechAvailability
    data object Unavailable : SpeechAvailability
}

interface SpeechSession {
    fun stop()
    fun cancel()
    fun release()
}

interface SpeechRecognitionProvider {
    fun availability(): SpeechAvailability
    fun start(language: Locale, retainAudio: Boolean, listener: Listener): SpeechSession

    interface Listener {
        fun partial(text: String)
        fun final(text: String)
        fun failed()
    }
}

object UnavailableSpeechProvider : SpeechRecognitionProvider {
    override fun availability(): SpeechAvailability = SpeechAvailability.Unavailable
    override fun start(language: Locale, retainAudio: Boolean, listener: SpeechRecognitionProvider.Listener): SpeechSession =
        throw UnsupportedOperationException("On-device speech recognition is unavailable")
}
