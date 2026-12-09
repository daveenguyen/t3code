package dev.daveenguyen.orbit

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

internal class Dictation(
    private val context: Context,
    private val onText: (String) -> Unit,
    private val onState: (Boolean, String) -> Unit,
) : RecognitionListener {
    private var recognizer: SpeechRecognizer? = null
    private var active = false
    private val timeout = android.os.Handler(android.os.Looper.getMainLooper())
    private val timeoutAction = Runnable {
        cancel()
        onState(false, "Recognition timed out. Your partial draft is kept; tap Dictate to retry.")
    }

    fun start() {
        if (active) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onState(false, "No Android speech service is installed. Use the T3 voice controls or type a draft.")
            return
        }
        recognizer?.destroy()
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).also {
                it.setRecognitionListener(this)
            }
            active = true
            onState(true, "Listening… tap Stop when finished.")
            recognizer?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            })
            timeout.postDelayed(timeoutAction, 120_000)
        } catch (_: RuntimeException) {
            cancel()
            onState(false, "Could not start speech recognition. Check Android voice input settings.")
        }
    }

    fun stop() {
        if (!active) return
        onState(true, "Finishing transcript…")
        recognizer?.stopListening()
        timeout.removeCallbacks(timeoutAction)
        timeout.postDelayed(timeoutAction, 15_000)
    }

    fun cancel() {
        active = false
        timeout.removeCallbacks(timeoutAction)
        recognizer?.cancel()
        onState(false, "Dictation stopped. Review your draft before inserting.")
    }

    fun close() {
        active = false
        timeout.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
    }

    override fun onResults(results: Bundle?) {
        if (!active) return
        results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onText)
        active = false
        timeout.removeCallbacks(timeoutAction)
        onState(false, "Review the draft, then insert it. Nothing has been sent.")
    }

    override fun onPartialResults(partialResults: Bundle?) {
        if (active) partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()?.let(onText)
    }

    override fun onError(error: Int) {
        if (!active) return
        active = false
        timeout.removeCallbacks(timeoutAction)
        val detail = when (error) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "The speech service could not connect."
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech was recognized. Try again."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The microphone or speech service is busy."
            else -> "Speech recognition failed ($error). Try again or use Android voice input settings."
        }
        onState(false, "$detail Your existing draft is kept.")
    }

    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() { if (active) onState(true, "Finishing transcript…") }
    override fun onEvent(eventType: Int, params: Bundle?) = Unit
}
