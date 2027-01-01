package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.blockblast.bot.BestPlan
import com.example.bot.ActiveDragVisual
import com.example.bot.StyledPiece
import com.example.ui.theme.BoardEmptyCell
import com.example.ui.theme.BoardGridBg
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.min

@Composable
fun InteractiveBoardAndTray(
    boardMask: Long,
    boardColors: LongArray,
    trayPieces: List<StyledPiece>,
    currentPlan: BestPlan?,
    nextStepIndex: Int,
    activeDrag: ActiveDragVisual?,
    clearingMask: Long,
    interactiveEdit: Boolean,
    onToggleCell: (row: Int, col: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val ghostStep = currentPlan?.steps?.getOrNull(nextStepIndex)
    val ghostPiece = ghostStep?.let { step ->
        trayPieces.find { it.input.slotIndex == step.pieceIndex }
            ?: trayPieces.getOrNull(step.pieceIndex)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 8x8 Board Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(BoardGridBg)
                .border(1.dp, HairlineBorder, RoundedCornerShape(20.dp))
                .padding(8.dp)
                .testTag("board_8x8_canvas"),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(interactiveEdit) {
                        if (!interactiveEdit) return@pointerInput
                        detectTapGestures { offset ->
                            val cellW = size.width / 8f
                            val cellH = size.height / 8f
                            val col = (offset.x / cellW).toInt().coerceIn(0, 7)
                            val row = (offset.y / cellH).toInt().coerceIn(0, 7)
                            onToggleCell(row, col)
                        }
                    },
            ) {
                val cellW = size.width / 8f
                val cellH = size.height / 8f
                val gap = min(cellW, cellH) * 0.08f
                val drawW = cellW - gap * 2f
                val drawH = cellH - gap * 2f
                val radius = CornerRadius(min(drawW, drawH) * 0.2f)

                // Draw base 8x8 cells
                for (r in 0 until 8) {
                    for (c in 0 until 8) {
                        val bit = r * 8 + c
                        val x = c * cellW + gap
                        val y = r * cellH + gap
                        val isFilled = ((boardMask ushr bit) and 1L) != 0L
                        val isClearing = ((clearingMask ushr bit) and 1L) != 0L

                        if (isClearing) {
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset(x, y),
                                size = Size(drawW, drawH),
                                cornerRadius = radius,
                            )
                            drawRoundRect(
                                color = EmeraldBright.copy(alpha = 0.7f),
                                topLeft = Offset(x, y),
                                size = Size(drawW, drawH),
                                cornerRadius = radius,
                            )
                        } else if (isFilled) {
                            val rawColor = boardColors.getOrElse(bit) { 0L }
                            val baseColor = if (rawColor != 0L) Color(rawColor) else colorScheme.secondary
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        lerpWhite(baseColor, 0.22f),
                                        baseColor,
                                        lerpBlack(baseColor, 0.22f),
                                    ),
                                    startY = y,
                                    endY = y + drawH,
                                ),
                                topLeft = Offset(x, y),
                                size = Size(drawW, drawH),
                                cornerRadius = radius,
                            )
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.18f),
                                topLeft = Offset(x + 1.5f, y + 1.5f),
                                size = Size(drawW - 3f, drawH - 3f),
                                cornerRadius = radius,
                                style = Stroke(width = 1.5f),
                            )
                        } else {
                            drawRoundRect(
                                color = BoardEmptyCell,
                                topLeft = Offset(x, y),
                                size = Size(drawW, drawH),
                                cornerRadius = radius,
                            )
                        }
                    }
                }

                // Draw BotBrainV32 next planned placement ghost outline
                if (ghostStep != null && ghostPiece != null && activeDrag == null) {
                    val m = ghostPiece.input.matrix
                    val accent = colorScheme.primary
                    for (r in m.indices) {
                        for (c in m[r].indices) {
                            if (m[r][c].toInt() != 0) {
                                val br = ghostStep.row + r
                                val bc = ghostStep.col + c
                                if (br in 0..7 && bc in 0..7) {
                                    val x = bc * cellW + gap
                                    val y = br * cellH + gap
                                    drawRoundRect(
                                        color = accent.copy(alpha = 0.25f),
                                        topLeft = Offset(x, y),
                                        size = Size(drawW, drawH),
                                        cornerRadius = radius,
                                    )
                                    drawRoundRect(
                                        color = accent,
                                        topLeft = Offset(x, y),
                                        size = Size(drawW, drawH),
                                        cornerRadius = radius,
                                        style = Stroke(width = 3f),
                                    )
                                }
                            }
                        }
                    }
                }

                // Draw active drag animation gliding into the target cell
                if (activeDrag != null) {
                    val m = activeDrag.piece.input.matrix
                    val pColor = Color(activeDrag.piece.colorArgb)
                    val p = activeDrag.progress
                    val startYOffset = size.height * 0.48f * (1f - p)
                    val scale = 0.78f + 0.22f * p

                    for (r in m.indices) {
                        for (c in m[r].indices) {
                            if (m[r][c].toInt() != 0) {
                                val br = activeDrag.targetRow + r
                                val bc = activeDrag.targetCol + c
                                val cx = bc * cellW + cellW / 2f
                                val cy = br * cellH + cellH / 2f + startYOffset
                                val w = drawW * scale
                                val h = drawH * scale
                                drawRoundRect(
                                    color = pColor.copy(alpha = 0.92f),
                                    topLeft = Offset(cx - w / 2f, cy - h / 2f),
                                    size = Size(w, h),
                                    cornerRadius = radius,
                                )
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.45f),
                                    topLeft = Offset(cx - w / 2f, cy - h / 2f),
                                    size = Size(w, h),
                                    cornerRadius = radius,
                                    style = Stroke(width = 2f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3-Slot Tray Preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colorScheme.surface)
                .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (slotIdx in 0 until 3) {
                val piece = trayPieces.find { it.input.slotIndex == slotIdx }
                val stepOrder = currentPlan?.steps?.indexOfFirst {
                    val p = trayPieces.getOrNull(it.pieceIndex)
                    p?.input?.slotIndex == slotIdx
                } ?: -1
                val isNext = stepOrder == nextStepIndex && stepOrder >= 0

                TraySlotCard(
                    slotIndex = slotIdx,
                    piece = piece,
                    stepNumber = if (stepOrder >= 0) stepOrder + 1 else null,
                    isNext = isNext,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TraySlotCard(
    slotIndex: Int,
    piece: StyledPiece?,
    stepNumber: Int?,
    isNext: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val borderColor = if (isNext) colorScheme.primary else HairlineBorder
    val bgColor = if (isNext) colorScheme.primaryContainer.copy(alpha = 0.55f) else colorScheme.surfaceVariant.copy(alpha = 0.45f)

    Box(
        modifier = modifier
            .height(82.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(if (isNext) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(6.dp),
    ) {
        if (piece != null) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
            ) {
                val m = piece.input.matrix
                val rows = m.size
                val cols = if (rows > 0) m[0].size else 0
                if (rows == 0 || cols == 0) return@Canvas

                val maxDim = maxOf(rows, cols, 3)
                val unit = min(size.width, size.height) / maxDim
                val totalW = cols * unit
                val totalH = rows * unit
                val ox = (size.width - totalW) / 2f
                val oy = (size.height - totalH) / 2f
                val gap = unit * 0.1f
                val cColor = Color(piece.colorArgb)

                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        if (m[r][c].toInt() != 0) {
                            drawRoundRect(
                                color = cColor,
                                topLeft = Offset(ox + c * unit + gap, oy + r * unit + gap),
                                size = Size(unit - gap * 2f, unit - gap * 2f),
                                cornerRadius = CornerRadius(unit * 0.2f),
                            )
                        }
                    }
                }
            }
            if (stepNumber != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isNext) colorScheme.primary else colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "#$stepNumber",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (isNext) colorScheme.onPrimary else colorScheme.onSurface,
                    )
                }
            }
            Text(
                text = piece.label,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        } else {
            Text(
                text = "Khe ${slotIndex + 1}",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

private fun lerpWhite(color: Color, factor: Float): Color {
    return Color(
        red = color.red + (1f - color.red) * factor,
        green = color.green + (1f - color.green) * factor,
        blue = color.blue + (1f - color.blue) * factor,
        alpha = color.alpha,
    )
}

private fun lerpBlack(color: Color, factor: Float): Color {
    return Color(
        red = color.red * (1f - factor),
        green = color.green * (1f - factor),
        blue = color.blue * (1f - factor),
        alpha = color.alpha,
    )
}
