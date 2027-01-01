package com.voxpass.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.voxpass.app.MainActivity
import com.voxpass.app.R

object ServiceNotificationHelper {
    const val CHANNEL_ID = "voxpass_engine_channel"
    const val NOTIFICATION_ID = 4107

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(channel)
    }

    fun buildNotification(
        context: Context,
        presetName: String,
        filterEnabled: Boolean,
        muted: Boolean,
        latencyMs: Float
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            10,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val bypassIntent = PendingIntent.getService(
            context,
            11,
            Intent(context, VoxPassForegroundService::class.java).setAction(
                VoxPassForegroundService.ACTION_TOGGLE_BYPASS
            ),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val overlayIntent = PendingIntent.getService(
            context,
            12,
            Intent(context, VoxPassForegroundService::class.java).setAction(
                VoxPassForegroundService.ACTION_TOGGLE_OVERLAY
            ),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            context,
            13,
            Intent(context, VoxPassForegroundService::class.java).setAction(
                VoxPassForegroundService.ACTION_STOP_ALL
            ),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = when {
            muted -> context.getString(R.string.notif_title_muted)
            !filterEnabled -> context.getString(R.string.notif_title_bypassed)
            else -> context.getString(R.string.notif_title_active)
        }
        val latencyLabel = if (latencyMs > 0.1f) " • ${latencyMs.toInt()} ms" else ""
        val contentText = "$presetName$latencyLabel"

        val bypassLabel = if (filterEnabled) {
            context.getString(R.string.notif_action_bypass)
        } else {
            context.getString(R.string.notif_action_resume)
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_mic)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, bypassLabel, bypassIntent)
            .addAction(0, context.getString(R.string.notif_action_overlay), overlayIntent)
            .addAction(0, context.getString(R.string.notif_action_stop), stopIntent)
            .build()
    }

    fun updateNotification(
        context: Context,
        presetName: String,
        filterEnabled: Boolean,
        muted: Boolean,
        latencyMs: Float
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(
            NOTIFICATION_ID,
            buildNotification(context, presetName, filterEnabled, muted, latencyMs)
        )
    }
}
