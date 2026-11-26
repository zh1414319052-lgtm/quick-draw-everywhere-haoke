package com.tomer.draw.windows

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.View
import android.view.WindowManager
import com.tomer.draw.windows.drawings.QuickDrawView

/** A removed view must also leave the registry, before any late animation callback. */
internal class WindowsManager private constructor(context: Context) {
    private val manager = context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val views = mutableMapOf<FloatingView, WindowManager.LayoutParams>()

    fun addView(view: FloatingView) {
        if (views.containsKey(view)) return
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        val flags = if (view is QuickDrawView) WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val params = WindowManager.LayoutParams(view.origWidth(), view.origHeight(), type,
            flags or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        params.gravity = view.gravity()
        params.x = view.currentX
        params.y = view.currentY
        manager.addView(view as View, params)
        views[view] = params
    }

    fun removeView(view: FloatingView) {
        if (views.remove(view) == null) return
        (view as View).animate().cancel()
        manager.removeViewImmediate(view)
    }

    fun updateView(view: FloatingView, x: Int = view.currentX, y: Int = view.currentY) {
        val params = views[view] ?: return
        view.currentX = x
        view.currentY = y
        params.x = x
        params.y = y
        params.width = view.origWidth()
        params.height = view.origHeight()
        params.gravity = view.gravity()
        manager.updateViewLayout(view as View, params)
    }

    companion object {
        private var instance: WindowsManager? = null
        fun getInstance(context: Context): WindowsManager =
            instance ?: WindowsManager(context).also { instance = it }
    }
}
