package com.example.bot

import com.blockblast.bot.BestPlan
import com.blockblast.bot.BotBrainV32
import com.blockblast.bot.MoveStep
import com.example.accessibility.BlockBlastAccessibilityService
import com.example.capture.CaptureStateHolder
import com.example.vision.VisionEngine
import com.example.vision.VisionFrameResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.random.Random

enum class BotMode {
    IN_APP_SIMULATION,
    SCREEN_VISION,
}

data class BotTimingConfig(
    val swipeDurationMs: Int = 110,
    val normalDelayMs: Int = 160,
    val clearDelayMs: Int = 360,
)

data class ActiveDragVisual(
    val piece: StyledPiece,
    val targetRow: Int,
    val targetCol: Int,
    val clears: Int,
    val progress: Float,
)

data class VisionTelemetry(
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val boardBgHex: String = "#121926",
    val trayBgHex: String = "#0F1520",
    val anchorGradient: Float = 0f,
    val analyzeMs: Float = 0f,
    val skippedBrightPixels: Int = 0,
    val detectedPiecesCount: Int = 0,
    val frameCount: Long = 0L,
)

data class BotUiState(
    val mode: BotMode = BotMode.IN_APP_SIMULATION,
    val runState: BotRunState = BotRunState.STOPPED,
    val showInAppPill: Boolean = true,
    val timing: BotTimingConfig = BotTimingConfig(),
    val boardMask: Long = 0L,
    val boardColors: LongArray = LongArray(64) { 0L },
    val trayPieces: List<StyledPiece> = emptyList(),
    val currentPlan: BestPlan? = null,
    val nextStepIndex: Int = 0,
    val activeDrag: ActiveDragVisual? = null,
    val clearingMask: Long = 0L,
    val filledCells: Int = 0,
    val comboStreak: Int = 0,
    val maxCombo: Int = 0,
    val movesCount: Int = 0,
    val movesSinceClear: Int = 0,
    val totalClearedLines: Int = 0,
    val lastSolveMs: Float = 0f,
    val lastNeuralScore: Double = 0.0,
    val gameOver: Boolean = false,
    val isLiveFrameSynced: Boolean = false,
    val statusMessage: String = "Sẵn sàng • Nhấn BOT: CHẠY để bắt đầu",
    val captureActive: Boolean = false,
    val captureError: String? = null,
    val accessibilityEnabled: Boolean = false,
    val overlayPermissionGranted: Boolean = false,
    val overlayServiceRunning: Boolean = false,
    val foregroundPackage: String = "",
    val lastDetectedGamePackage: String = "",
    val customTargetPackage: String = "",
    val isGameInForeground: Boolean = false,
    val isScreenOn: Boolean = true,
    val visionTelemetry: VisionTelemetry = VisionTelemetry(),
    val notificationPermissionGranted: Boolean = true,
    val brainVersion: String = BotBrainV32.brainVersion,
    val brainAlpha: Double = BotBrainV32.nnAlpha,
    val brainIsCustom: Boolean = false,
    val brainUpdateMessage: String? = null,
    val brainUpdateIsError: Boolean = false,
    val showBrainJsonDialog: Boolean = false,
    val showPermissionWizard: Boolean = false,
    val permissionWizardDismissed: Boolean = false,
) {
    val isRunning: Boolean get() = runState == BotRunState.RUNNING

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BotUiState) return false
        return mode == other.mode &&
            runState == other.runState &&
            showInAppPill == other.showInAppPill &&
            timing == other.timing &&
            boardMask == other.boardMask &&
            boardColors.contentEquals(other.boardColors) &&
            trayPieces == other.trayPieces &&
            currentPlan == other.currentPlan &&
            nextStepIndex == other.nextStepIndex &&
            activeDrag == other.activeDrag &&
            clearingMask == other.clearingMask &&
            filledCells == other.filledCells &&
            comboStreak == other.comboStreak &&
            maxCombo == other.maxCombo &&
            movesCount == other.movesCount &&
            movesSinceClear == other.movesSinceClear &&
            totalClearedLines == other.totalClearedLines &&
            lastSolveMs == other.lastSolveMs &&
            lastNeuralScore == other.lastNeuralScore &&
            gameOver == other.gameOver &&
            isLiveFrameSynced == other.isLiveFrameSynced &&
            statusMessage == other.statusMessage &&
            captureActive == other.captureActive &&
            captureError == other.captureError &&
            accessibilityEnabled == other.accessibilityEnabled &&
            overlayPermissionGranted == other.overlayPermissionGranted &&
            overlayServiceRunning == other.overlayServiceRunning &&
            foregroundPackage == other.foregroundPackage &&
            lastDetectedGamePackage == other.lastDetectedGamePackage &&
            customTargetPackage == other.customTargetPackage &&
            isGameInForeground == other.isGameInForeground &&
            isScreenOn == other.isScreenOn &&
            visionTelemetry == other.visionTelemetry &&
            notificationPermissionGranted == other.notificationPermissionGranted &&
            brainVersion == other.brainVersion &&
            brainAlpha == other.brainAlpha &&
            brainIsCustom == other.brainIsCustom &&
            brainUpdateMessage == other.brainUpdateMessage &&
            brainUpdateIsError == other.brainUpdateIsError &&
            showBrainJsonDialog == other.showBrainJsonDialog &&
            showPermissionWizard == other.showPermissionWizard &&
            permissionWizardDismissed == other.permissionWizardDismissed
    }

    override fun hashCode(): Int {
        var result = mode.hashCode()
        result = 31 * result + runState.hashCode()
        result = 31 * result + boardMask.hashCode()
        result = 31 * result + boardColors.contentHashCode()
        result = 31 * result + trayPieces.hashCode()
        result = 31 * result + movesCount
        result = 31 * result + comboStreak
        result = 31 * result + captureActive.hashCode()
        result = 31 * result + accessibilityEnabled.hashCode()
        result = 31 * result + isGameInForeground.hashCode()
        return result
    }
}

/**
 * Background BotController running strictly on Dispatchers.Default.
 * - Uses BotBrainV32.kt verbatim for solving optimal placement plans.
 * - In SCREEN_VISION mode, syncs 100% real data from VisionEngine (NO sample cells/pieces).
 * - Checks Foreground Guard (Block Blast open + screen ON + permissions active) before every gesture.
 */
class BotController(
    private val scope: CoroutineScope,
    initialScreenWidth: Int = 1080,
    initialScreenHeight: Int = 2400,
) {
    private val rowMasks = LongArray(8) { r -> 0xFFL shl (r * 8) }
    private val colMasks = LongArray(8) { c -> 0x0101010101010101L shl c }
    private val rng = Random(System.currentTimeMillis())

    private val _state = MutableStateFlow(
        createSimulationState(initialScreenWidth, initialScreenHeight)
    )
    val state: StateFlow<BotUiState> = _state.asStateFlow()

    private var loopJob: Job? = null
    private var lastProcessedFrameCount: Long = -1L

    private fun createSimulationState(w: Int, h: Int): BotUiState {
        val seedColors = LongArray(64)
        var mask = 0L
        val presetCells = listOf(
            0 to 0, 0 to 1, 0 to 2, 1 to 0, 1 to 1,
            3 to 3, 3 to 4, 4 to 3, 4 to 4,
            6 to 5, 6 to 6, 6 to 7, 7 to 5, 7 to 6,
            2 to 6, 2 to 7, 3 to 7,
        )
        val palette = longArrayOf(0xFF38BDF8, 0xFF10B981, 0xFFF59E0B, 0xFF6366F1)
        presetCells.forEachIndexed { idx, (r, c) ->
            val bit = r * 8 + c
            mask = mask or (1L shl bit)
            seedColors[bit] = palette[idx % palette.size]
        }
        val tray = PieceCatalog.drawTray(rng)
        val plan = BotBrainV32.solveBestPlan(mask, tray.map { it.input }, 0, 0)
        return BotUiState(
            boardMask = mask,
            boardColors = seedColors,
            trayPieces = tray,
            currentPlan = plan,
            filledCells = java.lang.Long.bitCount(mask),
            lastNeuralScore = plan?.score ?: 0.0,
            visionTelemetry = VisionTelemetry(screenWidth = w, screenHeight = h),
        )
    }

    fun setScreenMetrics(width: Int, height: Int) {
        val current = _state.value
        _state.value = current.copy(
            visionTelemetry = current.visionTelemetry.copy(
                screenWidth = width,
                screenHeight = height,
            )
        )
    }

    fun setNotificationPermissionGranted(granted: Boolean) {
        _state.value = _state.value.copy(notificationPermissionGranted = granted)
    }

    fun setTiming(swipeMs: Int? = null, normalMs: Int? = null, clearMs: Int? = null) {
        val cur = _state.value.timing
        _state.value = _state.value.copy(
            timing = cur.copy(
                swipeDurationMs = (swipeMs ?: cur.swipeDurationMs).coerceIn(40, 300),
                normalDelayMs = (normalMs ?: cur.normalDelayMs).coerceIn(40, 600),
                clearDelayMs = (clearMs ?: cur.clearDelayMs).coerceIn(100, 800),
            )
        )
    }

    fun toggleInAppPill() {
        _state.value = _state.value.copy(showInAppPill = !_state.value.showInAppPill)
    }

    fun setBrainJsonDialogVisible(visible: Boolean) {
        _state.value = _state.value.copy(showBrainJsonDialog = visible)
    }

    fun setPermissionWizardVisible(visible: Boolean, userDismissed: Boolean = false) {
        _state.value = _state.value.copy(
            showPermissionWizard = visible,
            permissionWizardDismissed = if (userDismissed) true else _state.value.permissionWizardDismissed,
        )
    }

    fun applyBrainState(
        version: String,
        alpha: Double,
        isCustom: Boolean,
        message: String?,
        isError: Boolean,
        dragMs: Long? = null,
        delayNormalMs: Long? = null,
        delayClearMs: Long? = null,
    ) {
        val cur = _state.value
        val updatedTiming = cur.timing.copy(
            swipeDurationMs = dragMs?.toInt()?.coerceIn(40, 300) ?: cur.timing.swipeDurationMs,
            normalDelayMs = delayNormalMs?.toInt()?.coerceIn(40, 600) ?: cur.timing.normalDelayMs,
            clearDelayMs = delayClearMs?.toInt()?.coerceIn(100, 800) ?: cur.timing.clearDelayMs,
        )
        _state.value = cur.copy(
            timing = updatedTiming,
            brainVersion = version,
            brainAlpha = alpha,
            brainIsCustom = isCustom,
            brainUpdateMessage = message,
            brainUpdateIsError = isError,
        )
        if (!isError && cur.mode == BotMode.IN_APP_SIMULATION && !cur.isRunning) {
            recomputeSimulationPlan()
        }
    }

    fun syncGuardSnapshot(snap: GuardSnapshot) {
        val cur = _state.value
        _state.value = cur.copy(
            accessibilityEnabled = snap.accessibilityEnabled,
            overlayPermissionGranted = snap.overlayPermissionGranted,
            overlayServiceRunning = snap.overlayServiceRunning,
            foregroundPackage = snap.foregroundPackage,
            lastDetectedGamePackage = snap.lastDetectedGamePackage,
            customTargetPackage = snap.customTargetPackage,
            isGameInForeground = snap.isGameInForeground,
            isScreenOn = snap.isScreenOn,
        )
    }

    fun switchMode(mode: BotMode) {
        if (_state.value.mode == mode) return
        stop("Đã chuyển chế độ", BotRunState.STOPPED)
        if (mode == BotMode.SCREEN_VISION) {
            // Clear all sample/seed data so real VisionEngine output is 100% authentic
            _state.value = _state.value.copy(
                mode = BotMode.SCREEN_VISION,
                boardMask = 0L,
                boardColors = LongArray(64),
                trayPieces = emptyList(),
                currentPlan = null,
                nextStepIndex = 0,
                activeDrag = null,
                clearingMask = 0L,
                filledCells = 0,
                comboStreak = 0,
                maxCombo = 0,
                movesCount = 0,
                movesSinceClear = 0,
                totalClearedLines = 0,
                lastSolveMs = 0f,
                lastNeuralScore = 0.0,
                isLiveFrameSynced = false,
                statusMessage = if (_state.value.captureActive) {
                    "Đang chờ khung hình thật từ MediaProjection..."
                } else {
                    "Chưa cấp quyền MediaProjection (Nút 3)"
                },
            )
        } else {
            val fresh = createSimulationState(
                _state.value.visionTelemetry.screenWidth,
                _state.value.visionTelemetry.screenHeight,
            )
            _state.value = _state.value.copy(
                mode = BotMode.IN_APP_SIMULATION,
                boardMask = fresh.boardMask,
                boardColors = fresh.boardColors,
                trayPieces = fresh.trayPieces,
                currentPlan = fresh.currentPlan,
                nextStepIndex = 0,
                activeDrag = null,
                clearingMask = 0L,
                filledCells = fresh.filledCells,
                comboStreak = 0,
                maxCombo = 0,
                movesCount = 0,
                movesSinceClear = 0,
                totalClearedLines = 0,
                lastNeuralScore = fresh.lastNeuralScore,
                isLiveFrameSynced = false,
                gameOver = false,
                statusMessage = "Mô phỏng nội bộ • Nhấn BOT: CHẠY",
            )
        }
    }

    fun toggleCell(row: Int, col: Int) {
        if (_state.value.isRunning || _state.value.mode != BotMode.IN_APP_SIMULATION) return
        if (row !in 0..7 || col !in 0..7) return
        val bit = row * 8 + col
        val mask = _state.value.boardMask xor (1L shl bit)
        val colors = _state.value.boardColors.copyOf()
        colors[bit] = if (((mask ushr bit) and 1L) != 0L) 0xFF38BDF8 else 0L
        _state.value = _state.value.copy(
            boardMask = mask,
            boardColors = colors,
            filledCells = java.lang.Long.bitCount(mask),
            gameOver = false,
            clearingMask = 0L,
        )
        recomputeSimulationPlan()
    }

    fun resetBoard(empty: Boolean = false) {
        stop("Đã làm mới bàn cờ", BotRunState.STOPPED)
        if (_state.value.mode == BotMode.SCREEN_VISION) {
            _state.value = _state.value.copy(
                comboStreak = 0,
                maxCombo = 0,
                movesCount = 0,
                movesSinceClear = 0,
                totalClearedLines = 0,
                statusMessage = "Đã đặt lại bộ đếm phiên quét thật",
            )
            return
        }
        val colors = LongArray(64)
        var mask = 0L
        if (!empty) {
            val palette = longArrayOf(0xFF38BDF8, 0xFF10B981, 0xFFF59E0B, 0xFF6366F1)
            val rows = listOf(0, 6, 7)
            var idx = 0
            for (r in rows) {
                for (c in 0..7) {
                    if ((r + c) % 2 == 0 || r == 7 && c < 5) {
                        val bit = r * 8 + c
                        mask = mask or (1L shl bit)
                        colors[bit] = palette[idx % palette.size]
                        idx++
                    }
                }
            }
        }
        val tray = PieceCatalog.drawTray(rng)
        val plan = BotBrainV32.solveBestPlan(mask, tray.map { it.input }, 0, 0)
        _state.value = _state.value.copy(
            boardMask = mask,
            boardColors = colors,
            trayPieces = tray,
            currentPlan = plan,
            nextStepIndex = 0,
            activeDrag = null,
            clearingMask = 0L,
            filledCells = java.lang.Long.bitCount(mask),
            comboStreak = 0,
            maxCombo = 0,
            movesCount = 0,
            movesSinceClear = 0,
            totalClearedLines = 0,
            lastNeuralScore = plan?.score ?: 0.0,
            gameOver = false,
            statusMessage = "Bàn cờ mới • Nhấn BOT: CHẠY",
        )
    }

    fun redrawTray() {
        if (_state.value.isRunning || _state.value.mode != BotMode.IN_APP_SIMULATION) return
        val tray = PieceCatalog.drawTray(rng)
        _state.value = _state.value.copy(
            trayPieces = tray,
            nextStepIndex = 0,
            gameOver = false,
        )
        recomputeSimulationPlan()
    }

    /**
     * Always synchronizes real VisionEngine frame data straight to UI state when capture is active.
     */
    fun onCaptureStatusChanged(
        active: Boolean,
        frameCount: Long,
        error: String?,
        frame: VisionFrameResult?,
    ) {
        val cur = _state.value
        val telemetry = if (frame != null) {
            VisionTelemetry(
                screenWidth = frame.screenWidth,
                screenHeight = frame.screenHeight,
                boardBgHex = frame.boardBgColor.toHex(),
                trayBgHex = frame.trayBgColor.toHex(),
                anchorGradient = frame.anchorGradient,
                analyzeMs = frame.analyzeTimeMs,
                skippedBrightPixels = frame.skippedBrightTrayPixels,
                detectedPiecesCount = frame.pieces.size,
                frameCount = frameCount,
            )
        } else {
            cur.visionTelemetry.copy(frameCount = frameCount)
        }

        // Real-time UI sync: mirror real board + 3 tray pieces directly when in SCREEN_VISION mode
        if (active && cur.mode == BotMode.SCREEN_VISION && frame != null) {
            val palette = longArrayOf(0xFF38BDF8, 0xFF10B981, 0xFFF59E0B)
            val liveTray = frame.pieces.mapIndexed { idx, p ->
                StyledPiece(
                    input = p,
                    colorArgb = palette[idx % palette.size],
                    label = "${p.h}x${p.w}",
                )
            }
            val liveColors = LongArray(64) { i ->
                if (((frame.boardMask ushr i) and 1L) != 0L) {
                    frame.cellColors[i].toLong() and 0xFFFFFFFFL
                } else 0L
            }
            val solveStart = System.nanoTime()
            val livePlan = if (frame.pieces.isNotEmpty()) {
                BotBrainV32.solveBestPlan(
                    boardMask = frame.boardMask,
                    pieces = frame.pieces,
                    movesSinceClear = cur.movesSinceClear,
                    comboStreak = cur.comboStreak,
                )
            } else {
                null
            }
            val solveMs = (System.nanoTime() - solveStart) / 1_000_000f

            _state.value = cur.copy(
                captureActive = true,
                captureError = error,
                visionTelemetry = telemetry,
                boardMask = frame.boardMask,
                boardColors = liveColors,
                trayPieces = liveTray,
                currentPlan = livePlan,
                filledCells = frame.filledCount,
                lastSolveMs = solveMs,
                lastNeuralScore = livePlan?.score ?: cur.lastNeuralScore,
                isLiveFrameSynced = true,
                statusMessage = if (cur.statusMessage.contains("Chưa cấp quyền MediaProjection")) {
                    "Đang đồng bộ khung hình thật từ MediaProjection"
                } else {
                    cur.statusMessage
                },
            )
        } else {
            _state.value = cur.copy(
                captureActive = active,
                captureError = error,
                visionTelemetry = telemetry,
            )
        }

        if (!active && cur.mode == BotMode.SCREEN_VISION && cur.isRunning) {
            pause(error ?: "Quyền MediaProjection đã dừng • Tự động tạm dừng")
        }
    }

    fun toggleRunning() {
        when (_state.value.runState) {
            BotRunState.RUNNING -> stop("Đã dừng • BOT: TẮT", BotRunState.STOPPED)
            BotRunState.STOPPED, BotRunState.PAUSED -> start()
        }
    }

    fun pause(reason: String) {
        stop(reason, BotRunState.PAUSED)
    }

    fun start() {
        if (_state.value.isRunning) return
        val cur = _state.value

        if (cur.mode == BotMode.SCREEN_VISION) {
            if (!cur.captureActive) {
                _state.value = cur.copy(
                    statusMessage = "Cần cấp quyền Đọc màn hình (MediaProjection) trước",
                )
                return
            }
            if (!cur.accessibilityEnabled || BlockBlastAccessibilityService.instance == null) {
                pause("Cần bật quyền Trợ năng (Accessibility) để tự vuốt")
                return
            }
            var snap = GuardStateHolder.snapshot.value
            if (!snap.isScreenOn) {
                pause("Màn hình đang tắt • Tự động tạm dừng")
                return
            }
            if (!snap.isGameInForeground) {
                BlockBlastAccessibilityService.instance?.refreshForegroundPackageNow()
                snap = GuardStateHolder.snapshot.value
            }
            // If user explicitly tapped Resume/Start while on top of the game with PiP/overlay
            // (and Accessibility XML does not grant canRetrieveWindowContent), allow resuming
            // using the last detected game package instead of permanently deadlocking in PAUSED.
            if (!snap.isGameInForeground && snap.lastDetectedGamePackage.isNotBlank()) {
                GuardStateHolder.updateForegroundPackage(snap.lastDetectedGamePackage)
                snap = GuardStateHolder.snapshot.value
            }
            if (!snap.isGameInForeground) {
                _state.value = cur.copy(
                    runState = BotRunState.PAUSED,
                    statusMessage = "Hãy mở Block Blast để bot tự vuốt (đang ở: ${snap.foregroundPackage.ifBlank { "trong app" }})",
                )
                GuardStateHolder.updateBotRunState(
                    BotRunState.PAUSED,
                    "Chưa mở Block Blast",
                )
                return
            }
        }

        if (cur.mode == BotMode.IN_APP_SIMULATION && cur.gameOver) {
            resetBoard(empty = false)
        }

        _state.value = _state.value.copy(
            runState = BotRunState.RUNNING,
            statusMessage = "BOT: CHẠY • BotBrainV32 đang hoạt động",
        )
        GuardStateHolder.updateBotRunState(BotRunState.RUNNING)
        CaptureStateHolder.updateBotRunning(true)

        loopJob?.cancel()
        loopJob = scope.launch(Dispatchers.Default) {
            if (_state.value.mode == BotMode.IN_APP_SIMULATION) {
                runSimulationLoop()
            } else {
                runRealDeviceLoop()
            }
        }
    }

    fun stop(reason: String = "BOT: TẮT", targetState: BotRunState = BotRunState.STOPPED) {
        loopJob?.cancel()
        loopJob = null
        _state.value = _state.value.copy(
            runState = targetState,
            activeDrag = null,
            clearingMask = 0L,
            statusMessage = reason,
        )
        GuardStateHolder.updateBotRunState(targetState, if (targetState == BotRunState.PAUSED) reason else null)
        CaptureStateHolder.updateBotRunning(false)
    }

    /**
     * Real device loop: MediaProjection RAM frame -> BotBrainV32.solveBestPlan ->
     * Foreground Guard verification -> AccessibilityService.dispatchGesture.
     */
    private suspend fun runRealDeviceLoop() {
        while (scope.isActive && _state.value.isRunning && _state.value.mode == BotMode.SCREEN_VISION) {
            val capture = CaptureStateHolder.status.value
            val guard = GuardStateHolder.snapshot.value
            val accService = BlockBlastAccessibilityService.instance

            // Strict Foreground Guard before processing or gesturing
            when {
                !capture.isActive -> {
                    pause(capture.lastError ?: "Quyền MediaProjection đã thu hồi • Tự động tạm dừng")
                    return
                }
                accService == null || !guard.accessibilityEnabled -> {
                    pause("Quyền Trợ năng đã tắt • Tự động tạm dừng")
                    return
                }
                !guard.isScreenOn -> {
                    pause("Màn hình đã tắt • Tự động tạm dừng")
                    return
                }
                !guard.isGameInForeground -> {
                    pause("Đã rời Block Blast • Tự động tạm dừng")
                    return
                }
            }

            val frame = capture.latestFrame
            if (frame == null || capture.frameCount == lastProcessedFrameCount) {
                delay(70L)
                continue
            }
            lastProcessedFrameCount = capture.frameCount

            if (frame.pieces.isEmpty()) {
                _state.value = _state.value.copy(
                    statusMessage = "Đang chờ 3 quân mới ở khay (${String.format("%.1f", frame.analyzeTimeMs)}ms)",
                )
                delay(120L)
                continue
            }

            val solveStartNs = System.nanoTime()
            val plan = BotBrainV32.solveBestPlan(
                boardMask = frame.boardMask,
                pieces = frame.pieces,
                movesSinceClear = _state.value.movesSinceClear,
                comboStreak = _state.value.comboStreak,
            )
            val solveMs = (System.nanoTime() - solveStartNs) / 1_000_000f

            if (plan == null || plan.steps.isEmpty()) {
                _state.value = _state.value.copy(
                    lastSolveMs = solveMs,
                    currentPlan = null,
                    statusMessage = "Không tìm thấy nước hợp lệ (${String.format("%.1f", solveMs)}ms)",
                )
                delay(200L)
                continue
            }

            _state.value = _state.value.copy(
                currentPlan = plan,
                lastSolveMs = solveMs,
                lastNeuralScore = plan.score,
                statusMessage = "Đang kéo ${plan.steps.size} quân • Giải ${String.format("%.1f", solveMs)}ms",
            )

            // Execute each move step with real AccessibilityService.dispatchGesture
            for ((stepIdx, step) in plan.steps.withIndex()) {
                if (!_state.value.isRunning) return

                // Re-check Foreground Guard right before every single swipe
                val checkGuard = GuardStateHolder.snapshot.value
                val liveAcc = BlockBlastAccessibilityService.instance
                if (liveAcc == null || !checkGuard.isGameInForeground || !checkGuard.isScreenOn || !CaptureStateHolder.status.value.isActive) {
                    pause("Khóa an toàn kích hoạt • Đã ngừng vuốt ngay lập tức")
                    return
                }

                val piece = frame.pieces.getOrNull(step.pieceIndex) ?: continue
                _state.value = _state.value.copy(nextStepIndex = stepIdx)

                val targetRowCenter = step.row + (piece.h - 1) * 0.5f
                val targetColCenter = step.col + (piece.w - 1) * 0.5f
                val rect = VisionEngine.activeBoardRect
                val bW = (rect.right - rect.left) * frame.screenWidth
                val bH = (rect.bottom - rect.top) * frame.screenHeight
                val cellW = bW / 8f
                val cellH = bH / 8f
                val (c0x, c0y) = VisionEngine.boardCellCenter(
                    row = 0,
                    col = 0,
                    screenWidth = frame.screenWidth,
                    screenHeight = frame.screenHeight,
                    boardRect = rect,
                )
                val targetCenterX = c0x + targetColCenter * cellW
                val targetCenterY = c0y + targetRowCenter * cellH
                val (endX, endY) = BotBrainV32.predictFingerEnd(
                    screenWidth = frame.screenWidth,
                    screenHeight = frame.screenHeight,
                    cellW = cellW,
                    cellH = cellH,
                    startX = piece.centerX,
                    startY = piece.centerY,
                    targetCenterX = targetCenterX,
                    targetCenterY = targetCenterY,
                    pieceH = piece.h,
                )

                _state.value = _state.value.copy(
                    statusMessage = "r=${step.row},c=${step.col} (${piece.centerX.toInt()},${piece.centerY.toInt()})→(${endX.toInt()},${endY.toInt()})",
                )
                val completed = awaitGesture(
                    service = liveAcc,
                    startX = piece.centerX,
                    startY = piece.centerY,
                    endX = endX,
                    endY = endY,
                    durationMs = _state.value.timing.swipeDurationMs.toLong(),
                )
                if (!completed) {
                    if (!GuardStateHolder.snapshot.value.isGameInForeground) {
                        pause("Đã rời game trong khi vuốt • Tự động tạm dừng")
                        return
                    }
                    break
                }

                // Exact comboStreak & movesSinceClear rule
                val cur = _state.value
                val newMsc: Int
                val newCombo: Int
                if (step.clears > 0) {
                    newCombo = cur.comboStreak + 1
                    newMsc = 0
                } else {
                    newMsc = cur.movesSinceClear + 1
                    newCombo = if (newMsc >= 3) 0 else cur.comboStreak
                }
                _state.value = cur.copy(
                    comboStreak = newCombo,
                    maxCombo = max(cur.maxCombo, newCombo),
                    movesCount = cur.movesCount + 1,
                    movesSinceClear = newMsc,
                    totalClearedLines = cur.totalClearedLines + step.clears,
                )

                val waitMs = if (step.clears > 0) {
                    _state.value.timing.clearDelayMs.toLong()
                } else {
                    _state.value.timing.normalDelayMs.toLong()
                }
                delay(waitMs)
            }
            // Wait briefly for next frame settle after tray clears
            delay(180L)
        }
    }

    private suspend fun awaitGesture(
        service: BlockBlastAccessibilityService,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
    ): Boolean = suspendCancellableCoroutine { cont ->
        val dispatched = service.dispatchDrag(
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
            durationMs = durationMs,
        ) { ok ->
            if (cont.isActive) cont.resume(ok)
        }
        if (!dispatched && cont.isActive) {
            cont.resume(false)
        }
    }

    private suspend fun runSimulationLoop() {
        while (scope.isActive && _state.value.isRunning && _state.value.mode == BotMode.IN_APP_SIMULATION) {
            var cur = _state.value
            if (cur.trayPieces.isEmpty()) {
                val nextTray = PieceCatalog.drawTray(rng)
                _state.value = cur.copy(trayPieces = nextTray, nextStepIndex = 0)
                cur = _state.value
            }

            val solveStartNs = System.nanoTime()
            val plan = BotBrainV32.solveBestPlan(
                boardMask = cur.boardMask,
                pieces = cur.trayPieces.map { it.input },
                movesSinceClear = cur.movesSinceClear,
                comboStreak = cur.comboStreak,
            )
            val solveMs = (System.nanoTime() - solveStartNs) / 1_000_000f

            if (plan == null || plan.steps.isEmpty()) {
                _state.value = cur.copy(
                    runState = BotRunState.STOPPED,
                    gameOver = true,
                    activeDrag = null,
                    currentPlan = null,
                    lastSolveMs = solveMs,
                    statusMessage = "Hết nước hợp lệ! Nhấn Làm mới để chơi lại.",
                )
                GuardStateHolder.updateBotRunState(BotRunState.STOPPED)
                CaptureStateHolder.updateBotRunning(false)
                return
            }

            _state.value = cur.copy(
                currentPlan = plan,
                lastSolveMs = solveMs,
                lastNeuralScore = plan.score,
                statusMessage = "Mô phỏng • Lập kế hoạch ${plan.steps.size} nước (${String.format("%.1f", solveMs)} ms)",
            )

            val originalTray = cur.trayPieces
            for ((stepIdx, step) in plan.steps.withIndex()) {
                if (!_state.value.isRunning || _state.value.mode != BotMode.IN_APP_SIMULATION) return
                val piece = originalTray.getOrNull(step.pieceIndex) ?: continue

                _state.value = _state.value.copy(nextStepIndex = stepIdx)
                val swipeMs = _state.value.timing.swipeDurationMs.toLong()
                val animFrames = 7
                val frameDelay = max(12L, swipeMs / animFrames)
                for (f in 1..animFrames) {
                    if (!_state.value.isRunning) return
                    val t = f.toFloat() / animFrames
                    _state.value = _state.value.copy(
                        activeDrag = ActiveDragVisual(
                            piece = piece,
                            targetRow = step.row,
                            targetCol = step.col,
                            clears = step.clears,
                            progress = easeOutCubic(t),
                        )
                    )
                    delay(frameDelay)
                }

                val after = applyPlacement(_state.value, piece, step)
                _state.value = after.first

                if (after.second != 0L) {
                    delay(_state.value.timing.clearDelayMs.toLong())
                    _state.value = _state.value.copy(clearingMask = 0L)
                } else {
                    delay(_state.value.timing.normalDelayMs.toLong())
                }
            }

            if (!_state.value.isRunning) return
            _state.value = _state.value.copy(
                trayPieces = PieceCatalog.drawTray(rng),
                nextStepIndex = 0,
                currentPlan = null,
            )
            delay(60L)
        }
    }

    private fun applyPlacement(
        state: BotUiState,
        piece: StyledPiece,
        step: MoveStep,
    ): Pair<BotUiState, Long> {
        var board = state.boardMask
        val colors = state.boardColors.copyOf()
        val m = piece.input.matrix
        for (r in m.indices) {
            for (c in m[r].indices) {
                if (m[r][c].toInt() != 0) {
                    val br = step.row + r
                    val bc = step.col + c
                    if (br in 0..7 && bc in 0..7) {
                        val bit = br * 8 + bc
                        board = board or (1L shl bit)
                        colors[bit] = piece.colorArgb
                    }
                }
            }
        }

        var clearMask = 0L
        var clearedLines = 0
        for (i in 0 until 8) {
            val rm = rowMasks[i]
            if ((board and rm) == rm) {
                clearMask = clearMask or rm
                clearedLines++
            }
            val cm = colMasks[i]
            if ((board and cm) == cm) {
                clearMask = clearMask or cm
                clearedLines++
            }
        }

        val finalBoard = board and clearMask.inv()
        if (clearMask != 0L) {
            for (bit in 0 until 64) {
                if (((clearMask ushr bit) and 1L) != 0L) colors[bit] = 0L
            }
        }

        val newMsc: Int
        val newCombo: Int
        if (clearedLines > 0) {
            newCombo = state.comboStreak + 1
            newMsc = 0
        } else {
            newMsc = state.movesSinceClear + 1
            newCombo = if (newMsc >= 3) 0 else state.comboStreak
        }
        val newMaxCombo = max(state.maxCombo, newCombo)
        val remainingTray = state.trayPieces.filterNot { it.input.slotIndex == piece.input.slotIndex }

        val updated = state.copy(
            boardMask = finalBoard,
            boardColors = colors,
            trayPieces = remainingTray,
            activeDrag = null,
            clearingMask = clearMask,
            filledCells = java.lang.Long.bitCount(finalBoard),
            comboStreak = newCombo,
            maxCombo = newMaxCombo,
            movesCount = state.movesCount + 1,
            movesSinceClear = newMsc,
            totalClearedLines = state.totalClearedLines + clearedLines,
            statusMessage = if (clearedLines > 0) {
                "CLEAR $clearedLines dòng! Combo x$newCombo"
            } else {
                "Đã đặt ${piece.label} -> (${step.row}, ${step.col}) • msc=$newMsc"
            },
        )
        return updated to clearMask
    }

    private fun recomputeSimulationPlan() {
        val cur = _state.value
        scope.launch(Dispatchers.Default) {
            val startNs = System.nanoTime()
            val plan = BotBrainV32.solveBestPlan(
                boardMask = cur.boardMask,
                pieces = cur.trayPieces.map { it.input },
                movesSinceClear = cur.movesSinceClear,
                comboStreak = cur.comboStreak,
            )
            val solveMs = (System.nanoTime() - startNs) / 1_000_000f
            if (_state.value.boardMask == cur.boardMask && _state.value.mode == BotMode.IN_APP_SIMULATION) {
                _state.value = _state.value.copy(
                    currentPlan = plan,
                    lastSolveMs = solveMs,
                    lastNeuralScore = plan?.score ?: 0.0,
                )
            }
        }
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    fun shutdown() {
        stop("Đã dừng", BotRunState.STOPPED)
    }
}
