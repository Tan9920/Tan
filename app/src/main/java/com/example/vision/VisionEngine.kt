package com.example.vision

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.Image
import android.util.DisplayMetrics
import android.view.Display
import com.blockblast.bot.PieceInput
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class RgbColor(val r: Int, val g: Int, val b: Int) {
    fun distanceTo(other: RgbColor): Float {
        val dr = (r - other.r).toFloat()
        val dg = (g - other.g).toFloat()
        val db = (b - other.b).toFloat()
        return sqrt(dr * dr + dg * dg + db * db)
    }

    fun toHex(): String = String.format("#%02X%02X%02X", r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class ScreenMetricsInfo(
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
)

data class VisionFrameResult(
    val boardMask: Long,
    val filledCount: Int,
    val pieces: List<PieceInput>,
    val boardBgColor: RgbColor,
    val trayBgColor: RgbColor,
    val anchorGradient: Float,
    val analyzeTimeMs: Float,
    val screenWidth: Int,
    val screenHeight: Int,
    val skippedBrightTrayPixels: Int,
    val cellColors: IntArray,
)

/**
 * Pure Kotlin VisionEngine — zero C/NDK, zero PNG compression/saves.
 * Operates directly on RGBA_8888 ImageReader ByteBuffer in RAM (or ARGB IntArray for testing).
 */
object VisionEngine {
    // Default normalized 8x8 board bounds
    val DEFAULT_BOARD_RECT = NormalizedRect(
        left = 0.0519f,
        top = 0.2392f,
        right = 0.9472f,
        bottom = 0.6396f,
    )

    @Volatile
    var activeBoardRect: NormalizedRect = DEFAULT_BOARD_RECT

    // Default normalized 3 tray slots
    const val TRAY_TOP = 0.6750f
    const val TRAY_BOTTOM = 0.8650f
    val TRAY_X_RANGES: Array<Pair<Float, Float>> = arrayOf(
        0.0533f to 0.3510f,
        0.3510f to 0.6490f,
        0.6490f to 0.9467f,
    )

    // Narrow strip above the tray for clean background sampling (immune to bottom ad banner & sparkles)
    const val TRAY_BG_STRIP_TOP = 0.652f
    const val TRAY_BG_STRIP_BOTTOM = 0.672f
    const val BRIGHT_PIXEL_THRESHOLD = 245

    const val MAX_PIECE_DIM = 5
    const val BOARD_SIZE = 8

    /**
     * Reads real screen dimensions using DisplayManager + DisplayMetrics (works across API 24-37+).
     */
    fun readScreenMetrics(context: Context): ScreenMetricsInfo {
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        if (display != null) {
            display.getRealMetrics(dm)
        } else {
            dm.setTo(context.resources.displayMetrics)
        }
        return ScreenMetricsInfo(
            widthPx = max(1, dm.widthPixels),
            heightPx = max(1, dm.heightPixels),
            densityDpi = if (dm.densityDpi > 0) dm.densityDpi else DisplayMetrics.DENSITY_DEFAULT,
        )
    }

    /**
     * Computes exact pixel center of an 8x8 board target cell (row, col).
     */
    fun boardCellCenter(
        row: Int,
        col: Int,
        screenWidth: Int,
        screenHeight: Int,
        boardRect: NormalizedRect = activeBoardRect,
    ): Pair<Float, Float> {
        val left = boardRect.left * screenWidth
        val top = boardRect.top * screenHeight
        val right = boardRect.right * screenWidth
        val bottom = boardRect.bottom * screenHeight
        val cellW = (right - left) / BOARD_SIZE
        val cellH = (bottom - top) / BOARD_SIZE
        return (left + (col + 0.5f) * cellW) to (top + (row + 0.5f) * cellH)
    }

    /**
     * Analyzes an ImageReader RGBA_8888 frame directly in RAM.
     * Caller MUST close `image` in a finally block right after this method returns.
     */
    fun analyzeImage(
        image: Image,
        boardRect: NormalizedRect = activeBoardRect,
    ): VisionFrameResult {
        val plane = image.planes[0]
        val buffer = plane.buffer.duplicate()
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val width = image.width
        val height = image.height
        val accessor = object : PixelAccessor {
            override val w: Int = width
            override val h: Int = height
            override fun readRgb(x: Int, y: Int, out: IntArray) {
                val cx = x.coerceIn(0, width - 1)
                val cy = y.coerceIn(0, height - 1)
                val idx = cy * rowStride + cx * pixelStride
                out[0] = buffer.get(idx).toInt() and 0xFF
                out[1] = buffer.get(idx + 1).toInt() and 0xFF
                out[2] = buffer.get(idx + 2).toInt() and 0xFF
            }
        }
        return analyzePixels(accessor, boardRect)
    }

    /**
     * Analyzes an ARGB_8888 IntArray directly in RAM (used for verification & preview calibration).
     */
    fun analyzeArgbArray(
        pixels: IntArray,
        width: Int,
        height: Int,
        boardRect: NormalizedRect = activeBoardRect,
    ): VisionFrameResult {
        val accessor = object : PixelAccessor {
            override val w: Int = width
            override val h: Int = height
            override fun readRgb(x: Int, y: Int, out: IntArray) {
                val cx = x.coerceIn(0, width - 1)
                val cy = y.coerceIn(0, height - 1)
                val argb = pixels[cy * width + cx]
                out[0] = (argb ushr 16) and 0xFF
                out[1] = (argb ushr 8) and 0xFF
                out[2] = argb and 0xFF
            }
        }
        return analyzePixels(accessor, boardRect)
    }

    private interface PixelAccessor {
        val w: Int
        val h: Int
        fun readRgb(x: Int, y: Int, out: IntArray)
    }

    private data class CellStats(
        val row: Int,
        val col: Int,
        val avgR: Float,
        val avgG: Float,
        val avgB: Float,
        val gradient: Float,
    ) {
        fun color(): RgbColor = RgbColor(avgR.toInt(), avgG.toInt(), avgB.toInt())
    }

    private fun analyzePixels(
        px: PixelAccessor,
        boardRect: NormalizedRect,
    ): VisionFrameResult {
        val startNs = System.nanoTime()
        val width = px.w
        val height = px.h
        val rgb = IntArray(3)

        // 1. Sample 8x8 board cells with interior patch gradients (flat-gradient anchor)
        val bLeft = boardRect.left * width
        val bTop = boardRect.top * height
        val bRight = boardRect.right * width
        val bBottom = boardRect.bottom * height
        val cellW = (bRight - bLeft) / BOARD_SIZE
        val cellH = (bBottom - bTop) / BOARD_SIZE

        val gridSamples = 7
        val patchR = FloatArray(gridSamples * gridSamples)
        val patchG = FloatArray(gridSamples * gridSamples)
        val patchB = FloatArray(gridSamples * gridSamples)

        val cells = ArrayList<CellStats>(64)
        for (r in 0 until BOARD_SIZE) {
            for (c in 0 until BOARD_SIZE) {
                val x0 = bLeft + c * cellW + cellW * 0.20f
                val x1 = bLeft + (c + 1) * cellW - cellW * 0.20f
                val y0 = bTop + r * cellH + cellH * 0.20f
                val y1 = bTop + (r + 1) * cellH - cellH * 0.20f

                var sumR = 0f
                var sumG = 0f
                var sumB = 0f
                var k = 0
                for (sy in 0 until gridSamples) {
                    val fy = if (gridSamples > 1) sy.toFloat() / (gridSamples - 1) else 0.5f
                    val y = (y0 + (y1 - y0) * fy).toInt()
                    for (sx in 0 until gridSamples) {
                        val fx = if (gridSamples > 1) sx.toFloat() / (gridSamples - 1) else 0.5f
                        val x = (x0 + (x1 - x0) * fx).toInt()
                        px.readRgb(x, y, rgb)
                        val fr = rgb[0].toFloat()
                        val fg = rgb[1].toFloat()
                        val fb = rgb[2].toFloat()
                        patchR[k] = fr
                        patchG[k] = fg
                        patchB[k] = fb
                        sumR += fr
                        sumG += fg
                        sumB += fb
                        k++
                    }
                }
                val count = k.toFloat()
                // Compute mean finite-difference gradient magnitude inside the cell
                var gradSum = 0f
                var gradPairs = 0
                for (sy in 0 until gridSamples) {
                    for (sx in 0 until gridSamples) {
                        val idx = sy * gridSamples + sx
                        if (sx + 1 < gridSamples) {
                            val rightIdx = idx + 1
                            gradSum += abs(patchR[rightIdx] - patchR[idx]) +
                                abs(patchG[rightIdx] - patchG[idx]) +
                                abs(patchB[rightIdx] - patchB[idx])
                            gradPairs++
                        }
                        if (sy + 1 < gridSamples) {
                            val downIdx = idx + gridSamples
                            gradSum += abs(patchR[downIdx] - patchR[idx]) +
                                abs(patchG[downIdx] - patchG[idx]) +
                                abs(patchB[downIdx] - patchB[idx])
                            gradPairs++
                        }
                    }
                }
                val meanGrad = if (gradPairs > 0) gradSum / gradPairs else 0f
                cells.add(CellStats(r, c, sumR / count, sumG / count, sumB / count, meanGrad))
            }
        }

        // Flat-gradient anchor: pick the flattest cluster so light/pink/pearl themes never invert
        val (boardBg, anchorGrad, boardThreshold) = findFlatGradientAnchor(cells)

        var boardMask = 0L
        var filledCount = 0
        val cellColors = IntArray(64)
        for (cell in cells) {
            val cColor = cell.color()
            val idx = cell.row * 8 + cell.col
            cellColors[idx] = (0xFF shl 24) or (cColor.r shl 16) or (cColor.g shl 8) or cColor.b
            val dist = cColor.distanceTo(boardBg)
            val gradDelta = cell.gradient - anchorGrad
            val isFilled = dist > boardThreshold || (dist > boardThreshold * 0.65f && gradDelta > 18f)
            if (isFilled) {
                boardMask = boardMask or (1L shl idx)
                filledCount++
            }
        }

        // 2. Sample narrow strip above tray y=[0.652..0.672], skipping bright pixels > 245
        val (trayBg, skippedBright, traySpread) = sampleTrayBackgroundStrip(px, boardRect, rgb)
        val trayThreshold = (traySpread * 2.6f + 26f).coerceIn(30f, 64f)

        // 3. Extract up to 3 pieces (max 5x5) with accurate screen pixel centers
        val nominalTrayPitch = max(12f, cellW * 0.56f)
        val pieces = ArrayList<PieceInput>(3)
        for (slotIdx in 0 until 3) {
            val (nx0, nx1) = TRAY_X_RANGES[slotIdx]
            val sx0 = (nx0 * width).toInt().coerceIn(0, width - 1)
            val sx1 = (nx1 * width).toInt().coerceIn(sx0 + 1, width)
            val sy0 = (TRAY_TOP * height).toInt().coerceIn(0, height - 1)
            val sy1 = (TRAY_BOTTOM * height).toInt().coerceIn(sy0 + 1, height)

            val piece = extractTrayPiece(
                px = px,
                slotIndex = slotIdx,
                x0 = sx0,
                y0 = sy0,
                x1 = sx1,
                y1 = sy1,
                trayBg = trayBg,
                threshold = trayThreshold,
                nominalPitch = nominalTrayPitch,
                rgb = rgb,
            )
            if (piece != null) {
                pieces.add(piece)
            }
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000f
        return VisionFrameResult(
            boardMask = boardMask,
            filledCount = filledCount,
            pieces = pieces,
            boardBgColor = boardBg,
            trayBgColor = trayBg,
            anchorGradient = anchorGrad,
            analyzeTimeMs = elapsedMs,
            screenWidth = width,
            screenHeight = height,
            skippedBrightTrayPixels = skippedBright,
            cellColors = cellColors,
        )
    }

    private data class AnchorResult(
        val bgColor: RgbColor,
        val meanGradient: Float,
        val threshold: Float,
    )

    private fun findFlatGradientAnchor(cells: List<CellStats>): AnchorResult {
        if (cells.isEmpty()) return AnchorResult(RgbColor(20, 26, 40), 0f, 36f)
        val sortedByGrad = cells.sortedBy { it.gradient }
        val poolSize = max(12, min(sortedByGrad.size, (sortedByGrad.size * 0.48f).toInt()))
        val flatPool = sortedByGrad.subList(0, poolSize)

        val clusterRadius = 26f
        var bestWeight = -1f
        var bestMembers: List<CellStats> = listOf(flatPool.first())

        for (seed in flatPool) {
            val sr = seed.avgR
            val sg = seed.avgG
            val sb = seed.avgB
            var wSum = 0f
            val members = ArrayList<CellStats>(poolSize)
            for (cand in sortedByGrad) {
                val dr = cand.avgR - sr
                val dg = cand.avgG - sg
                val db = cand.avgB - sb
                val dist = sqrt(dr * dr + dg * dg + db * db)
                if (dist <= clusterRadius) {
                    members.add(cand)
                    // Strongly favor flat (low-gradient) clusters even on bright/pastel themes
                    wSum += 1f / (1f + cand.gradient * 0.25f)
                }
            }
            if (wSum > bestWeight) {
                bestWeight = wSum
                bestMembers = members
            }
        }

        // Compute weighted centroid + gradient of the winning flattest cluster
        var sumW = 0f
        var sumR = 0f
        var sumG = 0f
        var sumB = 0f
        var sumGrad = 0f
        for (m in bestMembers) {
            val w = 1f / (1f + m.gradient * 0.2f)
            sumW += w
            sumR += m.avgR * w
            sumG += m.avgG * w
            sumB += m.avgB * w
            sumGrad += m.gradient * w
        }
        val bg = RgbColor(
            (sumR / sumW).toInt().coerceIn(0, 255),
            (sumG / sumW).toInt().coerceIn(0, 255),
            (sumB / sumW).toInt().coerceIn(0, 255),
        )
        val anchorGrad = sumGrad / sumW

        val dists = bestMembers.map { it.color().distanceTo(bg) }.sorted()
        val p90 = if (dists.isNotEmpty()) dists[(dists.size - 1) * 9 / 10] else 6f
        val threshold = (p90 * 2.1f + 22f).coerceIn(24f, 56f)
        return AnchorResult(bg, anchorGrad, threshold)
    }

    private data class StripSampleResult(
        val bgColor: RgbColor,
        val skippedBright: Int,
        val spread: Float,
    )

    private fun sampleTrayBackgroundStrip(
        px: PixelAccessor,
        boardRect: NormalizedRect,
        rgb: IntArray,
    ): StripSampleResult {
        val x0 = (boardRect.left * px.w).toInt().coerceIn(0, px.w - 1)
        val x1 = (boardRect.right * px.w).toInt().coerceIn(x0 + 1, px.w)
        val y0 = (TRAY_BG_STRIP_TOP * px.h).toInt().coerceIn(0, px.h - 1)
        val y1 = (TRAY_BG_STRIP_BOTTOM * px.h).toInt().coerceIn(y0 + 1, px.h)
        val stepX = max(1, (x1 - x0) / 80)
        val stepY = max(1, (y1 - y0) / 10)

        val rs = ArrayList<Int>(400)
        val gs = ArrayList<Int>(400)
        val bs = ArrayList<Int>(400)
        val fallbackR = ArrayList<Int>(400)
        val fallbackG = ArrayList<Int>(400)
        val fallbackB = ArrayList<Int>(400)
        var skipped = 0

        var y = y0
        while (y < y1) {
            var x = x0
            while (x < x1) {
                px.readRgb(x, y, rgb)
                val r = rgb[0]
                val g = rgb[1]
                val b = rgb[2]
                fallbackR.add(r)
                fallbackG.add(g)
                fallbackB.add(b)
                if (r > BRIGHT_PIXEL_THRESHOLD || g > BRIGHT_PIXEL_THRESHOLD || b > BRIGHT_PIXEL_THRESHOLD) {
                    skipped++
                } else {
                    rs.add(r)
                    gs.add(g)
                    bs.add(b)
                }
                x += stepX
            }
            y += stepY
        }

        val useR = if (rs.isNotEmpty()) rs else fallbackR
        val useG = if (gs.isNotEmpty()) gs else fallbackG
        val useB = if (bs.isNotEmpty()) bs else fallbackB
        if (useR.isEmpty()) return StripSampleResult(RgbColor(20, 26, 40), skipped, 4f)

        val medR = medianOf(useR)
        val medG = medianOf(useG)
        val medB = medianOf(useB)
        val bg = RgbColor(medR, medG, medB)

        val dists = FloatArray(useR.size) { i ->
            val dr = (useR[i] - medR).toFloat()
            val dg = (useG[i] - medG).toFloat()
            val db = (useB[i] - medB).toFloat()
            sqrt(dr * dr + dg * dg + db * db)
        }
        dists.sort()
        val p80 = dists[(dists.size - 1) * 4 / 5]
        return StripSampleResult(bg, skipped, p80)
    }

    private fun extractTrayPiece(
        px: PixelAccessor,
        slotIndex: Int,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        trayBg: RgbColor,
        threshold: Float,
        nominalPitch: Float,
        rgb: IntArray,
    ): PieceInput? {
        val sw = x1 - x0
        val sh = y1 - y0
        if (sw < 10 || sh < 10) return null

        val step = max(1, min(sw, sh) / 96)
        val gw = max(1, (sw + step - 1) / step)
        val gh = max(1, (sh + step - 1) / step)
        val fg = BooleanArray(gw * gh)
        var totalFg = 0

        for (gy in 0 until gh) {
            val py = (y0 + gy * step).coerceIn(y0, y1 - 1)
            for (gx in 0 until gw) {
                val pxCoord = (x0 + gx * step).coerceIn(x0, x1 - 1)
                px.readRgb(pxCoord, py, rgb)
                val dr = (rgb[0] - trayBg.r).toFloat()
                val dg = (rgb[1] - trayBg.g).toFloat()
                val db = (rgb[2] - trayBg.b).toFloat()
                val dist = sqrt(dr * dr + dg * dg + db * db)
                if (dist > threshold) {
                    fg[gy * gw + gx] = true
                    totalFg++
                }
            }
        }

        // Reject noise / empty slot
        val minAreaPx = max(12, ((nominalPitch * 0.45f) / step).let { (it * it).toInt() })
        if (totalFg < minAreaPx) return null

        // Filter isolated single-sample speckles before computing bounding box
        var minGx = gw
        var maxGx = -1
        var minGy = gh
        var maxGy = -1
        for (gy in 0 until gh) {
            for (gx in 0 until gw) {
                if (!fg[gy * gw + gx]) continue
                var neighbors = 0
                if (gx > 0 && fg[gy * gw + gx - 1]) neighbors++
                if (gx + 1 < gw && fg[gy * gw + gx + 1]) neighbors++
                if (gy > 0 && fg[(gy - 1) * gw + gx]) neighbors++
                if (gy + 1 < gh && fg[(gy + 1) * gw + gx]) neighbors++
                if (neighbors >= 2) {
                    if (gx < minGx) minGx = gx
                    if (gx > maxGx) maxGx = gx
                    if (gy < minGy) minGy = gy
                    if (gy > maxGy) maxGy = gy
                }
            }
        }
        if (maxGx < minGx || maxGy < minGy) return null

        val boxPxW = (maxGx - minGx + 1) * step
        val boxPxH = (maxGy - minGy + 1) * step

        val estCols = estimateBlockCount(
            lengthPx = boxPxW.toFloat(),
            nominalPitch = nominalPitch,
            otherLengthPx = boxPxH.toFloat(),
        )
        val estRows = estimateBlockCount(
            lengthPx = boxPxH.toFloat(),
            nominalPitch = nominalPitch,
            otherLengthPx = boxPxW.toFloat(),
        )

        val cellSpanX = (maxGx - minGx + 1).toFloat() / estCols
        val cellSpanY = (maxGy - minGy + 1).toFloat() / estRows
        val rawMatrix = Array(estRows) { ByteArray(estCols) }
        var ones = 0

        for (r in 0 until estRows) {
            val gyStart = (minGy + (r + 0.18f) * cellSpanY).toInt().coerceIn(minGy, maxGy)
            val gyEnd = (minGy + (r + 0.82f) * cellSpanY).toInt().coerceIn(gyStart, maxGy)
            for (c in 0 until estCols) {
                val gxStart = (minGx + (c + 0.18f) * cellSpanX).toInt().coerceIn(minGx, maxGx)
                val gxEnd = (minGx + (c + 0.82f) * cellSpanX).toInt().coerceIn(gxStart, maxGx)
                var hit = 0
                var tot = 0
                for (gy in gyStart..gyEnd) {
                    for (gx in gxStart..gxEnd) {
                        tot++
                        if (fg[gy * gw + gx]) hit++
                    }
                }
                if (tot > 0 && hit.toFloat() / tot >= 0.30f) {
                    rawMatrix[r][c] = 1
                    ones++
                }
            }
        }
        if (ones == 0) return null

        val trimmed = trimMatrix(rawMatrix) ?: return null
        val centerX = x0 + (minGx + maxGx + 1) * 0.5f * step
        val centerY = y0 + (minGy + maxGy + 1) * 0.5f * step
        return PieceInput(
            slotIndex = slotIndex,
            matrix = trimmed,
            centerX = centerX,
            centerY = centerY,
        )
    }

    private fun estimateBlockCount(
        lengthPx: Float,
        nominalPitch: Float,
        otherLengthPx: Float,
    ): Int {
        // Use aspect + nominal pitch clamped strictly to [1..5]
        val byPitch = Math.round(lengthPx / max(1f, nominalPitch))
        if (byPitch in 1..MAX_PIECE_DIM) return byPitch
        val unit = max(1f, min(lengthPx, otherLengthPx))
        val byAspect = Math.round(lengthPx / unit)
        return byAspect.coerceIn(1, MAX_PIECE_DIM)
    }

    private fun trimMatrix(matrix: Array<ByteArray>): Array<ByteArray>? {
        val h = matrix.size
        val w = if (h > 0) matrix[0].size else 0
        var r0 = h
        var r1 = -1
        var c0 = w
        var c1 = -1
        for (r in 0 until h) {
            for (c in 0 until w) {
                if (matrix[r][c].toInt() != 0) {
                    if (r < r0) r0 = r
                    if (r > r1) r1 = r
                    if (c < c0) c0 = c
                    if (c > c1) c1 = c
                }
            }
        }
        if (r1 < r0 || c1 < c0) return null
        val outH = (r1 - r0 + 1).coerceAtMost(MAX_PIECE_DIM)
        val outW = (c1 - c0 + 1).coerceAtMost(MAX_PIECE_DIM)
        return Array(outH) { r ->
            ByteArray(outW) { c -> matrix[r0 + r][c0 + c] }
        }
    }

    private fun medianOf(values: List<Int>): Int {
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }
}
