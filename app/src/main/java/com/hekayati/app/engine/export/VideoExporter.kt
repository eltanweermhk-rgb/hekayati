package com.hekayati.app.engine.export

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import com.hekayati.app.engine.render.MovieSpec
import com.hekayati.app.engine.render.SceneRenderer
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil

/**
 * Renders the film frame by frame straight into the H.264 encoder's input
 * surface (hardware canvas), muxes to MP4, then copies it to the gallery.
 *
 * Phase 1: video only (sound comes in phase 2).
 * Frames are paced at real time: some encoders size their bitrate from the
 * surface timestamps, so rendering faster than 30 fps can lower quality.
 * Output timestamps are rewritten to exact 1/30 s steps.
 */
class VideoExporter(private val context: Context) {

    companion object {
        const val WIDTH = 1280
        const val HEIGHT = 720
        const val FPS = 30
        const val BIT_RATE = 5_000_000
        private const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC
    }

    suspend fun export(spec: MovieSpec, tempFile: File, onProgress: (Float) -> Unit): Uri {
        val format = MediaFormat.createVideoFormat(MIME, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0) // keeps output order == input order
        }

        val codec = MediaCodec.createEncoderByType(MIME)
        var surface: Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStopped = false
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
            codec.start()
            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val drainer = Drainer(codec, muxer, FPS)
            val renderer = SceneRenderer()

            val frames = ceil(spec.totalSeconds * FPS).toInt()
            val startNs = System.nanoTime()
            for (i in 0 until frames) {
                coroutineContext.ensureActive()
                val canvas = surface.lockHardwareCanvas()
                try {
                    renderer.drawMovieFrame(canvas, i.toFloat() / FPS, spec)
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drainer.drain(endOfStream = false)
                onProgress((i + 1f) / frames)

                val targetNs = startNs + (i + 1L) * 1_000_000_000L / FPS
                val waitMs = (targetNs - System.nanoTime()) / 1_000_000L
                if (waitMs > 0) delay(waitMs)
            }
            codec.signalEndOfInputStream()
            drainer.drain(endOfStream = true)
            check(drainer.writtenFrames > 0) { "ماطلعش ولا إطار من المرمّز" }
            muxer.stop()
            muxerStopped = true
        } finally {
            runCatching { codec.stop() }
            codec.release()
            surface?.release()
            val m = muxer
            if (m != null) {
                if (!muxerStopped) runCatching { m.stop() }
                runCatching { m.release() }
            }
        }

        val name = "hekayati_${System.currentTimeMillis()}.mp4"
        return try {
            saveToGallery(tempFile, name)
        } finally {
            tempFile.delete()
        }
    }

    /** Android 10+: no storage permission needed. Lands in Movies/Hekayati. */
    private fun saveToGallery(file: File, displayName: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Hekayati")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: error("ماقدرناش نضيف الفيديو للمعرض")
        try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: error("ماقدرناش نكتب الفيديو")
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    private class Drainer(private val codec: MediaCodec, private val muxer: MediaMuxer, private val fps: Int) {
        private val info = MediaCodec.BufferInfo()
        private var track = -1
        private var started = false
        var writtenFrames = 0
            private set

        fun drain(endOfStream: Boolean) {
            var idleTries = 0
            while (true) {
                val index = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) return
                        if (++idleTries > 300) return // ~3 s safety net
                    }
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        started = true
                    }
                    index >= 0 -> {
                        val buffer = codec.getOutputBuffer(index)
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (buffer != null && info.size > 0 && started) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            info.presentationTimeUs = writtenFrames * 1_000_000L / fps
                            muxer.writeSampleData(track, buffer, info)
                            writtenFrames++
                        }
                        codec.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }
    }
}
