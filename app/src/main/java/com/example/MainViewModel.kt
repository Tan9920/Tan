package com.example

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.blockblast.bot.BotBrainV32
import com.example.accessibility.BlockBlastAccessibilityService
import com.example.bot.BotController
import com.example.bot.BotMode
import com.example.bot.BotPreferences
import com.example.bot.BotUiState
import com.example.bot.BrainUpdateResult
import com.example.bot.BrainUpdater
import com.example.bot.GuardStateHolder
import com.example.capture.CaptureStateHolder
import com.example.capture.ScreenCaptureService
import com.example.overlay.FloatingOverlayService
import com.example.vision.VisionEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val metrics = VisionEngine.readScreenMetrics(application)
    private val controller = BotController(
        scope = viewModelScope,
        initialScreenWidth = metrics.widthPx,
        initialScreenHeight = metrics.heightPx,
    )

    val uiState: StateFlow<BotUiState> = controller.state

    init {
        val savedTarget = BotPreferences.loadTargetPackage(application)
        GuardStateHolder.configure(application.packageName, savedTarget)

        // Automatically restore last saved valid brain JSON on every launch
        restoreSavedBrainOnStartup(application)
        refreshPermissionsAndMetrics()

        // Observe live MediaProjection service state cleanly
        viewModelScope.launch {
            CaptureStateHolder.status.collect { status ->
                controller.onCaptureStatusChanged(
                    active = status.isActive,
                    frameCount = status.frameCount,
                    error = status.lastError,
                    frame = status.latestFrame,
                )
                evaluatePermissionWizardVisibility()
            }
        }

        // Observe Foreground Guard & permission state
        viewModelScope.launch {
            GuardStateHolder.snapshot.collect { snap ->
                controller.syncGuardSnapshot(snap)
                evaluatePermissionWizardVisibility()
            }
        }

        // Handle auto-pause requests from AccessibilityService / Screen OFF / MediaProjection stop
        viewModelScope.launch {
            GuardStateHolder.autoPauseEvent.drop(1).collect { (_, reason) ->
                if (reason.isNotBlank()) {
                    controller.pause(reason)
                    syncNotificationIfCapturing()
                }
            }
        }

        // Handle toggle requests from real FloatingOverlayService pill
        viewModelScope.launch {
            GuardStateHolder.overlayToggleEvent.drop(1).collect {
                toggleBotRunning()
            }
        }

        // Handle toggle requests from persistent notification action
        viewModelScope.launch {
            CaptureStateHolder.botToggleRequests.drop(1).collect {
                toggleBotRunning()
            }
        }
    }

    private fun restoreSavedBrainOnStartup(app: Application) {
        val savedJson = BotPreferences.loadSavedBrainJson(app) ?: run {
            controller.applyBrainState(
                version = BotBrainV32.brainVersion,
                alpha = BotBrainV32.nnAlpha,
                isCustom = false,
                message = null,
                isError = false,
            )
            return
        }
        when (val res = BrainUpdater.applyJson(savedJson)) {
            is BrainUpdateResult.Success -> {
                controller.applyBrainState(
                    version = res.version,
                    alpha = BotBrainV32.nnAlpha,
                    isCustom = true,
                    message = "Đã tự nạp bản lưu: ${res.version} (${res.updatedFields.size} mục).",
                    isError = false,
                    dragMs = res.dragMs,
                    delayNormalMs = res.delayNormalMs,
                    delayClearMs = res.delayClearMs,
                )
            }
            is BrainUpdateResult.Failure -> {
                BrainUpdater.resetToDefault()
                BotPreferences.clearSavedBrainJson(app)
                controller.applyBrainState(
                    version = BotBrainV32.brainVersion,
                    alpha = BotBrainV32.nnAlpha,
                    isCustom = false,
                    message = "Bản lưu lỗi, đã quay về mặc định v32.0.",
                    isError = true,
                )
            }
        }
    }

    fun applyBrainJsonText(rawJson: String, closeDialogOnSuccess: Boolean = true) {
        val app = getApplication<Application>()
        when (val res = BrainUpdater.applyJson(rawJson)) {
            is BrainUpdateResult.Success -> {
                BotPreferences.saveBrainJson(app, rawJson.trim())
                val skipNote = if (res.skippedFields.isNotEmpty()) {
                    " (bỏ qua: ${res.skippedFields.joinToString(", ")})"
                } else ""
                controller.applyBrainState(
                    version = res.version,
                    alpha = BotBrainV32.nnAlpha,
                    isCustom = true,
                    message = "Cập nhật thành công: ${res.version} (${res.updatedFields.size} mục)$skipNote.",
                    isError = false,
                    dragMs = res.dragMs,
                    delayNormalMs = res.delayNormalMs,
                    delayClearMs = res.delayClearMs,
                )
                if (closeDialogOnSuccess) {
                    controller.setBrainJsonDialogVisible(false)
                }
            }
            is BrainUpdateResult.Failure -> {
                controller.applyBrainState(
                    version = BotBrainV32.brainVersion,
                    alpha = BotBrainV32.nnAlpha,
                    isCustom = controller.state.value.brainIsCustom,
                    message = res.errorMessage,
                    isError = true,
                )
            }
        }
    }

    fun importBrainJsonFromUri(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val readText = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                        reader.readText()
                    }
                }.getOrNull()
            }
            if (readText.isNullOrBlank()) {
                controller.applyBrainState(
                    version = BotBrainV32.brainVersion,
                    alpha = BotBrainV32.nnAlpha,
                    isCustom = controller.state.value.brainIsCustom,
                    message = "Không thể đọc nội dung file .json đã chọn.",
                    isError = true,
                )
            } else {
                applyBrainJsonText(readText, closeDialogOnSuccess = false)
            }
        }
    }

    fun resetBrainToDefault() {
        val app = getApplication<Application>()
        BotPreferences.clearSavedBrainJson(app)
        BrainUpdater.resetToDefault()
        controller.applyBrainState(
            version = BotBrainV32.brainVersion,
            alpha = BotBrainV32.nnAlpha,
            isCustom = false,
            message = "Đã khôi phục mặc định v32.0 CHAMPION.",
            isError = false,
            dragMs = BotBrainV32.dragMs,
            delayNormalMs = BotBrainV32.delayNormalMs,
            delayClearMs = BotBrainV32.delayClearMs,
        )
    }

    fun setBrainJsonDialogVisible(visible: Boolean) = controller.setBrainJsonDialogVisible(visible)

    fun dismissPermissionWizard() {
        controller.setPermissionWizardVisible(visible = false, userDismissed = true)
    }

    fun reopenPermissionWizard() {
        controller.setPermissionWizardVisible(visible = true, userDismissed = false)
    }

    private fun evaluatePermissionWizardVisibility() {
        val cur = controller.state.value
        val allGranted = cur.captureActive && cur.overlayPermissionGranted && cur.accessibilityEnabled
        if (allGranted) {
            if (cur.showPermissionWizard) {
                controller.setPermissionWizardVisible(false)
            }
        } else if (!cur.permissionWizardDismissed && !cur.showPermissionWizard) {
            controller.setPermissionWizardVisible(true)
        }
    }

    fun refreshPermissionsAndMetrics() {
        val app = getApplication<Application>()
        val m = VisionEngine.readScreenMetrics(app)
        controller.setScreenMetrics(m.widthPx, m.heightPx)

        val accEnabled = BlockBlastAccessibilityService.isEnabledInSettings(app)
        val overlayGranted = Settings.canDrawOverlays(app)
        GuardStateHolder.updateAccessibilityEnabled(accEnabled)
        GuardStateHolder.updateOverlayPermission(overlayGranted)

        if (overlayGranted && !GuardStateHolder.snapshot.value.overlayServiceRunning) {
            FloatingOverlayService.start(app)
        } else if (!overlayGranted && GuardStateHolder.snapshot.value.overlayServiceRunning) {
            FloatingOverlayService.stop(app)
        }
        evaluatePermissionWizardVisibility()
    }

    fun setNotificationPermissionGranted(granted: Boolean) {
        controller.setNotificationPermissionGranted(granted)
    }

    fun saveTargetPackage(pkg: String) {
        val app = getApplication<Application>()
        val cleaned = pkg.trim()
        BotPreferences.saveTargetPackage(app, cleaned)
        GuardStateHolder.updateCustomTargetPackage(cleaned)
    }

    fun toggleSystemOverlayService() {
        val app = getApplication<Application>()
        if (!Settings.canDrawOverlays(app)) return
        if (GuardStateHolder.snapshot.value.overlayServiceRunning) {
            FloatingOverlayService.stop(app)
        } else {
            FloatingOverlayService.start(app)
        }
    }

    fun onMediaProjectionResult(resultCode: Int, data: Intent?) {
        if (data == null) return
        val app = getApplication<Application>()
        val startIntent = ScreenCaptureService.startIntent(app, resultCode, data)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(app, startIntent)
        } else {
            app.startService(startIntent)
        }
        controller.switchMode(BotMode.SCREEN_VISION)
    }

    fun stopScreenCapture() {
        val app = getApplication<Application>()
        app.startService(ScreenCaptureService.stopIntent(app))
        controller.pause("Đã dừng quét màn hình RAM")
        syncNotificationIfCapturing()
    }

    fun toggleBotRunning() {
        controller.toggleRunning()
        syncNotificationIfCapturing()
    }

    fun switchMode(mode: BotMode) {
        controller.switchMode(mode)
        syncNotificationIfCapturing()
    }

    fun toggleInAppPill() = controller.toggleInAppPill()

    fun updateSwipeDuration(ms: Int) = controller.setTiming(swipeMs = ms)
    fun updateNormalDelay(ms: Int) = controller.setTiming(normalMs = ms)
    fun updateClearDelay(ms: Int) = controller.setTiming(clearMs = ms)

    fun toggleCell(row: Int, col: Int) = controller.toggleCell(row, col)
    fun resetBoard(empty: Boolean = false) = controller.resetBoard(empty)
    fun redrawTray() = controller.redrawTray()

    private fun syncNotificationIfCapturing() {
        if (CaptureStateHolder.status.value.isActive) {
            val app = getApplication<Application>()
            app.startService(
                ScreenCaptureService.updateNotificationIntent(
                    app,
                    controller.state.value.runState,
                )
            )
        }
    }

    override fun onCleared() {
        controller.shutdown()
        super.onCleared()
    }
}
