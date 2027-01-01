package com.example.overlay

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.bot.BotRunState
import com.example.bot.GuardStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Real SYSTEM_ALERT_WINDOW draggable floating overlay pill.
 * Default position: TOP-RIGHT corner (never covers tray slot #3 at bottom).
 * Single tap toggles BOT: TẮT <-> BOT: CHẠY; Foreground Guard turns it amber "BOT: TẠM DỪNG".
 */
class FloatingOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var pillContainer: LinearLayout? = null
    private var pillDot: TextView? = null
    private var pillLabel: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            GuardStateHolder.updateOverlayPermission(false)
            GuardStateHolder.updateOverlayServiceRunning(false)
            stopSelf()
            return
        }
        setupOverlayPill()
        GuardStateHolder.updateOverlayPermission(true)
        GuardStateHolder.updateOverlayServiceRunning(true)

        serviceScope.launch {
            GuardStateHolder.snapshot.collect { snap ->
                renderPillState(snap.botRunState)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            GuardStateHolder.updateOverlayPermission(false)
            GuardStateHolder.updateOverlayServiceRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        removeOverlayView()
        GuardStateHolder.updateOverlayServiceRunning(false)
        super.onDestroy()
    }

    private fun setupOverlayPill() {
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm

        val padH = dp(14f)
        val padV = dp(9f)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            elevation = dp(10f).toFloat()
        }

        val dot = TextView(this).apply {
            text = "●"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, dp(6f), 0)
        }

        val label = TextView(this).apply {
            text = "BOT: TẮT"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            isAllCaps = false
        }

        container.addView(dot)
        container.addView(label)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // Default position: TOP-RIGHT corner so it never overlaps tray slot #3 at bottom
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(14f)
            y = dp(76f)
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var startRawX = 0f
        var startRawY = 0f
        var startParamX = 0
        var startParamY = 0
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startParamX = params.x
                    startParamY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startRawX
                    val dy = event.rawY - startRawY
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        moved = true
                    }
                    if (moved) {
                        // Because gravity is END, moving finger right reduces x offset from right edge
                        params.x = (startParamX - dx.toInt()).coerceAtLeast(0)
                        params.y = (startParamY + dy.toInt()).coerceAtLeast(dp(20f))
                        try {
                            wm.updateViewLayout(container, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        GuardStateHolder.requestToggleFromOverlay()
                    }
                    true
                }
                else -> false
            }
        }

        pillContainer = container
        pillDot = dot
        pillLabel = label
        layoutParams = params

        renderPillState(GuardStateHolder.snapshot.value.botRunState)

        try {
            wm.addView(container, params)
        } catch (_: Exception) {
            GuardStateHolder.updateOverlayServiceRunning(false)
            stopSelf()
        }
    }

    private fun renderPillState(runState: BotRunState) {
        val container = pillContainer ?: return
        val dot = pillDot ?: return
        val label = pillLabel ?: return

        val (bgColor, fgColor, borderColor, dotColor, text) = when (runState) {
            BotRunState.RUNNING -> PillStyle(
                Color.parseColor("#10B981"),
                Color.parseColor("#0B1018"),
                Color.parseColor("#34D399"),
                Color.parseColor("#064E3B"),
                "BOT: CHẠY",
            )
            BotRunState.PAUSED -> PillStyle(
                Color.parseColor("#F59E0B"),
                Color.parseColor("#0B1018"),
                Color.parseColor("#FBBF24"),
                Color.parseColor("#78350F"),
                "BOT: TẠM DỪNG",
            )
            BotRunState.STOPPED -> PillStyle(
                Color.parseColor("#1E293B"),
                Color.parseColor("#F1F5F9"),
                Color.parseColor("#475569"),
                Color.parseColor("#94A3B8"),
                "BOT: TẮT",
            )
        }

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999f).toFloat()
            setColor(bgColor)
            setStroke(dp(1.5f), borderColor)
        }
        container.background = bg
        dot.setTextColor(dotColor)
        label.setTextColor(fgColor)
        label.text = text
    }

    private fun removeOverlayView() {
        val wm = windowManager
        val view = pillContainer
        if (wm != null && view != null) {
            try {
                wm.removeView(view)
            } catch (_: Exception) {
            }
        }
        pillContainer = null
        pillDot = null
        pillLabel = null
        layoutParams = null
    }

    private fun dp(value: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics,
        ).toInt()
    }

    private data class PillStyle(
        val bg: Int,
        val fg: Int,
        val border: Int,
        val dot: Int,
        val label: String,
    )

    companion object {
        const val ACTION_START = "com.example.overlay.ACTION_START"
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP"

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            context.startService(Intent(context, FloatingOverlayService::class.java).apply {
                action = ACTION_START
            })
        }

        fun stop(context: Context) {
            context.startService(Intent(context, FloatingOverlayService::class.java).apply {
                action = ACTION_STOP
            })
        }
    }
}
