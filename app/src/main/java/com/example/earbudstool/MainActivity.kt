package com.example.earbudstool

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                App()
            }
        }
    }
}

// ---------- permissions ----------

fun perms(): Array<String> {
    val l = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= 31) l.add(Manifest.permission.BLUETOOTH_CONNECT)
    return l.toTypedArray()
}

fun hasBt(c: Context): Boolean =
    Build.VERSION.SDK_INT < 31 ||
        c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

fun copyText(c: Context, text: String) {
    val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("report", text))
}

// ---------- app shell ----------

@Composable
fun App() {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var granted by remember { mutableStateOf(hasBt(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = hasBt(ctx)
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(perms()) }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding()) {
            TabRow(selectedTabIndex = tab) {
                listOf("Earbuds", "Player", "Find").forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
                }
            }
            when (tab) {
                0 -> EarbudsTab(granted) { launcher.launch(perms()) }
                1 -> PlayerTab()
                else -> FindTab()
            }
        }
    }
}

// ---------- Bluetooth service labels ----------

val SHORT = mapOf(
    0x1101 to "Serial port (SPP)", 0x1108 to "Headset (HSP)", 0x110A to "A2DP source",
    0x110B to "A2DP sink", 0x110C to "AVRCP target", 0x110D to "A2DP", 0x110E to "AVRCP",
    0x111E to "Handsfree (HFP)", 0x111F to "Handsfree gateway", 0x1112 to "Headset gateway",
    0x1200 to "PnP info", 0x1203 to "Generic audio"
)

fun shortId(u: UUID): Int? {
    val s = u.toString()
    return if (s.startsWith("0000") && s.endsWith("-0000-1000-8000-00805f9b34fb"))
        s.substring(4, 8).toInt(16) else null
}

fun label(u: UUID): String {
    val sid = shortId(u)
    return when {
        sid != null -> SHORT[sid] ?: "standard"
        u.toString().startsWith("00001100-d102-11e1") -> "Qualcomm GAIA (custom control)"
        else -> "CUSTOM"
    }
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

@SuppressLint("MissingPermission")
suspend fun probe(d: BluetoothDevice, u: UUID): String = withContext(Dispatchers.IO) {
    val s = try {
        d.createRfcommSocketToServiceRecord(u)
    } catch (e: Exception) {
        return@withContext "cannot create socket: ${e.message}"
    }
    val watchdog = launch {
        delay(8000)
        try { s.close() } catch (_: Exception) {}
    }
    try {
        s.connect()
        "CONNECTED"
    } catch (e: Exception) {
        "failed: ${e.message}"
    } finally {
        watchdog.cancel()
        try { s.close() } catch (_: Exception) {}
    }
}

@SuppressLint("MissingPermission")
suspend fun probeAll(d: BluetoothDevice): String {
    val uu = d.uuids?.map { it.uuid } ?: emptyList()
    val targets = uu.filter { shortId(it) == 0x1101 || label(it) != "standard" && shortId(it) == null }
    if (targets.isEmpty()) return "No serial or custom services listed. Tap 'Read services' first."
    val sb = StringBuilder("Probe results (connect, then close; nothing is sent):\n")
    for (u in targets) sb.appendLine("$u -> ${probe(d, u)}")
    return sb.toString()
}

// ---------- Earbuds tab ----------

class Link { var sock: BluetoothSocket? = null }

fun hexOf(b: ByteArray, n: Int): String = (0 until n).joinToString(" ") { "%02x".format(b[it]) }

fun parseHex(s: String): ByteArray? {
    val t = s.replace(Regex("[^0-9a-fA-F]"), "")
    if (t.isEmpty() || t.length % 2 != 0) return null
    return ByteArray(t.length / 2) { t.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")

@SuppressLint("MissingPermission")
@Composable
fun EarbudsTab(ok: Boolean, ask: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(Store.target(ctx)) }
    var report by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val link = remember { Link() }
    var log by remember { mutableStateOf("") }
    var hexIn by remember { mutableStateOf("") }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!ok) {
            Text("Bluetooth permission is needed to list your paired earbuds.")
            Button(onClick = ask) { Text("Allow") }
            return@Column
        }
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        val devices = remember(refresh) { adapter?.bondedDevices?.toList() ?: emptyList() }
        val dev = devices.firstOrNull { it.address == selected }

        Text("1. Connect your earbuds to this phone, then tap them below.", style = MaterialTheme.typography.titleMedium)
        if (devices.isEmpty()) Text("No paired devices found. Pair your earbuds in Bluetooth settings first.")
        devices.forEach { d ->
            val mark = if (d.address == selected) "\u2713 " else ""
            OutlinedButton(
                onClick = { selected = d.address; Store.setTarget(ctx, d.address, d.name ?: "Earbuds"); report = "" },
                modifier = Modifier.fillMaxWidth()
            ) { Text(mark + (d.name ?: d.address)) }
        }
        OutlinedButton(onClick = { refresh++ }) { Text("Refresh list") }

        if (dev != null) {
            Text("2. Check what they offer", style = MaterialTheme.typography.titleMedium)
            Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                scope.launch {
                    busy = true
                    report = "Reading services\u2026"
                    dev.fetchUuidsWithSdp()
                    delay(4000)
                    report = buildInfo(dev)
                    busy = false
                }
            }) { Text("Read services") }
            Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                scope.launch {
                    busy = true
                    report = report + "\nProbing\u2026 (up to a minute)"
                    val r = probeAll(dev)
                    report = buildInfo(dev) + "\n" + r
                    busy = false
                }
            }) { Text("Probe custom channels") }
        }
        if (dev != null) {
            Text("3. Listen on the serial channel", style = MaterialTheme.typography.titleMedium)
            Text("Tap Connect, then use the touch controls on the earbuds (for example change ANC or the mode) and watch for data.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    try { link.sock?.close() } catch (_: Exception) {}
                    log = "Connecting\u2026 (gives up after 15 s)"
                    val main = Handler(Looper.getMainLooper())
                    val add = { line: String -> main.post { log = (log + "\n" + line).takeLast(6000) } }
                    val up = AtomicBoolean(false)
                    Thread {
                        try {
                            adapter?.cancelDiscovery()
                            val sk = dev.createRfcommSocketToServiceRecord(SPP)
                            link.sock = sk
                            Thread {
                                try { Thread.sleep(15000) } catch (_: Exception) {}
                                if (!up.get()) {
                                    add("Timed out, closing")
                                    try { sk.close() } catch (_: Exception) {}
                                }
                            }.start()
                            sk.connect()
                            up.set(true)
                            add("Connected")
                            val buf = ByteArray(1024)
                            while (true) {
                                val n = sk.inputStream.read(buf)
                                if (n < 0) break
                                add("RX " + hexOf(buf, n))
                            }
                            add("Closed")
                        } catch (e: Exception) {
                            add("Error: " + e.message)
                        }
                    }.start()
                }) { Text("Connect and listen") }
                OutlinedButton(onClick = { try { link.sock?.close() } catch (_: Exception) {} }) { Text("Disconnect") }
            }
            OutlinedTextField(
                value = hexIn, onValueChange = { hexIn = it },
                label = { Text("Hex bytes to send (advanced)") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(onClick = {
                val b = parseHex(hexIn)
                val sk = link.sock
                if (b == null) log += "\nBad hex"
                else if (sk == null || !sk.isConnected) log += "\nNot connected"
                else Thread {
                    try {
                        sk.outputStream.write(b)
                        sk.outputStream.flush()
                        Handler(Looper.getMainLooper()).post { log = (log + "\nTX " + hexOf(b, b.size)).takeLast(6000) }
                    } catch (e: Exception) {
                        Handler(Looper.getMainLooper()).post { log = (log + "\nSend failed: " + e.message).takeLast(6000) }
                    }
                }.start()
            }) { Text("Send") }
            if (log.isNotEmpty()) {
                SelectionContainer { Text(log) }
                OutlinedButton(onClick = { copyText(ctx, log) }) { Text("Copy log") }
            }
        }
        if (report.isNotEmpty()) {
            SelectionContainer { Text(report) }
            OutlinedButton(onClick = { copyText(ctx, report) }) { Text("Copy report") }
        }
    }
}

// ---------- Player tab ----------

class Holder {
    var p: MediaPlayer? = null
    var e: Equalizer? = null
}

fun displayName(c: Context, uri: Uri): String {
    try {
        c.contentResolver.query(uri, null, null, null, null)?.use {
            val i = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && it.moveToFirst()) return it.getString(i)
        }
    } catch (_: Exception) {}
    return "Selected song"
}

@Composable
fun PlayerTab() {
    val ctx = LocalContext.current
    val h = remember { Holder() }
    var title by remember { mutableStateOf("No song selected") }
    var playing by remember { mutableStateOf(false) }
    var levels by remember { mutableStateOf(listOf<Int>()) }
    var freqs by remember { mutableStateOf(listOf<Int>()) }
    var range by remember { mutableStateOf(-1500 to 1500) }
    var err by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { h.p?.release(); h.e?.release() }
    }

    fun load(uri: Uri) {
        try {
            h.p?.release(); h.e?.release()
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA).build()
            )
            mp.setDataSource(ctx, uri)
            mp.setOnCompletionListener { playing = false }
            mp.prepare()
            val e = Equalizer(0, mp.audioSessionId)
            e.enabled = true
            h.p = mp; h.e = e
            val n = e.numberOfBands.toInt()
            val r = e.bandLevelRange
            range = r[0].toInt() to r[1].toInt()
            levels = List(n) { e.getBandLevel(it.toShort()).toInt() }
            freqs = List(n) { e.getCenterFreq(it.toShort()) / 1000 }
            title = displayName(ctx, uri)
            playing = false
            err = ""
        } catch (ex: Exception) {
            err = ex.message ?: "Could not open that file"
        }
    }

    fun setAll(f: (Int, Int) -> Int) {
        val e = h.e ?: return
        val n = levels.size
        levels = List(n) { i -> f(i, n).coerceIn(range.first, range.second) }
        levels.forEachIndexed { i, v -> e.setBandLevel(i.toShort(), v.toShort()) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) load(uri)
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { picker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Choose a song") }
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error)
        if (h.p != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val p = h.p ?: return@Button
                    if (p.isPlaying) { p.pause(); playing = false } else { p.start(); playing = true }
                }) { Text(if (playing) "Pause" else "Play") }
                OutlinedButton(onClick = { h.p?.seekTo(0) }) { Text("Restart") }
            }
            Text("Equalizer", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { setAll { _, _ -> 0 } }) { Text("Flat") }
                OutlinedButton(onClick = {
                    setAll { i, _ -> if (i == 0) range.second else if (i == 1) range.second / 2 else 0 }
                }) { Text("Bass") }
                OutlinedButton(onClick = {
                    setAll { i, n -> if (i == n - 1) range.second else if (i == n - 2) range.second / 2 else 0 }
                }) { Text("Treble") }
            }
            levels.forEachIndexed { i, v ->
                Text("${freqs[i]} Hz")
                Slider(
                    value = v.toFloat(),
                    onValueChange = { nv ->
                        levels = levels.toMutableList().also { it[i] = nv.toInt() }
                        h.e?.setBandLevel(i.toShort(), nv.toInt().toShort())
                    },
                    valueRange = range.first.toFloat()..range.second.toFloat()
                )
            }
        }
    }
}

// ---------- Find tab ----------

@Composable
fun FindTab() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf("") }
    val prefs = Store.p(ctx)
    val name = remember(tick) { prefs.getString("targetName", null) }
    val lat = remember(tick) { prefs.getString("lat", null) }
    val lon = remember(tick) { prefs.getString("lon", null) }
    val time = remember(tick) { prefs.getLong("time", 0L) }
    val acc = remember(tick) { prefs.getFloat("acc", 0f) }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (name == null) {
            Text("First choose your earbuds on the Earbuds tab.")
            return@Column
        }
        Text("Tracking: $name", style = MaterialTheme.typography.titleMedium)
        if (lat == null || lon == null) {
            Text("No location saved yet. It is saved automatically when the earbuds disconnect from this phone.")
        } else {
            Text("Last seen: " + DateFormat.getDateTimeInstance().format(Date(time)) + "  (accuracy about ${acc.toInt()} m)")
            Button(modifier = Modifier.fillMaxWidth(), onClick = {
                try {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(Earbuds)"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (e: Exception) { msg = "No maps app found." }
            }) { Text("Open in Maps") }
        }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            val l = Store.bestLocation(ctx)
            if (l == null) msg = "Could not get a location. Check that location is on and allowed."
            else { Store.saveLoc(ctx, l, "manual"); msg = "Saved your current location."; tick++ }
        }) { Text("Save my location now") }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { tick++ }) { Text("Refresh") }
        Text(
            "For saving location while the app is closed, open the app's permission settings, choose Location, and select 'Allow all the time'.",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }) { Text("Open app settings") }
        if (msg.isNotEmpty()) Text(msg)
    }
}
