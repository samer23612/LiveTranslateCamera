package com.livetranslate.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader

/**
 * Hosts the Live Translate UI (app/src/main/assets/index.html) in a WebView and
 * gives it native powers the WebView lacks: speech recognition, on-device
 * translation (ML Kit), text-to-speech, and saving files to the phone.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private lateinit var speech: SpeechBridge
    private var pendingRequest: PermissionRequest? = null
    private val needed = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    private val askPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            val req = pendingRequest ?: return@registerForActivityResult
            pendingRequest = null
            if (hasPermissions()) req.grant(req.resources) else req.deny()
        }

    private fun hasPermissions(): Boolean = needed.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = FrameLayout(this)
        root.setBackgroundColor(0xFF0E1013.toInt())
        web = WebView(this)
        web.setBackgroundColor(0xFF0E1013.toInt())
        root.addView(
            web,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        setContentView(root)

        // Keep the UI clear of the status bar, camera cutout and gesture bar.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
        }

        // Serve the bundled page from a secure https origin so camera access works.
        val assets = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? = assets.shouldInterceptRequest(request.url)
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    if (hasPermissions()) {
                        request.grant(request.resources)
                    } else {
                        pendingRequest = request
                        askPermissions.launch(needed)
                    }
                }
            }
        }

        speech = SpeechBridge(this, web)
        web.addJavascriptInterface(speech, "AndroidSpeech")
        web.addJavascriptInterface(TranslateBridge(web), "AndroidTranslate")
        web.addJavascriptInterface(FileBridge(this), "AndroidFiles")

        web.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    override fun onStart() {
        super.onStart()
        speech.resume()
    }

    override fun onStop() {
        speech.pause()
        super.onStop()
    }

    override fun onDestroy() {
        speech.destroy()
        web.destroy()
        super.onDestroy()
    }
}
