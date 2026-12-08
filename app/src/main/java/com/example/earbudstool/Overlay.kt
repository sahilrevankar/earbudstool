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
        showCard(name, battery)
        return START_NOT_STICKY
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun showCard(name: String, battery: Int) {
        if (!canOverlay(this)) {
            showQuickConnect(this, name, battery.takeIf { it in 0..100 })
            stopSelf()
            return
        }
        remove()
        val manager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm = manager

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(PanelC.toArgb())
                setStroke(dp(1), LineC.toArgb())
            }
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val img = ImageView(this).apply {
            setImageResource(R.drawable.earbuds_hero)
            layoutParams = LinearLayout.LayoutParams(dp(84), dp(84))
        }
        row.addView(img)

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(14)
            }
        }
        val title = TextView(this).apply {
            text = name
            setTextColor(TextC.toArgb())
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val subtitle = TextView(this).apply {
            text = if (battery in 0..100) "Connected \u00b7 $battery% battery" else "Connected"
            setTextColor(Muted.toArgb())
            textSize = 13f
            setPadding(0, dp(3), 0, 0)
        }
        textCol.addView(title)
        textCol.addView(subtitle)
        row.addView(textCol)
        card.addView(row)

        val button = TextView(this).apply {
            text = "Open controls"
            setTextColor(Color.BLACK)
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(13), 0, dp(13))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Accent.toArgb())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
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
        params.x = dp(14)
        params.y = dp(28)
        val wrapper = LinearLayout(this).apply {
            setPadding(dp(0), 0, dp(14), 0)
            addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        try {
            manager.addView(wrapper, params)
            view = wrapper
            handler.postDelayed({ remove() }, 7000)
        } catch (e: Exception) {
            showQuickConnect(this, name, battery.takeIf { it in 0..100 })
        }
    }

    private fun remove() {
        val v = view ?: return
        try { wm?.removeView(v) } catch (_: Exception) {}
        view = null
    }

    override fun onDestroy() {
        remove()
        super.onDestroy()
    }
}
