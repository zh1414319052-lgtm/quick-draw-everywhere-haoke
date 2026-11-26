package com.tomer.draw.utils

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.preference.PreferenceManager

enum class ExportFormat(val mime: String, val ext: String) {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png")
}

object AppPrefs {
    private const val KEY_BUBBLE_SIZE_DP = "bubble_size_dp"
    private const val KEY_BUBBLE_IDLE_ALPHA = "bubble_idle_alpha"
    private const val KEY_BUBBLE_AUTO_HIDE = "bubble_auto_hide"
    private const val KEY_STYLUS_ONLY = "stylus_only"
    private const val KEY_PRESSURE_ENABLED = "pressure_enabled"
    private const val KEY_EXPORT_FORMAT = "export_format"
    private const val KEY_RECENT_COLORS = "recent_colors"
    private const val KEY_CURRENT_PAGE_ID = "current_page_id"

    private fun prefs(context: Context): SharedPreferences =
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    fun getBubbleSizeDp(context: Context): Int = prefs(context).getInt(KEY_BUBBLE_SIZE_DP, 52).coerceIn(36, 72)
    fun setBubbleSizeDp(context: Context, dp: Int) = prefs(context).edit().putInt(KEY_BUBBLE_SIZE_DP, dp.coerceIn(36, 72)).apply()

    fun getBubbleIdleAlpha(context: Context): Float = prefs(context).getInt(KEY_BUBBLE_IDLE_ALPHA, 60).coerceIn(20, 100) / 100f
    fun getBubbleIdleAlphaPercent(context: Context): Int = prefs(context).getInt(KEY_BUBBLE_IDLE_ALPHA, 60).coerceIn(20, 100)
    fun setBubbleIdleAlphaPercent(context: Context, percent: Int) = prefs(context).edit().putInt(KEY_BUBBLE_IDLE_ALPHA, percent.coerceIn(20, 100)).apply()

    fun isBubbleAutoHideEdge(context: Context): Boolean = prefs(context).getBoolean(KEY_BUBBLE_AUTO_HIDE, true)
    fun setBubbleAutoHideEdge(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_BUBBLE_AUTO_HIDE, enabled).apply()

    fun isStylusOnly(context: Context): Boolean = prefs(context).getBoolean(KEY_STYLUS_ONLY, false)
    fun setStylusOnly(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_STYLUS_ONLY, enabled).apply()

    fun isPressureEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_PRESSURE_ENABLED, true)
    fun setPressureEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_PRESSURE_ENABLED, enabled).apply()

    fun getDefaultExportFormat(context: Context): ExportFormat =
        if (prefs(context).getString(KEY_EXPORT_FORMAT, "JPEG") == "PNG") ExportFormat.PNG else ExportFormat.JPEG

    fun setDefaultExportFormat(context: Context, format: ExportFormat) =
        prefs(context).edit().putString(KEY_EXPORT_FORMAT, format.name).apply()

    fun getRecentColors(context: Context): List<Int> {
        val raw = prefs(context).getString(KEY_RECENT_COLORS, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.toIntOrNull() }.take(8)
    }

    fun pushRecentColor(context: Context, color: Int) {
        val opaque = Color.rgb(Color.red(color), Color.green(color), Color.blue(color))
        val updated = listOf(opaque) + getRecentColors(context).filter { it != opaque }
        prefs(context).edit().putString(KEY_RECENT_COLORS, updated.take(8).joinToString(",")).apply()
    }

    fun getCurrentPageId(context: Context): String? = prefs(context).getString(KEY_CURRENT_PAGE_ID, null)
    fun setCurrentPageId(context: Context, id: String) = prefs(context).edit().putString(KEY_CURRENT_PAGE_ID, id).apply()
}
