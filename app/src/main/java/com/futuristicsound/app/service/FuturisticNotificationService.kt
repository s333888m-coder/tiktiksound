package com.futuristicsound.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.futuristicsound.app.FuturisticApp
import com.futuristicsound.app.model.SoundEventType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FuturisticNotificationService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.isOngoing) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return

        val engine = FuturisticApp.instance.soundEngine
        val lower = pkg.lowercase()

        when {
            lower == "com.google.android.gm" || lower.contains("mail") -> {
                engine.playEvent(SoundEventType.NOTIF_GMAIL)
            }
            lower == "com.google.android.apps.messaging" || lower == "com.android.mms" || lower.contains("sms") -> {
                engine.playEvent(SoundEventType.NOTIF_MESSAGES)
            }
            lower.contains("whatsapp") || lower.contains("telegram") || lower.contains("instagram") -> {
                engine.playEvent(SoundEventType.NOTIF_CHAT)
            }
            else -> {
                engine.playEvent(SoundEventType.NOTIF_GENERAL)
            }
        }
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}
