package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.BotScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current

            val mediaProjectionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                    viewModel.onMediaProjectionResult(result.resultCode, result.data)
                }
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                viewModel.setNotificationPermissionGranted(granted)
                val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
                if (projectionManager != null) {
                    mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
                }
            }

            // Zero-permission SAF OpenDocument picker for JSON brain updates
            val jsonFilePickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri: Uri? ->
                if (uri != null) {
                    viewModel.importBrainJsonFromUri(uri)
                }
            }

            val launchMediaProjection = {
                val shouldAskNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                if (shouldAskNotif) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
                    if (projectionManager != null) {
                        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
                    }
                }
            }

            val openOverlaySettings = {
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName"),
                        )
                    )
                }.onFailure {
                    runCatching {
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                    }
                }
                Unit
            }

            val openAccessibilitySettings = {
                runCatching {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                Unit
            }

            LaunchedEffect(Unit) {
                viewModel.refreshPermissionsAndMetrics()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                    viewModel.setNotificationPermissionGranted(granted)
                }
            }

            MyApplicationTheme {
                BotScreen(
                    state = state,
                    onToggleBot = viewModel::toggleBotRunning,
                    onSwitchMode = viewModel::switchMode,
                    onOpenAccessibilitySettings = openAccessibilitySettings,
                    onOverlayPermissionClick = openOverlaySettings,
                    onToggleSystemOverlay = viewModel::toggleSystemOverlayService,
                    onRequestMediaProjection = launchMediaProjection,
                    onStopMediaProjection = viewModel::stopScreenCapture,
                    onSaveTargetPackage = viewModel::saveTargetPackage,
                    onOpenBrainJsonDialog = { viewModel.setBrainJsonDialogVisible(true) },
                    onDismissBrainJsonDialog = { viewModel.setBrainJsonDialogVisible(false) },
                    onApplyBrainJson = { raw -> viewModel.applyBrainJsonText(raw) },
                    onPickBrainJsonFile = {
                        jsonFilePickerLauncher.launch(arrayOf("application/json", "text/*"))
                    },
                    onResetBrainDefault = viewModel::resetBrainToDefault,
                    onWizardGrantNext = {
                        when {
                            !state.captureActive -> launchMediaProjection()
                            !state.overlayPermissionGranted -> openOverlaySettings()
                            !state.accessibilityEnabled -> openAccessibilitySettings()
                            else -> viewModel.dismissPermissionWizard()
                        }
                    },
                    onWizardLater = viewModel::dismissPermissionWizard,
                    onSwipeDurationChange = viewModel::updateSwipeDuration,
                    onNormalDelayChange = viewModel::updateNormalDelay,
                    onClearDelayChange = viewModel::updateClearDelay,
                    onToggleCell = viewModel::toggleCell,
                    onResetBoard = viewModel::resetBoard,
                    onRedrawTray = viewModel::redrawTray,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Automatically re-check permissions and advance the sequential wizard if needed
        viewModel.refreshPermissionsAndMetrics()
    }
}
