package com.bravoaems.comms

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.*
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import kotlin.math.abs

/** Floating BRAVO COMMS bubble shown over other apps while a call is going on ("display over other apps"). */
class OverlayService : Service() {
    companion object {
        fun start(ctx: Context) { val i = Intent(ctx, OverlayService::class.java); if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i) }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, OverlayService::class.java)) }
    }
    private var wm: WindowManager? = null
    private var bubble: View? = null
    private lateinit var timer: TextView
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable { override fun run() { val t = CallManager.talkSeconds(); timer.text = "%d:%02d".format(t / 60, t % 60); h.postDelayed(this, 1000) } }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        val n = Notifications.ongoing(this, CallManager.number)
        if (Build.VERSION.SDK_INT >= 29) startForeground(Notifications.ONGOING_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL) else startForeground(Notifications.ONGOING_ID, n)
        val dp = resources.displayMetrics.density
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val lp = WindowManager.LayoutParams((68 * dp).toInt(), (84 * dp).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
            .apply { gravity = Gravity.TOP or Gravity.START; x = (12 * dp).toInt(); y = (220 * dp).toInt() }
        val root = FrameLayout(this)
        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.bubble); setPadding((8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#0B2545")); setStroke((3 * dp).toInt(), Color.parseColor("#22C55E")) }
        }, FrameLayout.LayoutParams((64 * dp).toInt(), (64 * dp).toInt()))
        timer = TextView(this).apply { setTextColor(Color.WHITE); textSize = 11f; setPadding((6 * dp).toInt(), 0, (6 * dp).toInt(), 0)
            background = GradientDrawable().apply { cornerRadius = 10 * dp; setColor(Color.parseColor("#16A34A")) } }
        root.addView(timer, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        root.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> { val dx = e.rawX - sx; val dy = e.rawY - sy; if (abs(dx) + abs(dy) > 12) moved = true
                    if (moved) { lp.x = ox + dx.toInt(); lp.y = oy + dy.toInt(); wm?.updateViewLayout(root, lp) }; true }
                MotionEvent.ACTION_UP -> { if (!moved) startActivity(Intent(this, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
                else -> false
            }
        }
        bubble = root
        wm?.addView(root, lp)
        h.post(tick)
    }
    override fun onDestroy() { h.removeCallbacks(tick); bubble?.let { wm?.removeView(it) }; bubble = null; super.onDestroy() }
}
