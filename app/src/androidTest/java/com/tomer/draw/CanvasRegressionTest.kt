package com.tomer.draw

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import androidx.test.annotation.UiThreadTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.byox.drawview.enums.BackgroundScale
import com.byox.drawview.enums.BackgroundType
import com.byox.drawview.enums.CanvasTemplate
import com.byox.drawview.enums.DrawingCapture
import com.byox.drawview.enums.DrawingMode
import com.byox.drawview.enums.DrawingTool
import com.byox.drawview.utils.SerializablePaint
import com.byox.drawview.views.DrawView
import com.tomer.draw.drafts.DraftManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CanvasRegressionTest {
    private fun canvas(): DrawView {
        val context = ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().targetContext, R.style.AppTheme)
        val root = LayoutInflater.from(context).inflate(R.layout.quick_draw_view, null)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 500, 700)
        root.viewTreeObserver.dispatchOnGlobalLayout()
        return root.findViewById<DrawView>(R.id.draw_view).apply {
            setBackgroundDrawColor(Color.WHITE)
            setDrawViewBackgroundColor(Color.WHITE)
            drawColor = Color.BLACK
            drawWidth = 12
        }
    }

    private fun stroke(view: DrawView, x: Float = 80f, y: Float = 80f, dxEnd: Float = 30f, dyEnd: Float = 0f) {
        val events = listOf(
            MotionEvent.ACTION_DOWN to Pair(x, y),
            MotionEvent.ACTION_MOVE to Pair(x + dxEnd, y + dyEnd),
            MotionEvent.ACTION_UP to Pair(x + dxEnd, y + dyEnd)
        )
        for ((action, pt) in events) {
            val event = MotionEvent.obtain(0, 20, action, pt.first, pt.second, 0)
            view.onTouch(view, event)
            event.recycle()
        }
    }

    private fun snapshot(view: DrawView) = view.createCapture(DrawingCapture.BITMAP)[0] as Bitmap

    @Test @UiThreadTest fun redoAtBothHistoryBoundariesDoesNotCrash() {
        val view = canvas()
        repeat(5) { assertFalse(view.redo()) }
        stroke(view)
        assertTrue(view.undo())
        assertFalse(view.undo())
        assertTrue(view.redo())
        repeat(5) { assertFalse(view.redo()) }
    }

    @Test @UiThreadTest fun captureRendersTheLatestUndoBeforeAnotherFrame() {
        val view = canvas()
        stroke(view)
        val before = snapshot(view)
        assertNotEquals(Color.WHITE, before.getPixel(90, 80))
        view.undo()
        val after = snapshot(view)
        assertEquals(Color.WHITE, after.getPixel(90, 80))
        assertNotEquals(Color.WHITE, before.getPixel(90, 80))
        before.recycle()
        after.recycle()
    }

    @Test @UiThreadTest fun aNewStrokeAfterUndoReplacesTheRedoBranch() {
        val view = canvas()
        stroke(view)
        stroke(view, 200f)
        view.undo()
        stroke(view, 300f)
        assertFalse(view.canRedo())
        val bitmap = snapshot(view)
        assertEquals(Color.WHITE, bitmap.getPixel(210, 80))
        assertNotEquals(Color.WHITE, bitmap.getPixel(310, 80))
        bitmap.recycle()
    }

    @Test @UiThreadTest fun resizeAllowsDrawingBeyondThePreviousPortraitWidth() {
        val view = canvas()
        stroke(view)
        view.layout(0, 0, 800, 300)
        stroke(view, 700f)
        val bitmap = snapshot(view)
        assertEquals(800, bitmap.width)
        assertEquals(300, bitmap.height)
        assertNotEquals(Color.WHITE, bitmap.getPixel(90, 80))
        assertNotEquals(Color.WHITE, bitmap.getPixel(710, 80))
        bitmap.recycle()
    }

    @Test @UiThreadTest fun aSingleTapIsAnUndoableDot() {
        val view = canvas()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(0, 20, action, 80f, 80f, 0)
            view.onTouch(view, event)
            event.recycle()
        }
        assertTrue(view.canUndo())
        val bitmap = snapshot(view)
        assertNotEquals(Color.WHITE, bitmap.getPixel(80, 80))
        bitmap.recycle()
    }

    @Test @UiThreadTest fun textCanBeAddedAtATapAndThenUndone() {
        val view = canvas()
        view.drawingMode = DrawingMode.TEXT
        view.fontSize = 28f
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(0, 20, action, 80f, 80f, 0)
            view.onTouch(view, event)
            event.recycle()
        }
        view.refreshLastText("QA")
        assertTrue(view.canUndo())
        assertTrue(view.undo())
        assertTrue(view.redo())
        assertFalse(view.redo())
        snapshot(view).recycle()
    }

    @Test @UiThreadTest fun reopeningADecodedImagePreservesItsPixelsAndCallerOwnership() {
        val view = canvas()
        val original = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        original.eraseColor(Color.RED)
        view.setBackgroundImage(original, BackgroundType.BITMAP, BackgroundScale.CENTER_INSIDE)
        assertFalse("The caller still owns the decoded source", original.isRecycled)
        val bitmap = snapshot(view)
        assertEquals(Color.RED, bitmap.getPixel(bitmap.width / 2, bitmap.height / 2))
        bitmap.recycle()
        original.recycle()
    }

    @Test @UiThreadTest fun eraserRemovesStrokesWithoutDamagingBackgroundImage() {
        val view = canvas()
        val bg = Bitmap.createBitmap(500, 700, Bitmap.Config.ARGB_8888)
        bg.eraseColor(Color.BLUE)
        view.setBackgroundImage(bg, BackgroundType.BITMAP, BackgroundScale.FIT_XY)
        bg.recycle()

        view.drawColor = Color.YELLOW
        view.drawWidth = 20
        stroke(view, 100f, 100f, 80f, 0f)
        val drawn = snapshot(view)
        assertEquals(Color.YELLOW, drawn.getPixel(140, 100))
        drawn.recycle()

        view.drawingMode = DrawingMode.ERASER
        view.drawWidth = 36
        stroke(view, 100f, 100f, 80f, 0f)
        val erased = snapshot(view)
        assertEquals("Background image must stay intact under eraser", Color.BLUE, erased.getPixel(140, 100))
        erased.recycle()
    }

    @Test @UiThreadTest fun clearCanvasIsUndoableAndRestoresPreviousStrokes() {
        val view = canvas()
        stroke(view, 120f, 120f, 50f, 0f)
        view.clearCanvasUndoable()
        val cleared = snapshot(view)
        assertEquals(Color.WHITE, cleared.getPixel(140, 120))
        cleared.recycle()

        assertTrue(view.undo())
        val restored = snapshot(view)
        assertNotEquals(Color.WHITE, restored.getPixel(140, 120))
        restored.recycle()
    }

    @Test @UiThreadTest fun filledRectangleArrowHighlighterAndTransparentExportWork() {
        val view = canvas()
        view.setCanvasTemplate(CanvasTemplate.TRANSPARENT)
        view.drawingMode = DrawingMode.DRAW
        view.drawingTool = DrawingTool.RECTANGLE
        view.paintStyle = Paint.Style.FILL
        view.drawColor = Color.RED
        stroke(view, 100f, 100f, 120f, 120f)

        val transparentExport = view.createExportBitmap(true)
        assertEquals(0, Color.alpha(transparentExport.getPixel(10, 10)))
        assertEquals(Color.RED, transparentExport.getPixel(150, 150))
        transparentExport.recycle()

        view.drawingTool = DrawingTool.EYEDROPPER
        var sampled = 0
        view.setOnToolInteractionListener(object : DrawView.OnToolInteractionListener {
            override fun onColorSampled(color: Int, finished: Boolean) {
                if (finished) sampled = color
            }
            override fun onEditTextRequested(move: com.byox.drawview.dictionaries.DrawMove) {}
            override fun onZoomChanged(zoomFactor: Float) {}
        })
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val ev = MotionEvent.obtain(0, 20, action, 150f, 150f, 0)
            view.onTouch(view, ev)
            ev.recycle()
        }
        assertEquals(Color.RED, sampled)
    }

    @Test @UiThreadTest fun draftPersistenceSavesAndRestoresStrokesAndTemplate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val view = canvas()
        view.setCanvasTemplate(CanvasTemplate.DARK_BOARD)
        view.drawColor = Color.GREEN
        stroke(view, 100f, 150f, 60f, 0f)

        val page = DraftManager.createPage(context, CanvasTemplate.DARK_BOARD)
        val strokes = view.captureStrokesSnapshotForDraft()
        DraftManager.savePage(context, page.id, null, null, strokes, CanvasTemplate.DARK_BOARD, view.backgroundColor, 255)
        strokes?.recycle()

        val loaded = DraftManager.loadPage(context, page.id)
        assertNotNull(loaded)
        assertEquals(CanvasTemplate.DARK_BOARD, loaded!!.meta.template)
        assertNotNull(loaded.strokesBitmap)

        val view2 = canvas()
        view2.restoreFromDraft(loaded.bgBitmap, loaded.meta.bgMatrix, loaded.strokesBitmap,
            loaded.meta.template, loaded.meta.bgColor, loaded.meta.bgAlpha)
        loaded.bgBitmap?.recycle()
        loaded.strokesBitmap?.recycle()

        val restored = snapshot(view2)
        assertEquals(Color.GREEN, restored.getPixel(130, 150))
        restored.recycle()
        DraftManager.deletePage(context, page.id)
    }
}
