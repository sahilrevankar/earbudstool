package com.example.earbudstool

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import java.util.UUID

const val ACT_BATT = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
const val EXTRA_BATT = "android.bluetooth.device.extra.BATTERY_LEVEL"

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
                val b = best
                if (b == null || l.time > b.time) best = l
            }
        } catch (e: SecurityException) {
            return null
        }
        return best
    }
}

@Suppress("DEPRECATION")
fun btDevice(i: Intent): BluetoothDevice? =
    if (Build.VERSION.SDK_INT >= 33)
        i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
    else
        i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

class DisconnectReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
        val d = btDevice(i) ?: return
        if (d.address != Store.target(c)) return
        Store.bestLocation(c)?.let { Store.saveLoc(c, it, "disconnect") }
    }
}

fun perms(): Array<String> {
    val l = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= 31) l.add(Manifest.permission.BLUETOOTH_CONNECT)
    if (Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS)
    return l.toTypedArray()
}

fun hasBt(c: Context): Boolean =
    Build.VERSION.SDK_INT < 31 ||
        c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

fun copyText(c: Context, text: String) {
    val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("report", text))
}

fun batteryOf(d: BluetoothDevice): Int? = try {
    val v = BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(d) as Int
    if (v in 0..100) v else null
} catch (e: Throwable) {
    null
}

class Link { var sock: BluetoothSocket? = null }

val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")

fun hexOf(b: ByteArray, n: Int): String = (0 until n).joinToString(" ") { "%02x".format(b[it]) }

val SHORT = mapOf(
    0x1101 to "Serial port (SPP)", 0x1108 to "Headset (HSP)", 0x110A to "A2DP source",
    0x110B to "A2DP sink", 0x110C to "AVRCP target", 0x110D to "A2DP", 0x110E to "AVRCP",
    0x111E to "Handsfree (HFP)", 0x111F to "Handsfree gateway", 0x1112 to "Headset gateway",
    0x1200 to "PnP info", 0x1203 to "Generic audio"
)

fun label(u: UUID): String {
    val s = u.toString()
    if (s.startsWith("0000") && s.endsWith("-0000-1000-8000-00805f9b34fb")) {
        return SHORT[s.substring(4, 8).toInt(16)] ?: "standard"
    }
    return if (s.startsWith("00001100-d102-11e1")) "Qualcomm GAIA" else "custom"
}

@SuppressLint("MissingPermission")
fun buildInfo(d: BluetoothDevice): String {
    val sb = StringBuilder()
    sb.appendLine("Name: ${d.name}")
    sb.appendLine("Address prefix: ${d.address.substring(0, 8)}")
    val t = when (d.type) {
        BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Classic"
        BluetoothDevice.DEVICE_TYPE_LE -> "BLE only"
        BluetoothDevice.DEVICE_TYPE_DUAL -> "Dual (Classic + BLE)"
        else -> "Unknown"
    }
    sb.appendLine("Type: $t")
    val uu = d.uuids
    sb.appendLine("Services: ${uu?.size ?: 0}")
    uu?.forEach { sb.appendLine("  ${it.uuid}  ${label(it.uuid)}") }
    return sb.toString()
}
