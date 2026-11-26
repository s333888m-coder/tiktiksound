package com.futuristicsound.app.model

enum class EventCategory(val title: String) {
    GESTURES("Gestures & Nav"),
    TOUCH_INPUT("Touch, Keys & Dialer"),
    CALLS_NOTIFS("Calls, Gmail & SMS"),
    SYSTEM_EXTRAS("System & Hardware")
}

enum class SoundPreset(val id: String, val label: String, val tagline: String) {
    CYBER_SWOOSH_BACK("cyber_swoosh_back", "Cyber Back-Swoosh", "Crisp descending plasma glide"),
    QUANTUM_RISE("quantum_rise", "Quantum Rise", "Upward harmonic recents sweep"),
    HOLO_HOME("holo_home", "Holo Home Chime", "Warm sci-fi home return pulse"),
    NOTIF_SHADE_DROP("notif_shade_drop", "Shade Cascade", "Top-left notification air drop"),
    HYPER_CONTROL_OPEN("hyper_control_open", "HyperOS Matrix", "Top-right cyber control hub"),
    NEURAL_CLICK("neural_click", "Neural Tap", "Ultra-fast crisp haptic blip"),
    APP_LAUNCH_WARP("app_launch_warp", "Warp Engage", "Futuristic app ignition sweep"),
    HOLO_KEY_TICK("holo_key_tick", "Laser Key Tick", "Micro-latency mechanical synth key"),
    DIALER_PLASMA("dialer_plasma", "Plasma DTMF", "Sci-fi harmonic keypad tone"),
    FLUID_SCROLL("fluid_scroll", "Nano Scroll", "Soft airy tick for fast scrolls"),
    GMAIL_BEACON("gmail_beacon", "Gmail Quantum Ping", "Dual-chord holographic mail chime"),
    MSG_TRANSMIT("msg_transmit", "Comms Message", "Short futuristic data-packet ping"),
    CHAT_PULSE("chat_pulse", "Holo Chat Pulse", "Bright crystalline chat alert"),
    ALERT_SONAR("alert_sonar", "Cyber Sonar", "Clean sci-fi general notification"),
    RING_CYBER_SYNTH("ring_cyber_synth", "Neon Horizon Ring", "Futuristic arpeggio call ringtone"),
    CALL_LINK_UP("call_link_up", "Comms Link Up", "Ascending secure channel connect"),
    CALL_LINK_DOWN("call_link_down", "Comms Link Down", "Descending power-off disconnect"),
    LOCK_POWER_DOWN("lock_power_down", "Reactor Sleep", "Deep bass sci-fi screen lock"),
    UNLOCK_BOOT("unlock_boot", "System Online", "Bright futuristic screen unlock"),
    CHARGE_SURGE("charge_surge", "HyperCharge Surge", "Energy core power-up sweep"),
    CHARGE_DROP("charge_drop", "Power Detach", "Soft capacitor discharge"),
    VOL_STEP("vol_step", "Photon Step", "Clean volume notch click"),
    BT_SYNC("bt_sync", "Neural Link Sync", "Harmonic Bluetooth handshake"),
    SYS_CAPTURE("sys_capture", "Optic Shutter", "Cybernetic screenshot/dialog pulse")
}

enum class SoundEventType(
    val id: String,
    val title: String,
    val triggerWhere: String,
    val subtitle: String,
    val category: EventCategory,
    val defaultPreset: SoundPreset,
    val defaultVolume: Float = 0.88f,
    val defaultEnabled: Boolean = true
) {
    SWIPE_BACK(
        "swipe_back", "Swipe Back (Edge)", "Left / Right Edge Swipe",
        "Triggered when swiping back on HyperOS or tapping in-app Back",
        EventCategory.GESTURES, SoundPreset.CYBER_SWOOSH_BACK, 0.92f
    ),
    SWIPE_RECENTS(
        "swipe_recents", "Swipe Up (Recents)", "Bottom Swipe Up & Hold",
        "Opening HyperOS Recent Apps switcher",
        EventCategory.GESTURES, SoundPreset.QUANTUM_RISE, 0.88f
    ),
    SWIPE_HOME(
        "swipe_home", "Swipe Up (Home)", "Bottom Swipe Up to Home",
        "Returning to Redmi Home Screen from any app",
        EventCategory.GESTURES, SoundPreset.HOLO_HOME, 0.85f
    ),
    NOTIF_PANEL(
        "notif_panel", "Notification Panel", "Top-Left Swipe Down",
        "Pulling down HyperOS Notification Shade from left side",
        EventCategory.GESTURES, SoundPreset.NOTIF_SHADE_DROP, 0.90f
    ),
    CONTROL_CENTER(
        "control_center", "Control Center", "Top-Right Swipe Down",
        "Pulling down HyperOS Control Center from right side",
        EventCategory.GESTURES, SoundPreset.HYPER_CONTROL_OPEN, 0.92f
    ),

    APP_CLICK(
        "app_click", "App & Settings Click", "Any Button / Settings Item",
        "Tapping toggles, menus, and buttons inside Settings & apps",
        EventCategory.TOUCH_INPUT, SoundPreset.NEURAL_CLICK, 0.72f
    ),
    HOME_ICON_CLICK(
        "home_icon_click", "Home Screen Tap", "Home Icons & Folders",
        "Launching icons & opening folders on HyperOS Home Screen",
        EventCategory.TOUCH_INPUT, SoundPreset.APP_LAUNCH_WARP, 0.82f
    ),
    KEYBOARD_TAP(
        "keyboard_tap", "Keyboard Typing", "Gboard / Mi Keyboard",
        "Sci-fi laser key tick while typing in any app",
        EventCategory.TOUCH_INPUT, SoundPreset.HOLO_KEY_TICK, 0.60f
    ),
    DIALER_TAP(
        "dialer_tap", "Dialer Pad Touch", "Phone Dialer (0-9, *, #)",
        "Futuristic plasma tone on Phone Dialer number pad",
        EventCategory.TOUCH_INPUT, SoundPreset.DIALER_PLASMA, 0.85f
    ),
    SCROLL_SWIPE(
        "scroll_swipe", "List Scroll / Swipe", "Scrolling Lists & Feeds",
        "Subtle airy sci-fi tick while scrolling",
        EventCategory.TOUCH_INPUT, SoundPreset.FLUID_SCROLL, 0.35f, defaultEnabled = false
    ),

    NOTIF_GMAIL(
        "notif_gmail", "Gmail Alert", "Incoming Gmail Email",
        "Distinct holographic beacon when a new Gmail arrives",
        EventCategory.CALLS_NOTIFS, SoundPreset.GMAIL_BEACON, 0.95f
    ),
    NOTIF_MESSAGES(
        "notif_messages", "SMS / Messages", "Incoming Text Message",
        "Futuristic comms ping for SMS & Messages app",
        EventCategory.CALLS_NOTIFS, SoundPreset.MSG_TRANSMIT, 0.95f
    ),
    NOTIF_CHAT(
        "notif_chat", "WhatsApp / Telegram", "Incoming Chat Alert",
        "Bright crystalline pulse for chat messages",
        EventCategory.CALLS_NOTIFS, SoundPreset.CHAT_PULSE, 0.90f
    ),
    NOTIF_GENERAL(
        "notif_general", "All Other Notifications", "Any Other App Alert",
        "Clean cyber sonar ping for general notifications",
        EventCategory.CALLS_NOTIFS, SoundPreset.ALERT_SONAR, 0.82f
    ),
    INCOMING_CALL(
        "incoming_call", "Incoming Call Ringtone", "Phone Ringing",
        "Futuristic arpeggio call ringtone when someone calls",
        EventCategory.CALLS_NOTIFS, SoundPreset.RING_CYBER_SYNTH, 1.0f
    ),
    CALL_CONNECTED(
        "call_connected", "Call Connected", "Call Answered / Active",
        "Ascending secure link-up tone when call connects",
        EventCategory.CALLS_NOTIFS, SoundPreset.CALL_LINK_UP, 0.85f
    ),
    CALL_ENDED(
        "call_ended", "Call Ended", "Call Disconnected",
        "Descending power-down tone when call ends",
        EventCategory.CALLS_NOTIFS, SoundPreset.CALL_LINK_DOWN, 0.85f
    ),

    APP_LAUNCH(
        "app_launch", "App Opened / Switched", "Switching Apps",
        "Warp ignition when opening or switching between apps",
        EventCategory.SYSTEM_EXTRAS, SoundPreset.APP_LAUNCH_WARP, 0.70f
    ),
    SCREEN_UNLOCK(
        "screen_unlock", "Screen Unlock", "Phone Unlocked",
        "System-online chime when unlocking Redmi Note 13 5G",
        EventCategory.SYSTEM_EXTRAS, SoundPreset.UNLOCK_BOOT, 0.88f
    ),
    SCREEN_LOCK(
        "screen_lock", "Screen Lock / Off", "Power Button Lock",
        "Deep reactor-sleep sound when locking display",
        EventCategory.SYSTEM_EXTRAS, SoundPreset.LOCK_POWER_DOWN, 0.82f
    ),
    CHARGER_PLUG(
        "charger_plug", "Charger Connected", "USB-C HyperCharge Plug",
        "Energy core surge when plugging in charger",
        EventCategory.SYSTEM_EXTRAS, SoundPreset.CHARGE_SURGE, 0.95f
    ),
    CHARGER_UNPLUG(
        "charger_unplug", "Charger Disconnected", "USB-C Unplugged",
        "Capacitor detach sound when removing charger",
        EventCategory.SYSTEM_EXTRAS, SoundPreset.CHARGE_DROP, 0.80f
    ),
    VOLUME_KEY(
        "volume_key", "Volume Key Press", "Side Volume +/- Buttons",
        "Crisp photon step click on physical volume buttons",
        EventCategory.SYSTEM_EXTRAS, SoundPreset.VOL_STEP, 0.72f
    ),
    BLUETOOTH_CONNECT(
        "bluetooth_connect", "Bluetooth Connected", "Earbuds / BT Audio",
        "Harmonic neural handshake when Bluetooth connects",
        EventCategory.SYSTEM_EXTRAS, SoundPreset.BT_SYNC, 0.88f
    ),
    SYSTEM_DIALOG(
        "system_dialog", "Power Menu / Dialog", "Popups & Screenshots",
        "Optic shutter pulse for system popups & dialogs",
        EventCategory.SYSTEM_EXTRAS, SoundPreset.SYS_CAPTURE, 0.78f
    )
}

data class SoundConfig(
    val eventId: String,
    val enabled: Boolean,
    val volume: Float,
    val pitch: Float,
    val presetId: String,
    val customFilePath: String? = null,
    val customFileName: String? = null
)

data class CustomEventRule(
    val id: String,
    val label: String,
    val packageName: String,
    val classNameContains: String,
    val windowTitleContains: String,
    val eventTypeMask: Int,
    val textOrDescContains: String,
    val targetEventId: String?,
    val presetId: String,
    val volume: Float = 0.92f,
    val customFilePath: String? = null,
    val customFileName: String? = null,
    val enabled: Boolean = true
)

data class CapturedSystemEvent(
    val id: Long,
    val timestamp: Long,
    val eventType: Int,
    val eventTypeName: String,
    val packageName: String,
    val className: String,
    val windowTitle: String,
    val text: String,
    val contentDesc: String,
    val matchedAction: String?
)
