package com.futuristicsound.app.service

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.futuristicsound.app.FuturisticApp
import com.futuristicsound.app.model.SoundEventType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class FuturisticAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var edgeDetector: HyperOsEdgeDetector? = null

    private var lastPackage = ""
    private var lastClass = ""
    private var lastTopWindowTitles = emptySet<String>()
    private val previousWindowStack = ArrayDeque<String>()
    private var lastEdgeTouchMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isRunning.value = true

        val app = FuturisticApp.instance
        edgeDetector = HyperOsEdgeDetector(this) {
            lastEdgeTouchMs = SystemClock.uptimeMillis()
        }

        scope.launch {
            app.repository.debugCatcherEnabled.collect { enabled ->
                if (enabled) {
                    EventCatcherOverlay.show(this@FuturisticAccessibilityService, preferAccessibilityLayer = true)
                } else {
                    EventCatcherOverlay.hide()
                }
            }
        }

        scope.launch {
            app.repository.edgeGestureHelper.collect { enabled ->
                if (enabled) edgeDetector?.start() else edgeDetector?.stop()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val app = FuturisticApp.instance
        val repo = app.repository
        val engine = app.soundEngine

        val pkg = event.packageName?.toString().orEmpty()
        val cls = event.className?.toString().orEmpty()
        val txt = event.text?.joinToString(" ").orEmpty()
        val desc = event.contentDescription?.toString().orEmpty()
        val type = event.eventType

        // Extract active window title (HyperOS Control Center / Notification Shade / Back Gesture Arrow!)
        val activeWinTitle = extractRelevantWindowTitle(pkg)
        val combined = "$pkg $cls $activeWinTitle $txt $desc".lowercase()

        var matchedName: String? = null

        // 1. User-Bound Custom Event Catcher Rules ALWAYS take priority #1
        val matchedRule = repo.customRules.value.firstOrNull { rule ->
            rule.enabled &&
                (rule.packageName.isBlank() || pkg.equals(rule.packageName, ignoreCase = true)) &&
                (rule.classNameContains.isBlank() || cls.contains(rule.classNameContains, ignoreCase = true)) &&
                (rule.windowTitleContains.isBlank() || activeWinTitle.contains(rule.windowTitleContains, ignoreCase = true)) &&
                (rule.eventTypeMask == 0 || rule.eventTypeMask == type) &&
                (rule.textOrDescContains.isBlank() ||
                    txt.contains(rule.textOrDescContains, ignoreCase = true) ||
                    desc.contains(rule.textOrDescContains, ignoreCase = true))
        }

        if (matchedRule != null) {
            engine.playCustomRule(matchedRule)
            matchedName = matchedRule.label
        } else {
            // 2. Built-in HyperOS 3.0.3.0 / Android 15 Multi-Layer Detector
            val detected = detectBuiltInEvent(type, pkg, cls, activeWinTitle, txt, desc, combined)
            if (detected != null) {
                engine.playEvent(detected)
                matchedName = detected.title
            }
        }

        // 3. ALWAYS record events when Catcher is active OR for major events so the Catcher Log is NEVER empty!
        if (shouldRecordToLog(type, repo.debugCatcherEnabled.value)) {
            val typeName = eventTypeToShortName(type)
            val captured = repo.recordCapturedEvent(
                eventType = type,
                eventTypeName = typeName,
                packageName = pkg.ifBlank { "system" },
                className = cls.ifBlank { "Window" },
                windowTitle = activeWinTitle,
                text = txt,
                contentDesc = desc,
                matchedAction = matchedName
            )
            if (repo.debugCatcherEnabled.value) {
                EventCatcherOverlay.updateEvent(this, captured)
            }
        }
    }

    private fun extractRelevantWindowTitle(pkg: String): String {
        return try {
            val wins = windows ?: return ""
            val matching = wins.firstOrNull { w ->
                w.root?.packageName?.toString() == pkg && !w.title.isNullOrBlank()
            } ?: wins.firstOrNull { w ->
                w.type == AccessibilityWindowInfo.TYPE_SYSTEM && !w.title.isNullOrBlank()
            }
            matching?.title?.toString().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun detectBuiltInEvent(
        type: Int,
        pkg: String,
        cls: String,
        winTitle: String,
        txt: String,
        desc: String,
        combined: String
    ): SoundEventType? {
        val now = SystemClock.uptimeMillis()

        // Layer A: Interactive Windows Scan on HyperOS (Catches Control Center, Notification Panel, Back Gesture Stub!)
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            val currentTitles = try {
                (windows ?: emptyList())
                    .mapNotNull { it.title?.toString()?.lowercase() }
                    .filter { it.isNotBlank() }
                    .toSet()
            } catch (_: Exception) {
                emptySet()
            }
            val newlyOpened = currentTitles - lastTopWindowTitles
            lastTopWindowTitles = currentTitles

            for (title in newlyOpened) {
                if (title.contains("control center") || title.contains("control_center") || title.contains("quick settings")) {
                    return SoundEventType.CONTROL_CENTER
                }
                if (title.contains("notification") || title.contains("shade")) {
                    return SoundEventType.NOTIF_PANEL
                }
                if (title.contains("recents") || title.contains("overview")) {
                    return SoundEventType.SWIPE_RECENTS
                }
                if (title.contains("edge") || title.contains("backarrow") || title.contains("gesturestub")) {
                    return SoundEventType.SWIPE_BACK
                }
            }
        }

        // Layer B: HyperOS SystemUI Events
        if (pkg.contains("systemui", ignoreCase = true)) {
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                type == AccessibilityEvent.TYPE_WINDOWS_CHANGED
            ) {
                if (combined.contains("edgepanel") ||
                    combined.contains("gesturestub") ||
                    combined.contains("navstub") ||
                    combined.contains("backarrow") ||
                    combined.contains("back_gesture") ||
                    combined.contains("navigationbaredge")
                ) {
                    return SoundEventType.SWIPE_BACK
                }

                if (combined.contains("controlcenter") ||
                    combined.contains("control_center") ||
                    combined.contains("control center") ||
                    combined.contains("miui.qs") ||
                    combined.contains("quick settings")
                ) {
                    return SoundEventType.CONTROL_CENTER
                }

                if (combined.contains("notification") ||
                    combined.contains("shade") ||
                    combined.contains("statusbar")
                ) {
                    return SoundEventType.NOTIF_PANEL
                }

                if (combined.contains("recents") || combined.contains("overview")) {
                    return SoundEventType.SWIPE_RECENTS
                }
            }
        }

        // Layer C: HyperOS Launcher (com.miui.home) Recents / Home / Icon Tap
        if (pkg == "com.miui.home" || pkg.contains("launcher")) {
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                if (combined.contains("recents") || combined.contains("overview") || combined.contains("taskstack")) {
                    return SoundEventType.SWIPE_RECENTS
                }
                if (lastPackage.isNotEmpty() && lastPackage != pkg) {
                    val cameFromEdge = (now - lastEdgeTouchMs) < 900L
                    lastEdgeTouchMs = 0L
                    lastPackage = pkg
                    return if (cameFromEdge) SoundEventType.SWIPE_BACK else SoundEventType.SWIPE_HOME
                }
            }
            if (type == AccessibilityEvent.TYPE_VIEW_CLICKED) {
                return SoundEventType.HOME_ICON_CLICK
            }
        }

        // Layer D: Smart Swipe-Back + App Launch Detection across Android 15 apps & Settings
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg.isNotBlank() && cls.isNotBlank()) {
            val signature = "$pkg/$cls"
            val isDialog = combined.contains("dialog") || combined.contains("globalactions") || combined.contains("screenshot")

            // Back-Stack Pop inside the same app (e.g. Settings sub-page -> Settings main page)
            val prevIdx = previousWindowStack.indexOf(signature)
            if (prevIdx in 0 until (previousWindowStack.size - 1) && pkg == lastPackage) {
                while (previousWindowStack.size > prevIdx + 1) {
                    previousWindowStack.removeLast()
                }
                lastClass = cls
                return SoundEventType.SWIPE_BACK
            }

            // Recent left/right edge touch + window change -> Swipe Back!
            if (now - lastEdgeTouchMs < 900L && signature != "$lastPackage/$lastClass") {
                lastEdgeTouchMs = 0L
                lastPackage = pkg
                lastClass = cls
                return SoundEventType.SWIPE_BACK
            }

            if (previousWindowStack.lastOrNull() != signature) {
                previousWindowStack.addLast(signature)
                if (previousWindowStack.size > 15) previousWindowStack.removeFirst()
            }

            if (isDialog) return SoundEventType.SYSTEM_DIALOG

            if (pkg != lastPackage && !pkg.contains("systemui") && pkg != packageName) {
                lastPackage = pkg
                lastClass = cls
                return SoundEventType.APP_LAUNCH
            }
            lastPackage = pkg
            lastClass = cls
        }

        // Layer E: Keyboard Typing (Gboard, Mi Keyboard, SwiftKey, etc.)
        if (type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            return SoundEventType.KEYBOARD_TAP
        }
        if (type == AccessibilityEvent.TYPE_VIEW_CLICKED && isKeyboardPackage(pkg)) {
            return SoundEventType.KEYBOARD_TAP
        }

        // Layer F: Dialer Pad (Google Dialer / HyperOS Dialer)
        if (type == AccessibilityEvent.TYPE_VIEW_CLICKED && isDialerPackage(pkg)) {
            val isDigit = txt.trim().matches(Regex("^[0-9*#]+$")) ||
                desc.trim().matches(Regex("^[0-9*#].*")) ||
                combined.contains("dialpad") ||
                combined.contains("digit") ||
                combined.contains("one") || combined.contains("two") || combined.contains("three")
            return if (isDigit) SoundEventType.DIALER_TAP else SoundEventType.APP_CLICK
        }

        // Layer G: App & Settings Clicks (including in-app Back arrow)
        if (type == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            if (desc.equals("Navigate up", ignoreCase = true) ||
                desc.equals("Back", ignoreCase = true) ||
                desc.equals("पीछे जाएं", ignoreCase = true) ||
                combined.contains("back_button")
            ) {
                return SoundEventType.SWIPE_BACK
            }
            return SoundEventType.APP_CLICK
        }

        // Layer H: Scroll / Fling
        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            return SoundEventType.SCROLL_SWIPE
        }

        return null
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event != null && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    FuturisticApp.instance.soundEngine.playEvent(SoundEventType.VOLUME_KEY)
                }
                KeyEvent.KEYCODE_BACK -> {
                    FuturisticApp.instance.soundEngine.playEvent(SoundEventType.SWIPE_BACK)
                }
            }
        }
        return super.onKeyEvent(event)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        EventCatcherOverlay.hide()
        edgeDetector?.stop()
        scope.cancel()
    }

    private fun isKeyboardPackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p.contains("inputmethod") || p.contains("keyboard") || p.contains("gboard") ||
            p.contains("swiftkey") || p.contains("sogou") || p.contains("baidu.input")
    }

    private fun isDialerPackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p.contains("dialer") || p.contains("contacts") || p.contains("incallui") || p.contains("telecom")
    }

    private fun shouldRecordToLog(type: Int, catcherOverlayOn: Boolean): Boolean {
        return when (type) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_VIEW_CLICKED -> true
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_GESTURE_DETECTION_START -> catcherOverlayOn
            else -> false
        }
    }

    private fun eventTypeToShortName(type: Int): String = when (type) {
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "WINDOW_CHANGE"
        AccessibilityEvent.TYPE_WINDOWS_CHANGED -> "WINDOWS_UPDATE"
        AccessibilityEvent.TYPE_VIEW_CLICKED -> "VIEW_CLICKED"
        AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> "KEY_TEXT_INPUT"
        AccessibilityEvent.TYPE_VIEW_SCROLLED -> "VIEW_SCROLLED"
        AccessibilityEvent.TYPE_GESTURE_DETECTION_START -> "GESTURE_START"
        else -> "EVENT_$type"
    }

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }
}
