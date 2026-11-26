package com.tomer.draw.windows.drawings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.widget.ImageViewCompat
import com.byox.drawview.dictionaries.DrawMove
import com.byox.drawview.enums.BackgroundScale
import com.byox.drawview.enums.BackgroundType
import com.byox.drawview.enums.CanvasTemplate
import com.byox.drawview.enums.DrawingMode
import com.byox.drawview.enums.DrawingTool
import com.byox.drawview.utils.SerializablePaint
import com.byox.drawview.views.DrawView
import com.michaldrabik.tapbarmenulib.TapBarMenu
import com.tomer.draw.R
import com.tomer.draw.drafts.DraftManager
import com.tomer.draw.drafts.DraftPageMeta
import com.tomer.draw.gallery.DrawingStore
import com.tomer.draw.gallery.Item
import com.tomer.draw.gallery.MainActivity
import com.tomer.draw.utils.AppPrefs
import com.tomer.draw.utils.DRAWING_SAVED
import com.tomer.draw.utils.ExportFormat
import com.tomer.draw.utils.ShareHelper
import com.tomer.draw.utils.UiFeedback
import com.tomer.draw.utils.hasPermissions
import com.tomer.draw.utils.helpers.DisplaySize
import com.tomer.draw.windows.FloatingView
import com.tomer.draw.windows.HolderService
import com.tomer.draw.windows.OnWindowStateChangedListener
import com.tomer.draw.windows.WindowsManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class QuickDrawView(context: Context) : FrameLayout(context), FloatingView {
    override var currentX = 0
    override var currentY = 0
    override val listeners = arrayListOf<OnWindowStateChangedListener>()
    private val display = DisplaySize(context)
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()

    private val drawing: DrawView
    private val tools: TapBarMenu
    private val canvasFrame: FrameLayout
    private val panelScroll: ScrollView
    private val panelContainer: FrameLayout
    private val modeHintBanner: TextView
    private val zoomResetChip: TextView
    private val cropActionBar: View
    private val pageIndicator: TextView

    private var fullScreen = false
    var isAttached = false
        private set
    private var disposed = false
    private var busy = false
    private var changes = 0L
    private var savedChanges = 0L
    private var dialog: AlertDialog? = null

    private var penWidth = 8
    private var eraserWidth = 28
    private var textSizeSp = 20
    private var textBgColor = 0
    private var activePanel: String? = null
    private var toolBeforeEyedropper = DrawingTool.PEN
    private var exportFormat: ExportFormat = AppPrefs.getDefaultExportFormat(context)
    private var savedOpaqueAlpha = 255
    private var draftLoadedOnce = false

    private var pages: List<DraftPageMeta> = emptyList()
    private var currentPageId: String = ""
    private val autoSaveDraftRunnable = Runnable { persistCurrentDraftAsync() }

    private var permissionSaveAction: (() -> Unit)? = null
    private var permissionHideAfter = true
    var onDrawingFinished: OnDrawingFinished? = null

    override fun origHeight() = if (fullScreen) {
        WindowManager.LayoutParams.MATCH_PARENT
    } else {
        (display.getUsableHeight() * 0.94f).toInt()
    }
    override fun origWidth() = WindowManager.LayoutParams.MATCH_PARENT
    override fun gravity() = Gravity.CENTER
    private fun button(id: Int): AppCompatImageView = findViewById(id)

    init {
        LayoutInflater.from(context).inflate(R.layout.quick_draw_view, this)
        drawing = findViewById(R.id.draw_view)
        tools = findViewById(R.id.tapBarMenu)
        canvasFrame = findViewById(R.id.canvas_frame)
        panelScroll = findViewById(R.id.tool_panel_scroll)
        panelContainer = findViewById(R.id.tool_panel_container)
        modeHintBanner = findViewById(R.id.mode_hint_banner)
        zoomResetChip = findViewById(R.id.zoom_reset_chip)
        cropActionBar = findViewById(R.id.crop_action_bar)
        pageIndicator = findViewById(R.id.page_indicator)

        // Noto Sans SC (SIL OFL 1.1, commercial-use compliant)
        drawing.setBackgroundDrawColor(Color.WHITE)
        drawing.setDrawViewBackgroundColor(Color.WHITE)
        drawing.setCanvasTemplate(CanvasTemplate.BLANK)
        drawing.setCanvasBackgroundAlpha(255)
        drawing.drawColor = Color.BLACK
        drawing.drawWidth = penWidth
        drawing.setLineCap(Paint.Cap.ROUND)
        drawing.fontSize = textSizeSp * resources.displayMetrics.scaledDensity
        drawing.fontFamily = ResourcesCompat.getFont(context, R.font.noto_sans_sc)
        drawing.isStylusOnly = AppPrefs.isStylusOnly(context)
        drawing.isPressureEnabled = AppPrefs.isPressureEnabled(context)

        // Window controls with tactile + press-scale + ripple feedback
        UiFeedback.bindClick(button(R.id.cancel)) {
            closePanel()
            requestClose { onDrawingFinished?.OnDrawingClosed() }
        }
        UiFeedback.bindClick(button(R.id.minimize)) {
            if (!busy) {
                closePanel()
                persistCurrentDraftAsync()
                onDrawingFinished?.OnDrawingClosed()
            }
        }
        UiFeedback.bindClick(button(R.id.maximize)) {
            fullScreen = !fullScreen
            onDisplayChanged()
            updateToolState()
            showHint(if (fullScreen) R.string.canvas_maximized else R.string.canvas_restored, 1400L)
        }

        // Top toolbar actions
        UiFeedback.bindClick(pageIndicator) { closePanel(); showDraftPagesDialog() }
        UiFeedback.bindClick(button(R.id.transparent_toggle)) { toggleTransparentOverlay() }
        UiFeedback.bindClick(button(R.id.undo)) {
            if (drawing.undo()) {
                changes++
                scheduleDraftAutoSave()
            }
            refreshHistory()
        }
        UiFeedback.bindClick(button(R.id.redo)) {
            if (drawing.redo()) {
                changes++
                scheduleDraftAutoSave()
            }
            refreshHistory()
        }
        UiFeedback.bindClick(button(R.id.clear_canvas)) {
            closePanel()
            drawing.clearCanvasUndoable()
            changes++
            scheduleDraftAutoSave()
            refreshHistory()
            showHint(R.string.canvas_cleared_undoable, 2200L)
        }
        UiFeedback.bindClick(button(R.id.share)) { closePanel(); shareOrCopyCurrentCanvas() }
        UiFeedback.bindClick(button(R.id.save)) { closePanel(); save() }

        // Zoom reset & crop bar
        UiFeedback.bindClick(zoomResetChip) { drawing.resetZoom() }
        UiFeedback.bindClick(modeHintBanner) { modeHintBanner.visibility = View.GONE }
        UiFeedback.bindClick(findViewById(R.id.crop_cancel)) {
            drawing.cancelCropMode()
            cropActionBar.visibility = View.GONE
            updateToolState()
        }
        UiFeedback.bindClick(findViewById(R.id.crop_apply)) {
            if (drawing.applyCrop()) {
                changes++
                scheduleDraftAutoSave()
                refreshHistory()
            }
            cropActionBar.visibility = View.GONE
            updateToolState()
        }

        // Bottom TapBarMenu tools
        UiFeedback.bindClick(button(R.id.color_pick)) { togglePanel("color") }
        UiFeedback.bindClick(button(R.id.shapes_pick)) { togglePanel("brushes") }
        UiFeedback.bindClick(button(R.id.eraser)) {
            closePanel()
            if (drawing.drawingMode == DrawingMode.ERASER) {
                drawing.drawingMode = DrawingMode.DRAW
                drawing.drawWidth = penWidth
                showHint(toolLabelRes(drawing.drawingTool), 1300L)
            } else {
                drawing.drawingMode = DrawingMode.ERASER
                drawing.drawWidth = eraserWidth
                showHint(R.string.tool_eraser_active, 1300L)
            }
            updateToolState()
        }
        UiFeedback.bindClick(button(R.id.add_text)) {
            closePanel()
            drawing.drawingMode = DrawingMode.TEXT
            updateToolState()
            showHint(R.string.tap_or_drag_text, 3000L)
        }
        UiFeedback.bindClick(button(R.id.canvas_settings)) { togglePanel("canvas") }
        UiFeedback.bindClick(button(R.id.gallery)) {
            closePanel()
            persistCurrentDraftAsync()
            removeFromWindow()
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        tools.setOnClickListener {
            closePanel()
            tools.toggle()
        }

        drawing.setOnDrawViewListener(object : DrawView.OnDrawViewListener {
            override fun onStartDrawing() {
                closePanel()
            }

            override fun onEndDrawing() {
                if (drawing.drawingMode != DrawingMode.TEXT) {
                    changes++
                    scheduleDraftAutoSave()
                }
                refreshHistory()
            }

            override fun onClearDrawing() { refreshHistory() }
            override fun onRequestText() { showTextEditorDialog(null) }
            override fun onAllMovesPainted() {}
        })

        drawing.setOnToolInteractionListener(object : DrawView.OnToolInteractionListener {
            override fun onColorSampled(color: Int, finished: Boolean) {
                if (finished) {
                    applyPenColor(color)
                    drawing.drawingTool = toolBeforeEyedropper
                    drawing.drawingMode = DrawingMode.DRAW
                    modeHintBanner.visibility = View.GONE
                    updateToolState()
                    toast(R.string.color_picked)
                }
            }

            override fun onEditTextRequested(move: DrawMove) {
                showTextEditorDialog(move)
            }

            override fun onZoomChanged(zoomFactor: Float) {
                if (zoomFactor > 1.03f) {
                    zoomResetChip.text = String.format(Locale.US, "%.1fx ↺", zoomFactor)
                    zoomResetChip.visibility = View.VISIBLE
                } else {
                    zoomResetChip.visibility = View.GONE
                }
            }
        })

        initDraftPages()
        updateToolState()
        refreshHistory()
    }

    private fun initDraftPages() {
        pages = DraftManager.listPages(context)
        val stored = AppPrefs.getCurrentPageId(context)
        currentPageId = pages.firstOrNull { it.id == stored }?.id ?: pages.first().id
        AppPrefs.setCurrentPageId(context, currentPageId)
        updatePageIndicator()
    }

    private fun updatePageIndicator() {
        val idx = pages.indexOfFirst { it.id == currentPageId }.coerceAtLeast(0)
        pageIndicator.text = "${idx + 1}/${pages.size.coerceAtLeast(1)}"
    }

    fun restoreDraftIfNeeded() {
        if (draftLoadedOnce || disposed) return
        draftLoadedOnce = true
        val pageId = currentPageId
        worker.execute {
            val loaded = runCatching { DraftManager.loadPage(context, pageId) }.getOrNull()
            handler.post {
                if (disposed || loaded == null) {
                    loaded?.bgBitmap?.recycle()
                    loaded?.strokesBitmap?.recycle()
                    return@post
                }
                if (loaded.bgBitmap != null || loaded.strokesBitmap != null
                    || loaded.meta.template != CanvasTemplate.BLANK || loaded.meta.bgAlpha != 255
                ) {
                    drawing.restoreFromDraft(
                        loaded.bgBitmap,
                        loaded.meta.bgMatrix,
                        loaded.strokesBitmap,
                        loaded.meta.template,
                        loaded.meta.bgColor,
                        loaded.meta.bgAlpha
                    )
                    updateCanvasTransparencyChrome()
                    updateToolState()
                    refreshHistory()
                }
                loaded.bgBitmap?.recycle()
                loaded.strokesBitmap?.recycle()
            }
        }
    }

    fun enableTransparentModeQuick() {
        if (drawing.canvasBackgroundAlpha > 40) {
            savedOpaqueAlpha = drawing.canvasBackgroundAlpha
            drawing.setCanvasBackgroundAlpha(0)
            updateCanvasTransparencyChrome()
            showHint(R.string.transparent_overlay_active)
            scheduleDraftAutoSave()
        }
    }

    fun startFreshBlankPage() {
        closePanel()
        persistCurrentDraftAsync()
        val newPage = DraftManager.createPage(context)
        pages = DraftManager.listPages(context)
        currentPageId = newPage.id
        AppPrefs.setCurrentPageId(context, currentPageId)
        drawing.restartDrawing()
        drawing.setCanvasTemplate(CanvasTemplate.BLANK)
        drawing.setCanvasBackgroundAlpha(255)
        changes = 0
        savedChanges = 0
        updateCanvasTransparencyChrome()
        updatePageIndicator()
        updateToolState()
        refreshHistory()
    }

    fun reloadPreferences() {
        drawing.isStylusOnly = AppPrefs.isStylusOnly(context)
        drawing.isPressureEnabled = AppPrefs.isPressureEnabled(context)
        exportFormat = AppPrefs.getDefaultExportFormat(context)
    }

    private fun toggleTransparentOverlay() {
        if (drawing.canvasBackgroundAlpha == 0) {
            drawing.setCanvasBackgroundAlpha(savedOpaqueAlpha.coerceAtLeast(180))
            modeHintBanner.visibility = View.GONE
        } else {
            savedOpaqueAlpha = drawing.canvasBackgroundAlpha
            drawing.setCanvasBackgroundAlpha(0)
            showHint(R.string.transparent_overlay_active)
        }
        updateCanvasTransparencyChrome()
        scheduleDraftAutoSave()
    }

    private fun updateCanvasTransparencyChrome() {
        val transparent = drawing.canvasBackgroundAlpha < 255 || drawing.canvasTemplate == CanvasTemplate.TRANSPARENT
        val seeThrough = drawing.canvasBackgroundAlpha == 0
        val eyeBtn = button(R.id.transparent_toggle)
        eyeBtn.alpha = if (seeThrough) 1f else 0.78f
        eyeBtn.setBackgroundResource(if (seeThrough) R.drawable.bg_toolbar_accent_circle else R.drawable.bg_toolbar_btn)
        if (drawing.canvasBackgroundAlpha < 255) {
            canvasFrame.background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke((2 * resources.displayMetrics.density).toInt(), Color.argb(200, 37, 99, 235))
            }
        } else {
            canvasFrame.background = null
        }
        if (transparent && drawing.canvasTemplate == CanvasTemplate.TRANSPARENT) {
            exportFormat = ExportFormat.PNG
        }
    }

    private fun toolLabelRes(tool: DrawingTool): Int = when (tool) {
        DrawingTool.PEN -> R.string.tool_pen
        DrawingTool.HIGHLIGHTER -> R.string.tool_highlighter
        DrawingTool.LINE -> R.string.tool_line
        DrawingTool.ARROW -> R.string.tool_arrow
        DrawingTool.RECTANGLE -> R.string.tool_rectangle
        DrawingTool.CIRCLE -> R.string.tool_circle
        DrawingTool.ELLIPSE -> R.string.tool_ellipse
        DrawingTool.MOSAIC -> R.string.tool_mosaic
        DrawingTool.EYEDROPPER -> R.string.tool_eyedropper
    }

    private fun showHint(textRes: Int, durationMs: Long = 3000L) {
        modeHintBanner.setText(textRes)
        modeHintBanner.visibility = View.VISIBLE
        handler.removeCallbacks(hideHintRunnable)
        handler.postDelayed(hideHintRunnable, durationMs)
    }

    private val hideHintRunnable = Runnable { modeHintBanner.visibility = View.GONE }

    private fun togglePanel(name: String) {
        if (activePanel == name && panelScroll.visibility == View.VISIBLE) {
            closePanel()
            return
        }
        activePanel = name
        panelContainer.removeAllViews()
        val content: View = when (name) {
            "color" -> ToolPanels.buildColorWidthPanel(
                context = context,
                drawing = drawing,
                penWidth = penWidth,
                eraserWidth = eraserWidth,
                onColorSelected = { color ->
                    applyPenColor(color)
                    if (drawing.drawingMode == DrawingMode.ERASER) {
                        drawing.drawingMode = DrawingMode.DRAW
                        drawing.drawWidth = penWidth
                    }
                    updateToolState()
                },
                onWidthChanged = { w ->
                    if (drawing.drawingMode == DrawingMode.ERASER) eraserWidth = w else penWidth = w
                    drawing.drawWidth = w
                },
                onAlphaChanged = { a -> drawing.drawAlpha = a },
                onClose = { closePanel() }
            )
            "brushes" -> ToolPanels.buildBrushesPanel(
                context = context,
                drawing = drawing,
                onToolSelected = { tool ->
                    if (tool == DrawingTool.EYEDROPPER) {
                        if (drawing.drawingTool != DrawingTool.EYEDROPPER) {
                            toolBeforeEyedropper = drawing.drawingTool
                        }
                        showHint(R.string.eyedropper_hint, 3000L)
                    } else {
                        showHint(toolLabelRes(tool), 1300L)
                    }
                    drawing.drawingMode = DrawingMode.DRAW
                    drawing.drawingTool = tool
                    drawing.drawWidth = penWidth
                    updateToolState()
                },
                onFilledChanged = { filled ->
                    drawing.paintStyle = if (filled) Paint.Style.FILL else Paint.Style.STROKE
                },
                onDashedChanged = { dashed -> drawing.isDashed = dashed },
                onMosaicSizeChanged = { size -> drawing.mosaicBlockSize = size },
                onClose = { closePanel() }
            )
            else -> ToolPanels.buildCanvasOptionsPanel(
                context = context,
                drawing = drawing,
                exportFormat = exportFormat,
                onCanvasAlphaChanged = { alpha ->
                    drawing.setCanvasBackgroundAlpha(alpha)
                    updateCanvasTransparencyChrome()
                    scheduleDraftAutoSave()
                },
                onTemplateSelected = { tpl ->
                    drawing.setCanvasTemplate(tpl)
                    if (tpl != CanvasTemplate.TRANSPARENT && drawing.canvasBackgroundAlpha == 0) {
                        drawing.setCanvasBackgroundAlpha(savedOpaqueAlpha.coerceAtLeast(255))
                        modeHintBanner.visibility = View.GONE
                    }
                    if (tpl == CanvasTemplate.DARK_BOARD && drawing.drawColor == Color.BLACK) {
                        applyPenColor(Color.WHITE)
                    } else if (tpl != CanvasTemplate.DARK_BOARD && drawing.drawColor == Color.WHITE) {
                        applyPenColor(Color.BLACK)
                    }
                    if (tpl == CanvasTemplate.TRANSPARENT) {
                        exportFormat = ExportFormat.PNG
                    }
                    updateCanvasTransparencyChrome()
                    updateToolState()
                    scheduleDraftAutoSave()
                },
                onCaptureScreen = { requestScreenCapture() },
                onRotate90 = {
                    if (drawing.rotateCanvas90()) {
                        changes++
                        scheduleDraftAutoSave()
                        refreshHistory()
                        showHint(R.string.rotated_90_done, 1400L)
                    }
                },
                onEnterCrop = {
                    drawing.enterCropMode()
                    cropActionBar.visibility = View.VISIBLE
                    showHint(R.string.crop_hint)
                    updateToolState()
                },
                onCopyClipboard = { copyCurrentCanvasToClipboard() },
                onExportFormatChanged = { fmt ->
                    exportFormat = fmt
                    AppPrefs.setDefaultExportFormat(context, fmt)
                    toast(if (fmt == ExportFormat.PNG) R.string.export_png_selected else R.string.export_jpg_selected)
                },
                onStylusOnlyChanged = { enabled ->
                    drawing.isStylusOnly = enabled
                    AppPrefs.setStylusOnly(context, enabled)
                },
                onPressureChanged = { enabled ->
                    drawing.isPressureEnabled = enabled
                    AppPrefs.setPressureEnabled(context, enabled)
                },
                onClose = { closePanel() }
            )
        }
        panelContainer.addView(content)
        val maxH = (display.getHeight() * 0.54f).toInt().coerceAtLeast(280)
        panelScroll.layoutParams = (panelScroll.layoutParams as FrameLayout.LayoutParams).apply {
            height = ViewGroup.LayoutParams.WRAP_CONTENT
        }
        panelScroll.visibility = View.VISIBLE
        updateToolState()
        panelScroll.post {
            if (panelScroll.height > maxH) {
                panelScroll.layoutParams = (panelScroll.layoutParams as FrameLayout.LayoutParams).apply {
                    height = maxH
                }
            }
        }
    }

    private fun closePanel() {
        if (activePanel == null && panelScroll.visibility != View.VISIBLE) return
        activePanel = null
        panelScroll.visibility = View.GONE
        updateToolState()
    }

    private fun applyPenColor(color: Int) {
        drawing.drawColor = color
        AppPrefs.pushRecentColor(context, color)
        updateToolState()
    }

    private fun requestScreenCapture() {
        persistCurrentDraftAsync()
        HolderService.start(context, HolderService.ACTION_PREPARE_SCREEN_CAPTURE)
    }

    fun applyCapturedScreen(uri: Uri, keepStrokes: Boolean) {
        setBusy(true)
        worker.execute {
            val result = runCatching { DrawingStore.readBitmap(context, uri, display.getWidth(), display.getHeight()) }
            handler.post {
                if (disposed) {
                    result.getOrNull()?.recycle()
                    return@post
                }
                setBusy(false)
                result.onSuccess { bitmap ->
                    if (!keepStrokes) {
                        drawing.restartDrawing()
                    }
                    drawing.setCanvasBackgroundAlpha(255)
                    drawing.setBackgroundImage(bitmap, BackgroundType.BITMAP, BackgroundScale.CENTER_INSIDE)
                    if (!bitmap.isRecycled) bitmap.recycle()
                    changes++
                    updateCanvasTransparencyChrome()
                    scheduleDraftAutoSave()
                    refreshHistory()
                    toast(R.string.screen_captured_ready)
                }.onFailure {
                    toast(R.string.screen_capture_failed)
                }
            }
        }
    }

    private fun showDraftPagesDialog() {
        pages = DraftManager.listPages(context)
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        val labels = pages.mapIndexed { idx, meta ->
            val currentMark = if (meta.id == currentPageId) " ★" else ""
            "${context.getString(R.string.draft_page_label, idx + 1)}  (${fmt.format(Date(meta.updatedAt))})$currentMark"
        }.toTypedArray()

        showDialog(AlertDialog.Builder(context)
            .setTitle(R.string.draft_pages)
            .setItems(labels) { _, which ->
                val target = pages[which]
                if (target.id != currentPageId) {
                    switchToDraftPage(target.id)
                }
            }
            .setPositiveButton(R.string.new_draft_page) { _, _ -> startFreshBlankPage() }
            .setNeutralButton(R.string.delete_current_page) { _, _ -> deleteCurrentDraftPage() }
            .setNegativeButton(android.R.string.cancel, null)
            .create())
    }

    private fun switchToDraftPage(targetId: String) {
        persistCurrentDraftAsync {
            currentPageId = targetId
            AppPrefs.setCurrentPageId(context, targetId)
            val loaded = runCatching { DraftManager.loadPage(context, targetId) }.getOrNull()
            handler.post {
                if (disposed) {
                    loaded?.bgBitmap?.recycle()
                    loaded?.strokesBitmap?.recycle()
                    return@post
                }
                pages = DraftManager.listPages(context)
                if (loaded != null) {
                    drawing.restoreFromDraft(
                        loaded.bgBitmap,
                        loaded.meta.bgMatrix,
                        loaded.strokesBitmap,
                        loaded.meta.template,
                        loaded.meta.bgColor,
                        loaded.meta.bgAlpha
                    )
                    loaded.bgBitmap?.recycle()
                    loaded.strokesBitmap?.recycle()
                } else {
                    drawing.restartDrawing()
                }
                changes = 0
                savedChanges = 0
                updateCanvasTransparencyChrome()
                updatePageIndicator()
                updateToolState()
                refreshHistory()
            }
        }
    }

    private fun deleteCurrentDraftPage() {
        val deleting = currentPageId
        worker.execute {
            val remaining = DraftManager.deletePage(context, deleting)
            val nextId = remaining.last().id
            val loaded = runCatching { DraftManager.loadPage(context, nextId) }.getOrNull()
            handler.post {
                if (disposed) {
                    loaded?.bgBitmap?.recycle()
                    loaded?.strokesBitmap?.recycle()
                    return@post
                }
                pages = remaining
                currentPageId = nextId
                AppPrefs.setCurrentPageId(context, nextId)
                if (loaded != null) {
                    drawing.restoreFromDraft(
                        loaded.bgBitmap,
                        loaded.meta.bgMatrix,
                        loaded.strokesBitmap,
                        loaded.meta.template,
                        loaded.meta.bgColor,
                        loaded.meta.bgAlpha
                    )
                    loaded.bgBitmap?.recycle()
                    loaded.strokesBitmap?.recycle()
                } else {
                    drawing.restartDrawing()
                }
                changes = 0
                savedChanges = 0
                updateCanvasTransparencyChrome()
                updatePageIndicator()
                updateToolState()
                refreshHistory()
            }
        }
    }

    private fun scheduleDraftAutoSave() {
        handler.removeCallbacks(autoSaveDraftRunnable)
        handler.postDelayed(autoSaveDraftRunnable, 700L)
    }

    fun persistCurrentDraftAsync(afterSaved: (() -> Unit)? = null) {
        if (disposed || drawing.width <= 0 || drawing.height <= 0) {
            afterSaved?.invoke()
            return
        }
        val pageId = currentPageId.ifBlank { return }
        val bgSnap = drawing.captureBackgroundSnapshotForDraft()
        val bgMatrix = drawing.captureBackgroundMatrixForDraft()
        val strokesSnap = if (drawing.hasVisibleContent()) drawing.captureStrokesSnapshotForDraft() else null
        val tpl = drawing.canvasTemplate
        val bgColor = drawing.backgroundColor
        val bgAlpha = drawing.canvasBackgroundAlpha
        worker.execute {
            try {
                DraftManager.savePage(context, pageId, bgSnap, bgMatrix, strokesSnap, tpl, bgColor, bgAlpha)
            } catch (e: Exception) {
                android.util.Log.w("QuickDrawView", "Draft auto-save failed", e)
            } finally {
                bgSnap?.recycle()
                strokesSnap?.recycle()
            }
            afterSaved?.invoke()
        }
    }

    override fun addToWindow(x: Int, y: Int, onWindowAdded: Runnable?, listener: OnWindowStateChangedListener?) {
        if (isAttached || disposed) return
        WindowsManager.getInstance(context).addView(this)
        isAttached = true
        post { restoreDraftIfNeeded() }
        onWindowAdded?.run()
    }

    override fun removeFromWindow(x: Int, y: Int, onWindowRemoved: Runnable?, listener: OnWindowStateChangedListener?) {
        if (!isAttached) return
        closePanel()
        dialog?.dismiss()
        WindowsManager.getInstance(context).removeView(this)
        isAttached = false
        onWindowRemoved?.run()
    }

    fun onDisplayChanged() {
        if (isAttached) WindowsManager.getInstance(context).updateView(this)
    }

    private fun refreshHistory() {
        button(R.id.undo).isEnabled = !busy && drawing.canUndo()
        button(R.id.redo).isEnabled = !busy && drawing.canRedo()
        button(R.id.undo).alpha = if (button(R.id.undo).isEnabled) 1f else 0.35f
        button(R.id.redo).alpha = if (button(R.id.redo).isEnabled) 1f else 0.35f
    }

    private fun setBusy(value: Boolean) {
        busy = value
        drawing.isEnabled = !value
        for (id in intArrayOf(
            R.id.cancel, R.id.minimize, R.id.maximize, R.id.save, R.id.share,
            R.id.clear_canvas, R.id.transparent_toggle, R.id.color_pick,
            R.id.shapes_pick, R.id.eraser, R.id.add_text, R.id.canvas_settings, R.id.gallery
        )) button(id).isEnabled = !value
        refreshHistory()
    }

    private fun updateToolState() {
        val erasing = drawing.drawingMode == DrawingMode.ERASER
        val textMode = drawing.drawingMode == DrawingMode.TEXT
        val drawMode = drawing.drawingMode == DrawingMode.DRAW

        button(R.id.maximize).setBackgroundResource(
            if (fullScreen) R.drawable.bg_toolbar_active else R.drawable.bg_toolbar_btn
        )

        button(R.id.eraser).setImageResource(if (erasing) R.drawable.ic_pencil else R.drawable.ic_erase)
        button(R.id.eraser).alpha = if (erasing) 1f else 0.82f
        button(R.id.eraser).setBackgroundResource(if (erasing) R.drawable.bg_toolbar_active else R.drawable.bg_toolbar_btn)

        button(R.id.add_text).alpha = if (textMode) 1f else 0.82f
        button(R.id.add_text).setBackgroundResource(if (textMode) R.drawable.bg_toolbar_active else R.drawable.bg_toolbar_btn)

        button(R.id.shapes_pick).alpha = if (drawMode) 1f else 0.82f
        button(R.id.shapes_pick).setBackgroundResource(if (drawMode) R.drawable.bg_toolbar_active else R.drawable.bg_toolbar_btn)

        button(R.id.color_pick).setBackgroundResource(
            if (activePanel == "color") R.drawable.bg_toolbar_pill else R.drawable.bg_toolbar_btn
        )
        button(R.id.canvas_settings).setBackgroundResource(
            if (activePanel == "canvas") R.drawable.bg_toolbar_pill else R.drawable.bg_toolbar_btn
        )

        // Tint the color picker icon with a bright visible indicator on dark Studio Ink bar
        val c = drawing.drawColor
        val visibleColor = if (Color.red(c) + Color.green(c) + Color.blue(c) < 130) Color.WHITE else c
        ImageViewCompat.setImageTintList(button(R.id.color_pick), ColorStateList.valueOf(visibleColor))
    }

    private fun showDialog(value: AlertDialog) {
        dialog?.dismiss()
        dialog = value
        value.window?.setType(
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        )
        value.show()
    }

    private fun showTextEditorDialog(editingMove: DrawMove?) {
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)
        }

        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 5
            minLines = 2
            filters = arrayOf(InputFilter.LengthFilter(400))
            hint = context.getString(R.string.enter_text)
            if (editingMove != null) setText(editingMove.text ?: "")
        }
        container.addView(input)

        var chosenSp = if (editingMove != null) {
            (editingMove.paint.textSize / resources.displayMetrics.scaledDensity).toInt().coerceIn(12, 48)
        } else textSizeSp
        var chosenColor = editingMove?.paint?.color ?: drawing.drawColor
        var chosenBg = editingMove?.textBackgroundColor ?: textBgColor

        val sizeLabel = TextView(context).apply {
            text = "${context.getString(R.string.text_size)}: ${chosenSp}sp"
            textSize = 12f
            setPadding(0, (8 * density).toInt(), 0, (4 * density).toInt())
        }
        val sizeSeek = SeekBar(context).apply {
            max = 36
            progress = (chosenSp - 12).coerceIn(0, 36)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    chosenSp = progress + 12
                    sizeLabel.text = "${context.getString(R.string.text_size)}: ${chosenSp}sp"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            })
        }
        container.addView(sizeLabel)
        container.addView(sizeSeek)

        // Text background tag options
        val bgTitle = TextView(context).apply {
            setText(R.string.text_background)
            textSize = 12f
            setPadding(0, (8 * density).toInt(), 0, (4 * density).toInt())
        }
        container.addView(bgTitle)

        val bgOptions = listOf(
            0 to R.string.text_bg_none,
            Color.argb(200, 24, 28, 36) to R.string.text_bg_dark,
            Color.argb(230, 255, 255, 255) to R.string.text_bg_white,
            Color.argb(230, 255, 241, 118) to R.string.text_bg_yellow,
            Color.argb(220, 63, 81, 181) to R.string.text_bg_blue
        )
        val bgRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val bgButtons = mutableListOf<Pair<TextView, Int>>()
        fun refreshBgChips() {
            for ((btn, bg) in bgButtons) {
                val base = GradientDrawable().apply {
                    cornerRadius = 6f * density
                    setColor(if (bg == 0) Color.rgb(240, 242, 246) else bg)
                    setStroke(
                        (if (bg == chosenBg) 2.5f else 1f).let { (it * density).toInt() },
                        if (bg == chosenBg) Color.rgb(63, 81, 181) else Color.rgb(190, 196, 208)
                    )
                }
                val isDarkBg = bg == Color.argb(200, 24, 28, 36) || bg == Color.argb(220, 63, 81, 181)
                btn.background = UiFeedback.rippleWrap(context, base, darkSurface = isDarkBg, cornerRadiusDp = 6f)
                btn.setTextColor(if (isDarkBg) Color.WHITE else Color.rgb(36, 42, 52))
            }
        }
        for ((bgColor, labelRes) in bgOptions) {
            val chip = TextView(context).apply {
                setText(labelRes)
                textSize = 11f
                gravity = Gravity.CENTER
                setPadding((8 * density).toInt(), (6 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    rightMargin = (4 * density).toInt()
                }
                UiFeedback.bindClick(this) {
                    chosenBg = bgColor
                    if (bgColor == Color.argb(200, 24, 28, 36) || bgColor == Color.argb(220, 63, 81, 181)) {
                        chosenColor = Color.WHITE
                    } else if (bgColor == Color.argb(230, 255, 255, 255) || bgColor == Color.argb(230, 255, 241, 118)) {
                        if (chosenColor == Color.WHITE) chosenColor = Color.BLACK
                    }
                    refreshBgChips()
                }
            }
            bgButtons.add(chip to bgColor)
            bgRow.addView(chip)
        }
        refreshBgChips()
        container.addView(bgRow)

        var accepted = false
        val builder = AlertDialog.Builder(context)
            .setTitle(if (editingMove != null) R.string.edit_text else R.string.text)
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val text = input.text.toString().trimEnd()
                if (text.isNotBlank()) {
                    textSizeSp = chosenSp
                    textBgColor = chosenBg
                    val px = chosenSp * resources.displayMetrics.scaledDensity
                    if (editingMove != null) {
                        drawing.updateTextMove(editingMove, text, px, chosenColor, chosenBg)
                    } else {
                        drawing.refreshLastText(text, px, chosenColor, chosenBg)
                    }
                    changes++
                    accepted = true
                    scheduleDraftAutoSave()
                }
            }
        if (editingMove != null) {
            builder.setNeutralButton(R.string.delete) { _, _ ->
                drawing.deleteTextMove(editingMove)
                changes++
                accepted = true
                scheduleDraftAutoSave()
                refreshHistory()
            }
        }
        val dlg = builder.create()
        dlg.setOnDismissListener {
            if (!accepted && editingMove == null) drawing.cancelTextRequest()
            updateToolState()
            refreshHistory()
        }
        showDialog(dlg)
        input.requestFocus()
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
    }

    private fun confirmChanges(action: () -> Unit) {
        if (busy) { toast(R.string.saving); return }
        if (changes == savedChanges) { action(); return }
        addToWindow()
        showDialog(AlertDialog.Builder(context)
            .setTitle(R.string.unsaved_title)
            .setMessage(R.string.unsaved_message)
            .setNegativeButton(R.string.discard) { _, _ -> action() }
            .setNeutralButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ -> save(action, false) }
            .create())
    }

    fun requestClose(action: () -> Unit) = confirmChanges {
        drawing.restartDrawing()
        changes = 0
        savedChanges = 0
        persistCurrentDraftAsync()
        action()
    }

    private fun resolveExportTransparency(): Boolean =
        exportFormat == ExportFormat.PNG && (drawing.canvasTemplate == CanvasTemplate.TRANSPARENT || drawing.canvasBackgroundAlpha == 0)

    private fun shareOrCopyCurrentCanvas() {
        if (busy || disposed) return
        val transparent = resolveExportTransparency()
        val format = if (transparent) ExportFormat.PNG else exportFormat
        val snapshot = try {
            drawing.createExportBitmap(transparent)
        } catch (_: IllegalStateException) {
            toast(R.string.canvas_not_ready)
            return
        }
        setBusy(true)
        worker.execute {
            val result = runCatching { ShareHelper.writeBitmapToTempShareUri(context, snapshot, format) }
            snapshot.recycle()
            handler.post {
                if (disposed) return@post
                setBusy(false)
                result.onSuccess { uri ->
                    removeFromWindow()
                    if (!ShareHelper.shareImage(context, uri, format.mime)) {
                        toast(R.string.share_failed)
                    }
                }.onFailure {
                    toast(R.string.share_failed)
                }
            }
        }
    }

    private fun copyCurrentCanvasToClipboard() {
        if (busy || disposed) return
        val transparent = resolveExportTransparency()
        val format = if (transparent) ExportFormat.PNG else exportFormat
        val snapshot = try {
            drawing.createExportBitmap(transparent)
        } catch (_: IllegalStateException) {
            toast(R.string.canvas_not_ready)
            return
        }
        setBusy(true)
        worker.execute {
            val ok = runCatching {
                val uri = ShareHelper.writeBitmapToTempShareUri(context, snapshot, format)
                ShareHelper.copyImageUriToClipboard(context, uri)
            }.getOrDefault(false)
            snapshot.recycle()
            handler.post {
                if (disposed) return@post
                setBusy(false)
                toast(if (ok) R.string.copied_to_clipboard else R.string.copy_failed)
            }
        }
    }

    fun save(afterSaved: (() -> Unit)? = null, hideAfter: Boolean = true) {
        if (busy || disposed) return
        if (Build.VERSION.SDK_INT < 29 && !context.hasPermissions(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            permissionSaveAction = afterSaved
            permissionHideAfter = hideAfter
            context.startActivity(Intent(context, AskPermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val transparent = resolveExportTransparency()
        val format = if (transparent) ExportFormat.PNG else exportFormat
        val snapshot = try {
            drawing.createExportBitmap(transparent)
        } catch (_: IllegalStateException) {
            toast(R.string.canvas_not_ready)
            return
        }
        val version = changes
        setBusy(true)
        worker.execute {
            val result = runCatching { DrawingStore.save(context, snapshot, format, transparent) }
            snapshot.recycle()
            handler.post {
                if (disposed) return@post
                setBusy(false)
                result.onSuccess { item ->
                    savedChanges = version
                    context.sendBroadcast(Intent(DRAWING_SAVED).setPackage(context.packageName))
                    toast(R.string.drawing_drawing_saved)
                    notifySaved(item)
                    persistCurrentDraftAsync()
                    if (hideAfter) onDrawingFinished?.onDrawingSaved()
                    afterSaved?.invoke()
                }.onFailure { error ->
                    android.util.Log.e("QuickDrawView", "Drawing save failed", error)
                    toast(R.string.save_failed)
                    onDrawingFinished?.OnDrawingSaveFailed()
                }
            }
        }
    }

    fun resumePermissionSave() {
        val action = permissionSaveAction
        permissionSaveAction = null
        save(action, permissionHideAfter)
    }

    fun setImage(uri: Uri) = confirmChanges {
        setBusy(true)
        worker.execute {
            val result = runCatching { DrawingStore.readBitmap(context, uri, display.getWidth(), display.getHeight()) }
            handler.post {
                if (disposed) {
                    result.getOrNull()?.recycle()
                    return@post
                }
                setBusy(false)
                result.onSuccess { bitmap ->
                    drawing.restartDrawing()
                    drawing.setCanvasBackgroundAlpha(255)
                    drawing.setBackgroundImage(bitmap, BackgroundType.BITMAP, BackgroundScale.CENTER_INSIDE)
                    if (!bitmap.isRecycled) bitmap.recycle()
                    savedChanges = changes
                    updateCanvasTransparencyChrome()
                    scheduleDraftAutoSave()
                    refreshHistory()
                }.onFailure { toast(R.string.image_load_failed) }
            }
        }
    }

    private fun notifySaved(item: Item) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val channel = "saved_drawings"
        if (Build.VERSION.SDK_INT >= 26) {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(
                    NotificationChannel(channel, context.getString(R.string.gallery), NotificationManager.IMPORTANCE_DEFAULT)
                )
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        val pending = PendingIntent.getActivity(context, 3, Intent(context, MainActivity::class.java), flags)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_pencil)
            .setContentTitle(context.getString(R.string.drawing_drawing_saved))
            .setContentText(context.getString(R.string.drawing_view_drawing))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(item.name.hashCode(), notification)
        } catch (_: SecurityException) {
            // The image is already safely saved even if notifications are denied.
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !busy) {
                when {
                    panelScroll.visibility == View.VISIBLE -> closePanel()
                    drawing.drawingMode == DrawingMode.CROP -> {
                        drawing.cancelCropMode()
                        cropActionBar.visibility = View.GONE
                    }
                    else -> {
                        persistCurrentDraftAsync()
                        onDrawingFinished?.OnDrawingClosed()
                    }
                }
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun toast(message: Int) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    fun dispose() {
        disposed = true
        permissionSaveAction = null
        handler.removeCallbacksAndMessages(null)
        dialog?.dismiss()
        removeFromWindow()
        drawing.releaseResources()
        worker.shutdown()
    }
}
