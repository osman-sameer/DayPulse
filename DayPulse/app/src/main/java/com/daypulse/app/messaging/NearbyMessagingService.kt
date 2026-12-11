/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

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
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.daypulse.app.DayPulseApp
import com.daypulse.app.MainActivity
import com.daypulse.app.R

class NearbyMessagingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            (application as? DayPulseApp)?.localMessagingManager?.stopMesh()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel()
        val notification = buildStatusNotification()
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, foregroundType)
        }

        val manager = (application as? DayPulseApp)?.localMessagingManager
        if (intent?.action == ACTION_RESTART) {
            manager?.restartMesh()
        } else {
            manager?.startMesh(forceRestart = false)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        (application as? DayPulseApp)?.localMessagingManager?.stopMesh()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_MESH_SERVICE,
                "Local Nearby Mesh",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps local Wi-Fi and Bluetooth messaging active for instant notifications"
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildStatusNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_INITIAL_TAB, MainActivity.TAB_CHAT)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_MESH_SERVICE)
            .setSmallIcon(R.drawable.ic_notif_daypulse)
            .setContentTitle("DayPulse Nearby Active")
            .setContentText("Listening for friends on local Wi-Fi & Bluetooth")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_MESH_SERVICE = "daypulse_nearby_mesh_service"
        private const val NOTIFICATION_ID = 77012
        const val ACTION_START = "com.daypulse.app.ACTION_START_MESH"
        const val ACTION_RESTART = "com.daypulse.app.ACTION_RESTART_MESH"
        const val ACTION_STOP = "com.daypulse.app.ACTION_STOP_MESH"

        fun start(context: Context, forceRestart: Boolean = false) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, NearbyMessagingService::class.java).apply {
                action = if (forceRestart) ACTION_RESTART else ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }.onFailure {
                // Fallback: start mesh in-process even if background FGS restriction applies
                (appCtx as? DayPulseApp)?.localMessagingManager?.startMesh(forceRestart = forceRestart)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, NearbyMessagingService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { appCtx.startService(intent) }
            (appCtx as? DayPulseApp)?.localMessagingManager?.stopMesh()
        }
    }
}
