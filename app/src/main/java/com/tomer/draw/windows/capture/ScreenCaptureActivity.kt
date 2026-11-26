package com.tomer.draw.windows.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.tomer.draw.R
import com.tomer.draw.utils.AppLanguage
import com.tomer.draw.windows.HolderService

/**
 * Transparent helper Activity that requests one-shot MediaProjection permission
 * only when the user explicitly clicks "Capture Screen".
 */
class ScreenCaptureActivity : Activity() {

    companion object {
        private const val REQUEST_CAPTURE = 9012
        const val EXTRA_MERGE_CURRENT = "merge_current"

        fun launch(context: Context, mergeCurrent: Boolean = true) {
            val intent = Intent(context, ScreenCaptureActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(EXTRA_MERGE_CURRENT, mergeCurrent)
            }
            context.startActivity(intent)
        }
    }

    private var mergeCurrent = true

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mergeCurrent = intent.getBooleanExtra(EXTRA_MERGE_CURRENT, true)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            Toast.makeText(this, R.string.screen_capture_unsupported, Toast.LENGTH_LONG).show()
            HolderService.start(this, HolderService.ACTION_RESTORE_AFTER_CAPTURE)
            finish()
            return
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        try {
            startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.screen_capture_failed, Toast.LENGTH_LONG).show()
            HolderService.start(this, HolderService.ACTION_RESTORE_AFTER_CAPTURE)
            finish()
        }
    }

    @Deprecated("Using framework Activity result for transparent capture flow")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CAPTURE) {
            if (resultCode == RESULT_OK && data != null) {
                val svc = Intent(this, ScreenCaptureService::class.java).apply {
                    putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
                    putExtra(EXTRA_MERGE_CURRENT, mergeCurrent)
                }
                ContextCompat.startForegroundService(this, svc)
            } else {
                HolderService.start(this, HolderService.ACTION_RESTORE_AFTER_CAPTURE)
            }
            finish()
            overridePendingTransition(0, 0)
        }
    }
}
