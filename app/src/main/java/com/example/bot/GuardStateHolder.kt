package com.example.bot

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BotRunState {
    STOPPED,
    RUNNING,
    PAUSED,
}

data class GuardSnapshot(
    val foregroundPackage: String = "",
    val lastDetectedGamePackage: String = "",
    val customTargetPackage: String = "",
    val selfPackage: String = "",
    val isGameInForeground: Boolean = false,
    val isScreenOn: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val overlayPermissionGranted: Boolean = false,
    val overlayServiceRunning: Boolean = false,
    val botRunState: BotRunState = BotRunState.STOPPED,
    val lastPauseReason: String? = null,
)

/**
 * Unified process-local StateFlow bridge between AccessibilityService, FloatingOverlayService,
 * ScreenCaptureService, and MainViewModel / BotController.
 */
object GuardStateHolder {
    private val _snapshot = MutableStateFlow(GuardSnapshot())
    val snapshot: StateFlow<GuardSnapshot> = _snapshot.asStateFlow()

    private val _overlayToggleEvent = MutableStateFlow(0L)
    val overlayToggleEvent: StateFlow<Long> = _overlayToggleEvent.asStateFlow()

    private val _autoPauseEvent = MutableStateFlow(0L to "")
    val autoPauseEvent: StateFlow<Pair<Long, String>> = _autoPauseEvent.asStateFlow()

    fun configure(selfPackage: String, customTargetPackage: String) {
        val cur = _snapshot.value
        val allowed = BotPreferences.isAllowedTargetPackage(
            foregroundPackage = cur.foregroundPackage,
            customPackage = customTargetPackage,
            selfPackage = selfPackage,
        )
        _snapshot.value = cur.copy(
            selfPackage = selfPackage,
            customTargetPackage = customTargetPackage.trim(),
            isGameInForeground = allowed,
        )
    }

    fun updateCustomTargetPackage(customPackage: String) {
        val cur = _snapshot.value
        val trimmed = customPackage.trim()
        val allowed = BotPreferences.isAllowedTargetPackage(
            foregroundPackage = cur.foregroundPackage,
            customPackage = trimmed,
            selfPackage = cur.selfPackage,
        )
        _snapshot.value = cur.copy(
            customTargetPackage = trimmed,
            isGameInForeground = allowed,
        )
    }

    fun updateForegroundPackage(pkg: String?) {
        val clean = pkg?.trim().orEmpty()
        if (clean.isEmpty()) return
        val cur = _snapshot.value
        val allowed = BotPreferences.isAllowedTargetPackage(
            foregroundPackage = clean,
            customPackage = cur.customTargetPackage,
            selfPackage = cur.selfPackage,
        )
        val suggested = if (allowed) {
            clean
        } else if (
            cur.lastDetectedGamePackage.isEmpty() &&
            BotPreferences.isCandidateGamePackage(clean, cur.selfPackage)
        ) {
            clean
        } else {
            cur.lastDetectedGamePackage
        }

        _snapshot.value = cur.copy(
            foregroundPackage = clean,
            isGameInForeground = allowed,
            lastDetectedGamePackage = suggested,
        )

        // Immediately trigger auto-pause if bot is running and user left Block Blast
        if (!allowed && cur.botRunState == BotRunState.RUNNING) {
            requestAutoPause("Đã rời game ($clean) • Tự động tạm dừng")
        }
    }

    fun updateScreenOn(isOn: Boolean) {
        val cur = _snapshot.value
        _snapshot.value = cur.copy(isScreenOn = isOn)
        if (!isOn && cur.botRunState == BotRunState.RUNNING) {
            requestAutoPause("Màn hình đã tắt • Tự động tạm dừng")
        }
    }

    fun updateAccessibilityEnabled(enabled: Boolean) {
        val cur = _snapshot.value
        _snapshot.value = cur.copy(accessibilityEnabled = enabled)
        if (!enabled && cur.botRunState == BotRunState.RUNNING) {
            requestAutoPause("Quyền Trợ năng đã tắt • Tự động tạm dừng")
        }
    }

    fun updateOverlayPermission(granted: Boolean) {
        _snapshot.value = _snapshot.value.copy(overlayPermissionGranted = granted)
    }

    fun updateOverlayServiceRunning(running: Boolean) {
        _snapshot.value = _snapshot.value.copy(overlayServiceRunning = running)
    }

    fun updateBotRunState(state: BotRunState, pauseReason: String? = null) {
        _snapshot.value = _snapshot.value.copy(
            botRunState = state,
            lastPauseReason = if (state == BotRunState.PAUSED) pauseReason else null,
        )
    }

    fun requestToggleFromOverlay() {
        _overlayToggleEvent.value = System.nanoTime()
    }

    fun requestAutoPause(reason: String) {
        _snapshot.value = _snapshot.value.copy(
            botRunState = BotRunState.PAUSED,
            lastPauseReason = reason,
        )
        _autoPauseEvent.value = System.nanoTime() to reason
    }
}
