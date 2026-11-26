package com.hekayati.app.ui.projects

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hekayati.app.data.ProjectCard
import com.hekayati.app.data.Repository
import com.hekayati.app.ui.common.appViewModel
import com.hekayati.app.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProjectsViewModel(private val repo: Repository) : ViewModel() {
    val cards: StateFlow<List<ProjectCard>> =
        repo.projectCards().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun create(title: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(repo.createProject(title.trim().ifBlank { "فيلمي" })) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repo.deleteProject(id) }
    }

    suspend fun thumbnail(path: String): Bitmap? = withContext(Dispatchers.IO) { repo.files.loadBitmap(path, 400) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(onOpen: (Long) -> Unit) {
    val vm = appViewModel { ProjectsViewModel(it.repo) }
    val cards by vm.cards.collectAsStateWithLifecycle()
    var showNew by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<ProjectCard?>(null) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("حكايتي المتحركة", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp) },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showNew = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("فيلم جديد", fontSize = 18.sp, fontWeight = FontWeight.Bold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        if (cards.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("لسه مافيش أفلام", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "دوس «فيلم جديد»، صوّر رسمة، وشوفها بتتحرك.",
                    fontSize = 17.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(padding),
            ) {
                items(cards, key = { it.id }) { card ->
                    ProjectTile(card, vm, onClick = { onOpen(card.id) }, onLongClick = { toDelete = card })
                }
            }
        }
    }

    if (showNew) {
        var title by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNew = false },
            title = { Text("اسم الفيلم") },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(40) },
                    singleLine = true,
                    placeholder = { Text("مثلاً: رحلة للفضاء") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showNew = false
                    vm.create(title, onOpen)
                }) { Text("ابدأ") }
            },
            dismissButton = { TextButton(onClick = { showNew = false }) { Text("إلغاء") } },
        )
    }

    toDelete?.let { card ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("نمسح «${card.title}»؟") },
            text = { Text("الفيلم هيتمسح من التطبيق. الشخصية هتفضل محفوظة، وأي فيديو اتحفظ في المعرض هيفضل موجود.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(card.id)
                    toDelete = null
                }) { Text("امسح") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("لأ") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectTile(card: ProjectCard, vm: ProjectsViewModel, onClick: () -> Unit, onLongClick: () -> Unit) {
    val thumb by produceState<Bitmap?>(null, card.cutoutPath) {
        value = card.cutoutPath?.let { vm.thumbnail(it) }
    }
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .clip(shape)
            .border(3.dp, Ink, shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                )
            } else {
                Text("بدون رسمة لسه", fontSize = 14.sp)
            }
        }
        Text(
            card.title,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(12.dp),
        )
    }
}
