package com.moj.remotecontrol.bluetooth.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.moj.remotecontrol.MainActivity
import com.marusatyam.remotecontrol.R
import com.moj.remotecontrol.bluetooth.hid.HidDeviceManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Keeps the Bluetooth HID profile alive when the user switches apps or dims the screen,
 * and exposes a quick Disconnect action in the system notification shade.
 */
@AndroidEntryPoint
class HidForegroundService : Service() {

    @Inject
    lateinit var hidDeviceManager: HidDeviceManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                hidDeviceManager.disconnect()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                val deviceName = intent?.getStringExtra(EXTRA_DEVICE_NAME)
                val isConnecting = intent?.getBooleanExtra(EXTRA_IS_CONNECTING, false) ?: false
                val title = when {
                    deviceName != null && isConnecting ->
                        getString(R.string.notification_title_connecting, deviceName)
                    deviceName != null ->
                        getString(R.string.notification_title_connected, deviceName)
                    else ->
                        getString(R.string.notification_title_ready)
                }
                val notification = buildNotification(title)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (_: SecurityException) {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.notification_channel_description)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(title: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, HidForegroundService::class.java).apply {
                action = ACTION_DISCONNECT
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(title)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(
                0,
                getString(R.string.notification_action_disconnect),
                disconnectIntent
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "hid_connection_channel"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_START_OR_UPDATE = "com.moj.remotecontrol.action.START_OR_UPDATE"
        private const val ACTION_DISCONNECT = "com.moj.remotecontrol.action.DISCONNECT"
        private const val ACTION_STOP = "com.moj.remotecontrol.action.STOP"
        private const val EXTRA_DEVICE_NAME = "extra_device_name"
        private const val EXTRA_IS_CONNECTING = "extra_is_connecting"

        fun startOrUpdate(context: Context, deviceName: String?, isConnecting: Boolean) {
            val intent = Intent(context, HidForegroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_DEVICE_NAME, deviceName)
                putExtra(EXTRA_IS_CONNECTING, isConnecting)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: IllegalStateException) {
                // App may be backgrounded on newer OS without FGS start exemption
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, HidForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: IllegalStateException) {
                context.stopService(Intent(context, HidForegroundService::class.java))
            }
        }
    }
}
