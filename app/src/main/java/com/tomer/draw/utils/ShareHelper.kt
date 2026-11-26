package com.tomer.draw.utils

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.tomer.draw.R
import java.io.File

object ShareHelper {

    fun shareImage(context: Context, uri: Uri, mimeType: String = "image/*"): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("drawing", uri)
        }
        val chooser = Intent.createChooser(intent, context.getString(R.string.share))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun shareMultipleImages(context: Context, uris: List<Uri>): Boolean {
        if (uris.isEmpty()) return false
        if (uris.size == 1) return shareImage(context, uris[0])
        val list = ArrayList(uris)
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, list)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val clip = ClipData.newRawUri("drawing", uris[0])
            for (i in 1 until uris.size) {
                clip.addItem(ClipData.Item(uris[i]))
            }
            clipData = clip
        }
        val chooser = Intent.createChooser(intent, context.getString(R.string.share))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun copyImageUriToClipboard(context: Context, uri: Uri): Boolean {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, "QuickDraw", uri))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun writeBitmapToTempShareUri(context: Context, bitmap: Bitmap, format: ExportFormat): Uri {
        val dir = File(context.cacheDir, "shared_drawings").apply { if (!exists()) mkdirs() }
        // Clean older temp share files to avoid cache bloat
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(6)?.forEach { it.delete() }
        val file = File(dir, "quickdraw_${System.currentTimeMillis()}.${format.ext}")
        file.outputStream().use { out ->
            val compress = if (format == ExportFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            bitmap.compress(compress, 100, out)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }
}
