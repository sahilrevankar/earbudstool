package com.example.earbudstool

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.example.earbudstool.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun Screen(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content
    )
}

@Composable
fun sliderColors() = SliderDefaults.colors(
    thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = LineC
)

// ---------------- Home ----------------

@SuppressLint("MissingPermission")
@Composable
fun HomeScreen(granted: Boolean, go: (Int) -> Unit) {
    val ctx = LocalContext.current
    val addr = Store.target(ctx)
    val name = Store.p(ctx).getString("targetName", null)
    var connected by remember { mutableStateOf(false) }
    var battery by remember { mutableStateOf<Int?>(null) }

    DisposableEffect(addr, granted) {
        if (!granted || addr == null) return@DisposableEffect onDispose { }
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        val dev = try { adapter?.getRemoteDevice(addr) } catch (e: Exception) { null }
        adapter?.getProfileProxy(ctx, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                connected = proxy.connectedDevices.any { it.address == addr }
                if (connected && dev != null) battery = batteryOf(dev)
                adapter?.closeProfileProxy(profile, proxy)
            }
            override fun onServiceDisconnected(profile: Int) {}
        }, BluetoothProfile.A2DP)
        val rec = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val d = btDevice(i)
                if (d == null || d.address != addr) return
                when (i.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> connected = true
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> { connected = false; battery = null }
                    ACT_BATT -> {
                        val v = i.getIntExtra(EXTRA_BATT, -1)
                        battery = if (v in 0..100) v else null
                    }
                }
            }
        }
        val f = IntentFilter()
        f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
        f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        f.addAction(ACT_BATT)
        ContextCompat.registerReceiver(ctx, rec, f, ContextCompat.RECEIVER_EXPORTED)
        onDispose { try { ctx.unregisterReceiver(rec) } catch (_: Exception) {} }
    }

    Screen {
        Caps("Your earbuds")
        Text(name ?: "No device selected", fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(if (connected) Accent else Muted, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(if (connected) "Connected" else "Not connected", color = Muted, fontSize = 14.sp)
        }
        Image(
            painter = painterResource(R.drawable.earbuds_hero),
            contentDescription = "NuR Epic ANC earbuds",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(230.dp)
        )
        if (addr == null) {
            Panel {
                Text("Choose your earbuds to get started", fontSize = 16.sp)
                Spacer(Modifier.height(12.dp))
                Pill("Choose earbuds", filled = true) { go(3) }
            }
        } else {
            Panel {
                Caps("Battery")
                Spacer(Modifier.height(6.dp))
                Text(battery?.let { "$it%" } ?: "\u2014", fontSize = 44.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).background(LineC, CircleShape)) {
                    Box(Modifier.fillMaxWidth((battery ?: 0) / 100f).height(6.dp).background(Accent, CircleShape))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (battery == null) "The earbuds haven\u2019t reported a battery level to the phone."
                    else "Reported by the earbuds",
                    color = Muted, fontSize = 13.sp
                )
            }
            Panel {
                Caps("Sound check")
                Spacer(Modifier.height(6.dp))
                Text("Plays a short tone so you can confirm each earbud is working.", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Left", Modifier.weight(1f)) { Tone.play(true, false) }
                    Pill("Right", Modifier.weight(1f)) { Tone.play(false, true) }
                    Pill("Both", Modifier.weight(1f)) { Tone.play(true, true) }
                }
            }
            var overlayOn by remember { mutableStateOf(canOverlay(ctx)) }
            LaunchedEffect(Unit) { overlayOn = canOverlay(ctx) }
            if (!overlayOn) {
                Panel {
                    Caps("Connect popup")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Show a floating card with your earbuds' photo whenever they connect, instead of a plain notification.",
                        color = Muted, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Pill("Enable floating popup", filled = true) { askOverlay(ctx) }
                }
            }
            val p = Store.p(ctx)
            Panel {
                Caps("Last seen")
                Spacer(Modifier.height(6.dp))
                if (p.getString("lat", null) == null) {
                    Text("Saved automatically when the earbuds disconnect.", color = Muted, fontSize = 13.sp)
                } else {
                    Text(DateFormat.getDateTimeInstance().format(Date(p.getLong("time", 0L))), fontSize = 16.sp)
                    Spacer(Modifier.height(12.dp))
                    Pill("View on map") { go(2) }
                }
            }
        }
    }
}

// ---------------- Music ----------------

@Composable
fun MusicScreen(a: Audio) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        a.load(uris)
    }
    LaunchedEffect(a.playing, a.index) {
        while (a.playing) {
            a.tick()
            delay(500)
        }
    }
    Screen {
        Caps("Music")
        Panel {
            Text(
                if (a.index >= 0) a.tracks[a.index].second else "Nothing playing",
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2
            )
            Text(
                if (a.tracks.isEmpty()) "Choose songs from your phone" else "Track ${a.index + 1} of ${a.tracks.size}",
                color = Muted, fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            Slider(
                value = a.pos.toFloat(),
                onValueChange = { a.seek(it.toInt()) },
                valueRange = 0f..maxOf(a.dur, 1).toFloat(),
                colors = sliderColors()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmt(a.pos), color = Muted, fontSize = 12.sp)
                Text(fmt(a.dur), color = Muted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Pill("Previous") { a.prev() }
                Box(
                    Modifier.size(64.dp).background(Accent, CircleShape).clickable { a.toggle() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.size(24.dp)) {
                        val s = size.width
                        if (!a.playing) {
                            val path = Path()
                            path.moveTo(s * 0.25f, s * 0.1f)
                            path.lineTo(s * 0.25f, s * 0.9f)
                            path.lineTo(s * 0.9f, s * 0.5f)
                            path.close()
                            drawPath(path, Color.Black)
                        } else {
                            drawRect(Color.Black, Offset(s * 0.15f, s * 0.1f), Size(s * 0.25f, s * 0.8f))
                            drawRect(Color.Black, Offset(s * 0.6f, s * 0.1f), Size(s * 0.25f, s * 0.8f))
                        }
                    }
                }
                Pill("Next") { a.next() }
            }
            if (a.err.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(a.err, color = Bad, fontSize = 13.sp)
            }
        }
        Pill("Choose songs", Modifier.fillMaxWidth(), filled = a.tracks.isEmpty()) {
            picker.launch(arrayOf("audio/*"))
        }
        Panel {
            Caps("Equalizer")
            Spacer(Modifier.height(10.dp))
            if (a.levels.isEmpty()) {
                Text("Play a song to use the equalizer.", color = Muted, fontSize = 13.sp)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Flat", Modifier.weight(1f), compact = true) { a.preset { _, _ -> 0 } }
                    Pill("Bass", Modifier.weight(1f), compact = true) {
                        a.preset { i, _ -> if (i == 0) a.maxL else if (i == 1) a.maxL / 2 else 0 }
                    }
                    Pill("Vocal", Modifier.weight(1f), compact = true) {
                        a.preset { i, n -> if (i == n / 2) a.maxL * 2 / 3 else if (i == n / 2 - 1) a.maxL / 3 else 0 }
                    }
                    Pill("Treble", Modifier.weight(1f), compact = true) {
                        a.preset { i, n -> if (i == n - 1) a.maxL else if (i == n - 2) a.maxL / 2 else 0 }
                    }
                }
                Spacer(Modifier.height(6.dp))
                a.levels.forEachIndexed { i, v ->
                    val f = a.freqs.getOrElse(i) { 0 }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (f >= 1000) "${f / 1000} kHz" else "$f Hz",
                            color = Muted, fontSize = 12.sp, modifier = Modifier.width(60.dp)
                        )
                        Slider(
                            value = v.toFloat(),
                            onValueChange = { a.setBand(i, it.toInt()) },
                            valueRange = a.minL.toFloat()..a.maxL.toFloat(),
                            colors = sliderColors()
                        )
                    }
                }
            }
        }
    }
}

// ---------------- Find ----------------

@Composable
fun FindScreen() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf("") }
    val p = Store.p(ctx)
    val name = remember(tick) { p.getString("targetName", null) }
    val lat = remember(tick) { p.getString("lat", null) }
    val lon = remember(tick) { p.getString("lon", null) }
    val time = remember(tick) { p.getLong("time", 0L) }
    val acc = remember(tick) { p.getFloat("acc", 0f) }

    Screen {
        Caps("Find my earbuds")
        if (name == null) {
            Panel { Text("Choose your earbuds on the Device tab first.", color = Muted, fontSize = 14.sp) }
            return@Screen
        }
        Panel {
            Text(name, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            if (lat == null || lon == null) {
                Text(
                    "No location saved yet. One is saved automatically when the earbuds disconnect from this phone.",
                    color = Muted, fontSize = 14.sp
                )
            } else {
                Caps("Last connected here")
                Spacer(Modifier.height(4.dp))
                Text(DateFormat.getDateTimeInstance().format(Date(time)), fontSize = 16.sp)
                Text("Accuracy about ${acc.toInt()} m", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(14.dp))
                Pill("Open in Maps", Modifier.fillMaxWidth(), filled = true) {
                    try {
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(Earbuds)"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (e: Exception) { msg = "No maps app found." }
                }
            }
        }
        Pill("Save my location now", Modifier.fillMaxWidth()) {
            val l = Store.bestLocation(ctx)
            if (l == null) msg = "Couldn\u2019t get a location. Check that location is on and allowed."
            else { Store.saveLoc(ctx, l, "manual"); msg = "Saved your current location."; tick++ }
        }
        Panel {
            Caps("Background location")
            Spacer(Modifier.height(6.dp))
            Text(
                "To save the spot while the app is closed, open the app settings, choose Location, and select \u201CAllow all the time\u201D.",
                color = Muted, fontSize = 13.sp
            )
            Spacer(Modifier.height(12.dp))
            Pill("Open app settings") {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = Muted, fontSize = 13.sp)
    }
}

// ---------------- Device ----------------

@SuppressLint("MissingPermission")
@Composable
fun DeviceScreen(ok: Boolean, ask: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(Store.target(ctx)) }
    var report by remember { mutableStateOf("") }
    var log by remember { mutableStateOf("") }
    val link = remember { Link() }

    Screen {
        Caps("Device")
        if (!ok) {
            Panel {
                Text("Bluetooth permission is needed to list your paired earbuds.", fontSize = 15.sp)
                Spacer(Modifier.height(12.dp))
                Pill("Allow", filled = true, onClick = ask)
            }
            return@Screen
        }
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        val devices = remember(refresh) { adapter?.bondedDevices?.toList() ?: emptyList() }
        val dev = devices.firstOrNull { it.address == selected }
        val shape = RoundedCornerShape(14.dp)

        Panel {
            Text("Paired devices", fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text("Connect your earbuds to the phone, then select them.", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            if (devices.isEmpty()) Text("No paired devices found.", color = Muted, fontSize = 14.sp)
            devices.forEach { d ->
                val sel = d.address == selected
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(shape)
                        .border(1.dp, if (sel) Accent else LineC, shape)
                        .clickable {
                            selected = d.address
                            Store.setTarget(ctx, d.address, d.name ?: "Earbuds")
                            report = ""
                        }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(d.name ?: d.address, fontSize = 15.sp)
                    if (sel) Text("Selected", color = Accent, fontSize = 12.sp)
                }
            }
            Pill("Refresh list", compact = true) { refresh++ }
        }

        if (dev != null) {
            Panel {
                Caps("Services")
                Spacer(Modifier.height(6.dp))
                Text("Lists the Bluetooth services the earbuds offer.", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Pill("Read services") {
                    scope.launch {
                        report = "Reading\u2026"
                        dev.fetchUuidsWithSdp()
                        delay(4000)
                        report = buildInfo(dev)
                    }
                }
                if (report.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    SelectionContainer { Text(report, fontSize = 13.sp) }
                    Spacer(Modifier.height(8.dp))
                    Pill("Copy", compact = true) { copyText(ctx, report) }
                }
            }
            Panel {
                Caps("Serial monitor")
                Spacer(Modifier.height(6.dp))
                Text("Read-only view of data the earbuds send on their serial channel.", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Connect") {
                        try { link.sock?.close() } catch (_: Exception) {}
                        log = "Connecting\u2026"
                        val main = Handler(Looper.getMainLooper())
                        val add = { line: String -> main.post { log = (log + "\n" + line).takeLast(6000) } }
                        val up = AtomicBoolean(false)
                        Thread {
                            try {
                                val sk = dev.createRfcommSocketToServiceRecord(SPP)
                                link.sock = sk
                                Thread {
                                    try { Thread.sleep(15000) } catch (_: Exception) {}
                                    if (!up.get()) {
                                        add("Timed out")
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
                                    val h = hexOf(buf, n)
                                    add("RX " + h + if (h == "00 28 03 00 03 b0 01 00") "  (voice assistant gesture)" else "")
                                }
                                add("Closed")
                            } catch (e: Exception) {
                                add("Error: " + e.message)
                            }
                        }.start()
                    }
                    Pill("Disconnect") { try { link.sock?.close() } catch (_: Exception) {} }
                }
                if (log.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    SelectionContainer { Text(log, fontSize = 13.sp) }
                    Spacer(Modifier.height(8.dp))
                    Pill("Copy log", compact = true) { copyText(ctx, log) }
                }
            }
        }
    }
}
