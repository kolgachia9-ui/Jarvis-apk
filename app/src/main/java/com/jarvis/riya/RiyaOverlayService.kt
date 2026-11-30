package com.jarvis.riya

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat

class RiyaOverlayService : Service() {

    private val edgeCycleHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val edgeColors = intArrayOf(
        Color.parseColor("#8CE8FF"),
        Color.parseColor("#C7B8FF"),
        Color.parseColor("#FF9ED2"),
        Color.parseColor("#8CE8FF")
    )
    private var edgeColorIdx = 0
    private val edgeCycleRunnable = object : Runnable {
        override fun run() {
            try {
                val strokePx = (2.5f * resources.displayMetrics.density).toInt()
                val col = edgeColors[edgeColorIdx % edgeColors.size]
                edgeColorIdx++
                (edgeView?.background as? android.graphics.drawable.GradientDrawable)?.setStroke(strokePx, col)
            } catch (_: Exception) {}
            edgeCycleHandler.postDelayed(this, 1400L)
        }
    }


    companion object {
        const val ACTION_WAKE_RIYA = "com.jarvis.riya.ACTION_WAKE_RIYA"
        const val ACTION_HIDE_RIYA = "com.jarvis.riya.ACTION_HIDE_RIYA"
    }

    private var windowManager: WindowManager? = null
    private var edgeView: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { setEdgeVisible(false)
        edgeCycleHandler.removeCallbacks(edgeCycleRunnable)
        edgeCycleHandler.post(edgeCycleRunnable) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        prepareHiddenEdgeOverlay()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_WAKE_RIYA -> showEdgeForWakeWord()
            ACTION_HIDE_RIYA -> setEdgeVisible(false)
            else -> setEdgeVisible(false)
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val channelId = "riya_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Riya Assistant Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Riya Standby")
            .setContentText("Say 'Riya' to activate")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                1,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(1, notification)
        }
    }

    private fun prepareHiddenEdgeOverlay() {
        if (edgeView != null) return
        try {
            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
            val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val edgeDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.TRANSPARENT)
                setStroke(
                    (2f * resources.displayMetrics.density).toInt(),
                    Color.parseColor("#8CE8FF")
                )
            }

            val view = View(this).apply {
                background = edgeDrawable
                visibility = View.GONE
                alpha = 0f
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )

            windowManager?.addView(view, params)
            edgeView = view
        } catch (_: Exception) {
        }
    }

    private fun showEdgeForWakeWord() {
        prepareHiddenEdgeOverlay()
        handler.removeCallbacks(hideRunnable)
        setEdgeVisible(true)
        handler.postDelayed(hideRunnable, 6000L)
    }

    private fun setEdgeVisible(visible: Boolean) {
        edgeView?.let { v ->
            if (visible) {
                v.visibility = View.VISIBLE
                v.animate().alpha(1f).setDuration(220).start()
            } else {
                v.animate().alpha(0f).setDuration(220).withEndAction {
                    v.visibility = View.GONE
                }.start()
            }
        }
    }

    override fun onDestroy() {
        edgeCycleHandler.removeCallbacks(edgeCycleRunnable)
        super.onDestroy()
        handler.removeCallbacks(hideRunnable)
        edgeView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        edgeView = null
    }
}
