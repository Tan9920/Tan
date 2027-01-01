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
                    onOpenAccessibilitySettings = {
                        runCatching {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    },
                    onOverlayPermissionClick = {
                        runCatching {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName"),
                            )
                            startActivity(intent)
                        }.onFailure {
                            runCatching {
                                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                            }
                        }
                    },
                    onToggleSystemOverlay = viewModel::toggleSystemOverlayService,
                    onRequestMediaProjection = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val hasNotif = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!hasNotif) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                return@BotScreen
                            }
                        }
                        val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
                        if (projectionManager != null) {
                            mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
                        }
                    },
                    onStopMediaProjection = viewModel::stopScreenCapture,
                    onSaveTargetPackage = viewModel::saveTargetPackage,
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
        viewModel.refreshPermissionsAndMetrics()
    }
}
