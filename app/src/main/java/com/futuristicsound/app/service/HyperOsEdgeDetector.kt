package com.futuristicsound.app.service

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager

class HyperOsEdgeDetector(
    private val context: Context,
    private val onEdgeActivity: (isLeft: Boolean) -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var leftView: View? = null
    private var rightView: View? = null
    private var attached = false

    fun start() {
        if (attached) return
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        fun createStrip(gravityEdge: Int, isLeft: Boolean): View {
            val view = View(context).apply {
                setOnTouchListener { _, _ ->
                    onEdgeActivity(isLeft)
                    false
                }
            }
            val params = WindowManager.LayoutParams(
                18,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = gravityEdge
            }
            windowManager.addView(view, params)
            return view
        }

        try {
            leftView = createStrip(Gravity.START, true)
            rightView = createStrip(Gravity.END, false)
            attached = true
        } catch (_: Exception) {
        }
    }

    fun stop() {
        if (!attached) return
        try {
            leftView?.let { windowManager.removeView(it) }
            rightView?.let { windowManager.removeView(it) }
        } catch (_: Exception) {}
        leftView = null
        rightView = null
        attached = false
    }
}
