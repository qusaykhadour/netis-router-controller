package com.mahfazati.netiscontroller.worker

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.mahfazati.netiscontroller.MainActivity
import com.mahfazati.netiscontroller.NetisApplication
import com.mahfazati.netiscontroller.R

class RouterMonitorService : Service() {

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, createNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, NetisApplication.CHANNEL_ROUTER_MONITOR)
            .setContentTitle("Netis Router Monitor")
            .setContentText("Monitoring router connection and device status...")
            .setSmallIcon(R.drawable.ic_launcher_foreground) // Ensure you have a launcher icon
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
    }
}
