package com.tomer.draw.utils.helpers

import android.content.Context
import android.graphics.Point
import android.os.Build
import android.view.Display
import android.view.WindowInsets
import android.view.WindowManager

/** Helper for screen dimensions, honoring WindowMetrics insets on Android 11+. */
class DisplaySize(context: Context) {
    private val windowManager: WindowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    @Suppress("DEPRECATION")
    private val display: Display
        get() = windowManager.defaultDisplay

    fun getWidth(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return windowManager.currentWindowMetrics.bounds.width()
        }
        val size = Point()
        @Suppress("DEPRECATION")
        display.getSize(size)
        return size.x
    }

    fun getHeight(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return windowManager.currentWindowMetrics.bounds.height()
        }
        val size = Point()
        @Suppress("DEPRECATION")
        display.getSize(size)
        return size.y
    }

    /** Screen height excluding system bars so floating canvases fill almost the full safe area. */
    fun getUsableHeight(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            return (metrics.bounds.height() - insets.top - insets.bottom).coerceAtLeast(300)
        }
        return getHeight()
    }
}
