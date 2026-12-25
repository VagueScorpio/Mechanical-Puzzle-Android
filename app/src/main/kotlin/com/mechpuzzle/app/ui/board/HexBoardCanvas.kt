package com.mechpuzzle.app.ui.board

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mechpuzzle.app.ui.theme.AlchemicalColors
import com.mechpuzzle.sim.engine.RenderFrame
import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.model.BondType
import com.mechpuzzle.sim.model.GlyphKind
import com.mechpuzzle.sim.model.MechanismKind
import com.mechpuzzle.sim.model.PlacedPart
import com.mechpuzzle.sim.model.PuzzleDefinition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hardware-accelerated Skia 2D hexagonal board canvas with:
 * - Pinch-to-zoom & two-finger pan
 * - Tap placement & part selection with floating radial quick-handle (rotate, length 1-3, delete)
 * - Continuous finger-drag Track Drawing Mode
 * - 60 FPS interpolated atoms, bonds, arms, wheels, glyphs, and pulsing red collision highlights
 */
@Composable
fun HexBoardCanvas(
    puzzle: PuzzleDefinition,
    parts: List<PlacedPart>,
    frame: RenderFrame,
    selectedPartId: String?,
    activeToolKind: String?, // null = select/inspect, MechanismKind.name, or GlyphKind.name
    isSimulationRunning: Boolean,
    onHexTapped: (HexCoord) -> Unit,
    onTrackDrawn: (List<HexCoord>) -> Unit,
    onRotateSelected: (Int) -> Unit,
    onSetSelectedArmLength: (Int) -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    var camera by remember { mutableStateOf(Camera2D()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val draftTrackHexes = remember { mutableStateListOf<HexCoord>() }

    val pulseTransition = rememberInfiniteTransition(label = "collision_pulse")
    val collisionPulse by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    val isTrackMode = !isSimulationRunning && activeToolKind == MechanismKind.TRACK.name
    val selectedPart = remember(parts, selectedPartId) {
        parts.firstOrNull { it.partId == selectedPartId }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AlchemicalColors.BoardCanvas)
            .onSizeChanged { canvasSize = it }
    ) {
        val canvasCenter = Offset(canvasSize.width / 2f, canvasSize.height / 2f)

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isTrackMode) {
                    if (isTrackMode) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                draftTrackHexes.clear()
                                val hex = camera.screenToHex(startOffset, Offset(size.width / 2f, size.height / 2f))
                                draftTrackHexes.add(hex)
                            },
                            onDrag = { change, _ ->
                                val hex = camera.screenToHex(change.position, Offset(size.width / 2f, size.height / 2f))
                                val last = draftTrackHexes.lastOrNull()
                                if (last == null) {
                                    draftTrackHexes.add(hex)
                                } else if (hex != last && last.distanceTo(hex) == 1 && hex !in draftTrackHexes) {
                                    draftTrackHexes.add(hex)
                                }
                            },
                            onDragEnd = {
                                if (draftTrackHexes.size >= 2) {
                                    onTrackDrawn(draftTrackHexes.toList())
                                }
                                draftTrackHexes.clear()
                            },
                            onDragCancel = {
                                draftTrackHexes.clear()
                            }
                        )
                    } else {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            camera = camera.applyTransform(
                                centroid = centroid,
                                pan = pan,
                                zoom = zoom,
                                canvasCenter = Offset(size.width / 2f, size.height / 2f)
                            )
                        }
                    }
                }
                .pointerInput(camera, canvasSize) {
                    detectTapGestures { tapOffset ->
                        val hex = camera.screenToHex(tapOffset, Offset(size.width / 2f, size.height / 2f))
                        onHexTapped(hex)
                    }
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val hexRadius = camera.pixelsPerHexUnit / HexCoord.SQRT3.toFloat()

            // 1. Hexagonal background grid
            drawHexGrid(camera, center, hexRadius)

            // 2. Chamber Walls
            for (wall in puzzle.chamberWalls) {
                val pos = camera.hexToScreen(wall, center)
                drawHexTile(pos, hexRadius * 0.96f, AlchemicalColors.WallObsidian, AlchemicalColors.Copper.copy(alpha = 0.55f), 2.5f)
            }

            // 3. Tracks (placed + live draft track)
            for (part in parts) {
                if (part.asMechanism() == MechanismKind.TRACK) {
                    val hexes = if (part.trackHexes.isNotEmpty()) part.trackHexes else listOf(part.position)
                    val isSel = part.partId == selectedPartId
                    drawTrackPath(hexes, camera, center, hexRadius, isSel)
                }
            }
            if (draftTrackHexes.isNotEmpty()) {
                drawTrackPath(draftTrackHexes, camera, center, hexRadius, highlighted = true)
            }

            // 4. Glyphs
            for (part in parts) {
                val glyph = part.asGlyph() ?: continue
                val hexes = glyph.worldHexes(part.position, part.rotation)
                val triggered = part.partId in frame.triggeredGlyphIds
                val isSel = part.partId == selectedPartId
                drawGlyph(glyph, hexes, camera, center, hexRadius, triggered, isSel, textPaint)
            }

            // 5. Reagent & Product Pads
            val reagentMap = puzzle.reagents.associateBy { it.id }
            val productMap = puzzle.products.associateBy { it.id }
            for (part in parts) {
                when {
                    part.isReagent -> {
                        val tmpl = reagentMap[part.reagentOrProductId] ?: continue
                        val isSel = part.partId == selectedPartId
                        for (spec in tmpl.atoms) {
                            val coord = part.position + spec.offset.rotateCw(part.rotation)
                            val pos = camera.hexToScreen(coord, center)
                            drawHexTile(
                                pos,
                                hexRadius * 0.90f,
                                AlchemicalColors.ReagentGreen.copy(alpha = 0.16f),
                                if (isSel) AlchemicalColors.BrassBright else AlchemicalColors.ReagentGreen,
                                if (isSel) 3.5f else 2f
                            )
                        }
                    }

                    part.isProduct -> {
                        val tmpl = productMap[part.reagentOrProductId] ?: continue
                        val isSel = part.partId == selectedPartId
                        val atomScreens = tmpl.atoms.associate { spec ->
                            val coord = part.position + spec.offset.rotateCw(part.rotation)
                            spec.id to (camera.hexToScreen(coord, center) to spec.element)
                        }
                        for ((_, pair) in atomScreens) {
                            drawHexTile(
                                pair.first,
                                hexRadius * 0.90f,
                                AlchemicalColors.ProductGold.copy(alpha = 0.14f),
                                if (isSel) AlchemicalColors.BrassBright else AlchemicalColors.ProductGold,
                                if (isSel) 3.5f else 2f
                            )
                        }
                        // Target molecule ghost preview
                        for (bond in tmpl.bonds) {
                            val pA = atomScreens[bond.fromAtomId]?.first ?: continue
                            val pB = atomScreens[bond.toAtomId]?.first ?: continue
                            drawLine(
                                color = AlchemicalColors.ProductGold.copy(alpha = 0.45f),
                                start = pA,
                                end = pB,
                                strokeWidth = hexRadius * 0.14f,
                                cap = StrokeCap.Round
                            )
                        }
                        for ((_, pair) in atomScreens) {
                            val (pos, element) = pair
                            drawCircle(
                                color = AlchemicalColors.elementColor(element).copy(alpha = 0.30f),
                                radius = hexRadius * 0.32f,
                                center = pos
                            )
                        }
                    }
                }
            }

            // 6. Mechanisms (Arms & Elemental Wheels)
            for (mech in frame.mechanisms) {
                val isSel = mech.partId == selectedPartId
                drawMechanism(mech, camera, center, hexRadius, isSel)
            }

            // 7. Bonds
            for (bond in frame.bonds) {
                val p1 = camera.worldToScreen(bond.from, center)
                val p2 = camera.worldToScreen(bond.to, center)
                drawBond(p1, p2, bond.type, hexRadius)
            }

            // 8. Atoms
            for (atom in frame.atoms) {
                val pos = camera.worldToScreen(atom.position, center)
                drawAtom(pos, atom.element, atom.isWheelReference, atom.isHeld, hexRadius, textPaint)
            }

            // 9. Red Collision Pulse Highlight
            val errWorld = frame.error?.worldLocation
            if (errWorld != null) {
                val pos = camera.worldToScreen(errWorld, center)
                drawCircle(
                    color = AlchemicalColors.CollisionRed.copy(alpha = 0.35f * collisionPulse),
                    radius = hexRadius * (0.95f + 0.35f * collisionPulse),
                    center = pos
                )
                drawCircle(
                    color = AlchemicalColors.CollisionRed.copy(alpha = collisionPulse),
                    radius = hexRadius * 0.72f,
                    center = pos,
                    style = Stroke(width = 5f)
                )
            }
        }

        // Floating Radial Quick-Handle for selected part (when paused / editing)
        if (!isSimulationRunning && selectedPart != null && canvasSize.width > 0) {
            val anchor = camera.hexToScreen(selectedPart.position, canvasCenter)
            val isArm = selectedPart.asMechanism()?.isArm == true
            val canDelete = !selectedPart.isReagent && !selectedPart.isProduct

            Surface(
                color = AlchemicalColors.SurfaceElevated.copy(alpha = 0.96f),
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        val x = (anchor.x - 130f).roundToInt().coerceIn(8, (canvasSize.width - 280).coerceAtLeast(8))
                        val y = (anchor.y - 115f).roundToInt().coerceIn(8, (canvasSize.height - 96).coerceAtLeast(8))
                        IntOffset(x, y)
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    IconButton(onClick = { onRotateSelected(-1) }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.RotateLeft,
                            contentDescription = "Rotate CCW",
                            tint = AlchemicalColors.BrassBright
                        )
                    }
                    IconButton(onClick = { onRotateSelected(+1) }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.RotateRight,
                            contentDescription = "Rotate CW",
                            tint = AlchemicalColors.BrassBright
                        )
                    }
                    if (isArm) {
                        for (len in 1..3) {
                            val active = selectedPart.armLength == len
                            Surface(
                                onClick = { onSetSelectedArmLength(len) },
                                shape = CircleShape,
                                color = if (active) AlchemicalColors.Brass else AlchemicalColors.Surface,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$len",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) Color(0xFF10151E) else AlchemicalColors.Parchment
                                    )
                                }
                            }
                        }
                    }
                    if (canDelete) {
                        IconButton(onClick = onDeleteSelected, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Delete Part",
                                tint = AlchemicalColors.CollisionRed
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawHexGrid(camera: Camera2D, center: Offset, hexRadius: Float) {
    val range = 9
    for (q in -range..range) {
        for (r in -range..range) {
            if (kotlin.math.abs(q + r) > range) continue
            val screen = camera.hexToScreen(HexCoord(q, r), center)
            if (screen.x < -hexRadius * 2 || screen.x > size.width + hexRadius * 2 ||
                screen.y < -hexRadius * 2 || screen.y > size.height + hexRadius * 2
            ) {
                continue
            }
            drawHexTile(screen, hexRadius * 0.96f, AlchemicalColors.HexFill, AlchemicalColors.HexStroke, 1.3f)
        }
    }
}

private fun DrawScope.drawHexTile(
    center: Offset,
    radius: Float,
    fillColor: Color,
    strokeColor: Color,
    strokeWidth: Float
) {
    val path = Path()
    for (i in 0 until 6) {
        // Pointy-top hex vertices: -30, 30, 90, 150, 210, 270 deg
        val angleRad = (60.0 * i - 30.0) * PI / 180.0
        val vx = center.x + (radius * cos(angleRad)).toFloat()
        val vy = center.y + (radius * sin(angleRad)).toFloat()
        if (i == 0) path.moveTo(vx, vy) else path.lineTo(vx, vy)
    }
    path.close()
    drawPath(path, color = fillColor)
    drawPath(path, color = strokeColor, style = Stroke(width = strokeWidth))
}

private fun DrawScope.drawTrackPath(
    hexes: List<HexCoord>,
    camera: Camera2D,
    center: Offset,
    hexRadius: Float,
    highlighted: Boolean
) {
    val railColor = if (highlighted) AlchemicalColors.BrassBright else AlchemicalColors.TrackRail
    val points = hexes.map { camera.hexToScreen(it, center) }
    for (i in 0 until points.lastIndex) {
        drawLine(
            color = railColor,
            start = points[i],
            end = points[i + 1],
            strokeWidth = hexRadius * 0.24f,
            cap = StrokeCap.Round
        )
    }
    if (hexes.size >= 3 && hexes.first().distanceTo(hexes.last()) == 1) {
        drawLine(
            color = railColor,
            start = points.last(),
            end = points.first(),
            strokeWidth = hexRadius * 0.24f,
            cap = StrokeCap.Round
        )
    }
    for (pt in points) {
        drawCircle(color = AlchemicalColors.Surface, radius = hexRadius * 0.22f, center = pt)
        drawCircle(color = railColor, radius = hexRadius * 0.22f, center = pt, style = Stroke(width = 3f))
    }
}

private fun DrawScope.drawGlyph(
    glyph: GlyphKind,
    hexes: List<HexCoord>,
    camera: Camera2D,
    center: Offset,
    hexRadius: Float,
    triggered: Boolean,
    selected: Boolean,
    textPaint: Paint
) {
    val fill = when {
        triggered -> AlchemicalColors.BrassBright.copy(alpha = 0.35f)
        selected -> AlchemicalColors.Brass.copy(alpha = 0.25f)
        else -> AlchemicalColors.GlyphTeal.copy(alpha = 0.20f)
    }
    val stroke = when {
        triggered -> AlchemicalColors.BrassBright
        selected -> AlchemicalColors.BrassBright
        else -> AlchemicalColors.GlyphTeal.copy(alpha = 0.85f)
    }
    val centers = hexes.map { camera.hexToScreen(it, center) }
    for (c in centers) {
        drawHexTile(c, hexRadius * 0.90f, fill, stroke, if (selected || triggered) 3.5f else 2f)
    }
    if (centers.size >= 2) {
        for (i in 1 until centers.size) {
            drawLine(
                color = stroke.copy(alpha = 0.55f),
                start = centers[0],
                end = centers[i],
                strokeWidth = 3f
            )
        }
    }
    val badge = when (glyph) {
        GlyphKind.BONDING -> "BND"
        GlyphKind.MULTI_BONDING -> "MBN"
        GlyphKind.TRIPLEX_BONDING -> "TRI"
        GlyphKind.UNBONDING -> "UNB"
        GlyphKind.CALCIFICATION -> "CAL"
        GlyphKind.DUPLICATION -> "DUP"
        GlyphKind.PROJECTION -> "PRJ"
        GlyphKind.PURIFICATION -> "PUR"
        GlyphKind.ANIMISMUS -> "ANI"
        GlyphKind.UNIFICATION -> "UNI"
        GlyphKind.DISPERSION -> "DSP"
        GlyphKind.DISPOSAL -> "DEL"
    }
    val anchor = centers.first()
    drawContext.canvas.nativeCanvas.apply {
        textPaint.color = AlchemicalColors.Parchment.copy(alpha = 0.85f).toArgb()
        textPaint.textSize = (hexRadius * 0.32f).coerceIn(14f, 28f)
        drawText(badge, anchor.x, anchor.y + textPaint.textSize * 0.35f, textPaint)
    }
}

private fun DrawScope.drawMechanism(
    mech: com.mechpuzzle.sim.engine.RenderMechanism,
    camera: Camera2D,
    center: Offset,
    hexRadius: Float,
    selected: Boolean
) {
    val base = camera.worldToScreen(mech.basePosition, center)
    val shaftColor = if (selected) AlchemicalColors.BrassBright else AlchemicalColors.Brass

    if (mech.kind == MechanismKind.ELEMENTAL_WHEEL) {
        drawCircle(
            color = shaftColor.copy(alpha = 0.55f),
            radius = camera.pixelsPerHexUnit,
            center = base,
            style = Stroke(width = hexRadius * 0.14f)
        )
        for (i in 0 until 6) {
            val angle = mech.rotationRadians + i * HexCoord.SIXTY_DEG_RAD
            val tip = Offset(
                x = base.x + (cos(angle) * camera.pixelsPerHexUnit).toFloat(),
                y = base.y + (sin(angle) * camera.pixelsPerHexUnit).toFloat()
            )
            drawLine(color = shaftColor.copy(alpha = 0.65f), start = base, end = tip, strokeWidth = hexRadius * 0.10f)
        }
        drawCircle(color = AlchemicalColors.SurfaceElevated, radius = hexRadius * 0.38f, center = base)
        drawCircle(color = shaftColor, radius = hexRadius * 0.38f, center = base, style = Stroke(width = 4f))
        return
    }

    // Arms & Pistons
    val armPxLen = (mech.armLength * camera.pixelsPerHexUnit).toFloat()
    for (rotOffset in mech.kind.gripperRotationOffsets()) {
        val angle = mech.rotationRadians + rotOffset * HexCoord.SIXTY_DEG_RAD
        val tip = Offset(
            x = base.x + (cos(angle) * armPxLen).toFloat(),
            y = base.y + (sin(angle) * armPxLen).toFloat()
        )
        drawLine(
            color = Color(0xFF3E4A5E),
            start = base,
            end = tip,
            strokeWidth = hexRadius * (if (mech.kind == MechanismKind.PISTON) 0.24f else 0.18f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = shaftColor,
            start = base,
            end = tip,
            strokeWidth = hexRadius * 0.09f,
            cap = StrokeCap.Round
        )
        // Gripper ring
        drawCircle(
            color = if (mech.isGrabbing) AlchemicalColors.BrassBright else AlchemicalColors.Copper,
            radius = hexRadius * (if (mech.isGrabbing) 0.44f else 0.36f),
            center = tip,
            style = Stroke(width = if (mech.isGrabbing) 4.5f else 3f)
        )
    }

    // Central pivot base post
    drawCircle(color = AlchemicalColors.SurfaceElevated, radius = hexRadius * 0.42f, center = base)
    drawCircle(color = shaftColor, radius = hexRadius * 0.42f, center = base, style = Stroke(width = if (selected) 5f else 3.5f))
    drawCircle(color = shaftColor, radius = hexRadius * 0.14f, center = base)
}

private fun DrawScope.drawBond(p1: Offset, p2: Offset, type: BondType, hexRadius: Float) {
    if (type == BondType.SINGLE) {
        drawLine(
            color = AlchemicalColors.Brass,
            start = p1,
            end = p2,
            strokeWidth = hexRadius * 0.18f,
            cap = StrokeCap.Round
        )
    } else {
        val dx = p2.x - p1.x
        val dy = p2.y - p1.y
        val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
        val nx = -dy / len * (hexRadius * 0.14f)
        val ny = dx / len * (hexRadius * 0.14f)
        for (shift in listOf(-1f, 0f, 1f)) {
            drawLine(
                color = Color(0xFFFF8A65),
                start = Offset(p1.x + nx * shift, p1.y + ny * shift),
                end = Offset(p2.x + nx * shift, p2.y + ny * shift),
                strokeWidth = hexRadius * 0.08f,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawAtom(
    center: Offset,
    element: com.mechpuzzle.sim.model.Element,
    isWheelRef: Boolean,
    isHeld: Boolean,
    hexRadius: Float,
    textPaint: Paint
) {
    val radius = hexRadius * if (isWheelRef) 0.44f else 0.50f
    val fill = AlchemicalColors.elementColor(element)

    if (isHeld) {
        drawCircle(
            color = AlchemicalColors.BrassBright.copy(alpha = 0.35f),
            radius = radius * 1.24f,
            center = center
        )
    }

    drawCircle(color = fill, radius = radius, center = center)
    drawCircle(
        color = Color.White.copy(alpha = 0.30f),
        radius = radius * 0.36f,
        center = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f)
    )
    drawCircle(
        color = if (isWheelRef) AlchemicalColors.Brass else Color.Black.copy(alpha = 0.45f),
        radius = radius,
        center = center,
        style = Stroke(width = if (isWheelRef) 3f else 2f)
    )

    drawContext.canvas.nativeCanvas.apply {
        textPaint.color = AlchemicalColors.elementTextColor(element).toArgb()
        textPaint.textSize = (radius * 0.82f).coerceIn(16f, 34f)
        drawText(element.symbol, center.x, center.y + textPaint.textSize * 0.34f, textPaint)
    }
}
