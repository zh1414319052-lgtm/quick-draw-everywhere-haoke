package com.tomer.draw.windows

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.preference.PreferenceManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.tomer.draw.R
import com.tomer.draw.gallery.MainActivity
import com.tomer.draw.utils.AppLanguage
import com.tomer.draw.utils.PREFS_KEYS
import com.tomer.draw.utils.canDrawOverlaysCompat

@RequiresApi(Build.VERSION_CODES.N)
class QuickDrawTileService : TileService() {

    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        if (!canDrawOverlaysCompat()) {
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                val pending = PendingIntent.getActivity(this, 88, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            return
        }
        HolderService.start(this, HolderService.ACTION_TOGGLE_CANVAS)
        refreshTile(forceActive = true)
    }

    private fun refreshTile(forceActive: Boolean = false) {
        val tile = qsTile ?: return
        val enabled = forceActive || (canDrawOverlaysCompat()
                && PreferenceManager.getDefaultSharedPreferences(this).getBoolean(PREFS_KEYS.ENABLED.key, false))
        tile.label = getString(R.string.app_name)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
