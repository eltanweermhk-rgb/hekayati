package com.hekayati.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** All project media lives in the app's private storage (filesDir). */
class FileStore(private val context: Context) {
    private val characterDir = File(context.filesDir, "characters").apply { mkdirs() }

    /** Saves the cut-out PNG and the enhanced source JPEG; returns (cutoutPath, sourcePath). */
    fun saveCharacter(cutout: Bitmap, source: Bitmap): Pair<String, String> {
        val id = UUID.randomUUID().toString()
        val cutoutFile = File(characterDir, "$id.png")
        FileOutputStream(cutoutFile).use { cutout.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val sourceFile = File(characterDir, "$id-source.jpg")
        FileOutputStream(sourceFile).use { source.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return cutoutFile.absolutePath to sourceFile.absolutePath
    }

    fun loadBitmap(path: String, maxSide: Int = 0): Bitmap? {
        if (!File(path).exists()) return null
        if (maxSide <= 0) return BitmapFactory.decodeFile(path)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    fun newCaptureFile(): File = File(context.cacheDir, "capture_${System.currentTimeMillis()}.jpg")

    fun newExportFile(): File = File(context.cacheDir, "export_${System.currentTimeMillis()}.mp4")
}
