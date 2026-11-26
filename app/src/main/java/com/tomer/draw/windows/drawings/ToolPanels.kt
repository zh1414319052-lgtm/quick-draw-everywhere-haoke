package com.tomer.draw.windows.drawings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.byox.drawview.enums.CanvasTemplate
import com.byox.drawview.enums.DrawingMode
import com.byox.drawview.enums.DrawingTool
import com.byox.drawview.views.DrawView
import com.tomer.draw.R
import com.tomer.draw.utils.AppPrefs
import com.tomer.draw.utils.ExportFormat
import com.tomer.draw.utils.UiFeedback

/** Live preview strip displaying current brush color, alpha, width, dash and highlighter look. */
class BrushPreviewView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(248, 250, 252) }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(226, 232, 240) }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(226, 232, 240)
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
    }
    private val path = Path()
    private val outerRect = RectF()
    private val borderRect = RectF()
    private var cachedDash: DashPathEffect? = null
    private var cachedDashWidth: Float = -1f

    var previewColor: Int = Color.BLACK
    var previewWidth: Float = 8f
    var previewAlpha: Int = 255
    var previewDashed: Boolean = false
    var previewEraser: Boolean = false

    fun update(color: Int, width: Float, alpha: Int, dashed: Boolean, eraser: Boolean) {
        previewColor = color
        previewWidth = width
        previewAlpha = alpha
        previewDashed = dashed
        previewEraser = eraser
        val d = (width.coerceIn(2f, 40f) * 2.2f).coerceAtLeast(8f)
        if (dashed && !eraser) {
            if (cachedDash == null || cachedDashWidth != d) {
                cachedDash = DashPathEffect(floatArrayOf(d, d * 0.7f), 0f)
                cachedDashWidth = d
            }
        } else {
            cachedDash = null
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val d = resources.displayMetrics.density
        val r = 12f * d
        outerRect.set(0f, 0f, w, h)
        borderRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f)
        canvas.drawRoundRect(outerRect, r, r, bgPaint)

        // Subtle studio dot grid so semi-transparent strokes clearly show translucency
        val step = 12f * d
        var y = step
        while (y < h - 4f * d) {
            var x = step
            while (x < w - 4f * d) {
                canvas.drawCircle(x, y, 1.1f * d, dotPaint)
                x += step
            }
            y += step
        }

        canvas.drawRoundRect(borderRect, r, r, borderPaint)

        paint.color = if (previewEraser) Color.rgb(148, 163, 184) else previewColor
        paint.alpha = if (previewEraser) 210 else previewAlpha
        paint.strokeWidth = previewWidth.coerceIn(2f, h * 0.62f)
        paint.pathEffect = if (previewDashed && !previewEraser) cachedDash else null

        path.reset()
        val pad = w * 0.1f
        val cy = h * 0.5f
        val amp = h * 0.24f
        path.moveTo(pad, cy)
        path.cubicTo(w * 0.35f, cy - amp, w * 0.65f, cy + amp, w - pad, cy)
        canvas.drawPath(path, paint)
    }
}

object ToolPanels {

    private val STUDIO_INK = Color.rgb(30, 41, 59)
    private val STUDIO_ACCENT = Color.rgb(37, 99, 235)
    private val STUDIO_SURFACE_SUBTLE = Color.rgb(241, 245, 249)
    private val STUDIO_BORDER = Color.rgb(226, 232, 240)
    private val STUDIO_TEXT_PRIMARY = Color.rgb(15, 23, 42)
    private val STUDIO_TEXT_SECONDARY = Color.rgb(100, 116, 139)

    val PRESET_COLORS = intArrayOf(
        Color.rgb(15, 23, 42),
        Color.rgb(100, 116, 139),
        Color.WHITE,
        Color.rgb(239, 68, 68),
        Color.rgb(249, 115, 22),
        Color.rgb(234, 179, 8),
        Color.rgb(34, 197, 94),
        Color.rgb(6, 182, 212),
        Color.rgb(37, 99, 235),
        Color.rgb(99, 102, 241),
        Color.rgb(168, 85, 247),
        Color.rgb(236, 72, 153)
    )

    private fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    private fun chipBg(context: Context, selected: Boolean, accentSelected: Boolean = false): Drawable {
        val base = GradientDrawable().apply {
            cornerRadius = dp(context, 10).toFloat()
            val selColor = if (accentSelected) STUDIO_ACCENT else STUDIO_INK
            setColor(if (selected) selColor else STUDIO_SURFACE_SUBTLE)
            setStroke(dp(context, 1), if (selected) selColor else STUDIO_BORDER)
        }
        return UiFeedback.rippleWrap(context, base, darkSurface = selected, cornerRadiusDp = 10f)
    }

    private fun swatchDrawable(context: Context, color: Int, selected: Boolean): Drawable {
        val base = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            val strokeColor = when {
                selected -> STUDIO_ACCENT
                color == Color.WHITE -> Color.rgb(203, 213, 225)
                else -> Color.argb(40, 15, 23, 42)
            }
            setStroke(dp(context, if (selected) 3 else 1), strokeColor)
        }
        val dark = Color.red(color) + Color.green(color) + Color.blue(color) < 380
        return UiFeedback.rippleWrap(context, base, darkSurface = dark, oval = true)
    }

    private fun sheetHeader(context: Context, titleRes: Int, onClose: () -> Unit): LinearLayout {
        val wrapper = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        // BottomSheet grabber pill
        val handle = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, 36), dp(context, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(context, 8)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 4).toFloat()
                setColor(Color.rgb(203, 213, 225))
            }
        }
        wrapper.addView(handle)

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            setText(titleRes)
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(STUDIO_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(context).apply {
            setText(R.string.done)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(STUDIO_ACCENT)
            val base = GradientDrawable().apply {
                cornerRadius = dp(context, 999).toFloat()
                setColor(Color.rgb(239, 246, 255))
            }
            background = UiFeedback.rippleWrap(context, base, darkSurface = false, cornerRadiusDp = 999f)
            setPadding(dp(context, 12), dp(context, 5), dp(context, 12), dp(context, 5))
            UiFeedback.bindClick(this) { onClose() }
        }
        row.addView(title)
        row.addView(closeBtn)
        wrapper.addView(row)
        return wrapper
    }

    private fun sectionTitle(context: Context, textRes: Int): TextView = TextView(context).apply {
        setText(textRes)
        textSize = 12f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(STUDIO_TEXT_SECONDARY)
        setPadding(0, dp(context, 8), 0, dp(context, 5))
    }

    fun buildColorWidthPanel(
        context: Context,
        drawing: DrawView,
        penWidth: Int,
        eraserWidth: Int,
        onColorSelected: (Int) -> Unit,
        onWidthChanged: (Int) -> Unit,
        onAlphaChanged: (Int) -> Unit,
        onClose: () -> Unit
    ): View {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val isEraser = drawing.drawingMode == DrawingMode.ERASER

        root.addView(sheetHeader(context, if (isEraser) R.string.eraser_width_title else R.string.color_and_width, onClose))

        val preview = BrushPreviewView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 46)).apply {
                topMargin = dp(context, 8)
                bottomMargin = dp(context, 10)
            }
        }
        val activeWidth = if (isEraser) eraserWidth else penWidth
        val effectiveAlpha = if (drawing.drawingTool == DrawingTool.HIGHLIGHTER && !isEraser) {
            minOf(drawing.drawAlpha, 110)
        } else drawing.drawAlpha
        preview.update(drawing.drawColor, activeWidth.toFloat(), effectiveAlpha, drawing.isDashed, isEraser)
        root.addView(preview)

        // Swatches (2 rows of 6)
        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val swatchSize = dp(context, 34)
        val swatchViews = mutableListOf<Pair<View, Int>>()
        PRESET_COLORS.toList().chunked(6).forEach { rowColors ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            for (color in rowColors) {
                val wrap = LinearLayout(context).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(context, 4), 0, dp(context, 4))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val dot = View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(swatchSize, swatchSize)
                    background = swatchDrawable(context, color, color == drawing.drawColor)
                    UiFeedback.bindClick(this, scaleDown = 0.84f) {
                        onColorSelected(color)
                        swatchViews.forEach { (v, c) -> v.background = swatchDrawable(context, c, c == color) }
                        preview.update(color, preview.previewWidth, preview.previewAlpha, drawing.isDashed, false)
                    }
                }
                swatchViews.add(dot to color)
                wrap.addView(dot)
                row.addView(wrap)
            }
            grid.addView(row)
        }
        root.addView(grid)

        // Recent custom colors
        val recent = AppPrefs.getRecentColors(context).filter { c -> PRESET_COLORS.none { it == c } }
        if (recent.isNotEmpty()) {
            root.addView(sectionTitle(context, R.string.recent_colors))
            val recentRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (color in recent) {
                val dot = View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(context, 28), dp(context, 28)).apply {
                        rightMargin = dp(context, 8)
                    }
                    background = swatchDrawable(context, color, color == drawing.drawColor)
                    UiFeedback.bindClick(this, scaleDown = 0.84f) {
                        onColorSelected(color)
                        preview.update(color, preview.previewWidth, preview.previewAlpha, drawing.isDashed, false)
                    }
                }
                recentRow.addView(dot)
            }
            root.addView(recentRow)
        }

        // Expandable custom HSV color picker
        val customBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                setColor(STUDIO_SURFACE_SUBTLE)
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 4)
            }
        }
        val hsv = FloatArray(3)
        Color.colorToHSV(drawing.drawColor, hsv)
        val customPreview = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 22)).apply {
                bottomMargin = dp(context, 6)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6).toFloat()
                setColor(drawing.drawColor)
            }
        }
        customBox.addView(customPreview)
        fun updateHsvColor() {
            val c = Color.HSVToColor(hsv)
            (customPreview.background as? GradientDrawable)?.setColor(c)
            onColorSelected(c)
            preview.update(c, preview.previewWidth, preview.previewAlpha, drawing.isDashed, false)
        }
        customBox.addView(labeledSlider(context, R.string.hue, 360, hsv[0].toInt()) { v ->
            hsv[0] = v.toFloat(); updateHsvColor()
        })
        customBox.addView(labeledSlider(context, R.string.saturation, 100, (hsv[1] * 100).toInt()) { v ->
            hsv[1] = v / 100f; updateHsvColor()
        })
        customBox.addView(labeledSlider(context, R.string.brightness, 100, (hsv[2] * 100).toInt()) { v ->
            hsv[2] = v / 100f; updateHsvColor()
        })

        val toggleCustom = TextView(context).apply {
            setText(R.string.custom_color)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(STUDIO_ACCENT)
            background = UiFeedback.rippleWrap(context, null, darkSurface = false, cornerRadiusDp = 8f)
            setPadding(dp(context, 6), dp(context, 8), dp(context, 6), dp(context, 4))
            UiFeedback.bindClick(this, scaleDown = 0.96f) {
                customBox.visibility = if (customBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }
        root.addView(toggleCustom)
        root.addView(customBox)

        // Quick width presets + slider
        val widthLabel = TextView(context).apply {
            text = "${context.getString(R.string.pen_width)}: ${context.getString(R.string.width_pixels, activeWidth)}"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(STUDIO_TEXT_SECONDARY)
            setPadding(0, dp(context, 8), 0, dp(context, 6))
        }
        root.addView(widthLabel)

        val quickRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val widthSeek = SeekBar(context).apply {
            max = 79
            progress = (activeWidth - 1).coerceIn(0, 79)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val presetButtons = mutableListOf<Pair<TextView, Int>>()
        fun refreshPresetButtons(cur: Int) {
            for ((btn, p) in presetButtons) {
                val sel = cur == p
                btn.setTextColor(if (sel) Color.WHITE else STUDIO_INK)
                btn.background = chipBg(context, sel, accentSelected = true)
            }
        }
        for (preset in intArrayOf(4, 10, 22, 42)) {
            val btn = TextView(context).apply {
                text = preset.toString()
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(context, 34), dp(context, 30)).apply {
                    rightMargin = dp(context, 6)
                }
                UiFeedback.bindClick(this, scaleDown = 0.88f) {
                    widthSeek.progress = preset - 1
                    onWidthChanged(preset)
                    refreshPresetButtons(preset)
                    widthLabel.text = "${context.getString(R.string.pen_width)}: ${context.getString(R.string.width_pixels, preset)}"
                    preview.update(preview.previewColor, preset.toFloat(), preview.previewAlpha, drawing.isDashed, isEraser)
                }
            }
            presetButtons.add(btn to preset)
            quickRow.addView(btn)
        }
        refreshPresetButtons(activeWidth)
        widthSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                val w = progress + 1
                widthLabel.text = "${context.getString(R.string.pen_width)}: ${context.getString(R.string.width_pixels, w)}"
                refreshPresetButtons(w)
                preview.update(preview.previewColor, w.toFloat(), preview.previewAlpha, drawing.isDashed, isEraser)
                if (fromUser) onWidthChanged(w)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })
        quickRow.addView(widthSeek)
        root.addView(quickRow)

        if (!isEraser) {
            val alphaPercent = (drawing.drawAlpha * 100 / 255).coerceIn(10, 100)
            val alphaLabel = TextView(context).apply {
                text = "${context.getString(R.string.brush_opacity)}: $alphaPercent%"
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(STUDIO_TEXT_SECONDARY)
                setPadding(0, dp(context, 8), 0, dp(context, 4))
            }
            val alphaSeek = SeekBar(context).apply {
                max = 90
                progress = alphaPercent - 10
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                        val pct = progress + 10
                        val a = (pct * 255 / 100).coerceIn(25, 255)
                        alphaLabel.text = "${context.getString(R.string.brush_opacity)}: $pct%"
                        preview.update(preview.previewColor, preview.previewWidth, a, drawing.isDashed, false)
                        if (fromUser) onAlphaChanged(a)
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar) {}
                })
            }
            root.addView(alphaLabel)
            root.addView(alphaSeek)
        }

        return root
    }

    fun buildBrushesPanel(
        context: Context,
        drawing: DrawView,
        onToolSelected: (DrawingTool) -> Unit,
        onFilledChanged: (Boolean) -> Unit,
        onDashedChanged: (Boolean) -> Unit,
        onMosaicSizeChanged: (Int) -> Unit,
        onClose: () -> Unit
    ): View {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(sheetHeader(context, R.string.brushes_and_shapes, onClose))

        val tools = listOf(
            DrawingTool.PEN to R.string.tool_pen,
            DrawingTool.HIGHLIGHTER to R.string.tool_highlighter,
            DrawingTool.LINE to R.string.tool_line,
            DrawingTool.ARROW to R.string.tool_arrow,
            DrawingTool.RECTANGLE to R.string.tool_rectangle,
            DrawingTool.CIRCLE to R.string.tool_circle,
            DrawingTool.ELLIPSE to R.string.tool_ellipse,
            DrawingTool.MOSAIC to R.string.tool_mosaic,
            DrawingTool.EYEDROPPER to R.string.tool_eyedropper
        )
        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(context, 10)
            }
        }
        tools.chunked(3).forEach { rowTools ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            for ((tool, labelRes) in rowTools) {
                val selected = drawing.drawingMode == DrawingMode.DRAW && drawing.drawingTool == tool
                val btn = TextView(context).apply {
                    setText(labelRes)
                    textSize = 13f
                    if (selected) setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.WHITE else STUDIO_INK)
                    background = chipBg(context, selected, accentSelected = true)
                    setPadding(dp(context, 8), dp(context, 11), dp(context, 8), dp(context, 11))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4))
                    }
                    UiFeedback.bindClick(this, scaleDown = 0.93f) {
                        onToolSelected(tool)
                        onClose()
                    }
                }
                row.addView(btn)
            }
            grid.addView(row)
        }
        root.addView(grid)

        val optionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 4), dp(context, 10), dp(context, 4), dp(context, 2))
        }
        val fillCheck = CheckBox(context).apply {
            setText(R.string.shape_filled)
            textSize = 13f
            setTextColor(STUDIO_INK)
            isChecked = drawing.paintStyle == Paint.Style.FILL
            setOnCheckedChangeListener { _, checked -> onFilledChanged(checked) }
        }
        val dashCheck = CheckBox(context).apply {
            setText(R.string.dashed_line)
            textSize = 13f
            setTextColor(STUDIO_INK)
            isChecked = drawing.isDashed
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(context, 18)
            }
            setOnCheckedChangeListener { _, checked -> onDashedChanged(checked) }
        }
        optionsRow.addView(fillCheck)
        optionsRow.addView(dashCheck)
        root.addView(optionsRow)

        if (drawing.drawingTool == DrawingTool.MOSAIC) {
            root.addView(labeledSlider(context, R.string.mosaic_size, 44, (drawing.mosaicBlockSize - 10).coerceIn(0, 44)) { v ->
                onMosaicSizeChanged(v + 10)
            })
        }
        return root
    }

    fun buildCanvasOptionsPanel(
        context: Context,
        drawing: DrawView,
        exportFormat: ExportFormat,
        onCanvasAlphaChanged: (Int) -> Unit,
        onTemplateSelected: (CanvasTemplate) -> Unit,
        onCaptureScreen: () -> Unit,
        onRotate90: () -> Unit,
        onEnterCrop: () -> Unit,
        onCopyClipboard: () -> Unit,
        onExportFormatChanged: (ExportFormat) -> Unit,
        onStylusOnlyChanged: (Boolean) -> Unit,
        onPressureChanged: (Boolean) -> Unit,
        onClose: () -> Unit
    ): View {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(sheetHeader(context, R.string.canvas_options, onClose))

        val alphaPct = (drawing.canvasBackgroundAlpha * 100 / 255).coerceIn(0, 100)
        val alphaLabel = TextView(context).apply {
            text = "${context.getString(R.string.canvas_opacity)}: $alphaPct%"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(STUDIO_TEXT_SECONDARY)
            setPadding(0, dp(context, 8), 0, dp(context, 3))
        }
        val alphaSeek = SeekBar(context).apply {
            max = 100
            progress = alphaPct
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    alphaLabel.text = "${context.getString(R.string.canvas_opacity)}: $progress%"
                    if (fromUser) onCanvasAlphaChanged((progress * 255 / 100).coerceIn(0, 255))
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            })
        }
        root.addView(alphaLabel)
        root.addView(alphaSeek)

        root.addView(sectionTitle(context, R.string.paper_template))
        val templates = listOf(
            CanvasTemplate.BLANK to R.string.template_blank,
            CanvasTemplate.DARK_BOARD to R.string.template_dark,
            CanvasTemplate.GRID to R.string.template_grid,
            CanvasTemplate.LINED to R.string.template_lined,
            CanvasTemplate.DOTTED to R.string.template_dotted,
            CanvasTemplate.TRANSPARENT to R.string.template_transparent
        )
        val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        templates.chunked(3).forEach { rowTemplates ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            for ((tpl, labelRes) in rowTemplates) {
                val selected = drawing.canvasTemplate == tpl
                row.addView(TextView(context).apply {
                    setText(labelRes)
                    textSize = 12f
                    if (selected) setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.WHITE else STUDIO_INK)
                    background = chipBg(context, selected, accentSelected = true)
                    setPadding(dp(context, 6), dp(context, 9), dp(context, 6), dp(context, 9))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(dp(context, 3), dp(context, 3), dp(context, 3), dp(context, 3))
                    }
                    UiFeedback.bindClick(this, scaleDown = 0.93f) {
                        onTemplateSelected(tpl)
                        onClose()
                    }
                })
            }
            grid.addView(row)
        }
        root.addView(grid)

        root.addView(sectionTitle(context, R.string.quick_actions))
        val actions = listOf(
            R.string.capture_screen to onCaptureScreen,
            R.string.rotate_90 to onRotate90,
            R.string.crop_canvas to onEnterCrop,
            R.string.copy_to_clipboard to onCopyClipboard
        )
        val actionGrid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        actions.chunked(2).forEach { pair ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            for ((textRes, action) in pair) {
                row.addView(TextView(context).apply {
                    setText(textRes)
                    textSize = 12f
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setTextColor(STUDIO_INK)
                    val base = GradientDrawable().apply {
                        cornerRadius = dp(context, 10).toFloat()
                        setColor(Color.WHITE)
                        setStroke(dp(context, 1), STUDIO_BORDER)
                    }
                    background = UiFeedback.rippleWrap(context, base, darkSurface = false, cornerRadiusDp = 10f)
                    setPadding(dp(context, 6), dp(context, 10), dp(context, 6), dp(context, 10))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(dp(context, 3), dp(context, 3), dp(context, 3), dp(context, 3))
                    }
                    UiFeedback.bindClick(this, scaleDown = 0.94f) { onClose(); action() }
                })
            }
            actionGrid.addView(row)
        }
        root.addView(actionGrid)

        val formatRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 10), 0, 0)
        }
        formatRow.addView(TextView(context).apply {
            setText(R.string.export_format)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(STUDIO_TEXT_SECONDARY)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        for (fmt in listOf(ExportFormat.JPEG, ExportFormat.PNG)) {
            val selected = exportFormat == fmt
            formatRow.addView(TextView(context).apply {
                text = if (fmt == ExportFormat.PNG) "PNG" else "JPG"
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(if (selected) Color.WHITE else STUDIO_INK)
                background = chipBg(context, selected, accentSelected = true)
                setPadding(dp(context, 14), dp(context, 6), dp(context, 14), dp(context, 6))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    leftMargin = dp(context, 6)
                }
                UiFeedback.bindClick(this, scaleDown = 0.92f) {
                    onExportFormatChanged(fmt)
                    onClose()
                }
            })
        }
        root.addView(formatRow)

        val stylusRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 8), 0, 0)
        }
        stylusRow.addView(CheckBox(context).apply {
            setText(R.string.stylus_pressure)
            textSize = 12f
            setTextColor(STUDIO_INK)
            isChecked = drawing.isPressureEnabled
            setOnCheckedChangeListener { _, checked -> onPressureChanged(checked) }
        })
        stylusRow.addView(CheckBox(context).apply {
            setText(R.string.stylus_only_mode)
            textSize = 12f
            setTextColor(STUDIO_INK)
            isChecked = drawing.isStylusOnly
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(context, 16)
            }
            setOnCheckedChangeListener { _, checked -> onStylusOnlyChanged(checked) }
        })
        root.addView(stylusRow)

        return root
    }

    private fun labeledSlider(context: Context, titleRes: Int, maxVal: Int, initVal: Int, onChange: (Int) -> Unit): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(context).apply {
            setText(titleRes)
            textSize = 11f
            setTextColor(STUDIO_TEXT_SECONDARY)
            layoutParams = LinearLayout.LayoutParams(dp(context, 52), ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        row.addView(SeekBar(context).apply {
            max = maxVal
            progress = initVal.coerceIn(0, maxVal)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) onChange(progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            })
        })
        return row
    }
}
