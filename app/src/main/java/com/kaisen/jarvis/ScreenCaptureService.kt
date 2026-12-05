package com.kaisen.jarvis

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileOutputStream

class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var captureRequestId: String? = null
    private var finishing = false

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_CAPTURE) { stopSelf(); return START_NOT_STICKY }
        captureRequestId = intent.getStringExtra(EXTRA_REQUEST_ID)
        val channel = "jarvis_capture"
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, "JARVIS screen capture", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notification = NotificationCompat.Builder(this, channel)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("JARVIS screen capture")
            .setContentText("Capturing one screenshot at your request")
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7312, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(7312, notification)

        val code = intent.getIntExtra(EXTRA_CODE, 0)
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_DATA)
        if (data == null || code == 0) {
            reportFailure("Screen sharing permission was missing. Please try again.")
            finish()
            return START_NOT_STICKY
        }

        runCatching {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val activeProjection = requireNotNull(manager.getMediaProjection(code, data)) {
                "Android could not start screen sharing."
            }
            projection = activeProjection
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
            val w = metrics.widthPixels.coerceAtLeast(1)
            val h = metrics.heightPixels.coerceAtLeast(1)
            thread = HandlerThread("JarvisCapture").also { it.start() }
            val handler = Handler(thread!!.looper)

            // Android 14+ requires a callback before createVirtualDisplay().
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    reportFailure("Screen sharing ended before JARVIS saved the screenshot.")
                    finish()
                }
            }
            projectionCallback = callback
            activeProjection.registerCallback(callback, handler)

            reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
            reader!!.setOnImageAvailableListener({ source ->
                val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val plane = image.planes[0]
                    val stride = plane.rowStride
                    val pixel = plane.pixelStride
                    val paddedWidth = w + (stride - pixel * w) / pixel
                    val padded = Bitmap.createBitmap(paddedWidth, h, Bitmap.Config.ARGB_8888)
                    padded.copyPixelsFromBuffer(plane.buffer)
                    val bitmap = Bitmap.createBitmap(padded, 0, 0, w, h)
                    padded.recycle()
                    val file = File(filesDir, "jarvis_screen.png")
                    FileOutputStream(file).use {
                        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                            "Could not encode the screenshot."
                        }
                    }
                    bitmap.recycle()
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                        .putString(KEY_LAST_CAPTURE, file.absolutePath)
                        .putLong(KEY_LAST_CAPTURE_TIME, System.currentTimeMillis())
                        .putString(KEY_STATUS, STATUS_COMPLETE)
                        .remove(KEY_ERROR)
                        .apply()
                } catch (_: Exception) {
                    reportFailure("Could not save the screenshot. Please try again.")
                } finally {
                    image.close()
                    finish()
                }
            }, handler)
            handler.postDelayed({
                reportFailure("No screen image arrived. Please try again.")
                finish()
            }, CAPTURE_TIMEOUT_MS)
            display = requireNotNull(activeProjection.createVirtualDisplay(
                "JARVIS-once", w, h, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, handler
            )) { "Android could not create a screen capture display." }
        }.onFailure {
            reportFailure(it.message?.take(200) ?: "Screen capture could not start. Please try again.")
            finish()
        }
        return START_NOT_STICKY
    }

    private fun reportFailure(message: String) {
        val requestId = captureRequestId ?: return
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        if (prefs.getString(KEY_REQUEST_ID, null) == requestId &&
            prefs.getString(KEY_STATUS, null) == STATUS_CAPTURING
        ) {
            prefs.edit().putString(KEY_STATUS, STATUS_FAILED).putString(KEY_ERROR, message).apply()
        }
    }

    private fun finish() {
        if (finishing) return
        finishing = true
        runCatching { display?.release() }
        display = null
        runCatching { reader?.close() }
        reader = null
        thread?.quitSafely()
        thread = null
        val activeProjection = projection
        projection = null
        val callback = projectionCallback
        projectionCallback = null
        if (activeProjection != null && callback != null) {
            runCatching { activeProjection.unregisterCallback(callback) }
        }
        runCatching { activeProjection?.stop() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val ACTION_CAPTURE = "com.kaisen.jarvis.CAPTURE_ONE_SCREEN"
        const val EXTRA_CODE = "result_code"
        const val EXTRA_DATA = "result_data"
        const val EXTRA_REQUEST_ID = "capture_request_id"
        const val PREFS_NAME = "jarvis_screen_control"
        const val KEY_REQUEST_ID = "capture_request_id"
        const val KEY_STATUS = "capture_status"
        const val KEY_ERROR = "capture_error"
        const val KEY_LAST_CAPTURE = "last_capture"
        const val KEY_LAST_CAPTURE_TIME = "last_capture_time"
        const val STATUS_CAPTURING = "capturing"
        const val STATUS_COMPLETE = "complete"
        const val STATUS_FAILED = "failed"
        private const val CAPTURE_TIMEOUT_MS = 15_000L
    }
}
