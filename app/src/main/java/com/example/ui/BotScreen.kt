package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blockblast.bot.BotBrainV32
import com.example.bot.BotMode
import com.example.bot.BotRunState
import com.example.bot.BotUiState
import com.example.ui.components.BrainJsonInputDialog
import com.example.ui.components.BrainUpdateCard
import com.example.ui.components.InAppFloatingPill
import com.example.ui.components.InteractiveBoardAndTray
import com.example.ui.components.SequentialPermissionWizardDialog
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.vision.VisionEngine
import kotlin.math.roundToInt

@Composable
fun BotScreen(
    state: BotUiState,
    onToggleBot: () -> Unit,
    onSwitchMode: (BotMode) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOverlayPermissionClick: () -> Unit,
    onToggleSystemOverlay: () -> Unit,
    onRequestMediaProjection: () -> Unit,
    onStopMediaProjection: () -> Unit,
    onSaveTargetPackage: (String) -> Unit,
    onOpenBrainJsonDialog: () -> Unit,
    onDismissBrainJsonDialog: () -> Unit,
    onApplyBrainJson: (String) -> Unit,
    onPickBrainJsonFile: () -> Unit,
    onResetBrainDefault: () -> Unit,
    onWizardGrantNext: () -> Unit,
    onWizardLater: () -> Unit,
    onSwipeDurationChange: (Int) -> Unit,
    onNormalDelayChange: (Int) -> Unit,
    onClearDelayChange: (Int) -> Unit,
    onToggleCell: (Int, Int) -> Unit,
    onResetBoard: (Boolean) -> Unit,
    onRedrawTray: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val density = LocalDensity.current
            val parentW = with(density) { maxWidth.toPx() }
            val parentH = with(density) { maxHeight.toPx() }
            val isWide = maxWidth >= 720.dp

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(top = 60.dp, bottom = 28.dp),
                    ) {
                        item { HeaderSection(state = state, onToggleBot = onToggleBot) }
                        item { LiveStatsRow(state = state) }
                        item { ModeSwitcher(mode = state.mode, onSwitchMode = onSwitchMode) }
                        item {
                            InteractiveBoardAndTray(
                                boardMask = state.boardMask,
                                boardColors = state.boardColors,
                                trayPieces = state.trayPieces,
                                currentPlan = state.currentPlan,
                                nextStepIndex = state.nextStepIndex,
                                activeDrag = state.activeDrag,
                                clearingMask = state.clearingMask,
                                interactiveEdit = !state.isRunning && state.mode == BotMode.IN_APP_SIMULATION,
                                onToggleCell = onToggleCell,
                            )
                        }
                        if (state.mode == BotMode.IN_APP_SIMULATION) {
                            item {
                                BoardQuickActions(
                                    enabled = !state.isRunning,
                                    onRedrawTray = onRedrawTray,
                                    onResetBoard = { onResetBoard(false) },
                                    onClearBoard = { onResetBoard(true) },
                                )
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(top = 60.dp, bottom = 28.dp),
                    ) {
                        item { StatusBanner(state = state) }
                        item {
                            PermissionSetupCard(
                                state = state,
                                onAccessibilityClick = onOpenAccessibilitySettings,
                                onOverlayClick = onOverlayPermissionClick,
                                onToggleOverlayService = onToggleSystemOverlay,
                                onMediaProjectionClick = {
                                    if (state.captureActive) onStopMediaProjection()
                                    else onRequestMediaProjection()
                                },
                            )
                        }
                        item {
                            ForegroundGuardCard(
                                state = state,
                                onSaveTargetPackage = onSaveTargetPackage,
                            )
                        }
                        item {
                            BrainUpdateCard(
                                state = state,
                                onOpenJsonDialog = onOpenBrainJsonDialog,
                                onPickJsonFile = onPickBrainJsonFile,
                                onResetDefault = onResetBrainDefault,
                            )
                        }
                        item {
                            TimingControlsCard(
                                swipeMs = state.timing.swipeDurationMs,
                                normalMs = state.timing.normalDelayMs,
                                clearMs = state.timing.clearDelayMs,
                                onSwipeChange = onSwipeDurationChange,
                                onNormalChange = onNormalDelayChange,
                                onClearChange = onClearDelayChange,
                            )
                        }
                        item { VisionTelemetryCard(state = state) }
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 68.dp, // Clears default top-right floating pill
                            bottom = 28.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item { HeaderSection(state = state, onToggleBot = onToggleBot) }
                        item {
                            PermissionSetupCard(
                                state = state,
                                onAccessibilityClick = onOpenAccessibilitySettings,
                                onOverlayClick = onOverlayPermissionClick,
                                onToggleOverlayService = onToggleSystemOverlay,
                                onMediaProjectionClick = {
                                    if (state.captureActive) onStopMediaProjection()
                                    else onRequestMediaProjection()
                                },
                            )
                        }
                        item {
                            ForegroundGuardCard(
                                state = state,
                                onSaveTargetPackage = onSaveTargetPackage,
                            )
                        }
                        item { LiveStatsRow(state = state) }
                        item { StatusBanner(state = state) }
                        item { ModeSwitcher(mode = state.mode, onSwitchMode = onSwitchMode) }
                        item {
                            InteractiveBoardAndTray(
                                boardMask = state.boardMask,
                                boardColors = state.boardColors,
                                trayPieces = state.trayPieces,
                                currentPlan = state.currentPlan,
                                nextStepIndex = state.nextStepIndex,
                                activeDrag = state.activeDrag,
                                clearingMask = state.clearingMask,
                                interactiveEdit = !state.isRunning && state.mode == BotMode.IN_APP_SIMULATION,
                                onToggleCell = onToggleCell,
                            )
                        }
                        if (state.mode == BotMode.IN_APP_SIMULATION) {
                            item {
                                BoardQuickActions(
                                    enabled = !state.isRunning,
                                    onRedrawTray = onRedrawTray,
                                    onResetBoard = { onResetBoard(false) },
                                    onClearBoard = { onResetBoard(true) },
                                )
                            }
                        }
                        item {
                            TimingControlsCard(
                                swipeMs = state.timing.swipeDurationMs,
                                normalMs = state.timing.normalDelayMs,
                                clearMs = state.timing.clearDelayMs,
                                onSwipeChange = onSwipeDurationChange,
                                onNormalChange = onNormalDelayChange,
                                onClearChange = onClearDelayChange,
                            )
                        }
                        item {
                            BrainUpdateCard(
                                state = state,
                                onOpenJsonDialog = onOpenBrainJsonDialog,
                                onPickJsonFile = onPickBrainJsonFile,
                                onResetDefault = onResetBrainDefault,
                            )
                        }
                        item { VisionTelemetryCard(state = state) }
                    }
                }
            }

            // In-app draggable pill defaulted to TOP-RIGHT corner (never blocks slot #3)
            if (state.showInAppPill) {
                InAppFloatingPill(
                    runState = state.runState,
                    parentWidthPx = parentW,
                    parentHeightPx = parentH,
                    onToggle = onToggleBot,
                )
            }
        }
    }

    if (state.showBrainJsonDialog) {
        BrainJsonInputDialog(
            onDismiss = onDismissBrainJsonDialog,
            onApplyJson = onApplyBrainJson,
        )
    }

    if (state.showPermissionWizard) {
        SequentialPermissionWizardDialog(
            mediaProjectionGranted = state.captureActive,
            overlayGranted = state.overlayPermissionGranted,
            accessibilityGranted = state.accessibilityEnabled,
            onGrantNext = onWizardGrantNext,
            onLater = onWizardLater,
        )
    }
}

@Composable
private fun HeaderSection(
    state: BotUiState,
    onToggleBot: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        colorScheme.surface,
                        colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    )
                )
            )
            .border(1.dp, HairlineBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "BlockSolver V32",
                style = MaterialTheme.typography.headlineMedium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            val syncBadge = if (state.mode == BotMode.SCREEN_VISION && state.captureActive) {
                " • DỮ LIỆU THẬT"
            } else ""
            Text(
                text = "${state.brainVersion} • NN α=${String.format("%.2f", state.brainAlpha)}$syncBadge",
                style = MaterialTheme.typography.labelSmall,
                color = if (syncBadge.isNotEmpty()) colorScheme.primary else colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val btnColor by animateColorAsState(
            targetValue = when (state.runState) {
                BotRunState.RUNNING -> colorScheme.error
                BotRunState.PAUSED -> colorScheme.tertiary
                BotRunState.STOPPED -> colorScheme.primary
            },
            label = "header_btn_color",
        )
        Button(
            onClick = onToggleBot,
            colors = ButtonDefaults.buttonColors(
                containerColor = btnColor,
                contentColor = colorScheme.onPrimary,
            ),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("header_toggle_bot_button"),
        ) {
            Icon(
                imageVector = if (state.isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = when (state.runState) {
                    BotRunState.RUNNING -> "DỪNG"
                    BotRunState.PAUSED -> "TIẾP TỤC"
                    BotRunState.STOPPED -> "CHẠY"
                },
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun PermissionSetupCard(
    state: BotUiState,
    onAccessibilityClick: () -> Unit,
    onOverlayClick: () -> Unit,
    onToggleOverlayService: () -> Unit,
    onMediaProjectionClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colorScheme.surface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "3 Quyền hoạt động trực tiếp",
            style = MaterialTheme.typography.titleMedium,
            color = colorScheme.onSurface,
        )

        // (1) Trợ năng (Accessibility)
        PermissionRowButton(
            icon = Icons.Filled.AccessibilityNew,
            title = "1. Trợ năng (Accessibility)",
            subtitle = "Tự vuốt khối & Khóa an toàn foreground",
            granted = state.accessibilityEnabled,
            badgeText = if (state.accessibilityEnabled) "ĐÃ CẤP" else "CHƯA CẤP",
            onClick = onAccessibilityClick,
            testTag = "accessibility_permission_button",
        )

        // (2) Nút nổi (Overlay)
        PermissionRowButton(
            icon = Icons.Filled.Layers,
            title = "2. Nút nổi (Overlay)",
            subtitle = if (state.overlayPermissionGranted) {
                if (state.overlayServiceRunning) {
                    "Đang hiện góc trên phải • Chạm để ẩn/hiện"
                } else {
                    "Đã cấp quyền • Chạm để bật nút nổi đè app"
                }
            } else {
                "Cho phép hiện nút nổi góc trên phải trên Block Blast"
            },
            granted = state.overlayPermissionGranted,
            badgeText = if (state.overlayPermissionGranted) "ĐÃ CẤP" else "CHƯA CẤP",
            onClick = {
                if (state.overlayPermissionGranted) onToggleOverlayService()
                else onOverlayClick()
            },
            testTag = "overlay_permission_button",
        )

        // (3) Đọc màn hình (MediaProjection)
        PermissionRowButton(
            icon = if (state.captureActive) Icons.Filled.StopScreenShare else Icons.Filled.ScreenShare,
            title = "3. Đọc màn hình (MediaProjection)",
            subtitle = if (state.captureActive) {
                "Đang quét RGBA_8888 trong RAM • Chạm để dừng"
            } else {
                "Đọc thẳng RAM qua ImageReader (try/finally đóng frame)"
            },
            granted = state.captureActive,
            badgeText = if (state.captureActive) "ĐÃ CẤP" else "CHƯA CẤP",
            onClick = onMediaProjectionClick,
            testTag = "media_projection_button",
        )

        if (!state.captureError.isNullOrBlank()) {
            Text(
                text = state.captureError,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.error,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun ForegroundGuardCard(
    state: BotUiState,
    onSaveTargetPackage: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    var draftPkg by remember(state.customTargetPackage) { mutableStateOf(state.customTargetPackage) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colorScheme.surface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    tint = if (state.isGameInForeground && state.isScreenOn) colorScheme.primary else colorScheme.tertiary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Khóa an toàn (Foreground Guard)",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                )
            }
            val guardLabel = when {
                !state.isScreenOn -> "TẮT MÀN HÌNH"
                state.isGameInForeground -> "TRONG GAME"
                else -> "ĐANG CHỜ"
            }
            val guardColor = if (state.isGameInForeground && state.isScreenOn) colorScheme.primary else colorScheme.tertiary
            val guardBg = if (state.isGameInForeground && state.isScreenOn) colorScheme.primaryContainer else colorScheme.tertiaryContainer
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(guardBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = guardLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = guardColor,
                )
            }
        }

        val currentLabel = state.foregroundPackage.ifBlank { "Chưa nhận sự kiện TYPE_WINDOW_STATE_CHANGED" }
        Text(
            text = "App đang mở: $currentLabel",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        OutlinedTextField(
            value = draftPkg,
            onValueChange = { draftPkg = it },
            singleLine = true,
            label = { Text("Package Block Blast (để trống = tự nhận \"block/blast\")") },
            textStyle = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("target_package_input"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { onSaveTargetPackage(draftPkg) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_target_package_button"),
            ) {
                Text("Lưu gói")
            }
            OutlinedButton(
                onClick = {
                    draftPkg = ""
                    onSaveTargetPackage("")
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("auto_target_package_button"),
            ) {
                Text("Tự động")
            }
            if (state.lastDetectedGamePackage.isNotBlank() && state.lastDetectedGamePackage != state.customTargetPackage) {
                TextButton(
                    onClick = {
                        draftPkg = state.lastDetectedGamePackage
                        onSaveTargetPackage(state.lastDetectedGamePackage)
                    },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(
                        text = "Dùng gói vừa mở",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRowButton(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    badgeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    val badgeColor = if (granted) colorScheme.primary else colorScheme.error
    val badgeBg = if (granted) colorScheme.primaryContainer else colorScheme.errorContainer

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, if (granted) colorScheme.primary.copy(alpha = 0.45f) else HairlineBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = badgeColor,
                )
            }
        }
    }
}

@Composable
private fun LiveStatsRow(state: BotUiState) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatTile(
            label = "Ô ĐẦY",
            value = "${state.filledCells}/64",
            accent = if (state.filledCells >= 42) colorScheme.error else colorScheme.secondary,
            modifier = Modifier.weight(1f),
        )
        StatTile(
            label = "COMBO",
            value = "x${state.comboStreak}",
            accent = if (state.comboStreak > 0) colorScheme.primary else colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        StatTile(
            label = "MAX",
            value = "x${state.maxCombo}",
            accent = colorScheme.tertiary,
            modifier = Modifier.weight(1f),
        )
        StatTile(
            label = "NƯỚC ĐI",
            value = "${state.movesCount}",
            accent = colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colorScheme.surface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
            ),
            color = accent,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatusBanner(state: BotUiState) {
    val colorScheme = MaterialTheme.colorScheme
    val dotColor = when (state.runState) {
        BotRunState.RUNNING -> colorScheme.primary
        BotRunState.PAUSED -> colorScheme.tertiary
        BotRunState.STOPPED -> colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = state.statusMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (state.lastSolveMs > 0f) {
            Text(
                text = "${String.format("%.1f", state.lastSolveMs)}ms",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun ModeSwitcher(
    mode: BotMode,
    onSwitchMode: (BotMode) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colorScheme.surface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ModeSegmentButton(
            label = "Chạy thật (Vision)",
            selected = mode == BotMode.SCREEN_VISION,
            onClick = { onSwitchMode(BotMode.SCREEN_VISION) },
            modifier = Modifier
                .weight(1f)
                .testTag("mode_vision_tab"),
        )
        ModeSegmentButton(
            label = "Mô phỏng thử",
            selected = mode == BotMode.IN_APP_SIMULATION,
            onClick = { onSwitchMode(BotMode.IN_APP_SIMULATION) },
            modifier = Modifier
                .weight(1f)
                .testTag("mode_simulation_tab"),
        )
    }
}

@Composable
private fun ModeSegmentButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val bg = if (selected) colorScheme.secondaryContainer else Color.Transparent
    val fg = if (selected) colorScheme.secondary else colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BoardQuickActions(
    enabled: Boolean,
    onRedrawTray: () -> Unit,
    onResetBoard: () -> Unit,
    onClearBoard: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = onRedrawTray,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("redraw_tray_button"),
        ) {
            Icon(Icons.Outlined.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(4.dp))
            Text("Đổi khay", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
            onClick = onResetBoard,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("reset_board_button"),
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(4.dp))
            Text("Làm mới", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
            onClick = onClearBoard,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("clear_board_button"),
        ) {
            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(4.dp))
            Text("Xóa trống", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TimingControlsCard(
    swipeMs: Int,
    normalMs: Int,
    clearMs: Int,
    onSwipeChange: (Int) -> Unit,
    onNormalChange: (Int) -> Unit,
    onClearChange: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colorScheme.surface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Speed,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Thanh chỉnh nhanh tốc độ",
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
            )
        }

        TimingSliderRow(
            label = "Thời gian vuốt kéo thả",
            valueMs = swipeMs,
            range = 40f..300f,
            defaultLabel = "Mặc định 110ms",
            onValueChange = onSwipeChange,
            testTag = "swipe_duration_slider",
        )
        TimingSliderRow(
            label = "Độ trễ sau nước thường",
            valueMs = normalMs,
            range = 40f..600f,
            defaultLabel = "Mặc định 160ms",
            onValueChange = onNormalChange,
            testTag = "normal_delay_slider",
        )
        TimingSliderRow(
            label = "Độ trễ sau khi clear dòng",
            valueMs = clearMs,
            range = 100f..800f,
            defaultLabel = "Mặc định 360ms",
            onValueChange = onClearChange,
            testTag = "clear_delay_slider",
        )
    }
}

@Composable
private fun TimingSliderRow(
    label: String,
    valueMs: Int,
    range: ClosedFloatingPointRange<Float>,
    defaultLabel: String,
    onValueChange: (Int) -> Unit,
    testTag: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurface,
                )
                Text(
                    text = defaultLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "${valueMs}ms",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = colorScheme.primary,
            )
        }
        Slider(
            value = valueMs.toFloat(),
            onValueChange = { onValueChange((it / 5f).roundToInt() * 5) },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = colorScheme.primary,
                activeTrackColor = colorScheme.primary,
                inactiveTrackColor = colorScheme.surfaceContainerHigh,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
        )
    }
}

@Composable
private fun VisionTelemetryCard(state: BotUiState) {
    val colorScheme = MaterialTheme.colorScheme
    val t = state.visionTelemetry
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colorScheme.surface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Memory,
                contentDescription = null,
                tint = colorScheme.secondary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Thông số VisionEngine & BotBrain",
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
            )
        }

        TelemetryLine("Kích thước màn hình", "${t.screenWidth} × ${t.screenHeight} px")
        val activeRect = VisionEngine.activeBoardRect
        TelemetryLine(
            "Vùng bàn 8x8",
            "L=${String.format("%.4f", activeRect.left)}, T=${String.format("%.4f", activeRect.top)}, R=${String.format("%.4f", activeRect.right)}, B=${String.format("%.4f", activeRect.bottom)}",
        )
        TelemetryLine("Dải nền khay", "y=[0.652..0.672] (bỏ >${VisionEngine.BRIGHT_PIXEL_THRESHOLD})")
        TelemetryLine(
            "Màu nền bàn / khay",
            "${t.boardBgHex} / ${t.trayBgHex} (grad=${String.format("%.1f", t.anchorGradient)})",
        )
        TelemetryLine("Khung hình đã đọc", "${t.frameCount} (${String.format("%.1f", t.analyzeMs)} ms/frame)")
        TelemetryLine(
            "Giải BotBrainV32",
            String.format("%.1f ms • Score=%.2f • msc=%d", state.lastSolveMs, state.lastNeuralScore, state.movesSinceClear),
        )
    }
}

@Composable
private fun TelemetryLine(label: String, value: String) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
