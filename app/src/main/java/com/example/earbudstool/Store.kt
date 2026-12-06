package com.example.earbudstool

import android.content.BroadcastReceiver
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Build

object Store {
    fun p(c: Context) = c.getSharedPreferences("earbuds", Context.MODE_PRIVATE)

    fun target(c: Context): String? = p(c).getString("target", null)

    fun setTarget(c: Context, addr: String, name: String) {
        p(c).edit().putString("target", addr).putString("targetName", name).apply()
    }

    fun saveLoc(c: Context, loc: Location, why: String) {
        p(c).edit()
            .putString("lat", loc.latitude.toString())
            .putString("lon", loc.longitude.toString())
            .putLong("time", System.currentTimeMillis())
            .putFloat("acc", loc.accuracy)
            .putString("why", why)
            .apply()
    }

    fun bestLocation(c: Context): Location? {
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        try {
            for (prov in lm.getProviders(true)) {
                val l = lm.getLastKnownLocation(prov) ?: continue
                if (best == null || l.time > best!!.time) best = l
            }
        } catch (e: SecurityException) {
            return null
        }
        return best
    }
}

class DisconnectReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    private fun device(i: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33)
            i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else
            i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

    override fun onReceive(c: Context, i: Intent) {
        if (i.action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
        val d = device(i) ?: return
        if (d.address != Store.target(c)) return
        Store.bestLocation(c)?.let { Store.saveLoc(c, it, "disconnect") }
    }
}
