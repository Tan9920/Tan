package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import com.example.bot.BotPreferences
import com.example.bot.GuardStateHolder

/**
 * AccessibilityService providing:
 * 1. Foreground Guard via TYPE_WINDOW_STATE_CHANGED + ACTION_SCREEN_OFF receiver.
 *    ONLY allows gestures when the foreground app is Block Blast (matches "block"/"blast"
 *    or the user's saved package name) and screen is ON.
 * 2. Smooth drag-and-drop gestures via dispatchGesture(GestureDescription).
 */
class BlockBlastAccessibilityService : AccessibilityService() {

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> GuardStateHolder.updateScreenOn(false)
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> GuardStateHolder.updateScreenOn(true)
            }
        }
    }

    private var receiverRegistered = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this

        val savedTarget = BotPreferences.loadTargetPackage(this)
        GuardStateHolder.configure(packageName, savedTarget)
        GuardStateHolder.updateAccessibilityEnabled(true)

        val pm = getSystemService(PowerManager::class.java)
        GuardStateHolder.updateScreenOn(pm?.isInteractive != false)

        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank()) {
                GuardStateHolder.updateForegroundPackage(pkg)
            }
        }
    }

    override fun onInterrupt() {
        GuardStateHolder.requestAutoPause("Dịch vụ Trợ năng bị gián đoạn • Tự động tạm dừng")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }
        GuardStateHolder.updateAccessibilityEnabled(false)
        if (instance === this) {
            instance = null
        }
    }

    /**
     * Dispatches a single drag gesture from tray piece (startX, startY) to target board cell center.
     * Double-checks Foreground Guard immediately before firing to prevent off-game touches.
     */
    fun dispatchDrag(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
        onComplete: (Boolean) -> Unit,
    ): Boolean {
        val snap = GuardStateHolder.snapshot.value
        if (!snap.isScreenOn || !snap.isGameInForeground) {
            GuardStateHolder.requestAutoPause(
                if (!snap.isScreenOn) "Màn hình đã tắt • Tự động tạm dừng"
                else "Không còn ở trong Block Blast • Tự động tạm dừng"
            )
            onComplete(false)
            return false
        }

        val safeDuration = durationMs.coerceIn(50L, 600L)
        val path = Path().apply {
            moveTo(startX, startY)
            // Small midpoint lift mimics natural finger drag on Block Blast
            val midX = (startX + endX) * 0.5f
            val midY = (startY + endY) * 0.5f
            quadTo(midX, midY, endX, endY)
        }
        val builder = GestureDescription.Builder()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val dragStroke = GestureDescription.StrokeDescription(path, 0L, safeDuration, true)
            val holdPath = Path().apply {
                moveTo(endX, endY)
                lineTo(endX, endY)
            }
            val holdStroke = dragStroke.continueStroke(holdPath, 0L, 50L, false)
            builder.addStroke(dragStroke)
            // Schedule final hold separately after drag completes for API 26+ reliability
            return try {
                dispatchGesture(
                    builder.build(),
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            val holdGesture = GestureDescription.Builder().addStroke(holdStroke).build()
                            val okHold = dispatchGesture(
                                holdGesture,
                                object : GestureResultCallback() {
                                    override fun onCompleted(gd: GestureDescription?) = onComplete(true)
                                    override fun onCancelled(gd: GestureDescription?) = onComplete(false)
                                },
                                null,
                            )
                            if (!okHold) onComplete(false)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            onComplete(false)
                        }
                    },
                    null,
                )
            } catch (_: Exception) {
                onComplete(false)
                false
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        val gesture = builder.addStroke(stroke).build()

        return try {
            dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        onComplete(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        onComplete(false)
                    }
                },
                null,
            )
        } catch (_: Exception) {
            onComplete(false)
            false
        }
    }

    companion object {
        @Volatile
        var instance: BlockBlastAccessibilityService? = null
            private set

        fun isEnabledInSettings(context: Context): Boolean {
            if (instance != null) return true
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val expected = ComponentName(context, BlockBlastAccessibilityService::class.java)
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val component = ComponentName.unflattenFromString(splitter.next())
                if (component != null && component == expected) {
                    return true
                }
            }
            return false
        }
    }
}
