package com.mechpuzzle.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.mechpuzzle.sim.model.Element

object AlchemicalColors {
    val Background = Color(0xFF10151E)
    val Surface = Color(0xFF18202E)
    val SurfaceElevated = Color(0xFF212C3E)
    val BoardCanvas = Color(0xFF141B26)
    val HexFill = Color(0xFF192231)
    val HexStroke = Color(0xFF2A384F)
    val Brass = Color(0xFFD4A64A)
    val BrassBright = Color(0xFFF0C973)
    val Copper = Color(0xFFC87643)
    val Parchment = Color(0xFFF2E7D0)
    val MutedText = Color(0xFF9BA9BE)
    val ReagentGreen = Color(0xFF43A047)
    val ProductGold = Color(0xFFFFCA28)
    val CollisionRed = Color(0xFFEF5350)
    val WallObsidian = Color(0xFF0A0D13)
    val TrackRail = Color(0xFF8C734B)
    val GlyphTeal = Color(0xFF26A69A)

    fun elementColor(element: Element): Color = when (element) {
        Element.AIR -> Color(0xFF81D4FA)
        Element.FIRE -> Color(0xFFFF7043)
        Element.WATER -> Color(0xFF29B6F6)
        Element.EARTH -> Color(0xFF66BB6A)
        Element.SALT -> Color(0xFFE0E4EC)
        Element.QUICKSILVER -> Color(0xFFB0BEC5)
        Element.LEAD -> Color(0xFF546E7A)
        Element.TIN -> Color(0xFF78909C)
        Element.IRON -> Color(0xFF8D6E63)
        Element.COPPER -> Color(0xFFD98245)
        Element.SILVER -> Color(0xFFCFD8DC)
        Element.GOLD -> Color(0xFFFFD54F)
        Element.VITAE -> Color(0xFFE57373)
        Element.MORS -> Color(0xFF5C6BC0)
        Element.QUINTESSENCE -> Color(0xFFCE93D8)
    }

    fun elementTextColor(element: Element): Color = when (element) {
        Element.AIR, Element.SALT, Element.QUICKSILVER, Element.SILVER, Element.GOLD, Element.QUINTESSENCE ->
            Color(0xFF10151E)
        else -> Color(0xFFFFFFFF)
    }
}

private val AlchemicalDarkScheme = darkColorScheme(
    primary = AlchemicalColors.Brass,
    onPrimary = Color(0xFF1A1408),
    secondary = AlchemicalColors.GlyphTeal,
    onSecondary = Color(0xFF071A18),
    tertiary = AlchemicalColors.Copper,
    background = AlchemicalColors.Background,
    onBackground = AlchemicalColors.Parchment,
    surface = AlchemicalColors.Surface,
    onSurface = AlchemicalColors.Parchment,
    surfaceVariant = AlchemicalColors.SurfaceElevated,
    onSurfaceVariant = AlchemicalColors.MutedText,
    error = AlchemicalColors.CollisionRed
)

@Composable
fun MechanicalPuzzleTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AlchemicalDarkScheme,
        content = content
    )
}
