package com.example.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.bot.BotRunState
import com.example.bot.GuardStateHolder
import com.example.vision.VisionEngine

/**
 * Android 14+ compliant ForegroundService (type = mediaProjection).
 * Reads RGBA_8888 frames directly from RAM via ImageReader without saving or compressing PNGs.
 * Every Image is strictly closed in a finally block right after analysis to prevent RAM exhaustion on Android 13+.
 */
class ScreenCaptureService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    @Volatile
    private var lastAnalyzeMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            GuardStateHolder.requestAutoPause("Quyền MediaProjection đã thu hồi • Tự động tạm dừng")
            stopCaptureInternal("Phiên chia sẻ màn hình đã dừng")
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                GuardStateHolder.requestAutoPause("Đã dừng MediaProjection • Tự động tạm dừng")
                stopCaptureInternal(null)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_BOT -> {
                CaptureStateHolder.requestBotToggleFromNotification()
                updateNotification(GuardStateHolder.snapshot.value.botRunState)
                return START_NOT_STICKY
            }
            ACTION_UPDATE_NOTIFICATION -> {
                val stateName = intent.getStringExtra(EXTRA_BOT_STATE)
                val runState = runCatching {
                    if (stateName != null) BotRunState.valueOf(stateName)
                    else if (intent.getBooleanExtra(EXTRA_BOT_RUNNING, false)) BotRunState.RUNNING else BotRunState.STOPPED
                }.getOrDefault(BotRunState.STOPPED)
                updateNotification(runState)
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val dataIntent = getParcelableIntentCompat(intent, EXTRA_RESULT_DATA)
                if (resultCode != Activity.RESULT_OK || dataIntent == null) {
                    CaptureStateHolder.updateActive(false, error = "Chưa có quyền MediaProjection")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat(buildNotification(GuardStateHolder.snapshot.value.botRunState))
                startProjection(resultCode, dataIntent)
                return START_NOT_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        stopCaptureInternal(null)
        super.onDestroy()
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        stopCaptureInternal(null)
        try {
            val metrics = VisionEngine.readScreenMetrics(this)
            val width = metrics.widthPx.coerceAtLeast(360)
            val height = metrics.heightPx.coerceAtLeast(640)
            val densityDpi = metrics.densityDpi

            val thread = HandlerThread("BlockSolverVisionThread").apply { start() }
            val handler = Handler(thread.looper)
            captureThread = thread
            captureHandler = handler

            val projectionManager = getSystemService(MediaProjectionManager::class.java)
            val projection = projectionManager?.getMediaProjection(resultCode, data)
            if (projection == null) {
                CaptureStateHolder.updateActive(false, error = "Không thể khởi tạo MediaProjection")
                stopSelf()
                return
            }
            mediaProjection = projection
            projection.registerCallback(projectionCallback, handler)

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader

            reader.setOnImageAvailableListener({ ir ->
                val image = try {
                    ir.acquireLatestImage()
                } catch (_: IllegalStateException) {
                    null
                } ?: return@setOnImageAvailableListener

                try {
                    val now = System.currentTimeMillis()
                    if (now - lastAnalyzeMs >= MIN_FRAME_INTERVAL_MS) {
                        lastAnalyzeMs = now
                        val result = VisionEngine.analyzeImage(image)
                        CaptureStateHolder.publishFrame(result)
                    }
                } catch (e: Exception) {
                    CaptureStateHolder.updateActive(
                        active = true,
                        width = width,
                        height = height,
                        error = "Lỗi đọc khung hình: ${e.message ?: "không xác định"}",
                    )
                } finally {
                    // Always close Image immediately to prevent RAM overflow on Android 13+
                    try {
                        image.close()
                    } catch (_: Exception) {
                    }
                }
            }, handler)

            virtualDisplay = projection.createVirtualDisplay(
                "BlockSolverV32Capture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler,
            )

            CaptureStateHolder.updateActive(true, width = width, height = height, error = null)
        } catch (e: SecurityException) {
            GuardStateHolder.requestAutoPause("Quyền quay màn hình bị từ chối hoặc thu hồi")
            CaptureStateHolder.updateActive(false, error = "Quyền quay màn hình bị từ chối hoặc thu hồi")
            stopSelf()
        } catch (e: Exception) {
            CaptureStateHolder.updateActive(false, error = "Lỗi MediaProjection: ${e.message ?: "không rõ"}")
            stopSelf()
        }
    }

    private fun stopCaptureInternal(error: String?) {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null

        captureThread?.quitSafely()
        captureThread = null
        captureHandler = null

        CaptureStateHolder.updateActive(false, error = error)
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(runState: BotRunState) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(runState))
    }

    private fun buildNotification(runState: BotRunState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ACTION_TOGGLE_BOT
        }
        val togglePi = PendingIntent.getService(
            this,
            101,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val statusLabel = when (runState) {
            BotRunState.RUNNING -> getString(R.string.action_toggle_bot_start)
            BotRunState.PAUSED -> getString(R.string.action_toggle_bot_pause)
            BotRunState.STOPPED -> getString(R.string.action_toggle_bot_stop)
        }
        val toggleLabel = if (runState == BotRunState.RUNNING) "Dừng Bot" else "Chạy Bot"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.capture_notification_title))
            .setContentText("$statusLabel • RGBA_8888 RAM (0 PNG)")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
            .addAction(0, toggleLabel, togglePi)
            .addAction(0, getString(R.string.action_stop_capture), stopPi)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.capture_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.capture_notification_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun getParcelableIntentCompat(intent: Intent, key: String): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(key, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(key)
        }
    }

    companion object {
        const val CHANNEL_ID = "blocksolver_media_projection"
        const val NOTIFICATION_ID = 3201

        const val ACTION_START = "com.example.capture.ACTION_START"
        const val ACTION_STOP = "com.example.capture.ACTION_STOP"
        const val ACTION_TOGGLE_BOT = "com.example.capture.ACTION_TOGGLE_BOT"
        const val ACTION_UPDATE_NOTIFICATION = "com.example.capture.ACTION_UPDATE_NOTIFICATION"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_BOT_RUNNING = "extra_bot_running"
        const val EXTRA_BOT_STATE = "extra_bot_state"

        private const val MIN_FRAME_INTERVAL_MS = 120L

        fun startIntent(context: Context, resultCode: Int, data: Intent): Intent {
            return Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
        }

        fun stopIntent(context: Context): Intent {
            return Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP
            }
        }

        fun updateNotificationIntent(context: Context, runState: BotRunState): Intent {
            return Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_UPDATE_NOTIFICATION
                putExtra(EXTRA_BOT_STATE, runState.name)
                putExtra(EXTRA_BOT_RUNNING, runState == BotRunState.RUNNING)
            }
        }
    }
}
