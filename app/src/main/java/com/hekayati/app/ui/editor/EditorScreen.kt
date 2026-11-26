package com.hekayati.app.ui.editor

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hekayati.app.AppContainer
import com.hekayati.app.data.SceneEntity
import com.hekayati.app.engine.anim.Motion
import com.hekayati.app.engine.export.VideoExporter
import com.hekayati.app.engine.render.Background
import com.hekayati.app.engine.render.MovieSpec
import com.hekayati.app.ui.common.ChoiceRow
import com.hekayati.app.ui.common.appViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val progress: Float) : ExportState
    data class Done(val uri: Uri) : ExportState
    data class Failed(val message: String) : ExportState
}

data class EditorState(
    val title: String = "",
    val scene: SceneEntity? = null,
    val character: Bitmap? = null,
    val export: ExportState = ExportState.Idle,
)

class EditorViewModel(private val container: AppContainer, private val projectId: Long) : ViewModel() {
    private val repo = container.repo
    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private var cachedCharacterId: Long? = null
    private var cachedCharacter: Bitmap? = null
    private var exportJob: Job? = null

    init {
        viewModelScope.launch {
            val title = repo.project(projectId)?.title.orEmpty()
            _state.update { it.copy(title = title) }
            repo.scenes(projectId).collect { scenes ->
                val scene = scenes.firstOrNull()
                val bitmap = loadCharacter(scene?.characterId)
                _state.update { it.copy(scene = scene, character = bitmap) }
            }
        }
    }

    private suspend fun loadCharacter(id: Long?): Bitmap? {
        if (id == null) return null
        if (id == cachedCharacterId) return cachedCharacter
        val entity = repo.character(id) ?: return null
        val bitmap = withContext(Dispatchers.IO) { repo.files.loadBitmap(entity.cutoutPath) }
        cachedCharacterId = id
        cachedCharacter = bitmap
        return bitmap
    }

    fun setMotion(m: Motion) = editScene { it.copy(motion = m.key) }
    fun setBackground(b: Background) = editScene { it.copy(background = b.key) }
    fun setDuration(seconds: Int) = editScene { it.copy(durationMs = seconds * 1000L) }

    private fun editScene(change: (SceneEntity) -> SceneEntity) {
        val scene = _state.value.scene ?: return
        val updated = change(scene)
        _state.update { it.copy(scene = updated) }
        viewModelScope.launch { repo.updateScene(updated) }
    }

    fun export() {
        val s = _state.value
        val scene = s.scene ?: return
        if (s.character == null || s.export is ExportState.Running) return
        val spec = MovieSpec(
            title = s.title,
            background = Background.of(scene.background),
            motion = Motion.of(scene.motion),
            sceneSeconds = scene.durationMs / 1000f,
            character = s.character,
        )
        exportJob = viewModelScope.launch {
            _state.update { it.copy(export = ExportState.Running(0f)) }
            try {
                val uri = withContext(Dispatchers.Default) {
                    VideoExporter(container.appContext).export(spec, repo.files.newExportFile()) { p ->
                        _state.update { it.copy(export = ExportState.Running(p)) }
                    }
                }
                _state.update { it.copy(export = ExportState.Done(uri)) }
            } catch (e: CancellationException) {
                _state.update { it.copy(export = ExportState.Idle) }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(export = ExportState.Failed(e.message ?: "حصلت مشكلة")) }
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
    }

    fun dismissExport() = _state.update { it.copy(export = ExportState.Idle) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(projectId: Long, onBack: () -> Unit, onAddDrawing: () -> Unit) {
    val vm = appViewModel { EditorViewModel(it, projectId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val scene = state.scene
    val motion = Motion.of(scene?.motion ?: Motion.JUMP.key)
    val background = Background.of(scene?.background ?: Background.GARDEN.key)
    val seconds = ((scene?.durationMs ?: 5000L) / 1000L).toInt()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            StagePreview(background, state.character, motion, seconds.toFloat())

            if (state.character == null) {
                Button(
                    onClick = onAddDrawing,
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null)
                    Text("  صوّر رسمة أو اختار صورة", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(onClick = onAddDrawing, modifier = Modifier.fillMaxWidth()) {
                    Text("بدّل الرسمة", fontSize = 17.sp)
                }
            }

            ChoiceRow("بيعمل إيه؟", Motion.entries, motion, { it.label }, vm::setMotion)
            ChoiceRow("فين؟", Background.entries, background, { it.label }, vm::setBackground)
            ChoiceRow("مدة المشهد", listOf(3, 5, 8), seconds, { "$it ثواني" }, vm::setDuration)

            Button(
                onClick = vm::export,
                enabled = state.character != null,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Icon(Icons.Filled.Movie, contentDescription = null)
                Text("  صدّر الفيلم فيديو", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "الفيديو بيتحفظ في معرض الصور على الموبايل بس، ومابيتنشرش في أي مكان.",
                fontSize = 14.sp,
            )
        }
    }

    ExportDialog(state.export, onCancel = vm::cancelExport, onDismiss = vm::dismissExport)
}

@Composable
private fun ExportDialog(export: ExportState, onCancel: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    when (export) {
        ExportState.Idle -> Unit
        is ExportState.Running -> {
            val view = LocalView.current
            DisposableEffect(Unit) {
                view.keepScreenOn = true
                onDispose { view.keepScreenOn = false }
            }
            AlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
                title = { Text("بنصوّر الفيلم...") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LinearProgressIndicator(progress = { export.progress }, modifier = Modifier.fillMaxWidth())
                        Text("${(export.progress * 100).roundToInt()}٪ — خلّي التطبيق مفتوح لحد ما يخلص.")
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = onCancel) { Text("إلغاء") } },
            )
        }
        is ExportState.Done -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("الفيلم جاهز!") },
            text = { Text("اتحفظ في معرض الصور، في فولدر Movies/Hekayati.") },
            confirmButton = {
                TextButton(onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(export.uri, "video/mp4")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(intent) }
                    onDismiss()
                }) { Text("شغّله") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("تمام") } },
        )
        is ExportState.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("ماعرفناش نحفظ الفيلم") },
            text = { Text(export.message) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("حاضر") } },
        )
    }
}
