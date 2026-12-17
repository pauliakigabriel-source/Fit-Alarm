package com.fitalarm.app.ui.nav

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.fitalarm.app.ui.editor.DifficultyScreen
import com.fitalarm.app.ui.editor.EditorScreen
import com.fitalarm.app.ui.editor.EditorViewModel
import com.fitalarm.app.ui.editor.ExerciseSelectionScreen
import com.fitalarm.app.ui.health.HealthScreen
import com.fitalarm.app.ui.history.HistoryScreen
import com.fitalarm.app.ui.home.HomeScreen

@Composable
fun FitAlarmNav() {
    val nav = rememberNavController()
    val activity = LocalContext.current as ComponentActivity
    // O rascunho do alarme vive no escopo da Activity para sobreviver à navegação entre as telas.
    val editor: EditorViewModel = viewModel(viewModelStoreOwner = activity)

    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                onNewAlarm = {
                    editor.startNew()
                    nav.navigate("editor")
                },
                onEdit = { alarm ->
                    editor.startEdit(alarm)
                    nav.navigate("editor")
                },
                onHistory = { nav.navigate("history") },
                onHealth = { nav.navigate("health") },
            )
        }
        composable("editor") {
            EditorScreen(
                vm = editor,
                onBack = { nav.popBackStack() },
                onPickExercises = { nav.navigate("exercises") },
                onPickDifficulty = { nav.navigate("difficulty") },
            )
        }
        composable("exercises") { ExerciseSelectionScreen(editor) { nav.popBackStack() } }
        composable("difficulty") { DifficultyScreen(editor) { nav.popBackStack() } }
        composable("history") { HistoryScreen(onBack = { nav.popBackStack() }) }
        composable("health") { HealthScreen(onBack = { nav.popBackStack() }) }
    }
}
