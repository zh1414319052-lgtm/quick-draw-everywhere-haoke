package com.tomer.draw.windows.drawings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.tomer.draw.R
import com.tomer.draw.utils.AppLanguage
import com.tomer.draw.windows.HolderService

class AskPermissionActivity : AppCompatActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (state == null) ActivityCompat.requestPermissions(this,
            arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == 1) {
            if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) HolderService.start(this, HolderService.ACTION_SAVE)
            else Toast.makeText(this, R.string.storage_denied, Toast.LENGTH_LONG).show()
            finish()
        }
    }
}
