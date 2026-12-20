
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
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.common.model.DownloadConditions
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread

class CaptionOverlayService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var captionView: TextView? = null
    private var projection: MediaProjection? = null
    private var audioRecord: AudioRecord? = null
    private var captureThread: Thread? = null
    private var voskModel: Model? = null
    private var translator: Translator? = null

    @Volatile private var capturing = false
    @Volatile private var latestChinese = ""

    private var latestIndonesian = ""
    private var translatedForChinese = ""

    // Antrean penerjemahan: hanya satu proses aktif.
    private var translationInProgress = false
    private var pendingTranslation = ""

    // Partial translation debounce.
    private var partialTranslationRunnable: Runnable? = null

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
            .setContentText("Mandarin ke Bahasa Indonesia")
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

        showOverlay("Menghubungkan audio...")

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
                mainHandler
            )

            updateOverlay("Menyiapkan mesin Mandarin...")

            thread {
                try {
                    val modelDirectory = File(
                        filesDir,
                        "vosk-model-small-cn-0.22"
                    )

                    if (!File(modelDirectory, "conf/model.conf").exists()) {
                        downloadAndExtractModel(modelDirectory)
                    }

                    voskModel = Model(modelDirectory.absolutePath)

                    mainHandler.post {
                        initializeTranslator(mediaProjection)
                    }

                } catch (e: Exception) {
                    updateOverlay("Gagal menyiapkan model: ${e.message}")
                    stopSelf()
                }
            }

        } catch (e: Exception) {
            updateOverlay("Gagal memulai audio: ${e.message}")
            stopSelf()
        }
    }

    private fun downloadAndExtractModel(destination: File) {
        val zipFile = File(filesDir, "vosk-cn.zip")

        val url = URL(
            "https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip"
        )

        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 30000
        connection.readTimeout = 60000
        connection.instanceFollowRedirects = true

        try {
            connection.connect()

            if (connection.responseCode !in 200..299) {
                throw Exception(
                    "Download model gagal: ${connection.responseCode}"
                )
            }

            connection.inputStream.use { input ->
                FileOutputStream(zipFile).use { output ->
                    input.copyTo(output)
                }
            }

            val extractionDirectory = File(filesDir, "vosk-extract")
            extractionDirectory.deleteRecursively()
            extractionDirectory.mkdirs()

            ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
                var entry = zip.nextEntry

                while (entry != null) {
                    val outputFile = File(extractionDirectory, entry.name)
                    val root = extractionDirectory.canonicalPath +
                        File.separator

                    if (!outputFile.canonicalPath.startsWith(root)) {
                        throw Exception("Arsip model tidak aman")
                    }

                    if (entry.isDirectory) {
                        outputFile.mkdirs()
                    } else {
                        outputFile.parentFile?.mkdirs()

                        FileOutputStream(outputFile).use { output ->
                            zip.copyTo(output)
                        }
                    }

                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            val modelFolder = extractionDirectory.walkTopDown()
                .firstOrNull {
                    it.isDirectory &&
                        File(it, "conf/model.conf").exists()
                } ?: throw Exception("Folder model tidak ditemukan")

            destination.deleteRecursively()
            modelFolder.copyRecursively(destination, overwrite = true)

            zipFile.delete()
            extractionDirectory.deleteRecursively()

        } finally {
            connection.disconnect()
        }
    }

    private fun initializeTranslator(
        mediaProjection: MediaProjection
    ) {
        updateOverlay("Mengunduh penerjemah Indonesia...")

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.CHINESE)
            .setTargetLanguage(TranslateLanguage.INDONESIAN)
            .build()

        translator = Translation.getClient(options)

        translator?.downloadModelIfNeeded(
            DownloadConditions.Builder().build()
        )?.addOnSuccessListener {
            updateOverlay("Siap! Menunggu suara Mandarin...")
            setupAudioRecorder(mediaProjection)
        }?.addOnFailureListener { error ->
            updateOverlay("Gagal mengunduh bahasa: ${error.message}")
            stopSelf()
        }
    }

    private fun setupAudioRecorder(
        mediaProjection: MediaProjection
    ) {
        try {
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
                throw Exception("Format audio tidak didukung")
            }

            audioRecord = AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize * 2)
                .setAudioPlaybackCaptureConfig(config)
                .build()

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                throw Exception("AudioRecord gagal diinisialisasi")
            }

            audioRecord?.startRecording()
            capturing = true

            captureThread = thread {
                processAudio(bufferSize)
            }

        } catch (e: Exception) {
            updateOverlay("Gagal menangkap audio: ${e.message}")
            stopSelf()
        }
    }

    private fun processAudio(bufferSize: Int) {
        val model = voskModel ?: return

        try {
            Recognizer(model, 16000f).use { recognizer ->

                val buffer = ShortArray(bufferSize)

                while (capturing) {
                    val count = audioRecord?.read(
                        buffer,
                        0,
                        buffer.size
                    ) ?: -1

                    if (count > 0) {

                        if (recognizer.acceptWaveForm(buffer, count)) {

                            val result = recognizer.result

                            val text = JSONObject(result)
                                .optString("text", "")

                            if (text.isNotBlank()) {
                                handleChineseText(text)
                            }

                        } else {

                            val partial = JSONObject(
                                recognizer.partialResult
                            ).optString("partial", "")

                            if (partial.isNotBlank()) {
                                handlePartialChinese(partial)
                            }
                        }
                    }
                }

                val finalText = JSONObject(
                    recognizer.finalResult
                ).optString("text", "")

                if (finalText.isNotBlank()) {
                    handleChineseText(finalText)
                }
            }

        } catch (e: Exception) {
            if (capturing) {
                updateOverlay("Kesalahan pengenalan: ${e.message}")
            }
        }
    }

    // Menerima teks sementara dari Vosk.
    private fun handlePartialChinese(chinese: String) {

        latestChinese = chinese

        mainHandler.post {

            renderCaptions()

            partialTranslationRunnable?.let {
                mainHandler.removeCallbacks(it)
            }

            val task = Runnable {

                if (latestChinese == chinese) {
                    enqueueTranslation(chinese)
                }
            }

            partialTranslationRunnable = task

            // Terjemahkan setelah jeda singkat pada teks sementara.
            mainHandler.postDelayed(task, 300)
        }
    }

    // Teks final langsung masuk ke penerjemah.
    private fun handleChineseText(chinese: String) {

        latestChinese = chinese

        mainHandler.post {

            partialTranslationRunnable?.let {
                mainHandler.removeCallbacks(it)
            }

            partialTranslationRunnable = null

            renderCaptions()
            enqueueTranslation(chinese)
        }
    }

    // Antrean hanya menyimpan teks terbaru.
    private fun enqueueTranslation(chinese: String) {

        if (chinese.isBlank()) return

        if (chinese == translatedForChinese) return

        pendingTranslation = chinese

        startNextTranslation()
    }

    private fun startNextTranslation() {

        if (translationInProgress) return

        val text = pendingTranslation

        if (text.isBlank()) return

        pendingTranslation = ""

        val currentTranslator = translator ?: return

        translationInProgress = true

        currentTranslator.translate(text)

            .addOnSuccessListener { translated ->

                if (text == latestChinese) {

                    latestIndonesian = translated
                    translatedForChinese = text

                    renderCaptions()
                }

                translationInProgress = false

                startNextTranslation()
            }

            .addOnFailureListener { error ->

                if (text == latestChinese) {
                    updateOverlay(
                        "中文: $text\n" +
                            "Indonesia: Gagal menerjemahkan"
                    )
                }

                translationInProgress = false

                startNextTranslation()
            }
    }

    // Menampilkan Mandarin dan Indonesia.
    private fun renderCaptions() {

        val chinese = latestChinese

        val indonesian = if (
            chinese.isNotBlank() &&
            translatedForChinese == chinese
        ) {
            latestIndonesian
        } else {
            "Menerjemahkan..."
        }

        updateOverlay(
            "中文: $chinese\nIndonesia: $indonesian"
        )
    }

    private fun showOverlay(message: String) {

        if (captionView != null) {
            updateOverlay(message)
            return
        }

        windowManager =
            getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val textView = TextView(this).apply {

            text = "AI LIVE CAPTION\n$message"
            textSize = 16f

            setTextColor(Color.WHITE)

            setBackgroundColor(
                Color.argb(230, 20, 30, 45)
            )

            setPadding(20, 16, 20, 16)

            gravity = Gravity.START

            maxWidth = resources.displayMetrics.widthPixels -
                dp(32)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {

            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(120)
        }

        // Fitur menggeser overlay.
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f

        textView.setOnTouchListener { _, event ->

            when (event.action) {

                MotionEvent.ACTION_DOWN -> {

                    startX = params.x
                    startY = params.y

                    touchX = event.rawX
                    touchY = event.rawY

                    true
                }

                MotionEvent.ACTION_MOVE -> {

                    params.x = startX +
                        (event.rawX - touchX).toInt()

                    params.y = startY +
                        (event.rawY - touchY).toInt()

                    try {
                        windowManager?.updateViewLayout(
                            textView,
                            params
                        )
                    } catch (_: Exception) {
                    }

                    true
                }

                MotionEvent.ACTION_UP -> true

                else -> false
            }
        }

        captionView = textView

        windowManager?.addView(textView, params)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun updateOverlay(message: String) {

        mainHandler.post {
            captionView?.text = "AI LIVE CAPTION\n$message"
        }
    }

    private fun stopCapture() {

        capturing = false

        partialTranslationRunnable?.let {
            mainHandler.removeCallbacks(it)
        }

        partialTranslationRunnable = null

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

        translator?.close()
        translator = null

        voskModel?.close()
        voskModel = null

        captionView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }

        captionView = null

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
