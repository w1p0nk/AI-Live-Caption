package com.ailivecaption

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.*
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import kotlin.concurrent.thread

class CaptionOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var captionView: TextView? = null
    private var projection: MediaProjection? = null
    private var audioRecord: AudioRecord? = null
    private var captureThread: Thread? = null
    private var capturing = false

    override fun onCreate() {
        super.onCreate()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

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
            .setContentText("Menangkap audio internal")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                1,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(1, notification)
        }

        showOverlay("Menyiapkan audio internal...")

        val resultCode = intent?.getIntExtra("resultCode", 0) ?: 0

        @Suppress("DEPRECATION")
        val projectionData =
            intent?.getParcelableExtra<Intent>("projectionData")

        if (resultCode == Activity.RESULT_OK && projectionData != null) {
            startAudioCapture(resultCode, projectionData)
        } else {
            updateOverlay("Izin audio tidak ditemukan.")
        }

        return START_NOT_STICKY
    }

    private fun startAudioCapture(
        resultCode: Int,
        data: Intent
    ) {
        try {
            val manager = getSystemService(
                Context.MEDIA_PROJECTION_SERVICE
            ) as MediaProjectionManager

            projection = manager.getMediaProjection(resultCode, data)

            val mediaProjection = projection ?: return

            mediaProjection.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        stopCapture()
                        stopSelf()
                    }
                },
                Handler(Looper.getMainLooper())
            )

            val config = AudioPlaybackCaptureConfiguration.Builder(
                mediaProjection
            )
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .build()

            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(16000)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build()

            val bufferSize = AudioRecord.getMinBufferSize(
                16000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            if (bufferSize <= 0) {
                updateOverlay("Format audio tidak didukung.")
                stopSelf()
                return
            }

            audioRecord = AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize * 2)
                .setAudioPlaybackCaptureConfig(config)
                .build()

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                updateOverlay("AudioRecord gagal diinisialisasi.")
                stopSelf()
                return
            }

            audioRecord?.startRecording()
            capturing = true

            updateOverlay("MENANGKAP AUDIO INTERNAL")

            captureThread = thread {
                val buffer = ShortArray(bufferSize)
                var lastUpdate = 0L

                while (capturing) {
                    val count = audioRecord?.read(
                        buffer,
                        0,
                        buffer.size
                    ) ?: -1

                    if (count > 0) {
                        val now = System.currentTimeMillis()

                        if (now - lastUpdate > 3000) {
                            android.util.Log.d(
                                "AI_LIVE_CAPTION",
                                "Audio diterima: $count sampel"
                            )
                            lastUpdate = now
                        }
                    }
                }
            }

        } catch (e: Exception) {
            updateOverlay("Gagal menangkap audio: ${e.message}")
            stopSelf()
        }
    }

    private fun showOverlay(message: String) {
        windowManager =
            getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val textView = TextView(this).apply {
            text = "AI LIVE CAPTION\n$message"
            textSize = 16f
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

    private fun updateOverlay(message: String) {
        Handler(Looper.getMainLooper()).post {
            captionView?.text = "AI LIVE CAPTION\n$message"
        }
    }

    private fun stopCapture() {
        capturing = false

        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }

        audioRecord?.release()
        audioRecord = null

        captureThread = null
    }

    override fun onDestroy() {
        stopCapture()

        projection?.stop()
        projection = null

        captionView?.let {
            windowManager?.removeView(it)
        }

        captionView = null

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
