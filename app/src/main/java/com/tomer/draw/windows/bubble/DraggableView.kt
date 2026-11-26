package com.tomer.draw.windows.bubble

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import com.tomer.draw.R
import com.tomer.draw.gallery.MainActivity
import com.tomer.draw.utils.AppPrefs
import com.tomer.draw.utils.UiFeedback
import com.tomer.draw.utils.helpers.DisplaySize
import com.tomer.draw.windows.FloatingView
import com.tomer.draw.windows.HolderService
import com.tomer.draw.windows.OnWindowStateChangedListener
import com.tomer.draw.windows.WindowsManager
import com.tomer.draw.windows.drawings.OnDrawingFinished
import com.tomer.draw.windows.drawings.QuickDrawView
import kotlin.math.abs

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class DraggableView(context: Context) : AppCompatImageView(context), FloatingView {
    override var currentX = 0
    override var currentY = (100 * resources.displayMetrics.density).toInt()
    override val listeners = arrayListOf<OnWindowStateChangedListener>()
    private var size = (AppPrefs.getBubbleSizeDp(context) * resources.displayMetrics.density).toInt()
    private val screen = DisplaySize(context)
    private val handler = Handler(Looper.getMainLooper())
    private var edgeAnimation: ValueAnimator? = null
    private val canvas = QuickDrawView(context)
    private var attached = false
    private var downX = 0f
    private var downY = 0f
    private var initialX = 0
    private var initialY = 0
    private var dragging = false
    private var longPressed = false
    private var quickMenuDialog: AlertDialog? = null
    private var tuckedAtEdge = false

    private val longPressRunnable = Runnable {
        if (!dragging && attached) {
            longPressed = true
            showQuickMenu()
        }
    }

    override fun origHeight() = size
    override fun origWidth() = size
    override fun gravity() = Gravity.TOP or Gravity.LEFT

    init {
        contentDescription = context.getString(R.string.open_canvas)
        setImageResource(R.drawable.ic_pencil)
        ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(Color.WHITE))
        background = ContextCompat.getDrawable(context, R.drawable.round)
        applyBubblePadding()
        canvas.onDrawingFinished = object : OnDrawingFinished {
            override fun onDrawingSaved() { canvas.removeFromWindow(); fadeOut() }
            override fun OnDrawingClosed() { canvas.removeFromWindow(); fadeOut() }
            override fun OnDrawingSaveFailed() {}
        }
        setOnClickListener {
            if (tuckedAtEdge) {
                untuckFromEdge()
            }
            if (canvas.isAttached) canvas.removeFromWindow() else openCanvas()
        }
        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    edgeAnimation?.cancel()
                    handler.removeCallbacksAndMessages(null)
                    alpha = 1f
                    translationX = 0f
                    tuckedAtEdge = false
                    animate().scaleX(0.90f).scaleY(0.90f).setDuration(65L).start()
                    downX = event.rawX
                    downY = event.rawY
                    initialX = currentX
                    initialY = currentY
                    dragging = false
                    longPressed = false
                    handler.postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    val slop = ViewConfiguration.get(context).scaledTouchSlop
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) {
                        dragging = true
                        handler.removeCallbacks(longPressRunnable)
                    }
                    if (dragging) {
                        WindowsManager.getInstance(context).updateView(
                            this,
                            (initialX + dx.toInt()).coerceIn(0, (screen.getWidth() - size).coerceAtLeast(0)),
                            (initialY + dy.toInt()).coerceIn(0, (screen.getHeight() - size).coerceAtLeast(0))
                        )
                    }
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                    if (!dragging && !longPressed) {
                        UiFeedback.tapFeedback(this)
                        performClick()
                    }
                    snapToEdge()
                    fadeOut()
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                    fadeOut()
                }
            }
            true
        }
    }

    private fun applyBubblePadding() {
        val p = size / 5
        setPadding(p, p, p, p)
    }

    private fun snapToEdge() {
        val end = if (currentX + size / 2 < screen.getWidth() / 2) 0 else (screen.getWidth() - size).coerceAtLeast(0)
        edgeAnimation = ValueAnimator.ofInt(currentX, end).apply {
            duration = 180
            addUpdateListener {
                if (attached) WindowsManager.getInstance(context).updateView(this@DraggableView, x = it.animatedValue as Int)
            }
            start()
        }
    }

    private fun untuckFromEdge() {
        tuckedAtEdge = false
        animate().translationX(0f).alpha(1f).setDuration(140).start()
    }

    private fun showQuickMenu() {
        quickMenuDialog?.dismiss()
        val options = arrayOf(
            context.getString(R.string.quick_menu_new_blank),
            context.getString(R.string.quick_menu_transparent_board),
            context.getString(R.string.quick_menu_open_gallery),
            context.getString(R.string.stop)
        )
        val dlg = AlertDialog.Builder(context)
            .setTitle(R.string.app_name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { openCanvas(); canvas.startFreshBlankPage() }
                    1 -> { openCanvas(); canvas.enableTransparentModeQuick() }
                    2 -> {
                        canvas.removeFromWindow()
                        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    3 -> HolderService.start(context, HolderService.ACTION_STOP)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dlg.window?.setType(
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        )
        quickMenuDialog = dlg
        dlg.show()
    }

    override fun addToWindow(x: Int, y: Int, onWindowAdded: Runnable?, listener: OnWindowStateChangedListener?) {
        if (attached) return
        WindowsManager.getInstance(context).addView(this)
        attached = true
        fadeOut()
        onWindowAdded?.run()
    }

    override fun removeFromWindow(x: Int, y: Int, onWindowRemoved: Runnable?, listener: OnWindowStateChangedListener?) {
        edgeAnimation?.cancel()
        handler.removeCallbacksAndMessages(null)
        quickMenuDialog?.dismiss()
        if (attached) WindowsManager.getInstance(context).removeView(this)
        attached = false
        onWindowRemoved?.run()
    }

    fun openCanvas() {
        canvas.addToWindow()
        alpha = AppPrefs.getBubbleIdleAlpha(context)
    }

    fun toggleCanvas() {
        if (canvas.isAttached) {
            canvas.persistCurrentDraftAsync()
            canvas.removeFromWindow()
            fadeOut()
        } else {
            openCanvas()
        }
    }

    fun openTransparentCanvas() {
        openCanvas()
        canvas.enableTransparentModeQuick()
    }

    fun hideTemporarilyForCapture() {
        canvas.removeFromWindow()
        visibility = View.INVISIBLE
    }

    fun restoreAfterCapture(capturedUri: Uri?, mergeCurrent: Boolean) {
        visibility = View.VISIBLE
        openCanvas()
        if (capturedUri != null) {
            canvas.applyCapturedScreen(capturedUri, keepStrokes = mergeCurrent)
        }
    }

    fun saveCanvas() = canvas.resumePermissionSave()
    fun loadBitmap(uri: Uri) { openCanvas(); canvas.setImage(uri) }
    fun requestStop(action: () -> Unit) = canvas.requestClose(action)

    fun reloadPreferences() {
        size = (AppPrefs.getBubbleSizeDp(context) * resources.displayMetrics.density).toInt()
        applyBubblePadding()
        canvas.reloadPreferences()
        if (attached) {
            WindowsManager.getInstance(context).updateView(
                this,
                currentX.coerceIn(0, (screen.getWidth() - size).coerceAtLeast(0)),
                currentY.coerceIn(0, (screen.getHeight() - size).coerceAtLeast(0))
            )
            fadeOut()
        }
    }

    fun onDisplayChanged() {
        edgeAnimation?.cancel()
        WindowsManager.getInstance(context).updateView(
            this,
            currentX.coerceIn(0, (screen.getWidth() - size).coerceAtLeast(0)),
            currentY.coerceIn(0, (screen.getHeight() - size).coerceAtLeast(0))
        )
        canvas.onDisplayChanged()
    }

    private fun fadeOut() {
        handler.removeCallbacksAndMessages(null)
        val idleAlpha = AppPrefs.getBubbleIdleAlpha(context)
        val autoHide = AppPrefs.isBubbleAutoHideEdge(context)
        handler.postDelayed({
            if (!attached) return@postDelayed
            val anim = animate().alpha(idleAlpha).setDuration(250)
            if (autoHide && !canvas.isAttached) {
                val onLeft = currentX + size / 2 < screen.getWidth() / 2
                anim.translationX(if (onLeft) -size * 0.45f else size * 0.45f)
                tuckedAtEdge = true
            } else {
                anim.translationX(0f)
                tuckedAtEdge = false
            }
            anim.start()
        }, 2000)
    }

    fun dispose() {
        quickMenuDialog?.dismiss()
        canvas.dispose()
        removeFromWindow()
    }
}
