package com.mechpuzzle.app.ui.tape

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mechpuzzle.app.ui.theme.AlchemicalColors
import com.mechpuzzle.sim.model.Instruction
import com.mechpuzzle.sim.model.PlacedPart

data class TapeCursor(
    val partId: String,
    val cycleIndex: Int
)

/**
 * Docked, resizable Instruction Tape Sequencer with:
 * - Playback controls: Play/Pause, Step -1/+1, Speed (1x/2x/4x), Reset, and Cycle Scrubber
 * - Per-arm horizontal instruction tracks with numbered cycle columns
 * - Shift left/right, copy/paste row block, and touch instruction symbol keypad
 */
@Composable
fun TapeSequencer(
    programmableParts: List<PlacedPart>,
    tapes: Map<String, List<Instruction>>,
    activeCursor: TapeCursor?,
    currentCycle: Int,
    loopPeriod: Int,
    maxScrubCycle: Int,
    isPlaying: Boolean,
    playbackSpeed: Int,
    hasClipboard: Boolean,
    onSelectCursor: (TapeCursor) -> Unit,
    onInsertInstruction: (String, Int, Instruction) -> Unit,
    onShiftTape: (String, Int) -> Unit,
    onCopyTape: (String) -> Unit,
    onPasteTape: (String) -> Unit,
    onTogglePlay: () -> Unit,
    onStepForward: () -> Unit,
    onStepBackward: () -> Unit,
    onCycleSpeed: () -> Unit,
    onReset: () -> Unit,
    onScrubToCycle: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedSheet by remember { mutableStateOf(false) }
    val horizontalScroll = rememberScrollState()
    val maxTapeLen = remember(tapes) {
        maxOf(12, (tapes.values.maxOfOrNull { it.size } ?: 0) + 4)
    }

    Surface(
        color = AlchemicalColors.Surface,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        border = BorderStroke(1.dp, AlchemicalColors.HexStroke),
        tonalElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            // Playback Toolbar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onReset, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Reset", tint = AlchemicalColors.Parchment)
                    }
                    IconButton(onClick = onStepBackward, enabled = !isPlaying && currentCycle > 0, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = "Step -1", tint = AlchemicalColors.Parchment)
                    }
                    Surface(
                        onClick = onTogglePlay,
                        shape = RoundedCornerShape(10.dp),
                        color = AlchemicalColors.Brass
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color(0xFF10151E),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    IconButton(onClick = onStepForward, enabled = !isPlaying, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "Step +1", tint = AlchemicalColors.Parchment)
                    }
                    Spacer(Modifier.width(4.dp))
                    Surface(
                        onClick = onCycleSpeed,
                        shape = RoundedCornerShape(8.dp),
                        color = AlchemicalColors.SurfaceElevated
                    ) {
                        Text(
                            text = "${playbackSpeed}x",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = AlchemicalColors.BrassBright,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (activeCursor != null && !isPlaying) {
                        IconButton(
                            onClick = { onShiftTape(activeCursor.partId, -1) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Shift Left", tint = AlchemicalColors.MutedText)
                        }
                        IconButton(
                            onClick = { onShiftTape(activeCursor.partId, +1) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Shift Right", tint = AlchemicalColors.MutedText)
                        }
                        IconButton(
                            onClick = { onCopyTape(activeCursor.partId) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Tape", tint = AlchemicalColors.MutedText)
                        }
                        IconButton(
                            onClick = { onPasteTape(activeCursor.partId) },
                            enabled = hasClipboard,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Filled.ContentPaste,
                                contentDescription = "Paste Tape",
                                tint = if (hasClipboard) AlchemicalColors.Brass else AlchemicalColors.HexStroke
                            )
                        }
                    }
                    IconButton(onClick = { expandedSheet = !expandedSheet }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (expandedSheet) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                            contentDescription = "Resize Sequencer",
                            tint = AlchemicalColors.BrassBright
                        )
                    }
                }
            }

            // Cycle Scrubber when paused and simulation has progressed
            if (!isPlaying && maxScrubCycle > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Cycle $currentCycle/$maxScrubCycle",
                        style = MaterialTheme.typography.labelSmall,
                        color = AlchemicalColors.MutedText
                    )
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = currentCycle.toFloat(),
                        onValueChange = { onScrubToCycle(it.toInt()) },
                        valueRange = 0f..maxScrubCycle.toFloat(),
                        steps = (maxScrubCycle - 1).coerceAtLeast(0),
                        colors = SliderDefaults.colors(
                            thumbColor = AlchemicalColors.Brass,
                            activeTrackColor = AlchemicalColors.Brass
                        ),
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                }
            }

            // Timeline Grid (one row per programmable arm / wheel)
            if (programmableParts.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)
                ) {
                    Text(
                        text = "Place an Arm, Piston, or Wheel from the palette to program instructions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AlchemicalColors.MutedText
                    )
                }
            } else {
                val activePlayheadCol = if (loopPeriod > 0 && currentCycle > 0) {
                    (currentCycle - 1) % loopPeriod
                } else {
                    -1
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = if (expandedSheet) 230.dp else 118.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Column headers
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.width(56.dp)) {
                            Text(
                                text = "T=$loopPeriod",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlchemicalColors.Brass
                            )
                        }
                        Row(modifier = Modifier.horizontalScroll(horizontalScroll)) {
                            for (col in 0 until maxTapeLen) {
                                val isPlayhead = col == activePlayheadCol
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .width(34.dp)
                                        .background(if (isPlayhead) AlchemicalColors.Brass.copy(alpha = 0.25f) else Color.Transparent)
                                ) {
                                    Text(
                                        text = "${col + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isPlayhead) AlchemicalColors.BrassBright else AlchemicalColors.MutedText
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    programmableParts.forEachIndexed { idx, part ->
                        val rowTape = tapes[part.partId].orEmpty()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        ) {
                            Text(
                                text = "M${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (activeCursor?.partId == part.partId) AlchemicalColors.BrassBright else AlchemicalColors.Parchment,
                                modifier = Modifier.width(56.dp)
                            )
                            Row(modifier = Modifier.horizontalScroll(horizontalScroll)) {
                                for (col in 0 until maxTapeLen) {
                                    val instr = rowTape.getOrNull(col) ?: Instruction.NOP
                                    val selected = activeCursor?.partId == part.partId && activeCursor.cycleIndex == col
                                    val isPlayhead = col == activePlayheadCol
                                    Surface(
                                        onClick = { onSelectCursor(TapeCursor(part.partId, col)) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = when {
                                            selected -> AlchemicalColors.Brass.copy(alpha = 0.35f)
                                            isPlayhead -> AlchemicalColors.GlyphTeal.copy(alpha = 0.28f)
                                            instr != Instruction.NOP -> AlchemicalColors.SurfaceElevated
                                            else -> AlchemicalColors.Background
                                        },
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) AlchemicalColors.BrassBright else AlchemicalColors.HexStroke
                                        ),
                                        modifier = Modifier.padding(horizontal = 1.dp).size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = if (instr == Instruction.NOP) "" else instr.code,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = instructionColor(instr)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Compact Touch Instruction Symbol Keypad
            val keypadInstructions = listOf(
                Instruction.GRAB,
                Instruction.DROP,
                Instruction.ROTATE_CW,
                Instruction.ROTATE_CCW,
                Instruction.PIVOT_CW,
                Instruction.PIVOT_CCW,
                Instruction.EXTEND,
                Instruction.RETRACT,
                Instruction.TRACK_PLUS,
                Instruction.TRACK_MINUS,
                Instruction.RESET,
                Instruction.REPEAT,
                Instruction.NOP
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                for (instr in keypadInstructions) {
                    Surface(
                        onClick = {
                            val cursor = activeCursor ?: programmableParts.firstOrNull()?.let { TapeCursor(it.partId, 0) }
                            if (cursor != null && !isPlaying) {
                                onInsertInstruction(cursor.partId, cursor.cycleIndex, instr)
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = AlchemicalColors.SurfaceElevated,
                        border = BorderStroke(1.dp, AlchemicalColors.HexStroke)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = instr.code,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = instructionColor(instr)
                            )
                            Text(
                                text = instr.label.take(5),
                                style = MaterialTheme.typography.labelSmall,
                                color = AlchemicalColors.MutedText
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun instructionColor(instruction: Instruction): Color = when (instruction) {
    Instruction.GRAB -> AlchemicalColors.ReagentGreen
    Instruction.DROP -> AlchemicalColors.CollisionRed
    Instruction.ROTATE_CW, Instruction.ROTATE_CCW -> AlchemicalColors.BrassBright
    Instruction.PIVOT_CW, Instruction.PIVOT_CCW -> Color(0xFF81D4FA)
    Instruction.EXTEND, Instruction.RETRACT -> AlchemicalColors.Copper
    Instruction.TRACK_PLUS, Instruction.TRACK_MINUS -> AlchemicalColors.GlyphTeal
    Instruction.RESET, Instruction.REPEAT -> Color(0xFFCE93D8)
    Instruction.NOP -> AlchemicalColors.MutedText
}
