package com.hekayati.app.ui.cutout

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hekayati.app.AppContainer
import com.hekayati.app.engine.image.DrawingProcessor
import com.hekayati.app.ui.common.appViewModel
import com.hekayati.app.ui.common.fitInside
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

class CutoutViewModel(private val container: AppContainer) : ViewModel() {
    val image: Bitmap? = container.pipeline.enhanced

    var mask by mutableStateOf<Bitmap?>(null)
        private set
    /** Bumped on every brush stroke so the canvas redraws the mutated mask. */
    var version by mutableIntStateOf(0)
        private set
    var erase by mutableStateOf(false)
    var brush by mutableFloatStateOf(0.04f) // fraction of the image's long side
    var name by mutableStateOf("")
    var busy by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var undoCount by mutableIntStateOf(0)
        private set

    private var autoMask: Bitmap? = null
    private var maskCanvas: AndroidCanvas? = null
    private val undoStack = ArrayDeque<Bitmap>()

    private val addPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = android.graphics.Color.BLACK
    }
    private val erasePaint = Paint(addPaint).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    init {
        val img = image
        if (img == null) {
            busy = false
        } else {
            viewModelScope.launch {
                val m = withContext(Dispatchers.Default) { DrawingProcessor.autoMask(img) }
                autoMask = m.copy(Bitmap.Config.ALPHA_8, false)
                applyMask(m)
                busy = false
            }
        }
    }

    private fun applyMask(m: Bitmap) {
        mask = m
        maskCanvas = AndroidCanvas(m)
        version++
    }

    fun beginStroke() {
        val m = mask ?: return
        if (undoStack.size >= 5) undoStack.removeFirst()
        undoStack.addLast(m.copy(Bitmap.Config.ALPHA_8, true))
        undoCount = undoStack.size
    }

    fun strokeTo(from: Offset, to: Offset) {
        val canvas = maskCanvas ?: return
        val img = image ?: return
        val paint = if (erase) erasePaint else addPaint
        paint.strokeWidth = brush * max(img.width, img.height)
        canvas.drawLine(from.x, from.y, to.x, to.y, paint)
        version++
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        undoCount = undoStack.size
        applyMask(previous)
    }

    fun resetToAuto() {
        val auto = autoMask ?: return
        beginStroke()
        applyMask(auto.copy(Bitmap.Config.ALPHA_8, true))
    }

    fun save(onSaved: () -> Unit) {
        val img = image ?: return
        val m = mask ?: return
        busy = true
        error = null
        viewModelScope.launch {
            val cutout = withContext(Dispatchers.Default) { DrawingProcessor.composeCutout(img, m) }
            if (cutout == null) {
                error = "مافيش حاجة متلوّنة. استخدم فرشاة «زوّد» على الشخصية."
                busy = false
                return@launch
            }
            val repo = container.repo
            val id = repo.saveCharacter(name.trim().ifBlank { "بطل الحكاية" }, cutout, img)
            repo.assignCharacterToFirstScene(container.pipeline.projectId, id)
            container.pipeline.clear()
            busy = false
            onSaved()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CutoutScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val vm = appViewModel { CutoutViewModel(it) }
    val img = vm.image

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("قص الشخصية") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                },
                actions = {
                    IconButton(onClick = vm::undo, enabled = vm.undoCount > 0) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "تراجع")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (img == null) {
                Text("الصورة ضاعت. ارجع وصوّرها تاني.", fontSize = 18.sp)
                Button(onClick = onBack) { Text("رجوع") }
                return@Column
            }

            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                MaskEditor(vm, img)
                if (vm.busy) CircularProgressIndicator()
            }

            Text("الجزء الباهت هو اللي هيتشال. صلّح بالفرشاة لو محتاج.", fontSize = 15.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !vm.erase, onClick = { vm.erase = false }, label = { Text("زوّد") })
                FilterChip(selected = vm.erase, onClick = { vm.erase = true }, label = { Text("امسح") })
                Slider(
                    value = vm.brush,
                    onValueChange = { vm.brush = it },
                    valueRange = 0.01f..0.12f,
                    modifier = Modifier.weight(1f),
                )
            }
            TextButton(onClick = vm::resetToAuto) { Text("رجّع القص التلقائي") }
            OutlinedTextField(
                value = vm.name,
                onValueChange = { vm.name = it.take(24) },
                label = { Text("اسم الشخصية") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { vm.save(onSaved) },
                enabled = !vm.busy && vm.mask != null,
                modifier = Modifier.fillMaxWidth().height(58.dp),
            ) {
                Text("احفظ الشخصية", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MaskEditor(vm: CutoutViewModel, img: Bitmap) {
    val faded = remember { Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 60 } }
    val plain = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val dstIn = remember { Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) } }
    var last by remember { mutableStateOf(Offset.Zero) }

    Canvas(
        Modifier.fillMaxSize().pointerInput(img) {
            detectDragGestures(
                onDragStart = { start ->
                    val fit = fitInside(size.toSize(), img.width, img.height)
                    vm.beginStroke()
                    last = fit.toImage(start)
                    vm.strokeTo(last, last)
                },
                onDrag = { change, _ ->
                    change.consume()
                    val fit = fitInside(size.toSize(), img.width, img.height)
                    val p = fit.toImage(change.position)
                    vm.strokeTo(last, p)
                    last = p
                },
            )
        },
    ) {
        @Suppress("UNUSED_VARIABLE") val redraw = vm.version // re-run this block after every stroke
        val m = vm.mask
        val fit = fitInside(size, img.width, img.height)

        // Checkerboard = "transparent".
        val tile = 14.dp.toPx()
        clipRect(fit.left, fit.top, fit.left + fit.width, fit.top + fit.height) {
            var y = fit.top
            var row = 0
            while (y < fit.top + fit.height) {
                var x = fit.left + if (row % 2 == 0) 0f else tile
                while (x < fit.left + fit.width) {
                    drawRect(Color(0xFFE6E6E6), topLeft = Offset(x, y), size = androidx.compose.ui.geometry.Size(tile, tile))
                    x += tile * 2
                }
                y += tile
                row++
            }
        }

        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            val dst = RectF(fit.left, fit.top, fit.left + fit.width, fit.top + fit.height)
            nc.drawBitmap(img, null, dst, faded) // what will be removed, faintly
            if (m != null) {
                val layer = nc.saveLayer(dst, null)
                nc.drawBitmap(img, null, dst, plain)
                nc.drawBitmap(m, null, dst, dstIn)
                nc.restoreToCount(layer)
            }
        }
    }
}
