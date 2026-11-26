package com.hekayati.app.engine.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.hekayati.app.engine.anim.Motion
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Everything needed to draw the film. Phase 1: one scene. */
data class MovieSpec(
    val title: String,
    val background: Background,
    val motion: Motion,
    val sceneSeconds: Float,
    val character: Bitmap?,
) {
    val totalSeconds: Float get() = INTRO_SECONDS + sceneSeconds + OUTRO_SECONDS

    companion object {
        const val INTRO_SECONDS = 1.8f
        const val OUTRO_SECONDS = 2.0f
    }
}

/**
 * The single drawing engine used by BOTH the on-screen preview and the video
 * exporter, so the child sees exactly what will be exported.
 * Draws into a fixed 1280×720 stage; callers scale the canvas.
 */
class SceneRenderer {
    companion object {
        const val W = 1280f
        const val H = 720f
        const val GROUND_Y = H * 0.86f
        private const val MESH_ROWS = 24
    }

    private val background = BackgroundPainter()
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2E000000 }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val overlay = Paint()
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1B1B2F.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val vertices = FloatArray((MESH_ROWS + 1) * 2 * 2)

    /** Just the scene, looping, for the editor preview. */
    fun drawScene(c: Canvas, bg: Background, character: Bitmap?, motion: Motion, t: Float, sceneSeconds: Float) {
        background.draw(c, bg, t)
        if (character != null) drawCharacter(c, character, motion, t, sceneSeconds)
    }

    /** One frame of the full film: title card → scene → "النهاية". */
    fun drawMovieFrame(c: Canvas, time: Float, spec: MovieSpec) {
        val intro = MovieSpec.INTRO_SECONDS
        when {
            time < intro -> {
                titleCard(c, spec.title.ifBlank { "فيلمي" }, 58f, min(1f, 0.6f + time * 0.8f))
                // fade to black during the last 0.3 s of the title
                val fadeOut = ((time - (intro - 0.3f)) / 0.3f).coerceIn(0f, 1f)
                blackOverlay(c, fadeOut)
            }
            time < intro + spec.sceneSeconds -> {
                val t = time - intro
                drawScene(c, spec.background, spec.character, spec.motion, t, spec.sceneSeconds)
                blackOverlay(c, (1f - t / 0.35f).coerceIn(0f, 1f))
            }
            else -> {
                val e = time - intro - spec.sceneSeconds
                titleCard(c, "النهاية", 140f, min(1f, 0.4f + e * 1.5f))
            }
        }
    }

    private fun drawCharacter(c: Canvas, img: Bitmap, motion: Motion, t: Float, sceneSeconds: Float) {
        var h = H * 0.5f
        var w = img.width * h / img.height
        if (w > W * 0.42f) {
            w = W * 0.42f
            h = img.height * w / img.width
        }
        val p = motion.pose(t, sceneSeconds, W)

        // "Line boil": a tiny hand-drawn jitter that changes 8 times a second.
        val beat = floor(t * 8f)
        val jitterX = (BackgroundPainter.hash(beat) - 0.5f) * 4f
        val jitterRot = (BackgroundPainter.hash(beat + 9f) - 0.5f) * 0.02f

        // Shadow shrinks as the character goes up.
        val k = max(0.35f, 1f + p.y / 520f)
        val rx = w * 0.36f * k * abs(p.sx)
        val ry = 16f * k
        c.drawOval(p.x - rx, GROUND_Y + 4 - ry, p.x + rx, GROUND_Y + 4 + ry, shadow)

        c.save()
        c.translate(p.x + jitterX, GROUND_Y + p.y)
        c.rotate(Math.toDegrees((p.rot + jitterRot).toDouble()).toFloat())
        c.scale(p.sx * p.flip, p.sy)

        // A 1×N mesh: each row can shift sideways, so the body bends while the feet stay.
        for (i in 0..MESH_ROWS) {
            val f = 1f - i.toFloat() / MESH_ROWS
            val dx = p.sway * f * f + if (p.wave != 0f) sin(t * 9f + i * 0.6f) * p.wave else 0f
            val y = -h + i * h / MESH_ROWS
            val o = i * 4
            vertices[o] = -w / 2f + dx
            vertices[o + 1] = y
            vertices[o + 2] = w / 2f + dx
            vertices[o + 3] = y
        }
        c.drawBitmapMesh(img, 1, MESH_ROWS, vertices, 0, null, 0, bitmapPaint)
        c.restore()
    }

    private fun titleCard(c: Canvas, text: String, size: Float, scale: Float) {
        c.drawColor(0xFFFFD23F.toInt())
        titlePaint.textSize = size
        var s = scale
        val textWidth = titlePaint.measureText(text)
        if (textWidth * s > W - 120f) s = (W - 120f) / textWidth
        c.save()
        c.translate(W / 2f, H / 2f)
        c.scale(s, s)
        c.drawText(text, 0f, size / 3f, titlePaint)
        c.restore()
    }

    private fun blackOverlay(c: Canvas, alpha: Float) {
        if (alpha <= 0f) return
        overlay.color = ((alpha * 255).toInt() shl 24)
        c.drawRect(0f, 0f, W, H, overlay)
    }
}
