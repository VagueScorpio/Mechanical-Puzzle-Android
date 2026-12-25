package com.mechpuzzle.app.ui.board

import androidx.compose.ui.geometry.Offset
import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.hex.Vec2

/**
 * 2D camera mapping continuous hex-world coordinates (where adjacent hex centers are 1.0 unit apart)
 * to screen pixels with smooth pan and pinch-to-zoom.
 */
data class Camera2D(
    val panPx: Offset = Offset.Zero,
    val pixelsPerHexUnit: Float = 86f
) {
    fun worldToScreen(world: Vec2, canvasCenter: Offset): Offset = Offset(
        x = canvasCenter.x + panPx.x + (world.x.toFloat() * pixelsPerHexUnit),
        y = canvasCenter.y + panPx.y + (world.y.toFloat() * pixelsPerHexUnit)
    )

    fun hexToScreen(coord: HexCoord, canvasCenter: Offset): Offset =
        worldToScreen(coord.toWorld(), canvasCenter)

    fun screenToWorld(screen: Offset, canvasCenter: Offset): Vec2 = Vec2(
        x = ((screen.x - canvasCenter.x - panPx.x) / pixelsPerHexUnit).toDouble(),
        y = ((screen.y - canvasCenter.y - panPx.y) / pixelsPerHexUnit).toDouble()
    )

    fun screenToHex(screen: Offset, canvasCenter: Offset): HexCoord =
        HexCoord.fromWorld(screenToWorld(screen, canvasCenter))

    fun applyTransform(centroid: Offset, pan: Offset, zoom: Float, canvasCenter: Offset): Camera2D {
        val newScale = (pixelsPerHexUnit * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val scaleRatio = newScale / pixelsPerHexUnit
        val relCentroid = centroid - canvasCenter - panPx
        val newPan = panPx + pan + relCentroid * (1f - scaleRatio)
        return Camera2D(panPx = newPan, pixelsPerHexUnit = newScale)
    }

    companion object {
        const val MIN_SCALE = 36f
        const val MAX_SCALE = 170f
    }
}
