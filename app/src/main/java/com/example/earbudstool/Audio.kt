package com.example.earbudstool

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.audiofx.Equalizer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.sin

fun displayName(c: Context, uri: Uri): String {
    try {
        c.contentResolver.query(uri, null, null, null, null)?.use {
            val i = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && it.moveToFirst()) return it.getString(i).substringBeforeLast('.')
        }
    } catch (_: Exception) {}
    return "Track"
}

fun fmt(ms: Int): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

class Audio(private val ctx: Context) {
    var tracks by mutableStateOf(listOf<Pair<Uri, String>>())
    var index by mutableIntStateOf(-1)
    var playing by mutableStateOf(false)
    var pos by mutableIntStateOf(0)
    var dur by mutableIntStateOf(0)
    var levels by mutableStateOf(listOf<Int>())
    var freqs by mutableStateOf(listOf<Int>())
    var minL by mutableIntStateOf(-1500)
    var maxL by mutableIntStateOf(1500)
    var err by mutableStateOf("")
    private var mp: MediaPlayer? = null
    private var eq: Equalizer? = null

    fun load(uris: List<Uri>) {
        if (uris.isEmpty()) return
        tracks = uris.map { it to displayName(ctx, it) }
        play(0)
    }

    private fun free() {
        try { mp?.release() } catch (_: Exception) {}
        try { eq?.release() } catch (_: Exception) {}
        mp = null
        eq = null
    }

    fun play(i: Int) {
        if (i !in tracks.indices) return
        try {
            free()
            val m = MediaPlayer()
            m.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA).build()
            )
            m.setDataSource(ctx, tracks[i].first)
            m.setOnCompletionListener { next() }
            m.prepare()
            val e = Equalizer(0, m.audioSessionId)
            e.enabled = true
            val n = e.numberOfBands.toInt()
            val r = e.bandLevelRange
            minL = r[0].toInt()
            maxL = r[1].toInt()
            freqs = List(n) { e.getCenterFreq(it.toShort()) / 1000 }
            if (levels.size == n) {
                levels.forEachIndexed { b, v -> e.setBandLevel(b.toShort(), v.toShort()) }
            } else {
                levels = List(n) { e.getBandLevel(it.toShort()).toInt() }
            }
            mp = m
            eq = e
            index = i
            dur = m.duration
            pos = 0
            m.start()
            playing = true
            err = ""
        } catch (ex: Exception) {
            err = ex.message ?: "Could not play that file"
            playing = false
        }
    }

    fun toggle() {
        val m = mp ?: return
        if (m.isPlaying) { m.pause(); playing = false } else { m.start(); playing = true }
    }

    fun next() {
        if (index + 1 < tracks.size) play(index + 1) else { playing = false; pos = 0 }
    }

    fun prev() {
        if (pos > 3000 || index <= 0) seek(0) else play(index - 1)
    }

    fun seek(ms: Int) {
        try { mp?.seekTo(ms) } catch (_: Exception) {}
        pos = ms
    }

    fun tick() {
        try { mp?.let { pos = it.currentPosition } } catch (_: Exception) {}
    }

    fun setBand(b: Int, v: Int) {
        levels = levels.toMutableList().also { it[b] = v }
        try { eq?.setBandLevel(b.toShort(), v.toShort()) } catch (_: Exception) {}
    }

    fun preset(f: (Int, Int) -> Int) {
        val n = levels.size
        if (n == 0) return
        levels = List(n) { f(it, n).coerceIn(minL, maxL) }
        levels.forEachIndexed { b, v ->
            try { eq?.setBandLevel(b.toShort(), v.toShort()) } catch (_: Exception) {}
        }
    }

    fun release() {
        free()
        playing = false
    }
}

object Tone {
    fun play(left: Boolean, right: Boolean) {
        Thread {
            try {
                val sr = 44100
                val n = sr * 3 / 2
                val d = ShortArray(n * 2)
                for (i in 0 until n) {
                    val env = minOf(1f, i / 2000f, (n - i) / 2000f)
                    val v = (sin(2 * PI * 440 * i / sr) * 9000 * env).toInt().toShort()
                    if (left) d[2 * i] = v
                    if (right) d[2 * i + 1] = v
                }
                val t = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
                    )
                    .setBufferSizeInBytes(d.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                t.write(d, 0, d.size)
                t.play()
                Thread.sleep(1700)
                t.release()
            } catch (_: Exception) {}
        }.start()
    }
}
