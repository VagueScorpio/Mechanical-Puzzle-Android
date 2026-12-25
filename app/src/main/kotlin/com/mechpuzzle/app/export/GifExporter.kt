package com.mechpuzzle.app.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.mechpuzzle.app.ui.theme.AlchemicalColors
import com.mechpuzzle.sim.engine.RenderFrame
import com.mechpuzzle.sim.engine.SimulationEngine
import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.hex.Vec2
import com.mechpuzzle.sim.model.BondType
import com.mechpuzzle.sim.model.MechanismKind
import com.mechpuzzle.sim.model.PuzzleDefinition
import com.mechpuzzle.sim.model.Solution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Offscreen 1-loop animated GIF89a recorder rendering a winning machine directly from
 * `:core-sim`'s interpolated [RenderFrame] snapshots.
 */
object GifExporter {

    private const val WIDTH = 384
    private const val HEIGHT = 384
    private const val SUB_FRAMES_PER_CYCLE = 4
    private const val FRAME_DELAY_CS = 9 // 90 ms per frame (~11 FPS crisp mechanical loop)

    suspend fun exportLoopGif(
        context: Context,
        puzzle: PuzzleDefinition,
        solution: Solution
    ): Uri = withContext(Dispatchers.Default) {
        val engine = SimulationEngine(puzzle, solution)
        val loopCycles = engine.loopPeriod.coerceIn(1, 32)
        val frames = mutableListOf<Bitmap>()

        // Advance one warm-up cycle if needed so steady-state loop looks great, then capture 1 full loop
        val totalCycles = loopCycles
        for (c in 0 until totalCycles) {
            engine.stepCycle()
            for (s in 1..SUB_FRAMES_PER_CYCLE) {
                val t = s.toDouble() / SUB_FRAMES_PER_CYCLE.toDouble()
                val renderFrame = engine.sampleFrame(t)
                frames.add(renderOffscreenBitmap(puzzle, solution, renderFrame))
            }
        }
        if (frames.isEmpty()) {
            frames.add(renderOffscreenBitmap(puzzle, solution, engine.sampleFrame(1.0)))
        }

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportDir, "${puzzle.id}_${solution.solutionId}.gif")
        FileOutputStream(outFile).use { fos ->
            fos.write(encodeGif89a(frames, WIDTH, HEIGHT, FRAME_DELAY_CS))
        }
        frames.forEach { it.recycle() }

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    private fun renderOffscreenBitmap(
        puzzle: PuzzleDefinition,
        solution: Solution,
        frame: RenderFrame
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(20, 27, 38))

        // Auto-frame camera around all placed parts & active atoms
        val worldPoints = mutableListOf<Vec2>()
        solution.parts.forEach { part ->
            worldPoints.add(part.position.toWorld())
            part.trackHexes.forEach { worldPoints.add(it.toWorld()) }
        }
        frame.atoms.forEach { worldPoints.add(it.position) }

        val minX = (worldPoints.minOfOrNull { it.x } ?: -2.0) - 1.5
        val maxX = (worldPoints.maxOfOrNull { it.x } ?: 2.0) + 1.5
        val minY = (worldPoints.minOfOrNull { it.y } ?: -2.0) - 1.5
        val maxY = (worldPoints.maxOfOrNull { it.y } ?: 2.0) + 1.5
        val span = maxOf(maxX - minX, maxY - minY, 4.5)
        val scale = (WIDTH * 0.86 / span).toFloat()
        val cx = ((minX + maxX) * 0.5).toFloat()
        val cy = ((minY + maxY) * 0.5).toFloat()
        val hexRadius = scale / HexCoord.SQRT3.toFloat()

        fun toPx(v: Vec2): Pair<Float, Float> =
            (WIDTH / 2f + (v.x.toFloat() - cx) * scale) to (HEIGHT / 2f + (v.y.toFloat() - cy) * scale)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        fun drawHex(coord: HexCoord, fill: Int, stroke: Int, sw: Float) {
            val (px, py) = toPx(coord.toWorld())
            val path = Path()
            for (i in 0 until 6) {
                val angle = (60.0 * i - 30.0) * PI / 180.0
                val vx = px + (hexRadius * 0.92f * cos(angle)).toFloat()
                val vy = py + (hexRadius * 0.92f * sin(angle)).toFloat()
                if (i == 0) path.moveTo(vx, vy) else path.lineTo(vx, vy)
            }
            path.close()
            fillPaint.color = fill
            canvas.drawPath(path, fillPaint)
            strokePaint.color = stroke
            strokePaint.strokeWidth = sw
            canvas.drawPath(path, strokePaint)
        }

        // Background hexes
        for (q in -6..6) {
            for (r in -6..6) {
                if (kotlin.math.abs(q + r) <= 6) {
                    drawHex(HexCoord(q, r), Color.rgb(25, 34, 49), Color.rgb(42, 56, 79), 1.5f)
                }
            }
        }

        // Tracks & Glyphs & Pads
        for (part in solution.parts) {
            when {
                part.asMechanism() == MechanismKind.TRACK -> {
                    val hexes = if (part.trackHexes.isNotEmpty()) part.trackHexes else listOf(part.position)
                    strokePaint.color = Color.rgb(140, 115, 75)
                    strokePaint.strokeWidth = hexRadius * 0.22f
                    for (i in 0 until hexes.lastIndex) {
                        val (x1, y1) = toPx(hexes[i].toWorld())
                        val (x2, y2) = toPx(hexes[i + 1].toWorld())
                        canvas.drawLine(x1, y1, x2, y2, strokePaint)
                    }
                }
                part.asGlyph() != null -> {
                    val glyph = part.asGlyph()!!
                    for (h in glyph.worldHexes(part.position, part.rotation)) {
                        drawHex(h, Color.argb(70, 38, 166, 154), Color.rgb(38, 166, 154), 2.5f)
                    }
                }
                part.isReagent -> {
                    drawHex(part.position, Color.argb(65, 67, 160, 71), Color.rgb(67, 160, 71), 2.5f)
                }
                part.isProduct -> {
                    drawHex(part.position, Color.argb(65, 255, 202, 40), Color.rgb(255, 202, 40), 2.5f)
                }
            }
        }

        // Mechanisms
        for (mech in frame.mechanisms) {
            val (bx, by) = toPx(mech.basePosition)
            strokePaint.color = Color.rgb(212, 166, 74)
            strokePaint.strokeWidth = hexRadius * 0.16f
            for (rotOffset in mech.kind.gripperRotationOffsets()) {
                val angle = mech.rotationRadians + rotOffset * HexCoord.SIXTY_DEG_RAD
                val tx = bx + (cos(angle) * mech.armLength * scale).toFloat()
                val ty = by + (sin(angle) * mech.armLength * scale).toFloat()
                canvas.drawLine(bx, by, tx, ty, strokePaint)
                strokePaint.strokeWidth = 3f
                canvas.drawCircle(tx, ty, hexRadius * 0.38f, strokePaint)
                strokePaint.strokeWidth = hexRadius * 0.16f
            }
            fillPaint.color = Color.rgb(33, 44, 62)
            canvas.drawCircle(bx, by, hexRadius * 0.40f, fillPaint)
            strokePaint.strokeWidth = 3f
            canvas.drawCircle(bx, by, hexRadius * 0.40f, strokePaint)
        }

        // Bonds
        for (bond in frame.bonds) {
            val (x1, y1) = toPx(bond.from)
            val (x2, y2) = toPx(bond.to)
            strokePaint.color = if (bond.type == BondType.TRIPLEX) Color.rgb(255, 138, 101) else Color.rgb(212, 166, 74)
            strokePaint.strokeWidth = hexRadius * 0.18f
            canvas.drawLine(x1, y1, x2, y2, strokePaint)
        }

        // Atoms
        for (atom in frame.atoms) {
            val (ax, ay) = toPx(atom.position)
            val argb = colorToArgb(AlchemicalColors.elementColor(atom.element))
            val radius = hexRadius * 0.48f
            fillPaint.color = argb
            canvas.drawCircle(ax, ay, radius, fillPaint)
            textPaint.color = colorToArgb(AlchemicalColors.elementTextColor(atom.element))
            textPaint.textSize = (radius * 0.85f).coerceIn(10f, 22f)
            canvas.drawText(atom.element.symbol, ax, ay + textPaint.textSize * 0.35f, textPaint)
        }

        // Subtle footer title + metrics watermark
        textPaint.color = Color.rgb(242, 231, 208)
        textPaint.textSize = 14f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            "${puzzle.title}  •  ${frame.metrics.cost}G / ${frame.metrics.cycles}C / ${frame.metrics.area}A",
            10f,
            HEIGHT - 10f,
            textPaint
        )

        return bitmap
    }

    private fun colorToArgb(composeColor: androidx.compose.ui.graphics.Color): Int =
        Color.argb(
            (composeColor.alpha * 255).toInt(),
            (composeColor.red * 255).toInt(),
            (composeColor.green * 255).toInt(),
            (composeColor.blue * 255).toInt()
        )

    /**
     * Pure-Kotlin GIF89a LZW encoder with a 216-color web-safe + grayscale global palette
     * (256 entries, 8-bit LZW) and Netscape 2.0 infinite-loop extension.
     */
    private fun encodeGif89a(
        frames: List<Bitmap>,
        width: Int,
        height: Int,
        delayCs: Int
    ): ByteArray {
        val out = ByteArrayOutputStream()

        // Header GIF89a
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))

        // Logical Screen Descriptor (256-color global color table: packed = 0xF7)
        writeShortLE(out, width)
        writeShortLE(out, height)
        out.write(0xF7) // Global Color Table flag=1, color res=7, sort=0, size=7 (2^(7+1)=256)
        out.write(0x00) // Background color index
        out.write(0x00) // Pixel aspect ratio

        // Global Color Table: 6x6x6 RGB cube (216 colors) + 40 neutral/dark shades
        val paletteR = IntArray(256)
        val paletteG = IntArray(256)
        val paletteB = IntArray(256)
        var idx = 0
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    paletteR[idx] = r * 51
                    paletteG[idx] = g * 51
                    paletteB[idx] = b * 51
                    out.write(paletteR[idx])
                    out.write(paletteG[idx])
                    out.write(paletteB[idx])
                    idx++
                }
            }
        }
        while (idx < 256) {
            val v = ((idx - 216) * 255) / 39
            paletteR[idx] = v
            paletteG[idx] = v
            paletteB[idx] = v
            out.write(v)
            out.write(v)
            out.write(v)
            idx++
        }

        // Netscape 2.0 Application Extension for infinite looping
        out.write(0x21)
        out.write(0xFF)
        out.write(11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(3)
        out.write(1)
        writeShortLE(out, 0) // loop forever
        out.write(0)

        val pixels = IntArray(width * height)
        val indexed = ByteArray(width * height)

        for (bmp in frames) {
            bmp.getPixels(pixels, 0, width, 0, 0, width, height)
            for (i in pixels.indices) {
                val c = pixels[i]
                val r = ((c shr 16) and 0xFF) * 5 / 255
                val g = ((c shr 8) and 0xFF) * 5 / 255
                val b = (c and 0xFF) * 5 / 255
                indexed[i] = (r * 36 + g * 6 + b).toByte()
            }

            // Graphic Control Extension
            out.write(0x21)
            out.write(0xF9)
            out.write(4)
            out.write(0x04) // disposal = do not dispose
            writeShortLE(out, delayCs)
            out.write(0) // transparent color index
            out.write(0) // block terminator

            // Image Descriptor
            out.write(0x2C)
            writeShortLE(out, 0)
            writeShortLE(out, 0)
            writeShortLE(out, width)
            writeShortLE(out, height)
            out.write(0x00) // no local color table

            // LZW Image Data (minCodeSize = 8)
            writeLzwData(out, indexed, minCodeSize = 8)
        }

        // Trailer
        out.write(0x3B)
        return out.toByteArray()
    }

    private fun writeLzwData(out: ByteArrayOutputStream, indices: ByteArray, minCodeSize: Int) {
        out.write(minCodeSize)
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1

        var codeSize = minCodeSize + 1
        var nextCode = eoiCode + 1
        val maxCode = 4096

        val table = HashMap<Int, Int>(4096)
        val subBlock = ByteArray(255)
        var subBlockLen = 0
        var bitBuffer = 0
        var bitCount = 0

        fun flushSubBlock() {
            if (subBlockLen > 0) {
                out.write(subBlockLen)
                out.write(subBlock, 0, subBlockLen)
                subBlockLen = 0
            }
        }

        fun emitCode(code: Int) {
            bitBuffer = bitBuffer or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                subBlock[subBlockLen++] = (bitBuffer and 0xFF).toByte()
                bitBuffer = bitBuffer ushr 8
                bitCount -= 8
                if (subBlockLen == 255) flushSubBlock()
            }
        }

        emitCode(clearCode)
        var prefix = indices[0].toInt() and 0xFF

        for (i in 1 until indices.size) {
            val k = indices[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val found = table[key]
            if (found != null) {
                prefix = found
            } else {
                emitCode(prefix)
                if (nextCode < maxCode) {
                    table[key] = nextCode++
                    if (nextCode > (1 shl codeSize) && codeSize < 12) {
                        codeSize++
                    }
                } else {
                    emitCode(clearCode)
                    table.clear()
                    codeSize = minCodeSize + 1
                    nextCode = eoiCode + 1
                }
                prefix = k
            }
        }
        emitCode(prefix)
        emitCode(eoiCode)

        if (bitCount > 0) {
            subBlock[subBlockLen++] = (bitBuffer and 0xFF).toByte()
        }
        flushSubBlock()
        out.write(0) // zero-length block terminator
    }

    private fun writeShortLE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }
}
