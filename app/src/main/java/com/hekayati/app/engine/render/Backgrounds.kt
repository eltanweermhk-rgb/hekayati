package com.hekayati.app.engine.render

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

enum class Background(val key: String, val label: String) {
    GARDEN("garden", "جنينة"),
    SEA("sea", "بحر"),
    SPACE("space", "فضاء"),
    NIGHT("night", "ليل"),
    PARTY("party", "حفلة");

    companion object {
        fun of(key: String): Background = entries.firstOrNull { it.key == key } ?: GARDEN
    }
}

/** Animated painted scenery. Everything is drawn in a 1280×720 stage space. */
class BackgroundPainter {
    private val w = SceneRenderer.W
    private val h = SceneRenderer.H
    private val gy = SceneRenderer.GROUND_Y

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val gradient = Paint()
    private val path = Path()
    private val shaders = HashMap<String, Shader>()

    private val rnd = Random(7)
    private val stars = List(90) { floatArrayOf(rnd.nextFloat() * w, rnd.nextFloat() * h * 0.75f, rnd.nextFloat() * 2.5f + 1f, rnd.nextFloat() * 6f) }
    private val confettiColors = intArrayOf(0xFFFF5A36.toInt(), 0xFF3FA9F5.toInt(), 0xFFFFD23F.toInt(), 0xFF45C46B.toInt(), 0xFFFF7BC0.toInt())
    private val confetti = List(70) { floatArrayOf(rnd.nextFloat() * w, rnd.nextFloat() * h, rnd.nextFloat() * 6f, rnd.nextInt(5).toFloat()) }
    private val flowerColors = intArrayOf(0xFFFF5A36.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF7BC0.toInt(), 0xFFFFD23F.toInt())
    private val flowers = List(26) { floatArrayOf(rnd.nextFloat() * w, gy + 10 + rnd.nextFloat() * (h - gy - 20), rnd.nextInt(4).toFloat()) }

    fun draw(c: Canvas, bg: Background, t: Float) {
        when (bg) {
            Background.GARDEN -> garden(c, t)
            Background.SEA -> sea(c, t)
            Background.SPACE -> space(c, t)
            Background.NIGHT -> night(c, t)
            Background.PARTY -> party(c, t)
        }
    }

    private fun sky(c: Canvas, key: String, top: Int, bottom: Int, y0: Float = 0f, y1: Float = h) {
        gradient.shader = shaders.getOrPut(key) { LinearGradient(0f, y0, 0f, y1, top, bottom, Shader.TileMode.CLAMP) }
        c.drawRect(0f, y0, w, if (y1 >= h) h else y1, gradient)
    }

    private fun circle(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill.color = color
        c.drawCircle(x, y, r, fill)
    }

    private fun oval(c: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int) {
        fill.color = color
        c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, fill)
    }

    private fun cloud(c: Canvas, x: Float, y: Float, s: Float) {
        fill.color = 0xFFFFFFFF.toInt()
        c.drawCircle(x, y, 40 * s, fill)
        c.drawCircle(x + 45 * s, y - 20 * s, 50 * s, fill)
        c.drawCircle(x + 95 * s, y, 40 * s, fill)
        c.drawCircle(x + 48 * s, y + 12 * s, 42 * s, fill)
    }

    private fun wrap(base: Float, speed: Float, t: Float): Float = ((base + t * speed) % (w + 300f)) - 150f

    private fun twinkle(c: Canvas, t: Float, strength: Float) {
        fill.color = 0xFFFFFFFF.toInt()
        for (s in stars) {
            fill.alpha = (255 * strength * (0.45f + 0.55f * abs(sin(t * 1.5f + s[3])))).toInt()
            c.drawCircle(s[0], s[1], s[2], fill)
        }
        fill.alpha = 255
    }

    private fun garden(c: Canvas, t: Float) {
        sky(c, "garden", 0xFF6FCAFF.toInt(), 0xFFD8F3FF.toInt(), 0f, gy)
        // sun with turning rays
        stroke.color = 0xFFFFC21A.toInt()
        stroke.strokeWidth = 8f
        c.save()
        c.translate(w * 0.86f, 120f)
        c.rotate(t * 23f)
        for (i in 0 until 10) {
            c.rotate(36f)
            c.drawLine(72f, 0f, 100f, 0f, stroke)
        }
        c.restore()
        circle(c, w * 0.86f, 120f, 58f, 0xFFFFD23F.toInt())
        cloud(c, wrap(0f, 18f, t), 110f, 1f)
        cloud(c, wrap(520f, 12f, t), 70f, 0.8f)
        cloud(c, wrap(900f, 22f, t), 190f, 0.7f)
        oval(c, w * 0.25f, gy + 40, 520f, 230f, 0xFF7ED46F.toInt())
        oval(c, w * 0.85f, gy + 60, 560f, 250f, 0xFF5CBF55.toInt())
        fill.color = 0xFF45A845.toInt()
        c.drawRect(0f, gy - 6, w, h, fill)
        for (f in flowers) {
            circle(c, f[0], f[1], 7f, flowerColors[f[2].toInt()])
            circle(c, f[0], f[1], 3f, 0xFFFFD23F.toInt())
        }
    }

    private fun sea(c: Canvas, t: Float) {
        val horizon = h * 0.42f
        sky(c, "sea-sky", 0xFF8FDCFF.toInt(), 0xFFE6F8FF.toInt(), 0f, horizon)
        circle(c, w * 0.15f, 110f, 55f, 0xFFFFD23F.toInt())
        cloud(c, wrap(700f, 14f, t), 90f, 0.8f)
        sky(c, "sea-water", 0xFF2F9FE6.toInt(), 0xFF0F5FAE.toInt(), horizon, h)
        stroke.color = 0xB3FFFFFF.toInt()
        stroke.strokeWidth = 5f
        for (r in 0 until 4) {
            val y0 = h * 0.48f + r * 55f
            path.reset()
            var x = 0f
            while (x <= w) {
                val y = y0 + sin(x / 50f + t * 2f + r) * 7f
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 20f
            }
            c.drawPath(path, stroke)
        }
        fill.color = 0x99FFFFFF.toInt()
        for (i in 0 until 14) {
            val x = hash(i.toFloat()) * w + sin(t * 2f + i) * 8f
            val y = gy - ((t * 60f + hash(i + 3f) * 400f) % (gy - h * 0.45f))
            c.drawCircle(x, y, 5f + hash(i + 5f) * 6f, fill)
        }
        fill.color = 0xFFF5D48A.toInt()
        path.reset()
        path.moveTo(0f, gy - 14)
        var x = 0f
        while (x <= w) {
            path.lineTo(x, gy - 14 + sin(x / 90f) * 8f)
            x += 40f
        }
        path.lineTo(w, h)
        path.lineTo(0f, h)
        path.close()
        c.drawPath(path, fill)
    }

    private fun space(c: Canvas, t: Float) {
        sky(c, "space", 0xFF0B1030.toInt(), 0xFF26306B.toInt())
        twinkle(c, t, 1f)
        circle(c, w * 0.2f, 170f, 70f, 0xFFFF9F45.toInt())
        stroke.color = 0xFFFFD8A8.toInt()
        stroke.strokeWidth = 10f
        c.save()
        c.rotate(-17f, w * 0.2f, 170f)
        c.drawOval(w * 0.2f - 125f, 144f, w * 0.2f + 125f, 196f, stroke)
        c.restore()
        oval(c, w / 2f, h + 170f, w * 0.75f, 300f, 0xFFC9CBE0.toInt())
        for (cr in arrayOf(floatArrayOf(200f, 660f, 40f), floatArrayOf(760f, 640f, 28f), floatArrayOf(1080f, 680f, 46f), floatArrayOf(480f, 700f, 22f))) {
            oval(c, cr[0], cr[1], cr[2], cr[2] * 0.35f, 0xFFA9ABC8.toInt())
        }
    }

    private fun night(c: Canvas, t: Float) {
        sky(c, "night", 0xFF0D1B3D.toInt(), 0xFF2D4F8A.toInt())
        twinkle(c, t, 0.9f)
        circle(c, w * 0.8f, 130f, 62f, 0xFFFFF3B0.toInt())
        circle(c, w * 0.8f + 28f, 112f, 56f, 0xFF16295A.toInt())
        oval(c, w * 0.3f, gy + 50, 560f, 220f, 0xFF1D5A3C.toInt())
        fill.color = 0xFF164A31.toInt()
        c.drawRect(0f, gy - 6, w, h, fill)
        fill.color = 0xFFF6FF7A.toInt()
        for (i in 0 until 12) {
            fill.alpha = (255 * (0.4f + 0.6f * abs(sin(t * 2f + i)))).toInt()
            c.drawCircle(hash(i.toFloat()) * w + sin(t + i) * 30f, gy - 60f - hash(i + 2f) * 200f + cos(t * 1.3f + i) * 20f, 5f, fill)
        }
        fill.alpha = 255
    }

    private fun party(c: Canvas, t: Float) {
        sky(c, "party", 0xFFFFF0F6.toInt(), 0xFFFFD6E8.toInt())
        val flagColors = intArrayOf(0xFFFF5A36.toInt(), 0xFF3FA9F5.toInt(), 0xFFFFD23F.toInt(), 0xFF45C46B.toInt())
        for (r in 0 until 2) {
            val y0 = 40f + r * 70f
            for (i in 0 until 14) {
                val x = i * w / 13f - 20f + r * 40f
                fill.color = flagColors[(i + r) % 4]
                path.reset()
                path.moveTo(x, y0)
                path.lineTo(x + 70f, y0 + 8f)
                path.lineTo(x + 32f, y0 + 70f)
                path.close()
                c.drawPath(path, fill)
            }
        }
        for (p in confetti) {
            fill.color = confettiColors[p[3].toInt()]
            c.save()
            c.translate(p[0] + sin(t * 2f + p[2]) * 20f, (p[1] + t * 90f) % h)
            c.rotate((t * 3f + p[2]) * 57.3f)
            c.drawRect(-6f, -3f, 6f, 3f, fill)
            c.restore()
        }
        fill.color = 0xFFF4B36B.toInt()
        c.drawRect(0f, gy - 6, w, h, fill)
        stroke.color = 0xFFD98F45.toInt()
        stroke.strokeWidth = 3f
        var x = 0f
        while (x < w) {
            c.drawLine(x, gy - 6, x, h, stroke)
            x += 120f
        }
    }

    companion object {
        fun hash(n: Float): Float {
            val s = sin(n * 127.1f) * 43758.5f
            return s - floor(s)
        }
    }
}
