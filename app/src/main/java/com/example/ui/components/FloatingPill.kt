package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.bot.BotRunState
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurfaceHighest
import com.example.ui.theme.TextPrimary
import kotlin.math.roundToInt

/**
 * Draggable in-app Floating Pill toggle.
 * Default position: TOP-RIGHT corner so it never covers tray slot #3 at bottom.
 * Displays 3 states: "BOT: TẮT", "BOT: CHẠY" (emerald), and "BOT: TẠM DỪNG" (amber).
 */
@Composable
fun InAppFloatingPill(
    runState: BotRunState,
    parentWidthPx: Float,
    parentHeightPx: Float,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val marginPx = with(density) { 14.dp.toPx() }
    val topMarginPx = with(density) { 12.dp.toPx() }
    var pillSize by remember { mutableStateOf(IntSize(400, 130)) }
    var initialized by remember { mutableFloatStateOf(0f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    // Default to TOP-RIGHT corner so slot #3 at bottom is always clear
    if (initialized == 0f && parentWidthPx > 0f && parentHeightPx > 0f) {
        offsetX = (parentWidthPx - pillSize.width - marginPx).coerceAtLeast(marginPx)
        offsetY = topMarginPx
        initialized = 1f
    }

    val targetBg = when (runState) {
        BotRunState.RUNNING -> EmeraldPrimary
        BotRunState.PAUSED -> AmberTertiary
        BotRunState.STOPPED -> SlateSurfaceHighest
    }
    val targetFg = when (runState) {
        BotRunState.RUNNING, BotRunState.PAUSED -> ObsidianBg
        BotRunState.STOPPED -> TextPrimary
    }
    val targetBorder = when (runState) {
        BotRunState.RUNNING -> EmeraldBright
        BotRunState.PAUSED -> AmberTertiary
        BotRunState.STOPPED -> HairlineBorder
    }

    val bgColor by animateColorAsState(targetBg, spring(), label = "pill_bg")
    val contentColor by animateColorAsState(targetFg, spring(), label = "pill_fg")
    val borderColor by animateColorAsState(targetBorder, spring(), label = "pill_border")

    val labelText = when (runState) {
        BotRunState.RUNNING -> "BOT: CHẠY"
        BotRunState.PAUSED -> "BOT: TẠM DỪNG"
        BotRunState.STOPPED -> "BOT: TẮT"
    }

    Surface(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .onSizeChanged { newSize ->
                val wasInitial = pillSize == IntSize(400, 130)
                pillSize = newSize
                if (parentWidthPx > 0f && parentHeightPx > 0f) {
                    val maxX = (parentWidthPx - newSize.width - marginPx).coerceAtLeast(marginPx)
                    val maxY = (parentHeightPx - newSize.height - marginPx).coerceAtLeast(topMarginPx)
                    if (wasInitial) {
                        offsetX = maxX
                        offsetY = topMarginPx
                    } else {
                        offsetX = offsetX.coerceIn(marginPx, maxX)
                        offsetY = offsetY.coerceIn(topMarginPx, maxY)
                    }
                }
            }
            .shadow(elevation = 12.dp, shape = RoundedCornerShape(999.dp))
            .clip(RoundedCornerShape(999.dp))
            .border(1.5.dp, borderColor, RoundedCornerShape(999.dp))
            .pointerInput(parentWidthPx, parentHeightPx, pillSize) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val maxX = (parentWidthPx - pillSize.width - marginPx).coerceAtLeast(marginPx)
                    val maxY = (parentHeightPx - pillSize.height - marginPx).coerceAtLeast(topMarginPx)
                    offsetX = (offsetX + dragAmount.x).coerceIn(marginPx, maxX)
                    offsetY = (offsetY + dragAmount.y).coerceIn(topMarginPx, maxY)
                }
            }
            .clickable(onClick = onToggle)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("floating_bot_pill"),
        color = bgColor,
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.DragIndicator,
                contentDescription = "Kéo để di chuyển nút nổi",
                tint = contentColor.copy(alpha = 0.65f),
                modifier = Modifier.size(16.dp),
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when (runState) {
                        BotRunState.RUNNING -> Icons.Filled.Pause
                        BotRunState.PAUSED -> Icons.Filled.Warning
                        BotRunState.STOPPED -> Icons.Filled.PlayArrow
                    },
                    contentDescription = labelText,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = contentColor,
            )
        }
    }
}
