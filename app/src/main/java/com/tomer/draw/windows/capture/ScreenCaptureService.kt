package com.tomer.draw.windows.capture

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.tomer.draw.R
import com.tomer.draw.utils.AppLanguage
import com.tomer.draw.windows.HolderService
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Short-lived foreground service (mediaProjection) that grabs a single clean frame
 * of the underlying screen and immediately tears down.
 */
class ScreenCaptureService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        private const val CHANNEL_ID = "screen_capture_once"
        private const val NOTIF_ID = 1483
    }

    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val finished = AtomicBoolean(false)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startCaptureForeground()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP || intent == null) {
            finishWithError()
            return START_NOT_STICKY
        }
        val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        val mergeCurrent = intent.getBooleanExtra(ScreenCaptureActivity.EXTRA_MERGE_CURRENT, true)
        if (code != Activity.RESULT_OK || data == null) {
            finishWithError()
            return START_NOT_STICKY
        }

        // Wait briefly for system consent dialog to fade out cleanly
        handler.postDelayed({ captureSingleFrame(code, data, mergeCurrent) }, 320L)
        return START_NOT_STICKY
    }

    private fun startCaptureForeground() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.capture_screen), NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pencil)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.capturing_screen))
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun captureSingleFrame(resultCode: Int, data: Intent, mergeCurrent: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            finishWithError()
            return
        }
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            val width = metrics.widthPixels.coerceAtLeast(320)
            val height = metrics.heightPixels.coerceAtLeast(320)
            val density = metrics.densityDpi.coerceAtLeast(160)

            val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val mp = mpManager.getMediaProjection(resultCode, data)
            if (mp == null) {
                finishWithError()
                return
            }
            projection = mp
            mp.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    cleanup()
                }
            }, handler)

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            reader.setOnImageAvailableListener({ r ->
                if (!finished.compareAndSet(false, true)) return@setOnImageAvailableListener
                var bitmap: Bitmap? = null
                try {
                    val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                    image.use { img ->
                        val plane = img.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * width
                        val raw = Bitmap.createBitmap(
                            width + rowPadding / pixelStride,
                            height,
                            Bitmap.Config.ARGB_8888
                        )
                        raw.copyPixelsFromBuffer(buffer)
                        bitmap = Bitmap.createBitmap(raw, 0, 0, width, height)
                        raw.recycle()
                    }
                    val outDir = File(cacheDir, "shared_drawings").apply { if (!exists()) mkdirs() }
                    val outFile = File(outDir, "screen_capture_${System.currentTimeMillis()}.png")
                    outFile.outputStream().use { out ->
                        bitmap!!.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    bitmap?.recycle()
                    val uri = FileProvider.getUriForFile(this, "${packageName}.files", outFile)
                    cleanup()
                    HolderService.startScreenCaptured(this, uri, mergeCurrent)
                    stopSelf()
                } catch (e: Exception) {
                    bitmap?.recycle()
                    android.util.Log.e("ScreenCaptureService", "Failed reading screen frame", e)
                    finishWithError()
                }
            }, handler)

            virtualDisplay = mp.createVirtualDisplay(
                "QuickDrawCapture",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )

            // Safety timeout in case system produces no frame
            handler.postDelayed({
                if (finished.compareAndSet(false, true)) {
                    finishWithError()
                }
            }, 4000L)
        } catch (e: Exception) {
            android.util.Log.e("ScreenCaptureService", "Screen capture setup failed", e)
            finishWithError()
        }
    }

    private fun finishWithError() {
        cleanup()
        Toast.makeText(this, R.string.screen_capture_failed, Toast.LENGTH_LONG).show()
        HolderService.start(this, HolderService.ACTION_RESTORE_AFTER_CAPTURE)
        stopSelf()
    }

    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            try { virtualDisplay?.release() } catch (_: Exception) {}
            try { imageReader?.setOnImageAvailableListener(null, null); imageReader?.close() } catch (_: Exception) {}
        }
        virtualDisplay = null
        imageReader = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try { projection?.stop() } catch (_: Exception) {}
        }
        projection = null
    }

    override fun onDestroy() {
        cleanup()
        stopForeground(true)
        super.onDestroy()
    }
}
