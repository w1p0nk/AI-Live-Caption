
package com.ailivecaption

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class CaptionOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var captionView: TextView? = null

    override fun onCreate() {
        super.onCreate()

        val channelId = "caption_overlay"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "AI Live Caption",
                NotificationManager.IMPORTANCE_LOW
            )

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }

        val notification = Notification.Builder(this, channelId)
            .setContentTitle("AI Live Caption aktif")
            .setContentText("Subtitle mengambang sedang berjalan")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()

        startForeground(1, notification)

        showOverlay()
    }

    private fun showOverlay() {
        windowManager =
            getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val textView = TextView(this).apply {
            text = "AI LIVE CAPTION\nMenunggu teks subtitle..."
            textSize = 17f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(220, 25, 35, 50))
            setPadding(24, 16, 24, 16)
            gravity = Gravity.CENTER
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            y = 120
        }

        captionView = textView
        windowManager?.addView(textView, params)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        captionView?.let {
            windowManager?.removeView(it)
        }
        captionView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
