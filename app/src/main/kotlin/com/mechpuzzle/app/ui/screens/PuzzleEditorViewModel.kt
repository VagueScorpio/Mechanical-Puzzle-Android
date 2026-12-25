package com.mechpuzzle.app.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mechpuzzle.app.data.local.LocalProgressRepository
import com.mechpuzzle.app.export.GifExporter
import com.mechpuzzle.app.ui.tape.TapeCursor
import com.mechpuzzle.sim.engine.RenderFrame
import com.mechpuzzle.sim.engine.SimulationEngine
import com.mechpuzzle.sim.engine.SimulationStatus
import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.model.Instruction
import com.mechpuzzle.sim.model.MechanismKind
import com.mechpuzzle.sim.model.PlacedPart
import com.mechpuzzle.sim.model.PuzzleDefinition
import com.mechpuzzle.sim.model.Solution
import com.mechpuzzle.sim.model.SolutionMetrics
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class PuzzleEditorUiState(
    val puzzle: PuzzleDefinition,
    val solution: Solution,
    val savedSolutions: List<Solution> = emptyList(),
    val frame: RenderFrame,
    val loopPeriod: Int = 1,
    val selectedPartId: String? = null,
    val activeToolKind: String? = null,
    val activeCursor: TapeCursor? = null,
    val clipboardTape: List<Instruction>? = null,
    val isPlaying: Boolean = false,
    val playbackSpeed: Int = 1,
    val maxReachedCycle: Int = 0,
    val showVictoryOverlay: Boolean = false,
    val victoryMetrics: SolutionMetrics? = null,
    val isExportingGif: Boolean = false,
    val exportedGifUri: Uri? = null,
    val statusBanner: String? = null
)

class PuzzleEditorViewModel(
    private val puzzle: PuzzleDefinition,
    private val repository: LocalProgressRepository
) : ViewModel() {

    private var engine: SimulationEngine
    private var playJob: Job? = null

    private val _uiState: MutableStateFlow<PuzzleEditorUiState>
    val uiState: StateFlow<PuzzleEditorUiState>

    init {
        val initialSolution = LocalProgressRepository.createStarterSolution(puzzle, "Machine 1")
        engine = SimulationEngine(puzzle, initialSolution)
        _uiState = MutableStateFlow(
            PuzzleEditorUiState(
                puzzle = puzzle,
                solution = initialSolution,
                frame = engine.sampleFrame(1.0),
                loopPeriod = engine.loopPeriod
            )
        )
        uiState = _uiState.asStateFlow()

        viewModelScope.launch {
            val loaded = repository.getOrCreateDefaultSolution(puzzle)
            applySolution(loaded, persist = false)
            repository.observeSolutionsForPuzzle(puzzle.id).collect { list ->
                _uiState.update { it.copy(savedSolutions = list) }
            }
        }
    }

    fun selectTool(kind: String?) {
        stopPlaybackAndResetIfRunning()
        _uiState.update {
            it.copy(
                activeToolKind = kind,
                selectedPartId = if (kind != null) null else it.selectedPartId
            )
        }
    }

    fun onHexTapped(coord: HexCoord) {
        if (_uiState.value.isPlaying) return
        val current = _uiState.value
        val tool = current.activeToolKind

        // If tapping in Select mode, select any part occupying this hex
        if (tool == null) {
            val hit = findPartAtHex(current.solution.parts, coord)
            _uiState.update {
                it.copy(
                    selectedPartId = hit?.partId,
                    activeCursor = if (hit?.asMechanism()?.isProgrammable == true) {
                        TapeCursor(hit.partId, it.activeCursor?.cycleIndex ?: 0)
                    } else {
                        it.activeCursor
                    }
                )
            }
            return
        }

        // Ignore single tap in Track mode (tracks are drawn by finger drag)
        if (tool == MechanismKind.TRACK.name) return

        // Place new Mechanism or Glyph at tapped hex
        val newId = "${tool.lowercase()}_${UUID.randomUUID().toString().take(6)}"
        val newPart = PlacedPart(
            partId = newId,
            kind = tool,
            position = coord,
            rotation = 0,
            armLength = 1
        )
        val updatedParts = current.solution.parts + newPart
        val updatedTapes = if (newPart.asMechanism()?.isProgrammable == true) {
            current.solution.tapes + (newId to emptyList())
        } else {
            current.solution.tapes
        }
        applySolution(
            current.solution.copy(parts = updatedParts, tapes = updatedTapes),
            persist = true,
            selectedId = newId
        )
    }

    fun onTrackDrawn(hexes: List<HexCoord>) {
        if (_uiState.value.isPlaying || hexes.size < 2) return
        val current = _uiState.value
        val newId = "track_${UUID.randomUUID().toString().take(6)}"
        val trackPart = PlacedPart(
            partId = newId,
            kind = MechanismKind.TRACK.name,
            position = hexes.first(),
            rotation = 0,
            trackHexes = hexes
        )
        applySolution(
            current.solution.copy(parts = current.solution.parts + trackPart),
            persist = true,
            selectedId = newId
        )
    }

    fun rotateSelectedPart(deltaSteps: Int) {
        val selId = _uiState.value.selectedPartId ?: return
        stopPlaybackAndResetIfRunning()
        val updatedParts = _uiState.value.solution.parts.map { part ->
            if (part.partId == selId) {
                part.copy(rotation = HexCoord.normalizeRotation(part.rotation + deltaSteps))
            } else {
                part
            }
        }
        applySolution(_uiState.value.solution.copy(parts = updatedParts), persist = true, selectedId = selId)
    }

    fun setSelectedArmLength(length: Int) {
        val selId = _uiState.value.selectedPartId ?: return
        stopPlaybackAndResetIfRunning()
        val clamped = length.coerceIn(1, 3)
        val updatedParts = _uiState.value.solution.parts.map { part ->
            if (part.partId == selId) part.copy(armLength = clamped) else part
        }
        applySolution(_uiState.value.solution.copy(parts = updatedParts), persist = true, selectedId = selId)
    }

    fun deleteSelectedPart() {
        val selId = _uiState.value.selectedPartId ?: return
        val target = _uiState.value.solution.parts.firstOrNull { it.partId == selId } ?: return
        if (target.isReagent || target.isProduct) return
        stopPlaybackAndResetIfRunning()
        val updatedParts = _uiState.value.solution.parts.filterNot { it.partId == selId }
        val updatedTapes = _uiState.value.solution.tapes - selId
        applySolution(
            _uiState.value.solution.copy(parts = updatedParts, tapes = updatedTapes),
            persist = true,
            selectedId = null
        )
    }

    fun selectTapeCursor(cursor: TapeCursor) {
        _uiState.update { it.copy(activeCursor = cursor, selectedPartId = cursor.partId) }
    }

    fun insertInstruction(partId: String, cycleIndex: Int, instruction: Instruction) {
        stopPlaybackAndResetIfRunning()
        val currentTape = _uiState.value.solution.tapes[partId].orEmpty().toMutableList()
        while (currentTape.size <= cycleIndex) {
            currentTape.add(Instruction.NOP)
        }
        currentTape[cycleIndex] = instruction
        // Trim trailing NOPs
        while (currentTape.isNotEmpty() && currentTape.last() == Instruction.NOP) {
            currentTape.removeAt(currentTape.lastIndex)
        }
        val updatedTapes = _uiState.value.solution.tapes + (partId to currentTape)
        applySolution(_uiState.value.solution.copy(tapes = updatedTapes), persist = true, selectedId = partId)
        _uiState.update {
            it.copy(activeCursor = TapeCursor(partId, cycleIndex + 1))
        }
    }

    fun shiftTape(partId: String, delta: Int) {
        stopPlaybackAndResetIfRunning()
        val currentTape = _uiState.value.solution.tapes[partId].orEmpty()
        if (currentTape.isEmpty()) return
        val shifted = if (delta > 0) {
            listOf(Instruction.NOP) + currentTape
        } else {
            if (currentTape.first() == Instruction.NOP) currentTape.drop(1) else currentTape
        }
        val updatedTapes = _uiState.value.solution.tapes + (partId to shifted)
        applySolution(_uiState.value.solution.copy(tapes = updatedTapes), persist = true, selectedId = partId)
    }

    fun copyTape(partId: String) {
        val tape = _uiState.value.solution.tapes[partId].orEmpty()
        _uiState.update { it.copy(clipboardTape = tape, statusBanner = "Copied ${tape.size} instructions") }
    }

    fun pasteTape(partId: String) {
        val clip = _uiState.value.clipboardTape ?: return
        stopPlaybackAndResetIfRunning()
        val updatedTapes = _uiState.value.solution.tapes + (partId to clip)
        applySolution(_uiState.value.solution.copy(tapes = updatedTapes), persist = true, selectedId = partId)
    }

    fun switchSolution(solution: Solution) {
        stopPlaybackAndResetIfRunning()
        applySolution(solution, persist = false)
    }

    fun createNewSolution() {
        stopPlaybackAndResetIfRunning()
        viewModelScope.launch {
            val count = _uiState.value.savedSolutions.size + 1
            val created = repository.createNewSolution(puzzle, "Machine $count")
            applySolution(created, persist = false)
        }
    }

    fun togglePlay() {
        if (_uiState.value.isPlaying) {
            pausePlayback()
        } else {
            startPlayback()
        }
    }

    fun cyclePlaybackSpeed() {
        _uiState.update {
            val next = when (it.playbackSpeed) {
                1 -> 2
                2 -> 4
                else -> 1
            }
            it.copy(playbackSpeed = next)
        }
    }

    fun stepForward() {
        pausePlayback()
        if (engine.status == SimulationStatus.VICTORY || engine.status == SimulationStatus.ERROR) return
        engine.stepCycle()
        onEngineStateUpdated(1.0)
    }

    fun stepBackward() {
        pausePlayback()
        if (engine.stepBackward()) {
            _uiState.update {
                it.copy(
                    frame = engine.sampleFrame(1.0),
                    showVictoryOverlay = false
                )
            }
        }
    }

    fun resetSimulation() {
        pausePlayback()
        engine.reset()
        _uiState.update {
            it.copy(
                frame = engine.sampleFrame(1.0),
                maxReachedCycle = 0,
                showVictoryOverlay = false,
                statusBanner = null
            )
        }
    }

    fun scrubToCycle(targetCycle: Int) {
        pausePlayback()
        engine.reset()
        val clamped = targetCycle.coerceIn(0, _uiState.value.maxReachedCycle)
        repeat(clamped) {
            if (engine.status != SimulationStatus.VICTORY && engine.status != SimulationStatus.ERROR) {
                engine.stepCycle()
            }
        }
        _uiState.update {
            it.copy(
                frame = engine.sampleFrame(1.0),
                showVictoryOverlay = engine.status == SimulationStatus.VICTORY
            )
        }
    }

    fun dismissVictoryOverlay() {
        _uiState.update { it.copy(showVictoryOverlay = false) }
    }

    fun exportLoopGif(context: Context, onReady: (Uri) -> Unit) {
        if (_uiState.value.isExportingGif) return
        _uiState.update { it.copy(isExportingGif = true, statusBanner = "Rendering 1-loop GIF...") }
        viewModelScope.launch {
            runCatching {
                GifExporter.exportLoopGif(context, puzzle, _uiState.value.solution)
            }.onSuccess { uri ->
                _uiState.update {
                    it.copy(isExportingGif = false, exportedGifUri = uri, statusBanner = "Loop GIF ready!")
                }
                onReady(uri)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isExportingGif = false, statusBanner = "GIF export failed: ${err.message}")
                }
            }
        }
    }

    private fun startPlayback() {
        if (engine.status == SimulationStatus.VICTORY || engine.status == SimulationStatus.ERROR) {
            engine.reset()
        }
        _uiState.update { it.copy(isPlaying = true, showVictoryOverlay = false, statusBanner = null) }
        playJob?.cancel()
        playJob = viewModelScope.launch {
            val baseCycleDurationMs = 480.0
            while (_uiState.value.isPlaying) {
                val statusAfterStep = engine.stepCycle()
                val speed = _uiState.value.playbackSpeed
                val cycleMs = (baseCycleDurationMs / speed).coerceAtLeast(60.0)
                val frameStepMs = 16L
                var elapsed = 0.0
                while (elapsed < cycleMs && _uiState.value.isPlaying) {
                    val t = (elapsed / cycleMs).coerceIn(0.0, 1.0)
                    _uiState.update { it.copy(frame = engine.sampleFrame(t)) }
                    delay(frameStepMs)
                    elapsed += frameStepMs
                }
                onEngineStateUpdated(1.0)
                if (statusAfterStep == SimulationStatus.VICTORY || statusAfterStep == SimulationStatus.ERROR) {
                    _uiState.update { it.copy(isPlaying = false) }
                    break
                }
            }
        }
    }

    private fun pausePlayback() {
        playJob?.cancel()
        playJob = null
        _uiState.update { it.copy(isPlaying = false) }
    }

    private fun stopPlaybackAndResetIfRunning() {
        if (_uiState.value.isPlaying || engine.cycle > 0) {
            resetSimulation()
        }
    }

    private fun onEngineStateUpdated(subT: Double) {
        val frame = engine.sampleFrame(subT)
        val isVictory = engine.status == SimulationStatus.VICTORY
        val metrics = if (isVictory) engine.currentMetrics() else null
        _uiState.update { state ->
            state.copy(
                frame = frame,
                maxReachedCycle = maxOf(state.maxReachedCycle, engine.cycle),
                showVictoryOverlay = isVictory,
                victoryMetrics = metrics ?: state.victoryMetrics,
                statusBanner = frame.error?.message
            )
        }
        if (isVictory && metrics != null) {
            val solvedSolution = _uiState.value.solution
            viewModelScope.launch {
                repository.recordVictory(puzzle.id, solvedSolution, metrics)
            }
        }
    }

    private fun applySolution(
        solution: Solution,
        persist: Boolean,
        selectedId: String? = _uiState.value.selectedPartId
    ) {
        engine = SimulationEngine(puzzle, solution)
        val firstProg = solution.parts.firstOrNull { it.asMechanism()?.isProgrammable == true }
        val currentCursor = _uiState.value.activeCursor
        val validCursor = when {
            currentCursor != null && solution.parts.any { it.partId == currentCursor.partId } -> currentCursor
            firstProg != null -> TapeCursor(firstProg.partId, 0)
            else -> null
        }
        _uiState.update {
            it.copy(
                solution = solution,
                frame = engine.sampleFrame(1.0),
                loopPeriod = engine.loopPeriod,
                selectedPartId = selectedId,
                activeCursor = validCursor,
                maxReachedCycle = 0,
                showVictoryOverlay = false,
                statusBanner = null
            )
        }
        if (persist) {
            viewModelScope.launch {
                repository.saveSolution(solution)
            }
        }
    }

    private fun findPartAtHex(parts: List<PlacedPart>, coord: HexCoord): PlacedPart? {
        // Prioritize programmable mechanisms on top, then glyphs/pads, then tracks
        parts.firstOrNull { it.asMechanism()?.isProgrammable == true && it.position == coord }?.let { return it }
        parts.firstOrNull { part ->
            val glyph = part.asGlyph()
            glyph != null && coord in glyph.worldHexes(part.position, part.rotation)
        }?.let { return it }
        parts.firstOrNull { (it.isReagent || it.isProduct) && it.position == coord }?.let { return it }
        return parts.firstOrNull { it.asMechanism() == MechanismKind.TRACK && coord in it.trackHexes }
    }

    class Factory(
        private val puzzle: PuzzleDefinition,
        private val repository: LocalProgressRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PuzzleEditorViewModel(puzzle, repository) as T
    }
}
