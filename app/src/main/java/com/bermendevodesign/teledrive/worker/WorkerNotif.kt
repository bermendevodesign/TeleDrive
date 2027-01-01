package com.bermendevodesign.teledrive.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.bermendevodesign.teledrive.R

object WorkerNotif {
    private const val CHANNEL_ID = "teledrive_transfers"

    fun foregroundInfo(context: Context, notificationId: Int, title: String): ForegroundInfo {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText("TeleDrive transfer in progress")
            .setOngoing(true)
            .setSilent(true)
            .build()
        // Android 14+/15 requires an explicit FGS type when targetSdk >= 34.
        // Using FOREGROUND_SERVICE_TYPE_NONE crashes SystemForegroundService with
        // InvalidForegroundServiceTypeException as soon as a transfer starts.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(CHANNEL_ID, "Transfers", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Upload and download progress"
            mgr.createNotificationChannel(channel)
        }
    }
}
