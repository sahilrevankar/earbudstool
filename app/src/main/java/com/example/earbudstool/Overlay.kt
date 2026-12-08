package com.example.earbudstool

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat

fun canOverlay(c: Context): Boolean = Settings.canDrawOverlays(c)

fun askOverlay(c: Context) {
    val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.packageName))
    i.flags = Intent.FLAG_ACTIVITY_NEW_TASK
    c.startActivity(i)
}

class OverlayService : Service() {
    private var view: View? = null
    private var wm: WindowManager? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("InflateParams")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val name = intent?.getStringExtra("name") ?: "Earbuds"
        val battery = intent?.getIntExtra("battery", -1) ?: -1
        startAsForeground()
        showCard(name, battery)
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        ensureChannel(this)
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Earbuds connected")
            .setContentText("Showing the connect popup")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID + 1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID + 1, n)
            }
        } catch (_: Exception) {}
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun showCard(name: String, battery: Int) {
        if (!canOverlay(this)) {
            showQuickConnect(this, name, battery.takeIf { it in 0..100 })
            handler.postDelayed({ stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }, 300)
            return
        }
        remove()
        val manager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm = manager

        val handle = View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(3).toFloat()
                setColor(LineC.toArgb())
            }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(22)
            }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(16), dp(28), dp(40))
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(
                    dp(28).toFloat(), dp(28).toFloat(),
                    dp(28).toFloat(), dp(28).toFloat(),
                    0f, 0f,
                    0f, 0f
                )
                setColor(PanelC.toArgb())
            }
        }
        card.addView(handle)

        val title = TextView(this).apply {
            text = name
            setTextColor(TextC.toArgb())
            textSize = 19f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        card.addView(title)

        val subtitle = TextView(this).apply {
            text = if (battery in 0..100) "Connected to this phone · $battery% battery" else "Connected to this phone"
            setTextColor(Muted.toArgb())
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(18))
        }
        card.addView(subtitle)

        val img = ImageView(this).apply {
            setImageResource(R.drawable.earbuds_hero)
            layoutParams = LinearLayout.LayoutParams(dp(190), dp(190)).apply { topMargin = dp(8); bottomMargin = dp(8) }
        }
        card.addView(img)

        val button = TextView(this).apply {
            text = "Open controls"
            setTextColor(Color.BLACK)
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(30), dp(13), dp(30), dp(13))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Accent.toArgb())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(22) }
            setOnClickListener {
                val open = Intent(this@OverlayService, MainActivity::class.java)
                open.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                startActivity(open)
                remove()
            }
        }
        card.addView(button)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_SYSTEM_ALERT

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.BOTTOM
        params.y = 0
        try {
            manager.addView(card, params)
            view = card
            handler.postDelayed({ remove(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }, 7000)
        } catch (e: Exception) {
            showQuickConnect(this, name, battery.takeIf { it in 0..100 })
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun remove() {
        val v = view ?: return
        try { wm?.removeView(v) } catch (_: Exception) {}
        view = null
    }

    override fun onDestroy() {
        remove()
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
        super.onDestroy()
    }
}
