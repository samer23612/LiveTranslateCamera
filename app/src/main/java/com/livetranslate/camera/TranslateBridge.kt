package com.livetranslate.camera

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import org.json.JSONObject

/**
 * On-device translation with Google ML Kit. Each language pack (~30 MB)
 * downloads once, then works offline. Replies with
 * window.onNativeTranslate(id, text, error) and progress with window.onNativeModel(state).
 */
class TranslateBridge(private val web: WebView) {

    private val main = Handler(Looper.getMainLooper())
    private val clients = HashMap<String, Translator>()
    private val ready = HashSet<String>()

    @JavascriptInterface
    fun supported(tag: String): Boolean = TranslateLanguage.fromLanguageTag(tag) != null

    @JavascriptInterface
    fun translate(id: Int, text: String, src: String, dst: String) {
        main.post { run(id, text, src, dst) }
    }

    private fun run(id: Int, text: String, src: String, dst: String) {
        val s = TranslateLanguage.fromLanguageTag(src)
        val d = TranslateLanguage.fromLanguageTag(dst)
        if (s == null || d == null) {
            reply(id, null, "unsupported"); return
        }
        val key = "$s>$d"
        val client = clients.getOrPut(key) {
            Translation.getClient(
                TranslatorOptions.Builder().setSourceLanguage(s).setTargetLanguage(d).build()
            )
        }
        if (ready.contains(key)) {
            translateWith(client, id, text); return
        }
        state("downloading")
        client.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                ready.add(key)
                state("ready")
                translateWith(client, id, text)
            }
            .addOnFailureListener { reply(id, null, "download") }
    }

    private fun translateWith(client: Translator, id: Int, text: String) {
        client.translate(text)
            .addOnSuccessListener { result -> reply(id, result, null) }
            .addOnFailureListener { reply(id, null, "failed") }
    }

    private fun q(s: String?): String = if (s == null) "null" else JSONObject.quote(s)

    private fun reply(id: Int, text: String?, err: String?) {
        web.evaluateJavascript("window.onNativeTranslate&&window.onNativeTranslate($id,${q(text)},${q(err)})", null)
    }

    private fun state(s: String) {
        web.evaluateJavascript("window.onNativeModel&&window.onNativeModel(${q(s)})", null)
    }
}
