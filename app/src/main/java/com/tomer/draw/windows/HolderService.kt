package com.tomer.draw.windows

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.preference.PreferenceManager
import android.view.ContextThemeWrapper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.tomer.draw.R
import com.tomer.draw.gallery.MainActivity
import com.tomer.draw.utils.AppLanguage
import com.tomer.draw.utils.DRAWING_SAVED
import com.tomer.draw.utils.PREFS_KEYS
import com.tomer.draw.utils.canDrawOverlaysCompat
import com.tomer.draw.windows.bubble.DraggableView
import com.tomer.draw.windows.capture.ScreenCaptureActivity

class HolderService : Service() {
    private var draggable: DraggableView? = null

    companion object {
        const val ACTION_OPEN = "com.tomer.draw.OPEN"
        const val ACTION_STOP = "com.tomer.draw.STOP"
        const val ACTION_SAVE = "com.tomer.draw.SAVE"
        const val ACTION_TOGGLE_CANVAS = "com.tomer.draw.TOGGLE_CANVAS"
        const val ACTION_OPEN_TRANSPARENT = "com.tomer.draw.OPEN_TRANSPARENT"
        const val ACTION_RELOAD_PREFS = "com.tomer.draw.RELOAD_PREFS"
        const val ACTION_PREPARE_SCREEN_CAPTURE = "com.tomer.draw.PREPARE_SCREEN_CAPTURE"
        const val ACTION_SCREEN_CAPTURED = "com.tomer.draw.SCREEN_CAPTURED"
        const val ACTION_RESTORE_AFTER_CAPTURE = "com.tomer.draw.RESTORE_AFTER_CAPTURE"
        const val CHANNEL = "drawing_service"

        fun start(context: Context, action: String? = null, image: Uri? = null) {
            val intent = Intent(context, HolderService::class.java).setAction(action)
            image?.let { intent.putExtra("drawingUri", it.toString()) }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (error: RuntimeException) {
                android.util.Log.e("HolderService", "Service start denied", error)
                PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(PREFS_KEYS.ENABLED.key, false).apply()
                Toast.makeText(context, R.string.overlay_failed, Toast.LENGTH_LONG).show()
            }
        }

        fun startScreenCaptured(context: Context, uri: Uri, mergeCurrent: Boolean) {
            val intent = Intent(context, HolderService::class.java).apply {
                action = ACTION_SCREEN_CAPTURED
                putExtra("drawingUri", uri.toString())
                putExtra("mergeCurrent", mergeCurrent)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (error: RuntimeException) {
                android.util.Log.e("HolderService", "Screen capture delivery failed", error)
            }
        }
    }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startNotification()
    }

    private fun startNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.enable_the_service), NotificationManager.IMPORTANCE_LOW)
            )
        }
        val immutable = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or immutable)
        val stop = PendingIntent.getService(this, 2, Intent(this, HolderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or immutable)
        val toggle = PendingIntent.getService(this, 4, Intent(this, HolderService::class.java).setAction(ACTION_TOGGLE_CANVAS),
            PendingIntent.FLAG_UPDATE_CURRENT or immutable)
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_pencil)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.service_running))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(R.drawable.ic_pencil, getString(R.string.open_canvas), toggle)
            .addAction(R.drawable.ic_close, getString(R.string.stop), stop)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1482, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1482, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!canDrawOverlaysCompat()) {
            Toast.makeText(this, R.string.error_1_open_draw_over, Toast.LENGTH_LONG).show()
            stopSelf()
            return START_NOT_STICKY
        }
        val action = intent?.action
        if (action == ACTION_STOP) {
            draggable?.requestStop { stopSelf() } ?: stopSelf()
            return START_NOT_STICKY
        }
        if (action == ACTION_RELOAD_PREFS) {
            draggable?.reloadPreferences()
            return START_NOT_STICKY
        }
        try {
            if (draggable == null) {
                draggable = DraggableView(ContextThemeWrapper(this, R.style.AppTheme)).also { it.addToWindow() }
            }
            PreferenceManager.getDefaultSharedPreferences(this).edit().putBoolean(PREFS_KEYS.ENABLED.key, true).apply()
            val image = intent?.getStringExtra("drawingUri")?.let(Uri::parse)
            when (action) {
                ACTION_PREPARE_SCREEN_CAPTURE -> {
                    draggable?.hideTemporarilyForCapture()
                    ScreenCaptureActivity.launch(this, mergeCurrent = true)
                }
                ACTION_SCREEN_CAPTURED -> {
                    val merge = intent.getBooleanExtra("mergeCurrent", true)
                    draggable?.restoreAfterCapture(image, merge)
                }
                ACTION_RESTORE_AFTER_CAPTURE -> {
                    draggable?.restoreAfterCapture(null, true)
                }
                ACTION_TOGGLE_CANVAS -> draggable?.toggleCanvas()
                ACTION_OPEN_TRANSPARENT -> draggable?.openTransparentCanvas()
                ACTION_SAVE -> draggable?.saveCanvas()
                ACTION_OPEN -> {
                    if (image != null) draggable?.loadBitmap(image) else draggable?.openCanvas()
                }
                else -> {
                    if (image != null) draggable?.loadBitmap(image)
                }
            }
            sendBroadcast(Intent(DRAWING_SAVED).setPackage(packageName))
        } catch (error: RuntimeException) {
            android.util.Log.e("HolderService", "Could not display canvas", error)
            Toast.makeText(this, R.string.overlay_failed, Toast.LENGTH_LONG).show()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(configuration: Configuration) {
        super.onConfigurationChanged(configuration)
        draggable?.onDisplayChanged()
    }

    override fun onDestroy() {
        draggable?.dispose()
        draggable = null
        PreferenceManager.getDefaultSharedPreferences(this).edit().putBoolean(PREFS_KEYS.ENABLED.key, false).apply()
        sendBroadcast(Intent(DRAWING_SAVED).setPackage(packageName))
        stopForeground(true)
        super.onDestroy()
    }
}
