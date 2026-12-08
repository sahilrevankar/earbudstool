package com.example.earbudstool

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

const val CHANNEL_ID = "quick_connect"
const val NOTIF_ID = 42

fun ensureChannel(c: Context) {
    val mgr = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
        val ch = NotificationChannel(CHANNEL_ID, "Quick connect", NotificationManager.IMPORTANCE_DEFAULT)
        ch.description = "Shown when your earbuds connect to this phone"
        mgr.createNotificationChannel(ch)
    }
}

@SuppressLint("MissingPermission")
fun showQuickConnect(c: Context, name: String, battery: Int?) {
    ensureChannel(c)
    val open = Intent(c, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pending = PendingIntent.getActivity(
        c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val text = if (battery != null) "Connected \u00b7 $battery% battery \u00b7 tap for controls" else "Connected \u00b7 tap for controls"
    val n = NotificationCompat.Builder(c, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
        .setContentTitle(name)
        .setContentText(text)
        .setContentIntent(pending)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .build()
    try {
        NotificationManagerCompat.from(c).notify(NOTIF_ID, n)
    } catch (_: SecurityException) {
        // Notification permission not granted; silently skip.
    }
}

class ConnectReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        val d = btDevice(i) ?: return
        if (d.address != Store.target(c)) return
        val batt = batteryOf(d) ?: -1
        val svc = Intent(c, OverlayService::class.java)
            .putExtra("name", d.name ?: "Earbuds")
            .putExtra("battery", batt)
        try {
            androidx.core.content.ContextCompat.startForegroundService(c, svc)
        } catch (_: Exception) {}
    }
}
