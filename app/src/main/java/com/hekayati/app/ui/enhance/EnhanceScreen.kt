package com.hekayati.app.ui.enhance

import android.graphics.Bitmap
import android.graphics.PointF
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
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hekayati.app.AppContainer
import com.hekayati.app.engine.image.DrawingProcessor
import com.hekayati.app.ui.common.appViewModel
import com.hekayati.app.ui.common.fitInside
import com.hekayati.app.ui.theme.Sun
import com.hekayati.app.ui.theme.Tomato
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class EnhanceViewModel(private val container: AppContainer) : ViewModel() {
    enum class Mode { EDGES, RESULT }

    val source: Bitmap? = container.pipeline.source
    var corners by mutableStateOf<List<PointF>>(emptyList())
        private set
    var paperFound by mutableStateOf(false)
        private set
    var mode by mutableStateOf(Mode.EDGES)
        private set
    var whiten by mutableStateOf(true)
        private set
    var rotation by mutableIntStateOf(0)
        private set
    var result by mutableStateOf<Bitmap?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    private var job: Job? = null

    init {
        source?.let { src ->
            busy = true
            viewModelScope.launch {
                val found = withContext(Dispatchers.Default) { DrawingProcessor.detectPaper(src) }
                paperFound = found != null
                corners = found ?: DrawingProcessor.fullFrame(src)
                busy = false
            }
        }
    }

    fun moveCorner(index: Int, x: Float, y: Float) {
        val src = source ?: return
        corners = corners.toMutableList().also {
            it[index] = PointF(x.coerceIn(0f, src.width - 1f), y.coerceIn(0f, src.height - 1f))
        }
    }

    fun useWholeImage() {
        source?.let { corners = DrawingProcessor.fullFrame(it) }
    }

    fun showResult() {
        if (corners.size != 4) return
        mode = Mode.RESULT
        recompute()
    }

    fun backToEdges() {
        mode = Mode.EDGES
    }

    fun toggleWhiten() {
        whiten = !whiten
        recompute()
    }

    fun rotate() {
        rotation = (rotation + 1) % 4
        recompute()
    }

    private fun recompute() {
        val src = source ?: return
        val q = corners
        val doWhiten = whiten
        val turns = rotation
        job?.cancel()
        busy = true
        job = viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                val flat = DrawingProcessor.rotate90(DrawingProcessor.warp(src, q), turns)
                if (doWhiten) DrawingProcessor.whiten(flat) else flat
            }
            result = bmp
            busy = false
        }
    }

    /** Hands the cleaned image to the cut-out step. */
    fun confirm(): Boolean {
        val r = result ?: return false
        container.pipeline.enhanced = r
        return true
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhanceScreen(onBack: () -> Unit, onNext: () -> Unit) {
    val vm = appViewModel { EnhanceViewModel(it) }
    val src = vm.source

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.mode == EnhanceViewModel.Mode.EDGES) "ظبّط حدود الورقة" else "شكل الرسمة") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (vm.mode == EnhanceViewModel.Mode.RESULT) vm.backToEdges() else onBack()
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (src == null) {
                Text("الصورة ضاعت. ارجع وصوّرها تاني.", fontSize = 18.sp)
                Button(onClick = onBack) { Text("رجوع") }
                return@Column
            }

            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when (vm.mode) {
                    EnhanceViewModel.Mode.EDGES -> CornerEditor(vm, src)
                    EnhanceViewModel.Mode.RESULT -> vm.result?.let { ResultView(it) }
                }
                if (vm.busy) CircularProgressIndicator()
            }

            if (vm.mode == EnhanceViewModel.Mode.EDGES) {
                Text(
                    if (vm.paperFound) "لقينا الورقة. اسحب أي نقطة لو محتاجة تتظبط." else "اسحب النقط الأربعة لأركان الورقة.",
                    fontSize = 16.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = vm::useWholeImage, modifier = Modifier.weight(1f)) { Text("الصورة كلها") }
                    Button(onClick = vm::showResult, enabled = !vm.busy, modifier = Modifier.weight(1f)) {
                        Text("التالي", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Switch(checked = vm.whiten, onCheckedChange = { vm.toggleWhiten() })
                    Text("بيّض الورقة وقوّي الألوان", fontSize = 16.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = vm::rotate) { Icon(Icons.Filled.RotateRight, contentDescription = "لف الصورة") }
                }
                Button(
                    onClick = { if (vm.confirm()) onNext() },
                    enabled = !vm.busy && vm.result != null,
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                ) {
                    Text("التالي: نقص الشخصية", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CornerEditor(vm: EnhanceViewModel, src: Bitmap) {
    val image = remember(src) { src.asImageBitmap() }
    var active by remember { mutableIntStateOf(-1) }
    Canvas(
        Modifier.fillMaxSize().pointerInput(src) {
            detectDragGestures(
                onDragStart = { start ->
                    val fit = fitInside(size.toSize(), src.width, src.height)
                    val grab = 48.dp.toPx()
                    active = vm.corners.indices.minByOrNull { i ->
                        val p = fit.toView(vm.corners[i].x, vm.corners[i].y)
                        (p - start).getDistance()
                    }?.takeIf { i ->
                        (fit.toView(vm.corners[i].x, vm.corners[i].y) - start).getDistance() < grab
                    } ?: -1
                },
                onDrag = { change, _ ->
                    if (active >= 0) {
                        change.consume()
                        val fit = fitInside(size.toSize(), src.width, src.height)
                        val p = fit.toImage(change.position)
                        vm.moveCorner(active, p.x, p.y)
                    }
                },
                onDragEnd = { active = -1 },
                onDragCancel = { active = -1 },
            )
        },
    ) {
        val fit = fitInside(size, src.width, src.height)
        drawImage(
            image,
            dstOffset = IntOffset(fit.left.roundToInt(), fit.top.roundToInt()),
            dstSize = IntSize(fit.width.roundToInt(), fit.height.roundToInt()),
        )
        val pts = vm.corners.map { fit.toView(it.x, it.y) }
        if (pts.size == 4) {
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 1..3) lineTo(pts[i].x, pts[i].y)
                close()
            }
            drawPath(path, Tomato, style = Stroke(width = 4.dp.toPx()))
            pts.forEachIndexed { i, p ->
                drawCircle(Color.White, radius = 16.dp.toPx(), center = p)
                drawCircle(if (i == active) Tomato else Sun, radius = 12.dp.toPx(), center = p)
            }
        }
    }
}

@Composable
private fun ResultView(bitmap: Bitmap) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Canvas(Modifier.fillMaxSize()) {
        val fit = fitInside(size, bitmap.width, bitmap.height)
        drawImage(
            image,
            dstOffset = IntOffset(fit.left.roundToInt(), fit.top.roundToInt()),
            dstSize = IntSize(fit.width.roundToInt(), fit.height.roundToInt()),
        )
    }
}
