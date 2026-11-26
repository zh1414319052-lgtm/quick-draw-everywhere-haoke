package com.tomer.draw.gallery

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.preference.PreferenceManager
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tomer.draw.BuildConfig
import com.tomer.draw.R
import com.tomer.draw.drafts.DraftManager
import com.tomer.draw.utils.AppLanguage
import com.tomer.draw.utils.AppPrefs
import com.tomer.draw.utils.ExportFormat
import com.tomer.draw.utils.PREFS_KEYS
import com.tomer.draw.utils.UiFeedback
import com.tomer.draw.windows.HolderService

class MainActivity : AppCompatActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(if (BuildConfig.DEBUG) R.string.app_name_qa else R.string.app_name)
        setContentView(R.layout.activity_main)
        val toolbar = findViewById<Toolbar>(R.id.main_toolbar)
        setSupportActionBar(toolbar)
        // Tint overflow icon for crisp contrast on the clean light toolbar
        toolbar.overflowIcon?.let {
            val wrapped = DrawableCompat.wrap(it.mutate())
            DrawableCompat.setTint(wrapped, ContextCompat.getColor(this, R.color.studio_ink))
            toolbar.overflowIcon = wrapped
        }
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = true
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.statusBarColor = ContextCompat.getColor(this, R.color.studio_surface)
            window.navigationBarColor = ContextCompat.getColor(this, R.color.studio_bg)
        }
        val root = findViewById<android.view.View>(R.id.activity_root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(R.id.fragment_holder, MainFragment()).commitNow()
        }
        handleIncomingImageIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingImageIntent(intent)
    }

    private fun handleIncomingImageIntent(incoming: Intent?) {
        if (incoming == null) return
        val uri: Uri? = when (incoming.action) {
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= 33) incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") incoming.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            Intent.ACTION_EDIT, Intent.ACTION_VIEW -> incoming.data
            else -> null
        }
        if (uri != null) {
            val fragment = supportFragmentManager.findFragmentById(R.id.fragment_holder) as? MainFragment
            fragment?.openExternalImage(uri)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val settingsItem = menu.add(0, 101, 0, R.string.settings)
        ContextCompat.getDrawable(this, R.drawable.ic_settings)?.mutate()?.let { icon ->
            DrawableCompat.setTint(icon, ContextCompat.getColor(this, R.color.studio_ink))
            settingsItem.icon = icon
        }
        settingsItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        menu.add(0, 102, 1, R.string.about)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            101 -> { showSettingsDialog(); true }
            102 -> {
                AlertDialog.Builder(this)
                    .setTitle(R.string.about)
                    .setMessage(getString(R.string.about_details, BuildConfig.VERSION_NAME))
                    .setNeutralButton(R.string.haoke_tools) { _, _ ->
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://haoke.org"))
                        try {
                            startActivity(intent)
                        } catch (_: android.content.ActivityNotFoundException) {
                            Toast.makeText(this, R.string.no_browser_found, Toast.LENGTH_LONG).show()
                        }
                    }
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showSettingsDialog() {
        val d = resources.displayMetrics.density
        val pad = (16 * d).toInt()
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (10 * d).toInt(), pad, (8 * d).toInt())
        }
        scroll.addView(content)

        fun sectionCard(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 14f * d
                setColor(ContextCompat.getColor(this@MainActivity, R.color.studio_surface_subtle))
                setStroke((1 * d).toInt(), ContextCompat.getColor(this@MainActivity, R.color.studio_border))
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (10 * d).toInt()
            }
        }

        // Card 1: Floating Bubble
        val bubbleCard = sectionCard()
        var sizeDp = AppPrefs.getBubbleSizeDp(this)
        val sizeLabel = TextView(this).apply {
            text = "${getString(R.string.bubble_size)}: ${sizeDp}dp"
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.studio_ink))
            textSize = 13f
        }
        val sizeSeek = SeekBar(this).apply {
            max = 36
            progress = (sizeDp - 36).coerceIn(0, 36)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    sizeDp = progress + 36
                    sizeLabel.text = "${getString(R.string.bubble_size)}: ${sizeDp}dp"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            })
        }
        bubbleCard.addView(sizeLabel)
        bubbleCard.addView(sizeSeek)

        var alphaPct = AppPrefs.getBubbleIdleAlphaPercent(this)
        val alphaLabel = TextView(this).apply {
            text = "${getString(R.string.bubble_opacity)}: $alphaPct%"
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.studio_ink))
            textSize = 13f
            setPadding(0, (8 * d).toInt(), 0, 0)
        }
        val alphaSeek = SeekBar(this).apply {
            max = 80
            progress = (alphaPct - 20).coerceIn(0, 80)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    alphaPct = progress + 20
                    alphaLabel.text = "${getString(R.string.bubble_opacity)}: $alphaPct%"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            })
        }
        bubbleCard.addView(alphaLabel)
        bubbleCard.addView(alphaSeek)

        val autoHideCheck = CheckBox(this).apply {
            setText(R.string.bubble_auto_hide_edge)
            textSize = 13f
            isChecked = AppPrefs.isBubbleAutoHideEdge(this@MainActivity)
        }
        bubbleCard.addView(autoHideCheck)
        content.addView(bubbleCard)

        // Card 2: Stylus & Export
        val drawCard = sectionCard()
        val pressureCheck = CheckBox(this).apply {
            setText(R.string.stylus_pressure)
            textSize = 13f
            isChecked = AppPrefs.isPressureEnabled(this@MainActivity)
        }
        val stylusOnlyCheck = CheckBox(this).apply {
            setText(R.string.stylus_only_mode)
            textSize = 13f
            isChecked = AppPrefs.isStylusOnly(this@MainActivity)
        }
        drawCard.addView(pressureCheck)
        drawCard.addView(stylusOnlyCheck)

        val fmtTitle = TextView(this).apply {
            setText(R.string.export_format)
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.studio_text_secondary))
            setPadding(0, (8 * d).toInt(), 0, (4 * d).toInt())
        }
        val fmtGroup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val jpgId = ViewCompat.generateViewId()
        val pngId = ViewCompat.generateViewId()
        val rbJpg = RadioButton(this).apply { id = jpgId; text = "JPG"; textSize = 13f }
        val rbPng = RadioButton(this).apply {
            id = pngId
            text = "PNG"
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = (16 * d).toInt()
            }
        }
        fmtGroup.addView(rbJpg)
        fmtGroup.addView(rbPng)
        fmtGroup.check(if (AppPrefs.getDefaultExportFormat(this) == ExportFormat.PNG) pngId else jpgId)
        drawCard.addView(fmtTitle)
        drawCard.addView(fmtGroup)
        content.addView(drawCard)

        // Quick tile tip
        content.addView(TextView(this).apply {
            setText(R.string.qs_tile_tip)
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.studio_text_secondary))
            setPadding((4 * d).toInt(), (2 * d).toInt(), (4 * d).toInt(), (10 * d).toInt())
        })

        // Clear drafts soft danger pill button
        val clearDraftsBtn = TextView(this).apply {
            setText(R.string.clear_all_drafts)
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.studio_danger))
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
            val base = GradientDrawable().apply {
                cornerRadius = 12f * d
                setColor(ContextCompat.getColor(this@MainActivity, R.color.studio_danger_soft))
                setStroke((1 * d).toInt(), Color.rgb(254, 202, 202))
            }
            background = UiFeedback.rippleWrap(this@MainActivity, base, darkSurface = false, cornerRadiusDp = 12f)
            UiFeedback.bindClick(this, scaleDown = 0.96f) {
                DraftManager.clearAllDrafts(this@MainActivity)
                Toast.makeText(this@MainActivity, R.string.drafts_cleared, Toast.LENGTH_LONG).show()
            }
        }
        content.addView(clearDraftsBtn)

        AlertDialog.Builder(this)
            .setTitle(R.string.settings)
            .setView(scroll)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                AppPrefs.setBubbleSizeDp(this, sizeDp)
                AppPrefs.setBubbleIdleAlphaPercent(this, alphaPct)
                AppPrefs.setBubbleAutoHideEdge(this, autoHideCheck.isChecked)
                AppPrefs.setPressureEnabled(this, pressureCheck.isChecked)
                AppPrefs.setStylusOnly(this, stylusOnlyCheck.isChecked)
                AppPrefs.setDefaultExportFormat(
                    this,
                    if (fmtGroup.checkedRadioButtonId == pngId) ExportFormat.PNG else ExportFormat.JPEG
                )
                val running = PreferenceManager.getDefaultSharedPreferences(this).getBoolean(PREFS_KEYS.ENABLED.key, false)
                if (running) {
                    HolderService.start(this, HolderService.ACTION_RELOAD_PREFS)
                }
                Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show()
            }.show()
    }
}
