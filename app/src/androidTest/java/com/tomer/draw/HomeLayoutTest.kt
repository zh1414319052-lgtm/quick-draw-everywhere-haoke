package com.tomer.draw

import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tomer.draw.gallery.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeLayoutTest {
    @Test fun theServiceSwitchStartsBelowTheToolbar() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val toolbar = activity.findViewById<View>(R.id.main_toolbar)
                val toggle = activity.findViewById<View>(R.id.enable)
                val toolbarLocation = IntArray(2)
                val toggleLocation = IntArray(2)
                toolbar.getLocationOnScreen(toolbarLocation)
                toggle.getLocationOnScreen(toggleLocation)
                assertTrue("The switch must be fully below the app toolbar",
                    toggleLocation[1] >= toolbarLocation[1] + toolbar.height)
                assertTrue("The service switch needs a complete touch target", toggle.height > 0)
            }
        }
    }
}
