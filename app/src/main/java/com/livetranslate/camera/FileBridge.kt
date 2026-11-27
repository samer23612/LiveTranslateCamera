package com.livetranslate.camera

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import java.io.OutputStream

/**
 * Saves files the page creates. Videos go to Movies/LiveTranslate (visible in
 * the Gallery); subtitle files go to Download/LiveTranslate.
 * The page sends a file in base64 chunks: begin(name, mime) → chunk(...) → end().
 */
class FileBridge(private val act: Activity) {

    private var out: OutputStream? = null
    private var uri: Uri? = null

    @JavascriptInterface
    @Synchronized
    fun begin(name: String, mime: String): Boolean {
        finish(false)
        return try {
            val video = mime.startsWith("video/")
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    (if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_DOWNLOADS) + "/LiveTranslate"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = if (video) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val u = act.contentResolver.insert(collection, values) ?: return false
            uri = u
            out = act.contentResolver.openOutputStream(u)
            out != null
        } catch (e: Exception) {
            false
        }
    }

    @JavascriptInterface
    @Synchronized
    fun chunk(b64: String): Boolean = try {
        val o = out ?: throw IllegalStateException("not open")
        o.write(Base64.decode(b64, Base64.DEFAULT))
        true
    } catch (e: Exception) {
        false
    }

    @JavascriptInterface
    @Synchronized
    fun end(): Boolean = finish(true)

    private fun finish(keep: Boolean): Boolean {
        val u = uri ?: return false
        return try {
            out?.close()
            if (keep) {
                val v = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                act.contentResolver.update(u, v, null, null)
            } else {
                act.contentResolver.delete(u, null, null)
            }
            true
        } catch (e: Exception) {
            false
        } finally {
            out = null
            uri = null
        }
    }

    @JavascriptInterface
    fun copy(text: String) {
        act.runOnUiThread {
            val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Transcript", text))
        }
    }
}
