package com.futuristicsound.app.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.futuristicsound.app.FuturisticApp
import com.futuristicsound.app.model.CapturedSystemEvent
import com.futuristicsound.app.model.CustomEventRule
import com.futuristicsound.app.model.SoundEventType
import java.util.UUID

/**
 * Unified Live Event Catcher Floating HUD.
 * - When called from AccessibilityService: uses TYPE_ACCESSIBILITY_OVERLAY (NO Developer Mode & NO extra permission!)
 * - Automatic fallback: if Accessibility overlay fails, uses TYPE_APPLICATION_OVERLAY when Display Over Other Apps is granted.
 */
object EventCatcherOverlay {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var detailText: TextView? = null
    private var statusBadge: TextView? = null
    private var lastEvent: CapturedSystemEvent? = null
    @Volatile
    var isShowing: Boolean = false
        private set

    fun show(context: Context, preferAccessibilityLayer: Boolean) {
        mainHandler.post {
            if (isShowing) return@post
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            val container = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(28, 20, 28, 20)
                background = GradientDrawable().apply {
                    setColor(Color.argb(240, 7, 13, 28))
                    cornerRadius = 30f
                    setStroke(3, Color.parseColor("#00E5FF"))
                }
            }

            val topRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val header = TextView(context).apply {
                text = "⚡ LIVE EVENT CATCHER"
                setTextColor(Color.parseColor("#00E5FF"))
                textSize = 12f
                paint.isFakeBoldText = true
            }

            val badge = TextView(context).apply {
                text = "  • DRAG ME"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 10f
            }
            topRow.addView(header)
            topRow.addView(badge)

            val info = TextView(context).apply {
                text = "Swipe Back, pull Control Center, or tap anything on HyperOS..."
                setTextColor(Color.WHITE)
                textSize = 11f
                setPadding(0, 10, 0, 14)
            }

            val btnRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            fun makeBtn(label: String, bgHex: String, textColor: Int, onClick: () -> Unit): TextView {
                return TextView(context).apply {
                    text = label
                    setTextColor(textColor)
                    textSize = 10f
                    paint.isFakeBoldText = true
                    setPadding(16, 10, 16, 10)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(bgHex))
                        cornerRadius = 18f
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, 0, 10, 0) }
                    setOnClickListener { onClick() }
                }
            }

            btnRow.addView(makeBtn("+ Back", "#00E5FF", Color.BLACK) {
                bindLastEventTo(context, SoundEventType.SWIPE_BACK)
            })
            btnRow.addView(makeBtn("+ Control", "#A855F7", Color.WHITE) {
                bindLastEventTo(context, SoundEventType.CONTROL_CENTER)
            })
            btnRow.addView(makeBtn("+ Notif", "#38BDF8", Color.BLACK) {
                bindLastEventTo(context, SoundEventType.NOTIF_PANEL)
            })
            btnRow.addView(makeBtn("+ Recents", "#10B981", Color.BLACK) {
                bindLastEventTo(context, SoundEventType.SWIPE_RECENTS)
            })
            btnRow.addView(makeBtn("✕", "#F43F5E", Color.WHITE) {
                FuturisticApp.instance.repository.setDebugCatcherEnabled(false)
                hide()
            })

            container.addView(topRow)
            container.addView(info)
            container.addView(btnRow)

            val overlayType = when {
                preferAccessibilityLayer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Settings.canDrawOverlays(context) -> {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                }
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                    } else {
                        @Suppress("DEPRECATION")
                        WindowManager.LayoutParams.TYPE_PHONE
                    }
                }
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 24
                y = 160
            }

            var initialX = 0
            var initialY = 0
            var touchX = 0f
            var touchY = 0f
            topRow.setOnTouchListener { _: View, event: MotionEvent ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX + (event.rawX - touchX).toInt()
                        params.y = initialY + (event.rawY - touchY).toInt()
                        try {
                            wm.updateViewLayout(container, params)
                        } catch (_: Exception) {}
                        true
                    }
                    else -> false
                }
            }

            try {
                wm.addView(container, params)
                windowManager = wm
                rootView = container
                detailText = info
                statusBadge = badge
                isShowing = true
            } catch (_: Exception) {
                // If Accessibility layer failed, try TYPE_APPLICATION_OVERLAY if allowed
                if (preferAccessibilityLayer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Settings.canDrawOverlays(context)) {
                    params.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    try {
                        wm.addView(container, params)
                        windowManager = wm
                        rootView = container
                        detailText = info
                        statusBadge = badge
                        isShowing = true
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun updateEvent(context: Context, event: CapturedSystemEvent) {
        if (!isShowing) return
        if (event.packageName == context.packageName) return
        lastEvent = event
        mainHandler.post {
            val shortCls = event.className.substringAfterLast('.')
            val statusStr = event.matchedAction?.let { "✓ $it" } ?: "⚡ UNMATCHED"
            statusBadge?.text = "  • $statusStr"
            statusBadge?.setTextColor(
                if (event.matchedAction != null) Color.parseColor("#10B981") else Color.parseColor("#F59E0B")
            )
            detailText?.text = buildString {
                append("${event.eventTypeName}\n")
                append("Pkg: ${event.packageName}\n")
                append("Cls: $shortCls")
                if (event.windowTitle.isNotBlank()) append("\nWin: ${event.windowTitle}")
                if (event.contentDesc.isNotBlank()) append("\nDesc: ${event.contentDesc.take(40)}")
            }
        }
    }

    private fun bindLastEventTo(context: Context, target: SoundEventType) {
        val ev = lastEvent
        if (ev == null) {
            Toast.makeText(context, "Pehle koi gesture ya swipe karein!", Toast.LENGTH_SHORT).show()
            return
        }
        val shortCls = ev.className.substringAfterLast('.')
        val rule = CustomEventRule(
            id = UUID.randomUUID().toString(),
            label = "Caught → ${target.title} ($shortCls)",
            packageName = ev.packageName,
            classNameContains = shortCls,
            windowTitleContains = ev.windowTitle.take(24),
            eventTypeMask = ev.eventType,
            textOrDescContains = ev.contentDesc.take(24),
            targetEventId = target.id,
            presetId = target.defaultPreset.id,
            volume = 0.92f,
            enabled = true
        )
        FuturisticApp.instance.repository.addCustomRule(rule)
        FuturisticApp.instance.soundEngine.playEvent(target, forcePreview = true)
        Toast.makeText(context, "Bound to ${target.title}!", Toast.LENGTH_SHORT).show()
    }

    fun hide() {
        mainHandler.post {
            if (!isShowing) return@post
            try {
                rootView?.let { windowManager?.removeView(it) }
            } catch (_: Exception) {}
            rootView = null
            detailText = null
            statusBadge = null
            isShowing = false
        }
    }
}
