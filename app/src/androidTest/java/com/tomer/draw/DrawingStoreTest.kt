package com.tomer.draw

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tomer.draw.gallery.DrawingStore
import com.tomer.draw.utils.ExportFormat
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class DrawingStoreTest {
    @Test fun saveIsUniqueListedReadableAndDoesNotMutateTheCanvasSnapshot() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888)
        val first = DrawingStore.save(context, source)
        var second: com.tomer.draw.gallery.Item? = null
        try {
            second = DrawingStore.save(context, source)
            assertNotEquals(first.uri, second.uri)
            assertEquals(Color.TRANSPARENT, source.getPixel(0, 0))
            val loaded = DrawingStore.readBitmap(context, first.uri, 40, 30)
            assertEquals(Color.WHITE, loaded.getPixel(0, 0))
            loaded.recycle()
            assertTrue(DrawingStore.list(context).any { it.uri == first.uri })
        } finally {
            assertTrue(DrawingStore.delete(context, first))
            second?.let { assertTrue(DrawingStore.delete(context, it)) }
            source.recycle()
        }
        assertFalse(DrawingStore.list(context).any { it.uri == first.uri })
    }

    @Test fun transparentPngExportPreservesAlphaAndSupportsRename() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888)
        source.setPixel(10, 10, Color.RED)
        val saved = DrawingStore.save(context, source, ExportFormat.PNG, preserveTransparency = true)
        try {
            assertTrue(saved.isPng)
            val loaded = DrawingStore.readBitmap(context, saved.uri, 40, 30)
            assertEquals(0, Color.alpha(loaded.getPixel(0, 0)))
            assertEquals(Color.RED, loaded.getPixel(10, 10))
            loaded.recycle()
            val renamed = DrawingStore.rename(context, saved, "quickdraw_renamed_${System.nanoTime()}")
            assertTrue(renamed)
        } finally {
            assertTrue(DrawingStore.delete(context, saved))
            source.recycle()
        }
    }

    @Test fun anInvalidImageIsReportedWithoutReplacingTheCurrentCanvas() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "quickdraw-invalid-test-${System.nanoTime()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Quick Draw Everywhere/")
            }
        )!!
        try {
            context.contentResolver.openOutputStream(uri)!!.use { it.write("invalid test image".toByteArray()) }
            assertThrows(IOException::class.java) { DrawingStore.readBitmap(context, uri, 40, 30) }
        } finally {
            assertEquals(1, context.contentResolver.delete(uri, null, null))
        }
    }
}
