package com.travelbuddy.sitelab

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Foreground service (type dataSync) with an ongoing notification. It does no work itself: it only tells Android the app is busy. */
class KeepAliveService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("search", "Search running", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "search").setContentTitle("Checking prices").setContentText("Search is running")
            .setSmallIcon(android.R.drawable.stat_notify_sync).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(1, n)
        return START_NOT_STICKY
    }
}
