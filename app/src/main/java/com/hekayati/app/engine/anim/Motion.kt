package com.hekayati.app.engine.anim

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * Where the character is and how it is bent at time t.
 * x is the stage position of the feet, y is the lift (negative = up),
 * rot in radians, sway = horizontal shift of the top (feet stay put),
 * wave = jelly wobble amplitude, flip = -1 to face the other way.
 */
data class Pose(
    val x: Float,
    val y: Float = 0f,
    val rot: Float = 0f,
    val sx: Float = 1f,
    val sy: Float = 1f,
    val sway: Float = 0f,
    val wave: Float = 0f,
    val flip: Float = 1f,
)

/** Whole-body motions (no skeleton). Phase 3 adds skeleton-based motions. */
enum class Motion(val key: String, val label: String) {
    JUMP("jump", "نط"),
    WALK("walk", "مشي"),
    FLY("fly", "طيران"),
    DANCE("dance", "رقص"),
    JELLY("jelly", "جيلي"),
    SPIN("spin", "لف"),
    GROW("grow", "يكبر");

    fun pose(t: Float, duration: Float, stageWidth: Float): Pose {
        val mid = stageWidth / 2f
        return when (this) {
            JUMP -> {
                val p = (t * 1.3f) % 1f
                val lift = 4f * p * (1f - p)
                val landing = p < 0.1f || p > 0.9f
                Pose(x = mid, y = -lift * 230f, sx = if (landing) 1.12f else 0.96f, sy = if (landing) 0.86f else 1.05f)
            }
            WALK -> {
                val k = (t % duration) / duration
                Pose(x = stageWidth * (0.14f + 0.72f * k), y = -abs(sin(t * 7f)) * 22f, rot = sin(t * 7f) * 0.07f)
            }
            FLY -> Pose(
                x = stageWidth * (0.5f + 0.32f * sin(t * 0.9f)),
                y = -170f - 70f * sin(t * 1.8f),
                rot = cos(t * 0.9f) * 0.16f,
                flip = if (cos(t * 0.9f) < 0f) -1f else 1f,
            )
            DANCE -> Pose(x = mid, y = -abs(sin(t * 5f)) * 20f, sway = sin(t * 5f) * 70f, sy = 1f + 0.05f * sin(t * 10f))
            JELLY -> Pose(x = mid, wave = 16f, sx = 1f + 0.08f * sin(t * 6f), sy = 1f - 0.08f * sin(t * 6f))
            SPIN -> Pose(x = mid, y = -40f - 30f * abs(sin(t * 2f)), sx = cos(t * 4f))
            GROW -> {
                val e = if (t < 1.6f) 1f - exp(-t * 4f) * cos(t * 10f) else 1f + 0.04f * sin(t * 4f)
                val s = max(0.05f, e)
                Pose(x = mid, sx = s, sy = s)
            }
        }
    }

    companion object {
        fun of(key: String): Motion = entries.firstOrNull { it.key == key } ?: JUMP
    }
}
