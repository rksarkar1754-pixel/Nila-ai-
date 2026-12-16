package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import com.example.MainActivity
import com.example.R
import kotlin.math.abs

class NilaOverlayService : Service() {

    companion object {
        fun startIfAllowed(context: Context) {
            if (!Settings.canDrawOverlays(context)) {
                DiagnosticLogBus.log("OverlayService", "Overlay permission missing; cannot show floating bubble", isError = true)
                return
            }
            context.startService(Intent(context, NilaOverlayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NilaOverlayService::class.java))
        }
    }

    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showBubble()
    }

    private fun showBubble() {
        val density = resources.displayMetrics.density
        val sizePx = (58 * density).toInt()
        val padPx = (12 * density).toInt()

        val orb = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher_round)
            setPadding(padPx, padPx, padPx, padPx)
            contentDescription = "Nila Floating Voice Assistant"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E60B1526"))
                setStroke((2 * density).toInt(), Color.parseColor("#28E5FF"))
            }
            elevation = 12 * density
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).toInt()
            y = (240 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        orb.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager?.updateViewLayout(orb, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val launchIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra("trigger_listen", true)
                        }
                        startActivity(launchIntent)
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = orb
        windowManager?.addView(orb, params)
        DiagnosticLogBus.log("OverlayService", "Floating Nila assistant bubble displayed")
    }

    override fun onDestroy() {
        bubbleView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        bubbleView = null
        super.onDestroy()
    }
}
