package com.hekayati.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.hekayati.app.AppContainer
import com.hekayati.app.HekayatiApp
import kotlin.math.min

/** ViewModel built from the app container, scoped to the current screen. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (AppContainer) -> VM): VM {
    val app = LocalContext.current.applicationContext as HekayatiApp
    return viewModel(factory = viewModelFactory { initializer { create(app.container) } })
}

/** Maps between an image's pixels and where it is drawn (fitted, centred) on screen. */
data class Fit(val scale: Float, val left: Float, val top: Float, val width: Float, val height: Float) {
    fun toImage(p: Offset) = Offset((p.x - left) / scale, (p.y - top) / scale)
    fun toView(x: Float, y: Float) = Offset(left + x * scale, top + y * scale)
}

fun fitInside(container: Size, imageWidth: Int, imageHeight: Int): Fit {
    val s = min(container.width / imageWidth, container.height / imageHeight)
    val w = imageWidth * s
    val h = imageHeight * s
    return Fit(s, (container.width - w) / 2f, (container.height - h) / 2f, w, h)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(label(option), fontSize = 16.sp, modifier = Modifier) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                )
            }
        }
    }
}
