package com.hekayati.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

val Ink = Color(0xFF1B1B2F)
val Sun = Color(0xFFFFD23F)
val Tomato = Color(0xFFFF5A36)
val Sky = Color(0xFF3FA9F5)
val Paper = Color(0xFFFFF8E7)

private val colors = lightColorScheme(
    primary = Tomato,
    onPrimary = Color.White,
    primaryContainer = Sun,
    onPrimaryContainer = Ink,
    secondary = Sky,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7EEFF),
    onSecondaryContainer = Ink,
    tertiary = Sun,
    onTertiary = Ink,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFFFEFC2),
    onSurfaceVariant = Color(0xFF4A4458),
    surfaceContainer = Color(0xFFFFF1CC),
    surfaceContainerHigh = Color(0xFFFFEAB3),
    outline = Ink,
)

private val shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

/** Arabic, right-to-left everywhere regardless of the phone's language. */
@Composable
fun HekayatiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, shapes = shapes) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            content()
        }
    }
}
