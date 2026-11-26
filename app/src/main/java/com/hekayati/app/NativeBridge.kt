package com.hekayati.app

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Called from the web app (window.HekayatiNative). The finished film arrives in
 * base64 chunks, is written to a temp file, then copied into the gallery
 * (Movies/Hekayati). Nothing is sent anywhere else.
 */
class NativeBridge(private val activity: Activity) {

    private class Session(val file: File, val out: FileOutputStream, val ext: String)

    private val sessions = ConcurrentHashMap<String, Session>()

    @JavascriptInterface
    fun beginVideo(ext: String): String {
        val safeExt = if (ext == "mp4") "mp4" else "webm"
        val id = UUID.randomUUID().toString()
        val file = File(activity.cacheDir, "film_$id.$safeExt")
        sessions[id] = Session(file, FileOutputStream(file), safeExt)
        return id
    }

    @JavascriptInterface
    fun appendVideo(id: String, base64: String) {
        sessions[id]?.out?.write(Base64.decode(base64, Base64.DEFAULT))
    }

    @JavascriptInterface
    fun finishVideo(id: String): String {
        val s = sessions.remove(id) ?: return result(false, error = "الفيديو ضاع، جرّب تاني")
        return try {
            s.out.close()
            val uri = saveToGallery(s.file, s.ext)
            result(true, uri = uri.toString())
        } catch (e: Exception) {
            result(false, error = "ماقدرناش نحفظ الفيديو في المعرض")
        } finally {
            s.file.delete()
        }
    }

    @JavascriptInterface
    fun openVideo(uri: String) {
        activity.runOnUiThread {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse(uri), "video/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            runCatching { activity.startActivity(intent) }
        }
    }

    private fun saveToGallery(file: File, ext: String): Uri {
        val resolver = activity.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "hekayati_${System.currentTimeMillis()}.$ext")
            put(MediaStore.Video.Media.MIME_TYPE, if (ext == "mp4") "video/mp4" else "video/webm")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Hekayati")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: error("insert failed")
        try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("no stream")
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    private fun result(ok: Boolean, uri: String? = null, error: String? = null): String =
        JSONObject().apply {
            put("ok", ok)
            if (uri != null) put("uri", uri)
            if (error != null) put("error", error)
        }.toString()
}
