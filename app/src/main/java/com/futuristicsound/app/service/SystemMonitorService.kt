package com.futuristicsound.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import com.futuristicsound.app.FuturisticApp
import com.futuristicsound.app.MainActivity
import com.futuristicsound.app.model.SoundEventType

class SystemMonitorService : Service() {

    private var lastCallState = TelephonyManager.EXTRA_STATE_IDLE

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val engine = FuturisticApp.instance.soundEngine

            when (action) {
                Intent.ACTION_SCREEN_OFF -> engine.playEvent(SoundEventType.SCREEN_LOCK)
                Intent.ACTION_USER_PRESENT -> engine.playEvent(SoundEventType.SCREEN_UNLOCK)
                Intent.ACTION_POWER_CONNECTED -> engine.playEvent(SoundEventType.CHARGER_PLUG)
                Intent.ACTION_POWER_DISCONNECTED -> engine.playEvent(SoundEventType.CHARGER_UNPLUG)
                BluetoothDevice.ACTION_ACL_CONNECTED -> engine.playEvent(SoundEventType.BLUETOOTH_CONNECT)
                TelephonyManager.ACTION_PHONE_STATE_CHANGED -> {
                    val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
                    if (state != lastCallState) {
                        when (state) {
                            TelephonyManager.EXTRA_STATE_RINGING -> engine.playEvent(SoundEventType.INCOMING_CALL)
                            TelephonyManager.EXTRA_STATE_OFFHOOK -> engine.playEvent(SoundEventType.CALL_CONNECTED)
                            TelephonyManager.EXTRA_STATE_IDLE -> {
                                if (lastCallState == TelephonyManager.EXTRA_STATE_OFFHOOK ||
                                    lastCallState == TelephonyManager.EXTRA_STATE_RINGING
                                ) {
                                    engine.playEvent(SoundEventType.CALL_ENDED)
                                }
                            }
                        }
                        lastCallState = state
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, buildNotification())
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemReceiver, filter, RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(systemReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        try {
            unregisterReceiver(systemReceiver)
        } catch (_: Exception) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Futuristic Sound Engine",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Futuristic Sound active for calls, charging, and lock events on HyperOS."
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Futuristic Sound v2 Active")
            .setContentText("HyperOS Gestures, Calls & Live Catcher Ready")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "futuristic_sound_fgs_v2"
        private const val NOTIF_ID = 7077

        @Volatile
        var isRunning: Boolean = false

        fun start(context: Context) {
            val intent = Intent(context, SystemMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
