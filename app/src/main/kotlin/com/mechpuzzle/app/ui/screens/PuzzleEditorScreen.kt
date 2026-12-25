package com.mechpuzzle.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mechpuzzle.app.data.local.LocalProgressRepository
import com.mechpuzzle.app.ui.board.HexBoardCanvas
import com.mechpuzzle.app.ui.palette.PartPalette
import com.mechpuzzle.app.ui.tape.TapeSequencer
import com.mechpuzzle.app.ui.theme.AlchemicalColors
import com.mechpuzzle.sim.model.PuzzleDefinition
import com.mechpuzzle.sim.model.SolutionMetrics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PuzzleEditorScreen(
    puzzle: PuzzleDefinition,
    repository: LocalProgressRepository,
    onBack: () -> Unit
) {
    val vm: PuzzleEditorViewModel = viewModel(
        key = "editor_${puzzle.id}",
        factory = PuzzleEditorViewModel.Factory(puzzle, repository)
    )
    val state by vm.uiState.collectAsState()
    val context = LocalContext.current
    var paletteExpanded by remember { mutableStateOf(true) }
    var showSolutionMenu by remember { mutableStateOf(false) }

    val programmableParts = remember(state.solution.parts) {
        state.solution.parts.filter { it.asMechanism()?.isProgrammable == true }
    }

    Box(modifier = Modifier.fillMaxSize().background(AlchemicalColors.Background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top App Bar + Live Metrics HUD
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = puzzle.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = AlchemicalColors.BrassBright
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "${state.frame.metrics.cost}G",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlchemicalColors.Parchment
                            )
                            Text(
                                text = "C:${state.frame.metrics.cycles}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlchemicalColors.Parchment
                            )
                            Text(
                                text = "A:${state.frame.metrics.area}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlchemicalColors.Parchment
                            )
                            Text(
                                text = "Out:${state.frame.productsDelivered}/${state.frame.targetProductCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlchemicalColors.ProductGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AlchemicalColors.Parchment)
                    }
                },
                actions = {
                    Box {
                        Surface(
                            onClick = { showSolutionMenu = true },
                            color = AlchemicalColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = state.solution.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = AlchemicalColors.BrassBright,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showSolutionMenu,
                            onDismissRequest = { showSolutionMenu = false }
                        ) {
                            state.savedSolutions.forEach { sol ->
                                DropdownMenuItem(
                                    text = { Text(sol.name) },
                                    onClick = {
                                        showSolutionMenu = false
                                        vm.switchSolution(sol)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("+ New Solution") },
                                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                onClick = {
                                    showSolutionMenu = false
                                    vm.createNewSolution()
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AlchemicalColors.Surface)
            )

            // Error / Status Banner
            state.statusBanner?.let { banner ->
                Surface(
                    color = if (state.frame.error != null) AlchemicalColors.CollisionRed.copy(alpha = 0.22f)
                    else AlchemicalColors.SurfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        if (state.frame.error != null) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = AlchemicalColors.CollisionRed)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.frame.error != null) AlchemicalColors.CollisionRed else AlchemicalColors.Parchment
                        )
                    }
                }
            }

            // Main Hex Board Canvas + Overlay Part Palette
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                HexBoardCanvas(
                    puzzle = puzzle,
                    parts = state.solution.parts,
                    frame = state.frame,
                    selectedPartId = state.selectedPartId,
                    activeToolKind = state.activeToolKind,
                    isSimulationRunning = state.isPlaying,
                    onHexTapped = vm::onHexTapped,
                    onTrackDrawn = vm::onTrackDrawn,
                    onRotateSelected = vm::rotateSelectedPart,
                    onSetSelectedArmLength = vm::setSelectedArmLength,
                    onDeleteSelected = vm::deleteSelectedPart,
                    modifier = Modifier.fillMaxSize()
                )

                PartPalette(
                    puzzle = puzzle,
                    activeToolKind = state.activeToolKind,
                    expanded = paletteExpanded,
                    onToggleExpanded = { paletteExpanded = !paletteExpanded },
                    onSelectTool = vm::selectTool,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(8.dp)
                )
            }

            // Docked Bottom Instruction Tape Sequencer
            TapeSequencer(
                programmableParts = programmableParts,
                tapes = state.solution.tapes,
                activeCursor = state.activeCursor,
                currentCycle = state.frame.cycle,
                loopPeriod = state.loopPeriod,
                maxScrubCycle = state.maxReachedCycle,
                isPlaying = state.isPlaying,
                playbackSpeed = state.playbackSpeed,
                hasClipboard = state.clipboardTape != null,
                onSelectCursor = vm::selectTapeCursor,
                onInsertInstruction = vm::insertInstruction,
                onShiftTape = vm::shiftTape,
                onCopyTape = vm::copyTape,
                onPasteTape = vm::pasteTape,
                onTogglePlay = vm::togglePlay,
                onStepForward = vm::stepForward,
                onStepBackward = vm::stepBackward,
                onCycleSpeed = vm::cyclePlaybackSpeed,
                onReset = vm::resetSimulation,
                onScrubToCycle = vm::scrubToCycle
            )
        }

        // Victory Overlay with Cost / Cycles / Area and one-tap Export Loop GIF
        if (state.showVictoryOverlay && state.victoryMetrics != null) {
            VictoryOverlay(
                puzzleTitle = puzzle.title,
                metrics = state.victoryMetrics!!,
                isExporting = state.isExportingGif,
                onExportGif = {
                    vm.exportLoopGif(context) { uri ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/gif"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Machine Loop GIF"))
                    }
                },
                onDismiss = vm::dismissVictoryOverlay
            )
        }
    }
}

@Composable
private fun VictoryOverlay(
    puzzleTitle: String,
    metrics: SolutionMetrics,
    isExporting: Boolean,
    onExportGif: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(24.dp)
    ) {
        Surface(
            color = AlchemicalColors.Surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(2.dp, AlchemicalColors.Brass),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = "TRANSMUTATION COMPLETE",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = AlchemicalColors.BrassBright
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = puzzleTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AlchemicalColors.MutedText
                )
                Spacer(Modifier.height(20.dp))

                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    VictoryMetricColumn("COST", "${metrics.cost}G")
                    VictoryMetricColumn("CYCLES", "${metrics.cycles}")
                    VictoryMetricColumn("AREA", "${metrics.area}")
                }

                Spacer(Modifier.height(24.dp))

                Button(
                    onClick = onExportGif,
                    enabled = !isExporting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlchemicalColors.Brass,
                        contentColor = Color(0xFF10151E)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = Color(0xFF10151E))
                    } else {
                        Icon(Icons.Filled.Movie, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Export Loop GIF", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, AlchemicalColors.HexStroke),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Back to Workshop", color = AlchemicalColors.Parchment)
                }
            }
        }
    }
}

@Composable
private fun VictoryMetricColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = AlchemicalColors.MutedText)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = AlchemicalColors.Parchment)
    }
}
