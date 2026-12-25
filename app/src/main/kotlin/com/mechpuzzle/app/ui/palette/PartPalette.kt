package com.mechpuzzle.app.ui.palette

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mechpuzzle.app.ui.theme.AlchemicalColors
import com.mechpuzzle.sim.model.GlyphKind
import com.mechpuzzle.sim.model.MechanismKind
import com.mechpuzzle.sim.model.PuzzleDefinition

/**
 * Collapsible Mechanisms & Glyphs palette tray displaying allowed parts and gold costs.
 */
@Composable
fun PartPalette(
    puzzle: PuzzleDefinition,
    activeToolKind: String?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectTool: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AlchemicalColors.Surface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, AlchemicalColors.HexStroke),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = null,
                        tint = AlchemicalColors.Brass
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (activeToolKind == null) {
                            "Part Palette (Select Mode)"
                        } else if (activeToolKind == MechanismKind.TRACK.name) {
                            "Track Mode — Drag across adjacent hexes"
                        } else {
                            "Placing: ${activeToolKind.replace('_', ' ')}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = AlchemicalColors.Parchment
                    )
                }
                Surface(
                    onClick = onToggleExpanded,
                    color = AlchemicalColors.SurfaceElevated,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse Palette" else "Expand Palette",
                        tint = AlchemicalColors.BrassBright,
                        modifier = Modifier.padding(4.dp)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp)
                        .horizontalScroll(rememberScrollState())
                ) {
                    PaletteChip(
                        title = "Select",
                        subtitle = "Edit/Pan",
                        selected = activeToolKind == null,
                        accent = AlchemicalColors.Parchment,
                        onClick = { onSelectTool(null) }
                    )

                    for (mech in puzzle.allowedMechanisms) {
                        val costText = if (mech == MechanismKind.TRACK) "${mech.cost}G/hex" else "${mech.cost}G"
                        PaletteChip(
                            title = mech.displayName,
                            subtitle = costText,
                            selected = activeToolKind == mech.name,
                            accent = AlchemicalColors.Brass,
                            onClick = {
                                onSelectTool(if (activeToolKind == mech.name) null else mech.name)
                            }
                        )
                    }

                    for (glyph in puzzle.allowedGlyphs) {
                        PaletteChip(
                            title = glyph.displayName,
                            subtitle = "${glyph.cost}G",
                            selected = activeToolKind == glyph.name,
                            accent = AlchemicalColors.GlyphTeal,
                            onClick = {
                                onSelectTool(if (activeToolKind == glyph.name) null else glyph.name)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaletteChip(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.24f) else AlchemicalColors.SurfaceElevated,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accent else AlchemicalColors.HexStroke
        )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = AlchemicalColors.Parchment
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }
    }
}
