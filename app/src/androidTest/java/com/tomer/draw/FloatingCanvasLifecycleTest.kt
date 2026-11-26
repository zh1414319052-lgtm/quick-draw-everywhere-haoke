package com.tomer.draw

import android.os.SystemClock
import android.view.ContextThemeWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.michaldrabik.tapbarmenulib.TapBarMenu
import com.tomer.draw.utils.canDrawOverlaysCompat
import com.tomer.draw.windows.drawings.QuickDrawView
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FloatingCanvasLifecycleTest {
    private fun mainThread(action: () -> Unit) {
        var outcome: Result<Unit>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { outcome = runCatching(action) }
        outcome!!.getOrThrow()
    }

    @Test fun aMenuAnimationCanBeInterruptedByMinimizingAndReopeningTheCanvas() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue("This physical-device test needs the user-authorized overlay permission", context.canDrawOverlaysCompat())
        lateinit var canvas: QuickDrawView
        mainThread { canvas = QuickDrawView(ContextThemeWrapper(context, R.style.AppTheme)); canvas.addToWindow() }
        try {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            repeat(3) {
                mainThread {
                    val menu = canvas.findViewById<TapBarMenu>(R.id.tapBarMenu)
                    menu.open()
                    menu.close()
                    canvas.removeFromWindow()
                    canvas.addToWindow()
                    menu.open()
                }
                SystemClock.sleep(350)
            }
            mainThread { assertTrue(canvas.isAttached) }
        } finally {
            mainThread { canvas.dispose() }
        }
    }
}
