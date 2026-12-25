package com.mechpuzzle.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.mechpuzzle.app.ui.screens.HomeScreen
import com.mechpuzzle.app.ui.screens.LevelSelectScreen
import com.mechpuzzle.app.ui.screens.PuzzleEditorScreen
import com.mechpuzzle.app.ui.screens.SettingsScreen
import com.mechpuzzle.app.ui.theme.MechanicalPuzzleTheme
import com.mechpuzzle.sim.model.PuzzleDefinition

private sealed interface AppRoute {
    data object Home : AppRoute
    data object LevelSelect : AppRoute
    data class Editor(val puzzle: PuzzleDefinition) : AppRoute
    data object Settings : AppRoute
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as MechPuzzleApplication
        val puzzles = app.campaignLoader.loadAllPuzzles()

        setContent {
            MechanicalPuzzleTheme {
                var route by remember { mutableStateOf<AppRoute>(AppRoute.Home) }
                val unlockedIds by app.repository.observeUnlockedPuzzleIds().collectAsState(initial = emptySet())
                val records by app.repository.observeAllRecords().collectAsState(initial = emptyMap())
                val syncState by app.syncManager.state.collectAsState()

                LaunchedEffect(Unit) {
                    app.repository.ensureInitialUnlocks()
                }

                BackHandler(enabled = route != AppRoute.Home) {
                    route = when (route) {
                        is AppRoute.Editor -> AppRoute.LevelSelect
                        AppRoute.LevelSelect, AppRoute.Settings -> AppRoute.Home
                        AppRoute.Home -> AppRoute.Home
                    }
                }

                when (val current = route) {
                    AppRoute.Home -> HomeScreen(
                        solvedCount = records.size,
                        totalPuzzles = puzzles.size,
                        activeCloudProviderLabel = syncState.selectedProvider.displayName,
                        onOpenCampaign = { route = AppRoute.LevelSelect },
                        onOpenSettings = { route = AppRoute.Settings }
                    )

                    AppRoute.LevelSelect -> LevelSelectScreen(
                        puzzles = puzzles,
                        unlockedIds = unlockedIds,
                        records = records,
                        onBack = { route = AppRoute.Home },
                        onSelectPuzzle = { puzzle -> route = AppRoute.Editor(puzzle) }
                    )

                    is AppRoute.Editor -> PuzzleEditorScreen(
                        puzzle = current.puzzle,
                        repository = app.repository,
                        onBack = { route = AppRoute.LevelSelect }
                    )

                    AppRoute.Settings -> SettingsScreen(
                        playerId = app.repository.getOrCreatePlayerId(),
                        syncManager = app.syncManager,
                        onBack = { route = AppRoute.Home }
                    )
                }
            }
        }
    }
}
