package com.hekayati.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hekayati.app.ui.capture.CaptureScreen
import com.hekayati.app.ui.cutout.CutoutScreen
import com.hekayati.app.ui.editor.EditorScreen
import com.hekayati.app.ui.enhance.EnhanceScreen
import com.hekayati.app.ui.projects.ProjectsScreen
import com.hekayati.app.ui.theme.HekayatiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HekayatiTheme { AppNavigation() }
        }
    }
}

private const val EDITOR = "editor/{pid}"
private val pidArg = listOf(navArgument("pid") { type = NavType.LongType })

@Composable
private fun AppNavigation() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "projects") {
        composable("projects") {
            ProjectsScreen(onOpen = { id -> nav.navigate("editor/$id") })
        }
        composable(EDITOR, arguments = pidArg) { entry ->
            val pid = entry.arguments?.getLong("pid") ?: return@composable
            EditorScreen(
                projectId = pid,
                onBack = { nav.popBackStack() },
                onAddDrawing = { nav.navigate("capture/$pid") },
            )
        }
        composable("capture/{pid}", arguments = pidArg) { entry ->
            val pid = entry.arguments?.getLong("pid") ?: return@composable
            CaptureScreen(
                projectId = pid,
                onBack = { nav.popBackStack() },
                onCaptured = { nav.navigate("enhance/$pid") },
            )
        }
        composable("enhance/{pid}", arguments = pidArg) { entry ->
            val pid = entry.arguments?.getLong("pid") ?: return@composable
            EnhanceScreen(
                onBack = { nav.popBackStack() },
                onNext = { nav.navigate("cutout/$pid") },
            )
        }
        composable("cutout/{pid}", arguments = pidArg) {
            CutoutScreen(
                onBack = { nav.popBackStack() },
                onSaved = { nav.popBackStack(EDITOR, inclusive = false) },
            )
        }
    }
}
