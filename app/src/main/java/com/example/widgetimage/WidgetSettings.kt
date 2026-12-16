package com.example.widgetimage

import android.content.Context

/**
 * Простое хранилище настроек виджета на SharedPreferences.
 */
object WidgetSettings {

    private const val PREFS_NAME = "widget_image_prefs"
    private const val KEY_URL = "url"
    private const val KEY_SCALE_TYPE = "scale_type"
    private const val KEY_BG_COLOR = "bg_color"

    const val DEFAULT_URL = "https://picsum.photos/600"
    const val SCALE_CROP = "CROP"
    const val SCALE_FIT = "FIT"
    const val SCALE_STRETCH = "STRETCH"
    const val DEFAULT_SCALE_TYPE = SCALE_CROP
    const val DEFAULT_BG_COLOR = 0xFF000000.toInt() // чёрный

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getUrl(context: Context): String =
        prefs(context).getString(KEY_URL, DEFAULT_URL) ?: DEFAULT_URL

    fun setUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_URL, url).apply()
    }

    fun getScaleType(context: Context): String =
        prefs(context).getString(KEY_SCALE_TYPE, DEFAULT_SCALE_TYPE) ?: DEFAULT_SCALE_TYPE

    fun setScaleType(context: Context, type: String) {
        prefs(context).edit().putString(KEY_SCALE_TYPE, type).apply()
    }

    fun getBackgroundColor(context: Context): Int =
        prefs(context).getInt(KEY_BG_COLOR, DEFAULT_BG_COLOR)

    fun setBackgroundColor(context: Context, color: Int) {
        prefs(context).edit().putInt(KEY_BG_COLOR, color).apply()
    }
}
