package com.tomer.draw.utils

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.View

/** Unified ripple, press-scale animation and haptic feedback for all interactive controls. */
object UiFeedback {

    private val RIPPLE_ON_DARK = Color.argb(96, 255, 255, 255)
    private val RIPPLE_ON_LIGHT = Color.argb(46, 37, 99, 235)
    private val PRESSED_ON_DARK = Color.argb(56, 255, 255, 255)
    private val PRESSED_ON_LIGHT = Color.argb(26, 37, 99, 235)

    fun dp(context: Context, value: Float): Float = value * context.resources.displayMetrics.density

    /** Wraps a shape drawable with a native RippleDrawable (API 21+) or pressed state (API < 21). */
    fun rippleWrap(
        context: Context,
        content: Drawable?,
        darkSurface: Boolean = false,
        cornerRadiusDp: Float = 10f,
        oval: Boolean = false
    ): Drawable {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val mask = GradientDrawable().apply {
                if (oval) {
                    shape = GradientDrawable.OVAL
                } else {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(context, cornerRadiusDp)
                }
                setColor(Color.WHITE)
            }
            val rippleColor = if (darkSurface) RIPPLE_ON_DARK else RIPPLE_ON_LIGHT
            return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
        }
        val pressedOverlay = GradientDrawable().apply {
            if (oval) {
                shape = GradientDrawable.OVAL
            } else {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(context, cornerRadiusDp)
            }
            setColor(if (darkSurface) PRESSED_ON_DARK else PRESSED_ON_LIGHT)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressedOverlay)
            if (content != null) {
                addState(intArrayOf(), content)
            }
        }
    }

    /** Triggers crisp tactile + audio feedback on an intentional tap. */
    fun tapFeedback(view: View) {
        view.performHapticFeedback(
            HapticFeedbackConstants.VIRTUAL_KEY,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        )
        view.playSoundEffect(SoundEffectConstants.CLICK)
    }

    /** Attaches responsive press scale animation without consuming click/long-click events. */
    @SuppressLint("ClickableViewAccessibility")
    fun attachPressScale(view: View, scaleDown: Float = 0.90f) {
        view.setOnTouchListener { v, event ->
            if (!v.isEnabled) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate().scaleX(scaleDown).scaleY(scaleDown).setDuration(65L).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                }
            }
            false
        }
    }

    /** Combines press scale animation with haptic feedback and the click handler. */
    fun bindClick(view: View, scaleDown: Float = 0.90f, onClick: (View) -> Unit) {
        attachPressScale(view, scaleDown)
        view.setOnClickListener { v ->
            tapFeedback(v)
            onClick(v)
        }
    }
}
