package com.tomer.draw.gallery

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.tomer.draw.utils.ExportFormat
import java.io.File
import java.io.IOException
import java.util.UUID

/** The stable directory name is part of the original application's storage format. */
object DrawingStore {
    const val DIRECTORY_NAME = "Quick Draw Everywhere"
    private const val RELATIVE_DIRECTORY = "Pictures/$DIRECTORY_NAME/"

    private fun legacyDirectory() = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), DIRECTORY_NAME
    )

    fun list(context: Context): List<Item> {
        val items = mutableListOf<Item>()
        if (Build.VERSION.SDK_INT >= 29) {
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.MIME_TYPE
            )
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Images.Media.RELATIVE_PATH} = ? AND ${MediaStore.Images.Media.IS_PENDING} = 0",
                arrayOf(RELATIVE_DIRECTORY),
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val name = cursor.getString(1) ?: "drawing.jpg"
                    val added = cursor.getLong(2) * 1000
                    val mime = cursor.getString(3) ?: if (name.endsWith(".png", true)) "image/png" else "image/jpeg"
                    items.add(Item(
                        uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                        name = name,
                        modified = added,
                        legacyFile = null,
                        mimeType = mime
                    ))
                }
            }
        }
        legacyDirectory().listFiles()?.filter {
            it.isFile && it.canRead() && it.extension.lowercase() in setOf("jpg", "jpeg", "png")
        }?.forEach { file ->
            if (items.none { it.name == file.name }) {
                val mime = if (file.extension.equals("png", true)) "image/png" else "image/jpeg"
                items.add(Item(
                    uri = FileProvider.getUriForFile(context, context.packageName + ".files", file),
                    name = file.name,
                    modified = file.lastModified(),
                    legacyFile = file,
                    mimeType = mime
                ))
            }
        }
        return items.sortedByDescending { it.modified }
    }

    /** Backwards-compatible default JPEG white-background save (used by existing tests too). */
    fun save(context: Context, source: Bitmap): Item = save(context, source, ExportFormat.JPEG, false)

    fun save(
        context: Context,
        source: Bitmap,
        format: ExportFormat = ExportFormat.JPEG,
        preserveTransparency: Boolean = false
    ): Item {
        val output: Bitmap
        val shouldRecycleOutput: Boolean
        if (format == ExportFormat.PNG && preserveTransparency) {
            output = source
            shouldRecycleOutput = false
        } else {
            output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            Canvas(output).apply {
                drawColor(Color.WHITE)
                drawBitmap(source, 0f, 0f, null)
            }
            shouldRecycleOutput = true
        }
        val name = "drawing-${System.currentTimeMillis()}-${UUID.randomUUID()}.${format.ext}"
        try {
            return if (Build.VERSION.SDK_INT >= 29) saveMedia(context, output, name, format)
            else saveLegacy(context, output, name, format)
        } finally {
            if (shouldRecycleOutput) output.recycle()
        }
    }

    private fun saveMedia(context: Context, bitmap: Bitmap, name: String, format: ExportFormat): Item {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, format.mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, RELATIVE_DIRECTORY)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Could not create image")
        try {
            val stream = resolver.openOutputStream(uri) ?: throw IOException("Could not open image")
            val compressFormat = if (format == ExportFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            stream.use { if (!bitmap.compress(compressFormat, 100, it)) throw IOException("Image write failed") }
            val published = resolver.update(uri, ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }, null, null)
            if (published != 1) throw IOException("Could not publish image")
        } catch (error: Exception) {
            try { resolver.delete(uri, null, null) } catch (cleanup: Exception) { error.addSuppressed(cleanup) }
            throw error
        }
        return Item(uri, name, System.currentTimeMillis(), null, format.mime)
    }

    private fun saveLegacy(context: Context, bitmap: Bitmap, name: String, format: ExportFormat): Item {
        val directory = legacyDirectory()
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Could not create drawing directory")
        val pending = File.createTempFile("drawing-", ".tmp", directory)
        val destination = File(directory, name)
        val compressFormat = if (format == ExportFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        try {
            pending.outputStream().use {
                if (!bitmap.compress(compressFormat, 100, it)) throw IOException("Image write failed")
            }
            if (!pending.renameTo(destination)) throw IOException("Could not finish image")
        } finally {
            if (pending.exists() && !pending.delete()) android.util.Log.w("DrawingStore", "Incomplete image cleanup failed")
        }
        MediaScannerConnection.scanFile(context, arrayOf(destination.path), arrayOf(format.mime), null)
        return Item(
            FileProvider.getUriForFile(context, context.packageName + ".files", destination),
            name,
            destination.lastModified(),
            destination,
            format.mime
        )
    }

    fun rename(context: Context, item: Item, rawNewBaseName: String): Boolean {
        val cleanBase = rawNewBaseName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        if (cleanBase.isEmpty()) return false
        val ext = item.name.substringAfterLast('.', if (item.mimeType == "image/png") "png" else "jpg")
        val targetName = if (cleanBase.endsWith(".$ext", ignoreCase = true)) cleanBase else "$cleanBase.$ext"
        val file = item.legacyFile
        if (file != null) {
            require(file.canonicalFile.parentFile == legacyDirectory().canonicalFile)
            val dest = File(file.parentFile, targetName)
            if (dest.exists()) return false
            val ok = file.renameTo(dest)
            if (ok) MediaScannerConnection.scanFile(context, arrayOf(dest.path), arrayOf(item.mimeType), null)
            return ok
        }
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, targetName)
            }
            context.contentResolver.update(item.uri, values, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun delete(context: Context, item: Item): Boolean {
        val file = item.legacyFile
        if (file != null) {
            require(file.canonicalFile.parentFile == legacyDirectory().canonicalFile)
            return file.delete()
        }
        return context.contentResolver.delete(item.uri, null, null) > 0
    }

    fun readBitmap(context: Context, uri: Uri, width: Int, height: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Unsupported image")
        var sample = 1
        while (bounds.outWidth / sample > width * 2 || bounds.outHeight / sample > height * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Could not decode image")
    }
}
