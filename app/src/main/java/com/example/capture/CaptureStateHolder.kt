package com.example.capture

import com.example.vision.VisionFrameResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CaptureStatus(
    val isActive: Boolean = false,
    val isBotRunning: Boolean = false,
    val frameCount: Long = 0L,
    val latestFrame: VisionFrameResult? = null,
    val lastError: String? = null,
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val lastFrameTimestampMs: Long = 0L,
)

/**
 * Process-local StateFlow bridge between ScreenCaptureService and MainViewModel / BotController.
 * Avoids static Activity references or BroadcastReceiver leaks.
 */
object CaptureStateHolder {
    private val _status = MutableStateFlow(CaptureStatus())
    val status: StateFlow<CaptureStatus> = _status.asStateFlow()

    private val _botToggleRequests = MutableStateFlow(0L)
    val botToggleRequests: StateFlow<Long> = _botToggleRequests.asStateFlow()

    fun updateActive(active: Boolean, width: Int = 0, height: Int = 0, error: String? = null) {
        _status.value = _status.value.copy(
            isActive = active,
            screenWidth = if (width > 0) width else _status.value.screenWidth,
            screenHeight = if (height > 0) height else _status.value.screenHeight,
            lastError = error,
            latestFrame = if (active) _status.value.latestFrame else null,
        )
    }

    fun updateBotRunning(running: Boolean) {
        _status.value = _status.value.copy(isBotRunning = running)
    }

    fun publishFrame(result: VisionFrameResult) {
        val current = _status.value
        _status.value = current.copy(
            isActive = true,
            frameCount = current.frameCount + 1L,
            latestFrame = result,
            lastError = null,
            screenWidth = result.screenWidth,
            screenHeight = result.screenHeight,
            lastFrameTimestampMs = System.currentTimeMillis(),
        )
    }

    fun requestBotToggleFromNotification() {
        _botToggleRequests.value = System.nanoTime()
    }
}
