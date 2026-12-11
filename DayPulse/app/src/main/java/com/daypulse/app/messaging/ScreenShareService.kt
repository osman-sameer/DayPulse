/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.app.Activity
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

/**
 * Dedicated Android 14/15 (`targetSdk = 35`) MediaProjection foreground service.
 * Enters foreground with `FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION` BEFORE
 * `MediaProjectionManager.getMediaProjection()` is invoked so screen capture remains
 * active even when the user switches to another app.
 */
class ScreenShareService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_FROM_NOTIFICATION -> {
                (application as? DayPulseApp)?.localMessagingManager?.stopScreenShare()
                stopSelfCleanly()
                return START_NOT_STICKY
            }

            ACTION_STOP_ONLY -> {
                stopSelfCleanly()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME).orEmpty().ifBlank { "Friend" }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }

                ensureChannel()
                val notification = buildSharingNotification(peerName)
                val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else {
                    0
                }
                val promoted = runCatching {
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, foregroundType)
                    true
                }.getOrDefault(false)

                if (!promoted) {
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }

                val started = (application as? DayPulseApp)
                    ?.localMessagingManager
                    ?.onScreenShareServiceReady(resultCode, resultData) == true

                if (!started) {
                    stopSelfCleanly()
                }
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun stopSelfCleanly() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_SCREEN_SHARE,
                "Screen Sharing",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active encrypted screen sharing indicator during DayPulse video calls"
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildSharingNotification(peerName: String): Notification {
        val returnIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val returnPending = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            returnIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ScreenShareService::class.java).apply {
            action = ACTION_STOP_FROM_NOTIFICATION
        }
        val stopPending = PendingIntent.getService(
            this,
            NOTIFICATION_ID + 1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_SCREEN_SHARE)
            .setSmallIcon(R.drawable.ic_notif_daypulse)
            .setContentTitle("Sharing Screen • $peerName")
            .setContentText("End-to-End Encrypted over Wi-Fi • Tap to return to call")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(returnPending)
            .addAction(0, "Stop Sharing", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_SCREEN_SHARE = "daypulse_screen_share"
        private const val NOTIFICATION_ID = 77044
        private const val ACTION_START = "com.daypulse.app.ACTION_START_SCREEN_SHARE"
        private const val ACTION_STOP_FROM_NOTIFICATION = "com.daypulse.app.ACTION_STOP_SCREEN_SHARE_NOTIF"
        private const val ACTION_STOP_ONLY = "com.daypulse.app.ACTION_STOP_SCREEN_SHARE_ONLY"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val EXTRA_PEER_NAME = "extra_peer_name"

        fun start(context: Context, resultCode: Int, resultData: Intent, peerName: String) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, ScreenShareService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
                putExtra(EXTRA_PEER_NAME, peerName)
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, ScreenShareService::class.java).apply {
                action = ACTION_STOP_ONLY
            }
            runCatching { appCtx.stopService(intent) }
        }
    }
}
