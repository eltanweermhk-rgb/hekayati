package com.hekayati.app.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hekayati.app.engine.anim.Motion
import com.hekayati.app.engine.render.Background
import com.hekayati.app.engine.render.SceneRenderer
import com.hekayati.app.ui.theme.Ink

/** Live, looping preview drawn by the same SceneRenderer the exporter uses. */
@Composable
fun StagePreview(
    background: Background,
    character: Bitmap?,
    motion: Motion,
    sceneSeconds: Float,
    modifier: Modifier = Modifier,
) {
    val renderer = remember { SceneRenderer() }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            withFrameNanos { now ->
                if (start < 0) start = now
                time = (now - start) / 1_000_000_000f
            }
        }
    }
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).border(4.dp, Ink, shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                nc.save()
                nc.scale(size.width / SceneRenderer.W, size.height / SceneRenderer.H)
                renderer.drawScene(nc, background, character, motion, t, sceneSeconds)
                nc.restore()
            }
        }
        if (character == null) {
            Text(
                "هنا هتظهر رسمتك",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
