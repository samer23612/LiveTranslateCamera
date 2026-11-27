package com.livetranslate.camera

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject
import java.util.Locale

/**
 * Continuous speech-to-text using Android's SpeechRecognizer.
 * Sends results to the page as window.onNativeSpeech(type, text),
 * where type is "partial", "final", "state" or "error".
 * Also speaks translations aloud with TextToSpeech.
 */
class SpeechBridge(private val act: Activity, private val web: WebView) : RecognitionListener {

    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var lang = "en-US"
    private var active = false
    private var paused = false
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val restart = Runnable { begin() }

    @JavascriptInterface
    fun available(): Boolean = SpeechRecognizer.isRecognitionAvailable(act)

    @JavascriptInterface
    fun start(language: String) {
        main.post {
            lang = language
            active = true
            recognizer?.cancel()
            schedule(150)
        }
    }

    @JavascriptInterface
    fun stop() {
        main.post {
            active = false
            main.removeCallbacks(restart)
            recognizer?.cancel()
        }
    }

    @JavascriptInterface
    fun speak(text: String, language: String) {
        main.post {
            if (tts == null) {
                tts = TextToSpeech(act) { status ->
                    ttsReady = status == TextToSpeech.SUCCESS
                    if (ttsReady) say(text, language)
                }
            } else if (ttsReady) {
                say(text, language)
            }
        }
    }

    private fun say(text: String, language: String) {
        val t = tts ?: return
        t.language = Locale.forLanguageTag(language)
        t.speak(text, TextToSpeech.QUEUE_ADD, null, "lt" + System.nanoTime())
    }

    private fun begin() {
        if (!active || paused) return
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(act).also {
            it.setRecognitionListener(this)
            recognizer = it
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }
        try {
            r.startListening(intent)
        } catch (e: Exception) {
            schedule(800)
        }
    }

    private fun schedule(ms: Long) {
        main.removeCallbacks(restart)
        main.postDelayed(restart, ms)
    }

    private fun emit(type: String, text: String) {
        val js = "window.onNativeSpeech&&window.onNativeSpeech(" +
            JSONObject.quote(type) + "," + JSONObject.quote(text) + ")"
        main.post { web.evaluateJavascript(js, null) }
    }

    private fun firstResult(b: Bundle?): String =
        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()

    override fun onReadyForSpeech(params: Bundle?) = emit("state", "listening")
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    override fun onPartialResults(partialResults: Bundle?) {
        val t = firstResult(partialResults)
        if (t.isNotEmpty()) emit("partial", t)
    }

    override fun onResults(results: Bundle?) {
        val t = firstResult(results)
        if (t.isNotEmpty()) emit("final", t)
        schedule(60) // keep listening
    }

    override fun onError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                active = false; emit("error", "permission")
            }
            12, 13 -> { // ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE
                active = false; emit("error", "language")
            }
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> schedule(60)
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> {
                emit("error", "network"); schedule(1500)
            }
            SpeechRecognizer.ERROR_AUDIO -> {
                emit("error", "audio"); schedule(1000)
            }
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> {
                recognizer?.destroy(); recognizer = null; schedule(500)
            }
            else -> {
                emit("error", "code$error"); schedule(700)
            }
        }
    }

    fun pause() {
        paused = true
        main.removeCallbacks(restart)
        recognizer?.cancel()
    }

    fun resume() {
        paused = false
        if (active) schedule(300)
    }

    fun destroy() {
        main.removeCallbacks(restart)
        recognizer?.destroy()
        recognizer = null
        tts?.shutdown()
        tts = null
    }
}
